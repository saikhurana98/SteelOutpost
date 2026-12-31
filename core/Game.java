package com.steeloutpost.core;

import java.io.*;
import java.util.*;

/** Screens, on-screen buttons, touch control and Wi-Fi play. Virtual screen is always 720 high. */
public final class Game {
    public static final int MENU = 0, LEVELS = 1, HELP = 2, MULTI = 3, LOBBY = 4, JOIN = 5, PLAY = 6;
    static final int BLUE = 0xFF3D8BFD, RED = 0xFFE5483B, DARK = 0xFF1B221C, INK = 0xFFF6F2E6, DIM = 0xFFBAC4B7, GOLD = 0xFFF2BE4E, OFF = 0xFF8D978F;
    static final int[] COLOURS = {BLUE, 0xFFA777F6, 0xFF22BFA8, RED, 0xFFF0912E, 0xFFDD4C97, 0xFFF0D23C, 0xFFCDD3DA};
    static final int[] RC = {0xFFC6D1DA, 0xFFFF8A7A, 0xFFF2C14E};
    static final String[] RNAME = {"STEEL", "FOOD", "GOLD"}, LANE = {"TOP PATH", "MIDDLE PATH", "BOTTOM PATH"}, STY = {"GREEN LAND", "DESERT", "SNOW"};
    // Spectators have a protocol slot outside the playable range. me is only a camera reference for them.
    static final int VIEWER = World.N;
    boolean watching;
    boolean local = Net.lan();
    final String[] listed = new String[4];
    int speed = 1;
    final Plat p; public int screen = MENU; public float vw = 1280; final Scene scene = new Scene(this);
    public World w; public int me; public int level; boolean battle, guest; public Setup su = new Setup(); Net net; final ArrayList<Net.Peer> peers = new ArrayList<Net.Peer>();
    int tab = 0, placing = -1, px, py, buddy, pick, group, many = 1; boolean extreme; float slow = 1 / 60f; boolean box, paused, over, dirty; float acc, snapT, overT, clock, bossMsg;
    float checkpointT;
    public float camX, camY, z = 1; public String msg = ""; float msgT; String ip = "";
    final float[] quiet = new float[10]; float baseWarn; float lastHp = -1; boolean soundOn;
    static class Btn { int id; float x, y, w, h; boolean on; }
    final ArrayList<Btn> btns = new ArrayList<Btn>();

    public Game(Plat p) {
        this.p = p; soundOn = p.load("sound", 1) == 1; su.style = lim(p.load("style", 0)); su.hard = Math.max(0, Math.min(3, p.load("hard", 0))); extreme = p.load("extreme", 0) == 1; su.boss = p.load("boss", 1) == 1; su.kind[0] = Setup.HUMAN; su.name[0] = me();
        for (int i = 1; i < World.N; i++) { int k = p.load("place" + i, i > 5 ? Setup.CLOSED : Setup.PC); su.kind[i] = k < 0 || k > 2 ? Setup.PC : k; }
    }
    static int lim(int v) { return Math.max(0, Math.min(2, v)); }
    String me() { String n = Setup.clean(p.device()); return n.length() == 0 ? "Player" : n; }
    void snd(int id, float v) { if (soundOn && v > .02f) p.sound(id, v); }
    void say(String s) { msg = s; msgT = 2.6f; }
    String key() { return extreme ? "unlockedX" : "unlocked"; }
    int unlocked() { return Math.max(1, Math.min(Level.ALL.length, p.load(key(), 1))); }
    int colour(int t) { return COLOURS[t]; }
    String who(int t) { if (t == me && !watching) return "YOU"; if (!battle) return "ENEMY"; Setup s = w == null ? su : w.setup; if (s.kind[t] == Setup.HUMAN && s.name[t].length() > 0) return s.name[t]; int n = 0, k = 0; for (int i = World.first(World.side(t)); i < World.last(World.side(t)); i++) if (s.kind[i] == Setup.PC) { n++; if (i <= t) k++; } return n > 1 ? "PC " + k : "PC"; }
    boolean won() { return w.winner == World.side(me); }
    boolean left() { return World.side(me) == 0; }
    /** nobody else is connected, so the game may be paused */
    boolean alone() { return !guest && peers.isEmpty(); }
    int friend() { int f = World.first(World.side(me)), n = World.last(World.side(me)) - f; for (int i = 0; i < n; i++) { int t = f + (buddy + i) % n; if (t != me && w.active[t]) { buddy = t - f; return t; } } return -1; }

    // ---------------------------------------------------------------- start / stop
    public void startLevel(int i) { level = i; watching = false; closeNet(); battle = false; guest = false; begin(Level.ALL[i].start(extreme), 0); }
    void begin(World nw, int team) {
        w = nw; me = team; screen = PLAY; tab = 0; placing = -1; box = false; paused = false; over = false; acc = 0; snapT = 0; lastHp = -1; msgT = 0; z = 1; bossMsg = 0; baseWarn = 0; buddy = 0; pick = 0; group = 0; scene.clear(); home(me); speed = 1; if (watching) overview();
    }
    void overview() {
        camX = w.W * World.T / 2f;
        camY = w.H * World.T / 2f;
        setZoom(Math.min((vw - 40) / (w.W * World.T), (720 - TOP - BAR) / (w.H * World.T + 60)));
    }
    void home(int t) { camX = (w.hqX(t) + 1.5f) * World.T + (World.side(t) == 0 ? 280 : -280); camY = (w.hqY(t) + 1.5f) * World.T - 10; clampCam(); }
    void closeNet() { if (net != null) { for (Net.Peer q : peers) q.quit(true); net.close(); net = null; } peers.clear(); p.multicast(false); }
    void openLobby() {
        battle = true; guest = false; over = false; me = 0; w = null; screen = LOBBY; for (int i = 0; i < World.N; i++) if (su.kind[i] == Setup.HUMAN) su.kind[i] = Setup.PC; su.kind[0] = Setup.HUMAN; su.name[0] = me(); newMap();
        net = Net.create(); p.multicast(true); net.host(p.device());
    }
    void newMap() { su.seed = 101 + new Random().nextInt(900); }
    void startBattle() {
        if (su.count(0) == 0 || su.count(1) == 0) { say("Each team needs at least one player"); snd(Plat.ERROR, .6f); return; }
        Setup g = new Setup(); g.seed = su.seed; g.style = su.style; g.hard = su.hard; g.boss = su.boss && su.bossOk(); for (int i = 0; i < World.N; i++) { g.kind[i] = su.plays(i) ? su.kind[i] : Setup.CLOSED; g.name[i] = su.name[i]; }
        if (watching) { g.kind[0] = Setup.PC; g.name[0] = ""; }
        net.playing(true);
        for (Net.Peer q : peers) if (q.named) q.send(setupMsg('S', g, q.slot));
        World nw = Level.battle(g); nw.recordNet = !peers.isEmpty(); begin(nw, me); checkpointT = snapT = 1; if (!watching && !peers.isEmpty()) say("Fight together!");
    }
    static byte[] setupMsg(int c, Setup s, int slot) { try { ByteArrayOutputStream bo = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(bo); o.writeByte(c); o.writeByte(slot); s.write(o); return bo.toByteArray(); } catch (IOException e) { return new byte[]{'P'}; } }
    /** after a battle: everyone returns to the lobby, still connected */
    void toLobby() { w = null; over = false; paused = false; screen = LOBBY; if (guest) return; if (net == null) { openLobby(); return; } net.playing(false); newMap(); dirty = true; }
    void leave() {
        if (watching) { if (guest) su = new Game(p).su; closeNet(); w = null; guest = watching = false; screen = MULTI; return; }
        if (!battle) { closeNet(); w = null; screen = LEVELS; return; }
        if (guest) { su = new Game(p).su; closeNet(); w = null; guest = false; screen = MULTI; return; }
        if (peers.isEmpty()) toLobby(); else { closeNet(); w = null; screen = MULTI; }
    }
    public boolean back() {
        if (screen == MENU) return false;
        if (screen == PLAY) { if (placing >= 0) placing = -1; else if (pick > 0) pick = 0; else if (over) { if (battle && !watching) toLobby(); else leave(); } else paused = !paused; }
        else if (screen == LOBBY || screen == JOIN) { if (guest) su = new Game(p).su; closeNet(); guest = false; screen = MULTI; }
        else screen = MENU;
        return true;
    }
    public void sleep() { if (screen == PLAY && !over) paused = true; cancelTouch(); }

    // ---------------------------------------------------------------- update
    public void update(float dt) {
        dt = Math.min(dt, .1f); clock += dt; msgT -= dt; baseWarn -= dt; bossMsg -= dt;
        for (int i = 0; i < quiet.length; i++) quiet[i] -= dt;
        if (net != null) netUpdate();
        if (screen != PLAY || w == null) return;
        slow += (dt - slow) * .02f; scene.low = scene.low ? slow > 1 / 48f : slow > 1 / 33f; // fewer details on slow phones
        if (!guest && !(paused && alone()) && !over) {
            acc += dt * speed; int n = 0; while (acc >= World.DT && n++ < 4 * speed) { acc -= World.DT; w.step(); } if (n >= 4 * speed) acc = 0;
            checkpointT += dt;
            if (!peers.isEmpty() && ((snapT += dt) > (w.units.size() > 300 ? .15f : .1f) || w.winner >= 0)) {
                snapT = 0;
                try {
                    byte[] snapshot = w.snapshot();
                    net.snapshot(peers, snapshot);
                    if (checkpointT >= 1 && net.canMigrate(peers)) {
                        net.checkpoint(peers, Checkpoint.save(w, watching ? VIEWER : me, snapshot));
                        checkpointT = 0;
                    }
                } catch (IOException e) { say("Wi-Fi error"); }
            }
        }
        float k = Math.min(1, dt * (guest ? 9 : 16));
        for (World.Unit u : w.units) {
            float dx = (u.x - u.rx) * k, dy = (u.y - u.ry) * k, d = (float) Math.hypot(dx, dy); u.rx += dx; u.ry += dy; if (dt > 0) { u.anim += d; u.mv += ((d / dt > 12 ? 1 : 0) - u.mv) * Math.min(1, dt * 10); }
            if (u.sel && u.dead) u.sel = false;
        }
        for (World.Ev e : w.events) event(e); w.events.clear(); if (!(paused && alone())) scene.update(dt);
        World.Building h = w.hq(me); if (h != null) { if (lastHp >= 0 && h.hp < lastHp - .5f && baseWarn < -6) baseWarn = 3; lastHp = h.hp; }
        if (w.winner >= 0 && !over) finish();
        if (over) overT += dt;
    }
    void finish() {
        over = true; overT = 0; placing = -1; paused = false;
        if (watching) return;
        if (won()) { snd(Plat.WIN, 1); if (!battle && level + 2 > unlocked()) p.save(key(), Math.min(Level.ALL.length, level + 2)); } else snd(Plat.LOSE, 1);
    }
    void event(World.Ev e) {
        boolean mine = !watching && e.team == me, pal = !watching && !World.foe(e.team, me);
        if (e.type == World.E_BOSS) { bossMsg = 5; snd(Plat.LOSE, .9f); return; }
        if (e.type == World.E_HELP) { if (pal && !mine) { say(who(e.team) + " needs help!"); msgT = 5; snd(Plat.ERROR, 1); } return; }
        if (e.type == World.E_GIFT) { String a = World.GIFT + " " + RNAME[lim((int) e.x)].toLowerCase(Locale.US); int to = (int) e.y; if (mine) say("You sent " + a + " to " + who(to)); else if (to == me) say(who(e.team) + " sent you " + a); else return; snd(Plat.BUILT, .7f); return; }
        if (e.type == World.E_READY) { if (mine && quiet[Plat.BUILT] <= 0) { quiet[Plat.BUILT] = .3f; snd(Plat.BUILT, .4f); } return; }
        scene.event(e);
        float hw = vw / 2 / z, hh = 360 / z; float v = Math.abs(e.x - camX) < hw && Math.abs(e.y - camY) < hh ? .8f : .12f;
        int s = e.type == World.E_SHOT ? Plat.SHOT : e.type == World.E_ROCKET || e.type == World.E_FLAME ? Plat.ROCKET : e.type == World.E_SHELL || e.type == World.E_ARTY || e.type == World.E_BLAST || e.type == World.E_BOOM ? Plat.BOOM : e.type == World.E_BUILT && mine ? Plat.BUILT : -1;
        if (e.type == World.E_FLAME) v *= .4f; if (s >= 0 && quiet[s] <= 0) { quiet[s] = s == Plat.SHOT ? .09f : e.type == World.E_FLAME ? .3f : .15f; snd(s, s == Plat.SHOT ? v * .5f : s == Plat.BUILT ? .6f : v); }
        if (e.type == World.E_BUILT && mine) say("Building ready");
    }

    // ---------------------------------------------------------------- Wi-Fi
    void netUpdate() {
        if (net.demoted) {
            net.demoted = false;
            for (Net.Peer peer : peers) peer.abandon();
            peers.clear();
            guest = true;
            over = false;
            say("Rejoining as a player");
        }
        byte[] save = net.promotion;
        if (save != null) {
            net.promotion = null;
            try {
                if (watching) throw new IOException();
                World restored = Checkpoint.load(save, net.hostSeat);
                peers.clear();
                guest = false;
                battle = true;
                su = restored.setup;
                begin(restored, net.hostSeat);
                restored.recordNet = true;
                checkpointT = snapT = 1;
                say("You are now hosting");
            } catch (IOException | RuntimeException invalid) {
                closeNet(); guest = false; w = null; screen = MULTI;
                say("Could not restore battle");
                return;
            }
        }
        if (guest || screen == JOIN) guestNet(); else hostNet();
    }
    void hostNet() {
        if (net.state == Net.FAILED && screen == LOBBY && net.server == null) { net.state = Net.OFF; say(Net.ROOMS ? "Room server offline. You can still play locally." : "Friends cannot join: this phone could not open a Wi-Fi game"); msgT = 5; }
        Net.Peer q; while ((q = net.arrivals.poll()) != null) { if ((screen != LOBBY && screen != PLAY) || (screen == PLAY && over) || peers.size() >= World.N + 7) q.quit(true); else peers.add(q); }
        for (int k = peers.size() - 1; k >= 0; k--) {
            q = peers.get(k); byte[] b; boolean bye = false;
            while ((b = q.in.poll()) != null) try {
                DataInputStream i = new DataInputStream(new ByteArrayInputStream(b)); int c = i.readByte();
                if (c == 'V' && !q.named && !over && (screen == PLAY || screen == LOBBY)) {
                    q.slot = VIEWER;
                    q.named = true;
                    if (screen == PLAY) {
                        w.recordNet = true; speed = 1; paused = false;
                        q.send(setupMsg('S', w.setup, VIEWER));
                        snapT = 1;
                    } else dirty = true;
                    say("Spectator joined");
                }
                else if (c == 'N' && !q.named && screen != LOBBY) bye = true;
                else if (c == 'N' && !q.named && screen == LOBBY) { int s = freePlace(); if (s < 0) { bye = true; break; } q.named = true; q.slot = s; su.kind[s] = Setup.HUMAN; su.name[s] = Setup.clean(i.readUTF()); if (su.name[s].length() == 0) su.name[s] = "Player"; dirty = true; say(su.name[s] + " joined"); snd(Plat.BUILT, .7f); }
                else if (c == 'M' && q.named && q.slot != VIEWER && screen == LOBBY) { int s = World.chk(i.readByte(), 0, World.N - 1); if (su.kind[s] != Setup.HUMAN) { su.kind[q.slot] = su.kind[s] == Setup.CLOSED ? Setup.OPEN : su.kind[s]; su.kind[s] = Setup.HUMAN; su.name[s] = su.name[q.slot]; su.name[q.slot] = ""; q.slot = s; dirty = true; } }
                else if (c == 'C' && q.named && q.slot != VIEWER && screen == PLAY && w != null && w.active[q.slot]) remote(i, q.slot);
                else if (c == 'Q') bye = true;
            } catch (IOException e) { /* ignore a broken message */ }
            if (bye || q.state == Net.LOST || q.state == Net.FAILED) {
                peers.remove(k); q.quit(bye);
                if (q.named && q.slot != VIEWER) gone(q.slot);
                if (peers.isEmpty() && w != null) { w.recordNet = false; w.netEvents.clear(); }
            }
        }
        if (dirty && screen == LOBBY) { dirty = false; for (Net.Peer o : peers) if (o.named) o.send(setupMsg('L', su, o.slot)); }
    }
    int freePlace() { for (int want = Setup.OPEN; want <= Setup.PC; want++) for (int i = 0; i < World.N; i++) if (su.kind[i] == want) return i; return -1; }
    void gone(int slot) {
        String n = su.name[slot]; su.kind[slot] = Setup.PC; su.name[slot] = ""; dirty = true;
        if (screen == PLAY && w != null && !over) {
            if (!watching && w.team(0) + w.team(1) == 2) w.winner = World.side(me); else { checkpointT = 1; w.setup.kind[slot] = Setup.PC; w.addBot(Level.helper(w, slot), true); }
            say(n + " left" + (w.winner >= 0 ? "" : ". A PC now plays for them")); msgT = 5;
        } else say(n + " left");
    }
    void guestNet() {
        Net.Peer q = net.link; if (q == null) return;
        if (q.state == Net.ON && !q.named) { q.named = true; try { ByteArrayOutputStream bo = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(bo); o.writeByte(watching ? 'V' : 'N'); o.writeUTF(me()); q.send(bo.toByteArray()); } catch (IOException e) { /* cannot happen */ } }
        byte[] b; boolean bye = false;
        while (!bye && (b = q.in.poll()) != null) try {
            DataInputStream i = new DataInputStream(new ByteArrayInputStream(b)); int c = i.readByte();
            if (c == 'L') { int s = World.chk(i.readByte(), 0, VIEWER); if ((s == VIEWER) != watching) throw new IOException(); Setup n = Setup.read(i); su = n; guest = true; battle = true; if (screen != PLAY || over) { w = null; me = watching ? 0 : s; screen = LOBBY; over = false; } }
            else if (c == 'S') { int s = World.chk(i.readByte(), 0, VIEWER); if ((s == VIEWER) != watching) throw new IOException(); Setup n = Setup.read(i); if (n.count(0) == 0 || n.count(1) == 0 || (!watching && !n.plays(s))) throw new IOException("bad setup"); guest = true; battle = true; begin(new World(n, false), watching ? 0 : s); if (!watching) say("Fight together!"); }
            else if (c == 'W' && screen == PLAY && w != null && !over) w.apply(i);
            else if (c == 'Q') bye = true;
        } catch (IOException e) { say("Wi-Fi data error"); }
        if (bye || q.state == Net.LOST || q.state == Net.FAILED) {
            boolean lost = q.state != Net.FAILED, in = screen == PLAY && w != null && !over;
            if (in && !watching && w.team(0) + w.team(1) == 2) { w.winner = World.side(me); say("The other player left"); return; }
            if (over && screen == PLAY) return; // keep the result on screen
            boolean j = screen == JOIN; closeNet(); w = null; guest = false; su = new Game(p).su;
            if (j && !bye) { say(!local ? "Could not join. Check the room code and connection." : "Could not connect. Check Wi-Fi, address, and that all phones have the same version"); msgT = 6; search(); } else { screen = MULTI; say(j ? "That game is full or already started" : lost && !bye ? "Connection lost. The battle has ended" : "The host left. The battle has ended"); msgT = 5; }
        }
    }
    void search() { screen = JOIN; net = Net.create(); p.multicast(local); if (local) net.search(watching); }

    // ---------------------------------------------------------------- commands (local or sent to the host)
    void remote(DataInputStream i, int t) throws IOException { // always acts for the sender's own place
        int c = i.readByte();
        if (c == 1) { int b = i.readByte(), x = i.readByte(), y = i.readByte(); w.build(t, b, x, y); }
        else if (c == 2) w.hire(t, i.readByte());
        else if (c == 3) { int m = i.readByte(); float x = i.readFloat(), y = i.readFloat(); int g = i.readInt(); w.command(t, m, x, y, g, ids(i)); }
        else if (c == 4) { int l = i.readByte(); w.attackLane(t, l, ids(i)); }
        else if (c == 5) { int k = i.readByte(), to = i.readByte(); w.give(t, k, to); }
        else if (c == 6) w.askHelp(t);
        else if (c == 7) w.upgrade(t, i.readInt());
    }
    static int[] ids(DataInputStream i) throws IOException { int[] a = new int[World.chk(i.readShort(), 0, 200)]; for (int k = 0; k < a.length; k++) a[k] = i.readInt(); return a; }
    /** sends a command: numbers as bytes, floats and ints as they are */
    void sendCmd(int c, int[] ids, Object... v) {
        try { ByteArrayOutputStream bo = new ByteArrayOutputStream(); DataOutputStream o = new DataOutputStream(bo); o.writeByte('C'); o.writeByte(c);
            for (Object a : v) if (a instanceof Byte) o.writeByte((Byte) a); else if (a instanceof Float) o.writeFloat((Float) a); else o.writeInt((Integer) a);
            if (ids != null) { o.writeShort(ids.length); for (int i : ids) o.writeInt(i); } if (net != null && net.link != null) net.link.send(bo.toByteArray()); } catch (IOException e) { say("Wi-Fi error"); }
    }
    void no(String s) { say(s); snd(Plat.ERROR, .6f); }
    void doBuild(int t, int x, int y) {
        String e = w.canBuild(me, t); if (e == null) e = w.canPlace(me, t, x, y); if (e != null) { no(e); return; }
        if (guest) sendCmd(1, null, (byte) t, (byte) x, (byte) y); else w.build(me, t, x, y);
        placing = -1; say(World.BN[t] + " started");
    }
    void doHire(int t) {
        int n = 0; String e = null; float gold = w.res[me][World.GOLD]; int room = w.maxPop - w.pop[me]; for (int q : w.queued[me]) room -= q;
        while (n < many && (e = w.canHire(me, t)) == null) { if (guest) { if (gold < World.U_GOLD[t] || n >= room) break; gold -= World.U_GOLD[t]; sendCmd(2, null, (byte) t); } else if ((e = w.hire(me, t)) != null) break; n++; }
        if (n == 0 && e != null) no(e); else if (n > 1) say(n + " hired");
    }
    World.Building picked() { if (pick > 0) for (World.Building b : w.buildings) if (b.id == pick && b.team == me && !b.dead) return b; pick = 0; return null; }
    void doUpgrade() { World.Building b = picked(); if (b == null) return; String e = w.canUpgrade(me, b); if (e != null) { no(e); return; } if (guest) sendCmd(7, null, b.id); else w.upgrade(me, b.id); say(World.BN[b.type] + ": upgrade started"); }
    int[] selected() { int n = 0; for (World.Unit u : w.units) if (u.sel && !u.dead) n++; int[] a = new int[Math.min(n, 200)]; n = 0; for (World.Unit u : w.units) if (u.sel && !u.dead && n < a.length) a[n++] = u.id; return a; }
    void selectAll(boolean v) { for (World.Unit u : w.units) u.sel = v && u.team == me && u.type != World.WORKER; }
    void doOrder(int mode, float x, float y, int target) {
        int[] s = selected(); if (s.length == 0) return; if (guest) sendCmd(3, s, (byte) mode, x, y, target); else w.command(me, mode, x, y, target, s); scene.order(x, y, mode == World.ATTACK);
    }
    int[] army() { int[] s = selected(); if (s.length == 0) { selectAll(true); s = selected(); } if (s.length == 0) no("No army yet - hire riflemen"); return s; }
    void doLane(int l) { int[] s = army(); if (s.length == 0) return; if (guest) sendCmd(4, s, (byte) l); else w.attackLane(me, l, s); say(s.length + " attacking by the " + LANE[l].toLowerCase(Locale.US)); }
    void doGive(int k) { int f = friend(); if (f < 0) return; if (w.res[me][k] < World.GIFT) { no("You need " + World.GIFT + " " + RNAME[k].toLowerCase(Locale.US) + " first"); return; } if (guest) sendCmd(5, null, (byte) k, (byte) f); else w.give(me, k, f); }
    void doHelp() { if (w.hq(me) == null) { no("Your base is gone"); return; } if (guest) sendCmd(6, null); else w.askHelp(me); say("Your team has been told. PC friends are coming"); }

    // ---------------------------------------------------------------- touch
    int id1 = -1, id2 = -1, press = -1; float x1, y1, x2, y2, sx, sy, pinch; boolean drag, mini; float tapT = -9; int tapType = -1;
    void cancelTouch() { id1 = id2 = press = -1; drag = false; mini = false; }
    public void touch(int act, int id, float x, float y) { // 0 down 1 move 2 up 3 cancel
        if (act == 3) { cancelTouch(); return; }
        if (act == 0) {
            if (id1 < 0) {
                id1 = id; x1 = sx = x; y1 = sy = y; drag = false; mini = false; press = -1;
                for (int i = btns.size() - 1; i >= 0; i--) { Btn b = btns.get(i); if (x >= b.x && x < b.x + b.w && y >= b.y && y < b.y + b.h) { press = b.id; break; } }
                if (press < 0 && live() && inMini(x, y)) { mini = true; toMini(x, y); }
                else if (press < 0 && live() && (y > 720 - BAR || y < TOP)) press = 0;
            } else if (id2 < 0 && press < 0 && !mini && live()) { id2 = id; x2 = x; y2 = y; pinch = (float) Math.hypot(x1 - x2, y1 - y2); drag = false; }
            return;
        }
        if (act == 1) {
            float ox = x1, oy = y1;
            if (id == id1) { x1 = x; y1 = y; } else if (id == id2) { x2 = x; y2 = y; } else return;
            if (!live()) return;
            if (id2 >= 0) { float d = (float) Math.hypot(x1 - x2, y1 - y2); if (pinch > 20) setZoom(z * d / pinch); pinch = d; return; }
            if (id != id1 || press >= 0) return;
            if (mini) { toMini(x, y); return; }
            if (!drag && Math.hypot(x - sx, y - sy) > 20) { drag = true; ox = x; oy = y; }
            if (drag && !box) { camX -= (x1 - ox) / z; camY -= (y1 - oy) / z; clampCam(); }
            return;
        }
        if (id == id2) { id2 = -1; id1 = -1; drag = false; return; }
        if (id != id1) return;
        boolean two = id2 >= 0; int pr = press; boolean dr = drag, mi = mini; cancelTouch(); if (two || mi) return;
        if (pr > 0) { for (Btn b : btns) if (b.id == pr && x >= b.x - 12 && x < b.x + b.w + 12 && y >= b.y - 12 && y < b.y + b.h + 12) { click(pr, b.on); return; } return; }
        if (pr == 0 || !live()) return;
        if (box) { if (dr) boxSelect(wx(sx), wy(sy), wx(x), wy(y)); else say("Drag a box around your army"); return; }
        if (!dr && !watching) tap(wx(x), wy(y));
    }
    boolean live() { return screen == PLAY && w != null && !paused && !over; }
    float wx(float x) { return (x - vw / 2) / z + camX; } float wy(float y) { return (y - 360) / z + camY; }
    void setZoom(float v) { float lo = Math.min(.36f, (720 - TOP - BAR) / (w.H * World.T + 60f)); z = Math.max(lo, Math.min(1.7f, v)); clampCam(); }
    static final float TOP = 104, BAR = 140;
    void clampCam() {
        float hw = vw / 2 / z, ww = w.W * World.T, wh = w.H * World.T;
        camX = hw * 2 > ww + 40 ? ww / 2 : Math.max(hw - 20, Math.min(ww - hw + 20, camX));
        float up = (360 - TOP) / z, dn = (360 - BAR) / z; camY = up + dn > wh ? (up + wh - dn) / 2 : Math.max(up - 40, Math.min(wh - dn + 20, camY));
    }
    static final float MW = 240, MY = TOP + 12; float mh() { return MW * w.H / w.W; }
    float miniX() { return vw - MW - 14; }
    boolean inMini(float x, float y) { return x >= miniX() - 8 && y >= MY - 8 && y <= MY + mh() + 8; }
    void toMini(float x, float y) { camX = (x - miniX()) / MW * w.W * World.T; camY = (y - MY) / mh() * w.H * World.T; clampCam(); }

    void boxSelect(float ax, float ay, float bx, float by) {
        int n = 0; float l = Math.min(ax, bx), r = Math.max(ax, bx), t = Math.min(ay, by), b = Math.max(ay, by);
        for (World.Unit u : w.units) { u.sel = u.team == me && u.type != World.WORKER && u.rx > l && u.rx < r && u.ry > t && u.ry - 14 < b; if (u.sel) n++; }
        box = false; say(n == 0 ? "No army in the box" : n + " selected. Tap the map or choose a path"); if (n > 0) snd(Plat.CLICK, .5f);
    }
    void tap(float x, float y) {
        if (placing >= 0) { int s = World.B_SIZE[placing]; px = Math.max(0, Math.min(w.W - s, Math.round(x / World.T - s / 2f))); py = Math.max(0, Math.min(w.H - s, Math.round(y / World.T - s / 2f))); return; }
        boolean any = selected().length > 0; World.Unit best = null; float bd = 34 / z + 10;
        for (World.Unit u : w.units) if (u.mode != World.INSIDE) { float d = (float) Math.hypot(u.rx - x, u.ry - (u.type == World.HELI ? Scene.FLY : 9) - y) - (any && World.foe(u.team, me) ? 8 : 0); if (d < bd) { bd = d; best = u; } }
        World.Building bb = null; for (World.Building b : w.buildings) if (World.edge(b, x, y) < 6) bb = b;
        if (bb == null) for (World.Building b : w.buildings) if (World.edge(b, x, y + 34) < 4 && b.type != World.TOWER) bb = b; // roofs stand higher than their ground
        if (best != null && World.foe(best.team, me) && any) { doOrder(World.ATTACK, best.x, best.y, best.id); return; }
        if (bb != null && World.foe(bb.team, me) && any) { doOrder(World.ATTACK, bb.x, bb.y, bb.id); return; }
        if (best != null && best.team == me && best.type != World.WORKER) {
            boolean dbl = tapType == best.type && clock - tapT < .45f; tapT = clock; tapType = best.type;
            for (World.Unit u : w.units) u.sel = u == best || dbl && u.team == me && u.type == best.type && Math.abs(u.rx - camX) < vw / 2 / z && Math.abs(u.ry - camY) < 360 / z;
            tab = 2; pick = 0; snd(Plat.CLICK, .5f); return;
        }
        if (bb != null && bb.team == me && bb.type != World.HQ && bb.done()) { pick = bb.id; snd(Plat.CLICK, .5f); return; }
        pick = 0;
        if (bb != null) { say((bb.team == me ? "" : who(bb.team) + ": ") + World.BN[bb.type] + "  " + (int) Math.ceil(bb.hp) + " / " + (int) bb.maxHp() + " HP" + (bb.type >= 1 && bb.type <= 3 ? "   Workers " + bb.workers + "/3" : "")); return; }
        if (any) doOrder(World.AMOVE, x, y, 0);
    }

    // ids: 1.. menu, 100+ level, 200+ build, 300+ hire, 400+ army, 410+ team, 500 keypad, 600 found, 700+ lobby places
    void click(int id, boolean on) {
        if (watching && screen == PLAY && id != 4 && id != 20 && id != 21 && id != 22 && id != 33 && id != 34 && id != 37 && id != 38 && id != 39 && id != 44) return;
        snd(on ? Plat.CLICK : Plat.ERROR, .6f);
        if (id >= 100 && id < 200) { if (on) startLevel(id - 100); else say("Win the level before this one first"); return; }
        if (id >= 200 && id < 300) { int t = id - 200; String e = w.canBuild(me, t); if (e != null) { say(e); return; } placing = t; suggest(t, World.B_SIZE[t]); return; }
        if (id == 310) { group = 1 - group; return; } if (id == 311) { many = many == 1 ? 5 : many == 5 ? 10 : 1; return; }
        if (id >= 300 && id < 400) { doHire(id - 300); return; }
        if (id >= 500 && id < 600) { int k = id - 500; if (k == 11) { if (ip.length() > 0) ip = ip.substring(0, ip.length() - 1); } else if (ip.length() < (local ? 15 : 6) && (local || k != 10)) ip += k == 10 ? "." : "" + k; return; }
        if (id >= 600 && id < 604) {
            String key = listed[id - 600];
            if (key != null && net.found.containsKey(key)) connect(key.split("@")[0]);
            return;
        }
        if (id >= 700 && id < 700 + World.N) { place(id - 700); return; }
        switch (id) {
            case 1: screen = LEVELS; break;
            case 2: screen = MULTI; break;
            case 3: screen = HELP; break;
            case 4: soundOn = !soundOn; p.save("sound", soundOn ? 1 : 0); break;
            case 5: if (!back()) p.exit(); break;
            case 6: watching = false; openLobby(); break;
            case 14: if (!on) break; watching = false; for (int i = 1; i < World.N; i++) { su.kind[i] = i < 3 ? Setup.OPEN : Setup.PC; p.save("place" + i, su.kind[i]); } openLobby(); break;
            case 17: p.rename(); break;
            case 18: case 19:
                local = id == 18;
                if (screen == JOIN) { closeNet(); ip = ""; msgT = 0; search(); }
                break;
            case 49: if (net != null && !guest) net.editAddress(); break;
            case 15: watching = true; openLobby(); break;
            case 16: case 7:
                watching = id == 16; ip = ""; search();
                break;
            case 37: overview(); break;
            case 38: case 39:
                for (int t = World.first(id - 38); t < World.last(id - 38); t++)
                    if (w.hq(t) != null) { z = 1; home(t); break; }
                break;
            case 44: if (watching && alone()) speed = speed == 1 ? 2 : speed == 2 ? 4 : 1; break;
            case 8: if (!guest) { su.style = (su.style + 1) % 3; p.save("style", su.style); dirty = true; } break;
            case 9: join(ip); break;
            case 10: if (!guest) { su.hard = (su.hard + 1) % 4; p.save("hard", su.hard); dirty = true; } break;
            case 11: if (!guest) { if (!su.bossOk()) { say("Boss tanks need a team 2 with only PC players"); break; } su.boss = !su.boss; p.save("boss", su.boss ? 1 : 0); dirty = true; } break;
            case 12: if (guest) say("The host starts the battle"); else startBattle(); break;
            case 13: extreme = !extreme; p.save("extreme", extreme ? 1 : 0); break;
            case 42: doUpgrade(); break;
            case 43: pick = 0; break;
            case 20: paused = true; break;
            case 21: paused = false; break;
            case 22: leave(); break;
            case 23: startLevel(level); break;
            case 24: startLevel(level + 1); break;
            case 25: toLobby(); break;
            case 30: case 31: case 32: case 35: tab = id == 35 ? 3 : id - 30; pick = 0; placing = -1; box = false; break;
            case 33: setZoom(z * 1.3f); break;
            case 34: setZoom(z / 1.3f); break;
            case 36: home(me); break;
            case 40: doBuild(placing, px, py); break;
            case 41: placing = -1; break;
            case 400: selectAll(true); box = false; say(selected().length == 0 ? "No army yet - hire riflemen" : selected().length + " selected. Tap the map or choose a path"); break;
            case 401: box = !box; if (box) say("Drag a box around your army"); break;
            case 402: case 403: case 404: doLane(id - 402); break;
            case 405: { World.Building h = w.hq(me); if (h == null) { no("Your base is gone"); break; } if (army().length > 0) { doOrder(World.MOVE, h.x + (left() ? 270 : -270), h.y, 0); say("Army returning to base"); } break; }
            case 410: { friend(); buddy++; int f = friend(); if (f >= 0) home(f); break; }
            case 411: case 412: case 413: doGive(id - 411); break;
            case 414: { int f = friend(); World.Building h = f < 0 ? null : w.hq(f); if (h == null) no("That base is gone"); else if (army().length > 0) { doOrder(World.AMOVE, h.x + (left() ? 230 : -230), h.y, 0); say("Army going to help " + who(f)); } break; }
            case 415: doHelp(); break;
            default:
        }
    }
    void place(int i) {
        if (guest && watching) return;
        if (guest) { if (i != me && su.kind[i] != Setup.HUMAN && net != null && net.link != null) net.link.send(new byte[]{'M', (byte) i}); return; }
        if (watching && i == 0) return;
        if (su.kind[i] == Setup.HUMAN) { say(i == me ? "This is you" : su.name[i] + " plays here"); return; }
        su.kind[i] = su.kind[i] == Setup.PC ? Setup.CLOSED : su.kind[i] == Setup.CLOSED ? Setup.OPEN : Setup.PC; p.save("place" + i, su.kind[i]); dirty = true;
    }
    void join(String a) {
        if (!local) {
            if (!a.matches("[0-9]{6}")) { say("Enter a six-digit room code"); return; }
            connect(a); return;
        }
        String[] q = a.split("\\."); boolean ok = q.length == 4 && !a.endsWith("."); if (ok) for (String s : q) try { int v = Integer.parseInt(s); if (v < 0 || v > 255) ok = false; } catch (NumberFormatException e) { ok = false; }
        if (!ok) { say("Address looks wrong. Example 192.168.1.5"); return; }
        // Direct UDP results take precedence over the relay on Android.
        String target = a;
        if (net != null && !net.found.containsKey(a)) {
            for (String key : net.found.keySet()) if (key.endsWith("@" + a)) {
                if (!target.equals(a)) { say("Multiple games here. Choose a host from the list."); return; }
                target = key.split("@")[0];
            }
        }
        connect(target);
    }
    void connect(String target) {
        closeNet(); msgT = 0; net = Net.create(); net.join(target);
    }
    void suggest(int t, int s) { // first valid place near the base
        World.Building h = w.hq(me); float bd = 1e9f; px = left() ? 8 : w.W - 9; py = w.hqY(me) + 1; float d0 = t == World.TOWER ? w.Z - 6 : 3, gx = w.hqX(me) + 1.5f + (left() ? d0 : -d0), gy = w.hqY(me) + 1.5f;
        for (int y = 0; y < w.H; y++) for (int x = 0; x < w.W; x++) if (w.canPlace(me, t, x, y) == null) { float d = Math.abs(x + s / 2f - gx) + Math.abs(y + s / 2f - gy); if (d < bd) { bd = d; px = x; py = y; } }
        float cx = (px + 1) * World.T, cy = (py + 1) * World.T; if (Math.abs(cx - camX) > vw / 2 / z - 120 || cy < camY - (360 - TOP) / z + 90 || cy > camY + (360 - BAR) / z - 90) { camX = cx + (left() ? 200 : -200); camY = cy; clampCam(); }
    }

    // ---------------------------------------------------------------- drawing
    Gfx g;
    /** stretches a metal plate without bending its corners */
    void plate(String name, float x, float y, float bw, float h) {
        float[] s = Scene.E.get(name); float c = 20, k = Math.min(18, Math.min(bw, h) / 2.2f), a = s[2] - 2 * c; float[] X = {x, x + k, x + bw - k}, Y = {y, y + k, y + h - k}, PW = {k, bw - 2 * k, k}, PH = {k, h - 2 * k, k}, SX = {0, c, s[2] - c}, SW = {c, a, c};
        for (int j = 0; j < 3; j++) for (int i = 0; i < 3; i++) g.img(Gfx.FX, s[0] + SX[i], s[1] + SX[j], SW[i], SW[j], X[i], Y[j], PW[i] + (i == 1 ? .4f : 0), PH[j] + (j == 1 ? .4f : 0), 0, 1);
    }
    boolean bb(int id, float x, float y, float bw, float h, boolean on, boolean hot) {
        Btn b = new Btn(); b.id = id; b.x = x; b.y = y; b.w = bw; b.h = h; b.on = on; btns.add(b); boolean dn = press == id; plate(dn ? "down" : hot ? "hot" : on ? "btn" : "off", x, y + (dn ? 2 : 0), bw, h); return dn;
    }
    void btn(int id, float x, float y, float bw, float h, String label, String sub, boolean on, boolean hot) {
        boolean dn = bb(id, x, y, bw, h, on, hot); int c = hot && !dn ? DARK : on ? INK : OFF, c2 = hot && !dn ? 0xFF4A3410 : on ? DIM : OFF; float cy = y + h / 2 + (dn ? 0 : -2);
        g.color(c); if (sub == null) g.text(label, x + bw / 2, cy, Math.min(36, h * .42f), 1, bw - 22);
        else { g.text(label, x + bw / 2, cy - h * .15f, Math.min(32, h * .3f), 1, bw - 20); g.color(c2); g.text(sub, x + bw / 2, cy + h * .2f, Math.min(24, h * .24f), 1, bw - 20); }
    }
    /** button with a picture: sprite < 0 draws nothing */
    boolean pic(int id, float x, float y, float bw, float h, int sprite, int tint, String label, String sub, boolean on, boolean hot, String badge) {
        boolean dn = bb(id, x, y, bw, h, on, hot); float o = dn ? 2 : 0; if (sprite >= 0) Scene.icon(g, sprite, x + bw / 2, y + 36 + o, sub == null ? 62 : 60, on ? tint : 0xFF8A8F8A, on ? 1 : .5f);
        g.color(hot && !dn ? DARK : on ? INK : OFF); g.text(label, x + bw / 2, y + (sub == null ? h - 30 : h - 46) + o, sub == null ? 26 : 22, 1, bw - 12); if (sub != null) { g.color(hot && !dn ? 0xFF4A3410 : on ? GOLD : OFF); g.text(sub, x + bw / 2, y + h - 22 + o, 21, 1, bw - 12); }
        if (badge != null) { g.color(0xF0101510); g.rrect(x + bw - 40, y + 5, 34, 26, 8); g.color(INK); g.text(badge, x + bw - 23, y + 18, 21, 1, 32); } return dn;
    }
    void title(String s) { g.color(0xFF000000); g.text(s, vw / 2 + 2, 63, 46, 1, vw - 420); g.color(INK); g.text(s, vw / 2, 60, 46, 1, vw - 420); btn(5, 24, 20, 150, 82, "BACK", null, true, false); }
    public void draw(Gfx gg, float width) {
        g = gg; vw = width; btns.clear();
        if (screen == PLAY && w != null) { clampCam(); scene.draw(g); if (box && drag && id1 >= 0) { g.color(0x3050E070); g.rect(Math.min(sx, x1), Math.min(sy, y1), Math.abs(x1 - sx), Math.abs(y1 - sy)); g.color(0xFF9CF0A8); float a = Math.min(sx, x1), b = Math.min(sy, y1), c = Math.max(sx, x1), d = Math.max(sy, y1); g.line(a, b, c, b, 2); g.line(a, d, c, d, 2); g.line(a, b, a, d, 2); g.line(c, b, c, d, 2); }
            if (watching) spectatorHud(); else hud(); if (paused) pausePanel(); else if (over && overT > 1.2f) result(); }
        else {
            float k = Math.max(vw / 1600, 1), iw = vw / k, ih = 720 / k; g.beginWorld(); g.img(Gfx.MENU, (1600 - iw) / 2, (720 - ih) / 2, iw, ih, 0, 0, vw, 720, 0, 1); g.endWorld(); if (screen != MENU) { g.color(0xB0141A14); g.rect(0, 0, vw, 720); }
            if (screen == MENU) menu(); else if (screen == LEVELS) levels(); else if (screen == HELP) help(); else if (screen == MULTI) multi(); else if (screen == LOBBY) lobby(); else joinScreen();
        }
        if (net != null && net.ping() != -3 && (screen == LOBBY || screen == PLAY)) {
            int ms = net.ping();
            if (!guest && screen == PLAY && net.room() != null) {
                g.color(0xED101510); g.rrect(14, TOP + 109, 168, 40, 10);
                g.color(INK); g.text("ROOM  " + net.room(), 98, TOP + 129, 21, 1, 155);
            }
            float x = screen == LOBBY ? vw - 120 : 98, y = screen == LOBBY ? 60 : TOP + 82;
            g.color(0xED101510); g.rrect(x - 84, y - 20, 168, 40, 10);
            g.color(pingColour(ms));
            g.text(ms == -4 ? "RECONNECTING…" : ms == -2 ? "OFFLINE" : ms < 0 ? "PING …" : "PING  " + ms + " ms", x, y, 22, 1, 155);
        }
        if (msgT > 0 && msg.length() > 0) { float y = screen == PLAY ? 720 - BAR - 36 : screen == LOBBY && !guest ? 452 : screen == LOBBY ? 512 : 676, tw = Math.min(vw - 80, msg.length() * 14.5f + 56); g.color(0xF0101510); g.rrect(vw / 2 - tw / 2, y - 25, tw, 50, 14); g.color(INK); g.text(msg, vw / 2, y, 27, 1, tw - 28); }
    }
    static int pingColour(int ms) {
        return ms < 0 ? DIM : ms < 100 ? 0xFF83EB89 : ms > 500 ? 0xFFFF7474 : 0xFFFFD34F;
    }
    void menu() {
        float cx = vw / 2; g.color(0xC0000000); g.text("STEEL OUTPOST", cx + 4, 105, 96, 1, vw - 100); g.color(INK); g.text("STEEL OUTPOST", cx, 100, 96, 1, vw - 100);
        g.color(0xB0101510); g.rrect(cx - 250, 160, 500, 40, 12); g.color(GOLD); g.text("Three paths. One team left standing.", cx, 180, 27, 1, 480);
        btn(1, cx - 220, 268, 440, 108, "LEVELS", unlocked() + " of " + Level.ALL.length + " open", true, true);
        btn(2, cx - 220, 386, 440, 108, "TEAM BATTLE", "Friends and PC, up to 3 vs 5", true, false);
        btn(3, cx - 220, 504, 215, 90, "HOW TO PLAY", null, true, false); btn(4, cx + 5, 504, 215, 90, soundOn ? "SOUND ON" : "SOUND OFF", null, true, false);
        btn(5, cx - 105, 608, 210, 78, "QUIT", null, true, false);
        g.color(0xC0101510); g.rrect(18, 652, 222, 44, 12);
        g.color(INK); g.text("5.5  ·  " + p.renderer(), 129, 674, 20, 1, 206);
    }
    void levels() {
        title(extreme ? "EXTREME LEVELS" : "CHOOSE LEVEL"); btn(13, vw - 284, 20, 260, 82, extreme ? "EXTREME" : "NORMAL", "Tap to change", true, extreme); int un = unlocked(); float cw = Math.min(250, (vw - 40) / 5), x0 = vw / 2 - cw * 2.5f;
        for (int i = 0; i < Level.ALL.length; i++) { float x = x0 + i % 5 * cw, y = 134 + i / 5 * 262; boolean on = i < un, hot = i == un - 1; bb(100 + i, x + 7, y, cw - 14, 250, on, hot); Level v = Level.ALL[i]; float[] s = Scene.A[Scene.TREE + v.style * 4];
            g.tile(Gfx.GROUND + v.style, x + 21, y + 16, cw - 42, 120, 200); if (!on) { g.color(0x90141A14); g.rect(x + 21, y + 16, cw - 42, 120); }
            float a = on ? 1 : .35f; Scene.icon(g, Scene.TREE + v.style * 4, x + cw * .22f, y + 60, 70, 0, a); Scene.icon(g, i == 6 || i == 2 ? Scene.BUILD : i < 3 ? Scene.PERSON + 80 + 40 : i == 3 ? Scene.PERSON + 160 + 40 : i == 4 ? Scene.PERSON + 240 + 20 : i == 7 ? Scene.FLAMERS + 40 : i == 8 ? Scene.ARTYS + 9 : i == 9 ? Scene.HELIS + 7 : Scene.TANKS + 10, x + cw * .66f, y + 82, 90, on ? i == 6 || i == 2 ? BLUE : RED : 0xFF808080, a);
            int c = hot ? DARK : on ? INK : OFF; g.color(0xF0101510); g.rrect(x + 21, y + 16, 50, 44, 8); g.color(INK); g.text("" + (i + 1), x + 46, y + 38, 34, 1, 46); g.color(c); g.text(v.name, x + cw / 2, y + 164, 26, 1, cw - 40); g.color(hot ? 0xFF4A3410 : on ? 0xFF9BE07A : OFF); g.text(i < un - 1 ? "Won" : on ? "Play" : "Locked", x + cw / 2, y + 204, 25, 1, cw - 40); }
    }
    void help() {
        title("HOW TO PLAY"); float x = Math.max(30, vw / 2 - 620), m = vw - 2 * x;
        String[] a = {"GOAL", "Bring every enemy base to 0 hit points. A team loses when all its bases are gone.",
            "STEEL", "Pays for buildings and for keeping your army. At 0 your army hits at half strength.",
            "FOOD", "Every person eats. At 0 you cannot hire, and people walk slowly.",
            "GOLD", "Hires people. Workers go to farms, mills and banks by themselves (3 in each).",
            "PATHS", "ARMY, then TOP, MIDDLE or BOTTOM sends your army to the enemy.",
            "CONTROL", "Tap a person to pick, twice for all of that kind. Tap the ground to go there.",
            "MAP", "Drag to look around. Pinch, or + and -, to zoom. Tap the small map to jump.",
            "UPGRADE", "Tap your own building to make it better, up to level 3. Level 3 earns 3.5 times more.",
            "TEAM", "Give money, send help, or ask for help. PC friends also come by themselves."};
        for (int i = 0; i < a.length; i += 2) { float y = 142 + i / 2 * 64; plate("panel", x, y - 31, m, 62); boolean r = i >= 2 && i <= 6; if (r) Scene.icon(g, Scene.ICON + i / 2 - 1, x + 36, y - 2, 40, 0, 1); g.color(r ? RC[i / 2 - 1] : GOLD); g.text(a[i], x + (r ? 64 : 22), y - 2, 27, 0, r ? 100 : 140); g.color(INK); g.text(a[i + 1], x + 176, y - 2, 27, 0, m - 200); }
    }
    void multi() {
        title(local ? "LAN BATTLES" : "WAN BATTLES"); btn(17, vw - 226, 18, 204, 86, me(), "Rename device", true, false); float cx = vw / 2;
        boolean online = !Net.ROOMS || Net.available();
        btn(6, cx - 460, 130, 450, 122, "NEW BATTLE", "Choose teams and map", true, true);
        btn(7, cx + 10, 130, 450, 122, "JOIN A FRIEND", local ? "Discover local games" : "Enter room code", online, false);
        btn(15, cx - 460, 266, 450, 122, "WATCH AI", "Set up a computer battle", true, false);
        btn(16, cx + 10, 266, 450, 122, "WATCH LIVE", local ? "Browse LAN games" : "Watch by WAN code", online, false);
        btn(14, cx - 460, 402, 920, 112, "3 PEOPLE VS 5 PC", "You and two friends against five PC players", online, false);
        btn(18, cx - 460, 540, 450, 112, "LAN", "Auto discover or enter IP", true, local);
        btn(19, cx + 10, 540, 450, 112, "WAN", "Enter a room ID", true, !local);
    }
    void lobby() {
        title((watching ? "SPECTATOR   " : "") + su.count(0) + " VS " + su.count(1)); float cw = Math.min(560, (vw - 150) / 2), xl = vw / 2 - 55 - cw, xr = vw / 2 + 55;
        for (int s = 0; s < 2; s++) { float x = s == 0 ? xl : xr; plate(s == 0 ? "blue" : "red", x, 116, cw, 52); g.color(INK); g.text("TEAM " + (s + 1) + (!watching && World.side(me) == s ? "  (yours)" : ""), x + cw / 2, 140, 28, 1, cw - 30);
            int f = World.first(s), rows = World.last(s) - f; float rh = 294f / rows; boolean slim = rows > 3;
            for (int k = 0; k < rows; k++) { int i = f + k, q = su.kind[i]; float y = 174 + k * rh, cy = y + (rh - 4) / 2 - 1; boolean me1 = i == me && !watching, off = q == Setup.CLOSED; bb(700 + i, x, y, cw, rh - 4, !off, me1);
                Scene.icon(g, Scene.BUILD, x + (slim ? 38 : 52), cy, slim ? 46 : 74, off ? 0xFF707070 : colour(i), off ? .35f : q == Setup.OPEN ? .6f : 1);
                String n = watching && !guest && i == 0 ? "PC PLAYER" : me1 ? "YOU" : q == Setup.HUMAN ? su.name[i] : q == Setup.PC ? "PC PLAYER" : q == Setup.OPEN ? "OPEN" : "CLOSED", d = watching && (guest || i == 0) ? "" : me1 ? su.name[i] : q == Setup.HUMAN ? "Connected" : guest ? "Tap to sit here" : q == Setup.PC ? slim ? "" : "Friends can take this place" : q == Setup.OPEN ? "Waiting for a friend" : slim ? "" : "Nobody plays here";
                int c1 = me1 ? DARK : off ? OFF : INK, c2 = me1 ? 0xFF4A3410 : off ? OFF : DIM; g.color(c1); if (slim) { g.text(n, x + 74, cy, 27, 0, cw * .4f); g.color(c2); g.text(d, x + 84 + cw * .37f, cy, 22, 0, cw * .32f); } else { g.text(n, x + 104, y + 32, 30, 0, cw - 220); g.color(c2); g.text(d, x + 104, y + 64, 23, 0, cw - 220); }
                if (!guest && q != Setup.HUMAN) { g.color(off ? OFF : GOLD); g.text("CHANGE", x + cw - 18, cy, slim ? 20 : 22, 2, 90); } } }
        g.color(0xFF000000); g.text("VS", vw / 2 + 2, 322, 54, 1, 100); g.color(GOLD); g.text("VS", vw / 2, 320, 54, 1, 100);
        plate("panel", xl, 476, 2 * cw + 110, 76);
        g.color(INK);
        if (guest) {
            if (msgT <= 0) g.text(watching ? "Watching • Waiting for the host to start" : "Tap a place that has no person to change your seat.", vw / 2, 512, 27, 1, 2 * cw + 70);
        } else {
            String code = net.room(), addr = net.address();
            String share = code != null ? "ROOM  " + code : net.ping() < -1 ? "WAN offline" : "Getting room ID…";
            g.color(GOLD); g.text(share, xl + cw / 2, 512, 32, 1, cw - 25);
            String lan = addr == null ? (Net.ROOMS ? "Set LAN IP" : "No Wi-Fi") : "LAN  " + addr;
            if (Net.ROOMS) btn(49, xr, 480, cw - 8, 68, lan, null, true, false);
            else { g.color(INK); g.text(lan, xr + cw / 2, 512, 28, 1, cw - 25); }
        }
        float bw = (2 * cw + 110 + 10) / 4, y = 562, h = 128; boolean ok = su.bossOk(), bo = su.boss && ok; btn(8, xl, y, bw - 10, h, STY[su.style], guest ? "Map" : "Map: tap to change", !guest, false); btn(10, xl + bw, y, bw - 10, h, Level.HARD[su.hard], guest ? "Enemy PC" : "Enemy PC: tap to change", !guest, false);
        btn(11, xl + 2 * bw, y, bw - 10, h, bo ? "BOSS TANKS ON" : "NO BOSS TANKS", !ok ? "Only against a PC team" : guest ? "Boss" : "Tap to change", !guest && ok, false); boolean go = su.count(0) > 0 && su.count(1) > 0; btn(12, xl + 3 * bw, y, bw - 10, h, guest ? "WAITING" : "START", guest ? "The host starts" : watching ? "Watch battle" : peersNamed(), !guest && go, !guest && go);
    }
    String peersNamed() { int n = su.humans(0) + su.humans(1); return n == 1 ? "1 person" : n + " people"; }
    void joinScreen() {
        title(watching ? local ? "WATCH LIVE  •  LAN" : "WATCH LIVE  •  WAN" : "JOIN A FRIEND"); float l = Math.max(30, vw / 2 - 600), r = Math.min(vw / 2 + 20, vw - 578); int n = 0;
        if (net != null && net.link != null) { g.color(INK); g.text("Connecting...", vw / 2, 360, 44, 1, 800); return; }
        g.color(INK); g.text(local ? "Local games" : "Enter the host’s six-digit code", l, 150, 30, 0, 560);
        Arrays.fill(listed, null);
        if (local && net != null) {
            ArrayList<String> keys = new ArrayList<>(net.found.keySet()); Collections.sort(keys);
            for (String key : keys) {
                String name = net.found.get(key);
                if (name == null || n == listed.length) continue;
                String[] parts = key.split("@", -1);
                String addr = parts[parts.length-1];
                if (parts.length > 1 && net.found.containsKey(addr)) continue;
                if (keys.size() > listed.length && !ip.isEmpty() && !addr.startsWith(ip)) continue;
                listed[n] = key;
                btn(600 + n, l, 185 + n * 108, Math.min(540, vw / 2 - 50), 96, name, addr.isEmpty() ? "Local game" : addr, true, true); n++;
            }
        }
        if (n == 0 && local) { g.color(DIM); g.text("Searching" + "...".substring(0, 1 + (int) (clock * 2) % 3), l, 215, 28, 0, 560); }
        g.color(INK); g.text(local ? "Or enter host IP" : "Room code", r, 150, 30, 0, 500); plate("panel", r, 178, 404, 78); g.color(INK); g.text(ip + ((int) (clock * 2) % 2 == 0 ? "_" : ""), r + 22, 214, 38, 0, 366);
        btn(18, l, 620, 236, 70, watching ? "WATCH LAN" : "JOIN LAN", null, true, local);
        btn(19, l + 244, 620, 236, 70, watching ? "WATCH WAN" : "JOIN WAN", null, true, !local);
        btn(9, r + 414, 176, 150, 82, watching ? "WATCH" : "JOIN", null, true, false);
        String[] kk = {"1", "2", "3", "4", "5", "6", "7", "8", "9", ".", "0", "DEL"}; int[] v = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 0, 11};
        for (int i = 0; i < 12; i++) if (local || i != 9) btn(500 + v[i], r + i % 3 * 138, 268 + i / 3 * 94, 132, 88, kk[i], null, true, false);
    }

    // ---- in battle
    static String mmss(float s) { int v = Math.max(0, (int) Math.ceil(s)); return v / 60 + ":" + (v % 60 < 10 ? "0" : "") + v % 60; }
    void spectatorHud() {
        g.color(DARK); g.rect(0, 0, vw, TOP); g.rect(0, 720 - BAR, vw, BAR);
        for (int side = 0; side < 2; side++) {
            int bases = 0, population = 0, kills = 0;
            for (int i = World.first(side); i < World.last(side); i++) {
                if (w.hq(i) != null) bases++;
                population += w.pop[i]; kills += w.kills[i];
            }
            float x = vw / 2 + (side == 0 ? -1 : 1) * (vw / 4 + 35);
            g.color(side == 0 ? 0xFF79B6FF : 0xFFFF877D);
            g.text((side == 0 ? "BLUE" : "RED") + "   " + bases + "/" + w.team(side) + " BASES", x, 32, 30, 1, vw / 2 - 200);
            g.color(INK); g.text(population + " people    " + kills + " kills", x, 73, 23, 1, vw / 2 - 200);
        }
        g.color(GOLD); g.text("SPECTATOR", vw / 2, 30, 23, 1, 190);
        g.color(INK); g.text(mmss(w.time), vw / 2, 70, 32, 1, 180);
        btn(20, vw - 100, 8, 90, 88, "II", null, true, false);
        minimap();
        float unit = (vw - 24) / 7;
        String[] labels = {"BLUE BASE", "MAP", "RED BASE", "−", "+", alone() ? speed + "×" : "LIVE", "LEAVE"};
        int[] ids = {38, 37, 39, 34, 33, 44, 22};
        for (int k = 0; k < ids.length; k++)
            btn(ids[k], 12 + unit * k, 597, unit - 6, 106, labels[k], null, k != 5 || alone(), k == 1);
    }
    void hud() {
        g.color(0xFF1C231E); g.rect(0, 0, vw, TOP - 4); g.color(0xFF313C33); g.rect(0, 0, vw, 3); g.color(0xFF0C100D); g.rect(0, TOP - 6, vw, 4); g.color(0x50000000); g.rect(0, TOP - 2, vw, 5); float cw = Math.min(180, (vw - 580) / 3.7f);
        for (int k = 0; k < 3; k++) { float x = 10 + k * cw; float v = w.res[me][k], r = w.rate[me][k]; Scene.icon(g, Scene.ICON + k, x + 26, 46, 48, 0, 1); g.color(v <= 0 ? 0xFFFF7A66 : INK); g.text("" + (int) v, x + 54, 32, 36, 0, cw - 58); g.color(r < 0 ? 0xFFFF7A66 : 0xFF9BE07A); g.text((r >= 0 ? "+" : "") + Math.round(r) + "/min", x + 54, 72, 22, 0, cw - 58); }
        float x = 10 + 3 * cw; g.color(INK); g.text(w.pop[me] + "/" + w.maxPop, x + 6, 32, 30, 0, cw * .62f); g.color(DIM); g.text("PEOPLE", x + 6, 72, 20, 0, cw * .6f);
        float bx = x + cw * .7f, bw = (vw - 112 - bx) / 2 - 8; int most = Math.max(w.team(0), w.team(1)); boolean blink = baseWarn > 0 && (int) (clock * 6) % 2 == 0;
        for (int s = 0; s < 2; s++) { int place = World.side(me) == s ? 0 : 1, f = World.first(s), n = World.last(s), row = 0, cnt = w.team(s); float X0 = bx + place * (bw + 10), rh = most == 1 ? 50 : most == 2 ? 44 : 30, w1 = cnt > 3 ? bw / 2 - 2 : bw;
            for (int q = -1; q < n - f; q++) { int t = q < 0 ? place == 0 ? me : -1 : f + q; if (t < 0 || q >= 0 && t == me || !w.active[t]) continue; World.Building h = w.hq(t); float mhp = w.baseHp[t], hp = h == null ? 0 : h.hp, fr = hp / mhp, y = most == 1 ? 40 : 4 + row % 3 * (rh + 2), X = X0 + row / 3 * (w1 + 4); row++;
                if (most == 1) { g.color(t == me && blink ? 0xFFFF7A66 : DIM); g.text(t == me ? (baseWarn > 0 ? "BASE UNDER ATTACK" : "YOUR BASE") : battle ? who(t) : "ENEMY BASE", X + 4, 22, 22, 0, bw - 8); }
                g.color(0xFF0B0F0C); g.rrect(X, y, w1, rh, 7); g.color(t == me && blink ? 0xFFFF7A66 : colour(t)); if (fr > 0) g.rrect(X + 2, y + 2, Math.max(8, (w1 - 4) * fr), rh - 4, 5); g.color(0x30FFFFFF); if (fr > 0) g.rrect(X + 2, y + 2, Math.max(8, (w1 - 4) * fr), rh * .38f, 5);
                boolean pale = colour(t) == COLOURS[6] || colour(t) == COLOURS[7]; g.color(pale && fr > .55f ? DARK : 0xFFFFFFFF); String v = (int) Math.ceil(hp) + (most > 2 ? "" : " / " + (int) mhp); if (most == 1) g.text(v, X + bw / 2, y + rh / 2, 28, 1, bw - 12); else if (w1 < 140) g.text(hp <= 0 ? "GONE" : v, X + w1 / 2, y + rh / 2, 21, 1, w1 - 10); else { g.text(who(t), X + 8, y + rh / 2, most == 2 ? 23 : 21, 0, w1 * .48f); g.text(hp <= 0 ? "GONE" : v, X + w1 - 8, y + rh / 2, most == 2 ? 23 : 21, 2, w1 * .45f); } } }
        btn(20, vw - 104, 6, 94, 88, "II", null, true, false);
        minimap();
        float ry = MY + mh() + 14; btn(33, vw - 96, ry, 86, 78, "+", null, true, false); btn(34, vw - 96, ry + 82, 86, 78, "-", null, true, false); if (ry + 242 < 720 - BAR) btn(36, vw - 96, ry + 164, 86, 74, "BASE", null, true, false); else btn(36, vw - 186, ry, 86, 78, "BASE", null, true, false);
        // info line under the top bar
        String s = w.survive > 0 ? "Hold " + mmss(w.survive - w.time) : mmss(w.time); g.color(0xD0101510); g.rrect(12, TOP + 10, 140, 42, 10); g.color(INK); g.text(s, 82, TOP + 31, 27, 1, 128);
        String h = hint(); if (guest && net != null && net.link != null && System.currentTimeMillis() - net.link.heard > 3000) h = "Waiting for the host phone...";
        if (h != null && !over) { float tw = Math.min(vw - 160 - MW - 60, h.length() * 14.5f + 44); g.color(0xF0E0AA45); g.rrect(162, TOP + 10, tw, 42, 10); g.color(DARK); g.text(h, 162 + tw / 2, TOP + 31, 26, 1, tw - 22); }
        if (bossMsg > 0) { plate("red", vw / 2 - 270, TOP + 64, 540, 84); g.color((int) (clock * 5) % 2 == 0 ? 0xFFFFFFFF : 0xFFFFD890); g.text("BOSS TANK IS COMING", vw / 2, TOP + 104, 42, 1, 500); }
        bottom();
    }
    void minimap() {
        float mx = miniX(), H = mh(), c = MW / w.W, sc = c / World.T; plate("panel", mx - 9, MY - 9, MW + 18, H + 21); g.tile(Gfx.GROUND + w.style, mx, MY, MW, H, 120); g.color(Scene.DEEP[w.style]);
        for (int yy = 0; yy < w.H; yy++) { int st = -1; for (int xx = 0; xx <= w.W; xx++) { boolean o = xx < w.W && w.terrain[yy * w.W + xx] != 0; if (o && st < 0) st = xx; if (!o && st >= 0) { g.rect(mx + st * c, MY + yy * c, (xx - st) * c + .3f, c + .3f); st = -1; } } }
        for (World.Building b : w.buildings) { float s = b.size() * c; g.color(0xFF101510); g.rect(mx + b.cx * c - 1, MY + b.cy * c - 1, s + 2, s + 2); g.color(colour(b.team)); g.rect(mx + b.cx * c, MY + b.cy * c, s, s); }
        for (World.Unit u : w.units) if (u.mode != World.INSIDE) { float q = u.type == World.BOSS ? 6 : 1.8f; g.color(u.type == World.BOSS && (int) (clock * 4) % 2 == 0 ? 0xFFFFFFFF : colour(u.team)); g.rect(mx + u.rx * sc - q, MY + u.ry * sc - q, 2 * q, 2 * q); }
        g.color(0xFFFFFFFF); float hw = vw / 2 / z * sc, x0 = Math.max(mx, mx + camX * sc - hw), x1 = Math.min(mx + MW, mx + camX * sc + hw), y0 = Math.max(MY, MY + (camY - (360 - TOP) / z) * sc), y1 = Math.min(MY + H, MY + (camY + (360 - BAR) / z) * sc); g.line(x0, y0, x1, y0, 2); g.line(x0, y1, x1, y1, 2); g.line(x0, y0, x0, y1, 2); g.line(x1, y0, x1, y1, 2);
    }
    void bottom() {
        g.color(0xFF1C231E); g.rect(0, 720 - BAR + 4, vw, BAR); g.color(0xFF3A463C); g.rect(0, 720 - BAR + 4, vw, 3); g.color(0x50000000); g.rect(0, 720 - BAR, vw, 4); float y = 720 - BAR + 12, bh = 124;
        World.Building sel = picked(); if (placing >= 0) { boolean ok = w.canPlace(me, placing, px, py) == null; float half = vw / 2; Scene.icon(g, Scene.BUILD + placing, 64, y + 60, 100, colour(me), 1); g.color(INK); g.text("Tap the map to move the " + World.BN[placing].toLowerCase(Locale.US), 126, y + 60, 28, 0, half - 340); btn(41, half - 200, y, 240, bh, "CANCEL", null, true, false); btn(40, half + 50, y, half - 60, bh, "BUILD HERE", ok ? World.B_STEEL[placing] + " steel" : "Not possible here", ok, ok); return; }
        int f = battle ? friend() : -1, nt = f >= 0 ? 4 : 3; float tw = nt == 4 ? 96 : 108; String[] tn = {"BUILD", "HIRE", "ARMY", "TEAM"}; int[] ts = {Scene.BUILD + 4, Scene.PERSON + 20, Scene.TANKS + 2, Scene.BUILD}, ti = {30, 31, 32, 35};
        for (int i = 0; i < nt; i++) pic(ti[i], 8 + i * (tw + 4), y, tw, bh, ts[i], i == 3 ? colour(f) : colour(me), tn[i], null, true, tab == i && sel == null, null);
        float ox = 8 + nt * (tw + 4) + 12; int[] kinds = group == 0 ? new int[]{0, 1, 6, 2, 7, 3} : new int[]{4, 8, 9}; int n = tab == 1 ? kinds.length + 1 : 6; float ow = (vw - ox - 6) / n; g.color(0xFF0C100D); g.rect(ox - 9, y, 3, bh);
        if (sel != null) { upgradePanel(sel, ox, y, vw - ox - 8, bh); return; }
        if (tab == 0) for (int i = 1; i <= 6; i++) { boolean av = (w.buildMask[me] >> i & 1) != 0; int c = w.count(me, i, false); pic(200 + i, ox + (i - 1) * ow, y, ow - 4, bh, Scene.BUILD + i, colour(me), World.BN[i], av ? World.B_STEEL[i] + " steel" : "Later level", w.canBuild(me, i) == null, false, c > 0 ? "" + c : null); if (i == 6) Scene.icon(g, Scene.GUNS, ox + 5.5f * ow + 1, y + 24, 30, colour(me), w.canBuild(me, i) == null ? 1 : .4f); }
        else if (tab == 1) {
            btn(310, ox, y, ow - 4, 60, group == 0 ? "MACHINES" : "PEOPLE", null, true, false); btn(311, ox, y + 63, ow - 4, 60, "HIRE x" + many, null, true, many > 1);
            for (int q = 0; q < kinds.length; q++) { int i = kinds[q]; boolean av = (w.unitMask[me] >> i & 1) != 0; int wait = w.queued[me][i], c = w.countUnits(me, i); pic(300 + i, ox + (q + 1) * ow, y, ow - 4, bh, Scene.unitSprite(i, i == World.HELI ? 2.7f : i < World.TANK || i == World.SNIPER || i == World.FLAMER ? 1.18f : .8f, 0), colour(me), World.UN[i], !av ? "Later level" : World.U_GOLD[i] + " gold" + (wait > 0 ? "  (+" + wait + ")" : ""), w.canHire(me, i) == null, false, c > 0 ? "" + c : null); }
        }
        else if (tab == 3 && f >= 0) {
            boolean al = w.hq(f) != null; int c = colour(f); pic(410, ox, y, ow - 4, bh, Scene.BUILD, c, who(f), w.team(World.side(me)) > 2 ? "Next friend" : "See base", true, false, null);
            for (int i = 0; i < 3; i++) pic(411 + i, ox + (i + 1) * ow, y, ow - 4, bh, Scene.ICON + i, 0, "GIVE " + World.GIFT, "Has " + (int) w.res[f][i], w.res[me][i] >= World.GIFT, false, null);
            pic(414, ox + 4 * ow, y, ow - 4, bh, Scene.TANKS + 2, colour(me), "HELP", al ? "Send army" : "Base is gone", al, false, null); pic(415, ox + 5 * ow, y, ow - 4, bh, -1, 0, "ASK HELP", "Tell team", w.hq(me) != null, false, null); float ax = ox + 5.5f * ow - 2, ay = y + 34; g.color(RED); g.circle(ax, ay, 25); g.color(INK); g.rrect(ax - 4, ay - 17, 8, 21, 4); g.circle(ax, ay + 12, 4.5f); }
        else { String[] a = {"ALL ARMY", "BOX PICK", "TOP", "MIDDLE", "BOTTOM", "DEFEND"}, q = {w.countUnits(me, -1) + " people", "Drag a box", "Attack path", "Attack path", "Attack path", "Back to base"};
            for (int i = 0; i < 6; i++) { float x = ox + i * ow, cx = x + ow / 2 - 2, cy = y + 34; boolean hot = i == 1 && box; pic(400 + i, x, y, ow - 4, bh, i == 0 ? 95 : i == 5 ? Scene.BUILD : -1, colour(me), a[i], q[i], true, hot, null);
                if (i == 1) { g.color(hot ? DARK : 0xFF9CF0A8); for (int k = 0; k < 4; k++) { float ex = cx + (k % 2 == 0 ? -26 : 26), ey = cy + (k < 2 ? -19 : 19), dx = k % 2 == 0 ? 14 : -14, dy = k < 2 ? 12 : -12; g.line(ex, ey, ex + dx, ey, 4); g.line(ex, ey, ex, ey + dy, 4); } }
                if (i >= 2 && i < 5) for (int k = 0; k < 3; k++) { boolean on = k == i - 2; float ly = cy - 18 + k * 18; g.color(on ? GOLD : 0xFF6E7A70); g.line(cx - 28, ly, cx + (on ? 18 : 26), ly, on ? 7 : 5); if (on) g.poly(cx + 14, ly - 11, cx + 32, ly, cx + 14, ly + 11); } } }
    }
    void upgradePanel(World.Building b, float x, float y, float W, float h) {
        plate("panel", x, y, W, h); Scene.icon(g, Scene.BUILD + b.type, x + 62, y + 60, 96, colour(me), 1); float bw = Math.min(250, W * .28f), tw = W - 126 - 2 * bw - 10; boolean top = b.lvl >= World.MAX_LVL; String now, next;
        if (b.type <= World.BANK) { float e = 30 + 25 * b.workers; String u = " " + RNAME[b.type == World.FARM ? 1 : b.type == World.MILL ? 0 : 2].toLowerCase(Locale.US) + "/min"; now = "Earns " + Math.round(e * World.EARN[b.lvl]) + u; next = top ? "" : "Next level: " + Math.round(e * World.EARN[b.lvl + 1]) + u; }
        else if (b.type == World.TOWER) { now = "Hits for " + Math.round(World.TOWER_DMG * (.5f + .5f * b.lvl)); next = top ? "" : "Next level: " + Math.round(World.TOWER_DMG * (1 + .5f * b.lvl)); }
        else { now = b.lvl == 1 ? "Normal hiring speed" : "Hires " + (b.lvl == 2 ? "1.6" : "2.3") + " times faster"; next = top ? "" : "Next level: " + (b.lvl == 1 ? "1.6" : "2.3") + " times faster"; }
        g.color(INK); g.text(World.BN[b.type] + "  LEVEL " + b.lvl, x + 122, y + 26, 28, 0, tw); g.color(DIM); g.text(now, x + 122, y + 58, 24, 0, tw); g.color(0xFF9BE07A); g.text(top ? (int) Math.ceil(b.hp) + " / " + (int) b.maxHp() + " HP" : next, x + 122, y + 90, 24, 0, tw);
        boolean ok = w.canUpgrade(me, b) == null; btn(42, x + W - 2 * bw - 12, y + 6, bw, h - 14, top ? "BEST LEVEL" : b.up > 0 ? "UPGRADING" : "UPGRADE", top ? "Nothing more" : b.up > 0 ? (int) (b.up * 100) + "%" : World.upCost(b) + " steel", ok, ok); btn(43, x + W - bw - 6, y + 6, bw, h - 14, "CLOSE", null, true, false);
    }
    String hint() {
        if (w.hq(me) == null) return "Your base is gone. Help your team!";
        if (w.hungry(me)) return "No food! Build farms and hire workers"; if (w.unpaid(me)) return "No steel! Army is at half strength";
        if (w.time > 100 && w.time < 400 && (battle || level > 0) && w.res[me][0] > 130 && pick == 0) { boolean any = false; for (World.Building q : w.buildings) if (q.team == me && (q.lvl > 1 || q.up > 0)) any = true; if (!any) return "Tap your own building to upgrade it"; }
        if (battle) { float b = w.nextBoss - w.time; return b > 0 && b < 45 ? "Boss tank in " + mmss(b) : w.time < 9 ? "Destroy every enemy base" : null; }
        if (level == 0) {
            if (placing >= 0) return "Tap BUILD HERE"; if (w.count(me, World.MILL, false) == 0) return "Tap BUILD, then STEEL MILL"; if (w.count(me, World.FARM, false) == 0) return "Now build a FARM"; if (w.count(me, World.BANK, false) == 0) return "Now build a BANK to earn gold"; if (w.count(me, World.BARRACKS, false) == 0) return "Now build a BARRACKS";
            if (w.countUnits(me, World.WORKER) + w.queued[me][0] < 5) return "Tap HIRE, then WORKER. They earn more for you"; if (w.countUnits(me, -1) < 8) return "Hire 8 RIFLEMEN"; if (w.time < 600) return "Tap ARMY, then TOP, MIDDLE or BOTTOM to attack";
            return null;
        }
        return w.time < 9 ? Level.ALL[level].brief : null;
    }
    void panel(String t, String s, int c) { g.color(0xA0000000); g.rect(0, 0, vw, 720); btns.clear(); plate("panel", vw / 2 - 390, 120, 780, 460); g.color(0xFF000000); g.text(t, vw / 2 + 3, 211, 72, 1, 700); g.color(c); g.text(t, vw / 2, 208, 72, 1, 700); g.color(INK); g.text(s, vw / 2, 290, 30, 1, 700); }
    void pausePanel() {
        float cx = vw / 2; panel(alone() ? "PAUSED" : "MENU", !alone() ? "The battle is still running" : battle ? w.team(0) + " vs " + w.team(1) + " battle" : (extreme ? "Extreme level " : "Level ") + (level + 1) + ": " + Level.ALL[level].name, INK);
        btn(21, cx - 345, 350, 335, 94, "CONTINUE", null, true, true); btn(4, cx + 10, 350, 335, 94, soundOn ? "SOUND ON" : "SOUND OFF", null, true, false);
        if (!battle) btn(23, cx - 345, 456, 335, 94, "RESTART", null, true, false); btn(22, battle ? cx - 168 : cx + 10, 456, 335, 94, alone() || watching ? "LEAVE" : "GIVE UP", null, true, false);
    }
    void result() {
        int a = 0, b = 0; for (int t = 0; t < World.N; t++) if (World.foe(t, me)) a += w.lost[t]; else b += w.lost[t]; boolean team = battle && w.team(World.side(me)) > 1;
        if (watching) {
            panel(w.winner == 0 ? "BLUE WINS" : "RED WINS", "Time " + mmss(w.time) + "    Blue lost " + b + "    Red lost " + a, GOLD);
            btn(22, vw / 2 - 200, 390, 400, 120, "TEAM BATTLE", null, true, true);
            return;
        }
        panel(won() ? team ? "TEAM VICTORY" : "VICTORY" : "DEFEAT", "Time " + mmss(w.time) + "    Enemy lost " + a + "    " + (team ? "Your team" : "You") + " lost " + b, won() ? GOLD : 0xFFFF7A66); float cx = vw / 2;
        if (battle) { btn(25, cx - 200, 390, 400, 120, guest ? "BACK TO LOBBY" : "NEXT BATTLE", guest ? null : "Same players, new map", true, true); return; }
        boolean nx = won() && level + 1 < Level.ALL.length; if (won() && !nx) { g.color(GOLD); g.text("You finished all levels", cx, 345, 30, 1, 700); }
        if (nx) btn(24, cx - 345, 390, 335, 116, "NEXT LEVEL", null, true, true); else btn(23, cx - 345, 390, 335, 116, "PLAY AGAIN", null, true, true); btn(22, cx + 10, 390, 335, 116, "LEVELS", null, true, false);
    }
}
