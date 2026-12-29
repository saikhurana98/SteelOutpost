// Run only against an isolated, disposable pair of listeners.
import assert from "node:assert/strict";
import {spawn} from "node:child_process";
import {once} from "node:events";
import {mkdtempSync,rmSync} from "node:fs";
import {tmpdir} from "node:os";
import {join} from "node:path";
import {setTimeout as delay} from "node:timers/promises";
import {chromium,webkit} from "playwright";

const state=mkdtempSync(join(tmpdir(),"outpost-recovery-"));
const browser=await (process.env.WEBKIT ? webkit : chromium).launch({channel:process.env.CHANNEL});
let server;
async function restart() {
  if(server) {
    const stopped=once(server,"exit");
    server.kill("SIGKILL");
    await stopped;
    await delay(1500);
  }
  server=spawn(process.execPath,["web/server.mjs"],{stdio:"inherit",env:{...process.env,
    ROOM_DIR:state,BIND:"127.0.0.1",PORT:"18812",LAN_PORT:"18813",PUBLIC_ORIGIN:"http://127.0.0.1:18812"}});
  for(let i=0;i<50;i++) {
    try { if((await fetch("http://127.0.0.1:18813/healthz")).ok) break; } catch {}
    await delay(100);
  }
  assert.equal(server.exitCode,null);
}
const errors=[];
async function open(port) {
  const p=await browser.newPage({viewport:{width:1280,height:720}});
  p.setDefaultTimeout(16000);
  p.on("pageerror",e=>{console.error(e); errors.push(e);});
  await p.addInitScript(()=>{
    // Keep three simultaneous software-rendered CI tabs responsive.
    // The regular browser suite separately exercises WebGL context loss.
    const get=HTMLCanvasElement.prototype.getContext;
    HTMLCanvasElement.prototype.getContext=function(type,...args) {
      return type==="webgl2" ? null : get.call(this,type,...args);
    };
    window.WebSocket=class extends WebSocket {
      constructor(url) {
        super(window.offline?url+"/offline":url);
        window.connection=this;
      }
    };
    const text=CanvasRenderingContext2D.prototype.fillText;
    window.labels={};
    CanvasRenderingContext2D.prototype.fillText=function(s,...args) {
      labels[s]=performance.now(); return text.call(this,s,...args);
    };
  });
  await p.goto("http://127.0.0.1:"+port);
  await sees(p,"LEVELS");
  await p.mouse.click(640,430); await sees(p,"WATCH LIVE");
  return p;
}
function sees(p,str) {
  return p.waitForFunction(s=>Object.keys(labels).some(k=>k.startsWith(s)&&performance.now()-labels[k]<350),str);
}
async function enter(p,code,lan,watch) {
  await p.mouse.click(870,watch?325:190);
  if(lan) {
    await sees(p,watch?"Player · Live":"Player · Lobby");
    await p.mouse.click(260,232);
  } else {
    await sees(p,"Room code");
    for(const c of code) {
      const n=c==="0"?10:Number(c)-1;
      await p.mouse.click(722+(n%3)*138,310+Math.floor(n/3)*94);
      await delay(70);
    }
    await p.mouse.click(1150,213);
  }
}
async function clock(p) {
  return p.evaluate(()=>Math.max(-1,...Object.keys(labels).filter(k=>/^\d+:\d\d$/.test(k)&&performance.now()-labels[k]<500)
    .map(s=>s.split(":").map(Number).reduce((m,n)=>m*60+n))));
}
async function advanced(p,tick) {
  for(let i=0;i<80;i++) {
    if(await clock(p)>tick+1) return;
    await delay(150);
  }
  throw Error("Clock stopped at "+await clock(p)+" after "+tick);
}
try {
  await restart();
  for(const lan of [false,true]) {
    const mode=lan?"LAN":"WAN", port=lan?18813:18812;
    const [a,b,c]=await Promise.all([open(port),open(port),open(port)]);
    await a.mouse.click(400,190);
    await a.waitForFunction(()=>rooms.code);
    const code=await a.evaluate(()=>rooms.code);
    await enter(b,code,lan,false); await sees(b,"WAITING");
    await a.mouse.click(1090,620); await sees(b,"STEEL MILL");
    await enter(c,code,lan,true); await sees(c,"SPECTATOR");
    await advanced(c,0);
    const before=await clock(c);
    const started=Date.now();
    await restart();
    await advanced(c,before);
    assert.equal(await a.evaluate(()=>rooms.code),code,
      "Unnecessary migration after restart "+JSON.stringify(await Promise.all([a,b,c].map(p=>
        p.evaluate(()=>({host:!!rooms.code,ping:rooms.ping,restoring:rooms.restoring}))))));
    console.log("PASS",mode,"SIGKILL and restart, same room, advancing spectator after",Date.now()-started,"ms");
    const loss=Date.now(), previous=await clock(c);
    await a.evaluate(()=>{window.offline=true; connection.close();});
    await sees(b,"RECONNECTING");
    // Crash during the election. The old host must retain the same seat
    // and the replacement must receive enough state to run the simulation.
    if (lan) await restart();
    await b.waitForFunction(code=>rooms.code===code,code);
    await sees(b,"ROOM  "+code);
    await advanced(c,previous);
    assert.equal(await c.evaluate(()=>rooms.code),null);
    await a.evaluate(()=>{window.offline=false;});
    await a.waitForFunction(()=>rooms.code===null && rooms.ping>=0);
    await sees(a,"STEEL MILL");
    await advanced(a,await clock(c));
    assert(Date.now()-loss<60000);
    console.log("PASS",mode,"promotion, spectator continuity and former host rejoin after",Date.now()-loss,"ms");
    await restart();
    await advanced(c,await clock(b));
    assert.equal(await b.evaluate(()=>rooms.code),code);
    await Promise.all([a.close(),b.close(),c.close()]);
  }
  assert.deepEqual(errors,[]);
} finally {
  await browser.close();
  server?.kill();
  rmSync(state,{recursive:true,force:true});
}
