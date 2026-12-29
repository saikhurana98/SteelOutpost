package com.steeloutpost.core;

import com.google.protobuf.ByteString;
import com.neovisionaries.ws.client.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import outpost.Relay.Frame;
import outpost.Relay.Frame.Kind;
import outpost.Relay.Match;

/** Native Android hosts share one game loop between direct and relayed peers. */
public final class RoomNet extends Net {
    private final Map<Integer,Remote> peers = new ConcurrentHashMap<>();
    private final String origin;
    private volatile WebSocket socket;
    private volatile int latency = -3, sequence;
    private volatile long probe;
    private volatile String code;
    private volatile String address;
    private boolean browsing, spectators;

    public RoomNet() { this("https://steeloutpost.makesomething.in"); }
    public RoomNet(String origin) { this.origin = origin; }
    @Override public int ping() { return latency; }
    @Override public String room() { return code; }
    @Override public String address() { return address; }

    private final class Remote extends Peer {
        final int id;
        Remote(int id) { this.id = id; }
        @Override public void send(byte[] data) {
            if (state == ON) emit(Frame.newBuilder().setKind(Kind.DATA).setPeer(id)
                .setPayload(ByteString.copyFrom(data)));
        }
        @Override public void quit(boolean bye) {
            if (state == ON) {
                if (bye) send(new byte[]{'Q'});
                emit(Frame.newBuilder().setKind(Kind.DROP).setPeer(id));
            }
            state = OFF;
            peers.remove(id);
        }
    }

    @Override public void host(String name) {
        super.host(name);
        address = myIp();
        open(Frame.newBuilder().setKind(Kind.CREATE).setName(name).setAddress(address == null ? "" : address));
    }
    @Override public void join(String target) {
        if (target.contains(".")) { super.join(target); return; }
        link = new Remote(0);
        peers.put(0, (Remote)link);
        open(Frame.newBuilder().setKind(Kind.JOIN).setRoom(target));
    }
    @Override public void search(boolean watching) {
        super.search(watching);
        browsing = true;
        spectators = watching;
        open(Frame.newBuilder().setKind(Kind.BROWSE));
    }
    @Override public void playing(boolean value) {
        super.playing(value);
        if (code != null) emit(Frame.newBuilder().setKind(value ? Kind.STARTED : Kind.WAITING));
    }
    private void emit(Frame.Builder msg) {
        WebSocket ws = socket;
        if (ws != null && ws.isOpen()) ws.sendBinary(msg.build().toByteArray());
    }
    private void open(final Frame.Builder hello) {
        latency = -1;
        thread("rooms", () -> {
            try {
                WebSocket ws = new WebSocketFactory().createSocket(origin.replaceFirst("^http","ws")+"/ws",7000)
                    .addHeader("Origin",origin).addListener(new WebSocketAdapter() {
                        @Override public void onBinaryMessage(WebSocket ws, byte[] data) throws Exception {
                            if (!closed) receive(Frame.parseFrom(data));
                        }
                        @Override public void onDisconnected(WebSocket ws, WebSocketFrame a, WebSocketFrame b, boolean remote) {
                            disconnected();
                        }
                    });
                socket = ws;
                if (closed) return;
                ws.connect();
                if (closed) { ws.disconnect(); return; }
                if (!browsing) emit(hello);
                while (!closed && ws.isOpen()) {
                    if (browsing) emit(hello);
                    else {
                        if (probe != 0) latency = -1;
                        probe = System.nanoTime();
                        emit(Frame.newBuilder().setKind(Kind.PING).setSequence(++sequence));
                    }
                    Thread.sleep(2000);
                }
            } catch (Exception e) { disconnected(); }
        });
    }
    private void disconnected() {
        code = null;
        latency = -2;
        for (Remote p : peers.values()) p.state = p.state == ON ? LOST : FAILED;
        for (String k : found.keySet()) if (k.contains("@")) found.remove(k);
    }
    private void receive(Frame frame) {
        int id = frame.getPeer();
        Remote p = peers.get(id);
        switch (frame.getKind()) {
            case CREATED:
                code = frame.getRoom();
                playing(live);
                break;
            case PONG:
                if (frame.getSequence() == sequence) {
                    latency = Math.round((System.nanoTime()-probe)/1000000f);
                    probe = 0;
                }
                break;
            case LISTING:
                Set<String> seen = new HashSet<>();
                for (Match m : frame.getMatchesList()) if (spectators || !m.getPlaying()) {
                    String key = m.getCode()+"@"+m.getAddress();
                    seen.add(key);
                    found.put(key, m.getName()+(m.getPlaying() ? " · Live" : " · Lobby"));
                }
                for (String k : found.keySet()) if (k.contains("@") && !seen.contains(k)) found.remove(k);
                break;
            case CONNECTED:
                if (p == null && link == null) {
                    p = new Remote(id);
                    peers.put(id,p);
                    arrivals.add(p);
                }
                if (p != null) { p.heard = System.currentTimeMillis(); p.state = ON; }
                break;
            case DATA:
                if (p != null && p.state == ON && p.in.size() < 200 && frame.getPayload().size() <= MAX) {
                    p.heard = System.currentTimeMillis();
                    p.in.add(frame.getPayload().toByteArray());
                }
                break;
            case LEFT:
                if (p != null) { peers.remove(id); p.state = LOST; }
                break;
            default: break;
        }
    }
    @Override public void close() {
        super.close();
        WebSocket ws = socket;
        if (ws != null) ws.disconnect();
    }
}
