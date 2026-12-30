package runo.core;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.nbt.CompoundTag;

/**
 * Where a work asks for nothing and gives nothing, as in creative. The way back has to know it, place by place and whatever the mode is by then: what was
 * given for nothing gives nothing when it goes, and only what was taken without giving comes back without being asked for.
 *
 * @param all  everywhere: a work in creative
 * @param took places where something was broken, and nothing came out of it
 * @param put  places where something was put, and nobody paid for it
 */
public record Gratis(boolean all, LongOpenHashSet took, LongOpenHashSet put) {
    public static final Gratis NONE = new Gratis(false, new LongOpenHashSet(), new LongOpenHashSet()), ALL = new Gratis(true, NONE.took, NONE.put);

    Gratis() {
        this(false, new LongOpenHashSet(), new LongOpenHashSet());
    }

    /** Whether breaking what is there asks for no tool, and gives nothing. */
    boolean cuts(long p) {
        return all || took.contains(p);
    }

    /** Whether what goes there is asked of nobody. */
    boolean puts(long p) {
        return all || put.contains(p);
    }

    /** What was done there last is what counts. */
    static void mark(LongOpenHashSet in, long p, boolean free) {
        if (free) in.add(p);
        else in.remove(p);
    }

    /** The same, for whoever takes it all back: what was put is what will be broken, and the other way round. */
    Gratis back() {
        return new Gratis(false, put, took);
    }

    CompoundTag save() {
        var t = new CompoundTag();
        t.putLongArray("took", took.toLongArray());
        t.putLongArray("put", put.toLongArray());
        return t;
    }

    static Gratis load(CompoundTag t) {
        return new Gratis(false, new LongOpenHashSet(t.getLongArray("took")), new LongOpenHashSet(t.getLongArray("put")));
    }
}
