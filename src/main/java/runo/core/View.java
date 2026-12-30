package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** The world as it would be with a draft already done, and before it every work that was already ordered. Never loads a chunk. */
public final class View {
    public final Level level;
    @Nullable private final BlockMap over;
    /** What is still to be done under the drawing. */
    private final Layers under;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    @Nullable private LevelChunk last;
    /** Seen in a mirror: every place is the one across from it. */
    @Nullable private final Flip flip;
    @Nullable private BlockMap overThere;
    /** Places where the drawing does not count. */
    @Nullable private it.unimi.dsi.fastutil.longs.LongOpenHashSet less;
    /** Whether something under the drawing was raised with nothing in it. */
    private final boolean husks;
    /** What a place counts as that is left empty inside of what is raised: it is as solid as if it had been filled. */
    private static final BlockState FULL = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();

    public View(Level level, @Nullable BlockMap over) {
        this(level, over, Layers.NONE);
    }

    public View(Level level, @Nullable BlockMap over, Layers under) {
        this(level, over, under, null);
    }

    private View(Level level, @Nullable BlockMap over, Layers under, @Nullable Flip flip) {
        this.level = level;
        this.over = over;
        this.under = under;
        this.flip = flip;
        husks = under.isHollowed();
    }

    /** The same land, as a mirror shows it. */
    public View flipped(Flip f) {
        return new View(level, over, under, f);
    }

    /** The same land without the drawing. */
    public View bare() {
        return new View(level, null, under, flip);
    }

    /** The same land without that part of the drawing. */
    public View without(it.unimi.dsi.fastutil.longs.LongOpenHashSet part) {
        var v = new View(level, over, under, flip);
        v.less = part;
        return v;
    }

    /** Where in the world that place is. */
    public BlockPos there(BlockPos p) {
        return flip == null ? p : flip.at(p);
    }

    /** The drawing itself, without the world under it. */
    @Nullable
    public BlockMap over() {
        if (flip == null || over == null) return over;
        return overThere != null ? overThere : (overThere = flip.at(over));
    }

    @Nullable
    private LevelChunk chunk(int x, int z) {
        int cx = x >> 4, cz = z >> 4;
        if (last == null || last.getPos().x != cx || last.getPos().z != cz)
            last = level.getChunk(cx, cz, ChunkStatus.FULL, false) instanceof LevelChunk c ? c : null;
        return last;
    }

    public boolean loaded(int x, int z) {
        return (flip == null ? chunk(x, z) : chunk(flip.x(x), flip.z(z))) != null;
    }

    /** The land for whoever draws on it. What is hollow inside counts as if it were not: so a hill is a hill, and not the floor of a cave with a roof over it. */
    public BlockState get(int x, int y, int z) {
        if (over != null && (less == null || !less.contains(BlockPos.asLong(x, y, z)))) {
            var s = over.get(key(x, y, z));
            if (s == BlockMap.HOLLOW) return FULL;
            if (s != null) return flip == null ? s : flip.at(s);
        }
        return husks && under.isHollow(key(x, y, z)) ? FULL : real(x, y, z);
    }

    /** The same for the eyes: where nothing is going to be put, there is what there is. */
    public BlockState seen(int x, int y, int z) {
        var s = over == null ? null : over.get(key(x, y, z));
        return s == null || s == BlockMap.HOLLOW ? real(x, y, z) : flip == null ? s : flip.at(s);
    }

    /** Whether that place is left empty inside of something that is drawn, or that is still to be done. */
    public boolean isHollow(int x, int y, int z) {
        var s = over == null || !over.isHollowed() && !husks ? null : over.get(key(x, y, z));
        return s != null ? s == BlockMap.HOLLOW : husks && under.isHollow(key(x, y, z));
    }

    /** The same without the draft: whether a work before it leaves that place empty inside of something. */
    public boolean isHollowAhead(int x, int y, int z) {
        return husks && under.isHollow(key(x, y, z));
    }

    /** Whether there is any such place. */
    public boolean isHollowed() {
        return husks || over != null && over.isHollowed();
    }

    private long key(int x, int y, int z) {
        return flip == null ? BlockPos.asLong(x, y, z) : BlockPos.asLong(flip.x(x), y, flip.z(z));
    }

    /** What is there without the draft: what the works before it will leave, or else what is there now. */
    public BlockState real(int x, int y, int z) {
        if (!under.isEmpty()) {
            var s = under.get(key(x, y, z));
            if (s != null) return flip == null ? s : flip.at(s);
        }
        return now(x, y, z);
    }

    /** What is there at this very moment, whatever is about to be done with it. */
    public BlockState now(int x, int y, int z) {
        if (level.isOutsideBuildHeight(y)) return BlockMap.AIR;
        if (flip != null) {
            var c = chunk(flip.x(x), flip.z(z));
            return c == null ? BlockMap.AIR : flip.at(c.getBlockState(at.set(flip.x(x), y, flip.z(z))));
        }
        var c = chunk(x, z);
        return c == null ? BlockMap.AIR : c.getBlockState(at.set(x, y, z));
    }

    public BlockState get(BlockPos p) {
        return get(p.getX(), p.getY(), p.getZ());
    }

    public int minY() {
        return level.getMinBuildHeight();
    }

    public int maxY() {
        return level.getMaxBuildHeight() - 1;
    }
}
