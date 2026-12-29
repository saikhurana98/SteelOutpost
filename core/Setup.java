package com.steeloutpost.core;

import java.io.*;

/** Who plays where: places 0-2 are team 1 (left), 3-7 are team 2 (right). */
public class Setup {
    public static final int CLOSED = 0, OPEN = 1, PC = 2, HUMAN = 3;
    public final int[] kind = new int[World.N]; public final String[] name = {"", "", "", "", "", "", "", ""};
    public int seed = 101, style, hard; public boolean boss;
    public static Setup duel(int seed, int style) { Setup s = new Setup(); s.seed = seed; s.style = style; s.kind[0] = s.kind[3] = HUMAN; return s; }
    public boolean plays(int i) { return kind[i] >= PC; }
    public int count(int side) { int n = 0; for (int i = World.first(side); i < World.last(side); i++) if (plays(i)) n++; return n; }
    public int humans(int side) { int n = 0; for (int i = World.first(side); i < World.last(side); i++) if (kind[i] == HUMAN) n++; return n; }
    /** boss tanks belong to a team 2 made only of PC players */
    public boolean bossOk() { return count(1) > 0 && humans(1) == 0; }
    public void write(DataOutputStream o) throws IOException { o.writeInt(seed); o.writeByte(style); o.writeByte(hard); o.writeBoolean(boss); for (int i = 0; i < World.N; i++) { o.writeByte(kind[i]); o.writeUTF(name[i]); } }
    public static Setup read(DataInputStream i) throws IOException {
        Setup s = new Setup(); s.seed = i.readInt(); s.style = World.chk(i.readByte(), 0, 2); s.hard = World.chk(i.readByte(), 0, 3); s.boss = i.readBoolean();
        for (int k = 0; k < World.N; k++) { s.kind[k] = World.chk(i.readByte(), 0, 3); s.name[k] = clean(i.readUTF()); } return s;
    }
    public static String clean(String n) { n = n.replace('\n', ' ').replace('\r', ' ').replace('\t', ' ').trim();
        if (n.length() <= 14) return n;
        return n.substring(0, Character.isHighSurrogate(n.charAt(13)) ? 13 : 14); }
}
