package com.steeloutpost.core;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

/** Direct Wi-Fi transport. Android augments it with a parallel room connection. */
public class Net {
    public interface Factory { Net create(); }
    public static Factory factory = Net::new;
    static Net create() { return factory.create(); }
    static boolean lan() { return true; }
    public void playing(boolean value) { live = value; if (!value) deputy=null; }
    volatile boolean live;
    volatile byte[] promotion;
    volatile boolean demoted;
    int hostSeat;
    boolean canMigrate(List<Peer> peers) {
        for (Peer p : peers) if (p.named && p.slot < World.N && p.capable && p.state == ON) return true;
        return false;
    }
    private final UUID owner = UUID.randomUUID();
    volatile Peer deputy;

    // Offline Wi-Fi has no relay to elect a player. Give one player a save
    // and the other devices only that player's private IPv4 address.
    void checkpoint(List<Peer> peers, byte[] bytes) throws IOException {
        if (deputy != null && deputy.state == RECONNECTING) return;
        Peer next = null;
        for (Peer p : peers) if (p.named && p.slot < World.N && p.capable && p.state == ON) { next = p; break; }
        if (next == null || next.sock == null) return;
        byte[] ip = next.sock.getInetAddress().getAddress();
        if (ip.length != 4) return;
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        DataOutputStream o = new DataOutputStream(buf);
        o.writeByte('B'); o.writeByte(next.slot);
        reserveSeat(o,owner,bytes[2]);
        for (Peer p : peers) if (p != next && p.named && p.ticket != null) {
            if (!p.capable) continue;
            reserveSeat(o,p.standby,p.slot);
            byte[] redirect = java.nio.ByteBuffer.allocate(21).put((byte)'D').put(ip)
                .putLong(p.standby.getMostSignificantBits()).putLong(p.standby.getLeastSignificantBits()).array();
            p.send(redirect);
        }
        o.writeByte(-1); o.write(bytes);
        next.send(buf.toByteArray());
        deputy = next;
    }
    private static void reserveSeat(DataOutputStream out,UUID ticket,int slot) throws IOException {
        out.writeByte(slot); out.writeLong(ticket.getMostSignificantBits()); out.writeLong(ticket.getLeastSignificantBits());
    }
    private void takeOver(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        in.readByte();
        int seat = World.chk(in.readByte(),0,World.N-1);
        List<Peer> roster = new ArrayList<>();
        for (int slot; (slot=in.readByte()) != -1;) {
            if (roster.size() >= 15) throw new IOException("too many peers");
            Peer p = new Peer();
            p.slot=World.chk(slot,0,World.N); p.named=true;
            p.ticket=new UUID(in.readLong(),in.readLong());
            p.state=RECONNECTING; p.until=System.nanoTime()+60_000_000_000L;
            roster.add(p);
        }
        byte[] save = new byte[in.available()]; in.readFully(save);
        World restored=Checkpoint.load(save,seat);
        for (Peer p : roster) {
            p.setup=Game.setupMsg('S',restored.setup,p.slot);
            reserved.put(p.ticket,p); arrivals.add(p);
            long end=p.until;
            thread("lease", () -> expire(p,end));
        }
        link=null; hostSeat=seat; live=true; promotion=save;
        host(restored.setup.name[seat]);
    }
    boolean fallback(String token,long until) { return false; }
    void stopHost() {
        shut(server);
        if (udp != null) udp.close();
    }
    public int ping() { return link!=null && link.state==RECONNECTING ? -4 : -3; }
    public void snapshot(List<Peer> peers, byte[] world) {
        for (Peer peer : peers) if (peer.named) peer.send(world);
    }
    public String room() { return null; }
    public String address() { return myIp(); }
    public void editAddress() {}
    public static final boolean ROOMS = false;
    public static boolean available() { return true; }
    public static final int TCP = 47811, UDP = 47812; static final int MAX = 200000, MAGIC = 0x53544F35;
    static final byte[] ASK = "STEELOUTPOST?5".getBytes(), ANS = "STEELOUTPOST!5".getBytes();
    public static final int OFF = 0, WAITING = 1, CONNECTING = 2, ON = 3, FAILED = 4, LOST = 5, RECONNECTING = 6;

    /** one connected phone */
    public static class Peer {
        public final ConcurrentLinkedQueue<byte[]> in = new ConcurrentLinkedQueue<byte[]>();
        private volatile LinkedBlockingQueue<byte[]> out = new LinkedBlockingQueue<>();
        public volatile int state = CONNECTING; public volatile long heard; volatile boolean closed; volatile Socket sock; public int slot = -1; public boolean named;
        private volatile UUID ticket;
        private volatile long until;
        volatile byte[] setup;
        volatile boolean capable;
        volatile byte[] backup;
        final UUID standby = UUID.randomUUID();
        void abandon() { closed = true; state = OFF; shut(sock); }
        private volatile boolean quitting;

        void run(Socket s, DataInputStream input, DataOutputStream output, boolean host) {
            final LinkedBlockingQueue<byte[]> pending = new LinkedBlockingQueue<>();
            out = pending;
            sock = s;
            heard = System.currentTimeMillis();
            until = 0;
            state = ON;
            if (host && setup != null) send(setup);
            if (!host) { backup = null; send(new byte[]{'F'}); }
            thread("send", () -> {
                try {
                    while (!closed && sock == s) {
                        byte[] b = pending.poll(1, TimeUnit.SECONDS);
                        if (b == null) b = new byte[]{'P'};
                        if (b.length == 0) { output.flush(); break; }
                        output.writeInt(b.length);
                        output.write(b);
                        if (pending.isEmpty()) output.flush();
                    }
                } catch (Exception ignored) { /* reader reports loss */ }
                shut(s);
            });
            try {
                s.setSoTimeout(10000);
                while (!closed && sock == s) {
                    int n = input.readInt();
                    if (n < 1 || n > MAX) throw new IOException("bad size");
                    byte[] b = new byte[n];
                    input.readFully(b);
                    heard = System.currentTimeMillis();
                    if (b[0] == 'Q') quitting = true;
                    if (host && b[0]=='F') capable=true;
                    else if (!host && (b[0]=='B' || b[0]=='D' || b[0]=='J')) backup=b;
                    else if (!host && b[0] == 'R' && n == 17) {
                        DataInputStream id = new DataInputStream(new ByteArrayInputStream(b, 1, 16));
                        ticket = new UUID(id.readLong(), id.readLong());
                    } else if (b[0] != 'P' && (in.size() < 200 || b[0] != 'W' && in.size() < 600)) in.add(b);
                }
            } catch (IOException ignored) { /* reconnect below */ }
            shut(s);
            if (closed || quitting) return;
            state = ticket == null ? LOST : RECONNECTING;
            until = System.nanoTime() + 60_000_000_000L;
            pending.clear();
        }
        public void send(byte[] b) {
            if (b[0] == 'L' || b[0] == 'S') setup = b;
            if (state == ON && (out.size() < 12 || b[0] != 'W' && out.size() < 400)) out.add(b);
        }
        public void quit(boolean bye) {
            quitting = true;
            if (state == ON) {
                if (bye) out.add(new byte[]{'Q'});
                out.add(new byte[0]);
            } else { closed = true; shut(sock); }
            state = OFF;
        }
    }

    // The original MAGIC handshake remains valid for older Wi-Fi clients.
    // Only a peer holding the private UUID can reattach to a reserved seat.
    private static final int RESUME = 0x53545235;
    private final Map<UUID,Peer> reserved = new ConcurrentHashMap<>();

    private void accept(Socket s) {
        try {
            s.setTcpNoDelay(true);
            s.setSoTimeout(5000);
            DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
            DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
            out.writeInt(MAGIC); out.flush();
            int mode = in.readInt();
            Peer p;
            if (mode == RESUME) {
                p = reserved.remove(new UUID(in.readLong(), in.readLong()));
                if (p == null || p.quitting || System.nanoTime() >= p.until) {
                    if (p != null && !p.quitting) p.state = LOST;
                    return;
                }
                try { out.writeInt(RESUME); out.flush(); }
                catch (IOException e) { reserved.put(p.ticket, p); throw e; }
            } else if (mode == MAGIC && !closed) {
                p = new Peer();
                p.ticket = UUID.randomUUID();
                out.writeInt(17); out.writeByte('R');
                out.writeLong(p.ticket.getMostSignificantBits());
                out.writeLong(p.ticket.getLeastSignificantBits());
                out.flush();
                arrivals.add(p);
            } else return;
            p.run(s, in, out, true);
            if (p.state != RECONNECTING || closed) return;
            reserved.put(p.ticket, p);
            if (p==deputy && live) {
                Peer previous=new Peer();
                previous.ticket=owner; previous.named=true; previous.until=p.until;
                connect(s.getInetAddress().getHostAddress(),previous,p);
            }
            expire(p,p.until);
        } catch (IOException ignored) { /* invalid handshake */ }
        finally { shut(s); }
    }
    private void expire(Peer p,long end) {
        while (!closed && !p.quitting && p.until == end && System.nanoTime() < end) {
            try { Thread.sleep(250); } catch (InterruptedException e) { break; }
        }
        if (p.until == end && reserved.remove(p.ticket, p) && !p.quitting) p.state = LOST;
    }

    public volatile int state = OFF; volatile boolean closed; public volatile Peer link;
    public final ConcurrentLinkedQueue<Peer> arrivals = new ConcurrentLinkedQueue<Peer>();
    public final Map<String, String> found = new ConcurrentHashMap<String, String>();
    volatile ServerSocket server; volatile DatagramSocket udp;

    static void thread(String n, Runnable r) { Thread t = new Thread(r, n); t.setDaemon(true); t.start(); }
    static void shut(Closeable c) { if (c != null) try { c.close(); } catch (IOException e) { /* already closed */ } }

    public void host(final String name) {
        state = WAITING;
        thread("host", new Runnable() { public void run() {
            try {
                ServerSocket ss = new ServerSocket(); ss.setReuseAddress(true); ss.bind(new InetSocketAddress(TCP), 8); server = ss;
                if (closed) { shut(ss); return; }
                while (!closed) {
                    final Socket s = ss.accept();
                    thread("peer", () -> accept(s));
                }
            } catch (IOException e) { if (!closed) state = FAILED; }
        } });
        thread("answer", new Runnable() { public void run() {
            try {
                DatagramSocket d = new DatagramSocket(null); d.setReuseAddress(true); d.bind(new InetSocketAddress(UDP)); udp = d;
                if (closed) d.close();
                byte[] nm = name.getBytes("UTF-8"); byte[] rep = Arrays.copyOf(ANS, ANS.length + Math.min(nm.length, 40)); System.arraycopy(nm, 0, rep, ANS.length, rep.length - ANS.length);
                while (!closed) {
                    DatagramPacket p = new DatagramPacket(new byte[100], 100); d.receive(p);
                    if (starts(p, ASK) && (!live || p.getLength() > ASK.length)) d.send(new DatagramPacket(rep, rep.length, p.getAddress(), p.getPort()));
                }
            } catch (IOException e) { /* the other players can still type the address */ }
        } });
    }
    static boolean starts(DatagramPacket p, byte[] m) { if (p.getLength() < m.length) return false; for (int i = 0; i < m.length; i++) if (p.getData()[i] != m[i]) return false; return true; }

    public void search(final boolean watching) {
        thread("search", new Runnable() { public void run() {
            try {
                DatagramSocket d = new DatagramSocket(); udp = d; d.setBroadcast(true); d.setSoTimeout(700);
                Map<String,Long> seen = new HashMap<>();
                while (!closed && link == null) {
                    for (String ip : new ArrayList<>(seen.keySet())) if (System.currentTimeMillis()-seen.get(ip)>4500) { found.remove(ip); seen.remove(ip); }
                    byte[] query = watching ? Arrays.copyOf(ASK, ASK.length + 1) : ASK;
                    ArrayList<InetAddress> to = new ArrayList<InetAddress>(); to.add(InetAddress.getByName("255.255.255.255"));
                    for (InterfaceAddress a : addresses()) if (a.getBroadcast() != null) to.add(a.getBroadcast());
                    for (InetAddress a : to) try { d.send(new DatagramPacket(query, query.length, a, UDP)); } catch (IOException e) { /* try next */ }
                    long end = System.currentTimeMillis() + 1200;
                    while (System.currentTimeMillis() < end && !closed) try {
                        DatagramPacket p = new DatagramPacket(new byte[100], 100); d.receive(p);
                        if (starts(p, ANS) && seen.size() < 64) {
                            String ip = p.getAddress().getHostAddress();
                            seen.put(ip, System.currentTimeMillis());
                            found.put(ip, new String(p.getData(), ANS.length, p.getLength() - ANS.length, "UTF-8"));
                        }
                    } catch (SocketTimeoutException e) { /* ask again */ }
                }
                d.close();
            } catch (IOException e) { /* typing the address still works */ }
        } });
    }
    public void join(final String ip) {
        final Peer p = new Peer(); link = p;
        connect(ip,p,null);
    }
    private void connect(String ip,Peer p,Peer formerDeputy) {
        thread("join", () -> {
            String target = ip;
            while (!closed && !p.quitting) {
                if (formerDeputy!=null && link!=p) {
                    if (!live || formerDeputy.state!=RECONNECTING || formerDeputy!=deputy ||
                        System.nanoTime()>=p.until) return;
                    if (p.until-System.nanoTime()>55_000_000_000L) {
                        try { Thread.sleep(250); } catch (InterruptedException e) { return; }
                        continue;
                    }
                }
                Socket s = new Socket();
                p.sock = s;
                try {
                    byte[] plan=p.backup;
                    if (plan!=null && p.until>System.nanoTime() && p.until-System.nanoTime()<56_000_000_000L) {
                        if (plan[0]=='B') { takeOver(plan); return; }
                        if (plan[0]=='D' && plan.length==21) {
                            InetAddress address=InetAddress.getByAddress(Arrays.copyOfRange(plan,1,5));
                            if (address.isSiteLocalAddress() || address.isLoopbackAddress()) {
                                target=address.getHostAddress();
                                DataInputStream id=new DataInputStream(new ByteArrayInputStream(plan,5,16));
                                p.ticket=new UUID(id.readLong(),id.readLong());
                            }
                        }
                        if (plan[0]=='J' && plan.length==37 && fallback(new String(plan,1,36,"US-ASCII"),p.until)) return;
                    }
                    s.connect(new InetSocketAddress(target, TCP), p.ticket==null?5000:1500);
                    s.setTcpNoDelay(true);
                    s.setSoTimeout(5000);
                    DataOutputStream out = new DataOutputStream(new BufferedOutputStream(s.getOutputStream()));
                    DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
                    out.writeInt(p.ticket == null ? MAGIC : RESUME);
                    if (p.ticket != null) {
                        out.writeLong(p.ticket.getMostSignificantBits());
                        out.writeLong(p.ticket.getLeastSignificantBits());
                    }
                    out.flush();
                    if (in.readInt() != MAGIC || (p.ticket != null && in.readInt() != RESUME)) throw new IOException();
                    if (formerDeputy!=null && link!=p) {
                        stopHost(); arrivals.clear(); link=p; demoted=true;
                    }
                    if (!closed && !p.quitting) p.run(s, in, out, false);
                } catch (IOException ignored) { /* retry below */ }
                finally { shut(s); }
                if (closed || p.quitting) return;
                if (p.ticket == null || System.nanoTime() >= p.until) {
                    p.state = p.state == CONNECTING ? FAILED : LOST;
                    break;
                }
                try { Thread.sleep(1000); } catch (InterruptedException e) { break; }
            }
        });
    }
    public void close() { closed = true; if (link != null) link.quit(true); shut(server); if (udp != null) udp.close(); }

    static List<InterfaceAddress> addresses() {
        ArrayList<InterfaceAddress> l = new ArrayList<InterfaceAddress>();
        try { for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces())) if (n.isUp() && !n.isLoopback())
            for (InterfaceAddress a : n.getInterfaceAddresses()) if (a.getAddress() instanceof Inet4Address) l.add(a);
        } catch (Exception e) { /* none */ }
        return l;
    }
    public static String myIp() {
        String best = null;
        for (InterfaceAddress a : addresses()) { String s = a.getAddress().getHostAddress(); if (a.getAddress().isLinkLocalAddress()) continue; if (best == null || s.startsWith("192.168.") || a.getAddress().isSiteLocalAddress() && !best.startsWith("192.168.")) best = s; }
        return best;
    }
}
