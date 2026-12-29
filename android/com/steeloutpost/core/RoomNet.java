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
    private volatile boolean ended, hostAway, restoring;
    private volatile String ticket = "";
    private volatile boolean fanout, migration;
    private long fallbackUntil;
    private final Set<String> direct = new HashSet<>();

    @Override boolean canMigrate(List<Peer> recipients) {
        return (migration && !peers.isEmpty()) || super.canMigrate(recipients);
    }
    @Override void checkpoint(List<Peer> recipients, byte[] bytes) throws java.io.IOException {
        if (!migration || peers.isEmpty()) {
            super.checkpoint(recipients,bytes);
            return;
        }
        // A mixed match needs one election. Direct players keep using TCP
        // until loss, then use their own standby credential with the relay.
        deputy=null;
        Set<String> current = new HashSet<>();
        for (Peer peer:recipients) if (!(peer instanceof Remote) && peer.named && peer.capable && peer.setup!=null) {
            String token=peer.standby.toString();
            current.add(token);
            if (direct.add(token)) emit(Frame.newBuilder().setKind(Kind.STANDBY).setTicket(token)
                .setPayload(ByteString.copyFrom(peer.setup)));
            peer.send(("J"+token).getBytes("US-ASCII"));
        }
        for (String token:direct) if (!current.contains(token))
            emit(Frame.newBuilder().setKind(Kind.STANDBY).setTicket(token));
        direct.retainAll(current);
        emit(Frame.newBuilder().setKind(Kind.CHECKPOINT).setPayload(ByteString.copyFrom(bytes)));
    }
    @Override boolean fallback(String token,long until) {
        ticket=token; restoring=true; fallbackUntil=until;
        Remote remote=new Remote(0);
        remote.named=true; remote.state=ON;
        peers.put(0,remote); link=remote;
        open(Frame.newBuilder().setKind(Kind.RESUME));
        return true;
    }
    private final SnapshotPatch snapshots = new SnapshotPatch();

    @Override public void snapshot(List<Peer> recipients, byte[] world) {
        if (link != null) return;
        boolean relay = false;
        for (Peer peer : recipients) if (peer.named) {
            if (fanout && peer instanceof Remote) relay = true;
            else peer.send(world);
        }
        if (relay) emit(Frame.newBuilder().setKind(Kind.SNAPSHOT).setPayload(ByteString.copyFrom(world)));
    }

    public RoomNet() { this("https://steeloutpost.makesomething.in"); }
    public RoomNet(String origin) { this.origin = origin; }
    @Override public int ping() { return restoring || hostAway || (link != null && link.state == RECONNECTING) ? -4 : latency; }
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
        open(Frame.newBuilder().setKind(Kind.JOIN).setPatches(true).setRoom(target));
    }
    @Override public void search(boolean watching) {
        super.search(watching);
        browsing = true;
        spectators = watching;
        open(Frame.newBuilder().setKind(Kind.BROWSE));
    }
    @Override public void playing(boolean value) {
        super.playing(value);
        if (!value) direct.clear();
        if (code != null) emit(Frame.newBuilder().setKind(value ? Kind.STARTED : Kind.WAITING));
    }
    private void emit(Frame.Builder msg) {
        WebSocket ws = socket;
        if (restoring && msg.getKind()!=Kind.RESUME && msg.getKind()!=Kind.PING) return;
        if (ws != null && ws.isOpen()) ws.sendBinary(msg.build().toByteArray());
    }
    private void open(final Frame.Builder hello) {
        latency = -1;
        thread("rooms", () -> {
            long deadline = fallbackUntil;
            while (!closed && !ended) {
                WebSocket ws = null;
                try {
                    ws = new WebSocketFactory().createSocket(origin.replaceFirst("^http","ws")+"/ws",7000)
                        .addHeader("Origin",origin).addListener(new WebSocketAdapter() {
                            @Override public void onBinaryMessage(WebSocket source, byte[] data) throws Exception {
                                if (!closed && socket == source) receive(Frame.parseFrom(data));
                            }
                            @Override public void onCloseFrame(WebSocket source, WebSocketFrame frame) {
                                int status = frame.getCloseCode();
                                if (socket == source && (status == 1000 || status == 1003 || status == 1008)) ended = true;
                            }
                        });
                    socket = ws;
                    if (closed) return;
                    ws.connect();
                    if (closed) return;
                    if (restoring) emit(Frame.newBuilder().setKind(Kind.RESUME).setTicket(ticket));
                    else if (!browsing) emit(hello.setResumable(true).setMigration(true));
                    probe = 0;
                    int missed = 0;
                    while (!closed && !ended && ws.isOpen()) {
                        if (restoring && System.nanoTime() >= deadline) break;
                        if (!restoring) deadline = 0;
                        if (browsing) emit(hello);
                        else {
                            if (probe == 0) missed = 0;
                            else if (++missed >= 4) break;
                            probe = System.nanoTime();
                            emit(Frame.newBuilder().setKind(Kind.PING).setSequence(++sequence));
                        }
                        Thread.sleep(2000);
                    }
                } catch (Exception ignored) { /* Retry only an established session. */ }
                finally { if (ws != null) ws.disconnect(); }
                if (closed || ended || ticket.isEmpty()) break;
                if (deadline == 0 || !restoring) deadline = System.nanoTime() + 60_000_000_000L;
                if (System.nanoTime() >= deadline) break;
                restoring = true;
                try { Thread.sleep(1000); } catch (InterruptedException e) { break; }
            }
            if (!closed) disconnected();
        });
    }
    private void disconnected() {
        restoring = hostAway = false;
        code = null;
        latency = -2;
        for (Remote p : peers.values()) p.state = p.state == ON ? LOST : FAILED;
        for (String k : found.keySet()) if (k.contains("@")) found.remove(k);
    }
    private void receive(Frame frame) {
        int id = frame.getPeer();
        Remote p = peers.get(id);
        if (!frame.getTicket().isEmpty()) ticket = frame.getTicket();
        if (frame.getKind() == Kind.CREATED || frame.getKind() == Kind.RESUMED || frame.getKind()==Kind.PROMOTE) {
            fanout = frame.getFanout();
            migration = frame.getMigration();
        }
        switch (frame.getKind()) {
            case PROMOTE:
                hostAway=false; live=true;
                code=frame.getRoom();
                peers.clear(); arrivals.clear(); link=null;
                address=myIp();
                if (address!=null) emit(Frame.newBuilder().setKind(Kind.ADDRESS).setAddress(address));
                if(server==null || server.isClosed()) super.host("Player");
                hostSeat=id; promotion=frame.getPayload().toByteArray();
                break;
            case SEAT:
                if (link==null && frame.getPayload().size()==1) {
                    Remote assigned=new Remote(id);
                    assigned.named=true; assigned.slot=frame.getPayload().byteAt(0); assigned.state=ON;
                    peers.put(id,assigned); arrivals.add(assigned);
                }
                break;
            case DEMOTE:
                stopHost(); code=null; live=false;
                peers.clear(); arrivals.clear();
                Remote guest=new Remote(0); guest.named=true; guest.state=ON;
                peers.put(0,guest); link=guest; demoted=true;
                break;
            case RESUMED:
                restoring = hostAway = false;
                if (link == null) playing(live);
                break;
            case HOST_AWAY: hostAway = true; break;
            case HOST_BACK: hostAway = false; break;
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
            case PATCH:
            case DATA:
                if (p != null && p.state == ON && frame.getPayload().size() <= MAX) {
                    p.heard = System.currentTimeMillis();
                    byte[] bytes = frame.getPayload().toByteArray();
                    if (p == link) bytes = snapshots.receive(bytes, frame.getKind() == Kind.PATCH);
                    if (bytes != null && p.in.size() < 200) p.in.add(bytes);
                }
                break;
            case LEFT:
                if (p != null) { peers.remove(id); p.state = LOST; }
                break;
            default: break;
        }
    }
    @Override public void close() {
        if (!browsing) emit(Frame.newBuilder().setKind(Kind.LEAVE));
        super.close();
        WebSocket ws = socket;
        if (ws != null) ws.disconnect();
    }
}
