// Exercise real HTTP upgrades and binary protobufs on both listeners.
import assert from "node:assert/strict";
import {once} from "node:events";
import {spawn} from "node:child_process";
import {setTimeout as delay} from "node:timers/promises";
import WebSocket from "ws";
import protobuf from "protobufjs";

const Frame=protobuf.loadSync("target/web/relay.proto").lookupType("outpost.Frame");
const K=Frame.lookupEnum("Kind").values;
const server=spawn(process.execPath,["web/server.mjs"],{env:{...process.env,
  BIND:"127.0.0.1",PORT:"18810",LAN_PORT:"18811",TRUSTED_PROXY:"127.0.0.1",PUBLIC_ORIGIN:"https://example.test"
},stdio:["ignore","inherit","inherit"]});
const sockets=[];
async function open(ip) {
  const ws=new WebSocket("ws://127.0.0.1:"+(ip?18810:18811)+"/ws",{
    origin:ip?"https://example.test":"http://127.0.0.1:18811",
    headers:ip?{"X-Forwarded-For":ip}:{}
  });
  sockets.push(ws);
  await once(ws,"open");
  return ws;
}
async function request(ws,kind,fields={}) {
  const reply=once(ws,"message",{signal:AbortSignal.timeout(3000)});
  ws.send(Frame.encode({kind,...fields}).finish());
  return Frame.decode((await reply)[0]);
}
try {
  for(let i=0;i<60;i++) {
    try {if ((await fetch("http://127.0.0.1:18811/healthz")).ok) break;} catch {}
    await delay(50);
  }
  assert.equal(server.exitCode,null);
  const host=await open(), ip="192.168.1.23";
  const {room}=await request(host,K.CREATE,{name:"Host",address:ip});
  assert.match(room,/^\d{6}$/);
  const remote=await open("203.0.113.1");
  assert.equal((await request(remote,K.BROWSE)).matches.length,0);
  assert.equal((await request(remote,K.JOIN,{room})).kind,K.CONNECTED);
  const viewer=await open();
  assert.equal((await request(viewer,K.BROWSE)).matches[0].code,room);
  assert.equal((await request(viewer,K.JOIN,{address:ip})).room,room);
  const online=await open("203.0.113.2");
  const other=await request(online,K.CREATE,{address:ip});
  const nearby=await open("203.0.113.2");
  const list=await request(nearby,K.BROWSE);
  assert.equal(list.matches.length,1);
  assert.equal(list.matches[0].code,other.room);
  const local=await open();
  assert.equal((await request(local,K.JOIN,{room:other.room})).kind,K.CONNECTED);
  console.log("PASS shared IDs in both directions, private IP lookup and network-scoped discovery");
  // The room code alone never authorizes a seat takeover.
  const owner=await open(), guest=await open(), second=await open();
  const created=await request(owner,K.CREATE,{resumable:true});
  const joined=await request(guest,K.JOIN,{room:created.room,resumable:true});
  const expiring=await request(second,K.JOIN,{room:created.room,resumable:true});
  assert.ok(joined.ticket && created.ticket && expiring.ticket!==joined.ticket);
  const bad=await open();
  const denied=once(bad,"close");
  bad.send(Frame.encode({kind:K.RESUME,ticket:created.room}).finish());
  assert.equal((await denied)[0],1008);
  guest.terminate();
  second.terminate();
  const messages=[];
  owner.on("message",data=>messages.push(Frame.decode(data)));
  // Set FULL_GRACE=1 for the real wall-clock boundary check.
  const start=Date.now();
  await delay(process.env.FULL_GRACE ? 58000 : 100);
  const again=await open("203.0.113.17");
  const restored=await request(again,K.RESUME,{ticket:joined.ticket});
  assert.equal(restored.kind,K.RESUMED);
  assert.equal(restored.room,created.room);
  again.send(Frame.encode({kind:K.DATA,payload:Buffer.from("V")}).finish());
  await delay(100);
  assert.ok(messages.some(m=>m.kind===K.DATA && m.peer===1));
  assert.ok(!messages.some(m=>m.kind===K.LEFT));
  again.send(Frame.encode({kind:K.LEAVE}).finish());
  await once(again,"close");
  await delay(100);
  assert.ok(messages.some(m=>m.kind===K.LEFT && m.peer===1));
  console.log("PASS recovered the original peer after",Date.now()-start,"ms, deliberate leave released immediately");
  if(process.env.FULL_GRACE) {
    await delay(3000);
    assert.ok(messages.some(m=>m.kind===K.LEFT && m.peer===2));
    const expired=await open();
    const closed=once(expired,"close");
    expired.send(Frame.encode({kind:K.RESUME,ticket:expiring.ticket}).finish());
    assert.equal((await closed)[0],1008);
    console.log("PASS expired ticket rejected after",Date.now()-start,"ms");
  }
} finally {
  for(const ws of sockets) ws.terminate();
  server.kill();
}
