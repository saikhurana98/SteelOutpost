import math
import random
import struct
import wave

R=22050; random.seed(4)
def out(n,d,f):
    v=[]
    for i in range(int(R*d)):
        t=i/R; v.append(f(t,random.uniform(-1,1)))
    m=max(map(abs,v)) or 1; k=len(v)
    with wave.open(f'res/raw/{n}.wav','wb') as w:
        w.setnchannels(1);w.setsampwidth(2);w.setframerate(R)
        w.writeframes(b''.join(struct.pack('<h',int(26000*x/m*min(1,(k-i)/200))) for i,x in enumerate(v)))
S=lambda f,t:math.sin(2*math.pi*f*t)
class LP:
    def __init__(s,a): s.a=a;s.y=0
    def __call__(s,x): s.y+=s.a*(x-s.y); return s.y
a=LP(.5); out('shot',.12,lambda t,n:a(n)*math.exp(-45*t)+.4*S(170,t)*math.exp(-40*t))
b=LP(.18); out('rocket',.35,lambda t,n:b(n)*math.exp(-7*t)*min(1,t*40))
c=LP(.07); out('boom',.8,lambda t,n:c(n)*2*math.exp(-5*t)+.6*S(62-25*t,t)*math.exp(-6*t))
out('click',.05,lambda t,n:S(900,t)*math.exp(-90*t))
seq=lambda ns,l:(lambda t,n:sum(S(f,t-i*l)*math.exp(-6*(t-i*l)) for i,f in enumerate(ns) if t>=i*l))
out('built',.35,seq([523,784],.1)); out('error',.2,lambda t,n:S(180,t)*math.exp(-10*t))
out('win',1.4,seq([392,523,659,784,1047],.15)); out('lose',1.4,seq([392,349,311,262],.24))
