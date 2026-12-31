import ctypes

import numpy as np
from PIL import Image

L=ctypes.CDLL('/tmp/render.so'); F=ctypes.c_float
def spr(id,ang=0,ph=-1,px=2,box=(100,100,50,60),ss=3,soft=1.0):
    w,h=int(box[0]*px),int(box[1]*px); b=np.zeros((h,w,4),np.uint8); t=np.zeros((h,w,4),np.uint8)
    L.sprite(id,F(ang),F(ph),F(px),w,h,F(box[2]),F(box[3]),ss,F(soft),b.ctypes.data_as(ctypes.c_void_p),t.ctypes.data_as(ctypes.c_void_p)); return Image.fromarray(b),Image.fromarray(t)
def tinted(b,t,c):
    a=np.array(t).astype(float); a[...,:3]*=np.array(c)/255.; o=b.copy(); o.alpha_composite(Image.fromarray(a.astype(np.uint8))); return o
if __name__=='__main__':
    S=Image.new('RGBA',(1600,1500),(116,142,84,255)); B=(61,139,253); R=(229,72,59)
    x=0
    for i,c in enumerate([B,R,B,R,B,B,R]):
        s=2 if i==0 else 2; bx=(210,250,80,160) if i==0 else (150,170,55,105)
        im=tinted(*spr(10+i,px=1.9,box=bx,ss=2),c); px=[0,400,690,980,1270,0,300][i]; py=[0,0,0,0,0,480,480][i]; S.alpha_composite(im,(px,py))
    g=tinted(*spr(17,.6,px=1.9,box=(70,70,35,35),ss=3),R); S.alpha_composite(g,(300+int(55*1.9)-66,480+int(105*1.9)-66-int(28*.72*1.9)))
    for i in range(4):
        for j in range(4): S.alpha_composite(tinted(*spr(i,[.3,1.57,2.7,4.7][j],[-1,.8,2.4,4][j],3,(48,56,20,36),3),[B,R][i%2]),(600+j*130+0,480+i*150))
    for j in range(3): S.alpha_composite(tinted(*spr(4,[.4,1.9,3.6][j],px=2.4,box=(90,90,42,50)),B),(1120+j*160,480))
    for j in range(2): S.alpha_composite(tinted(*spr(5,[.5,2.4][j],px=1.8,box=(150,140,65,80),ss=2),R),(1100+j*250,680))
    for i in range(12): S.alpha_composite(spr(20+i,px=1.6,box=(110,100,45,70),ss=2)[0],(i%6*170+(600 if 0 else 0),1130+i//6*180))
    for i in range(12): S.alpha_composite(spr(40+i,px=2.4,box=(40,40,18,24),ss=2)[0],(1060+i%6*90,1130+i//6*110))
    S.convert('RGB').save('/tmp/prev.png')
