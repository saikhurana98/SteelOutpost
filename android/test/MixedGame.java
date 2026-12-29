import com.steeloutpost.core.*;
import java.lang.reflect.Field;

/** Use the Android transport with a real relay and a direct loopback spectator. */
public class MixedGame {
    static Net net(Game game) throws Exception {
        Field field = Game.class.getDeclaredField("net");
        field.setAccessible(true);
        return (Net)field.get(game);
    }
    static void step(Game... games) throws Exception {
        for (Game g : games) g.update(1f/30);
        Thread.sleep(12);
    }
    static void disconnect(Game game) throws Exception {
        Net n = net(game);
        if (n.link != null && n.link.getClass() == Net.Peer.class) {
            Field field = Net.Peer.class.getDeclaredField("sock");
            field.setAccessible(true);
            ((java.net.Socket)field.get(n.link)).close();
        } else {
            Field field = RoomNet.class.getDeclaredField("socket");
            field.setAccessible(true);
            ((com.neovisionaries.ws.client.WebSocket)field.get(n)).getSocket().close();
        }
    }
    public static void main(String[] args) throws Exception {
        Net.factory = () -> new RoomNet(args[0]);
        Game host = new Game(new Shot.P("Mixed host"));
        Game guest = new Game(new Shot.P("WAN guest"));
        Game watch = new Game(new Shot.P("LAN viewer"));
        try {
            Shot.press(host,2); Shot.press(host,6);
            Net n = net(host);
            for (int i=0; i<800 && n.room()==null; i++) step(host);
            assert n.room()!=null && n.room().matches("[0-9]{6}") : "missing room, ping "+n.ping();
            Shot.press(guest,2); Shot.press(guest,19); Shot.press(guest,7);
            for (char d : n.room().toCharArray()) Shot.press(guest,500+d-'0');
            Shot.press(guest,9);
            for (int i=0; i<800 && guest.screen!=Game.LOBBY; i++) step(host,guest);
            assert guest.screen==Game.LOBBY : "WAN guest "+guest.msg;
            assert n.ping()>=0;
            Shot.press(host,12);
            Shot.press(watch,2); Shot.press(watch,18); Shot.press(watch,16);
            for (char d : "127.0.0.1".toCharArray()) Shot.press(watch,d=='.'?510:500+d-'0');
            Shot.press(watch,9);
            for (int i=0; i<600 && (watch.w==null || guest.w==null || watch.w.tick<5 || guest.w.tick<5); i++) step(host,guest,watch);
            assert watch.screen==Game.PLAY && watch.w.tick>=5;
            assert guest.screen==Game.PLAY && guest.w.tick>=5;
            System.out.println("PASS Android host, in-app WAN player and direct LAN spectator, ping "+n.ping()+" ms");
            int seat = guest.me;
            String code = n.room();
            for (Game lost : new Game[]{guest,watch,host}) {
                disconnect(lost);
                int tick = guest.w.tick, live = watch.w.tick;
                boolean reconnecting = false;
                for (int i=0; i<1100; i++) {
                    step(host,guest,watch);
                    if (net(lost).ping() == -4) reconnecting = true;
                    if (reconnecting && net(lost).ping() != -4 && guest.w.tick > tick+15 && watch.w.tick > live+15) break;
                }
                assert reconnecting && net(lost).ping() != -4 : "no reconnection";
                assert guest.w.tick > tick+15 && watch.w.tick > live+15;
                assert guest.me == seat && code.equals(n.room());
                System.out.println("PASS resumed "+(lost==host?"host":lost==guest?"WAN player":"direct viewer"));
            }
            // Simulate the old device disappearing, without a deliberate LEAVE.
            Field closed = Net.class.getDeclaredField("closed");
            closed.setAccessible(true); closed.setBoolean(n,true);
            Field stop = Net.class.getDeclaredField("server");
            stop.setAccessible(true); ((java.net.ServerSocket)stop.get(n)).close();
            int tick = watch.w.tick;
            disconnect(host); disconnect(watch);
            long start = System.currentTimeMillis();
            for (int i=0;i<1400;i++) {
                step(guest,watch);
                if (code.equals(net(guest).room()) && watch.w.tick>tick+20) break;
            }
            assert code.equals(net(guest).room()) && guest.me==seat : "WAN player was not promoted";
            assert watch.w.tick>tick+20 : "direct spectator failed to follow migration";
            System.out.println("PASS mixed migration, same code and LAN viewer in "+(System.currentTimeMillis()-start)+" ms");
        } finally {
            for (Game g : new Game[]{watch,guest,host}) if (net(g)!=null) net(g).close();
        }
    }
}
