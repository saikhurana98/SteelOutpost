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
    public String room() { return null; }
    public String address() { return myIp(); }
    public void editAddress() {}
    public static final boolean ROOMS = false;
    public static boolean available() { return true; }
    public static final int TCP = 47811, UDP = 47812; static final int MAX = 200000, MAGIC = 0x53544F35;
    static final byte[] ASK = "STEELOUTPOST?5".getBytes(), ANS = "STEELOUTPOST!5".getBytes();
    public static final int OFF = 0, WAITING = 1, CONNECTING = 2, ON = 3, FAILED = 4, LOST = 5;

    /** one connected phone */
    public static class Peer {
        public final ConcurrentLinkedQueue<byte[]> in = new ConcurrentLinkedQueue<byte[]>();
        final LinkedBlockingQueue<byte[]> out = new LinkedBlockingQueue<byte[]>();
        public volatile int state = CONNECTING; public volatile long heard; volatile boolean closed; volatile Socket sock; public int slot = -1; public boolean named;
        void run(final Socket s) {
            sock = s;
            try {
                s.setTcpNoDelay(true); heard = System.currentTimeMillis();
                final DataOutputStream o = new DataOutputStream(new BufferedOutputStream(s.getOutputStream(), 16384));
                DataInputStream i = new DataInputStream(new BufferedInputStream(s.getInputStream(), 16384));
                s.setSoTimeout(5000); o.writeInt(MAGIC); o.flush();
                if (i.readInt() != MAGIC) throw new IOException("different game or version");
                s.setSoTimeout(20000); state = ON;
                thread("send", new Runnable() { public void run() {
                    try { while (!closed) { byte[] b = out.poll(1, TimeUnit.SECONDS); if (b == null) b = new byte[]{'P'}; if (b.length == 0) { o.flush(); break; } o.writeInt(b.length); o.write(b); if (out.isEmpty()) o.flush(); } }
                    catch (Exception e) { /* the reader reports the loss */ }
                    shut(s);
                } });
                while (!closed) {
                    int n = i.readInt(); if (n < 1 || n > MAX) throw new IOException("bad size");
                    byte[] b = new byte[n]; i.readFully(b); heard = System.currentTimeMillis();
                    if (b[0] != 'P' && (in.size() < 200 || b[0] != 'W' && in.size() < 600)) in.add(b);
                }
            } catch (IOException e) { /* fall through */ }
            shut(s); if (!closed) state = state == ON ? LOST : FAILED;
        }
        public void send(byte[] b) { if (state == ON && (out.size() < 12 || b[0] != 'W' && out.size() < 400)) out.add(b); }
        /** say goodbye, then close */
        public void quit(boolean bye) { if (state == ON) { if (bye) out.add(new byte[]{'Q'}); out.add(new byte[0]); } else { closed = true; shut(sock); } state = OFF; }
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
                    final Peer p = new Peer(); p.sock = s; arrivals.add(p); thread("peer", new Runnable() { public void run() { p.run(s); } });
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
        thread("join", new Runnable() { public void run() {
            Socket s = new Socket(); p.sock = s;
            try { s.connect(new InetSocketAddress(ip, TCP), 5000); } catch (Exception e) { shut(s); if (!p.closed) p.state = FAILED; return; }
            p.run(s);
        } });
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
