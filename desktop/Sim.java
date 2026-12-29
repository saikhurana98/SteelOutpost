import com.steeloutpost.core.*;
public class Sim { static boolean X; public static void main(String[] a) { X=a.length>0;
  // every seed: all three lanes must connect base to base
  for (int s=0;s<3000;s++) for(int big=0;big<2;big++){ Setup u=Setup.duel(s,0); if(big==1) for(int k=0;k<6;k++) u.kind[k]=2; World w=new World(u,true); for(int l=0;l<3;l++) for(int x=w.Z;x<w.W-w.Z;x++){ int y=Math.round(w.laneY[l][x]); for(int d=-2;d<3;d++) if(w.terrain[(y+d)*w.W+x]!=0&&(y+d)>0&&(y+d)<w.H-1) throw new RuntimeException("lane closed "+s);
     if(x>w.Z && Math.abs(y-Math.round(w.laneY[l][x-1]))>1) throw new RuntimeException("lane jump "+s);} }
  System.out.println("6000 maps: three paths open");
  for (int i=0;i<Level.ALL.length;i++) for(int k=0;k<2;k++){
    int win=0; float tt=0; String s="";
    for(int r=0;r<6;r++){ World w=Level.ALL[i].start(X); World.Bot b=new World.Bot(w,0); b.think = k==0?3f+r*.1f:1f+r*.07f; b.size=k==0?7:12; b.growth=k==0?2:3; b.maxArmy=k==0?22:40; b.firstAttack=k==0?200:240; b.maxBuild=k==0?11:19; b.workersPer=k==0?2:3; w.bots.add(b);
      long t0=System.nanoTime(); while(w.winner<0&&w.time<2400) {w.step(); w.events.clear();} if(w.winner==0) win++; tt+=w.time; s+=" "+w.winner+"@"+(int)(w.time/60)+"m"; }
    System.out.println("L"+(i+1)+(k==0?" casual":" good  ")+" wins "+win+"/6 avg "+(int)(tt/6)+"s"+s);
  }
  int[] c=new int[3]; long t0=System.nanoTime(); long n=0; for(int s=0;s<30;s++){ World w=new World(100+s,0,true); for(int t=0;t<6;t+=3) if(t<4) w.bots.add(new World.Bot(w,t)); while(w.winner<0&&w.time<2400){w.step();w.events.clear();n++;} c[w.winner+1]++; }
  System.out.println("equal bots: none "+c[0]+" left "+c[1]+" right "+c[2]+"  us/tick "+(System.nanoTime()-t0)/1000/n);
}}
