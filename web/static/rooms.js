"use strict";
globalThis.rooms = (() => {
  let Frame, Kind, instance, socket, directory, listingTimer, retry, probeTimer, deadline;
  const url = globalThis.outpostRelay ?? (location.protocol==="https:" ? "wss://" : "ws://")+location.host+"/ws";
  const lanDialog=document.querySelector("#lan");
  const address=document.querySelector("#address");
  const error=document.querySelector("#error");
  function choose(host) {
    if(!/^(?:10[.]|192[.]168[.]|172[.](?:1[6-9]|2[0-9]|3[01])[.]|127[.])/.test(host)) {
      error.textContent="Use a private IPv4 address."; return;
    }
    if((host.split(".").length!==4 ||
       host.split(".").some(s=>!/^(0|[1-9][0-9]{0,2})$/.test(s) || Number(s)>255))) {
      error.textContent="Check the four numbers in the IP."; return;
    }
    lanDialog.close();
    rooms.address=host;
    if(socket?.readyState===1) socket.send(Frame.encode({kind:Kind.ADDRESS,address:host}).finish());
  }
  lanDialog.onsubmit=e=>{e.preventDefault(); choose(address.value.trim());};
  document.querySelector("#dismiss").onclick=()=>lanDialog.close();
  const empty=new Int8Array(0);
  function notify(id,type,bytes=empty) { instance.network(id,type,bytes); }
  function emit(kind,peer=0,payload=empty,room="") {
    if (socket?.readyState !== 1 || rooms.restoring) return;
    if (socket.bufferedAmount > 512000 && payload[0]===87) return;
    socket.send(Frame.encode({kind,peer,payload,room}).finish());
  }
  return {
    lan:location.search==="?lan" || (!!globalThis.localGames && location.search!=="?wan"),
    url, address:null,
    editAddress() {
      address.value=this.address || "";
      error.textContent="";
      lanDialog.showModal();
    },
    browse(watching) {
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
          instance.listing(m.code+"@"+m.address,m.name+(m.playing ? " · Live" : " · Lobby"));
      };
      ws.onclose=()=>{if(directory===ws){clearInterval(listingTimer);instance.listing("","");}};
    },
    playing(on) { this.live=on; emit(on ? Kind.STARTED : Kind.WAITING); },
    code:null, ping:-1,
    async init(game) {
      instance=game;
      const schema=await (await fetch("relay.proto")).text();
      Frame=protobuf.parse(schema).root.lookupType("outpost.Frame");
      Kind=Frame.lookupEnum("Kind").values;
    },
    connect(code) {
      this.close();
      this.live=false;
      this.fanout=false; this.migration=false; this.restoring=false;
      this.address=globalThis.outpostIP || null;
      let ticket="", until=0, away=false, hosting=!code;
      const finish=()=>{
        clearTimeout(retry); clearTimeout(deadline); clearInterval(probeTimer);
        const old=socket; socket=null; old?.close();
        this.ping=-2; this.code=null; notify(0,4);
      };
      const open=()=>{
        const ws=socket=new WebSocket(this.url);
        ws.binaryType="arraybuffer";
        let sequence=0;
        const probes=new Map();
        const probe=()=>{
          if(socket!==ws || ws.readyState!==1) return;
          probes.set(++sequence,performance.now());
          if(probes.delete(sequence-4)) { ws.close(); return; }
          ws.send(Frame.encode({kind:Kind.PING,sequence}).finish());
        };
        this.ping=-1;
        ws.onopen=()=>{
          if(socket!==ws) return;
          const byIP=code.includes(".");
          if(ticket) ws.send(Frame.encode({kind:Kind.RESUME,ticket}).finish());
          else ws.send(Frame.encode({kind:code ? Kind.JOIN : Kind.CREATE,resumable:true,migration:true,patches:true,room:byIP ? "" : code,
            address:byIP ? code : this.address,name:outpost.name()}).finish());
          if(!ticket && this.live) emit(Kind.STARTED);
          probe();
          probeTimer=setInterval(probe,2000);
        };
        ws.onmessage=e=>{
          if(socket!==ws) return;
          const msg=Frame.decode(new Uint8Array(e.data));
          if(msg.ticket) ticket=msg.ticket;
          if(msg.kind===Kind.CREATED || msg.kind===Kind.RESUMED || msg.kind===Kind.PROMOTE) {
            this.fanout=!!msg.fanout;
            this.migration=!!msg.migration;
          }
          switch(msg.kind) {
            case Kind.PROMOTE:
              hosting=true; away=false; this.ping=-1; this.live=true;
              this.code=msg.room; this.address=globalThis.outpostIP || msg.address || null;
              if(globalThis.outpostIP) ws.send(Frame.encode({kind:Kind.ADDRESS,address:this.address}).finish());
              notify(msg.peer,6,new Int8Array(msg.payload));
              break;
            case Kind.SEAT: notify(msg.peer,8,new Int8Array(msg.payload)); break;
            case Kind.DEMOTE:
              hosting=false; this.live=false; this.code=null;
              notify(0,7); break;
            case Kind.RESUMED:
              this.restoring=false;
              until=0; clearTimeout(deadline); away=false; this.ping=-1;
              if(hosting) emit(this.live ? Kind.STARTED : Kind.WAITING);
              break;
            case Kind.HOST_AWAY: away=true; this.ping=-4; break;
            case Kind.HOST_BACK: away=false; this.ping=-1; break;
            case Kind.PONG:
              if(probes.has(msg.sequence)) {
                if(!away && !until) this.ping=Math.round(performance.now()-probes.get(msg.sequence));
                probes.delete(msg.sequence);
              }
              break;
            case Kind.CREATED: this.code=msg.room; this.address=msg.address || this.address; notify(0,0); break;
            case Kind.CONNECTED: notify(msg.peer,1); break;
            case Kind.DATA: notify(msg.peer,2,new Int8Array(msg.payload)); break;
            case Kind.PATCH: notify(0,5,new Int8Array(msg.payload)); break;
            case Kind.LEFT: notify(msg.peer,3); break;
          }
        };
        ws.onclose=event=>{
          if(socket!==ws) return;
          clearInterval(probeTimer);
          if(!ticket || [1000,1003,1008].includes(event.code)) return finish();
          if(!until) {
            until=Date.now()+60000;
            deadline=setTimeout(finish,60000);
          }
          if(Date.now()>=until) return finish();
          this.ping=-4; this.restoring=true;
          retry=setTimeout(open,1000);
        };
      };
      open();
    },
    checkpoint(bytes) { emit(Kind.CHECKPOINT,0,new Uint8Array(bytes)); },
    snapshot(bytes) {
      if (!this.fanout) return false;
      emit(Kind.SNAPSHOT,0,new Uint8Array(bytes));
      return true;
    },
    send(id,bytes) { emit(Kind.DATA,id,new Uint8Array(bytes)); },
    drop(id) { emit(Kind.DROP,id); },
    close() {
      clearTimeout(retry); clearTimeout(deadline); clearInterval(probeTimer);
      clearInterval(listingTimer); directory?.close(); directory=null;
      if(socket?.readyState===1) emit(Kind.LEAVE);
      const ws=socket; socket=null; this.code=null; ws?.close();
    }
  };
})();
