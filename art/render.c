// Small SDF ray marcher that makes the game's sprites. x right, y towards the viewer, z up; units are game units.
#include <math.h>
#include <stdlib.h>
#include <string.h>
typedef struct {float x,y,z;} V;
static inline V v(float x,float y,float z){V a={x,y,z};return a;}
static inline V add(V a,V b){return v(a.x+b.x,a.y+b.y,a.z+b.z);} static inline V sub(V a,V b){return v(a.x-b.x,a.y-b.y,a.z-b.z);} static inline V mul(V a,float k){return v(a.x*k,a.y*k,a.z*k);}
static inline float dot(V a,V b){return a.x*b.x+a.y*b.y+a.z*b.z;} static inline float len(V a){return sqrtf(dot(a,a));} static inline V nor(V a){return mul(a,1/len(a));}
static inline float mx(float a,float b){return a>b?a:b;} static inline float mn(float a,float b){return a<b?a:b;} static inline float cl(float x,float a,float b){return x<a?a:x>b?b:x;}
enum {TEAM,TEAM2,STEEL,GUN,RUBBER,CONC,CONC2,WOOD,WHITE,SKIN,KHAKI,OLIVE,GOLD,GLOW,LAMP,WHEAT,CROP,SOIL,LEAF,LEAF2,PINE,TRUNK,ROCK,SAND,SNOW,ICE,ORANGE,YELLOW,GREEN,HAZ,GLASS,BAG,CACT,BRICK,NM};
static const float COL[NM][3]={{.62,.64,.66},{.42,.44,.46},{.62,.66,.70},{.17,.18,.20},{.12,.12,.13},{.66,.65,.61},{.48,.48,.46},{.50,.34,.20},{.88,.87,.82},{.88,.64,.46},{.55,.48,.33},{.36,.40,.24},{1,.76,.22},{1,.45,.08},{1,.86,.50},{.88,.70,.28},{.42,.62,.20},{.34,.24,.16},{.27,.43,.17},{.37,.50,.19},{.15,.33,.19},{.36,.25,.17},{.56,.54,.50},{.80,.58,.36},{.93,.96,1.},{.62,.80,.92},{.95,.45,.12},{.98,.78,.15},{.15,.62,.28},{.95,.75,.1},{.20,.32,.40},{.72,.62,.44},{.32,.52,.26},{.56,.28,.20}};
static float hsh(int x,int y,int z){unsigned n=x*374761393u+y*668265263u+z*2147483647u;n=(n^(n>>13))*1274126177u;return ((n^(n>>16))&0xffff)/65535.f;}
static float noi(V p){int x=floorf(p.x),y=floorf(p.y),z=floorf(p.z);float a=p.x-x,b=p.y-y,c=p.z-z;a=a*a*(3-2*a);b=b*b*(3-2*b);c=c*c*(3-2*c);
 #define H(i,j,k) hsh(x+i,y+j,z+k)
 #define L(p,q,t) ((p)+((q)-(p))*(t))
 return L(L(L(H(0,0,0),H(1,0,0),a),L(H(0,1,0),H(1,1,0),a),b),L(L(H(0,0,1),H(1,0,1),a),L(H(0,1,1),H(1,1,1),a),b),c);}
static float fbm(V p){return .55f*noi(p)+.28f*noi(mul(p,2.1f))+.17f*noi(mul(p,4.3f));}
static inline float box(V p,float cx,float cy,float cz,float hx,float hy,float hz,float r){float x=fabsf(p.x-cx)-hx+r,y=fabsf(p.y-cy)-hy+r,z=fabsf(p.z-cz)-hz+r;float a=mx(x,0),b=mx(y,0),c=mx(z,0);return sqrtf(a*a+b*b+c*c)+mn(mx(x,mx(y,z)),0)-r;}
static inline float cyz(V p,float cx,float cy,float z0,float z1,float R,float r){float d=hypotf(p.x-cx,p.y-cy)-R+r,h=fabsf(p.z-(z0+z1)/2)-(z1-z0)/2+r;float a=mx(d,0),b=mx(h,0);return sqrtf(a*a+b*b)+mn(mx(d,h),0)-r;}
static inline float cyx(V p,float x0,float x1,float cy,float cz,float R){float d=hypotf(p.y-cy,p.z-cz)-R,h=fabsf(p.x-(x0+x1)/2)-(x1-x0)/2;float a=mx(d,0),b=mx(h,0);return sqrtf(a*a+b*b)+mn(mx(d,h),0);}
static inline float cyy(V p,float y0,float y1,float cx,float cz,float R){float d=hypotf(p.x-cx,p.z-cz)-R,h=fabsf(p.y-(y0+y1)/2)-(y1-y0)/2;float a=mx(d,0),b=mx(h,0);return sqrtf(a*a+b*b)+mn(mx(d,h),0);}
static inline float sph(V p,float x,float y,float z,float r){return len(sub(p,v(x,y,z)))-r;}
static inline float cap(V p,V a,V b,float r){V pa=sub(p,a),ba=sub(b,a);float h=cl(dot(pa,ba)/dot(ba,ba),0,1);return len(sub(pa,mul(ba,h)))-r;}
static inline float elp(V p,float cx,float cy,float cz,float a,float b,float c){V q=v((p.x-cx)/a,(p.y-cy)/b,(p.z-cz)/c);float k0=len(q);V s=v(q.x/a,q.y/b,q.z/c);float k1=len(s);return k1>0?k0*(k0-1)/k1:-mn(a,mn(b,c));}
static inline float gab(V p,float cx,float cy,float z0,float hx,float hy,float h){ // roof, ridge along x
 float y=fabsf(p.y-cy),z=p.z-z0,s=h/hy,n=1/sqrtf(1+s*s);float d=(z+y*s-h)*n;return mx(mx(d,-z),fabsf(p.x-cx)-hx);}
#define U(D,M) {float _d=(D);if(_d<d){d=_d;m=M;}}
static V rot(V p,float c,float s){return v(p.x*c+p.y*s,-p.x*s+p.y*c,p.z);}

static float soldier(V p,int type,float ph,int*M){float d=1e9;int m=0; float sw=ph<0?0:sinf(ph)*4.2f, bob=ph<0?0:fabsf(cosf(ph))*.8f;
 for(int s=-1;s<2;s+=2){V f=v(s*sw,s*2.8f,1.6f+(ph<0?0:mx(0,cosf(ph)*s)*1.8f));U(cap(p,v(0,s*2.7f,9.5f+bob),f,2.1f),type==0?GLASS:KHAKI);U(box(p,f.x+1,f.y,f.z-.1f,3,1.9f,1.6f,1.2f),GUN);}
 V q=p;q.z-=bob; U(box(q,0,0,14.3f,3.6f,5.2f,5,2.4f),TEAM);U(box(q,0,0,10.3f,3.7f,5.1f,.8f,.6f),GUN);
 if(type==3){U(box(q,-5.4f,0,15,2.5f,4.6f,4.6f,1),WHITE);U(box(q,-7.9f,0,15,.5f,3,1,.1f),GREEN);U(box(q,-7.9f,0,15,.5f,1,3,.1f),GREEN);U(box(q,-5.4f,0,19.6f,1,2.8f,.5f,.1f),GREEN);U(box(q,-5.4f,0,19.6f,2,1,.5f,.1f),GREEN);}
 else if(type==4){U(box(q,-4.6f,0,13,1.4f,5.6f,7,1.2f),OLIVE);U(box(q,-5.4f,0,18,1.2f,4.2f,2.6f,1),LEAF);}
 else if(type==5){for(int s=-1;s<2;s+=2){U(cyz(q,-6,s*2.7f,9,20,2.7f,1),ORANGE);U(cyz(q,-6,s*2.7f,19,21.5f,1.3f,.3f),STEEL);}U(box(q,-6,0,14.5f,3,5.6f,.8f,.2f),GUN);}
 else if(type!=0){U(box(q,-5,0,15,2.2f,4,4,1),OLIVE);} else {U(box(q,3.4f,0,15,.6f,1.2f,4.5f,.2f),YELLOW);}
 V hr=type==4?v(8,1.4f,15):type==5?v(6,4,12):type==1?v(8,1.4f,14.2f):type==2?v(6,4,19):type==3?v(5,5.5f,10):v(6,5,13),hl=type==4?v(13,-.4f,15.6f):type==5?v(11,1,12.6f):type==1?v(11,-.4f,14.8f):type==2?v(4,2,17):type==3?v(4,-6,11):v(5,-5,12);
 U(cap(q,v(0,6,17.4f),hr,1.8f),TEAM);U(cap(q,v(0,-6,17.4f),hl,1.8f),TEAM);U(sph(q,hr.x,hr.y,hr.z,1.9f),SKIN);U(sph(q,hl.x,hl.y,hl.z,1.9f),SKIN);
 U(sph(q,.6f,0,22.8f,4),SKIN); {float h=mx(elp(q,0,0,23,5.6f,5.3f,5.6f),23-q.z);U(h,type==0?YELLOW:type==3?WHITE:type==5?GUN:TEAM2);U(cyz(q,.6f,0,22.6f,23.6f,type==4?8.2f:6.1f,.5f),type==0?YELLOW:type==3?WHITE:type==4?OLIVE:type==5?TEAM:TEAM2);} if(type==3){U(box(q,0,0,28.2f,2.6f,.8f,.7f,.1f),GREEN);U(box(q,0,0,28.2f,.8f,2.6f,.7f,.1f),GREEN);}
 if(type==1){U(box(q,8,1,14.6f,9,.8f,1.1f,.3f),GUN);U(cyx(q,15,22,1,15,.7f),GUN);U(box(q,9,1,12.4f,1.1f,.6f,2.2f,.2f),GUN);U(box(q,1,1,14,2.5f,.8f,1.6f,.3f),WOOD);}
 if(type==2){U(cyx(q,-10,14,4.6f,20.8f,2.7f),OLIVE);U(cyx(q,-12,-9,4.6f,20.8f,3.3f),GUN);U(cap(q,v(14,4.6f,20.8f),v(18,4.6f,20.8f),1.9f),ORANGE);U(cyx(q,11,13,4.6f,20.8f,3.2f),GUN);}
 if(type==4){U(box(q,8,1,15.2f,9,.9f,1.2f,.3f),WOOD);U(cyx(q,14,33,1,15.8f,.75f),GUN);U(cyx(q,31,35,1,15.8f,1.3f),GUN);U(cyx(q,4,11,1,18,1.2f),GUN);U(sph(q,11.2f,1,18,1.2f),LAMP);}
 if(type==5){U(cyx(q,3,20,3,12.4f,1.3f),STEEL);U(cyx(q,17,21,3,12.4f,2.1f),GUN);U(sph(q,22,3,12.4f,1.7f),GLOW);U(cap(q,v(-4,5,12),v(4,5.4f,11),.8f),RUBBER);U(sph(q,4.2f,0,21.8f,2.1f),GUN);U(sph(q,3.6f,1.8f,23.6f,1.1f),GLASS);U(sph(q,3.6f,-1.8f,23.6f,1.1f),GLASS);}
 if(type==0){U(cap(q,v(6,5,8),v(7,5,20),.8f),WOOD);U(box(q,7,5,20.5f,3.8f,1.5f,1.6f,.3f),STEEL);}
 if(type==3)U(box(q,5,6.5f,7,3.4f,1.4f,2.6f,.6f),WHITE);
 *M=m;return d;}
static float track(V p,float cy,float L,float w,float h,int*M){float d=1e9;int m=0;float t=box(p,0,cy,h/2,L,w,h/2,h*.45f);t+=.35f*sinf(p.x*2.2f)*(fabsf(p.z-h/2)>h*.28f||fabsf(p.x)>L-h*.3f);U(t,RUBBER);float x=fmodf(p.x+L*5,L*.42f)-L*.21f;V q=v(x,p.y,p.z);if(fabsf(p.x)<L*.82f)U(cyy(q,cy-w-.7f,cy+w+.7f,0,h*.42f,h*.27f),CONC2);*M=m;return d;}
static float tank(V p,int*M){float d=1e9;int m=0,k;float t=track(p,13,21,4.2f,10.5f,&k);U(t,k);t=track(p,-13,21,4.2f,10.5f,&k);U(t,k);
 U(box(p,-1,13,11.4f,20.5f,4.8f,.9f,.5f),TEAM);U(box(p,-1,-13,11.4f,20.5f,4.8f,.9f,.5f),TEAM);
 {float h=box(p,0,0,8.5f,20,10.5f,5,1);h=mx(h,(p.x*.55f+p.z*.83f)-19.5f);U(h,TEAM);} U(box(p,-14,0,13.8f,4.5f,7,.6f,.2f)+.3f*sinf(p.x*3.5f),GUN);
 U(box(p,-1.5f,0,17.4f,9.5f,8,4,2.6f),TEAM);U(cyz(p,-4,3,20,22.4f,3.2f,.6f),TEAM2);U(box(p,-11,0,17.5f,2.4f,6.4f,2.6f,.8f),OLIVE);
 U(cyx(p,7,31,0,17.6f,1.55f),GUN);U(cyx(p,28,33,0,17.6f,2.5f),GUN);U(box(p,8,0,17.6f,2,3,2.6f,.8f),TEAM2);U(cap(p,v(-9,-6,20),v(-11,-6,33),.35f),GUN);U(cyx(p,-23,-18,6,10,1.4f),GUN);U(cyx(p,-23,-18,-6,10,1.4f),GUN);U(sph(p,18.5f,8,11.5f,1.5f),LAMP);U(sph(p,18.5f,-8,11.5f,1.5f),LAMP);
 *M=m;return d;}
static float boss(V p,int*M){float d=1e9;int m=0,k;float t;for(int s=-1;s<2;s+=2){t=track(p,s*27,37,7,18,&k);U(t,k);U(box(p,-1,s*27,19.6f,37,8.2f,1.5f,.8f),TEAM);U(box(p,-1,s*35.4f,14,30,.9f,6,.6f),TEAM2);for(int i=-1;i<2;i++)U(sph(p,i*18,s*36.4f,15,1.4f),STEEL);}
 {float h=box(p,0,0,16,37,20,9,2);h=mx(h,(p.x*.6f+p.z*.8f)-37);U(h,TEAM);} U(box(p,-26,0,25.6f,8,14,1,.3f)+.4f*sinf(p.x*2.2f),GUN);
 {float h=box(p,40,0,9,3,33,8,1);h=mx(h,-(p.x-37+.4f*fabsf(p.y)*0));U(h,HAZ);} for(int i=-3;i<4;i++)U(cap(p,v(42,i*9.f,8),v(50,i*9.f,6),1.9f-.0f),STEEL);
 U(box(p,-4,0,32,18,16,7,4.5f),TEAM);U(box(p,-4,0,39,11,9,2.4f,1.2f),TEAM2);U(cyz(p,-4,0,40,43.5f,5.5f,1),GLOW);U(cyz(p,-4,0,40,42.8f,7,1),GUN);
 for(int s=-1;s<2;s+=2){U(cyx(p,10,52,s*7,32,2.9f),GUN);U(cyx(p,46,55,s*7,32,4.2f),GUN);U(box(p,14,s*7,32,4,4.4f,4.2f,1),TEAM2);U(box(p,-6,s*21,36,10,4.6f,5,1),OLIVE);for(int i=0;i<2;i++)for(int j=0;j<2;j++)U(cyx(p,3,6,s*21+(i*2-1)*2.1f,34+j*4.4f,1.6f),ORANGE);U(cap(p,v(-30,s*10,24),v(-33,s*10,38),2.4f),GUN);U(sph(p,33,s*13,22,2.4f),LAMP);}
 *M=m;return d;}
static float arty(V p,int*M){float d=1e9;int m=0,k;float t=track(p,11.5f,20,3.8f,9.5f,&k);U(t,k);t=track(p,-11.5f,20,3.8f,9.5f,&k);U(t,k);
 U(box(p,-1,0,9,20,9.5f,3.6f,1),TEAM);U(box(p,-1,11.5f,10.6f,19.5f,4.4f,.8f,.4f),TEAM);U(box(p,-1,-11.5f,10.6f,19.5f,4.4f,.8f,.4f),TEAM);
 {V q=sub(p,v(-6,0,17));float c=.80f,n=.60f;V z=v(q.x*c+q.z*n,q.y,-q.x*n+q.z*c);U(cyx(z,0,44,0,0,2.7f),GUN);U(cyx(z,40,47,0,0,4),GUN);U(cyx(z,-7,14,0,0,4.6f),TEAM2);U(cyx(z,4,22,0,-4.6f,1.4f),STEEL);U(box(z,3,0,0,1.1f,10.5f,9,.4f),TEAM);}
 U(box(p,-6,8.6f,15,5,1.6f,6,.6f),TEAM2);U(box(p,-6,-8.6f,15,5,1.6f,6,.6f),TEAM2);U(box(p,-17,0,13.6f,3,7,2.2f,.5f),OLIVE);for(int i=-1;i<2;i++)U(cyz(p,-17,i*4.2f,15,20,1.5f,.6f),ORANGE);U(box(p,-25,8,3,5,1.4f,1.6f,.4f),STEEL);U(box(p,-25,-8,3,5,1.4f,1.6f,.4f),STEEL);
 *M=m;return d;}
static float heli(V p,int*M){float d=1e9;int m=0;U(elp(p,2,0,12,19,8.6f,8.6f),TEAM);{float g=elp(p,8,0,13.2f,13.6f,7.6f,8);g=mx(g,7-p.x);U(g,GLASS);} U(box(p,9,0,13,.5f,8.4f,8.6f,.2f)*1.f+0,TEAM2);
 U(cap(p,v(-12,0,14),v(-42,0,17),2.6f+.0f),TEAM);U(box(p,-41,0,22,3.4f,.8f,7,.6f),TEAM2);U(box(p,-38,0,17,2.4f,8,.7f,.3f),TEAM);U(cyy(p,1.2f,2.2f,-42,24,6.5f),GUN);
 U(box(p,-3,0,19.4f,8,4.6f,3,1.6f),TEAM2);U(cyz(p,-1,0,20,27,1.5f,.3f),STEEL);U(cyx(p,-14,-9,3,19,1.7f),GUN);U(cyx(p,-14,-9,-3,19,1.7f),GUN);
 U(box(p,-2,0,10,3.4f,16,.8f,.4f),TEAM);for(int s=-1;s<2;s+=2){U(cyx(p,-8,6,s*14,8.6f,2.9f),OLIVE);U(cyx(p,5.4f,6.6f,s*14,8.6f,2.1f),ORANGE);U(cap(p,v(-12,s*8.5f,1),v(14,s*8.5f,1),1),GUN);U(cap(p,v(-6,s*5,6),v(-6,s*8.5f,1),.8f),GUN);U(cap(p,v(8,s*5,6),v(8,s*8.5f,1),.8f),GUN);}
 U(cyx(p,18,26,0,5.6f,1.3f),GUN);U(sph(p,-42,0,29.5f,1.3f),GLOW);*M=m;return d;}
static float bags(V p,float x0,float x1,float y,float z,int n){float s=(x1-x0)/n;float i=cl(floorf((p.x-x0)/s),0,n-1);float d=1e9;for(int k=-1;k<2;k++){float j=cl(i+k,0,n-1);d=mn(d,elp(p,x0+(j+.5f)*s,y,z,s*.56f,3.6f,2.7f));}return d;}
static float hq(V p,int*M){float d=1e9;int m=0; U(box(p,0,0,1.5f,71,71,2.5f,3),CONC2);U(box(p,0,0,3,64,64,2,1),CONC);
 {float w=box(p,0,-8,22,46,40,19,2);U(w,CONC);} U(box(p,0,-8,41.5f,49,43,2.6f,1),TEAM);U(box(p,0,-8,44,42,36,2,.5f),CONC2);U(box(p,0,-14,53,29,23,10,2.5f),TEAM);U(box(p,0,-14,64,31,25,1.8f,.8f),CONC);
 for(int i=-1;i<2;i++){U(box(p,i*17,9.3f,54,6,.8f,3.4f,.4f),LAMP);} for(int i=-1;i<2;i+=2){U(box(p,i*33,32.4f,25,6,.8f,3.6f,.4f),LAMP);U(box(p,i*33,32.4f,13,6,.8f,2.6f,.4f),GUN);}
 U(box(p,0,33,15,15,3,13,1.5f),STEEL);U(box(p,0,35.4f,13.5f,11,1.6f,11,.4f),GUN);U(box(p,0,36.4f,28.5f,16,1.8f,2.4f,.3f),HAZ);
 for(int a=-1;a<2;a+=2)for(int b=-1;b<2;b+=2){U(cyz(p,a*56,b*54,3,34,12,1.5f),CONC);U(cyz(p,a*56,b*54,34,39,14,1.2f),TEAM);U(cyz(p,a*56,b*54,38,44,8,3),TEAM2);U(cap(p,v(a*56,b*54+6,41),v(a*56,b*54+20,41),1.6f),GUN);}
 U(cyz(p,17,-24,64,72,2.4f,.4f),GUN);{V q=sub(p,v(17,-24,79));V n=nor(v(.35f,.6f,.7f));float h=dot(q,n);float r=mx(fabsf(len(q)-11)-.8f,h+3.5f);U(r,WHITE);U(cap(q,v(0,0,0),mul(n,6),.8f),GUN);U(sph(q,n.x*6,n.y*6,n.z*6,1.7f),ORANGE);}
 U(cyz(p,-20,-20,64,104,1.1f,.3f),STEEL);{float f=box(p,-9.5f,-20+1.8f*sinf(p.x*.35f),96,10,.7f,6.5f,.3f);U(f*.8f,TEAM);} U(sph(p,-20,-20,105,1.9f),GOLD);
 U(box(p,20,60,6.5f,9,5,4,.6f),WOOD);U(box(p,38,61,5.5f,6,4,3,.6f),OLIVE);U(bags(p,-46,-20,61,5.5f,5),BAG);U(bags(p,-44,-22,61,9.6f,4),BAG);
 *M=m;return d;}
static float farm(V p,int*M){float d=1e9;int m=0;U(box(p,0,0,1,46,46,2,2),SOIL);
 {float yy=p.y-floorf(p.y/9)*9-4.5f;V q=v(p.x,yy,p.z);float c=box(q,-20,0,4,22,2.6f,3.2f,1.5f);c-=1.6f*noi(mul(p,.55f));if(p.y<44&&p.y>-44&&fabsf(p.y)<43)U(c*.6f,((int)floorf(p.y/9)&1)?WHEAT:CROP);}
 U(box(p,23,-8,13,18,24,12,.6f),WOOD);U(box(p,23,-8,13,18.5f,24.5f,1,.2f),WHITE); {V q=v(p.y,p.x,p.z);U(gab(q,-8,23,24.5f,28,22,17),TEAM);U(box(p,23,-8,41.5f,1.6f,28.5f,1,.4f),TEAM2);} 
 U(box(p,23,16.6f,11,8.5f,.7f,9.5f,.2f),WHITE);U(box(p,23,17.2f,11,7,.7f,8,.2f),BRICK);U(box(p,23,17.7f,11,.8f,.7f,8,.2f),WHITE);U(box(p,23,17,30,3.5f,.8f,3,.2f),LAMP);
 U(cyz(p,33,34,1,30,9,1),STEEL);U(mx(sph(p,33,34,28,9.6f),29-p.z),TEAM);U(cyz(p,33,34,12,13.4f,9.5f,.4f),GUN);U(cyz(p,33,34,21,22.4f,9.5f,.4f),GUN);
 U(cyx(p,4,14,36,6,5),WHEAT);U(cyx(p,5,13,27,6,4.6f),WHEAT);
 *M=m;return d;}
static float mill(V p,int*M){float d=1e9;int m=0;U(box(p,0,0,1,46,46,2,2),CONC2);U(box(p,-4,4,14,36,26,13,1),BRICK);U(box(p,-4,4,27.5f,38,28,2,.7f),TEAM);
 for(int i=0;i<3;i++){float cx=-28+i*24;V q=p;float x=p.x-cx;float r=mx(mx(p.z-29-(x+12)*.5f,29-p.z),mx(fabsf(x)-12,fabsf(p.y-4)-25));U(r*.88f,TEAM);U(box(p,cx+12,4,34,.7f,22,4,.2f),GLASS);}
 for(int i=0;i<2;i++){float cx=-20+i*28;U(cyz(p,cx,-32,1,62,8,1)+.0f,BRICK);U(cyz(p,cx,-32,50,54,8.8f,.5f),WHITE);U(cyz(p,cx,-32,60,64,9.2f,.8f),GUN);U(cyz(p,cx,-32,63,65,6,.5f),GLOW);}
 U(box(p,-16,30.5f,10,10,1,9,.3f),GUN);U(box(p,-16,31.6f,9,7.6f,.8f,6.6f,.3f),GLOW);U(box(p,12,30.4f,16,5,.8f,3.5f,.2f),LAMP);
 U(cyx(p,-2,44,36,22,2.6f),STEEL);U(cyz(p,40,20,1,24,4.5f,.6f),STEEL);U(cyz(p,40,20,24,27,5.2f,.8f),TEAM2);
 for(int i=0;i<3;i++)U(box(p,26+i*6,38,4,2.4f,6,2,.6f),STEEL);for(int i=0;i<2;i++)U(box(p,29+i*6,38,7.8f,2.4f,6,1.8f,.6f),ORANGE);
 *M=m;return d;}
static float bank(V p,int*M){float d=1e9;int m=0;U(box(p,0,0,1,46,46,2,2),CONC);U(box(p,0,0,4,42,40,2.4f,.6f),WHITE);U(box(p,0,-6,20,33,27,15,.6f),WHITE);U(box(p,0,21.4f,16,8,.8f,10,.3f),WOOD);
 for(int i=0;i<4;i++){float x=-28+i*18.7f;U(cyz(p,x,30,6,32,3.3f,.3f),WHITE);U(box(p,x,30,7,4.6f,4.6f,1.4f,.3f),CONC);U(box(p,x,30,32.4f,4.6f,4.6f,1.4f,.3f),CONC);}
 U(box(p,0,1,35.5f,39,37,2.4f,.5f),WHITE);{V q=v(p.y,p.x,p.z);U(gab(q,0,0,38,38,41,17),TEAM);U(mx(gab(q,0,0,38,39,36,13.5f),37-p.y),WHITE);}
 U(cyy(p,37,40.6f,0,44,5.6f),GOLD);{U(cyz(p,0,-6,46,58,12,1),WHITE);U(mx(sph(p,0,-6,57,13),57-p.z),GOLD);U(cyz(p,0,-6,69,75,1.6f,.4f),GOLD);}
 for(int i=0;i<3;i++)U(box(p,-34+i*0,41-i*0,8+i*3.2f,6-i*1.4f,3,1.5f,.5f),GOLD);U(box(p,36,41,8,4,3.4f,3.4f,.5f),GUN);
 *M=m;return d;}
static float barr(V p,int*M){float d=1e9;int m=0;U(box(p,0,0,1,46,46,2,2),SOIL);
 for(int i=0;i<2;i++){float cy=-23+i*30;V q=p;q.z*=1.f;float R=17;float h=mx(cyx(q,-38,30,cy,3,R),1-p.z);h+=.45f*sinf(p.x*1.5f);U(h*.85f,TEAM);U(mx(cyx(q,29,32,cy,3,R+.6f),1-p.z),CONC);U(mx(cyx(q,-40,-37,cy,3,R+.6f),1-p.z),CONC);U(box(p,32,cy,8,.9f,5,7,.3f),WOOD);U(box(p,-6,cy+R*.92f,11,7,2.5f,3,.4f),LAMP);U(cyz(p,-24,cy,18,25,2,.4f),GUN);}
 U(bags(p,-40,0,36,4.5f,7),BAG);U(bags(p,-37,-3,36,8.6f,6),BAG);U(box(p,14,37,6,7,5,5,.6f),OLIVE);U(box(p,14,37,11.5f,7.4f,5.4f,.8f,.3f),GUN);U(box(p,28,38,4.5f,5,4,3.4f,.6f),WOOD);
 U(cyz(p,40,-38,1,48,1.1f,.3f),STEEL);U(box(p,31.5f,-38+1.2f*sinf(p.x*.5f),42,8,.6f,5,.3f)*.8f,TEAM);
 *M=m;return d;}
static float fact(V p,int*M){float d=1e9;int m=0;U(box(p,0,0,1,46,46,2,2),CONC2);U(box(p,-2,-4,18,40,32,17,1),CONC);U(box(p,-2,-4,35.5f,42,34,2,.6f),TEAM);
 for(int i=0;i<3;i++){float cx=-28+i*26;float x=p.x-cx;float r=mx(mx(p.z-37-(13-x)*.55f,37-p.z),mx(fabsf(x)-13,fabsf(p.y+4)-31));U(r*.86f,TEAM);U(box(p,cx-13,-4,44,.7f,27,5,.2f),GLASS);}
 U(box(p,-10,28.6f,15,20,1.2f,13.5f,.4f),HAZ);{float s=box(p,-10,29.8f,14,17,1,12.6f,.2f)+.3f*sinf(p.z*2.1f);U(s,STEEL);} U(box(p,24,28.6f,22,7,.9f,4,.2f),LAMP);U(box(p,24,28.6f,9,5,.9f,7.5f,.2f),GUN);
 U(cyz(p,33,-34,1,60,5.5f,.6f),STEEL);U(cyz(p,33,-34,52,56,6.2f,.5f),TEAM);U(cyz(p,33,-34,59,62,6.4f,.6f),GUN);U(cyz(p,-34,-10,40,52,5,.8f),STEEL);U(cyz(p,-34,-10,51,53,6,.6f),GUN);
 U(cyy(p,33,43,36,6.5f,5.5f),RUBBER);U(cyy(p,34,42,26,5.5f,4.6f),RUBBER);U(box(p,-38,39,5.5f,5,4.5f,4.4f,.6f),WOOD);
 *M=m;return d;}
static float towb(V p,int*M){float d=1e9;int m=0;U(cyz(p,0,0,0,4,23,1),CONC2);U(cyz(p,0,0,3,24,16.5f-(p.z*.12f),1),CONC);U(cyz(p,0,0,22,27,17.5f,1),TEAM);U(cyz(p,0,0,26,29,13,1),CONC2);U(box(p,0,15.4f,13,4,1,3,.4f),GUN);{float a=atan2f(p.y,p.x),r=hypotf(p.x,p.y);float n=12,s=6.2831853f/n;a=a-roundf(a/s)*s;V q=v(r*cosf(a),r*sinf(a),p.z);if(!(p.y>10&&fabsf(p.x)<7))U(elp(q,21,0,5,3.4f,5.6f,3),BAG);}
 *M=m;return d;}
static float towt(V p,int*M){float d=1e9;int m=0;U(mx(elp(p,0,0,0,11.5f,11.5f,11),-p.z),TEAM);U(cyz(p,0,0,0,2.4f,12.5f,.6f),TEAM2);for(int s=-1;s<2;s+=2){U(cyx(p,6,27,s*3.6f,5.5f,1.7f),GUN);U(cyx(p,23,28.5f,s*3.6f,5.5f,2.5f),GUN);}U(box(p,8,0,5.5f,3,7,3,.8f),TEAM2);U(cyz(p,-3,0,9,12.6f,3.4f,.6f),TEAM2);*M=m;return d;}
static float tree(V p,int va,int*M){float d=1e9;int m=0;int st=va/4,k=va%4;float s=k*7.3f+st*31;
 if(st==0&&k<3){U(cap(p,v(0,0,0),v(1,0,22),3.6f),TRUNK);float f=1e9;for(int i=0;i<7;i++){float a=i*2.4f+s,r=i==0?0:9+4*hsh(i,k,3);f=mn(f,sph(p,cosf(a)*r,sinf(a)*r*.9f,28+k*2+(i==0?12:9*hsh(i,k,5)-3),12.5f+3*hsh(i,k,9)));}f-=4.5f*(fbm(add(mul(p,.22f),v(s,0,0)))-.4f);U(f*.62f,k==1?LEAF2:LEAF);}
 else if((st==0||st==2)&&(k==3||st==2&&k<3)){float H=k==1?50:58;U(cap(p,v(0,0,0),v(0,0,14),3),TRUNK);float f=1e9;for(int i=0;i<4;i++){float z0=10+i*11.f*(H/58),h=20*(H/58),R=(21-i*4.4f);float r=hypotf(p.x,p.y),z=p.z-z0;float n=1/sqrtf(1+(R/h)*(R/h));float c=mx((r-R*(1-z/h))*n,-z-r*.12f);f=mn(f,c);}f-=3.4f*(fbm(add(mul(p,.3f),v(s,0,0)))-.42f);U(f*.6f,st==2?PINE+100:PINE);}
 else if(st==1&&k==3){U(cap(p,v(0,0,0),v(0,0,40),6),CACT);U(cap(p,v(0,0,18),v(14,0,20),3.8f),CACT);U(cap(p,v(14,0,20),v(14,0,33),3.8f),CACT);U(cap(p,v(0,0,24),v(-12,0,25),3.4f),CACT);U(cap(p,v(-12,0,25),v(-12,0,38),3.4f),CACT);U(sph(p,0,0,46,2.4f),ORANGE);d+=.5f*sinf(atan2f(p.y,p.x)*9)*(hypotf(p.x,p.y)<9);U(elp(p,16,12,2,8,6,6),ROCK);}
 else {float f=1e9;for(int i=0;i<4;i++){float a=i*1.9f+s,r=i==0?0:13;float h=(i==0?30+k*7:14+10*hsh(i,k,2));V q=rot(sub(p,v(cosf(a)*r,sinf(a)*r*.8f,0)),cosf(s+i),sinf(s+i));f=mn(f,box(q,0,0,h*.4f,14-i*1.6f,12-i,h*.6f,5)+ (q.z*.16f));}f-=7*(fbm(add(mul(p,.13f),v(s,2,0)))-.45f)+.8f*sinf(p.z*.7f)*(st==1);U(f*.6f,st==1?SAND:ROCK+200);}
 *M=m;return d;}
static float prop(V p,int va,int*M){float d=1e9;int m=0;int st=va/4,k=va%4;float s=va*3.7f;
 if(k==0){float f=mn(elp(p,-4,0,2,7,5.5f,5),elp(p,6,3,1.5f,4.6f,4,3.6f));f-=2*(fbm(add(mul(p,.3f),v(s,0,0)))-.4f);U(f*.7f,st==1?SAND:st==2?ROCK+200:ROCK);}
 else if(k==1){float f=1e9;for(int i=0;i<4;i++){float a=i*1.7f+s;f=mn(f,sph(p,cosf(a)*5,sinf(a)*5,4,5));}f-=2.4f*(fbm(add(mul(p,.45f),v(s,0,0)))-.4f);U(f*.6f,st==1?CACT:st==2?PINE+100:LEAF);}
 else if(k==2){U(box(rot(p,.9f,.43f),0,0,5,6,6,5,.6f),WOOD);U(box(rot(p,.9f,.43f),0,0,9.8f,6.4f,6.4f,.7f,.3f),OLIVE);}
 else {U(cap(p,v(-9,-2,3),v(9,3,3),3),TRUNK);U(cap(p,v(3,1,3),v(6,-6,7),1.4f),TRUNK);}
 *M=m;return d;}
// model ids: 0-3 people, 4 tank, 5 boss, 10-16 buildings, 17 tower gun, 20-31 scenery, 40-51 small props
static float icon(V p,int k,int*M){float d=1e9;int m=0;
 if(k==0){for(int i=0;i<3;i++){V q=i<2?sub(p,v(0,i*17-8.5f,0)):sub(p,v(0,0,10));float t=cl(1-(q.z-5)*.035f,.7f,1.3f);U(box(v(q.x/t,q.y/t,q.z),0,0,5,18,7.4f,4.6f,1.4f)*.85f,STEEL);}}
 else if(k==1){float f=elp(p,0,0,13,14.5f,14.5f,13);f=mx(f,-elp(p,0,0,28,5,5,5));U(f*.9f,BRICK+300);U(cap(p,v(0,0,22),v(2,0,32),1.5f),TRUNK);U(elp(rot(p,.86f,-.5f),9,0,30,8,4,1.6f),LEAF2);}
 else {for(int i=0;i<4;i++)U(cyz(p,(i&1)*2-1,(i>>1)*1.5f-1,i*5,i*5+4.6f,15,1),GOLD);U(cyz(p,1,.5f,19,21,10.5f,.6f),GOLD);U(box(p,1,.5f,21.6f,1.6f,6,.8f,.2f),ORANGE);}
 *M=m;return d;}
static float zmax(int id){if(id==72)return 50;if(id>=60)return 40;return id<4?34:id==4?36:id==5?48:id==10?110:id<17?80:id==17?16:id<40?72:20;}
static float modl(int id,V p,float ph,int*M){switch(id){case 4:return tank(p,M);case 5:return boss(p,M);case 10:return hq(p,M);case 11:return farm(p,M);case 12:return mill(p,M);case 13:return bank(p,M);case 14:return barr(p,M);case 15:return fact(p,M);case 16:return towb(p,M);case 17:return towt(p,M);default:if(id<4)return soldier(p,id,ph,M);if(id==70||id==71)return soldier(p,id-66,ph,M);if(id==72)return arty(p,M);if(id==73)return heli(p,M);if(id>=60)return icon(p,id-60,M);if(id<40)return tree(p,id-20,M);return prop(p,id-40,M);}}

typedef struct{int id;float x,y,s,a,ph;float R;}Obj;
static const Obj*OB;static int NO;static int HERO;
static float gnd(V p){return HERO?p.z+2.2f-5*fbm(v(p.x*.02f,p.y*.02f,1)):p.z;}
static float map(V p,int*M,int*W){float d=1e9;for(int i=0;i<NO;i++){const Obj*o=&OB[i];V q=sub(p,v(o->x,o->y,0));float H=zmax(o->id)*o->s;float bd=len(v(q.x,q.y,q.z-H*.5f))-o->R; if(bd>0&&NO>1){if(bd+4<d){d=bd+4;*M=0;*W=-1;}continue;}
  q=mul(rot(q,cosf(o->a),sinf(o->a)),1/o->s);int m=0;float e=modl(o->id,q,o->ph,&m)*o->s;if(e<d){d=e;*M=m;*W=i;}}return d;}
static float mapd(V p){int a,b;return map(p,&a,&b);}
static float shadow(V p,V L,float mt){float r=1,t=1.2f;for(int i=0;i<60&&t<mt;i++){int a,b;float h=map(add(p,mul(L,t)),&a,&b);if(h<.02f)return 0;if(b>=0)r=mn(r,9*h/t);t+=cl(h,.5f,HERO?14:7);}return cl(r,0,1);}
static float ao(V p,V n,float k){float o=0,s=1;for(int i=1;i<6;i++){float h=i*k;int A,B;float d=map(add(p,mul(n,h)),&A,&B);if(B<0)d=h;d=mn(d,gnd(add(p,mul(n,h))));d=mn(d,h);o+=(h-d)*s;s*=.72f;}return cl(1-.16f*o/k*1.0f,.12f,1);}
static V nrm(V p){float e=.12f;V a=v(1,-1,-1),b=v(-1,-1,1),c=v(-1,1,-1),f=v(1,1,1);return nor(add(add(mul(a,mapd(add(p,mul(a,e)))),mul(b,mapd(add(p,mul(b,e))))),add(mul(c,mapd(add(p,mul(c,e)))),mul(f,mapd(add(p,mul(f,e)))))));}
static float pw(float x){return x*x;}
static V shade(V p,V n,int M,V L,V view,V sun,V sky,float aok,float smt,float*team){int ex=M/100;M%=100;V c=v(pw(COL[M][0]),pw(COL[M][1]),pw(COL[M][2]));
 if(ex==3)c=v(.62f,.035f,.025f);float g=fbm(mul(p,.35f)),g2=noi(mul(p,1.7f));c=mul(c,.78f+.34f*g+.10f*g2);
 if(M==HAZ){if(sinf((p.x+p.z+p.y*.3f)*.75f)>0)c=v(.02f,.02f,.02f);} if(M==BRICK&&ex!=3){float r=fmodf(p.z,3);if(r<.45f)c=mul(c,.7f);} if(M==WOOD){c=mul(c,.8f+.3f*noi(v(p.x*1.2f,p.y*.5f,p.z*.2f)));}
 if(M==CONC||M==WHITE||M==CONC2){float s=noi(v(p.x*.5f,p.y*.5f,p.z*.08f));c=mul(c,.86f+.2f*s);}
 if((ex==1||ex==2)&&n.z>.18f){float t=cl((n.z-.42f+(g-.5f)*1.1f)*3.2f,0,1);c=add(mul(c,1-t),mul(v(.86f,.92f,1),t));}
 if(M==LEAF||M==LEAF2||M==PINE)c=mul(c,.65f+.75f*cl((p.z-8)/45,0,1));
 float nl=mx(dot(n,L),0);float s=nl>0?shadow(add(p,mul(n,.25f)),L,smt):0;float a=ao(p,n,aok);
 V H=nor(sub(L,view));float sp=(M==STEEL||M==GUN||M==GOLD||M==TEAM||M==TEAM2||M==GLASS||M==ICE||ex==3)?powf(mx(dot(n,H),0),M==GLASS?60:28)*(M==TEAM||M==TEAM2?.22f:.55f)*s:0;
 float fill=mx(dot(n,v(.35f,.85f,.35f)),0)*.42f;float up=.5f+.5f*n.z;
 V l=add(mul(sun,nl*s*1.9f),mul(sky,a*(.32f+.42f*up+fill)));
 V o=v(c.x*l.x+sp,c.y*l.y+sp,c.z*l.z+sp); if(M==GLOW)o=v(1.7f,.24f+.25f*g,.03f);if(M==LAMP)o=v(1.25f,.95f,.45f);
 *team=(M==TEAM||M==TEAM2)?(M==TEAM?1.f:.70f)*(.86f+.22f*g)*(nl*s*1.05f*sun.x*.9f+a*(.20f+.27f*up+fill*.7f)*sky.y)+sp*.5f:-1;return o;}
static float enc(float x){x=x<0?0:x;x=x*(1+x*.12f)/(1+x*.55f)*1.18f;return sqrtf(mn(x,1));}
// oblique view: ground keeps its true shape, height goes up the screen by K
#define K .72f
void sprite(int id,float ang,float ph,float px,int w,int h,float ax,float ay,int ss,float soft,unsigned char*base,unsigned char*tint){Obj o={id,0,0,1,ang,ph,1e9};OB=&o;NO=1;HERO=0;V L=nor(v(-.60f,-.22f,.77f));V dir=nor(v(0,-K,-1));float Z=zmax(id);V sun=v(1.12f,1.02f,.86f),sky=v(.72f,.82f,1.f);
 #pragma omp parallel for schedule(dynamic,2)
 for(int y=0;y<h;y++)for(int x=0;x<w;x++){float R=0,G=0,B=0,A=0,T=0,TA=0;for(int j=0;j<ss;j++)for(int i=0;i<ss;i++){float u=(x+(i+.5f)/ss)/px-ax,q=(y+(j+.5f)/ss)/px-ay;V p=v(u,q+K*Z,Z);int m=0,wi=0;int hit=0;for(int s=0;s<150;s++){float d=map(p,&m,&wi);if(d<.05f){hit=1;break;}float tz=p.z/-dir.z;if(d>tz){break;}p=add(p,mul(dir,d));}
   if(hit){V n=nrm(p);float t;V c=shade(p,n,m,L,dir,sun,sky,id<5||id>=70?1.f:id==5?1.8f:id<17?2.6f:id==17?1.2f:3,90,&t);R+=enc(c.x);G+=enc(c.y);B+=enc(c.z);A+=1;if(t>=0){T+=enc(t);TA+=1;}}
   else if(id!=17){V g=v(u,q,0.02f);float s=shadow(g,L,100);float a=ao(g,v(0,0,1),id<5||id>=70?1.f:2.2f);float k=1-(.42f+.58f*s)*(.35f+.65f*a);{float e=mn(mn(x,w-1-x),mn(y,h-1-y))/(px*9);k*=cl(e,0,1);}k=cl(k*soft,0,.52f);A+=k;R+=0;}}
  float n=ss*ss;int I=(y*w+x)*4;if(A>0){base[I]=mn(255,255*R/A);base[I+1]=mn(255,255*G/A);base[I+2]=mn(255,255*B/A);base[I+3]=mn(255,255*A/n+.5f);}if(TA>0){int q=mn(255,255*T/TA*.90f);tint[I]=tint[I+1]=tint[I+2]=q;tint[I+3]=255*TA/n;}}}
// menu picture: perspective scene
void hero(const Obj*obs,int n,int w,int h,int ss,const float*tc,unsigned char*out){OB=obs;NO=n;HERO=1;V L=nor(v(-.72f,.30f,.42f));V sun=v(1.75f,1.05f,.55f),sky=v(.50f,.58f,.85f);V eye=v(0,430,150),at=v(0,0,42);V f=nor(sub(at,eye));V r=nor(v(-f.y,f.x,0));V up=mul(v(r.y*f.z-r.z*f.y,r.z*f.x-r.x*f.z,r.x*f.y-r.y*f.x),-1);float foc=1.18f;
 #pragma omp parallel for schedule(dynamic,2)
 for(int y=0;y<h;y++)for(int x=0;x<w;x++){float R=0,G=0,B=0;for(int j=0;j<ss;j++)for(int i=0;i<ss;i++){float u=((x+(i+.5f)/ss)-w*.5f)/(h*.5f),q=(h*.5f-(y+(j+.5f)/ss))/(h*.5f);V d=nor(add(mul(f,foc*1.6f),add(mul(r,u),mul(up,q))));float t=60;int m=0,wi=0,hit=0;V p=eye;for(int s=0;s<220&&t<1500;s++){p=add(eye,mul(d,t));float a=map(p,&m,&wi),g=gnd(p)*.75f;if(a<.06f+t*.0003f){hit=1;break;}if(g<.05f+t*.0003f){hit=2;break;}t+=mn(a,g);} if(hit)for(int s=0;s<6;s++){p=add(eye,mul(d,t));t+=hit==1?mapd(p):gnd(p)*.7f;} p=add(eye,mul(d,t));
   float sg=mx(dot(d,L),0);float hz=cl(d.z*2.6f+.10f,0,1);V skyc=add(mul(v(1.15f,.58f,.26f),1-hz),mul(v(.16f,.22f,.40f),hz));float cn=fbm(v(d.x*7+3,d.z*26,2));skyc=add(skyc,mul(v(.55f,.27f,.16f),cl((cn-.5f)*2.4f,0,1)*(1-hz*.6f)));skyc=add(skyc,mul(v(1,.6f,.3f),powf(sg,24)*.5f));V c=skyc;
   if(hit){if(hit==1){V nn=nrm(p);float T;const Obj*o=&OB[wi];V lp=mul(rot(sub(p,v(o->x,o->y,0)),cosf(o->a),sinf(o->a)),1/o->s);(void)lp;c=shade(p,nn,m,L,d,sun,sky,2.4f,260,&T);if(T>=0){const float*k=tc+wi*3;c=v(T*pw(k[0])*1.9f+T*T*.05f,T*pw(k[1])*1.9f,T*pw(k[2])*1.9f);c.x*=1.15f;c.z*=.92f;}}
    else{float e=1.2f;V nn=nor(v(gnd(add(p,v(-e,0,0)))-gnd(add(p,v(e,0,0))),gnd(add(p,v(0,-e,0)))-gnd(add(p,v(0,e,0))),2*e));nn=v(-nn.x,-nn.y,nn.z);float g=fbm(mul(p,.05f)),g2=fbm(mul(p,.4f));float road=cl(1.3f-fabsf(p.y-70-18*sinf(p.x*.008f))/46+(g2-.5f),0,1);V a=add(mul(v(.10f,.16f,.045f),.7f+.9f*g),mul(v(.05f,.05f,.02f),g2));a=add(mul(a,1-road),mul(v(.26f,.18f,.10f),road*(.7f+.6f*g2)));float s=shadow(add(p,v(0,0,.4f)),L,260);float o=ao(p,v(0,0,1),3);float nl=mx(dot(nn,L),0);V l=add(mul(sun,nl*s*2.3f),mul(sky,.62f*o));c=v(a.x*l.x,a.y*l.y,a.z*l.z);}
    float fg=1-expf(-mx(t-470,0)*.0011f);c=add(mul(c,1-fg),mul(v(.95f,.52f,.28f),fg*.85f));}
   R+=enc(c.x);G+=enc(c.y);B+=enc(c.z);}
  float k=255.f/(ss*ss);int I=(y*w+x)*3;out[I]=mn(255,R*k);out[I+1]=mn(255,G*k);out[I+2]=mn(255,B*k);}}
