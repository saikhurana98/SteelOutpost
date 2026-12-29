import {chromium,webkit} from "playwright";
import assert from "node:assert/strict";

const url=process.env.GAME_URL||"http://127.0.0.1:8080";
const local=!!process.env.LAN;
const engine=process.env.WEBKIT ? webkit : chromium;
const browser=await engine.launch({channel:process.env.CHANNEL,headless:true});
const errors=[];
async function page() {
  const p=await browser.newPage({viewport:{width:1280,height:720}});
  p.setDefaultTimeout(12000);
  p.on("pageerror",e=>{errors.push(e); console.log(e);});
  p.on("console",m=>{if(m.type()==="error") console.log(m.text().slice(0,300));});
  await p.addInitScript(()=>{
    const NativeSocket=window.WebSocket;
    window.WebSocket=class extends NativeSocket {
      constructor(...args) { super(...args); window.lastGameSocket=this; }
    };
    // Capture what is actually painted, including ping colors.
    const draw=CanvasRenderingContext2D.prototype.fillText;
    window.labels={};
    CanvasRenderingContext2D.prototype.fillText=function(s,...args){
      window.labels[s]=[this.fillStyle,performance.now()];
      return draw.call(this,s,...args);
    };
  });
  await p.goto(url,{timeout:60000});
  await sees(p,"LEVELS");
  return p;
}
async function sees(p,s) {
  try {
    await p.waitForFunction(q=>Object.entries(labels).some(([k,[,t]])=>k.startsWith(q)&&performance.now()-t<350),s,{timeout:30000});
  } catch(e) {
    console.error("Expected",s,"saw",await p.evaluate(()=>Object.keys(labels).slice(-25)));
    throw e;
  }
}
async function click(p,x,y) {
  await p.mouse.click(x,y);
  await p.waitForTimeout(80);
}
async function team(p) {
  await click(p,640,430); await sees(p,"WATCH LIVE");
}
async function rename(p,name) {
  await click(p,1150,56);
  await p.fill("input",name);
  await p.click("button:text('Save')");
  await sees(p,name);
}
async function join(p,code,watch) {
  await click(p,870,watch?325:190);
  await sees(p,local ? "Or enter host IP" : "Room code");
  if(watch) {
    await sees(p,local ? "WATCH LIVE  •  LAN" : "WATCH LIVE  •  WAN");
    await sees(p,"WATCH LAN"); await sees(p,"WATCH WAN");
  }
  if (local) {
    await sees(p,watch ? "Host · Live" : "Host · Lobby");
    if (watch) { await click(p,260,232); return; }
    code="192.168.1.35";
  }
  for (const d of code) {
    const n=d==="."?9:d==="0"?10:Number(d)-1;
    await click(p,722+(n%3)*138,310+Math.floor(n/3)*94);
  }
  await click(p,1150,213);
}
try {
  const a=await page();
  await sees(a,"QUIT");
  console.log("Renderer",await a.evaluate(()=>outpost.renderer()));
  await click(a,640,643);
  await a.waitForSelector("#closed[open]");
  await a.click("#closed button");
  await sees(a,"LEVELS");
  await sees(a,"QUIT");
  if (engine === chromium && !local) {
    await a.waitForTimeout(750);
    await a.click("#fullscreen");
    await a.waitForSelector('#fullscreen[aria-label="Exit full screen"],#displayHelp[open]');
    if(await a.locator("#displayHelp").isVisible()) {
      await a.click("#displayHelp button");
      console.log("Browser blocked fullscreen, help dialog OK");
    } else {
      await a.keyboard.press("f");
      await a.waitForSelector('#fullscreen[aria-label="Full screen"]');
      console.log("Fullscreen button and keyboard toggle OK");
    }
    await a.waitForTimeout(200);
  }
  await click(a,640,313); await sees(a,"First Post");
  await click(a,140,250); await sees(a,"STEEL MILL");
  await a.keyboard.press("Escape"); await sees(a,"PAUSED");
  await click(a,810,495); await sees(a,"CHOOSE LEVEL");
  await click(a,100,60); await team(a);
  await rename(a,"Host");
  if(local) await a.goto(url); else await a.reload();
  await sees(a,"LEVELS"); await team(a); await sees(a,"Host");
  await click(a,400,190);
  await a.waitForFunction(()=>rooms.code);
  const code=await a.evaluate(()=>rooms.code);
  await sees(a,"PING  ");
  await sees(a,"ROOM  "+code);
  if(local) {
    await click(a,950,512);
    await a.fill("#address","999.0.0.1"); await a.click("button:text('Share on LAN')");
    assert.ok(await a.locator("#error").textContent());
    await a.fill("#address","192.168.1.35"); await a.click("button:text('Share on LAN')");
    await sees(a,"LAN  192.168.1.35");
  }
  console.log("Campaign, rename and room creation OK. Ping",await a.evaluate(()=>rooms.ping),"ms");
  const b=await page(); await team(b); await rename(b,"Guest");
  await join(b,code,false); await sees(b,"WAITING"); await sees(a,"Guest"); await sees(a,"ROOM  "+code);
  await click(b,900,202); await sees(b,"TEAM 2  (yours)");
  await click(a,1090,620); await sees(a,"STEEL MILL"); await sees(b,"STEEL MILL");
  await click(b,540,645);
  const c=await page(); await team(c); await join(c,code,true);
  await sees(c,"SPECTATOR"); await sees(c,"BLUE   3/3 BASES"); await sees(c,"PING  ");
  await c.waitForFunction(()=>Object.keys(labels).some(s=>/^0:0[2-9]|^0:[1-5][0-9]/.test(s)),null,{timeout:10000});
  assert.equal(await c.evaluate(()=>!!labels["STEEL MILL"]),false);
  console.log("Two players, team switch, late read-only spectator and live snapshots OK");
  for(const [peer,label] of [[b,"STEEL MILL"],[c,"SPECTATOR"],[a,"STEEL MILL"]]) {
    await peer.evaluate(()=>lastGameSocket.close());
    await sees(peer,"RECONNECTING");
    await peer.waitForFunction(()=>rooms.ping>=0);
    await sees(peer,label);
    assert.equal(await a.evaluate(()=>rooms.code),code);
    assert.equal(await c.evaluate(()=>!!labels["STEEL MILL"]),false);
  }
  await c.waitForFunction(()=>Object.entries(labels).some(([k,[,t]])=>/^0:(0[6-9]|[1-5]\d)/.test(k) && performance.now()-t<500));
  console.log("Player, spectator and host resumed in the same room with live snapshots");
  for(const [ms,colour] of [[99,"#83eb89"],[100,"#ffd34f"],[500,"#ffd34f"],[501,"#ff7474"]]) {
    // Keep the boundary value in place for a draw even if a live PONG arrives.
    await c.evaluate(n=>Object.defineProperty(rooms,"ping",{
      configurable:true,get:()=>n,set:()=>{}
    }),ms);
    await sees(c,"PING  "+ms+" ms");
    assert.equal(await c.evaluate(n=>labels["PING  "+n+" ms"][0],ms),colour);
  }
  await c.evaluate(()=>Object.defineProperty(rooms,"ping",{value:-1,writable:true,configurable:true}));
  await click(c,1180,650); await sees(c,"WATCH AI");
  await click(c,400,312); await sees(c,"START");
  await click(c,1080,625); await sees(c,"1×");
  await click(c,1000,643); await sees(c,"2×");
  console.log("Ping boundaries, leave, AI spectator and speed controls OK");
  if(await c.evaluate(()=>outpost.renderer()==="WebGL 2")) {
    const lost=await c.evaluate(()=>{
      const gl=document.querySelector("canvas[aria-hidden]").getContext("webgl2");
      const ext=gl.getExtension("WEBGL_lose_context");
      ext?.loseContext();
      return !!ext;
    });
    if(lost) {
      await c.waitForFunction(()=>outpost.renderer()==="Canvas 2D");
      await c.waitForTimeout(400);
      await sees(c,"2×");
      console.log("Context loss preserved live play on Canvas 2D");
    }
  }
  assert.deepEqual(errors,[]);
} finally { await browser.close(); }
