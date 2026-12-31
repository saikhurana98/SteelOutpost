"use strict";
// One ordered instanced draw for the terrain, sprites, effects and their
// color masks. The transparent UI canvas above it keeps native text shaping.
/* exported createWorldRenderer */
function createWorldRenderer(surface, sheets) {
  const gl=surface.getContext("webgl2",{alpha:false,depth:false,stencil:false,antialias:false});
  if (!gl || gl.getParameter(gl.MAX_TEXTURE_IMAGE_UNITS)<sheets.length) return null;
  if (sheets.some(s=>Math.max(s.width,s.height)>gl.getParameter(gl.MAX_TEXTURE_SIZE))) return null;
  const program=gl.createProgram();
  function compile(type,source) {
    const shader=gl.createShader(type);
    gl.shaderSource(shader,"#version 300 es\n"+source);
    gl.compileShader(shader);
    if (!gl.getShaderParameter(shader,gl.COMPILE_STATUS)) throw Error(gl.getShaderInfoLog(shader));
    gl.attachShader(program,shader);
    gl.deleteShader(shader);
  }
  compile(gl.VERTEX_SHADER,`
    uniform vec2 size;
    layout(location=0) in vec4 box;
    layout(location=1) in vec4 region;
    layout(location=2) in vec4 tint;
    layout(location=3) in vec4 params;
    out vec2 uv, pos;
    flat out vec4 color, shape;
    flat out vec2 halfBox;
    void main() {
      vec2 corner=vec2(gl_VertexID & 1, gl_VertexID >> 1);
      halfBox=box.zw*0.5;
      pos=(corner-0.5)*box.zw;
      mat2 rotate=mat2(params.z,params.w,-params.w,params.z);
      vec2 p=(box.xy+halfBox+rotate*pos)/size;
      gl_Position=vec4(p*vec2(2,-2)+vec2(-1,1),0,1);
      uv=region.xy+corner*region.zw;
      color=tint;
      shape=params;
    }`);
  // WebGL requires constant sampler indices, including on mobile Safari.
  const cases=sheets.map((_,i)=>"case "+i+": texel=texture(atlas["+i+"],uv); break;").join("\n");
  compile(gl.FRAGMENT_SHADER,`
    precision highp float;
    uniform sampler2D atlas[${sheets.length}];
    in vec2 uv, pos;
    flat in vec4 color, shape;
    flat in vec2 halfBox;
    out vec4 pixel;
    void main() {
      vec4 texel=vec4(1);
      int index=int(shape.x);
      if (index>=0) {
        switch(index) { ${cases} }
      } else if (shape.y>0.0) {
        vec2 q=abs(pos)-halfBox+shape.y;
        float d=length(max(q,0.0))+min(max(q.x,q.y),0.0)-shape.y;
        if(index==-2) d=max(d,-d-uv.x);
        texel*=clamp(0.5-d/max(fwidth(d),0.001),0.0,1.0);
      }
      pixel=texel*color;
    }`);
  gl.linkProgram(program);
  if (!gl.getProgramParameter(program,gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(program));
  gl.useProgram(program);
  gl.uniform1iv(gl.getUniformLocation(program,"atlas[0]"),Int32Array.from(sheets,(_,i)=>i));
  const size=gl.getUniformLocation(program,"size");
  gl.pixelStorei(gl.UNPACK_PREMULTIPLY_ALPHA_WEBGL,true);
  for (const [i,image] of sheets.entries()) {
    gl.activeTexture(gl.TEXTURE0+i);
    gl.bindTexture(gl.TEXTURE_2D,gl.createTexture());
    const wrap=i>=5 && i<=7 ? gl.REPEAT : gl.CLAMP_TO_EDGE;
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,wrap);
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,wrap);
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);
    gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MAG_FILTER,gl.LINEAR);
    gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,image);
  }
  gl.enable(gl.BLEND);
  gl.blendFunc(gl.ONE,gl.ONE_MINUS_SRC_ALPHA);
  const batch=new Float32Array(2048*16);
  gl.bindBuffer(gl.ARRAY_BUFFER,gl.createBuffer());
  gl.bufferData(gl.ARRAY_BUFFER,batch.byteLength,gl.DYNAMIC_DRAW);
  for(let i=0;i<4;i++) {
    gl.enableVertexAttribArray(i);
    gl.vertexAttribPointer(i,4,gl.FLOAT,false,64,i*16);
    gl.vertexAttribDivisor(i,1);
  }
  if(gl.getError()!==gl.NO_ERROR) throw Error("Texture or buffer initialization failed");
  let n=0,scale=1,dx=0,dy=0,first=true;
  function flush() {
    if(!n) return;
    gl.bufferSubData(gl.ARRAY_BUFFER,0,batch,0,n);
    gl.drawArraysInstanced(gl.TRIANGLE_STRIP,0,4,n/16);
    n=0;
    if(first && gl.getError()!==gl.NO_ERROR) throw Error("World draw failed");
    first=false;
  }
  function quad(x,y,w,h,sheet,u,v,du,dv,c,a,r=0,cos=1,sin=0) {
    if (n===batch.length) flush();
    batch[n++]=dx+x*scale; batch[n++]=dy+y*scale;
    batch[n++]=w*scale; batch[n++]=h*scale;
    batch[n++]=u; batch[n++]=v; batch[n++]=du; batch[n++]=dv;
    batch[n++]=(c>>16&255)*a/255; batch[n++]=(c>>8&255)*a/255;
    batch[n++]=(c&255)*a/255; batch[n++]=a;
    batch[n++]=sheet; batch[n++]=r*scale; batch[n++]=cos; batch[n++]=sin;
  }
  return {
    begin(width) {
      n=0; scale=1; dx=dy=0;
      gl.viewport(0,0,surface.width,surface.height);
      gl.uniform2f(size,width,720);
    },
    move(x,y){dx+=scale*x;dy+=scale*y;},
    zoom(s){scale*=s;},
    image(i,sx,sy,sw,sh,x,y,w,h,c,a) {
      const {width,height}=sheets[i];
      quad(x,y,w,h,i,sx/width,sy/height,sw/width,sh/height,c||-1,Math.min(1,Math.max(a,0)));
    },
    tile(i,x,y,w,h,size){ quad(x,y,w,h,i,x/size,y/size,w/size,h/size,-1,1); },
    rect(c,x,y,w,h,r=0,stroke=0) {
      if(w>0 && h>0) quad(x,y,w,h,stroke?-2:-1,stroke*scale,0,0,0,c,(c>>>24)/255,Math.min(r,w/2,h/2));
    },
    line(c,x,y,x2,y2,w) {
      const vx=x2-x,vy=y2-y,d=Math.hypot(vx,vy);
      quad((x+x2-d-w)/2,(y+y2-w)/2,d+w,w,-1,0,0,0,0,c,(c>>>24)/255,w/2,d?vx/d:1,d?vy/d:0);
    },
    flush
  };
}
