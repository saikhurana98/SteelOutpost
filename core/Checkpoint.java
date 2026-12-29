package com.steeloutpost.core;

import java.io.*;
import static com.steeloutpost.core.World.*;

/** A bounded, versioned battle save. W supplies the entity table and economy.
 * The extension restores exact values and state deliberately omitted from W. */
final class Checkpoint {
    static byte[] save(World w, int host, byte[] snapshot) throws IOException {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(buf);
        o.writeByte('H'); o.writeByte(1); o.writeByte(host);
        w.setup.write(o);
        o.write(snapshot);
        new Checkpoint(o, null).transfer(w);
        return buf.toByteArray();
    }

    static World load(byte[] bytes, int player) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (in.readByte() != 'H' || in.readByte() != 1) throw new IOException("checkpoint version");
        chk(in.readByte(), 0, N);
        Setup setup = Setup.read(in);
        if (setup.kind[chk(player,0,N-1)] != Setup.HUMAN || setup.count(0)==0 || setup.count(1)==0 ||
            in.readByte() != 'W') throw new IOException("invalid succession");
        World w = Level.battle(setup);
        w.apply(in);
        w.events.clear();
        w.fields.clear();
        new Checkpoint(null, in).transfer(w);
        if (in.available() != 0) throw new IOException("checkpoint length");
        w.rebuildGrid();
        return w;
    }

    // Share field order between readers and writers. Never deserialize objects from peers.
    private final DataOutputStream out;
    private final DataInputStream in;
    private Checkpoint(DataOutputStream out, DataInputStream in) { this.out=out; this.in=in; }
    private int integer(int v) throws IOException {
        if (in != null) return in.readInt();
        out.writeInt(v); return v;
    }
    private int small(int v, int min, int max) throws IOException {
        if (in != null) return chk(in.readByte(),min,max);
        out.writeByte(v); return v;
    }
    private float number(float v) throws IOException {
        if (in == null) out.writeFloat(v);
        else { v=in.readFloat(); if (Float.isNaN(v) || Float.isInfinite(v)) throw new IOException("invalid number"); }
        return v;
    }
    private void array(float[] a) throws IOException {
        for (int i=0;i<a.length;i++) a[i]=number(a[i]);
    }
    private void transfer(World w) throws IOException {
        w.nextId=integer(w.nextId);
        w.bossCount=integer(w.bossCount);
        w.bossEvery=number(w.bossEvery);
        w.time=number(w.time);
        if (in==null) out.writeLong(w.rnd.state); else w.rnd.state=in.readLong();
        array(w.incomeMul); array(w.baseHp); array(w.packAt);
        for (int s=0;s<2;s++) w.packLane[s]=small(w.packLane[s],0,2);
        for (Building b:w.buildings) {
            b.progress=number(b.progress); b.cd=number(b.cd); b.safe=number(b.safe);
            b.train=number(b.train); b.full=number(b.full); b.up=number(b.up);
            b.target=integer(b.target); b.rally=integer(b.rally);
            int n=small(b.queue.size(),0,20);
            if (in==null) for (int type:b.queue) out.writeByte(type);
            else {
                b.queue.clear();
                for (int k=0;k<n;k++) b.queue.add(chk(in.readByte(),0,KINDS-1));
            }
        }
        for (Unit u:w.units) {
            u.x=number(u.x); u.y=number(u.y); u.hp=number(u.hp); u.face=number(u.face);
            u.target=integer(u.target); u.lane=small(u.lane,-1,2); u.wp=small(u.wp,0,4);
            u.tx=number(u.tx); u.ty=number(u.ty); u.hx=number(u.hx); u.hy=number(u.hy);
            u.cd=number(u.cd); u.stuck=number(u.stuck); u.heat=number(u.heat);
            u.wave=small(u.wave?1:0,0,1)==1; u.job=integer(u.job); u.jobO=integer(u.jobO);
            u.path=integer(u.path); u.jobT=number(u.jobT);
            if (in!=null) { u.rx=u.x; u.ry=u.y; }
        }
        // Preserve bot insertion order even when someone had already left.
        if (in!=null) { w.bots.clear(); w.brains[0]=w.brains[1]=null; }
        int count=small(w.bots.size(),0,N);
        boolean[] seen=new boolean[N];
        for (int k=0;k<count;k++) {
            int team=small(in==null?w.bots.get(k).team:0,0,N-1);
            if (seen[team] || w.setup.kind[team]!=Setup.PC) throw new IOException("bot seat");
            seen[team]=true;
            if (in!=null) w.addBot(new Bot(w,team),true);
            Bot b=w.bots.get(k);
            b.timer=number(b.timer); b.want=small(b.want,-1,KINDS-1); b.waves=integer(b.waves);
            b.hx=number(b.hx); b.hy=number(b.hy); b.helpUntil=number(b.helpUntil);
            b.firstAttack=number(b.firstAttack); b.think=number(b.think);
            b.size=integer(b.size); b.growth=integer(b.growth); b.maxArmy=integer(b.maxArmy);
            b.maxBuild=integer(b.maxBuild); b.workersPer=integer(b.workersPer);
            b.lanes=integer(b.lanes); b.workerCap=integer(b.workerCap);
            b.upgrades=small(b.upgrades?1:0,0,1)==1; b.pack=small(b.pack?1:0,0,1)==1;
        }
        for (Brain b:w.brains) if (b!=null) {
            b.first=number(b.first); b.minWant=number(b.minWant); b.growth=number(b.growth);
            b.careful=number(b.careful); b.need=number(b.need); b.pace=number(b.pace);
            b.two=small(b.two?1:0,0,1)==1;
            b.state=integer(b.state); b.leg=integer(b.leg);
            b.lane1=small(b.lane1,0,2); b.lane2=small(b.lane2,0,2);
            b.target=small(b.target,-1,N-1); b.attacks=integer(b.attacks);
            b.timer=number(b.timer); b.legT=number(b.legT); b.endT=number(b.endT);
            b.startPower=number(b.startPower); b.shareT=number(b.shareT); b.joinT=number(b.joinT);
            b.wantMix=number(b.wantMix);
            array(b.threat); array(b.tx); array(b.ty); array(b.helpT); array(b.mix);
        }
    }
}
