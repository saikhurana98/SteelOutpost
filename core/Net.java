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
    public void playing(boolean value) { live = value; }
    volatile boolean live;
    public int ping() { return -3; }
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
        private volatile byte[] setup;
        private volatile boolean quitting;

        void run(Socket s, DataInputStream input, DataOutputStream output, boolean host) {
            final LinkedBlockingQueue<byte[]> pending = new LinkedBlockingQueue<>();
            out = pending;
            sock = s;
            heard = System.currentTimeMillis();
            until = 0;
            state = ON;
            if (host && setup != null) send(setup);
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
                    if (!host && b[0] == 'R' && n == 17) {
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
            long end = p.until;
            while (!closed && !p.quitting && p.until == end && System.nanoTime() < end) {
                try { Thread.sleep(250); } catch (InterruptedException e) { break; }
            }
            if (p.until == end && reserved.remove(p.ticket, p) && !p.quitting) p.state = LOST;
        } catch (IOException ignored) { /* invalid handshake */ }
        finally { shut(s); }
    }

    public volatile int state = OFF; volatile boolean closed; public Peer link;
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
        thread("join", () -> {
            while (!closed && !p.quitting) {
                Socket s = new Socket();
                p.sock = s;
                try {
                    s.connect(new InetSocketAddress(ip, TCP), 5000);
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
