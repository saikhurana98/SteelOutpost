# Renders every picture of the game. Needs: gcc, numpy, pillow. Output: assets/*.png|webp and core/Art.java
import ctypes
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0,'art'); os.system('gcc -O3 -march=native -ffast-math -fopenmp -shared -fPIC -o /tmp/render.so art/render.c -lm')
from preview import F, L, spr

os.makedirs('assets',exist_ok=True); os.makedirs('art/png',exist_ok=True)
rng=np.random.default_rng(5); S=[]   # name,base,tint,offx,offy,scale,atlas
def add(id,ang,ph,px,box,ss,atlas,soft=1.0):
    b,t=spr(id,ang,ph,px,box,ss,soft); bb=Image.fromarray(np.where(np.array(b)[...,3]>5,255,0).astype(np.uint8)).getbbox()
    S.append([b.crop(bb),t.crop(bb),bb[0]/px-box[2],bb[1]/px-box[3],px,atlas])
D=[i*2*math.pi/16 for i in range(16)]
for ty in range(4):
    for a in D:
        for ph in [-1,.0001,math.pi/2,math.pi,math.pi*1.5]: add(ty,a,ph,1.7,(66,66,26,40),3,0)
for a in D: add(4,a,-1,2.0,(120,110,50,60),3,0)
for a in D: add(5,a,-1,1.7,(190,180,75,95),3,0)
for a in D: add(17,a,-1,2.0,(72,72,36,38),3,0)
for i in range(7): add(10+i,0,-1,2.1,(250,270,90,175) if i==0 else (90,80,32,45) if i==6 else (190,170,60,110),3,1)
for i in range(12): add(20+i,0,-1,2.0,(130,120,45,75),3,1)
for i in range(12): add(40+i,0,-1,2.0,(56,48,22,28),3,1)
for i in range(3): add(60+i,.35 if i==0 else 0,-1,2.4,(60,66,28,46),4,1,.6)
for ty in (70,71):
    for a in D:
        for ph in [-1,.0001,math.pi/2,math.pi,math.pi*1.5]: add(ty,a,ph,1.7,(84,80,36,48),3,2)
for a in D: add(72,a,-1,1.9,(130,130,52,74),3,2)
for a in D: add(73,a,-1,1.9,(110,100,55,58),3,2,0)
print('sprites',len(S))
def pack(items,W):
    order=sorted(range(len(items)),key=lambda i:-items[i][1]); x=y=rowh=0; pos=[None]*len(items)
    for i in order:
        w,h=items[i][0]+2,items[i][1]+2
        if x+w>W: x=0; y+=rowh; rowh=0
        pos[i]=(x+1,y+1); x+=w; rowh=max(rowh,h)
    return pos,y+rowh
rec=[None]*len(S)
def bleed(im): # colour under transparent pixels, avoids dark edges when scaled
    a=np.array(im).astype(np.float32); al=a[...,3:4]/255; pre=np.dstack([a[...,:3]*al,al]); 
    bl=pre
    for _ in range(2): bl=(bl+np.roll(bl,1,0)+np.roll(bl,-1,0)+np.roll(bl,1,1)+np.roll(bl,-1,1))/5
    m=(a[...,3]<1)&(bl[...,3]>1e-4); a[m,:3]=(bl[...,:3]/np.maximum(bl[...,3:4],1e-4))[m]; return Image.fromarray(np.clip(a,0,255).astype(np.uint8))
for at,n,W in ((0,'units',2048),(1,'world',2048),(2,'units2',2048)):
    idx=[i for i in range(len(S)) if S[i][5]==at]; pos,H=pack([S[i][0].size for i in idx],W); H=(H+3)//4*4
    A=Image.new('RGBA',(W,H)); T=Image.new('RGBA',(W,H))
    for k,i in enumerate(idx): A.paste(S[i][0],pos[k]); T.paste(S[i][1],pos[k]); rec[i]=(at,*pos[k],*S[i][0].size,S[i][2],S[i][3],S[i][4])
    for im,suf in ((A,''),(T,'_t')): im=bleed(im); im.save(f'art/png/{n}{suf}.png'); im.save(f'assets/{n}{suf}.webp',quality=88,alpha_quality=92,method=5); print(n+suf,im.size)
data=';'.join(','.join(str(round(v,2)) for v in r) for r in rec)

# ------------------------------------------------ tileable noise
def pn(n,lo,hi,sx=1,sy=1):
    f=np.fft.fft2(rng.standard_normal((n,n))); k=np.hypot(np.fft.fftfreq(n)[:,None]*n*sy,np.fft.fftfreq(n)[None]*n*sx); f*=np.exp(-(np.log(np.maximum(k,.01)/math.sqrt(lo*hi))/math.log(hi/lo+1e-6)*2)**2); r=np.fft.ifft2(f).real; return r/r.std()
def mix(a,b,t): return np.array(a)*(1-t[...,None])+np.array(b)*t[...,None]
sm=lambda x:np.clip(x,0,1)**2*(3-2*np.clip(x,0,1)); N=768
big,mid,fin,bl=pn(N,2,6),pn(N,8,24),pn(N,60,180),pn(N,60,200,2.2,.5)
g=mix((86,112,56),(112,134,70),sm(.5+.3*big+.12*mid)); g+= (bl*7+fin*4)[...,None]; g=mix(g,(128,126,78),sm(mid*.5+big*.4-.75)*.55) if 0 else g*(1)+((np.array((128,120,74))-g)*(sm(mid*.45+big*.35-.55)*.5)[...,None])
f=pn(N,150,330); g[(f>3.35)&(mid>0)]=(232,220,140); G0=g
yy,xx=np.mgrid[0:N,0:N]/N*2*np.pi; w=np.sin(yy*26+np.sin(xx*2)*2.2+mid*.55)*.5
s=mix((205,172,116),(222,194,140),sm(.5+.28*big+.1*mid)); s+=(w*7+fin*3.4)[...,None]; s+=((np.array((176,142,94))-s)*(sm(mid*.5-big*.3-.7)*.4)[...,None]); G1=s
n=mix((214,226,236),(240,245,249),sm(.5+.3*big+.16*mid)); n+=(fin*2.6+np.roll(mid,3,1)*2-mid*2)[...,None]; n+=((np.array((168,176,164))-n)*(sm(mid*.5+big*.45-1.0)*.5)[...,None]); G2=n
for i,a in enumerate((G0,G1,G2)):
    im=Image.fromarray(np.clip(a,0,255).astype(np.uint8)); im.save(f'art/png/ground{i}.png'); im.save(f'assets/ground{i}.webp',quality=82,method=5)

# ------------------------------------------------ effects and buttons sheet, 1024 wide
E=Image.new('RGBA',(1024,1024)); fxr={}
def put(name,im,x,y): E.paste(im,(x,y)); fxr[name]=(x,y,im.width,im.height)
def nz(n,lo,hi,m=512): return pn(m,lo,hi)[:n,:n]
def grid(n): y,x=np.mgrid[0:n,0:n]; return (x+.5)/n*2-1,(y+.5)/n*2-1
def rgba(c,a): return Image.fromarray(np.dstack([np.clip(c,0,255),np.clip(a*255,0,255)]).astype(np.uint8))
x,y=grid(128); r=np.hypot(x,y); n1,n2=nz(128,8,26),nz(128,24,70)
for i in range(16):
    t=i/15; R=.42+.42*(1-(1-t)**2.4); q=n1*.085+n2*.03; de=sm((R-r+q*(.55+t*.8))/(.34+.1*t)); heat=de*(1.12-1.55*t)+q*1.5*(1-t*.6)+.35*(1-r/R)*(1-t)-.04
    ramp=np.array([(34,30,28),(70,58,50),(190,60,16),(250,140,30),(255,222,120),(255,252,230)],float); h=np.clip(heat,0,1)*5; k=np.minimum(h.astype(int),4); fr=(h-k)[...,None]; c=ramp[k]*(1-fr)+ramp[k+1]*fr
    put(f'boom{i}',rgba(c,de*(1-max(0,(t-.45)/.55)**1.4)*.96),(i%8)*128,(i//8)*128)
x,y=grid(64); r=np.hypot(x,y)
for i in range(4): q=nz(64,10,30); de=sm((.72-r+q*.13)/.6); put(f'smoke{i}',rgba(np.dstack([190+q*16]*3),de*.75),i*64,256)
x6,y6=grid(64)
for i in range(8):
    q=np.roll(pn(256,8,26),-i*17,0)[:96,:64]; yy2,xx2=np.mgrid[0:96,0:64]; X=(xx2+.5)/32-1; Y=1-(yy2+.5)/96; w=.62*(1-Y)**.8*np.minimum(1,Y*7+.45); de=sm((w-np.abs(X+q*.10*Y*2)+q*.09)/.32); h=np.clip(de*(1.25-Y*.95),0,1)*3; ra=np.array([(170,40,10),(245,110,20),(255,200,70),(255,245,190)],float); k=np.minimum(h.astype(int),2); fr=(h-k)[...,None]
    put(f'fire{i}',rgba(ra[k]*(1-fr)+ra[k+1]*fr,de*.95),256+i*64,256)
an=np.arctan2(y,x); st=sm((.95*np.abs(np.cos(an*2.5))**3*.75+.22-r)/.25); put('flash',rgba(mix((255,170,50),(255,250,215),sm(1.1-r*2.2)),st),0,320)
xx3,yy3=grid(128); r3=np.hypot(xx3,yy3); put('glow',rgba(np.full((128,128,3),255.),np.clip(1-r3,0,1)**2),0,384)
q=nz(128,8,30); put('scorch',rgba(np.full((128,128,3),26.),sm((.78-r3+q*.13)/.7)*.62),128,384)
x,y=grid(160); r=np.hypot(x,y)
cols=[((139,117,80),(60,82,42)),((186,148,100),(158,122,80)),((186,190,190),(170,188,204))]
for i,(rd,ud) in enumerate(cols):
    q=nz(160,6,26); f2=nz(160,40,120); put(f'road{i}',rgba(np.array(rd,float)+(f2*5+q*4)[...,None],sm((.80-r+q*.10)/.55)*.80),i*160,512)
    q=nz(160,6,26); put(f'under{i}',rgba(np.array(ud,float)+(f2*6)[...,None],sm((.86-r+q*.08)/.38)*.92),480+i*160,512)
# metal buttons, nine-slice, corner 20
def plate(top,bot,edge,hi,rv=True,n=64):
    k=4; m=n*k; a=np.linspace(0,1,m)[:,None,None]; c=np.array(top)*(1-a)+np.array(bot)*a; c=np.repeat(c,m,1)+rng.normal(0,2.2,(m,1,1)); im=Image.fromarray(np.clip(c,0,255).astype(np.uint8)).convert('RGBA'); 
    ma=Image.new('L',(m,m),0); ImageDraw.Draw(ma).rounded_rectangle((k,k,m-k-1,m-3*k),11*k,fill=255); o=Image.new('RGBA',(m,m)); d=ImageDraw.Draw(o); d.rounded_rectangle((k,3*k,m-k-1,m-1),11*k,fill=(8,11,8,150)); o.paste(im,(0,0),ma)
    d=ImageDraw.Draw(o); d.rounded_rectangle((k,k,m-k-1,m-3*k),11*k,outline=edge,width=int(1.6*k)); d.arc((3*k,3*k,3*k+18*k,3*k+18*k),180,270,fill=hi,width=k+1); d.line((12*k,int(3.4*k),m-12*k,int(3.4*k)),fill=hi,width=k+1); d.arc((m-21*k,3*k,m-3*k,21*k),270,360,fill=hi,width=k+1)
    if rv:
        for cx in (9,n-9):
            for cy in (9,n-12): d.ellipse(((cx-1.7)*k,(cy-1.7)*k,(cx+1.7)*k,(cy+1.7)*k),fill=(20,24,20,255)); d.ellipse(((cx-1.4)*k,(cy-1.7)*k,(cx+1.1)*k,(cy+.7)*k),fill=hi)
    return o.resize((n,n),Image.LANCZOS)
put('btn',plate((92,106,92),(52,63,54),(22,28,22,255),(150,166,148,255)),256,384); put('hot',plate((246,196,92),(196,132,38),(74,46,10,255),(255,232,164,255)),320,384)
put('down',plate((60,72,62),(78,92,79),(22,28,22,255),(98,112,98,255)),384,384); put('off',plate((58,64,59),(42,48,43),(24,28,24,255),(78,85,78,255)),448,384)
put('panel',plate((44,54,46),(28,35,30),(12,16,12,255),(84,98,84,255)),256,448); put('red',plate((206,84,66),(140,42,32),(52,12,8,255),(248,160,140,255)),320,448); put('blue',plate((84,142,226),(38,84,164),(10,26,60,255),(170,208,255,255)),384,448)
E=bleed(E); E.save('art/png/fx.png'); E.save('assets/fx.webp',quality=90,alpha_quality=95,method=5)

# ------------------------------------------------ menu picture
class Obj(ctypes.Structure): _fields_=[('id',ctypes.c_int)]+[(k,F) for k in 'x y s a ph R'.split()]
B=(.24,.55,1.); R_=(.92,.26,.20); W0=(.6,.6,.6); O=[];C=[]
def ob(id,x,y,s=1,a=0,ph=-1,R=None,c=W0): O.append(Obj(id,x,y,s,a,ph,(R or {4:38,5:62}.get(id,24 if id<4 else 112 if id==10 else 78 if id<17 else 48))*s)); C.extend(c)
ob(10,-235,-70,1.25,0,c=B); ob(16,-108,40,1.1,c=B); ob(17,-108,40,1.1,.1,c=B); O[-1].R=1; O.pop(); del C[-3:]
ob(12,-400,-150,1.2,c=B); ob(5,238,60,1.75,2.62,c=R_); ob(4,150,-60,1.35,2.9,c=R_); ob(4,330,-90,1.35,2.8,c=R_)
ob(4,-170,150,1.3,-.25,c=B); 
for i,(x,y) in enumerate([(-110,190),(-60,150),(-235,215),(-55,225),(-280,150),(-20,95)]): ob(1 if i%3 else 2,x,y,1.35,-.3+.1*i,[.8,2.4,4,-1,1.6,3.2][i],c=B)
for i,(x,y) in enumerate([(120,30),(95,90),(330,130),(150,150)]): ob(1,x,y,1.35,2.9,[.8,2.4,4,1.2][i],c=R_)
r2=np.random.default_rng(8)
for _ in range(46):
    x=r2.uniform(-900,900); y=r2.uniform(-620,-190)
    if abs(x+235)<190 and y>-280: y-=170
    ob(20+int(r2.integers(0,4)),x,y,r2.uniform(1.2,1.9),r2.uniform(0,6))
for x,y in [(-470,60),(480,20),(-520,-40),(530,-120),(430,160),(-450,190)]: ob(20+int(r2.integers(0,4)),x,y,1.5,r2.uniform(0,6))
HW,HH=1600,720; out=np.zeros((HH,HW,3),np.uint8); L.hero((Obj*len(O))(*O),len(O),HW,HH,2,(F*len(C))(*C),out.ctypes.data_as(ctypes.c_void_p)); H=Image.fromarray(out).convert('RGBA')
H.save('/tmp/hero_raw.png')
def glow(cx,cy,rad,col,k): X,Y=np.meshgrid(np.arange(HW),np.arange(HH)); d=np.clip(1-np.hypot(X-cx,Y-cy)/rad,0,1)**2*k; a=np.array(H).astype(float); a[...,:3]=255-(255-a[...,:3])*(1-d[...,None]*np.array(col)/255.); return Image.fromarray(np.clip(a,0,255).astype(np.uint8))
H.convert('RGB').save('art/png/menu.png'); H.convert('RGB').save('assets/menu.webp',quality=84,method=5)
open('core/Art.java','w').write('package com.steeloutpost.core;\n/** Made by art/build_art.py: where each picture sits in the image sheets. */\npublic class Art {\n    static final String D = "'+data+'";\n    static final String E = "'+';'.join(k+','+','.join(map(str,v)) for k,v in fxr.items())+'";\n}\n')
print(len(data)); os.system('ls -la assets')
