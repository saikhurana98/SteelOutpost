package com.steeloutpost.core;

public class Level {
    public final String name, brief; public final int seed, style, units, builds, size, growth, maxArmy, maxBuild; public final float income, first, survive;
    Level(String name, String brief, int seed, int style, int units, int builds, float income, float first, int size, int growth, int maxArmy, int maxBuild, float survive) {
        this.name = name; this.brief = brief; this.seed = seed; this.style = style; this.units = units; this.builds = builds; this.income = income;
        this.first = first; this.size = size; this.growth = growth; this.maxArmy = maxArmy; this.maxBuild = maxBuild; this.survive = survive;
    }
    // bits: units worker1 rifle2 rocket4 medic8 tank16 sniper64 flamer128 artillery256 helicopter512 | buildings hq1 farm2 mill4 bank8 barracks16 factory32 tower64
    static final int B1 = 31, B2 = 95, B3 = 127;
    public static final Level[] ALL = {
        new Level("First Post", "Build your economy, hire riflemen and destroy the enemy base.", 11, 0, 3, B1, .5f, 240, 3, 1, 7, 4, 0),
        new Level("Watch Towers", "New: TOWER. Guard the three paths, then strike.", 12, 0, 3, B2, .6f, 210, 4, 1, 10, 6, 0),
        new Level("Hold the Line", "Protect your base for 7 minutes, or destroy theirs.", 13, 1, 3, B2, .85f, 100, 4, 1, 14, 8, 420),
        new Level("Rocket Team", "New: ROCKET. Strong against buildings and tanks.", 14, 1, 7, B2, .75f, 200, 5, 2, 14, 8, 0),
        new Level("Field Hospital", "New: MEDIC. Heals your army near the fight.", 15, 2, 15, B2, .85f, 190, 6, 2, 17, 8, 0),
        new Level("Heavy Armour", "New: FACTORY and TANK CREW.", 16, 0, 31, B3, .9f, 200, 6, 2, 20, 10, 0),
        new Level("Winter Siege", "New: SNIPER. Protect your base for 9 minutes.", 17, 2, 95, B3, 1.1f, 110, 6, 2, 24, 13, 540),
        new Level("Dust Storm", "New: FLAMER. The enemy attacks early.", 18, 1, 223, B3, 1.05f, 130, 5, 2, 24, 13, 0),
        new Level("Iron Wall", "New: ARTILLERY. Break the enemy towers from far away.", 19, 2, 479, B3, 1.05f, 220, 9, 3, 28, 17, 0),
        new Level("Final Assault", "New: HELICOPTER. Finish the war.", 20, 0, 991, B3, 1.2f, 190, 8, 3, 34, 19, 0),
    };
    public static final String[] HARD = {"EASY", "NORMAL", "HARD", "EXTREME"};
    /** any teams from 1 vs 1 to 3 vs 5, with PC players in any place */
    public static World battle(Setup su) {
        World w = new World(su, true); for (float[] m : w.res) { m[0] = 450; m[1] = 300; m[2] = 280; } int h = su.hard, n0 = su.count(0), n1 = su.count(1); boolean boss = su.boss && su.bossOk(); float more = n0 > n1 ? (float) n0 / n1 : 1;
        for (int t = 0; t < World.N; t++) if (su.kind[t] == Setup.PC) w.addBot(su.humans(World.side(t)) > 0 ? helper(w, t) : enemy(w, t, h, more, boss), true);
        for (int s = 0; s < 2; s++) if (w.brains[s] != null) plan(w.brains[s], su.humans(s) > 0 ? 2 : h, su.count(s));
        if (boss) { w.nextBoss = new float[]{285, 270, 240, 210}[h]; w.bossEvery = new float[]{270, 250, 230, 170}[h]; }
        return w;
    }
    static void plan(Brain b, int h, int n) {
        b.first = new float[]{230, 190, 170, 140}[h]; b.minWant = new float[]{6, 9, 11, 13}[h] * (.6f + .4f * Math.min(n, 4)); b.growth = new float[]{3, 5, 7, 9}[h]; b.careful = new float[]{.9f, 1.05f, 1.15f, 1.2f}[h];
        b.need = new float[]{.8f, 1.2f, 1.5f, 1.7f}[h]; b.pace = new float[]{2, 1.4f, 1, .6f}[h]; b.two = h > 1;
    }
    /** PC friend of a person */
    static World.Bot helper(World w, int t) { World.Bot b = new World.Bot(w, t); b.maxArmy = 76; b.maxBuild = 19; b.think = 1.1f; b.upgrades = true; b.workerCap = 24; b.workersPer = 3; return b; }
    static World.Bot enemy(World w, int t, int h, float more, boolean boss) {
        World.Bot b = new World.Bot(w, t); float m = (float) Math.sqrt(more / 2);
        w.incomeMul[t] = (more > 1 ? new float[]{.7f, .95f, 1.1f, 1.45f}[h] * m : new float[]{.55f, .8f, .95f, 1.25f}[h]) * (boss || more > 1 ? 1 : 1.08f);
        int n0 = w.team(0), n1 = w.team(1); if (n1 > n0) w.incomeMul[t] = (float) (w.incomeMul[t] * Math.pow((float) n0 / n1, new float[]{.5f, .75f, .6f, .35f}[h])); // many PCs: each a little poorer
        b.maxArmy = Math.min(n1 > 3 ? 56 : 78, new int[]{22, 45, 70, 78}[h]); b.maxBuild = new int[]{10, 14, 19, 22}[h]; b.think = new float[]{1.6f, 1.2f, 1, .6f}[h]; b.upgrades = h > 0; if (h > 1) { b.workerCap = 24; b.workersPer = 3; } return b;
    }
    /** extreme: the same level against a much richer, faster and bigger enemy */
    public World start(boolean extreme) {
        World w = new World(seed, style, true);
        w.unitMask[0] = w.unitMask[3] = units; w.buildMask[0] = w.buildMask[3] = builds; w.incomeMul[3] = extreme ? Math.min(1.06f, income * .6f + .42f) : income; w.survive = survive;
        World.Bot b = new World.Bot(w, 3); b.firstAttack = extreme ? Math.max(140, first * .9f) : first; b.size = extreme ? size + 2 : size; b.growth = extreme ? growth + 2 : growth; b.maxArmy = extreme ? Math.min(80, maxArmy * 5 / 2) : maxArmy; b.maxBuild = extreme ? Math.min(22, maxBuild + 5) : maxBuild; w.addBot(b, extreme);
        if (extreme) { plan(w.brains[1], 3, 1); w.brains[1].first = b.firstAttack; w.brains[1].minWant = b.size; w.brains[1].growth = 5; b.upgrades = true; b.think = .8f; b.workersPer = 3; b.workerCap = 22; if ((units & 16) != 0) { w.nextBoss = 480; w.bossEvery = 300; } }
        return w;
    }
}
