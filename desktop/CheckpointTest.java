package com.steeloutpost.core;

import java.io.IOException;
import java.util.Arrays;

/** Compare the future of a busy restored battle to the uninterrupted one. */
public final class CheckpointTest {
    public static void main(String[] args) throws Exception {
        Setup setup=Setup.duel(918,2);
        setup.hard=3;
        for(int i=1;i<8;i++) if (i!=3) setup.kind[i]=Setup.PC;
        World original=Level.battle(setup);
        for(int tick=0;tick<4200;tick++) original.step();
        byte[] save=Checkpoint.save(original,0,original.snapshot());
        World copy=Checkpoint.load(save,3);
        for(int i=0;i<500;i++) {
            original.step(); copy.step();
            if(!Arrays.equals(original.snapshot(),copy.snapshot())) throw new AssertionError("Diverged at "+i);
        }
        try {
            Checkpoint.load(Arrays.copyOf(save,save.length-1),3);
            throw new AssertionError("Accepted truncated state");
        } catch(IOException expected) {}
        System.out.println("PASS 500 identical future ticks, "+save.length+" checkpoint bytes");
    }
}
