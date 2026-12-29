package com.steeloutpost.core;

/** Ordered relay updates. Decode before queue limits so skipping a render
 * never invalidates the next patch. A complete W resets the base. */
final class SnapshotPatch {
    private byte[] base;

    byte[] receive(byte[] bytes, boolean patch) {
        if (!patch) {
            if (bytes.length > 0 && bytes[0] == 'W') base = bytes;
            else if (bytes.length > 0 && (bytes[0] == 'S' || bytes[0] == 'L')) base = null;
            return bytes;
        }
        byte[] old = base;
        base = null;
        if (old == null || bytes.length < 3) return null;
        byte[] world = new byte[((bytes[0] & 255) << 8) | (bytes[1] & 255)];
        int pos = 0;
        for (int i = 2; i < bytes.length;) {
            int token = bytes[i++] & 255, count = (token & 127) + 1;
            boolean copy = token >= 128;
            byte[] source = copy ? old : bytes;
            int offset = copy ? pos : i;
            if (pos + count > world.length || offset + count > source.length) return null;
            System.arraycopy(source, offset, world, pos, count);
            if (!copy) i += count;
            pos += count;
        }
        if (pos != world.length || pos == 0 || world[0] != 'W') return null;
        base = world;
        return world;
    }
}
