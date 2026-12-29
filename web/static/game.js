"use strict";
const canvas = document.querySelector("canvas");
const ctx = canvas.getContext("2d", {alpha:true});
const surface=document.createElement("canvas");
surface.setAttribute("aria-hidden","true");
surface.style.pointerEvents="none";
surface.hidden=true;
canvas.before(surface);
let gpu,layer,paint,closedGame=false;
function fallback(error) {
  console.warn("Using Canvas 2D",error);
  gpu=layer=null;
  surface.hidden=true;
}
surface.addEventListener("webglcontextlost",()=>fallback("WebGL context lost"));
const statusLine = document.querySelector("#status");
const dialog = document.querySelector("dialog");
const input = dialog.querySelector("input");
const sheets = [], patterns = [], sounds = [], tinted = new Map();
const images = ["units","units_t","world","world_t","fx","ground0","ground1","ground2","menu","units2","units2_t"];
const audioNames = ["click","shot","rocket","boom","built","win","lose","error"];
let audio, api, width, scale, previous;

function size() {
  const box = canvas.parentElement.getBoundingClientRect();
  scale = Math.min(box.height / 720, box.width / 1100);
  width = Math.min(1780, box.width / scale);
  canvas.style.width = width * scale + "px";
  canvas.style.height = 720 * scale + "px";
  const resolution = Math.min(2, scale * devicePixelRatio);
  canvas.width = Math.round(width * resolution);
  canvas.height = Math.round(720 * resolution);
  surface.width=canvas.width; surface.height=canvas.height;
  surface.style.width=canvas.style.width; surface.style.height=canvas.style.height;
  ctx.setTransform(canvas.width / width, 0, 0, canvas.height / 720, 0, 0);
  ctx.lineCap = "round";
  ctx.textBaseline = "middle";
}
new ResizeObserver(size).observe(canvas.parentElement);
size();

// Cache only the visible sprite rectangles. Eight full sets of atlases are too large on phones.
function tintSprite(sh, sx, sy, sw, shh, tint) {
  const key = [sh,sx,sy,sw,shh,tint].join("/");
  let img = tinted.get(key);
  if (img) return img;
  img = document.createElement("canvas");
  img.width = sw; img.height = shh;
  const g = img.getContext("2d", {willReadFrequently:true});
  g.drawImage(sheets[sh],sx,sy,sw,shh,0,0,sw,shh);
  const pixels = g.getImageData(0,0,sw,shh), p = pixels.data;
  const r = (tint>>16 & 255)/255, green = (tint>>8 & 255)/255, b = (tint & 255)/255;
  for (let i=0;i<p.length;i+=4) { p[i]*=r; p[i+1]*=green; p[i+2]*=b; }
  g.putImageData(pixels,0,0);
  if (tinted.size >= 750) tinted.delete(tinted.keys().next().value);
  tinted.set(key,img);
  return img;
}
function read(k, fallback) {
  try { return localStorage.getItem("steel."+k) ?? fallback; } catch { return fallback; }
}
function save(k,v) { try { localStorage.setItem("steel."+k,v); } catch {} }
dialog.querySelector("form").onsubmit = () => save("name",input.value.trim() || "Player");
document.querySelector("#cancel").onclick = () => dialog.close();
globalThis.outpost = {
  renderer() {return gpu ? "WebGL 2" : "Canvas 2D";},
  quit() {
    closedGame=true;
    rooms.close();
    audio?.close().catch(()=>{});
    if (inFullscreen()) (document.exitFullscreen||document.webkitExitFullscreen).call(document);
    full.hidden=true;
    canvas.hidden=surface.hidden=true;
    document.querySelector("#closed").showModal();
    if (window.opener) window.close();
  },
  beginWorld() {
    if (!gpu) return;
    ctx.clearRect(0,0,width,720);
    layer=gpu;
    layer.begin(width);
  },
  endWorld() {
    if (!layer) return;
    try { layer.flush(); } catch (error) { fallback(error); }
    layer=null;
  },
  load(k,d) { return Number(read(k,d)) | 0; }, save,
  name() { return read("name","Player"); },
  rename() { input.value = this.name(); dialog.showModal(); input.select(); },
  sound(id,vol) {
    if (!sounds[id] || audio?.state !== "running") return;
    const source=audio.createBufferSource(), gain=audio.createGain();
    source.buffer=sounds[id]; gain.gain.value=vol;
    source.connect(gain).connect(audio.destination); source.start();
  },
  color(c) { paint=c; if (layer) return; ctx.fillStyle=ctx.strokeStyle="rgba("+(c>>16 & 255)+","+(c>>8 & 255)+","+(c & 255)+","+(c>>>24)/255+")"; },
  rect(x,y,w,h) { if(layer) return layer.rect(paint,x,y,w,h); ctx.fillRect(x,y,w,h); },
  rrect(x,y,w,h,r) { if(layer) return layer.rect(paint,x,y,w,h,r); ctx.beginPath(); ctx.roundRect(x,y,w,h,r); ctx.fill(); },
  circle(x,y,r) { if(layer) return layer.rect(paint,x-r,y-r,r*2,r*2,r); ctx.beginPath(); ctx.arc(x,y,r,0,2*Math.PI); ctx.fill(); },
  ring(x,y,r,w) { if(layer) { const d=r+w/2; return layer.rect(paint,x-d,y-d,d*2,d*2,d,w); } ctx.lineWidth=w; ctx.beginPath(); ctx.arc(x,y,r,0,2*Math.PI); ctx.stroke(); },
  line(x,y,x2,y2,w) { if(layer) return layer.line(paint,x,y,x2,y2,w); ctx.lineWidth=w; ctx.beginPath(); ctx.moveTo(x,y); ctx.lineTo(x2,y2); ctx.stroke(); },
  poly(xy) { ctx.beginPath(); for(let i=0;i<xy.length;i+=2) ctx.lineTo(xy[i],xy[i+1]); ctx.fill(); },
  text(s,x,y,z,a,m) {
    ctx.font="bold "+z+"px Arial, sans-serif"; ctx.textAlign=["left","center","right"][a];
    ctx.fillText(s,x,y+z*.045,m);
  },
  img(sh,sx,sy,sw,h,x,y,w,dh,tint,alpha) {
    if (w<=0 || dh<=0 || sw<1 || h<1) return;
    if(layer) return layer.image(sh,sx,sy,sw,h,x,y,w,dh,tint,alpha);
    ctx.globalAlpha=Math.min(1,Math.max(0,alpha));
    if (tint) ctx.drawImage(tintSprite(sh,sx,sy,sw,h,tint),x,y,w,dh);
    else ctx.drawImage(sheets[sh],sx,sy,sw,h,x,y,w,dh);
    ctx.globalAlpha=1;
  },
  tile(sh,x,y,w,h,size) {
    if(layer) return layer.tile(sh,x,y,w,h,size);
    const p=patterns[sh] ??= ctx.createPattern(sheets[sh],"repeat");
    p.setTransform(new DOMMatrix().scale(size/sheets[sh].width,size/sheets[sh].height));
    ctx.fillStyle=p; ctx.fillRect(x,y,w,h);
  },
  push(){ctx.save();}, pop(){ctx.restore();}, move(x,y){layer?.move(x,y);ctx.translate(x,y);},
  zoom(s){layer?.zoom(s);ctx.scale(s,s);}, turn(r){ctx.rotate(r);}
};

function fail(e) {
  console.error(e);
  statusLine.hidden=false;
  statusLine.textContent="Could not run Steel Outpost. Use a browser with WebAssembly GC and reload. "+e.message;
}
function frame(now) {
  if(closedGame) return;
  try {
    const hide = standalone || !api.showDisplayButton();
    if(full.hidden !== hide) full.hidden = hide;
    api.frame(previous ? (now-previous)/1000 : 0, width);
    previous=now;
    requestAnimationFrame(frame);
  } catch(e) { fail(e); }
}
for (const [action,event] of ["pointerdown","pointermove","pointerup","pointercancel"].entries()) {
  canvas.addEventListener(event,e=>{
    if (!api || (action===1 && !canvas.hasPointerCapture(e.pointerId))) return;
    e.preventDefault();
    if (action===0) {
      canvas.setPointerCapture(e.pointerId);
      if (audio?.state==="suspended") audio.resume();
    }
    const box=canvas.getBoundingClientRect();
    api.pointer(action,e.pointerId,(e.clientX-box.left)*width/box.width,(e.clientY-box.top)*720/box.height);
  });
}
canvas.onwheel=e=>{ e.preventDefault(); api?.wheel(e.deltaY>0 ? .88 : 1.14); };
canvas.oncontextmenu=e=>e.preventDefault();
const closedScreen=document.querySelector("#closed");
closedScreen.addEventListener("cancel",event=>event.preventDefault());
closedScreen.querySelector("button").onclick=()=>location.reload();
const full=document.querySelector("#fullscreen");
const standalone=location.protocol==="outpost:" || navigator.standalone ||
  matchMedia("(display-mode: standalone)").matches;
function inFullscreen() { return !!(document.fullscreenElement || document.webkitFullscreenElement); }
function refreshDisplay() {
  const on=inFullscreen(), text=on ? "Exit full screen" : "Full screen";
  full.title=text+" (F)";
  full.setAttribute("aria-label",text);
  full.querySelector("span").textContent=text;
  full.querySelector("path").setAttribute("d",on
    ? "M7 1v6H1 M13 1v6h6 M1 13h6v6 M19 13h-6v6"
    : "M2 8V2h6 M12 2h6v6 M2 12v6h6 M18 12v6h-6");
  requestAnimationFrame(size);
}
async function toggleDisplay() {
  if(standalone) return;
  const root=document.documentElement;
  try {
    if(inFullscreen()) {
      await (document.exitFullscreen || document.webkitExitFullscreen).call(document);
    } else {
      await (root.requestFullscreen || root.webkitRequestFullscreen).call(root);
      if (matchMedia("(pointer:coarse)").matches) {
        try { await screen.orientation.lock("landscape"); } catch {}
      }
    }
  } catch {
    const help=document.querySelector("#displayHelp");
    help.querySelector("p").textContent=/iPhone|iPad|iPod/.test(navigator.userAgent) ||
      navigator.platform==="MacIntel" && navigator.maxTouchPoints>1 ?
      "In Safari, tap Share, then Add to Home Screen. Open Steel Outpost from the new icon and turn your device sideways." :
      "This browser blocked full screen. Open the game in its own tab or use your browser’s full screen command.";
    if(!help.open) help.showModal();
  }
}
full.addEventListener("click",toggleDisplay);
document.addEventListener("fullscreenchange",refreshDisplay);
document.addEventListener("webkitfullscreenchange",refreshDisplay);
refreshDisplay();
document.addEventListener("keydown",e=>{
  if(closedGame || !api || e.repeat || e.altKey || e.ctrlKey || e.metaKey || document.querySelector("dialog[open]")) return;
  if(e.key.toLowerCase()==="f") { e.preventDefault(); toggleDisplay(); }
  if(e.key==="Escape" && !inFullscreen()) api.back();
});
document.addEventListener("visibilitychange",()=>{ if (document.hidden) api?.sleep(); previous=0; });

async function boot() {
  const wasm = location.protocol === "outpost:" ? await (await fetch("classes.wasm")).arrayBuffer() : "classes.wasm";
  const module = TeaVM.wasmGC.load(wasm);
  await Promise.all(images.map(async(n,i)=>{
    const img=new Image(); img.src="assets/"+n+".webp"; await img.decode(); sheets[i]=img;
  }));
  if (!new URLSearchParams(location.search).has("canvas2d")) {
    try {
      gpu=createWorldRenderer(surface,sheets);
      surface.hidden=!gpu;
    } catch(error) { fallback(error); }
  }
  if (globalThis.AudioContext) {
    audio=new AudioContext();
    audioNames.forEach(async(n,i)=>{
      try { sounds[i]=await audio.decodeAudioData(await (await fetch("audio/"+n+".wav")).arrayBuffer()); }
      catch(e) { console.warn(n,e); }
    });
  }
  const game=(await module).exports;
  await rooms.init(game);
  game.main([]);
  if (location.search==="?lan" || location.search==="?wan") game.teamMenu();
  if (location.search==="?watch") game.watchMenu();
  api=game;
  statusLine.hidden=true;
  requestAnimationFrame(frame);
}
boot().catch(fail);
