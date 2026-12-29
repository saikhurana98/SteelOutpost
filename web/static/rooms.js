"use strict";
globalThis.rooms = (() => {
  let Frame, Kind, instance, socket;
  const empty=new Int8Array(0);
  function notify(id,type,bytes=empty) { instance.network(id,type,bytes); }
  function emit(kind,peer=0,payload=empty,room="") {
    if (socket?.readyState !== 1) return;
    if (socket.bufferedAmount > 512000 && payload[0]===87) return;
    socket.send(Frame.encode({kind,peer,payload,room}).finish());
  }
  return {
    url: globalThis.outpostRelay ?? (location.protocol==="https:" ? "wss://" : "ws://")+location.host+"/ws",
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
        emit(code ? Kind.JOIN : Kind.CREATE,0,empty,code);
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
    close() { const ws=socket; socket=null; this.code=null; ws?.close(); }
  };
})();
