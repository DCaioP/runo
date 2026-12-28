package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunk;
import org.jetbrains.annotations.Nullable;

/** The world as it would be with a draft already done. Never loads a chunk. */
public final class View {
    public final Level level;
    @Nullable private final BlockMap over;
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    @Nullable private LevelChunk last;

    public View(Level level, @Nullable BlockMap over) {
        this.level = level;
        this.over = over;
    }

    /** The drawing itself, without the world under it. */
    @Nullable
    public BlockMap over() {
        return over;
    }

    @Nullable
    private LevelChunk chunk(int x, int z) {
        int cx = x >> 4, cz = z >> 4;
        if (last == null || last.getPos().x != cx || last.getPos().z != cz)
            last = level.getChunk(cx, cz, ChunkStatus.FULL, false) instanceof LevelChunk c ? c : null;
        return last;
    }

    public boolean loaded(int x, int z) {
        return chunk(x, z) != null;
    }

    public BlockState get(int x, int y, int z) {
        if (over != null) {
            var s = over.get(BlockPos.asLong(x, y, z));
            if (s != null) return s;
        }
        return real(x, y, z);
    }

    /** What is really there now, ignoring the draft. */
    public BlockState real(int x, int y, int z) {
        if (level.isOutsideBuildHeight(y)) return BlockMap.AIR;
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
