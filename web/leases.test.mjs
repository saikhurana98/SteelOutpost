import {spawn} from 'node:child_process';
import {once} from 'node:events';
import {setTimeout as wait} from 'node:timers/promises';
import {mkdtempSync,readFileSync,rmSync} from 'node:fs';
import {tmpdir} from "node:os";
import {join} from "node:path";
import WebSocket from 'ws';
import protobuf from 'protobufjs';
import assert from 'node:assert/strict';
const F=protobuf.loadSync("target/web/relay.proto").lookupType('outpost.Frame');
const K=F.lookupEnum("Kind").values, dir=mkdtempSync(join(tmpdir(),'outpost-leases-'));
let relay;
async function start() {
 relay=spawn(process.execPath,['web/server.mjs'],{env:{...process.env,ROOM_DIR:dir,PORT:18822,LAN_PORT:18823},stdio:"inherit"});
 for(let i=0;i<50;i++) {
  try {if((await fetch('http://127.0.0.1:18823/healthz')).ok) return;} catch {}
  await wait(60);
 }
 throw Error('server');
}
async function ws(port) {
 const w=new WebSocket('ws://127.0.0.1:'+port+'/ws',{origin:'http://127.0.0.1:'+port});
 await once(w,'open'); return w;
}
async function request(w,kind,fields={}) {
 const next=once(w,'message',{signal:AbortSignal.timeout(3000)});
 w.send(F.encode({kind,resumable:true,migration:true,...fields}).finish());
 return F.decode((await next)[0]);
}
async function stop(){const done=once(relay,'exit'); relay.kill('SIGKILL');await done;}
try {
 await start();
 const rooms=[];
 for(const port of [18822,18823]) {
   const h=await ws(port);
   const a=await request(h,K.CREATE);
   const g=await request(await ws(port),K.JOIN,{room:a.room});
   const x=await request(await ws(port),K.JOIN,{room:a.room});
   const state=readFileSync(dir+'/'+a.room+'.json','utf8');
   for(const peer of [a,g,x]) assert(!state.includes(peer.ticket));
   rooms.push({a,g,x,port});
 }
 const epoch=Date.now();
 await stop(); await wait(57500); await start(); await wait(Math.max(0,58000-Date.now()+epoch));
 for(const {a,g,port} of rooms) {
  for(const peer of [a,g]) {
   const reply=await request(await ws(port),K.RESUME,{ticket:peer.ticket});
   assert.equal(reply.kind,K.RESUMED); assert.equal(reply.room,a.room);
  }
  console.log('PASS',port,'host and guest tickets after SIGKILL and',Date.now()-epoch,'ms, no plaintext tokens on disk');
 }
 await stop(); await start(); await wait(3100);
 for(const {x,port} of rooms) {
  const w=await ws(port); const denied=once(w,'close');
  w.send(F.encode({kind:K.RESUME,ticket:x.ticket}).finish());
  assert.equal((await denied)[0],1008);
  console.log('PASS',port,'expired after two restarts and',Date.now()-epoch,'ms');
 }
} finally {relay?.kill(); rmSync(dir,{recursive:true,force:true});}
