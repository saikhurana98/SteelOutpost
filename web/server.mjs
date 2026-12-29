import {createServer} from "node:http";
import {readFileSync, readdirSync, mkdirSync,writeFileSync,renameSync,unlinkSync,rmSync} from "node:fs";
import {randomInt,randomBytes,createHash} from "node:crypto";
import {extname, join} from "node:path";
import {fileURLToPath} from "node:url";
import {isIPv4,SocketAddress} from "node:net";
import protobuf from "protobufjs";
import {WebSocketServer} from "ws";

const root=fileURLToPath(new URL("../target/web/",import.meta.url));
const Frame=protobuf.loadSync(join(root,"relay.proto")).lookupType("outpost.Frame");
const Kind=Frame.lookupEnum("Kind").values;
// One room registry, two listeners. Only trust the final hop of a known proxy.
const normalize=ip=>ip?.replace(/^::ffff:/,"");
const privateIP=ip=>isIPv4(ip) && /^(10[.]|192[.]168[.]|172[.](1[6-9]|2[0-9]|3[01])[.]|127[.])/.test(ip);
function network(req,local) {
  let ip=normalize(req.socket.remoteAddress);
  if (!local && ip===process.env.TRUSTED_PROXY) {
    ip=normalize(req.headers["x-forwarded-for"]?.split(",").pop().trim());
    if (!ip) return {};
  } else if (!local && process.env.PUBLIC_ORIGIN?.startsWith("https:") && privateIP(ip)) {
    // An unconfigured reverse proxy must never merge all internet users.
    return {};
  }
  if (privateIP(ip)) return {group:"lan",address:ip};
  if (isIPv4(ip)) return {group:ip};
  try {
    const full=new SocketAddress({address:ip,family:"ipv6"}).address;
    const halves=full.split("::");
    const parts=halves.map(h=>h ? h.split(":") : []);
    const words=parts.length===1 ? parts[0] : [...parts[0],...Array(8-parts[0].length-parts[1].length).fill("0"),...parts[1]];
    return {group:"v6:"+words.slice(0,4).join(":")};
  } catch { return {}; }
}
const rooms=new Map(), clients=new Map(), tickets=new Map();
const assets=new Map();
const mime={".webmanifest":"application/manifest+json",".wasm":"application/wasm",".html":"text/html; charset=utf-8",".js":"text/javascript; charset=utf-8",
  ".proto":"text/plain",".webp":"image/webp",".wav":"audio/wav",".png":"image/png"};
for(const name of readdirSync(root,{recursive:true})) {
  const type=mime[extname(name)];
  if(type) assets.set("/"+name,{type,body:readFileSync(join(root,name))});
}
const sockets=new WebSocketServer({noServer:true,maxPayload:201000,perMessageDeflate:false});
function listen(port,local) {
  const server=createServer((req,res)=>{
    const path=req.url.split("?")[0];
    if(path==="/network.js") {
      res.writeHead(200,{"Content-Type":"text/javascript","Cache-Control":"no-store"});
      return res.end("globalThis.localGames="+local+";");
    }
    if (path==="/healthz") {
      if([...rooms.values()].some(r=>r.storageError)) return res.writeHead(503).end("storage unavailable");
      return res.end("ok");
    }
    const asset=assets.get(path==="/" ? "/index.html" : path);
    if (!asset || !["GET","HEAD"].includes(req.method)) return res.writeHead(404).end();
    res.writeHead(200,{"Content-Type":asset.type,"Cache-Control":"no-cache","X-Content-Type-Options":"nosniff",
      "Referrer-Policy":"no-referrer","X-Frame-Options":"DENY","Content-Length":asset.body.length});
    res.end(asset.body);
  });
  server.on("upgrade",(req,socket,head)=>{
    const origin=req.headers.origin;
    const expected=local ? "http://"+req.headers.host : process.env.PUBLIC_ORIGIN || "http://"+req.headers.host;
    if(local && !/^(localhost|steeloutpost[.]local|(?:[0-9]{1,3}[.]){3}[0-9]{1,3})(:[0-9]+)?$/.test(req.headers.host)) return socket.destroy();
    if(req.url!=="/ws" || (origin!==expected && origin!=="outpost://game") || sockets.clients.size>=256)
      return socket.destroy();
    sockets.handleUpgrade(req,socket,head,ws=>sockets.emit("connection",ws,network(req,local)));
  });

  server.listen(port,process.env.BIND||"127.0.0.1",()=>{
    console.log("Steel Outpost listening on port", server.address().port);
  });
}
function send(client,kind,peer=0,payload,room,address,ticket) {
  const ws=client?.ws;
  if(ws?.readyState!==1) return;
  if(ws.bufferedAmount>2_000_000) return ws.terminate();
  if(ws.bufferedAmount>512000 && payload?.[0]===87) return;
  const fanout = kind===Kind.CREATED || kind===Kind.RESUMED || kind===Kind.PROMOTE ? true : undefined;
  ws.send(Frame.encode({kind,peer,payload,room,address,ticket,fanout,migration:fanout}).finish());
}
// One encoded full frame and at most one smaller patch per tick. The host
// always supplies the complete state, so a missed upload needs no repair.
function publish(room,world) {
  let full,patch;
  const previous=room.previous;
  room.previous=world;
  const keyframe=!previous || ++room.frames>=10;
  if(keyframe) room.frames=0;
  for(const guest of room.guests.values()) {
    const ws=guest.ws;
    if(ws?.readyState!==1 || guest.setup?.[0]!==83) continue;
    if(ws.bufferedAmount>2_000_000) { ws.terminate(); continue; }
    if(ws.bufferedAmount>512000) { guest.synced=false; continue; }
    if(!keyframe && guest.patches && guest.synced && patch===undefined) {
      const diff=makePatch(previous,world);
      patch=diff ? Frame.encode({kind:Kind.PATCH,payload:diff}).finish() : null;
    }
    if(guest.patches && guest.synced && patch) ws.send(patch);
    else ws.send(full ??= Frame.encode({kind:Kind.DATA,payload:world}).finish());
    guest.synced=true;
  }
}

// Length (u16), then runs of 1..128 bytes. High bit copies from the
// same offset in the previous world, otherwise literal bytes follow.
function makePatch(base,next) {
  if(next.length>65535 || next.length<64) return null;
  const out=Buffer.allocUnsafe(next.length);
  out.writeUInt16BE(next.length);
  let p=2;
  for(let i=0;i<next.length;) {
    const start=i, same=next[i]===base[i];
    do { i++; } while(i<next.length && i-start<128 && (next[i]===base[i])===same);
    const n=i-start;
    if(p+1+(same?0:n)>=next.length) return null;
    out[p++]=(same?128:0)|(n-1);
    if(!same) { out.set(next.subarray(start,i),p); p+=n; }
  }
  return out.subarray(0,p);
}

// A room owns logical peers, never raw sockets. Only an opted-in peer can
// reattach. A deliberate exit, kick or protocol violation ends its lease.
const grace=60_000;
// Only digests of the private resume credentials go to disk. A crash during
// replacement leaves the previous complete room file in place.
const stateDir=process.env.ROOM_DIR || ".rooms";
mkdirSync(stateDir,{recursive:true,mode:0o700});
const pathFor=code=>join(stateDir,code+".json");
const digest=t=>createHash("sha256").update(t).digest("hex");
const encode=b=>b?.toString("base64");
const decode=b=>b ? Buffer.from(b,"base64") : undefined;
function peerState({id,role,ticket,until,patches,migration,setup,hello,demoted,standby}) {
  return {id,role,ticket,until,patches,migration,setup:encode(setup),hello:encode(hello),demoted,standby};
}
function save(r) {
  if(!r.host.ticket || !rooms.has(r.code)) return;
  const {code,group,address,name,playing,next,departed,pending}=r;
  const state={version:1,saved:Date.now(),code,group,address,name,playing,next,departed,pending,
    host:peerState(r.host),guests:Array.from(r.guests.values(),peerState),checkpoint:encode(r.checkpoint)};
  const path=pathFor(code);
  try {
    writeFileSync(path+".tmp",JSON.stringify(state),{mode:0o600});
    renameSync(path+".tmp",path);
    r.saved=state.saved;
    r.storageError=false;
  } catch(err) {
    if(!r.storageError) console.error("Room persistence unavailable",err.code);
    r.storageError=true;
  }
}
function reload() {
  for(const file of readdirSync(stateDir)) {
    if(!/^[0-9]{6}\.json$/.test(file)) continue;
    const path=join(stateDir,file);
    let s;
    try { s=JSON.parse(readFileSync(path,"utf8")); }
    catch { console.warn("Unreadable room file",file); continue; }
    const now=Date.now();
    // Never grant a fresh lease on each restart.
    if(s.version!==1 || s.code+".json"!==file || (s.host.until||s.saved+grace)<=now) {
      unlinkSync(path); continue;
    }
    const r={...s,guests:new Map(),checkpoint:decode(s.checkpoint)};
    function recover(p) {
      const c={...p,room:r,setup:decode(p.setup),hello:decode(p.hello),ws:null,
        until:p.until||s.saved+grace,alive:true,budget:400,since:now};
      tickets.set(c.ticket,c);
      c.timer=setTimeout(()=>remove(c),Math.max(0,c.until-now)).unref();
      return c;
    }
    r.host=recover(s.host);
    for(const p of s.guests) {
      if(!p.ticket || (p.until && p.until<=now)) { r.departed.push(p.id); continue; }
      r.guests.set(p.id,recover(p));
    }
    rooms.set(r.code,r);
    // A server outage takes everyone offline. If the host was active at
    // the crash, let it race back on equal terms with the first player.
    r.waitForPlayer=!s.host.until;
    schedule(r);
  }
}
function eligible(g) {
  return g.migration && g.ws?.readyState===1 && g.role==="N" &&
    g.setup?.[0]===83 && g.setup[1]<8 && g.ticket;
}
function schedule(r) {
  if(r.host.ws || r.election || !r.playing || !r.checkpoint) return;
  let at=r.host.until-grace+4000;
  if(r.waitForPlayer) {
    if(![...r.guests.values()].some(eligible)) return;
    r.waitForPlayer=false;
    at=Math.min(Date.now()+4000,r.host.until-500);
  }
  r.election=setTimeout(()=>{
    r.election=null;
    if(r.host.ws || !rooms.has(r.code)) return;
    const successor=[...r.guests.values()].find(eligible);
    if(!successor || r.host.until<=Date.now()) return;
    const old=r.host;
    r.guests.delete(successor.id);
    r.host=successor;
    successor.demoted=false;
    // The old host keeps its own ticket, never the successor's.
    for(const g of r.guests.values()) if(g.standby) {
      g.standby=false;
      g.until ||= old.until;
      if(!g.timer) g.timer=setTimeout(()=>remove(g),Math.max(0,g.until-Date.now())).unref();
    }
    old.id=r.next++;
    old.role=r.checkpoint[2]===8?"V":"N";
    old.setup=Buffer.from(successor.setup);
    old.setup[1]=r.checkpoint[2];
    old.demoted=true;
    r.guests.set(old.id,old);
    r.checkpoint[2]=successor.setup[1];
    r.pending=true;
    r.previous=null;
    r.departed=[];
    r.lastCheckpoint=0;
    r.group=successor.net?.group;
    r.address=successor.net?.address;
    r.name=successor.name||"Player";
    for(const g of r.guests.values()) g.synced=false;
    save(r);
    promote(r);
  },Math.max(0,at-Date.now())).unref();
}
function promote(r) {
  send(r.host,Kind.PROMOTE,r.checkpoint[2],r.checkpoint,r.code,r.address);
  for(const g of r.guests.values()) {
    if(g.setup?.[0]===83) send(r.host,Kind.SEAT,g.id,g.setup.subarray(1,2));
    else {
      send(r.host,Kind.CONNECTED,g.id);
      if(g.hello) send(r.host,Kind.DATA,g.id,g.hello);
    }
    send(g,Kind.HOST_BACK);
  }
}

function issue(client,enabled) {
  if(!enabled) return;
  const token=randomBytes(32).toString("hex");
  client.ticket=digest(token);
  tickets.set(client.ticket,client);
  return token;
}
function remove(client) {
  if(!client?.room) return;
  const r=client.room;
  client.room=null;
  clearTimeout(client.timer);
  tickets.delete(client.ticket);
  client.ws?.close(1000);
  if(client===r.host) {
    clearTimeout(r.election);
    rooms.delete(r.code);
    if(r.host.ticket) {
      try { rmSync(pathFor(r.code),{force:true}); }
      catch(err) { console.error("Cannot delete room",err.code); }
    }
    for(const guest of r.guests.values()) remove(guest);
  } else {
    r.guests.delete(client.id);
    if(client.standby) { save(r); return; }
    if(r.host.ws) send(r.host,Kind.LEFT,client.id);
    else r.departed.push(client.id);
    save(r);
  }
}
function suspend(client) {
  if(!client.ticket) return remove(client);
  client.until=Date.now()+grace;
  client.timer=setTimeout(()=>remove(client),grace).unref();
  save(client.room);
  if(client===client.room.host) {
    schedule(client.room);
    for(const guest of client.room.guests.values()) send(guest,Kind.HOST_AWAY);
  }
}
function restore(client) {
  const r=client.room;
  client.synced=false;
  save(r);
  if(client.demoted && client!==r.host) send(client,Kind.DEMOTE);
  send(client,Kind.RESUMED,0,undefined,r.code,r.address);
  if(client===r.host) {
    clearTimeout(r.election); r.election=null; r.waitForPlayer=false;
    for(const g of r.guests.values()) if(g.standby) { clearTimeout(g.timer); g.until=0; }
    if(r.pending) return promote(r);
    for(const id of r.departed.splice(0)) send(client,Kind.LEFT,id);
    for(const guest of r.guests.values()) {
      send(guest,Kind.HOST_BACK);
      if(guest.hello && !guest.setup) send(client,Kind.DATA,guest.id,guest.hello);
    }
  } else {
    if(!r.host.ws) { send(client,Kind.HOST_AWAY); schedule(r); }
    if(client.setup) send(client,Kind.DATA,0,client.setup);
  }
}
sockets.on("connection",(ws,net)=>{
  let client={ws,room:null, id:0, role:null, alive:true, budget:400, since:Date.now()};
  clients.set(ws,client);
  ws.on("error",()=>ws.terminate());
  ws.on("pong",()=>{client.alive=true;});
  const timeout=setTimeout(()=>{if(!client.room && !client.browsing) ws.terminate();},8000);
  ws.on("message",(raw,binary)=>{
    if(client.ws!==ws || ws.readyState!==1) return;
    const now=Date.now();
    client.budget=Math.min(400,client.budget+(now-client.since)*.25);
    client.since=now;
    if(!binary || --client.budget<0) return ws.close(1008);
    let msg;
    try { msg=Frame.decode(raw); } catch { return ws.close(1003); }
    const {kind,peer,payload}=msg;
    const r=client.room;
    if(!r) {
      if(kind===Kind.RESUME) {
        const prior=tickets.get(digest(msg.ticket));
        if(!prior || !prior.room || (prior.until && now>=prior.until)) return ws.close(1008);
        if(prior.standby && prior.room.host.ws) return ws.close(1013);
        prior.standby=false;
        clearTimeout(prior.timer);
        const stale=prior.ws;
        client=prior;
        client.net=net;
        client.until=0;
        client.ws=ws;
        client.alive=true;
        clients.set(ws,client);
        stale?.terminate();
        restore(client);
        return;
      }
      if(kind===Kind.BROWSE) {
        if(client.browsing && now-client.browsing<1000) return;
        client.browsing=now;
        const matches=[...rooms.values()].filter(r=>r.host.ws && net.group && r.group===net.group)
          .map(({code,name,playing,address})=>({code,name,playing,address}));
        ws.send(Frame.encode({kind:Kind.LISTING,matches}).finish());
        return;
      }
      client.migration=msg.migration;
      client.name=msg.name.trim().slice(0,14);
      client.net=net;
      if(kind===Kind.CREATE && rooms.size<64) {
        let code;
        do {code=String(randomInt(100000,1000000));} while(rooms.has(code));
        client.room={code,group:net.group,address:privateIP(msg.address)?msg.address:net.address,host:client,departed:[],guests:new Map(),next:1,name:msg.name.trim().slice(0,14)||"Player",playing:false};
        rooms.set(code,client.room);
        const token=issue(client,msg.resumable);
        save(client.room);
        send(client,Kind.CREATED,0,undefined,code,client.room.address,token);
      } else if(kind===Kind.JOIN) {
        let room=rooms.get(msg.room);
        if (!msg.room && net.group && privateIP(msg.address)) {
          const found=[...rooms.values()].filter(r=>r.host.ws && r.group===net.group && r.address===msg.address);
          if(found.length===1) room=found[0];
        }
        if(!room?.host.ws) return ws.close(1008);
        if(room.guests.size>=15) return ws.close(1008);
        client.room=room;
        client.patches=msg.patches;
        client.id=room.next++;
        room.guests.set(client.id,client);
        send(room.host,Kind.CONNECTED,client.id);
        const token=issue(client,msg.resumable);
        save(room);
        send(client,Kind.CONNECTED,0,undefined,room.code,undefined,token);
      } else ws.close(1008);
      return;
    }
    if(kind===Kind.PING) {
      ws.send(Frame.encode({kind:Kind.PONG,sequence:msg.sequence}).finish());
      return;
    }
    if(kind===Kind.LEAVE) return remove(client);
    if(r.host===client) {
      if(kind===Kind.ADDRESS && privateIP(msg.address)) { r.address=msg.address; return; }
      if(kind===Kind.STARTED || kind===Kind.WAITING) {
        r.playing=kind===Kind.STARTED;
        if(!r.playing) {
          for(const g of r.guests.values()) if(g.standby) remove(g);
          r.checkpoint=null; r.previous=null; r.pending=false; }
        save(r); return;
      }
      if(kind===Kind.STANDBY) {
        if(!client.migration || !r.playing || !/^[a-f0-9-]{36}$/.test(msg.ticket)) return;
        const key=digest(msg.ticket), found=tickets.get(key);
        if(found) {
          if(!payload.length && found.room===r && found.standby) remove(found);
          return;
        }
        if(payload[0]!==83 || payload.length>4096 || payload[1]>8 || r.guests.size>=15) return;
        const reserve={id:r.next++,ticket:key,room:r,standby:true,migration:true,patches:true,
          role:payload[1]===8?"V":"N",setup:Buffer.from(payload),budget:400,since:now};
        tickets.set(key,reserve); r.guests.set(reserve.id,reserve);
        save(r); return;
      }
      if(kind===Kind.CHECKPOINT) {
        if(!r.playing) return;
        if(!client.migration || payload.length>200000 || payload.length<16 ||
           payload[0]!==72 || payload[1]!==1 || payload[2]>8) return ws.close(1008);
        if(!r.pending && now-r.lastCheckpoint<500) return;
        r.lastCheckpoint=now;
        r.pending=false;
        r.checkpoint=Buffer.from(payload);
        save(r); return;
      }
      if(kind===Kind.SNAPSHOT) {
        if(payload[0]!==87 || payload.length>200000) return ws.close(1008);
        // Limit broadcast amplification independently of the normal command budget.
        if(!r.last || now-r.last>=1000) { r.last=now; r.sent=0; }
        if(++r.sent<=20) publish(r,payload);
        return;
      }
      const target=r.guests.get(peer);
      if(kind===Kind.DROP) remove(target);
      else if(target && kind===Kind.DATA && payload.length) {
        // Replay setup if the guest missed the lobby-to-battle transition.
        if((payload[0]===76 || payload[0]===83) && payload.length<=4096) { target.setup=Buffer.from(payload); save(r); }
        target.synced=false;
        send(target,Kind.DATA,0,payload);
      }
      return;
    }
    if(kind===Kind.DROP) return remove(client);
    if(kind!==Kind.DATA || !payload.length || payload.length>1024) return ws.close(1008);
    const op=String.fromCharCode(payload[0]);
    if(!client.role && (op==="V" || op==="N")) { client.role=op; client.hello=Buffer.from(payload); save(r); }
    else if(op!=="Q" && !(client.role==="N" && (op==="C" || op==="M"))) return ws.close(1008);
    send(r.host,Kind.DATA,client.id,payload);
  });
  ws.on("close",code=>{
    clearTimeout(timeout);
    clients.delete(ws);
    if(client.ws!==ws) return;
    client.ws=null;
    if(!client.room) return;
    if(code===1008 || code===1003) remove(client);
    else suspend(client);
  });
});
setInterval(()=>{
  for(const [ws,c] of clients) {
    if(!c.alive) ws.terminate();
    else { c.alive=false; ws.ping(); }
  }
},5000).unref();
reload();
// Keep idle lobbies fresh without writing once per display frame.
setInterval(()=>{
  for(const r of rooms.values()) if(r.host.ws && Date.now()-r.saved>=1000) save(r);
},1000).unref();
listen(Number(process.env.PORT||8080),process.env.NETWORK_MODE==="lan");
if(process.env.LAN_PORT) listen(Number(process.env.LAN_PORT),true);
