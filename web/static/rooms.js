"use strict";
globalThis.rooms = (() => {
  let Frame, Kind, instance, socket, directory, listingTimer, watchNext=false;
  const native = location.protocol==="outpost:";
  const wan = globalThis.outpostRelay ?? (globalThis.localGames ? "wss://steeloutpost.makesomething.in/ws" :
    (location.protocol==="https:" ? "wss://" : "ws://")+location.host+"/ws");
  const lanDialog=document.querySelector("#lan");
  const address=document.querySelector("#address");
  const error=document.querySelector("#error");
  function choose(host) {
    if(host!=="steeloutpost.local" && !/^(?:10[.]|192[.]168[.]|172[.](?:1[6-9]|2[0-9]|3[01])[.]|127[.])/.test(host)) {
      error.textContent="Use a private IPv4 address."; return;
    }
    if(host!=="steeloutpost.local" && (host.split(".").length!==4 ||
       host.split(".").some(s=>!/^(0|[1-9][0-9]{0,2})$/.test(s) || Number(s)>255))) {
      error.textContent="Check the four numbers in the IP."; return;
    }
    lanDialog.close();
    if(native) {
      rooms.lan=true;
      rooms.url="ws://"+host+":8089/ws";
      if(watchNext) instance.watchMenu();
    } else {
      location.assign("http://"+host+":8089/"+(watchNext ? "?watch" : "?lan"));
    }
  }
  lanDialog.onsubmit=e=>{e.preventDefault(); choose(address.value.trim());};
  document.querySelector("#auto").onclick=()=>choose("steeloutpost.local");
  document.querySelector("#dismiss").onclick=()=>lanDialog.close();
  const empty=new Int8Array(0);
  function notify(id,type,bytes=empty) { instance.network(id,type,bytes); }
  function emit(kind,peer=0,payload=empty,room="") {
    if (socket?.readyState !== 1) return;
    if (socket.bufferedAmount > 512000 && payload[0]===87) return;
    socket.send(Frame.encode({kind,peer,payload,room}).finish());
  }
  return {
    lan:!!globalThis.localGames,
    url: globalThis.localGames ? "ws://"+location.host+"/ws" : wan,
    select(local, watch=false) {
      watchNext=watch;
      if(local) {
        error.textContent=""; lanDialog.showModal();
      } else if(!native && globalThis.localGames) {
        location.assign("https://steeloutpost.makesomething.in/"+(watchNext ? "?watch" : "?wan"));
      } else {
        this.lan=false; this.url=wan;
        if(watchNext) queueMicrotask(()=>instance.watchMenu());
      }
    },
    browse(watching) {
      if(!this.lan) return;
      this.close();
      const ws=directory=new WebSocket(this.url);
      ws.binaryType="arraybuffer";
      const ask=()=>{ if(ws.readyState===1) ws.send(Frame.encode({kind:Kind.BROWSE}).finish()); };
      ws.onopen=()=>{if(directory===ws){ ask(); listingTimer=setInterval(ask,2000); }};
      ws.onmessage=e=>{
        if(directory!==ws) return;
        const msg=Frame.decode(new Uint8Array(e.data));
        if(msg.kind!==Kind.LISTING) return;
        instance.listing("","");
        for(const m of msg.matches) if(watching || !m.playing)
          instance.listing(m.code,m.name+(m.playing ? " · Live" : " · Lobby"));
      };
      ws.onclose=()=>{if(directory===ws){clearInterval(listingTimer);instance.listing("","");}};
    },
    playing(on) { if(this.lan) emit(on ? Kind.STARTED : Kind.WAITING); },
    code:null, ping:-1,
    async init(game) {
      instance=game;
      const schema=await (await fetch("relay.proto")).text();
      Frame=protobuf.parse(schema).root.lookupType("outpost.Frame");
      Kind=Frame.lookupEnum("Kind").values;
    },
    connect(code) {
      this.close();
      const ws=socket=new WebSocket(this.url);
      ws.binaryType="arraybuffer";
      let sequence=0, timer;
      const probes=new Map();
      const probe=()=>{
        if(socket!==ws || ws.readyState!==1) return;
        probes.set(++sequence,performance.now());
        if(probes.delete(sequence-4)) this.ping=-1;
        ws.send(Frame.encode({kind:Kind.PING,sequence}).finish());
      };
      this.ping=-1;
      ws.onopen=()=>{
        if(socket!==ws) return;
        ws.send(Frame.encode({kind:code ? Kind.JOIN : Kind.CREATE,room:code,name:outpost.name()}).finish());
        probe();
        timer=setInterval(probe,2000);
      };
      ws.onmessage=e=>{
        if(socket!==ws) return;
        const msg=Frame.decode(new Uint8Array(e.data));
        switch(msg.kind) {
          case Kind.PONG:
            if(probes.has(msg.sequence)) {
              this.ping=Math.round(performance.now()-probes.get(msg.sequence));
              probes.delete(msg.sequence);
            }
            break;
          case Kind.CREATED: this.code=msg.room; notify(0,0); break;
          case Kind.CONNECTED: notify(msg.peer,1); break;
          case Kind.DATA: notify(msg.peer,2,new Int8Array(msg.payload)); break;
          case Kind.LEFT: notify(msg.peer,3); break;
        }
      };
      ws.onclose=()=>{ clearInterval(timer); if(socket===ws){ this.ping=-2; this.code=null; socket=null; notify(0,4); } };
    },
    send(id,bytes) { emit(Kind.DATA,id,new Uint8Array(bytes)); },
    drop(id) { emit(Kind.DROP,id); },
    close() { clearInterval(listingTimer); directory?.close(); directory=null; const ws=socket; socket=null; this.code=null; ws?.close(); }
  };
})();
