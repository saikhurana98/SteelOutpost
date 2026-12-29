package com.steeloutpost.core;

import java.util.*;

/** Draws the battlefield: ground, paths, trees, buildings, people and effects. */
class Scene {
    static final int PERSON = 0, TANKS = 320, BOSSES = 336, GUNS = 352, BUILD = 368, TREE = 375, PROP = 387, ICON = 399, SNIPERS = 402, FLAMERS = 482, ARTYS = 562, HELIS = 578; static final float FLY = 46; boolean low;
    static final float[][] A; static final HashMap<String, float[]> E = new HashMap<String, float[]>();
    static final float[][] BOOM = new float[16][], SMOKE = new float[4][], FIRE = new float[8][], ROAD = new float[3][], UNDER = new float[3][]; static final float[] FLASH, GLOW, SCORCH;
    static {
        String[] d = Art.D.split(";"); A = new float[d.length][]; for (int i = 0; i < d.length; i++) A[i] = nums(d[i].split(","), 0);
        for (String e : Art.E.split(";")) { String[] q = e.split(","); E.put(q[0], nums(q, 1)); }
        for (int i = 0; i < 16; i++) BOOM[i] = E.get("boom" + i); for (int i = 0; i < 4; i++) SMOKE[i] = E.get("smoke" + i); for (int i = 0; i < 8; i++) FIRE[i] = E.get("fire" + i);
        for (int i = 0; i < 3; i++) { ROAD[i] = E.get("road" + i); UNDER[i] = E.get("under" + i); } FLASH = E.get("flash"); GLOW = E.get("glow"); SCORCH = E.get("scorch");
    }
    static float[] nums(String[] s, int from) { float[] f = new float[s.length - from]; for (int i = from; i < s.length; i++) f[i - from] = Float.parseFloat(s[i]); return f; }

    final Game m; Gfx g; long[] order = new long[2048]; float shake; final Random rnd = new Random();
    static class P { int kind; float x, y, x2, y2, vx, vy, age, life, size, rot; int c; }
    final ArrayList<P> ps = new ArrayList<P>(), marks = new ArrayList<P>();
    Scene(Game m) { this.m = m; }

    static int sheet(float[] a) { return a[0] > 1 ? Gfx.MORE : (int) a[0] * 2; }
    /** sprite with its foot at x,y */
    static void sprite(Gfx g, int id, float x, float y, float k, int tint, float alpha) {
        float[] a = A[id]; int sh = sheet(a); float w = a[3] / a[7] * k, h = a[4] / a[7] * k; x += a[5] * k; y += a[6] * k;
        g.img(sh, a[1], a[2], a[3], a[4], x, y, w, h, 0, alpha); if (tint != 0) g.img(sh + 1, a[1], a[2], a[3], a[4], x, y, w, h, tint, alpha);
    }
    /** sprite fitted into a box, for buttons; shadow side is cut a little */
    static void icon(Gfx g, int id, float cx, float cy, float box, int tint, float alpha) {
        if (id < BUILD || id >= SNIPERS) { // people and tanks: frame the body, not the shadow
            float[] a = A[id]; boolean man = id < TANKS || id >= SNIPERS && id < ARTYS; float hw = man ? 17 : id >= HELIS ? 42 : id >= ARTYS ? 34 : id >= GUNS ? 20 : id >= BOSSES ? 58 : 32, up = man ? 31 : id >= HELIS ? 40 : id >= ARTYS ? 48 : id >= GUNS ? 22 : id >= BOSSES ? 68 : 36, dn = man ? 5 : id >= HELIS ? 28 : id >= ARTYS ? 20 : id >= GUNS ? 14 : id >= BOSSES ? 46 : 26, q = a[7], x0 = Math.max(0, (-hw - a[5]) * q), y0 = Math.max(0, (-up - a[6]) * q), x1 = Math.min(a[3], (hw - a[5]) * q), y1 = Math.min(a[4], (dn - a[6]) * q), k = box / (Math.max(2 * hw, up + dn) * q);
            float X = cx + ((x0 + x1) / 2 / q + a[5]) * q * k - (x1 - x0) * k / 2, Y = cy + ((y0 + y1) / 2 / q + a[6] + (up - dn) / 2) * q * k - (y1 - y0) * k / 2; int sh = sheet(a);
            g.img(sh, a[1] + x0, a[2] + y0, x1 - x0, y1 - y0, X, Y, (x1 - x0) * k, (y1 - y0) * k, 0, alpha); if (tint != 0) g.img(sh + 1, a[1] + x0, a[2] + y0, x1 - x0, y1 - y0, X, Y, (x1 - x0) * k, (y1 - y0) * k, tint, alpha); return;
        }
        float[] a = A[id]; float cut = id >= ICON ? .72f : id >= BUILD ? .80f : .74f, w = a[3] * cut, h = a[4] * (id >= BUILD ? .97f : .86f), k = box / Math.max(w, h); int sh = (int) a[0] * 2; w *= k; h *= k;
        g.img(sh, a[1], a[2], w / k, h / k, cx - w / 2, cy - h / 2, w, h, 0, alpha); if (tint != 0) g.img(sh + 1, a[1], a[2], w / k, h / k, cx - w / 2, cy - h / 2, w, h, tint, alpha);
    }
    static void fx(Gfx g, float[] s, float x, float y, float w, float h, int tint, float alpha) { if (alpha > .01f) g.img(Gfx.FX, s[0], s[1], s[2], s[3], x - w / 2, y - h / 2, w, h, tint, Math.min(1, alpha)); }
    static int unitSprite(int type, float face, int frame) { int d = Math.round(face / 6.2831853f * 16) & 15; return type == World.TANK ? TANKS + d : type == World.BOSS ? BOSSES + d : type == World.ARTY ? ARTYS + d : type == World.HELI ? HELIS + d : type == World.SNIPER ? SNIPERS + d * 5 + frame : type == World.FLAMER ? FLAMERS + d * 5 + frame : type * 80 + d * 5 + frame; }
    static int hash(int x, int y, int s) { int q = x * 374761393 + y * 668265263 + s * 97; q = (q ^ q >>> 13) * 1274126177; return (q ^ q >>> 16) & 0x7fffffff; }

    void clear() { ps.clear(); marks.clear(); shake = 0; }
    static final P NONE = new P();
    P add(int kind, float x, float y, float life, float size) { if (low && kind == 2 && rnd.nextInt(3) > 0) return NONE; P p = new P(); p.kind = kind; p.x = x; p.y = y; p.life = life; p.size = size; p.rot = rnd.nextInt(4); if (ps.size() < 420) ps.add(p); return p; }
    void smoke(float x, float y, float size, float life, int c) { P p = add(2, x + rnd.nextFloat() * 8 - 4, y + rnd.nextFloat() * 6 - 3, life, size); p.vx = 7 + rnd.nextFloat() * 6; p.vy = -14 - rnd.nextFloat() * 10; p.c = c; }
    void mark(float x, float y, float size) { P p = new P(); p.x = x; p.y = y; p.size = size; p.life = 26; marks.add(p); if (marks.size() > 50) marks.remove(0); }
    void boom(float x, float y, float size) { add(1, x, y, .85f, size); add(3, x, y, .4f, size * 1.7f).c = 0xFFFFB050; if (size > 60) { for (int i = 0; i < 5; i++) smoke(x + rnd.nextInt(40) - 20, y - rnd.nextInt(30), 34, 1.6f, 0xFF6A6560); mark(x, y, size * 1.1f); if (Math.abs(x - m.camX) < m.vw / 2 / m.z && Math.abs(y - m.camY) < 360 / m.z) shake = Math.min(1, shake + size / 260); } }
    /** things that happened in the fight */
    void event(World.Ev e) {
        float dx = e.x2 - e.x, dy = e.y2 - e.y, d = Math.max(1, (float) Math.hypot(dx, dy)), ux = dx / d, uy = dy / d; P p;
        switch (e.type) {
            case World.E_SHOT: { World.Building b = null; for (World.Building q : m.w.buildings) if (Math.abs(q.x - e.x) < 2 && Math.abs(q.y - 10 - e.y) < 2) b = q; boolean fly = air(e.x, e.y); float up = fly ? FLY : b == null ? 10 : b.type == World.TOWER ? 16 : 34, r = b == null ? 20 : 26, to = air(e.x2, e.y2) ? FLY : 8;
                p = add(4, e.x + ux * r, e.y - up + uy * r, .07f, 24); p = add(5, e.x + ux * r, e.y - up + uy * r, .11f, 2.4f); p.x2 = e.x2; p.y2 = e.y2 - to; if (rnd.nextInt(3) == 0) smoke(e.x2, e.y2 - 6, 10, .4f, 0xFFC8BFA8); break; }
            case World.E_ROCKET: p = add(6, e.x + ux * 16, e.y - 15 + uy * 16, Math.max(.12f, d / 620), 0); p.x2 = e.x2; p.y2 = e.y2 - 6; smoke(e.x - ux * 12, e.y - 14, 18, .8f, 0xFFD8D4CC); break;
            case World.E_SHELL: { boolean big = false; for (World.Unit u : m.w.units) if (u.type == World.BOSS && Math.abs(u.x - e.x) < 3 && Math.abs(u.y - e.y) < 3) big = true; float r = big ? 58 : 34, up = big ? 23 : 12;
                add(4, e.x + ux * r, e.y - up + uy * r, .1f, big ? 60 : 36); add(3, e.x + ux * r, e.y - up + uy * r, .16f, big ? 130 : 70).c = 0xFFFFC060; p = add(7, e.x + ux * r, e.y - up + uy * r, .1f, 0); p.x2 = e.x2; p.y2 = e.y2 - 6; p.size = big ? 70 : 34; smoke(e.x + ux * r, e.y - up + uy * r, 20, .8f, 0xFFC8C4BC); break; }
            case World.E_FLAME: for (int i = 0; i < 2; i++) { p = add(10, e.x + ux * 24, e.y - 14 + uy * 24, .38f + i * .1f, 40); p.vx = (e.x2 - e.x - ux * 24) / .42f + rnd.nextInt(40) - 20; p.vy = (e.y2 - 6 - e.y + 14 - uy * 24) / .42f + rnd.nextInt(40) - 20; } add(3, e.x2, e.y2 - 6, .2f, 40).c = 0xFFFF8030; break;
            case World.E_ARTY: { float mx = e.x + ux * 26, my = e.y - 40 + uy * 22; add(4, mx, my, .12f, 54); add(3, mx, my, .2f, 100).c = 0xFFFFC060; for (int i = 0; i < 3; i++) smoke(mx, my, 24, 1.2f, 0xFFB8B4AC); p = add(11, mx, my, .5f + d / 480, 0); p.x2 = e.x2; p.y2 = e.y2; break; }
            case World.E_BLAST: boom(e.x, e.y - 6, 95); break;
            case World.E_DIE: smoke(e.x, e.y - 6, 26, .7f, 0xFFB8AC96); mark(e.x, e.y, 20); break;
            case World.E_BOOM: boom(e.x, e.y - (air(e.x, e.y) ? FLY : 14), 130); break;
            case World.E_HEAL: add(8, e.x, e.y - 26, .8f, 0); break;
            case World.E_BUILT: for (int i = 0; i < 8; i++) { p = add(2, e.x + (i - 3.5f) * 13, e.y + 34, .8f, 30); p.vx = (i - 3.5f) * 9; p.vy = -6; p.c = 0xFFD8CBB0; } break;
            default:
        }
    }
    boolean air(float x, float y) { for (World.Unit u : m.w.units) if (u.type == World.HELI && Math.abs(u.x - x) < 3 && Math.abs(u.y - y) < 3) return true; return false; }
    void order(float x, float y, boolean attack) { add(9, x, y, .5f, 0).c = attack ? 0xFFFF5040 : 0xFFFFFFFF; }
    void update(float dt) {
        shake = Math.max(0, shake - dt * 2.2f);
        for (int i = ps.size() - 1; i >= 0; i--) { P p = ps.get(i); p.age += dt; p.x += p.vx * dt; p.y += p.vy * dt;
            if (p.kind == 6 && rnd.nextInt(2) == 0) { float k = p.age / p.life; smoke(p.x + (p.x2 - p.x) * k, p.y + (p.y2 - p.y) * k, 11, .5f, 0xFFDAD6CE); }
            if (p.age >= p.life) { ps.remove(i); if (p.kind == 6) boom(p.x2, p.y2, 44); if (p.kind == 7) boom(p.x2, p.y2, p.size); } }
        for (int i = marks.size() - 1; i >= 0; i--) { P p = marks.get(i); p.age += dt; if (p.age > p.life) marks.remove(i); }
        for (World.Building b : m.w.buildings) if (b.done() && Math.abs(b.x - m.camX) < m.vw / 2 / m.z + 100) {
            if (b.type == World.MILL && rnd.nextFloat() < dt * 2.4f) smoke(b.x + (rnd.nextBoolean() ? -20 : 8), b.y - 78, 20, 2.2f, 0xFF9A9A98);
            if (b.type == World.FACTORY && rnd.nextFloat() < dt * 1.2f) smoke(b.x + 33, b.y - 77, 16, 1.8f, 0xFF8E8E8C);
            if (b.hp < b.maxHp() * .5f && rnd.nextFloat() < dt * 4) smoke(b.x - 14 + rnd.nextInt(40), b.y - 42 - rnd.nextInt(16), 30, 2, 0xFF4A4642); }
    }

    static final int[] DEEP = {0xFF33482A, 0xFF9C7A50, 0xFFB6C6D4};
    void draw(Gfx gg) {
        g = gg; World w = m.w; int T = World.T, W = w.W, H = w.H, st = w.style; float z = m.z, vw = m.vw, sx = shake > 0 ? (float) Math.sin(m.clock * 71) * shake * 7 : 0, sy = shake > 0 ? (float) Math.cos(m.clock * 83) * shake * 6 : 0;
        g.beginWorld();
        g.color(DEEP[st]); g.rect(0, 0, vw, 720); g.push(); g.move(vw / 2 + sx, 360 + sy); g.zoom(z); g.move(-m.camX, -m.camY);
        float l = m.camX - vw / 2 / z - 10, r = m.camX + vw / 2 / z + 10, t = m.camY - 360 / z - 10, b = m.camY + 360 / z + 10;
        float gl = Math.max(-300, l), gt = Math.max(-300, t); g.tile(Gfx.GROUND + st, gl, gt, Math.min(W * T + 300, r) - gl, Math.min(H * T + 300, b) - gt, 384);
        int x0 = Math.max(-2, (int) Math.floor(l / T) - 2), x1 = Math.min(W + 1, (int) (r / T) + 2), y0 = Math.max(-2, (int) Math.floor(t / T) - 2), y1 = Math.min(H + 1, (int) (b / T) + 3);
        // paths and yards
        for (int k = 0; k < 3; k++) for (int x = Math.max(w.Z - 1, x0 - 1); x <= Math.min(W - w.Z, x1 + 1); x += z < .45f ? 2 : 1) { float yy = (Math.round(w.laneY[k][x]) + .5f) * T; fx(g, ROAD[st], (x + .5f) * T, yy, 185, 185, 0, .85f); }
        for (int s = 0; s < 2; s++) { float xx = (s == 0 ? w.Z - 1 : W - w.Z + .5f) * T; if (xx > l - 100 && xx < r + 100) for (float yy = (Math.round(w.laneY[0][w.Z]) + .5f) * T; yy < (Math.round(w.laneY[2][w.Z]) + 1) * T; yy += 62) fx(g, ROAD[st], xx, yy, 170, 170, 0, .55f); }
        for (int k = 0; k < World.N; k++) if (w.active[k]) { float hx = (w.hqX(k) + 1.5f) * T, hy = (w.hqY(k) + 1.5f) * T; fx(g, ROAD[st], hx, hy, 380, 340, 0, .9f); for (int q = 1; q < 5; q++) fx(g, ROAD[st], hx + (World.side(k) == 0 ? q : -q) * (w.Z - 5) * T / 4.6f, hy, 150, 150, 0, .6f); }
        for (P p : marks) if (p.x > l - 80 && p.x < r + 80) fx(g, SCORCH, p.x, p.y + 4, p.size * 1.5f, p.size * 1.3f, 0, .8f * Math.min(1, (p.life - p.age) / 6));
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) if (wall(w, x, y)) { if (wall(w, x - 1, y) && wall(w, x + 1, y) && wall(w, x, y - 1) && wall(w, x, y + 1)) { g.color(DEEP[st]); g.rect(x * T - 14, y * T - 14, T + 28, T + 28); } }
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) if (wall(w, x, y) && !(wall(w, x - 1, y) && wall(w, x + 1, y) && wall(w, x, y - 1) && wall(w, x, y + 1))) fx(g, UNDER[st], (x + .5f) * T, (y + .5f) * T, 112, 112, 0, 1);
        if (m.placing >= 0) { g.color(0x2850B0FF); g.rect(m.left() ? 0 : (W - w.Z) * T, 0, w.Z * T, H * T); }
        for (World.Unit u : w.units) if (u.sel && u.mode != World.INSIDE) { float R = World.U_R[u.type]; fx(g, GLOW, u.rx, u.ry + 1, R * 4.6f, R * 4.2f, 0xFFBFE8FF, .55f); g.color(0xFFEAF6FF); g.ring(u.rx, u.ry + 1, R + 4, 2.2f); }
        // everything with height, from far to near
        int n = 0;
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) {
            boolean q = wall(w, x, y); int h = hash(x, y, w.seed);
            if (low && (q && (h & 1) == 0 && wall(w, x, y + 1) && wall(w, x, y - 1) || !q)) continue;
            if (q || z > .4f && h % 23 == 0 && !w.blocked[y * W + x] && Math.abs(y - w.laneY[1][x]) > .8f) n = put(n, (y + .5f) * T + (h >> 8) % 13 - 6, q ? 0 : 1, (y + 2) * 100 + x + 2);
        }
        for (int i = 0; i < w.buildings.size(); i++) { World.Building k = w.buildings.get(i); if (k.x > l - 110 && k.x < r + 110 && k.y > t - 110 && k.y < b + 160) n = put(n, k.y + k.size() * 9, 2, i); }
        for (int i = 0; i < w.units.size(); i++) { World.Unit u = w.units.get(i); if (u.mode != World.INSIDE && u.rx > l - 50 && u.rx < r + 50 && u.ry > t - 40 && u.ry < b + 60) n = put(n, u.type == World.HELI ? u.ry + 8000 : u.ry, 3, i); }
        Arrays.sort(order, 0, n);
        for (int i = 0; i < n; i++) { int k = (int) (order[i] >> 28 & 15), id = (int) (order[i] & 0xFFFFFFF);
            if (k < 2) { int x = id % 100 - 2, y = id / 100 - 2, h = hash(x, y, w.seed); float px = (x + .5f) * T + (h >> 4) % 15 - 7, py = (y + .5f) * T + (h >> 8) % 13 - 6; if (k == 0) { int v = st == 1 && h % 7 == 0 ? 3 : st == 0 ? h % 9 < 7 ? h % 3 : 3 : (h >> 3) % (st == 1 ? 3 : 4); sprite(g, TREE + st * 4 + v, px, py + 8, (st == 1 ? 1.12f : .98f) + (h >> 12) % 20 * .012f, 0, 1); } else { int v = (h >> 6) % 14; sprite(g, PROP + st * 4 + (v < 7 ? 0 : v < 12 ? 1 : v == 12 ? 2 : 3), px, py, .9f, 0, 1); } }
            else if (k == 2) building(w.buildings.get(id)); else unit(w.units.get(id)); }
        for (P p : ps) if (p.x > l - 150 && p.x < r + 150) particle(p);
        g.endWorld();
        for (World.Building k : w.buildings) if (k.x > l - 110 && k.x < r + 110) bars(k);
        for (World.Unit u : w.units) if (u.mode != World.INSIDE) unitBar(u);
        if (m.placing >= 0) ghost();
        g.pop();
    }
    static boolean wall(World w, int x, int y) { return x < 0 || y < 0 || x >= w.W || y >= w.H || w.terrain[y * w.W + x] != 0; }
    int put(int n, float y, int kind, int id) { if (n == order.length) order = Arrays.copyOf(order, n * 2); order[n] = (long) ((y + 2000) * 8) << 32 | (long) kind << 28 | id; return n + 1; }

    void building(World.Building b) {
        int c = m.colour(b.team);
        if (!b.done()) { // rises from the ground
            float s = b.size() * World.T / 2f; fx(g, ROAD[m.w.style], b.x, b.y, s * 3, s * 2.9f, 0, 1); float[] a = A[BUILD + b.type]; float k = Math.max(.06f, b.progress), h = a[4] * k; int sh = (int) a[0] * 2;
            for (int i = 0; i < 2; i++) g.img(sh + i, a[1], a[2] + a[4] - h, a[3], h, b.x + a[5], b.y + a[6] + (a[4] - h) / a[7], a[3] / a[7], h / a[7], i == 0 ? 0 : c, 1);
            float top = b.y + a[6] + (a[4] - h) / a[7]; g.color(0xFFB98A4A); for (int i = -1; i < 2; i += 2) g.line(b.x + i * (s - 3), b.y + s - 4, b.x + i * (s - 3), Math.min(top, b.y - 6) - 8, 3); g.line(b.x - s + 1, Math.max(top, b.y - s), b.x + s - 1, Math.max(top, b.y - s), 3);
            g.color(0xD0101510); g.rrect(b.x - s + 4, b.y + s - 12, 2 * s - 8, 9, 3); g.color(0xFFF2C14E); g.rrect(b.x - s + 5, b.y + s - 11, (2 * s - 10) * k, 7, 3); return;
        }
        sprite(g, BUILD + b.type, b.x, b.y, 1, c, 1);
        if (b.type == World.TOWER) { World.Ent t = m.w.find(b.target); if (t == null) t = near(b); float a = t == null ? (World.side(b.team) == 0 ? 0 : 3.1416f) : (float) Math.atan2(t.y - b.y, t.x - b.x); sprite(g, GUNS + (Math.round(a / 6.2831853f * 16) & 15), b.x, b.y - 19, 1, c, 1); }
        float f = b.hp / b.maxHp(); if (f < .5f) { int q = (int) (m.clock * 11 + b.id); float s = b.type == World.HQ ? 1.5f : b.type == World.TOWER ? .7f : 1; fx(g, FIRE[q & 7], b.x - 14 * s, b.y - 30 * s, 26 * s, 40 * s, 0, .95f); if (f < .3f) { fx(g, FIRE[q + 3 & 7], b.x + 20 * s, b.y - 18 * s, 30 * s, 46 * s, 0, .95f); fx(g, GLOW, b.x, b.y - 20, 130 * s, 110 * s, 0xFFFF8030, .4f); } }
    }
    World.Unit near(World.Building b) { World.Unit best = null; float bd = World.TOWER_RANGE; for (World.Unit u : m.w.units) if (World.foe(u.team, b.team) && u.mode != World.INSIDE) { float d = World.dist(u.x, u.y, b.x, b.y); if (d < bd) { bd = d; best = u; } } return best; }
    void unit(World.Unit u) { if (u.type == World.HELI) { heli(u); return; } sprite(g, unitSprite(u.type, u.face, u.mv > .25f ? 1 + ((int) (u.anim / 7) & 3) : 0), u.rx, u.ry, u.type == World.BOSS ? 1.06f : u.type == World.TANK || u.type == World.ARTY ? 1.08f : 1.28f, m.colour(u.team), 1); }
    void heli(World.Unit u) {
        float y = u.ry - FLY + (float) Math.sin(m.clock * 3 + u.id) * 2.5f; int id = unitSprite(u.type, u.face, 0); sprite(g, id, u.rx + 26, u.ry + 6, .92f, 0xFF010101, .16f); sprite(g, id, u.rx, y, 1.1f, m.colour(u.team), 1);
        float a = m.clock * 23 + u.id, cy = y - 20; g.color(0x34202420); g.circle(u.rx, cy, 38); g.color(0xB0181C18); for (int i = 0; i < 2; i++) { float q = a + i * 1.5708f, cx = (float) Math.cos(q) * 37, sy = (float) Math.sin(q) * 37; g.line(u.rx - cx, cy - sy, u.rx + cx, cy + sy, 2.6f); }
    }
    static int hpc(float f) { return f > .6f ? 0xFF6FCB52 : f > .3f ? 0xFFF2C14E : 0xFFEE5A45; }
    void unitBar(World.Unit u) {
        float x = u.rx, y = u.ry, f = Math.max(0, Math.min(1, u.hp / u.maxHp()));
        if (u.type == World.BOSS) { g.color(0xE0101510); g.rrect(x - 72, y - 92, 144, 28, 6); g.color(m.colour(u.team)); g.rrect(x - 69, y - 89, 138 * f, 22, 5); g.color(0xFFFFFFFF); g.text("BOSS " + (int) Math.ceil(u.hp), x, y - 78, 21, 1, 130); return; }
        if (f > .99f && !u.sel) return; boolean big = World.armour(u.type); float R = big ? 20 : 12, up = u.type == World.HELI ? FLY + 36 : big ? 44 : 41; g.color(0xC0101510); g.rect(x - R - 1, y - up - 1, 2 * R + 2, 6); g.color(hpc(f)); g.rect(x - R, y - up, 2 * R * f, 4);
    }
    void bars(World.Building b) {
        float s = b.size() * World.T / 2f, f = Math.max(0, b.hp / b.maxHp()); int c = m.colour(b.team);
        if (b.type == World.HQ) { float y = b.y - s - 82; g.color(0xE0101510); g.rrect(b.x - 88, y, 176, 32, 7); g.color(c); if (f > 0) g.rrect(b.x - 85, y + 3, Math.max(6, 170 * f), 26, 5); g.color(0xFFFFFFFF); g.text((int) Math.ceil(b.hp) + " / " + (int) b.maxHp(), b.x, y + 16, 23, 1, 164); if (m.w.setup.count(0) + m.w.setup.count(1) > 2) { g.color(0xC0101510); g.rrect(b.x - 60, y - 27, 120, 25, 6); g.color(0xFFF2EFE4); g.text(m.who(b.team), b.x, y - 14, 20, 1, 112); } }
        else if (b.done() && f < .995f) { float y = b.y - s - (b.type == World.TOWER ? 26 : 34); g.color(0xC0101510); g.rect(b.x - s + 6, y, 2 * s - 12, 8); g.color(hpc(f)); g.rect(b.x - s + 7, y + 1, (2 * s - 14) * f, 6); }
        if (b.done() && b.type >= 1 && b.type <= 3 && b.team == m.me) for (int i = 0; i < 3; i++) { g.color(0xFF101510); g.circle(b.x - 17 + i * 17, b.y + s + 2, 7); g.color(i < b.workers ? 0xFFFFD23A : 0xFF6D756E); g.circle(b.x - 17 + i * 17, b.y + s + 2, 5); }
        if (b.done() && b.lvl > 1) for (int i = 0; i < b.lvl - 1; i++) { float x = b.x - s + 9 + i * 15, y = b.y + s - 12; g.color(0xFF101510); g.poly(x - 9, y + 7, x, y - 10, x + 9, y + 7); g.color(0xFFFFD23A); g.poly(x - 6, y + 5, x, y - 6.5f, x + 6, y + 5); }
        if (b.up > 0) { g.color(0xD0101510); g.rrect(b.x - s + 4, b.y + s - 10, 2 * s - 8, 9, 3); g.color(0xFF7CC4FF); g.rrect(b.x - s + 5, b.y + s - 9, (2 * s - 10) * Math.min(1, b.up), 7, 3); }
        if (b.id == m.pick) { g.color(0xFFEAF6FF); float q = s + 3; for (int i = -1; i < 2; i += 2) for (int j = -1; j < 2; j += 2) { g.line(b.x + i * q, b.y + j * q, b.x + i * (q - 16), b.y + j * q, 4); g.line(b.x + i * q, b.y + j * q, b.x + i * q, b.y + j * (q - 16), 4); } }
        if (b.queueLen > 0 && b.team == m.me) { g.color(0xE0101510); g.circle(b.x + s - 6, b.y - s - 4, 16); g.color(0xFFF2C14E); g.text("" + b.queueLen, b.x + s - 6, b.y - s - 4, 22, 1, 26); }
    }
    void particle(P p) {
        float k = p.age / p.life, x, y;
        switch (p.kind) {
            case 1: fx(g, BOOM[Math.min(15, (int) (k * 16))], p.x, p.y - k * p.size * .12f, p.size * 1.5f, p.size * 1.5f, 0, 1); break;
            case 2: { float s = p.size * (.7f + 1.1f * k) * 1.7f; fx(g, SMOKE[(int) p.rot & 3], p.x, p.y, s, s, p.c, .75f * (1 - k) * Math.min(1, p.age * 9)); break; }
            case 3: fx(g, GLOW, p.x, p.y, p.size * 2, p.size * 2, p.c, .85f * (1 - k)); break;
            case 4: fx(g, FLASH, p.x, p.y, p.size * 1.5f, p.size * 1.5f, 0, 1 - k * .5f); break;
            case 5: { x = p.x + (p.x2 - p.x) * k; y = p.y + (p.y2 - p.y) * k; float q = Math.min(1, k + .3f); g.color(0x80FFC860); g.line(x, y, p.x + (p.x2 - p.x) * q, p.y + (p.y2 - p.y) * q, 4); g.color(0xFFFFF4C8); g.line(x, y, p.x + (p.x2 - p.x) * q, p.y + (p.y2 - p.y) * q, 1.8f); break; }
            case 6: { x = p.x + (p.x2 - p.x) * k; y = p.y + (p.y2 - p.y) * k; float d = (float) Math.max(1, Math.hypot(p.x2 - p.x, p.y2 - p.y)), ux = (p.x2 - p.x) / d, uy = (p.y2 - p.y) / d; fx(g, GLOW, x - ux * 7, y - uy * 7, 34, 34, 0xFFFFA040, .9f); g.color(0xFF3A3F34); g.line(x - ux * 6, y - uy * 6, x + ux * 6, y + uy * 6, 4.5f); g.color(0xFFF07A20); g.line(x + ux * 6, y + uy * 6, x + ux * 9, y + uy * 9, 4); break; }
            case 7: { x = p.x + (p.x2 - p.x) * k; y = p.y + (p.y2 - p.y) * k; fx(g, GLOW, x, y, 26, 26, 0xFFFFE090, 1); break; }
            case 8: { int a = (int) (255 * (1 - k)) << 24; y = p.y - k * 18; g.color(a | 0x0C3A18); g.rect(p.x - 9, y - 4, 18, 8); g.rect(p.x - 4, y - 9, 8, 18); g.color(a | 0x5CE070); g.rect(p.x - 7.5f, y - 2.5f, 15, 5); g.rect(p.x - 2.5f, y - 7.5f, 5, 15); break; }
            case 10: fx(g, BOOM[Math.min(12, 3 + (int) (k * 9))], p.x, p.y, 20 + k * p.size, 20 + k * p.size, 0, 1 - k * .5f); break;
            case 11: { x = p.x + (p.x2 - p.x) * k; y = p.y + (p.y2 - p.y) * k; float hi = (float) Math.sin(k * 3.1416f) * 150; g.color(0x40000000); g.circle(x + hi * .3f, y + 30, 5); fx(g, GLOW, x, y - hi, 30, 30, 0xFFFFB060, .8f); g.color(0xFF22261F); g.circle(x, y - hi, 5); break; }
            case 9: g.color((int) (255 * (1 - k)) << 24 | p.c & 0xFFFFFF); g.ring(p.x, p.y, 28 - k * 18, 4); break;
            default:
        }
    }
    void ghost() {
        int T = World.T, s = World.B_SIZE[m.placing]; boolean ok = m.w.canPlace(m.me, m.placing, m.px, m.py) == null; float cx = (m.px + s / 2f) * T, cy = (m.py + s / 2f) * T;
        g.color(ok ? 0x7050E070 : 0x90E04030); g.rrect(m.px * T - 4, m.py * T - 4, s * T + 8, s * T + 8, 10); sprite(g, BUILD + m.placing, cx, cy, 1, m.colour(m.me), .8f);
        if (m.placing == World.TOWER) { sprite(g, GUNS + (m.left() ? 0 : 8), cx, cy - 19, 1, m.colour(m.me), .8f); g.color(0x90FFFFFF); g.ring(cx, cy, World.TOWER_RANGE, 3); }
        g.color(ok ? 0xFF8CF0A0 : 0xFFFF8070); float a = m.px * T - 4, b = m.py * T - 4, e = a + s * T + 8, f = b + s * T + 8, q = 16; g.line(a, b, a + q, b, 4); g.line(a, b, a, b + q, 4); g.line(e, b, e - q, b, 4); g.line(e, b, e, b + q, 4); g.line(a, f, a + q, f, 4); g.line(a, f, a, f - q, 4); g.line(e, f, e - q, f, 4); g.line(e, f, e, f - q, 4);
    }
}
