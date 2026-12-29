package com.steeloutpost.core;

import java.util.*;

/** One plan for all PC players of a team: save each other, gather, attack one target together, retreat, share money. */
class Brain {
    static final float[] P = {0, 1, 1.5f, .8f, 4, 14, 1.6f, 1.6f, 3, 3.5f};
    static final int FREE = 0, GATHER = 1, MARCH = 2, HOME = 0, ATTACK = 1, DEFEND = 2;
    final World w; final int side, a, b; final ArrayList<World.Bot> members = new ArrayList<World.Bot>();
    float first = 200, minWant = 14, growth = 6, careful = 1.2f, need = 1.5f, pace = 1; boolean two; // set by difficulty
    int state, leg, lane1, lane2, target = -1, attacks; float timer, legT, endT = -60, startPower, shareT, joinT, wantMix;
    final float[] threat = new float[World.N], tx = new float[World.N], ty = new float[World.N], helpT = new float[World.N]; final float[] mix = new float[World.KINDS];
    int saves; // for tests: how often friends were sent to another player's base

    Brain(World w, int side) { this.w = w; this.side = side; a = World.first(side); b = World.last(side); }
    static float power(World.Unit u) { return P[u.type] * (.35f + .65f * u.hp / u.maxHp()); }
    boolean mine(int team) { for (int i = 0; i < members.size(); i++) if (members.get(i).team == team) return true; return false; }
    static boolean fights(World.Unit u) { return !u.dead && u.type != World.WORKER; }

    void update() {
        timer += World.DT; if (timer < pace) return; timer = 0; if (members.isEmpty()) return;
        scan(); defend(); attack(); home(); if (w.time > shareT) { shareT = w.time + 4; share(); }
        if (w.time > wantMix) { wantMix = w.time + 6; learn(); }
    }
    // ------------------------------------------------------------ who is in danger
    void scan() {
        float[] sum = new float[World.N]; for (int t = a; t < b; t++) { threat[t] = 0; tx[t] = ty[t] = 0; }
        for (World.Unit u : w.units) if (fights(u) && World.side(u.team) != side) {
            World.Building near = null; float bd = 470; for (World.Building k : w.buildings) if (!k.dead && World.side(k.team) == side) { float d = World.edge(k, u.x, u.y) - (k.type == World.HQ ? 90 : 0); if (d < bd) { bd = d; near = k; } }
            if (near != null) { float p = power(u); int t = near.team; threat[t] += p; tx[t] += u.x * p; ty[t] += u.y * p; sum[t] += p; }
        }
        for (int t = a; t < b; t++) { if (sum[t] > 0) { tx[t] /= sum[t]; ty[t] /= sum[t]; } else if (w.time < helpT[t] && w.hq(t) != null) { World.Building h = w.hq(t); threat[t] = 6; tx[t] = h.x + (side == 0 ? 200 : -200); ty[t] = h.y; } if (w.time < helpT[t]) threat[t] = Math.max(threat[t], 6) * 1.3f; }
    }
    float near(int s, float x, float y, float r) {
        float p = 0; for (World.Unit u : w.units) if (fights(u) && World.side(u.team) == s && Math.abs(u.x - x) < r && Math.abs(u.y - y) < r) p += power(u);
        for (World.Building k : w.buildings) if (!k.dead && k.done() && World.side(k.team) == s && k.type == World.TOWER && World.dist(k.x, k.y, x, y) < r * .75f) p += 2.2f * k.lvl; return p;
    }
    // ------------------------------------------------------------ save each other
    void defend() {
        Integer[] o = new Integer[b - a]; for (int i = 0; i < o.length; i++) o[i] = a + i;
        Arrays.sort(o, new Comparator<Integer>() { public int compare(Integer x, Integer y) { return Float.compare(threat[y], threat[x]); } });
        for (int t : o) {
            if (threat[t] < .3f) break; World.Building h = w.hq(t); boolean severe = threat[t] > 11 || h != null && h.hp < h.maxHp() * .65f;
            float have = 0; for (World.Building k : w.buildings) if (!k.dead && k.done() && World.side(k.team) == side && k.type == World.TOWER && World.dist(k.x, k.y, tx[t], ty[t]) < 260) have += 2 * k.lvl;
            for (World.Unit u : w.units) if (fights(u) && World.side(u.team) == side) {
                if (u.job == DEFEND && u.jobO == t) { have += power(u); u.jobT = w.time + 7; if (u.mode == World.IDLE && u.target == 0 && World.dist(u.x, u.y, tx[t], ty[t]) > 150) w.order(u, World.AMOVE, tx[t], ty[t], 0); }
                else if (!mine(u.team) && World.dist(u.x, u.y, tx[t], ty[t]) < 380) have += power(u);
            }
            float want = threat[t] * need + 1.5f; if (have >= want) continue;
            if (severe && state == MARCH && leg == 0 || severe && state == GATHER) stop(false);
            ArrayList<World.Unit> c = new ArrayList<World.Unit>(); final float X = tx[t], Y = ty[t];
            for (World.Unit u : w.units) if (fights(u) && mine(u.team) && (u.job == HOME || u.job == ATTACK && severe && World.dist(u.x, u.y, X, Y) < 900 && World.side(sideOf(u)) == side)) c.add(u);
            Collections.sort(c, new Comparator<World.Unit>() { public int compare(World.Unit p, World.Unit q) { return Float.compare(World.dist(p.x, p.y, X, Y) / World.U_SPEED[p.type], World.dist(q.x, q.y, X, Y) / World.U_SPEED[q.type]); } });
            int i = 0; boolean other = false; for (World.Unit u : c) { if (have >= want) break; if (u.type == World.BOSS && threat[t] < 14) continue; have += power(u); u.job = DEFEND; u.jobO = t; u.jobT = w.time + 7; if (u.team != t) other = true; float[] s = World.spiral(i++); w.order(u, World.AMOVE, X + s[0] * 28, Y + s[1] * 28, 0); }
            if (other) saves++;
        }
    }
    /** which half of the map a unit stands on, as a team member number */
    int sideOf(World.Unit u) { return u.x < w.W * World.T / 2f ? 0 : 3; }
    // ------------------------------------------------------------ attack together
    void attack() {
        ArrayList<World.Unit> free = new ArrayList<World.Unit>(), g = new ArrayList<World.Unit>(); float fp = 0, gp = 0, worst = 0;
        for (World.Unit u : w.units) if (fights(u) && mine(u.team)) { if (u.job == HOME) { free.add(u); fp += power(u); } else if (u.job == ATTACK) { g.add(u); gp += power(u); } }
        for (int t = a; t < b; t++) worst = Math.max(worst, threat[t]);
        if (state == FREE) {
            if (w.time < first || worst > 8 || free.isEmpty()) return; int best = -1; float bs = 1e9f, bd = 0;
            for (int t = World.first(1 - side); t < World.last(1 - side); t++) { World.Building h = w.hq(t); if (h == null) continue; float d = near(1 - side, h.x, h.y, 750), s = d + h.hp / 220 + (t == target ? -4 : 0); if (s < bs) { bs = s; best = t; bd = d; } }
            if (best < 0) return; float want = Math.min(150, Math.max(minWant + growth * attacks, bd * careful)); float wait = w.time - Math.max(endT, first - 60);
            if (fp < want && !(wait > 150 && fp > want * .6f) && !(wait > 280 && fp > 10)) return;
            target = best; World.Building h = w.hq(best); lane1 = closest(h.y); if (w.rnd.nextInt(3) == 0) lane1 = w.rnd.nextInt(3); lane2 = two && fp > want * 1.7f && fp > 40 ? (lane1 + 1 + w.rnd.nextInt(2)) % 3 : lane1;
            state = GATHER; leg = -1; legT = w.time; for (World.Unit u : free) if (attacks == 0 || u.id % 7 != 0 || u.type == World.BOSS) { u.job = ATTACK; u.path = u.id % 2 == 0 ? lane1 : lane2; } point(true); return;
        }
        if (g.isEmpty()) { stop(true); return; }
        if (w.hq(target) == null) { World.Building h = null; float bd = 1e9f; float[] c = centre(g); for (int t = World.first(1 - side); t < World.last(1 - side); t++) { World.Building q = w.hq(t); if (q != null && World.dist(q.x, q.y, c[0], c[1]) < bd) { bd = World.dist(q.x, q.y, c[0], c[1]); h = q; } } if (h == null) return; target = h.team; if (leg == 2) point(true); }
        int in = 0; for (World.Unit u : g) { float[] p = spot(u.path); if (World.dist(u.x, u.y, p[0], p[1]) < (leg == -1 ? 300 : 340)) in++; } float part = (float) in / g.size(), t = w.time - legT;
        if (state == GATHER) {
            if (t < 12) for (World.Unit u : free) if (u.id % 7 != 0) { u.job = ATTACK; u.path = u.id % 2 == 0 ? lane1 : lane2; go(u, u.id % 30); }
            if (part > .8f || t > 26) { state = MARCH; leg = 0; startPower = gp; legT = w.time; joinT = w.time + 12; point(true); } return;
        }
        float[] c = centre(g); float foe = near(1 - side, c[0], c[1], 620);
        if (gp < startPower * .4f && foe > gp * 1.4f) { for (World.Unit u : g) { u.job = HOME; int l = u.path; World.Building h = homeOf(u); if (h != null) w.order(u, World.MOVE, h.x + (side == 0 ? 240 : -240), h.y, 0); } stop(true); return; }
        if (leg < 2 && (part > .72f || t > 30 && foe < gp * .3f)) { leg++; legT = w.time; point(true); return; }
        point(false);
        if (w.time > joinT && fp > startPower * .3f && worst < 5) { joinT = w.time + 14; int i = 0; for (World.Unit u : free) if (u.id % 7 != 0) { u.job = ATTACK; u.path = u.id % 2 == 0 ? lane1 : lane2; go(u, i++); } startPower = Math.max(startPower, gp + fp * .7f); }
    }
    void stop(boolean done) { for (World.Unit u : w.units) if (u.job == ATTACK && mine(u.team)) u.job = HOME; state = FREE; if (done) { endT = w.time; attacks++; } else endT = w.time - 60; }
    int closest(float y) { int b = 1; float d = 1e9f; for (int l = 0; l < 3; l++) { float q = Math.abs(w.laneYAt(l, side == 0 ? 2 : 0) - y); if (q < d) { d = q; b = l; } } return b; }
    static float[] centre(ArrayList<World.Unit> g) { float x = 0, y = 0, n = 0; for (World.Unit u : g) { x += u.x; y += u.y; n++; } return new float[]{x / n, y / n}; }
    /** where the part of the army on this path should be now */
    float[] spot(int l) {
        int i = leg < 0 ? 0 : leg == 0 ? 1 : 2; if (leg == 2) { World.Building h = w.hq(target); if (h != null) return new float[]{h.x + (side == 0 ? -120 : 120), h.y}; } int k = side == 0 ? i : 2 - i;
        return new float[]{w.laneX(k) + (leg < 0 ? side == 0 ? -110 : 110 : 0), w.laneYAt(l, k)};
    }
    void go(World.Unit u, int i) { float[] p = spot(u.path), s = World.spiral(i); w.order(u, World.AMOVE, p[0] + s[0] * 30, p[1] + s[1] * 30, 0); }
    void point(boolean all) {
        int[] n = new int[3]; for (World.Unit u : w.units) if (fights(u) && u.job == ATTACK && mine(u.team)) {
            int i = n[u.path]++; if (all) { go(u, i); continue; } if (u.mode != World.IDLE || u.target != 0) continue; float[] p = spot(u.path);
            if (World.dist(u.x, u.y, p[0], p[1]) > 330) go(u, i % 40); else if (leg == 2) { World.Building q = null; float bd = 1e9f; for (World.Building k : w.buildings) if (!k.dead && World.side(k.team) != side) { float d = World.edge(k, u.x, u.y) - (k.type == World.TOWER ? 80 : k.type == World.HQ ? 60 : 0); if (d < bd) { bd = d; q = k; } } if (q != null) w.order(u, World.AMOVE, q.x + (side == 0 ? -1 : 1) * (q.size() * 25 + 20), q.y + (i % 5 - 2) * 24, 0); }
        }
    }
    World.Building homeOf(World.Unit u) { World.Building h = w.hq(u.team); if (h != null) return h; float bd = 1e9f; for (World.Building k : w.buildings) if (!k.dead && k.type == World.HQ && World.side(k.team) == side && World.dist(k.x, k.y, u.x, u.y) < bd) { bd = World.dist(k.x, k.y, u.x, u.y); h = k; } return h; }
    void home() {
        for (World.Unit u : w.units) if (fights(u) && mine(u.team)) {
            if (u.job == DEFEND && w.time > u.jobT) u.job = HOME;
            if (u.job == HOME && u.mode == World.IDLE && u.target == 0) { World.Building h = homeOf(u); if (h != null && World.dist(u.x, u.y, h.x, h.y) > 480) w.order(u, World.MOVE, h.x + (side == 0 ? 250 : -250) + u.id % 5 * 22, h.y + (u.id * 37 % 11 - 5) * 26, 0); }
        }
    }
    // ------------------------------------------------------------ money and the right kind of army
    void share() {
        for (int k = 0; k < 3; k++) { int rich = -1, poor = -1; for (int t = a; t < b; t++) if (w.active[t] && w.hq(t) != null) { if (mine(t) && (rich < 0 || w.res[t][k] > w.res[rich][k])) rich = t; float v = w.res[t][k] - (threat[t] > 3 ? 150 : 0); if (mine(t) && (poor < 0 || v < w.res[poor][k] - (threat[poor] > 3 ? 150 : 0))) poor = t; }
            if (rich >= 0 && poor >= 0 && rich != poor) for (int i = 0; i < 4 && w.res[rich][k] > 420 && w.res[poor][k] < 160; i++) w.give(rich, k, poor); }
    }
    void learn() {
        float arm = 0, air = 0, man = 0, all = 1, tow = 0; for (World.Unit u : w.units) if (fights(u) && World.side(u.team) != side) { float p = P[u.type]; all += p; if (u.type == World.HELI) air += p; else if (World.armour(u.type)) arm += p; else man += p; }
        for (World.Building k : w.buildings) if (World.side(k.team) != side && k.type == World.TOWER) tow++; arm /= all; air /= all; man /= all;
        Arrays.fill(mix, 0); mix[World.RIFLE] = 24 + 40 * air; mix[World.ROCKET] = 16 + 45 * arm + 50 * air; mix[World.MEDIC] = 8; mix[World.SNIPER] = 7 + 14 * man; mix[World.FLAMER] = 7 + 18 * man; mix[World.TANK] = 18 + 12 * man; mix[World.ARTY] = 4 + Math.min(10, tow) + 6 * man; mix[World.HELI] = 7;
    }
    int pick(int team) {
        float s = 0; for (int i = 1; i < World.KINDS; i++) if (can(team, i)) s += mix[i]; if (s <= 0) return World.RIFLE; s *= w.rnd.nextFloat(); for (int i = 1; i < World.KINDS; i++) if (can(team, i)) { s -= mix[i]; if (s <= 0) return i; } return World.RIFLE;
    }
    boolean can(int team, int i) { return i != World.BOSS && (w.unitMask[team] >> i & 1) != 0 && w.count(team, World.trainedAt(i), true) > 0; }
}
