import com.steeloutpost.core.*;
import java.io.*;
import java.util.Arrays;

/** Produce repeatable traces from the busiest 30 seconds of eight AI armies. */
public class Traffic {
    public static void main(String[] args) throws Exception {
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(args[0])))) {
            for (int r = 0; r < 4; r++) {
                Setup setup = Setup.duel(1321+r, r%3);
                Arrays.fill(setup.kind, Setup.PC);
                setup.hard = 3;
                World world = Level.battle(setup);
                world.recordNet = true;
                byte[][] window = new byte[300][], best = null;
                int bytes = 0, peak = 0, count = 0;
                for (int frame = 0; world.winner < 0 && frame < 6000; frame++) {
                    for (int t = 0; t < 2; t++) { world.step(); world.events.clear(); }
                    int slot = frame%window.length;
                    if (window[slot] != null) bytes -= window[slot].length;
                    bytes += (window[slot] = world.snapshot()).length;
                    count = Math.max(count, world.units.size());
                    if (frame >= window.length-1 && bytes > peak) {
                        peak = bytes;
                        best = new byte[window.length][];
                        for (int i=0;i<best.length;i++) best[i]=window[(slot+1+i)%window.length];
                    }
                }
                System.out.println("Room "+r+" peak units "+count+" mean snapshot bytes "+peak/window.length);
                for (byte[] b : best) { out.writeInt(b.length); out.write(b); }
            }
        }
    }
}
