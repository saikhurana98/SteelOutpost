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
} finally {
  for(const ws of sockets) ws.terminate();
  server.kill();
}
