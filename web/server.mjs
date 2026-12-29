import {createServer} from "node:http";
import {readFileSync, readdirSync} from "node:fs";
import {randomInt} from "node:crypto";
import {extname, join} from "node:path";
import {fileURLToPath} from "node:url";
import protobuf from "protobufjs";
import {WebSocketServer} from "ws";

const root=fileURLToPath(new URL("../target/web/",import.meta.url));
const Frame=protobuf.loadSync(join(root,"relay.proto")).lookupType("outpost.Frame");
const Kind=Frame.lookupEnum("Kind").values;
// LAN and WAN run in separate processes. Only the LAN listener has a directory.
const local=process.env.NETWORK_MODE==="lan";
const rooms=new Map(), clients=new Map();
const assets=new Map();
const mime={".wasm":"application/wasm",".html":"text/html; charset=utf-8",".js":"text/javascript; charset=utf-8",
  ".proto":"text/plain",".webp":"image/webp",".wav":"audio/wav",".png":"image/png"};
for(const name of readdirSync(root,{recursive:true})) {
  const type=mime[extname(name)];
  if(type) assets.set("/"+name,{type,body:readFileSync(join(root,name))});
}
const server=createServer((req,res)=>{
  const path=req.url.split("?")[0];
  if(path==="/network.js") {
    res.writeHead(200,{"Content-Type":"text/javascript","Cache-Control":"no-store"});
    return res.end("globalThis.localGames="+local+";");
  }
  if (path==="/healthz") return res.end("ok");
  const asset=assets.get(path==="/" ? "/index.html" : path);
  if (!asset || !["GET","HEAD"].includes(req.method)) return res.writeHead(404).end();
  res.writeHead(200,{"Content-Type":asset.type,"Cache-Control":"no-cache","X-Content-Type-Options":"nosniff",
    "Referrer-Policy":"no-referrer","X-Frame-Options":"DENY","Content-Length":asset.body.length});
  res.end(asset.body);
});
const sockets=new WebSocketServer({noServer:true,maxPayload:201000,perMessageDeflate:false});
server.on("upgrade",(req,socket,head)=>{
  const origin=req.headers.origin;
  const expected=local ? "http://"+req.headers.host : process.env.PUBLIC_ORIGIN || "http://"+req.headers.host;
  if(local && !/^(localhost|steeloutpost[.]local|(?:[0-9]{1,3}[.]){3}[0-9]{1,3})(:[0-9]+)?$/.test(req.headers.host)) return socket.destroy();
  if(req.url!=="/ws" || (origin!==expected && origin!=="outpost://game") || sockets.clients.size>=256)
    return socket.destroy();
  sockets.handleUpgrade(req,socket,head,ws=>sockets.emit("connection",ws));
});

function send(ws,kind,peer=0,payload,room) {
  if(ws?.readyState!==1) return;
  if(ws.bufferedAmount>2_000_000) return ws.terminate();
  if(ws.bufferedAmount>512000 && payload?.[0]===87) return;
  ws.send(Frame.encode({kind,peer,payload,room}).finish());
}
sockets.on("connection",ws=>{
  const client={room:null, id:0, role:null, alive:true, budget:400, since:Date.now()};
  clients.set(ws,client);
  ws.on("error",()=>ws.terminate());
  ws.on("pong",()=>{client.alive=true;});
  const timeout=setTimeout(()=>{if(!client.room && !client.browsing) ws.terminate();},8000);
  ws.on("message",(raw,binary)=>{
    const now=Date.now();
    client.budget=Math.min(400,client.budget+(now-client.since)*.25);
    client.since=now;
    if(!binary || --client.budget<0) return ws.close(1008);
    let msg;
    try { msg=Frame.decode(raw); } catch { return ws.close(1003); }
    const {kind,peer,payload}=msg;
    const r=client.room;
    if(!r) {
      if(kind===Kind.BROWSE && local) {
        if(client.browsing && now-client.browsing<1000) return;
        client.browsing=now;
        const matches=Array.from(rooms.values(),r=>({code:r.code,name:r.name,playing:r.playing}));
        ws.send(Frame.encode({kind:Kind.LISTING,matches}).finish());
        return;
      }
      if(kind===Kind.CREATE && rooms.size<64) {
        let code;
        do {code=String(randomInt(100000,1000000));} while(rooms.has(code));
        client.room={code,host:ws,guests:new Map(),next:1,name:msg.name.trim().slice(0,14)||"Player",playing:false};
        rooms.set(code,client.room);
        send(ws,Kind.CREATED,0,undefined,code);
      } else if(kind===Kind.JOIN && rooms.has(msg.room)) {
        const room=rooms.get(msg.room);
        if(room.guests.size>=15) return ws.close(1008);
        client.room=room;
        client.id=room.next++;
        room.guests.set(client.id,ws);
        send(room.host,Kind.CONNECTED,client.id);
        send(ws,Kind.CONNECTED);
      } else ws.close(1008);
      return;
    }
    if(kind===Kind.PING) {
      ws.send(Frame.encode({kind:Kind.PONG,sequence:msg.sequence}).finish());
      return;
    }
    if(r.host===ws) {
      if(kind===Kind.STARTED || kind===Kind.WAITING) { r.playing=kind===Kind.STARTED; return; }
      const target=r.guests.get(peer);
      if(kind===Kind.DROP) target?.close();
      else if(kind===Kind.DATA && payload.length) send(target,Kind.DATA,0,payload);
      return;
    }
    if(kind===Kind.DROP) return ws.close();
    if(kind!==Kind.DATA || !payload.length || payload.length>1024) return ws.close(1008);
    const op=String.fromCharCode(payload[0]);
    if(!client.role && (op==="V" || op==="N")) client.role=op;
    else if(op!=="Q" && !(client.role==="N" && (op==="C" || op==="M"))) return ws.close(1008);
    send(r.host,Kind.DATA,client.id,payload);
  });
  ws.on("close",()=>{
    clearTimeout(timeout);
    clients.delete(ws);
    const r=client.room;
    if(!r) return;
    if(ws===r.host) {
      rooms.delete(r.code);
      for(const g of r.guests.values()) g.close();
    } else {
      r.guests.delete(client.id);
      send(r.host,Kind.LEFT,client.id);
    }
  });
});
setInterval(()=>{
  for(const [ws,c] of clients) {
    if(!c.alive) ws.terminate();
    else { c.alive=false; ws.ping(); }
  }
},20000).unref();
server.listen(Number(process.env.PORT||8080),process.env.BIND||"127.0.0.1",()=>{
  console.log("Steel Outpost listening on port",server.address().port);
});
