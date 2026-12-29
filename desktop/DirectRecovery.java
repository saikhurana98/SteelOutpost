import com.steeloutpost.core.*;
import java.lang.reflect.Field;
import java.net.*;

/** No relay process, room code or internet connection. */
public final class DirectRecovery {
    static Object field(Object o,String name) throws Exception {
        Field f=o.getClass().getDeclaredField(name);
        f.setAccessible(true); return f.get(o);
    }
    static Net net(Game game) throws Exception { return (Net)field(game,"net"); }
    static void step(Game... games) throws Exception {
        for(Game g:games) g.update(1f/30);
        Thread.sleep(12);
    }
    static void join(Game game,boolean watching) throws Exception {
        Shot.press(game,2); Shot.press(game,18); Shot.press(game,watching?16:7);
        for(char d:"127.0.0.1".toCharArray()) Shot.press(game,d=='.'?510:500+d-'0');
        Shot.press(game,9);
    }
    public static void main(String[] args) throws Exception {
        Game host=new Game(new Shot.P("Host")), player=new Game(new Shot.P("Player")),
            viewer=new Game(new Shot.P("Viewer"));
        try {
            Shot.press(host,2); Shot.press(host,6);
            Net original=net(host);
            for(int i=0;i<100 && field(original,"server")==null;i++) step(host);
            join(player,false);
            for(int i=0;i<200 && player.screen!=Game.LOBBY;i++) step(host,player);
            assert player.screen==Game.LOBBY;
            Shot.press(host,12); join(viewer,true);
            for(int i=0;i<300 && (viewer.w==null || viewer.w.tick<60);i++) step(host,player,viewer);
            int tick=viewer.w.tick,seat=player.me;
            assert tick>20 && seat!=0;
            long start=System.currentTimeMillis();
            ((ServerSocket)field(original,"server")).close();
            ((DatagramSocket)field(original,"udp")).close();
            ((Socket)field(net(player).link,"sock")).close();
            ((Socket)field(net(viewer).link,"sock")).close();
            for(int i=0;i<1200;i++) {
                step(host,player,viewer);
                if(original.link!=null && net(player).link==null && viewer.w.tick>tick+20 &&
                    Math.abs(viewer.w.tick-host.w.tick)<10) break;
            }
            assert net(player).link==null && player.me==seat : "no direct takeover";
            assert original.link!=null && host.me==0 : "former host did not rejoin";
            assert viewer.w.tick>tick+20 && Math.abs(viewer.w.tick-host.w.tick)<10 : "viewer stalled";
            Shot.press(host,31); Shot.press(host,300);
            for(int i=0;i<35;i++) step(host,player,viewer);
            assert player.w.queued[0][0]==1 : "original host cannot issue orders";
            System.out.println("PASS direct TCP takeover, viewer, former host seat and orders in "+
                (System.currentTimeMillis()-start)+" ms");
        } finally {
            for(Game game:new Game[]{viewer,player,host}) if(net(game)!=null) net(game).close();
        }
    }
}
