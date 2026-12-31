package com.steeloutpost.core;

import java.util.Arrays;

/** Fast deterministic tests. Always fail a broken check, even if -ea is missing. */
public final class CoreTest {
    private static void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
    }

    private static void latency() {
        check(Game.pingColour(99) == 0xFF83EB89, "99 ms is green");
        check(Game.pingColour(100) == 0xFFFFD34F, "100 ms starts yellow");
        check(Game.pingColour(500) == 0xFFFFD34F, "500 ms stays yellow");
        check(Game.pingColour(501) == 0xFFFF7474, "501 ms is red");
    }

    private static void lobby() {
        Setup s = Setup.duel(42, 0);
        check(s.humans(0) == 1 && s.humans(1) == 1 && !s.bossOk(), "duel starts balanced");
        s.kind[3] = Setup.OPEN;
        check(!s.bossOk(), "empty opposing team");
        s.kind[7] = Setup.PC;
        check(s.bossOk(), "only computers on team two");
        s.kind[3] = Setup.HUMAN;
        check(!s.bossOk(), "mixed team cannot use a boss");
        check(Setup.clean("  A\tB\r\n").equals("A B"), "remove controls");
        check(Setup.clean("1234567890123🚀").equals("1234567890123"), "avoid a split surrogate");
        check(Setup.clean("123456789012🚀").equals("123456789012🚀"), "keep a complete pair");
    }

    private static void patches() {
        SnapshotPatch receiver = new SnapshotPatch();
        byte[] base = {'W', 1, 2};
        byte[] copy = {0, 3, (byte) 130};
        check(receiver.receive(copy, true) == null, "no base");
        receiver.receive(base, false);
        byte[] result = receiver.receive(new byte[]{0, 3, (byte) 129, 0, 9}, true);
        check(Arrays.equals(result, new byte[]{'W', 1, 9}), "copy and literal");
        check(Arrays.equals(receiver.receive(copy, true), result), "chain patches");
        for (byte[] bad : new byte[][]{{0}, {0, 4, (byte) 131}, {0, 1, 0}, {0, 1, 0, 'X'}}) {
            receiver.receive(base, false);
            check(receiver.receive(bad, true) == null, "reject malformed patch");
            check(receiver.receive(copy, true) == null, "discard stale base");
        }
        for (byte reset : new byte[]{'L', 'S'}) {
            receiver.receive(base, false);
            receiver.receive(new byte[]{reset}, false);
            check(receiver.receive(copy, true) == null, "discard base on scene change");
        }
    }

    public static void main(String[] args) {
        latency();
        lobby();
        patches();
        System.out.println("Core passed: latency, team rules, names and snapshot patches");
    }
}
