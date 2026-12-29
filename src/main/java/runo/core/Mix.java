package runo.core;

import java.util.Collections;
import java.util.List;

import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What is painted, sown or paved with: a few kinds of block, each with so many parts of the whole. A kind with more parts is in the list as many times,
 * one after the other, so whatever takes one of the list at random, or in its order, needs to know nothing about it.
 */
public final class Mix {
    public static final int KINDS = 6, PARTS = 9, MOST = KINDS * PARTS;

    private Mix() {}

    /** Each of them once, in the order they were picked. */
    public static List<BlockState> kinds(List<BlockState> mix) {
        return mix.stream().distinct().toList();
    }

    public static int parts(List<BlockState> mix, BlockState of) {
        return Collections.frequency(mix, of);
    }

    /** Gives a kind that is there so many parts. */
    public static void parts(List<BlockState> mix, BlockState of, int want) {
        int at = mix.indexOf(of);
        if (at < 0) return;
        mix.removeIf(of::equals);
        mix.addAll(at, Collections.nCopies(Mth.clamp(want, 1, PARTS), of));
    }

    /** Takes it out, or puts it in, with one part; when there is no room the first one leaves. True when it is in now. */
    public static boolean pick(List<BlockState> mix, BlockState of) {
        if (mix.removeIf(of::equals)) return false;
        var kinds = kinds(mix);
        if (kinds.size() >= KINDS) mix.removeIf(kinds.get(0)::equals);
        mix.add(of);
        return true;
    }
}
