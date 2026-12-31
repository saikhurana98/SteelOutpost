package com.steeloutpost.core;

import java.io.*;
import java.util.*;

/** Complete game simulation. Pure Java, no Android code, so it can be tested on a computer. */
public final class World {
    public static final int T = 50, N = 8; // N places: 0-2 left team, 3-7 right team
    /** map size and depth of the base area, in tiles */
    public final int W, H, Z;
    public static final int STEEL = 0, FOOD = 1, GOLD = 2;
    // people
    public static final int WORKER = 0, RIFLE = 1, ROCKET = 2, MEDIC = 3, TANK = 4, BOSS = 5, SNIPER = 6, FLAMER = 7, ARTY = 8, HELI = 9, KINDS = 10;
    static boolean armour(int t) { return t == TANK || t == BOSS || t == ARTY || t == HELI; }
    /** tanks, flames and shells cannot reach helicopters */
    static boolean hitsAir(int t) { return t != TANK && t != FLAMER && t != ARTY; }
    public static final String[] UN = {"WORKER", "RIFLEMAN", "ROCKET", "MEDIC", "TANK CREW", "BOSS TANK", "SNIPER", "FLAMER", "ARTILLERY", "HELICOPTER"};
    public static final int[] U_GOLD = {30, 40, 70, 60, 150, 0, 90, 80, 220, 260};
    public static final float[] U_HP = {50, 90, 75, 70, 420, 2200, 60, 130, 170, 260};
    public static final float[] U_DMG = {0, 9, 34, 9, 42, 60, 55, 8, 80, 20};
    public static final float[] U_CD = {1, .8f, 2.2f, 1f, 1.9f, 1.7f, 2.6f, .3f, 4.6f, .55f};
    public static final float[] U_RANGE = {0, 130, 185, 95, 165, 175, 290, 85, 400, 155};
    public static final float[] U_SPEED = {70, 62, 54, 60, 46, 32, 56, 60, 38, 105};
    public static final float[] U_FOOD = {4, 6, 6, 6, 10, 0, 6, 6, 8, 8};   // eaten per minute
    public static final float[] U_STEEL = {0, 4, 8, 4, 18, 0, 6, 6, 16, 18};  // army upkeep per minute
    public static final float[] U_TIME = {5, 6, 9, 9, 14, 1, 8, 8, 16, 17};
    public static final float[] U_R = {9, 11, 11, 11, 20, 34, 11, 11, 20, 22};
    // buildings
    public static final int HQ = 0, FARM = 1, MILL = 2, BANK = 3, BARRACKS = 4, FACTORY = 5, TOWER = 6;
    public static final String[] BN = {"BASE", "FARM", "STEEL MILL", "BANK", "BARRACKS", "FACTORY", "TOWER"};
    public static final int[] B_STEEL = {0, 80, 90, 100, 120, 220, 120};
    public static final float[] B_HP = {2500, 450, 450, 450, 700, 900, 550};
    public static final int[] B_SIZE = {3, 2, 2, 2, 2, 2, 1};
    public static final float[] B_TIME = {1, 8, 8, 8, 10, 16, 10};
    public static final int MAX_ECO = 6, MAX_WORK = 3, MAX_LVL = 3, MAX_POP = 100;
    public static final float TOWER_DMG = 16, TOWER_CD = .7f, TOWER_RANGE = 215;
    // unit modes
    public static final int IDLE = 0, MOVE = 1, AMOVE = 2, ATTACK = 3, INSIDE = 4;
    // events
    public static final int E_SHOT = 1, E_ROCKET = 2, E_SHELL = 3, E_DIE = 4, E_BOOM = 5, E_HEAL = 6, E_BUILT = 7, E_READY = 8, E_BOSS = 9, E_HELP = 10, E_GIFT = 11, E_FLAME = 12, E_ARTY = 13, E_BLAST = 14;
    public static final float DT = .05f;

    public static class Ent {
        public int id, team, type;
        public float x, y, hp;
        public boolean dead;
    }
    public static class Unit extends Ent {
        public int mode, target, lane = -1, wp;
        public float tx, ty, hx, hy, cd, face, stuck, heat;
        public float rx, ry, anim, mv; // only for drawing
        public boolean wave, sel; int job, jobO, path; float jobT; // job: see Brain
        public float maxHp() { return U_HP[type]; }
    }
    public static class Building extends Ent {
        public int cx, cy, workers, target, rally;
        public float progress, cd, safe, train;
        public ArrayList<Integer> queue = new ArrayList<Integer>();
        public int queueLen, queueHead = -1, lvl = 1; public float full, up; // up: 0 idle, else upgrade progress 0..1
        public int size() { return B_SIZE[type]; }
        public boolean done() { return progress >= 1; }
        public float maxHp() { return type == HQ && full > 0 ? full : B_HP[type] * (1 + .4f * (lvl - 1)); }
    }
    public static class Ev { public int type, team; public float x, y, x2, y2; }

    public final Setup setup; public final int seed, style, maxPop;
    public final boolean[] active = new boolean[N]; public final float[] baseHp = new float[N];
    public float nextBoss = -1, bossEvery = 240; public int bossCount;
    public static int side(int t) { return t < 3 ? 0 : 1; }
    public static int first(int side) { return side == 0 ? 0 : 3; }
    public static int last(int side) { return side == 0 ? 3 : N; }
    public static boolean foe(int a, int b) { return side(a) != side(b); }
    public int team(int side) { return setup.count(side); }
    public final byte[] terrain; // 0 open, 1 obstacle
    public final boolean[] blocked;
    public final float[][] laneY;
    public final ArrayList<Unit> units = new ArrayList<Unit>();
    public final ArrayList<Building> buildings = new ArrayList<Building>();
    public final ArrayList<Ev> events = new ArrayList<Ev>();
    public final ArrayList<Ev> netEvents = new ArrayList<Ev>();
    public final float[][] res = new float[N][];
    public final float[] incomeMul = {1, 1, 1, 1, 1, 1, 1, 1};
    public final int[] unitMask = {991, 991, 991, 991, 991, 991, 991, 991}, buildMask = {127, 127, 127, 127, 127, 127, 127, 127};
    public final float[][] rate = new float[N][3];
    public final int[][] queued = new int[N][KINDS];
    public final int[] pop = new int[N], kills = new int[N], lost = new int[N];
    public final ArrayList<Bot> bots = new ArrayList<Bot>();
    final Brain[] brains = new Brain[2];
    /** adds a PC player; smart ones share one plan with their team */
    public void addBot(Bot b, boolean smart) { bots.add(b); if (!smart) return; b.smart = true; int s = side(b.team); if (brains[s] == null) brains[s] = new Brain(this, s); brains[s].members.add(b); }
    public boolean recordNet;
    public float time, survive;
    public int tick, winner = -1, nextId = 1;
    final float[] packAt = {-99, -99}; final int[] packLane = new int[2]; // PC players of one team attacking together
    // Keep the simulation generator's position across authority changes.
    static final class BattleRandom extends Random {
        private static final long serialVersionUID = 1L;
        long state;
        BattleRandom(long seed) { super(seed); state = (seed ^ 0x5DEECE66DL) & ((1L << 48) - 1); }
        @Override protected int next(int bits) {
            state = (state * 0x5DEECE66DL + 11) & ((1L << 48) - 1);
            return (int)(state >>> (48 - bits));
        }
    }
    final BattleRandom rnd;
    final HashMap<Integer, int[]> fields = new HashMap<Integer, int[]>();
    final HashMap<Integer, Ent> byId = new HashMap<Integer, Ent>();

    public World(int seed, int style, boolean populate) { this(Setup.duel(seed, style), populate); }
    public World(Setup su, boolean populate) {
        setup = su; seed = su.seed; style = su.style; int n0 = su.count(0), n1 = su.count(1), n = n0 + n1; boolean big = Math.max(n0, n1) > 1;
        boolean huge = Math.max(n0, n1) > 3; W = huge ? 72 : big ? 64 : 48; H = huge ? 51 : big ? 39 : 27; Z = huge ? 18 : big ? 16 : 12; maxPop = MAX_POP;
        terrain = new byte[W * H]; blocked = new boolean[W * H]; laneY = new float[3][W];
        for (int t = 0; t < N; t++) {
            active[t] = su.plays(t); res[t] = new float[]{300, 200, 160}; baseHp[t] = B_HP[HQ];
            if (side(t) == 1 && su.humans(1) == 0 && n0 > n1 && n1 > 0) baseHp[t] = Math.min(8500, Math.round(B_HP[HQ] * (1 + 1.4f * ((float) n0 / n1 - 1)) / 500) * 500); // outnumbered PC gets a stronger base
        }
        rnd = new BattleRandom(seed * 31L + 7);
        genMap();
        if (populate) for (int t = 0; t < N; t++) if (active[t]) {
            Building b = addBuilding(t, HQ, hqX(t), hqY(t));
            b.progress = 1; b.hp = b.maxHp();
            for (int i = 0; i < 2; i++) spawn(t, WORKER, b);
        }
        rebuildGrid();
    }

    public int hqX(int t) { int x = Z == 12 ? 3 : 4; return side(t) == 0 ? x : W - 3 - x; }
    public int hqY(int t) { int k = 0, n = team(side(t)); for (int i = first(side(t)); i < t; i++) if (active[i]) k++; return Math.round(H * (2 * k + 1) / (2f * n) - 1.5f); }
    // ------------------------------------------------------------ map: always three paths
    void genMap() {
        Random r = new Random(seed);
        int half = Z == 12 ? 2 : Z == 16 ? 3 : 4; float hs = H / 27f;
        float a1 = r.nextFloat() * 2 - 1, a2 = r.nextFloat() * 2 - 1;
        for (int x = 0; x < W; x++) {
            float p = (x - (Z - .5f)) / (W - 2 * Z);                     // 0..1 through the middle zone
            p = Math.max(0, Math.min(1, p));
            float bump = 4 * p * (1 - p);
            float s = p < .5f ? 1 : -1;
            float w2 = 4 * Math.abs(p - .5f) * (1 - 2 * Math.abs(p - .5f)); // two humps
            laneY[0][x] = 4 * hs + a1 * bump * 1.2f * hs;
            laneY[1][x] = (H - 1) / 2 + a2 * s * w2 * 2.6f * hs;
        }
        for (int x = 0; x < W; x++) laneY[2][x] = H - 1 - laneY[0][W - 1 - x];
        boolean link = r.nextInt(3) != 0;
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) {
            boolean open;
            if (x < Z || x >= W - Z) open = y >= 1 && y < H - 1;
            else {
                open = false;
                for (int l = 0; l < 3; l++) if (Math.abs(y - Math.round(laneY[l][x])) <= half) open = true;
                if (link && (x == W / 2 - 1 || x == W / 2) && y > laneY[0][x] && y < laneY[2][x]) open = true; // crossing in the centre
            }
            terrain[y * W + x] = (byte) (open ? 0 : 1);
        }
    }

    public float laneX(int i) { return (i == 0 ? Z + 1 : i == 1 ? W / 2 : W - Z - 2) * T; }
    float laneYAt(int lane, int i) { return (Math.round(laneY[lane][(int) (laneX(i) / T)]) + .5f) * T; }

    public void rebuildGrid() {
        for (int i = 0; i < blocked.length; i++) blocked[i] = terrain[i] != 0;
        for (Building b : buildings) if (!b.dead)
            for (int y = b.cy; y < b.cy + b.size(); y++) for (int x = b.cx; x < b.cx + b.size(); x++)
                if (in(x, y)) blocked[y * W + x] = true;
        fields.clear();
    }
    boolean in(int x, int y) { return x >= 0 && y >= 0 && x < W && y < H; }
    boolean blockedAt(float x, float y) {
        int tx = (int) Math.floor(x / T), ty = (int) Math.floor(y / T);
        return !in(tx, ty) || blocked[ty * W + tx];
    }
    boolean los(float x, float y, float x2, float y2) {
        float dx = x2 - x, dy = y2 - y, d = (float) Math.sqrt(dx * dx + dy * dy);
        int n = (int) (d / 14) + 1;
        float ox = d > 0 ? -dy / d * 10 : 0, oy = d > 0 ? dx / d * 10 : 0;
        for (int i = 1; i <= n; i++) {
            float px = x + dx * i / n, py = y + dy * i / n;
            if (blockedAt(px, py)) return false;
            if (i < n && (blockedAt(px + ox, py + oy) || blockedAt(px - ox, py - oy))) return false;
        }
        return true;
    }
    int nearestFree(float x, float y) {
        int best = -1; float bd = 1e18f;
        for (int i = 0; i < blocked.length; i++) if (!blocked[i]) {
            float dx = (i % W + .5f) * T - x, dy = (i / W + .5f) * T - y, d = dx * dx + dy * dy;
            if (d < bd) { bd = d; best = i; }
        }
        return best;
    }
    static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DY = {0, 0, 1, -1, 1, -1, 1, -1};
    int[] field(int goal) {
        int[] f = fields.get(goal);
        if (f != null) return f;
        if (fields.size() > 150) fields.clear();
        f = new int[W * H]; Arrays.fill(f, 1 << 28);
        ArrayDeque<Integer> q = new ArrayDeque<Integer>();
        f[goal] = 0; q.add(goal);
        while (!q.isEmpty()) {
            int c = q.poll(), x = c % W, y = c / W;
            for (int k = 0; k < 8; k++) {
                int nx = x + DX[k], ny = y + DY[k];
                if (!in(nx, ny) || blocked[ny * W + nx]) continue;
                if (k > 3 && (blocked[y * W + nx] || blocked[ny * W + x])) continue;
                int nd = f[c] + (k > 3 ? 7 : 5), n = ny * W + nx;
                if (nd < f[n]) { f[n] = nd; q.add(n); }
            }
        }
        fields.put(goal, f);
        return f;
    }

    // ------------------------------------------------------------ helpers
    public Ent find(int id) { if (id == 0) return null; Ent e = byId.get(id); return e == null || e.dead ? null : e; }
    public Building hq(int team) { for (Building b : buildings) if (b.team == team && b.type == HQ && !b.dead) return b; return null; }
    /** nearest enemy base still standing */
    public Building foeHq(int team, float x, float y) {
        Building best = null; float bd = 1e18f;
        for (Building b : buildings) if (b.type == HQ && !b.dead && foe(b.team, team)) { float d = dist(x, y, b.x, b.y); if (d < bd) { bd = d; best = b; } }
        return best;
    }
    public int count(int team, int type, boolean doneOnly) {
        int n = 0; for (Building b : buildings) if (!b.dead && b.team == team && b.type == type && (!doneOnly || b.done())) n++; return n;
    }
    public int countUnits(int team, int type) {
        int n = 0; for (Unit u : units) if (!u.dead && u.team == team && (type < 0 ? u.type != WORKER : u.type == type)) n++; return n;
    }
    // ------------------------------------------------------------ people sorted into squares, so big armies stay fast
    static final int CELL = 100; int gw, gh; int[] head, link = new int[256]; boolean grid;
    void sortUnits() {
        int n = units.size(); grid = n > 150; if (!grid) return;
        if (head == null) { gw = W * T / CELL + 1; gh = H * T / CELL + 1; head = new int[gw * gh]; } if (link.length < n) link = new int[n * 2];
        Arrays.fill(head, -1); for (int i = n - 1; i >= 0; i--) { Unit u = units.get(i); if (u.mode == INSIDE) continue; int c = cellY(u.y) * gw + cellX(u.x); link[i] = head[c]; head[c] = i; }
    }
    int cellX(float x) { return Math.max(0, Math.min(gw - 1, (int) (x / CELL))); }
    int cellY(float y) { return Math.max(0, Math.min(gh - 1, (int) (y / CELL))); }
    static float edge(Ent e, float x, float y) {
        if (e instanceof Building) {
            Building b = (Building) e; float s = b.size() * T;
            float dx = Math.max(Math.max(b.cx * T - x, 0), x - (b.cx * T + s)), dy = Math.max(Math.max(b.cy * T - y, 0), y - (b.cy * T + s));
            return (float) Math.sqrt(dx * dx + dy * dy);
        }
        float dx = e.x - x, dy = e.y - y;
        return Math.max(0, (float) Math.sqrt(dx * dx + dy * dy) - U_R[e.type]);
    }
    void ev(int type, int team, float x, float y, float x2, float y2) {
        Ev e = new Ev(); e.type = type; e.team = team; e.x = x; e.y = y; e.x2 = x2; e.y2 = y2;
        if (events.size() < 300) events.add(e);
        if (recordNet && netEvents.size() < 300) netEvents.add(e);
    }
    Building addBuilding(int team, int type, int cx, int cy) {
        Building b = new Building(); b.id = nextId++; b.team = team; b.type = type; b.cx = cx; b.cy = cy;
        b.x = (cx + b.size() / 2f) * T; b.y = (cy + b.size() / 2f) * T; b.full = baseHp[team]; b.hp = b.maxHp() * .15f;
        buildings.add(b); byId.put(b.id, b); rebuildGrid();
        return b;
    }
    Unit spawn(int team, int type, Building at) {
        Unit u = new Unit(); u.id = nextId++; u.team = team; u.type = type; u.hp = u.maxHp();
        int side = side(team) == 0 ? 1 : -1;
        u.x = at.x + side * (at.size() * T / 2 + 18); u.y = at.y + (rnd.nextFloat() - .5f) * at.size() * T;
        if (blockedAt(u.x, u.y)) { int f = nearestFree(u.x, u.y); u.x = (f % W + .5f) * T; u.y = (f / W + .5f) * T; }
        u.hx = u.x; u.hy = u.y; u.rx = u.x; u.ry = u.y; u.face = side == 1 ? 0 : 3.1416f;
        units.add(u); byId.put(u.id, u);
        if (type != WORKER) { // walk to a gathering place in front of the base
            Building h = hq(team);
            if (h != null) order(u, MOVE, h.x + side * (230 + rnd.nextInt(130)), h.y + (rnd.nextFloat() - .5f) * 300, 0);
        }
        return u;
    }

    // ------------------------------------------------------------ player commands (null = OK, else reason)
    public String canPlace(int team, int type, int cx, int cy) {
        int s = B_SIZE[type];
        if (side(team) == 0 ? cx + s > Z + 2 : cx < W - Z - 2) return "Too far from your base";
        for (int y = cy - 1; y <= cy + s; y++) for (int x = cx - 1; x <= cx + s; x++) {
            boolean inner = x >= cx && y >= cy && x < cx + s && y < cy + s;
            if (!in(x, y)) { if (inner) return "Outside the map"; continue; }
            if (inner && terrain[y * W + x] != 0) return "Blocked ground";
            if (terrain[y * W + x] == 0 && blocked[y * W + x]) return "Too close to another building";
            if (x >= Z && x < W - Z) return "Keep the paths clear";
        }
        return null;
    }
    public String canBuild(int team, int type) {
        if (type < 1 || type > 6 || (buildMask[team] >> type & 1) == 0) return "Not available yet";
        if (type <= BANK && count(team, type, false) >= MAX_ECO) return "Maximum " + MAX_ECO + " of these";
        if (type == TOWER && count(team, type, false) >= 8) return "Maximum 8 towers";
        if ((type == BARRACKS || type == FACTORY) && count(team, type, false) >= 4) return "Maximum 4 of these";
        if (res[team][STEEL] < B_STEEL[type]) return "Not enough steel";
        return null;
    }
    public String build(int team, int type, int cx, int cy) {
        String e = canBuild(team, type); if (e == null) e = canPlace(team, type, cx, cy);
        if (e != null) return e;
        res[team][STEEL] -= B_STEEL[type];
        addBuilding(team, type, cx, cy);
        return null;
    }
    public static final float[] EARN = {0, 1, 2, 3.5f};
    /** steel for the next level: the price again, then 1.6 times the price */
    public static int upCost(Building b) { return Math.round(B_STEEL[b.type] * (b.lvl == 1 ? 1 : 1.6f) / 10) * 10; }
    public String canUpgrade(int team, Building b) {
        if (b == null || b.dead || b.team != team || b.type == HQ) return "Not possible"; if (!b.done()) return "Still building"; if (b.up > 0) return "Already upgrading"; if (b.lvl >= MAX_LVL) return "Highest level";
        return res[team][STEEL] < upCost(b) ? "Not enough steel" : null;
    }
    public String upgrade(int team, int id) { Ent e = find(id); Building b = e instanceof Building ? (Building) e : null; String s = canUpgrade(team, b); if (s != null) return s; res[team][STEEL] -= upCost(b); b.up = .001f; return null; }
    static int trainedAt(int unit) { return unit == WORKER ? HQ : unit == TANK || unit == ARTY || unit == HELI ? FACTORY : BARRACKS; }
    public String canHire(int team, int type) {
        if (type < 0 || type >= KINDS || type == BOSS || (unitMask[team] >> type & 1) == 0) return "Not available yet";
        int at = trainedAt(type), q = 0;
        if (count(team, at, true) == 0) return "Build a " + BN[at].toLowerCase(Locale.US) + " first";
        if (res[team][FOOD] <= 0) return "No food - build farms";
        for (int v : queued[team]) q += v;
        if (pop[team] + q >= maxPop) return "Maximum " + maxPop + " people";
        if (type == WORKER && countUnits(team, WORKER) + queued[team][WORKER] >= 3 * MAX_ECO * 3) return "Enough workers";
        if (res[team][GOLD] < U_GOLD[type]) return "Not enough gold";
        return null;
    }
    public String hire(int team, int type) {
        String e = canHire(team, type); if (e != null) return e;
        Building best = null;
        for (Building b : buildings) if (!b.dead && b.team == team && b.type == trainedAt(type) && b.done()
                && (best == null || b.queue.size() < best.queue.size())) best = b;
        if (best == null || best.queue.size() >= 20) return "Queue is full";
        res[team][GOLD] -= U_GOLD[type]; best.queue.add(type); queued[team][type]++;
        return null;
    }
    public static final int GIFT = 50;
    /** hand 50 of one currency to a friend */
    public String give(int team, int k, int to) {
        if (k < 0 || k > 2 || to < 0 || to >= N || to == team || !active[to] || foe(team, to)) return "Pick a friend first";
        if (res[team][k] < GIFT) return "You need " + GIFT + " first";
        res[team][k] -= GIFT; res[to][k] = Math.min(9999, res[to][k] + GIFT); ev(E_GIFT, team, k, to, 0, 0);
        return null;
    }
    /** tells human friends, and PC friends send their free army */
    public void askHelp(int team) {
        Building h = hq(team); if (h == null) return; ev(E_HELP, team, h.x, h.y, 0, 0);
        for (Bot b : bots) if (b.team != team && !foe(b.team, team)) { b.hx = h.x + (side(team) == 0 ? 200 : -200); b.hy = h.y; b.helpUntil = time + 25; for (int k = 0; k < 3; k++) if (res[b.team][k] > 220) give(b.team, k, team); }
        if (brains[side(team)] != null) brains[side(team)].helpT[team] = time + 25;
    }
    void order(Unit u, int mode, float x, float y, int target) {
        if (u.mode == INSIDE) return;
        u.mode = mode; u.target = target; u.lane = -1; u.stuck = 0; u.wave = false;
        x = Math.max(5, Math.min(W * T - 5, x)); y = Math.max(5, Math.min(H * T - 5, y));
        if (u.type != HELI && blockedAt(x, y)) { int f = nearestFree(x, y); x = (f % W + .5f) * T; y = (f / W + .5f) * T; }
        u.tx = x; u.ty = y;
    }
    ArrayList<Unit> own(int team, int[] ids) {
        ArrayList<Unit> l = new ArrayList<Unit>(); HashSet<Integer> seen = new HashSet<Integer>();
        for (int id : ids) { Ent e = find(id); if (e instanceof Unit && e.team == team && e.type != WORKER && seen.add(id)) l.add((Unit) e); }
        return l;
    }
    /** square spiral keeps people apart at the destination */
    static float[] spiral(int i) {
        int ring = (int) Math.ceil((Math.sqrt(i + 1) - 1) / 2), ox = 0, oy = 0;
        if (ring > 0) { int k = i - (2 * ring - 1) * (2 * ring - 1), side = k / (2 * ring), o = k % (2 * ring) - ring + 1;
            if (side == 0) { ox = ring; oy = o; } else if (side == 1) { ox = -o; oy = ring; } else if (side == 2) { ox = -ring; oy = -o; } else { ox = o; oy = -ring; } }
        return new float[]{ox, oy};
    }
    public void command(int team, int mode, float x, float y, int target, int[] ids) {
        if (mode < IDLE || mode > ATTACK || Float.isNaN(x) || Float.isNaN(y)) return;
        ArrayList<Unit> l = own(team, ids);
        Ent t = find(target); if (mode == ATTACK && (t == null || !foe(t.team, team))) return;
        int i = 0;
        for (Unit u : l) {
            float[] sp = spiral(i); float ox = sp[0], oy = sp[1];
            i++;
            if (mode == IDLE) { order(u, IDLE, u.x, u.y, 0); u.hx = u.x; u.hy = u.y; }
            else order(u, mode, x + ox * 32, y + oy * 32, mode == ATTACK ? target : 0);
        }
    }
    /** Send army along path 0 top, 1 middle, 2 bottom towards the enemy base. */
    public void attackLane(int team, int lane, int[] ids) {
        if (lane < 0 || lane > 2) return;
        for (Unit u : own(team, ids)) sendLane(u, lane);
    }
    void sendLane(Unit u, int lane) {
        order(u, AMOVE, u.x, u.y, 0); u.lane = lane; u.wp = 0; nextWp(u);
    }
    void nextWp(Unit u) {
        while (u.wp < 3) {
            boolean left = side(u.team) == 0; int i = left ? u.wp : 2 - u.wp;
            float x = laneX(i), y = laneYAt(lane3(u.lane), i);
            boolean passed = left ? u.x > x - 20 : u.x < x + 20;
            u.wp++;
            if (!passed) { u.tx = x; u.ty = Math.max(20, Math.min(H * T - 20, y + ((u.id * 37) % 5 - 2) * 32)); if (blockedAt(u.tx, u.ty)) u.ty = y; return; }
        }
        Building h = foeHq(u.team, u.x, u.y); u.wp = 4;
        if (h != null) { int f = nearestFree(h.x + (side(u.team) == 0 ? -100 : 100), h.y + ((u.id * 53) % 7 - 3) * 25); u.tx = (f % W + .5f) * T; u.ty = (f / W + .5f) * T; }
    }
    static int lane3(int l) { return l < 0 ? 1 : l > 2 ? 1 : l; }

    // ------------------------------------------------------------ one tick = 1/20 second
    public void step() {
        if (winner >= 0) return;
        tick++; time += DT; sortUnits();
        economy();
        for (int i = 0; i < buildings.size(); i++) if (!buildings.get(i).dead) updBuilding(buildings.get(i));
        for (int i = 0; i < units.size(); i++) if (!units.get(i).dead) updUnit(units.get(i));
        land(); separate();
        cleanup();
        for (int i = 0; i < bots.size(); i++) bots.get(i).update();
        for (Brain b : brains) if (b != null) b.update();
        if (nextBoss > 0 && time >= nextBoss) {
            nextBoss += bossEvery; bossCount++; Building h = null; for (int t = 3; t < N && h == null; t++) if ((t + bossCount) % 2 == 0) h = hq(t); for (int t = 3; t < N && h == null; t++) h = hq(t);
            for (int i = 0; h != null && i < Math.max((bossCount + 2) / 3, team(0) - 1); i++) { Unit u = spawn(h.team, BOSS, h); if (brains[1] == null) { sendLane(u, rnd.nextInt(3)); u.wave = true; } ev(E_BOSS, h.team, u.x, u.y, 0, 0); }
        }
        // winner is a side: 0 left, 1 right. A team loses only when all of its bases are gone.
        if (!alive(0)) winner = 1; else if (!alive(1)) winner = 0;
        else if (survive > 0 && time >= survive) winner = 0;
    }
    public boolean alive(int side) { for (int t = first(side); t < last(side); t++) if (hq(t) != null) return true; return false; }
    void economy() {
        for (int t = 0; t < N; t++) if (active[t]) {
            float[] in = {40, 40, 45}; float[] out = {0, 0, 0}; pop[t] = 0;
            for (Building b : buildings) if (!b.dead && b.team == t && b.done() && b.type >= FARM && b.type <= BANK) {
                int k = b.type == FARM ? FOOD : b.type == MILL ? STEEL : GOLD;
                in[k] += (30 + 25 * b.workers) * EARN[b.lvl];
            }
            for (Unit u : units) if (!u.dead && u.team == t) { pop[t]++; out[FOOD] += U_FOOD[u.type]; out[STEEL] += U_STEEL[u.type]; }
            for (int k = 0; k < 3; k++) {
                rate[t][k] = in[k] * incomeMul[t] - out[k];
                res[t][k] = Math.max(0, Math.min(9999, res[t][k] + rate[t][k] * DT / 60));
            }
        }
    }
    public boolean hungry(int t) { return res[t][FOOD] <= 0; }
    public boolean unpaid(int t) { return res[t][STEEL] <= 0 && rate[t][STEEL] < 0; }

    void updBuilding(Building b) {
        b.safe += DT;
        if (!b.done()) {
            float d = DT / B_TIME[b.type]; b.progress += d; b.hp = Math.min(b.maxHp(), b.hp + b.maxHp() * .85f * d);
            if (b.done()) { b.progress = 1; ev(E_BUILT, b.team, b.x, b.y, 0, 0); }
            return;
        }
        if (b.up > 0) { b.up += DT / (b.lvl == 1 ? 8 : 12); if (b.up >= 1) { float o = b.maxHp(); b.up = 0; b.lvl++; b.hp += b.maxHp() - o; ev(E_BUILT, b.team, b.x, b.y, 0, 0); } }
        if (b.safe > 12 && b.type != HQ) b.hp = Math.min(b.maxHp(), b.hp + 6 * DT); // slow repair, never for the base
        if (!b.queue.isEmpty()) {
            b.train += b.lvl == 1 ? DT : DT * (b.lvl == 2 ? 1.6f : 2.3f); int type = b.queue.get(0);
            if (b.train >= U_TIME[type]) { b.train = 0; b.queue.remove(0); queued[b.team][type]--; spawn(b.team, type, b); ev(E_READY, b.team, b.x, b.y, 0, 0); }
        }
        b.queueLen = b.queue.size(); b.queueHead = b.queueLen > 0 ? b.queue.get(0) : -1;
        if (b.type == TOWER || b.type == HQ) {
            b.cd -= DT;
            float range = b.type == TOWER ? TOWER_RANGE : b.full > B_HP[HQ] ? 200 : 170;
            Ent t = find(b.target);
            if (t == null || edge(t, b.x, b.y) > range) { b.target = 0; if ((tick + b.id) % 6 == 0) { t = nearestUnit(b.team, b.x, b.y, range, true); if (t != null) b.target = t.id; } else t = null; }
            if (t != null && b.cd <= 0) { b.cd = TOWER_CD; hit(t, (b.type == TOWER ? TOWER_DMG * (.5f + .5f * b.lvl) : b.full > B_HP[HQ] ? 20 : 10) * (armour(t.type) ? .8f : 1), b.team); ev(E_SHOT, b.team, b.x, b.y - 10, t.x, t.y); }
        }
    }
    /** nearest enemy of this team */
    Unit nearestUnit(int team, float x, float y, float range, boolean air) {
        Unit best = null; float bd = range;
        if (!grid) { for (Unit u : units) if (!u.dead && foe(u.team, team) && u.mode != INSIDE && (air || u.type != HELI)) { float d = edge(u, x, y); if (d < bd) { bd = d; best = u; } } return best; }
        int x1 = cellX(x + range + 34), y1 = cellY(y + range + 34);
        for (int cy = cellY(y - range - 34); cy <= y1; cy++) for (int cx = cellX(x - range - 34); cx <= x1; cx++) for (int i = head[cy * gw + cx]; i >= 0; i = link[i]) {
            Unit u = units.get(i); if (u.dead || !foe(u.team, team) || u.mode == INSIDE || !air && u.type == HELI) continue; float d = edge(u, x, y); if (d < bd) { bd = d; best = u; } }
        return best;
    }
    /** damage to every enemy on the ground near a point */
    void area(float x, float y, float R, float dmg, int by, int team, Ent skip) {
        for (int i = 0; i < units.size(); i++) { Unit o = units.get(i); if (o == skip || o.dead || o.type == HELI || o.mode == INSIDE || !foe(o.team, team)) continue; float dx = o.x - x, dy = o.y - y; if (dx > R || dx < -R || dy > R || dy < -R) continue; float d = (float) Math.sqrt(dx * dx + dy * dy); if (d < R) hit(o, dmg * mult(by, o) * (1 - .5f * d / R), team); }
    }
    static class Shell { float t, x, y, dmg; int team; }
    final ArrayList<Shell> shells = new ArrayList<Shell>();
    /** artillery shells come down where they were aimed */
    void land() {
        for (int i = shells.size() - 1; i >= 0; i--) { Shell q = shells.get(i); q.t -= DT; if (q.t > 0) continue; shells.remove(i); area(q.x, q.y, 72, q.dmg, ARTY, q.team, null);
            for (int k = 0; k < buildings.size(); k++) { Building b = buildings.get(k); if (!b.dead && foe(b.team, q.team) && edge(b, q.x, q.y) < 24) hit(b, q.dmg * mult(ARTY, b), q.team); } ev(E_BLAST, q.team, q.x, q.y, 0, 0); }
    }
    void hit(Ent t, float dmg, int byTeam) {
        if (t.dead) return;
        t.hp -= dmg;
        if (t instanceof Building) ((Building) t).safe = 0;
        if (t.hp <= 0) {
            t.dead = true; t.hp = 0; kills[byTeam]++; lost[t.team]++;
            ev(t instanceof Building || armour(t.type) ? E_BOOM : E_DIE, t.team, t.x, t.y, 0, 0);
        }
    }
    static float mult(int by, Ent t) {
        if (t instanceof Building) return by == RIFLE ? .45f : by == ROCKET || by == FLAMER ? 1.5f : by == SNIPER ? .2f : by == ARTY ? 1.7f : by == HELI ? .8f : 1.1f;
        if (armour(t.type)) return by == RIFLE ? .4f : by == ROCKET ? 1.7f : by == SNIPER ? .35f : by == FLAMER ? .5f : 1;
        return by == ROCKET ? .55f : by == SNIPER ? 1.3f : by == FLAMER ? 1.25f : 1;
    }
    void updUnit(Unit u) {
        if (u.type == WORKER) { worker(u); return; }
        u.cd -= DT; u.heat = Math.max(0, u.heat - DT);
        if (u.type == MEDIC) { medic(u); return; }
        Ent t = find(u.target); boolean air = hitsAir(u.type); if (!air && t instanceof Unit && t.type == HELI) t = null;
        if (u.target != 0 && t == null) { u.target = 0; if (u.mode == ATTACK) { u.mode = IDLE; u.hx = u.x; u.hy = u.y; } }
        float range = U_RANGE[u.type], look = range + (u.type == ARTY ? 0 : 90);
        if (u.mode != MOVE && u.mode != ATTACK && (tick + u.id) % 8 == 0) {
            Ent n = nearestUnit(u.team, u.x, u.y, look, air); if (u.type == ARTY && n != null && edge(n, u.x, u.y) < 110) n = null;
            if (n == null) { float bd = look; for (Building b : buildings) if (!b.dead && foe(b.team, u.team)) { float d = edge(b, u.x, u.y); if (b.type == TOWER) d -= 60; if (d < bd) { bd = d; n = b; } } }
            if (n != null && !(t != null && t instanceof Unit && edge(t, u.x, u.y) <= range)) { u.target = n.id; t = n; }
        }
        if (t != null && u.mode != MOVE) {
            float d = edge(t, u.x, u.y);
            if (u.mode != ATTACK && d > range + 150) u.target = 0;
            else if (u.mode == IDLE && dist(u.x, u.y, u.hx, u.hy) > 260) { u.target = 0; u.mode = MOVE; u.tx = u.hx; u.ty = u.hy; }
            else if (d <= range) {
                u.face = (float) Math.atan2(t.y - u.y, t.x - u.x);
                if (u.cd <= 0) {
                    u.cd = U_CD[u.type]; u.heat = .15f;
                    float pay = unpaid(u.team) ? .5f : 1;
                    if (u.type == ARTY) { if (d < 100) return; Shell q = new Shell(); q.t = .5f + d / 480; q.x = t.x; q.y = t.y; q.team = u.team; q.dmg = U_DMG[ARTY] * pay; shells.add(q); ev(E_ARTY, u.team, u.x, u.y, t.x, t.y); return; }
                    if (u.type == FLAMER) { ev(E_FLAME, u.team, u.x, u.y, t.x, t.y); area(t.x, t.y, 36, U_DMG[FLAMER] * .7f * pay, FLAMER, u.team, t); }
                    hit(t, U_DMG[u.type] * mult(u.type, t) * pay, u.team); if (u.type == FLAMER) return;
                    if (u.type == BOSS) area(t.x, t.y, 55, U_DMG[BOSS] * .6f, BOSS, u.team, t);
                    ev(u.type == RIFLE || u.type == SNIPER || u.type == HELI ? E_SHOT : u.type == ROCKET ? E_ROCKET : E_SHELL, u.team, u.x, u.y, t.x, t.y);
                }
                return;
            } else {
                float gx = t.x, gy = t.y;
                if (t instanceof Building) { Building b = (Building) t; float s = b.size() * T;
                    gx = clamp(u.x, b.cx * T - 5, b.cx * T + s + 5); gy = clamp(u.y, b.cy * T - 5, b.cy * T + s + 5); }
                go(u, gx, gy); return;
            }
        }
        travel(u);
    }
    static float clamp(float v, float a, float b) { return v < a ? a : v > b ? b : v; }
    void travel(Unit u) {
        if (u.mode != MOVE && u.mode != AMOVE) {
            return;
        }
        float ox = u.x, oy = u.y, d = dist(u.x, u.y, u.tx, u.ty);
        if (u.lane >= 0 && u.wp < 4 && d < 90) { nextWp(u); d = dist(u.x, u.y, u.tx, u.ty); }
        if (d < 7 || (d < 90 && u.stuck > .8f)) { u.mode = IDLE; u.lane = -1; u.hx = u.x; u.hy = u.y; u.stuck = 0; return; }
        go(u, u.tx, u.ty);
        if (dist(ox, oy, u.x, u.y) < U_SPEED[u.type] * DT * .35f) u.stuck += DT; else u.stuck = Math.max(0, u.stuck - DT);
    }
    void medic(Unit u) {
        if (u.mode != MOVE && (tick + u.id) % 6 == 0) {
            Unit best = null; float bs = 0; u.target = 0;
            for (Unit a : units) if (!a.dead && !foe(a.team, u.team) && a != u && a.mode != INSIDE && a.hp < a.maxHp() - 1) {
                float d = dist(u.x, u.y, a.x, a.y); if (d > 230) continue;
                float s = (1 - a.hp / a.maxHp()) * 200 + (230 - d); if (s > bs) { bs = s; best = a; }
            }
            if (best != null) u.target = best.id;
        }
        Ent t = find(u.target);
        if (t != null && u.mode != MOVE) {
            if (dist(u.x, u.y, t.x, t.y) > U_RANGE[MEDIC]) go(u, t.x, t.y);
            else if (u.cd <= 0 && !hungry(u.team)) { u.cd = 1; t.hp = Math.min(U_HP[t.type], t.hp + U_DMG[MEDIC]); u.face = (float) Math.atan2(t.y - u.y, t.x - u.x); ev(E_HEAL, u.team, t.x, t.y, 0, 0); }
            return;
        }
        travel(u);
    }
    void worker(Unit u) {
        Ent e = find(u.target);
        if (u.mode == INSIDE) {
            if (e == null) { u.mode = IDLE; u.target = 0; }
            return;
        }
        if (e == null || ((Building) e).workers >= MAX_WORK) {
            u.target = 0;
            if ((tick + u.id) % 10 != 0) return;
            Building best = null; float bs = 1e9f;
            for (Building b : buildings) if (!b.dead && b.team == u.team && b.type >= FARM && b.type <= BANK && b.done()) {
                int coming = b.workers; for (Unit o : units) if (!o.dead && o.type == WORKER && o.mode != INSIDE && o.target == b.id) coming++;
                float s = coming * 1000 + res[u.team][b.type == FARM ? FOOD : b.type == MILL ? STEEL : GOLD] * .5f;
                if (coming < MAX_WORK && s < bs) { bs = s; best = b; }
            }
            if (best != null) u.target = best.id;
            return;
        }
        Building b = (Building) e; float s = b.size() * T;
        if (edge(b, u.x, u.y) < 9) { u.mode = INSIDE; u.x = b.x; u.y = b.y; b.workers++; return; }
        go(u, clamp(u.x, b.cx * T - 5, b.cx * T + s + 5), clamp(u.y, b.cy * T - 5, b.cy * T + s + 5));
    }
    static float dist(float x, float y, float a, float b) { x -= a; y -= b; return (float) Math.sqrt(x * x + y * y); }

    void go(Unit u, float gx, float gy) {
        if (u.type == HELI) { float ax = gx - u.x, ay = gy - u.y, q = (float) Math.sqrt(ax * ax + ay * ay); if (q < .01f) return; float m = Math.min(U_SPEED[HELI] * DT * (hungry(u.team) ? .6f : 1), q) / q; u.face = (float) Math.atan2(ay, ax); push(u, ax * m, ay * m, true); return; }
        float dx, dy; int cx = (int) (u.x / T), cy = (int) (u.y / T);
        boolean free = blockedAt(u.x, u.y);
        if (free) { int f = nearestFree(u.x, u.y); dx = (f % W + .5f) * T - u.x; dy = (f / W + .5f) * T - u.y; }
        else if (los(u.x, u.y, gx, gy)) { dx = gx - u.x; dy = gy - u.y; }
        else {
            int g = blockedAt(gx, gy) ? nearestFree(gx, gy) : (int) (gy / T) * W + (int) (gx / T);
            int[] f = field(g); int bx = cx, by = cy, bv = f[cy * W + cx];
            for (int k = 0; k < 8; k++) {
                int nx = cx + DX[k], ny = cy + DY[k];
                if (!in(nx, ny) || blocked[ny * W + nx]) continue;
                if (k > 3 && (blocked[cy * W + nx] || blocked[ny * W + cx])) continue;
                if (f[ny * W + nx] < bv) { bv = f[ny * W + nx]; bx = nx; by = ny; }
            }
            if (bx == cx && by == cy) { dx = gx - u.x; dy = gy - u.y; }
            else { dx = (bx + .5f) * T - u.x; dy = (by + .5f) * T - u.y; }
        }
        float d = (float) Math.sqrt(dx * dx + dy * dy); if (d < .01f) return;
        float sp = U_SPEED[u.type] * DT * (hungry(u.team) ? .6f : 1), m = Math.min(sp, d) / d;
        u.face = (float) Math.atan2(dy, dx);
        push(u, dx * m, dy * m, free);
    }
    void push(Unit u, float dx, float dy, boolean force) {
        if (force || !blockedAt(u.x + dx, u.y + dy)) { u.x += dx; u.y += dy; }
        else if (!blockedAt(u.x + dx, u.y)) u.x += dx;
        else if (!blockedAt(u.x, u.y + dy)) u.y += dy;
    }
    void separate() {
        int n = units.size();
        for (int i = 0; i < n; i++) {
            Unit a = units.get(i); if (a.dead || a.mode == INSIDE) continue;
            if (!grid) for (int j = i + 1; j < n; j++) apart(a, units.get(j));
            else { int x1 = cellX(a.x + 68), y1 = cellY(a.y + 68); for (int cy = cellY(a.y - 68); cy <= y1; cy++) for (int cx = cellX(a.x - 68); cx <= x1; cx++) for (int j = head[cy * gw + cx]; j >= 0; j = link[j]) if (j > i) apart(a, units.get(j)); }
        }
    }
    void apart(Unit a, Unit b) {
        if (b.dead || b.mode == INSIDE || (a.type == HELI) != (b.type == HELI)) return;
        float dx = b.x - a.x, dy = b.y - a.y, r = U_R[a.type] + U_R[b.type];
        if (dx > r || dx < -r || dy > r || dy < -r) return;
        float d = (float) Math.sqrt(dx * dx + dy * dy); if (d >= r) return;
        if (d < .01f) { dx = (a.id % 3) - 1; dy = 1; d = 1.4f; }
        float p = Math.min(2.2f, (r - d) * .25f) / d, ra = U_R[a.type], rb = U_R[b.type]; boolean fly = a.type == HELI;
        float wa = rb >= 20 && ra < rb ? 1.6f : ra >= 20 && rb < ra ? .4f : 1;
        push(a, -dx * p * wa, -dy * p * wa, fly); push(b, dx * p * (2 - wa), dy * p * (2 - wa), fly);
    }
    void cleanup() {
        boolean grid = false;
        for (int i = units.size() - 1; i >= 0; i--) if (units.get(i).dead) byId.remove(units.remove(i).id);
        for (int i = buildings.size() - 1; i >= 0; i--) { Building b = buildings.get(i);
            if (b.dead) { for (int q : b.queue) queued[b.team][q]--; byId.remove(b.id); buildings.remove(i); grid = true; } }
        if (grid) rebuildGrid();
    }

    // ------------------------------------------------------------ Wi-Fi snapshots (host -> guest)
    public byte[] snapshot() throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream(3000); DataOutputStream o = new DataOutputStream(bo);
        o.writeByte('W'); o.writeInt(tick); o.writeByte(winner); o.writeFloat(nextBoss);
        for (int t = 0; t < N; t++) if (active[t]) {
            for (int k = 0; k < 3; k++) { o.writeFloat(res[t][k]); o.writeFloat(rate[t][k]); }
            for (int k = 0; k < KINDS; k++) o.writeByte(queued[t][k]);
            o.writeShort(pop[t]); o.writeShort(kills[t]); o.writeShort(lost[t]);
        }
        o.writeShort(buildings.size());
        for (Building b : buildings) {
            o.writeInt(b.id); o.writeByte(b.type); o.writeByte(b.team); o.writeByte(b.cx); o.writeByte(b.cy); o.writeFloat(b.hp);
            o.writeByte((int) (b.progress * 100)); o.writeByte(b.workers); o.writeByte(b.queueLen); o.writeByte(b.queueHead); o.writeByte(b.lvl); o.writeByte((int) (b.up * 100));
        }
        o.writeShort(units.size());
        for (Unit u : units) {
            o.writeInt(u.id); o.writeByte(u.type); o.writeByte(u.team); o.writeByte(u.mode); o.writeShort((int) u.x); o.writeShort((int) u.y);
            o.writeShort((int) Math.ceil(u.hp)); o.writeByte((int) (u.face * 20));
        }
        o.writeShort(netEvents.size());
        for (Ev e : netEvents) { o.writeByte(e.type); o.writeByte(e.team); o.writeShort((int) e.x); o.writeShort((int) e.y); o.writeShort((int) e.x2); o.writeShort((int) e.y2); }
        netEvents.clear();
        return bo.toByteArray();
    }
    static int chk(int v, int lo, int hi) throws IOException { if (v < lo || v > hi) throw new IOException("bad data"); return v; }
    public void apply(DataInputStream i) throws IOException { // 'W' already read
        tick = i.readInt(); time = tick * DT; winner = chk(i.readByte(), -1, 1); nextBoss = i.readFloat();
        for (int t = 0; t < N; t++) if (active[t]) {
            for (int k = 0; k < 3; k++) { res[t][k] = i.readFloat(); rate[t][k] = i.readFloat(); }
            for (int k = 0; k < KINDS; k++) queued[t][k] = i.readByte();
            pop[t] = i.readShort(); kills[t] = i.readShort(); lost[t] = i.readShort();
        }
        int n = chk(i.readShort(), 0, 500); boolean grid = n != buildings.size();
        ArrayList<Building> nb = new ArrayList<Building>(); HashMap<Integer, Ent> ids = new HashMap<Integer, Ent>();
        for (int k = 0; k < n; k++) {
            int id = i.readInt(); Ent e = byId.get(id); Building b = e instanceof Building ? (Building) e : null;
            if (b == null) { b = new Building(); grid = true; }
            b.id = id; b.type = chk(i.readByte(), 0, 6); b.team = chk(i.readByte(), 0, N - 1); b.full = baseHp[b.team]; b.cx = chk(i.readByte(), 0, W - 1); b.cy = chk(i.readByte(), 0, H - 1);
            b.x = (b.cx + b.size() / 2f) * T; b.y = (b.cy + b.size() / 2f) * T; b.hp = i.readFloat();
            b.progress = i.readByte() / 100f; b.workers = chk(i.readByte(), 0, 9); b.queueLen = i.readByte(); b.queueHead = chk(i.readByte(), -1, KINDS - 1); b.lvl = chk(i.readByte(), 1, MAX_LVL); b.up = i.readByte() / 100f;
            nb.add(b); ids.put(id, b);
        }
        n = chk(i.readShort(), 0, 3000); ArrayList<Unit> nu = new ArrayList<Unit>();
        for (int k = 0; k < n; k++) {
            int id = i.readInt(); Ent e = byId.get(id); Unit u = e instanceof Unit ? (Unit) e : null; boolean fresh = u == null;
            if (fresh) u = new Unit();
            u.id = id; u.type = chk(i.readByte(), 0, KINDS - 1); u.team = chk(i.readByte(), 0, N - 1); u.mode = i.readByte(); u.x = i.readShort(); u.y = i.readShort();
            u.hp = i.readShort(); u.face = i.readByte() / 20f; if (fresh) { u.rx = u.x; u.ry = u.y; }
            nu.add(u); ids.put(id, u);
        }
        for (Ent e : byId.values()) if (!ids.containsKey(e.id)) e.dead = true;
        byId.clear(); byId.putAll(ids);
        buildings.clear(); buildings.addAll(nb); units.clear(); units.addAll(nu);
        n = chk(i.readShort(), 0, 400);
        for (int k = 0; k < n; k++) { Ev e = new Ev(); e.type = i.readByte(); e.team = chk(i.readByte(), 0, N - 1); e.x = i.readShort(); e.y = i.readShort(); e.x2 = i.readShort(); e.y2 = i.readShort(); if (events.size() < 300) events.add(e); }
        if (grid) rebuildGrid();
    }

    // ------------------------------------------------------------ computer opponent
    public static class Bot {
        public final World w; public final int team;
        public float firstAttack = 200, think = 1.5f; public int size = 6, growth = 2, maxArmy = 25, maxBuild = 14, workersPer = 2, lanes = 1, workerCap = 20; public float hx, hy, helpUntil; public boolean upgrades, pack, smart; Brain brain() { return smart ? w.brains[side(team)] : null; }
        float timer; int want = -1; public int waves;
        static final int[] ORDER = {MILL, FARM, BANK, BARRACKS, TOWER, MILL, BANK, FARM, FACTORY, TOWER, BANK, MILL, BARRACKS, FARM, TOWER, BANK, MILL, FACTORY, TOWER};
        static final int[] PLAN = {MILL, BANK, FARM, BARRACKS, MILL, BANK, TOWER, FARM, BARRACKS, FACTORY, BANK, TOWER, MILL, TOWER, FARM, FACTORY, TOWER, BANK, MILL, TOWER, BARRACKS, TOWER};
        public Bot(World w, int team) { this.w = w; this.team = team; }
        void update() {
            timer += DT; if (timer < think) return; timer = 0;
            Building hq = w.hq(team); if (w.foeHq(team, 0, 0) == null) return; boolean left = side(team) == 0;
            if (hq == null && !smart) { for (Unit u : w.units) if (!u.dead && u.team == team && u.type != WORKER && u.mode == IDLE && u.target == 0) { Building eh = w.foeHq(team, u.x, u.y); w.order(u, AMOVE, eh.x + (left ? -110 : 110), eh.y, 0); } return; } // base lost: fight on
            // build
            int[] c = new int[7]; int next = -1; int[] ORDER = smart ? PLAN : Bot.ORDER;
            for (int i = 0; i < Math.min(maxBuild, ORDER.length); i++) {
                int t = ORDER[i]; if ((w.buildMask[team] >> t & 1) == 0) continue;
                if (w.count(team, t, false) <= c[t]) { next = t; break; }
                c[t]++;
            }
            boolean built = hq != null && next >= 0 && w.res[team][STEEL] >= B_STEEL[next] + (w.time > 120 ? 40 : 0) && place(next, hq);
            if (!built && upgrades && w.time > 100 && (next < 0 || w.count(team, BANK, true) > 1 && w.count(team, MILL, false) > 1)) { // improve the weakest building, earners first
                Building up = null; float bs = 1e9f; for (Building b : w.buildings) if (w.canUpgrade(team, b) == null) { float q = b.lvl * 1000 + (b.type <= BANK ? w.rate[team][b.type == FARM ? FOOD : b.type == MILL ? STEEL : GOLD] * (b.type == BANK ? 1 : 1.6f) : 700); if (q < bs) { bs = q; up = b; } }
                if (up != null && w.res[team][STEEL] > upCost(up) + 20) w.upgrade(team, up.id);
            }
            // hire
            int eco = w.count(team, FARM, true) + w.count(team, MILL, true) + w.count(team, BANK, true);
            int wk = w.countUnits(team, WORKER) + w.queued[team][WORKER], army = w.countUnits(team, -1);
            for (int t = 1; t < KINDS; t++) army += w.queued[team][t];
            if (hq != null && wk < Math.min(eco * workersPer, workerCap) && (wk < 4 || wk <= army + 3)) w.hire(team, WORKER);
            else for (int tries = 0; tries < (upgrades ? 5 : 1); tries++) if (army < maxArmy && w.rate[team][FOOD] > (upgrades && army > 30 ? 20 : -40) && w.rate[team][STEEL] > (upgrades && army > 30 ? 20 : -30) || smart && army < maxArmy && w.res[team][FOOD] > 500 && w.res[team][STEEL] > 400) {
                if (want < 0 && smart) want = brain().pick(team);
                if (want < 0) { int r = w.rnd.nextInt(100); want = r < 45 ? RIFLE : r < 68 ? ROCKET : r < 78 ? MEDIC : TANK;
                    if ((w.unitMask[team] & 960) != 0) { int q = r * 7 % 100; want = q < 27 ? RIFLE : q < 45 ? ROCKET : q < 53 ? MEDIC : q < 63 ? SNIPER : q < 73 ? FLAMER : q < 86 ? TANK : q < 92 ? ARTY : HELI; }
                    if ((w.unitMask[team] >> want & 1) == 0 || w.count(team, trainedAt(want), true) == 0) want = RIFLE; }
                if (w.hire(team, want) == null) { want = -1; army++; } else break;
            }
            if (smart) return; // the team plan moves the army
            // fight
            Unit intruder = null; float bd = 700;
            for (Unit u : w.units) if (!u.dead && foe(u.team, team) && u.mode != INSIDE) { float d = dist(u.x, u.y, hq.x, hq.y); if (d < bd) { bd = d; intruder = u; } }
            int ready = 0; for (Unit u : w.units) if (!u.dead && u.team == team && u.type != WORKER && !u.wave) ready++;
            boolean go = w.time >= firstAttack && ready >= Math.min(size, maxArmy - 2); int lane = w.rnd.nextInt(3), sd = side(team);
            if (pack) { if (go) { if (w.time - w.packAt[sd] < 4) lane = w.packLane[sd]; else { w.packAt[sd] = w.time; w.packLane[sd] = lane; } } else if (w.time - w.packAt[sd] < 4 && ready >= size / 3) { go = true; lane = w.packLane[sd]; } }
            for (Unit u : w.units) if (!u.dead && u.team == team && u.type != WORKER) {
                if (u.wave) { if (u.mode == IDLE && u.target == 0) { Building eh = w.foeHq(team, u.x, u.y); w.order(u, AMOVE, eh.x + (left ? -110 : 110), eh.y + w.rnd.nextInt(160) - 80, 0); u.wave = true; } }
                else if (go) { w.sendLane(u, (lane + u.id % lanes) % 3); u.wave = true; }
                else if (intruder != null && u.mode == IDLE) w.order(u, AMOVE, intruder.x, intruder.y, 0);
                else if (w.time < helpUntil) { if (u.mode == IDLE && dist(u.x, u.y, hx, hy) > 250) w.order(u, AMOVE, hx, hy + w.rnd.nextInt(160) - 80, 0); }
                else if (intruder == null && u.mode == IDLE && u.target == 0 && dist(u.x, u.y, hq.x, hq.y) > 500) w.order(u, MOVE, hq.x + (left ? 280 : -280), hq.y + w.rnd.nextInt(300) - 150, 0);
            }
            if (go) { waves++; size += growth; }
        }
        boolean place(int type, Building hq) {
            for (int k = 0; k < 40; k++) {
                int v = w.team(side(team)) > 1 ? 13 : 19, dx = type == TOWER ? w.Z - 6 + w.rnd.nextInt(3) : w.rnd.nextInt(w.Z - 3) - 3, dy = w.rnd.nextInt(v) - v / 2;
                int cx = side(team) == 0 ? 4 + dx : w.W - 4 - dx - B_SIZE[type], cy = hq.cy + 1 + dy;
                if (w.build(team, type, cx, cy) == null) return true;
            }
            return false;
        }
    }
}
