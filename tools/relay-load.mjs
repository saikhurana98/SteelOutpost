// Offline loopback benchmark. Client work stays outside the measured relay process.
import {fork} from "node:child_process";
import {once} from "node:events";
import {monitorEventLoopDelay} from "node:perf_hooks";
import {readFileSync} from "node:fs";
import {setTimeout as sleep} from "node:timers/promises";
import assert from "node:assert/strict";
import protobuf from "protobufjs";
import WebSocket from "ws";

if (process.argv[2]==="child") {
  const delay=monitorEventLoopDelay({resolution:10});
  await import("../web/server.mjs");
  let cpu, start;
  process.on("message",cmd=>{
    if(cmd==="start") {
      start=performance.now(); cpu=process.cpuUsage(); delay.enable();
      process.send("ready");
    } else {
      const elapsed=performance.now()-start, usage=process.cpuUsage(cpu);
      process.send({cpuPct:Number(((usage.system+usage.user)/elapsed/10).toFixed(2)),
        peakMiB:Number((process.resourceUsage().maxRSS/1024).toFixed(1)),
        loopP99ms:Number((delay.percentile(99)/1e6).toFixed(2))});
    }
  });
} else {
  const frame=protobuf.loadSync("target/web/relay.proto").lookupType("outpost.Frame");
  const K=frame.lookupEnum("Kind").values;
  const legacy=process.argv.includes("--legacy");
  const guests=Number(process.env.GUESTS||7);
  const ticks=Number(process.env.TICKS||300);
  assert(guests>=1 && guests<=15 && ticks>=1 && ticks<=300);
  const bytes=readFileSync(process.argv[2]);
  let at=0;
  const traces=Array.from({length:4},()=>Array.from({length:300},()=>{
    const n=bytes.readUInt32BE(at); at+=4;
    const b=bytes.subarray(at,at+n); at+=n; return b;
  }));
  const port=19877, url="127.0.0.1:"+port;
  const relay=fork(new URL(import.meta.url),["child"],{env:{...process.env,PORT:port,
    BIND:"127.0.0.1",LAN_PORT:"",PUBLIC_ORIGIN:"http://"+url}});
  const sockets=[], hosts=[];
  let delivered=0, upload=0, download=0, diffs=0;
  const pack=fields=>frame.encode(fields).finish();
  async function open(fields) {
    const ws=new WebSocket("ws://"+url+"/ws",{origin:"http://"+url});
    sockets.push(ws); await once(ws,"open");
    const reply=once(ws,"message",{signal:AbortSignal.timeout(4000)});
    ws.send(pack(fields));
    return [ws,frame.decode((await reply)[0])];
  }
  try {
    for(let i=0;i<100;i++) {
      if(relay.exitCode!==null) throw Error("Relay exited");
      try { if((await fetch("http://"+url+"/healthz")).ok) break; } catch {}
      await sleep(30);
    }
    for(const trace of traces) {
      const [host,created]=await open({kind:K.CREATE});
      assert.equal(created.fanout,true);
      hosts.push(host);
      for(let peer=1;peer<=guests;peer++) {
        const [client]=await open({kind:K.JOIN,room:created.room,patches:!legacy});
        let index=0;
        client.on("message",raw=>{
          const {kind,payload:b}=frame.decode(raw);
          if(kind===K.DATA && b[0]===83) return;
          download+=raw.length;
          const expected=trace[index++];
          if(kind===K.PATCH) {
            diffs++;
            const old=trace[index-2], output=Buffer.alloc(b.readUInt16BE(0));
            let dest=0;
            for(let i=2;i<b.length;) {
              const token=b[i++], count=(token&127)+1;
              if(token>=128) old.copy(output,dest,dest,dest+count);
              else { b.copy(output,dest,i,i+count); i+=count; }
              dest+=count;
            }
            assert.equal(dest,output.length);
            assert(output.equals(expected));
          } else assert(b.equals(expected));
          delivered++;
        });
        host.send(pack({kind:K.DATA,peer,payload:Buffer.from("S")}));
      }
    }
    await sleep(100);
    relay.send("start"); await once(relay,"message");
    const start=performance.now();
    for(let tick=0;tick<ticks;tick++) {
      for(const [r,host] of hosts.entries()) for(let peer=1;peer<=(legacy?guests:1);peer++) {
        const raw=pack({kind:legacy?K.DATA:K.SNAPSHOT,peer:legacy?peer:0,payload:traces[r][tick]});
        upload+=raw.length; host.send(raw);
      }
      await sleep(Math.max(0,start+(tick+1)*100-performance.now()));
    }
    relay.send("stats");
    const [stats]=await once(relay,"message");
    assert.equal(delivered,ticks*guests*4);
    const mbps=n=>Number((n*8/(ticks*100000)).toFixed(3));
    console.log(JSON.stringify({legacy,guests,ticks,delivered,diffs,ingressMbps:mbps(upload),
      egressMbps:mbps(download),...stats}));
  } finally {
    for(const ws of sockets) ws.terminate();
    relay.kill();
  }
}
