package com.steeloutpost.core;

import java.util.*;
import org.teavm.jso.JSBody;

/** One browser socket per game. The relay multiplexes peers by connection ID. */
public class Net {
    public static final boolean ROOMS = true;
    public static final int OFF=0, WAITING=1, CONNECTING=2, ON=3, FAILED=4, LOST=5;
    static Net create() { return new Net(); }
    static Net current;
    byte[] promotion;
    boolean demoted;
    int hostSeat;
    @JSBody(script="return !!globalThis.rooms.migration;")
    private static native boolean supported();
    boolean canMigrate(List<Peer> peers) { return supported(); }
    @JSBody(params={"bytes"}, script="globalThis.rooms.checkpoint(bytes);")
    private static native void save(byte[] bytes);
    void checkpoint(List<Peer> peers, byte[] bytes) { save(bytes); }
    int state = OFF;
    Object server;
    Peer link;
    final ArrayDeque<Peer> arrivals = new ArrayDeque<>();
    final Map<String,String> found = new HashMap<>();
    final Map<Integer,Peer> peers = new HashMap<>();

    public static class Peer {
        final ArrayDeque<byte[]> in = new ArrayDeque<>();
        int state = CONNECTING, slot = -1, id;
        long heard;
        boolean named;
        Peer(int id) { this.id = id; }
        public void send(byte[] data) { if (state == ON) write(id, data); }
        void abandon() { state = OFF; }
        public void quit(boolean bye) {
            if (bye) send(new byte[]{'Q'});
            if (state == ON) drop(id);
            state = OFF;
        }
    }

    @JSBody(params={"id","data"}, script="globalThis.rooms.send(id,data);")
    static native void write(int id, byte[] data);
    @JSBody(params={"id"}, script="globalThis.rooms.drop(id);")
    static native void drop(int id);
    @JSBody(params={"code"}, script="globalThis.rooms.connect(code);")
    static native void connect(String code);
    @JSBody(script="globalThis.rooms.close();")
    static native void disconnect();
    @JSBody(script="return globalThis.rooms.code;")
    private static native String js_room();
    public String room() { return js_room(); }
    @JSBody(script="return globalThis.rooms.address;")
    private static native String js_address();
    public String address() { return js_address(); }
    @JSBody(script="globalThis.rooms.editAddress();")
    private static native void js_editAddress();
    public void editAddress() { js_editAddress(); }
    @JSBody(script="return !!globalThis.rooms.url;")
    public static native boolean available();

    @JSBody(script="return globalThis.rooms.ping;")
    private static native int js_ping();
    public int ping() { return js_ping(); }

    @JSBody(params={"bytes"}, script="return globalThis.rooms.snapshot(bytes);")
    private static native boolean broadcast(byte[] bytes);
    public void snapshot(List<Peer> recipients, byte[] world) {
        if (!broadcast(world)) for (Peer peer : recipients) if (peer.named) peer.send(world);
    }
    private final SnapshotPatch snapshots = new SnapshotPatch();

    public void host(String name) {
        current = this;
        state = WAITING;
        if (available()) connect("");
    }
    @JSBody(script="return globalThis.rooms.lan;")
    public static native boolean lan();
    @JSBody(params={"value"}, script="globalThis.rooms.playing(value);")
    private static native void js_playing(boolean value);
    public void playing(boolean value) { js_playing(value); }
    @JSBody(params={"watching"}, script="globalThis.rooms.browse(watching);")
    static native void browse(boolean watching);
    public void search(boolean watching) { current = this; browse(watching); }
    public void join(String code) {
        current = this;
        link = new Peer(0);
        peers.put(0, link);
        connect(code);
    }
    public void close() {
        if (current == this) {
            current = null;
            disconnect();
        }
    }

    static void receive(int id, int event, byte[] data) {
        Net n = current;
        if (n == null) return;
        if (event == 0) { n.server = n; n.state = ON; return; }
        if (event == 4) {
            n.state = FAILED;
            n.server = null;
            for (Peer p : n.peers.values()) p.state = p.state == ON ? LOST : FAILED;
            return;
        }
        if (event == 6 || event == 7) {
            n.arrivals.clear(); n.peers.clear();
            n.link = null;
            if (event == 6) {
                n.state = ON; n.server = n;
                n.hostSeat = id; n.promotion = data;
            } else {
                n.server = null; n.demoted = true;
                n.link = new Peer(0); n.link.state = ON; n.link.named = true;
                n.peers.put(0,n.link);
            }
            return;
        }
        if (event == 8 && n.link == null && data.length == 1) {
            Peer assigned = new Peer(id);
            assigned.slot = data[0]; assigned.named = true; assigned.state = ON;
            n.peers.put(id,assigned); n.arrivals.add(assigned);
            return;
        }
        Peer p = n.peers.get(id);
        if (event == 1) {
            if (p == null) {
                if (n.link != null || n.peers.size() >= 24) { drop(id); return; }
                p = new Peer(id);
                n.peers.put(id,p);
                n.arrivals.add(p);
            }
            p.state = ON;
        }
        if (p == null) return;
        p.heard = System.currentTimeMillis();
        if ((event == 2 || event == 5) && p.state == ON) {
            if (n.link == p) data = n.snapshots.receive(data, event == 5);
            if (data != null && p.in.size() < 200) p.in.add(data);
        }
        if (event == 3) { n.peers.remove(id); p.state = LOST; }
    }
}
