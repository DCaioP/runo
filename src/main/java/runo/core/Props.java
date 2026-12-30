package runo.core;

import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.function.Function;
import java.util.function.LongFunction;
import java.util.function.LongPredicate;

/** What each block of a drawing stands on or hangs from, before any of it is there: without that one, this one cannot be there either. */
public final class Props {
    private Props() {}

    /**
     * What has to go together with some blocks that are not to be put: whatever stood by them, and what stood by that. Something that would not have stood
     * there anyway is left as it was drawn.
     *
     * @param land  what there is without the drawing
     * @param drawn what the drawing has in a place, or null
     * @param firm  what does not go, whatever it stands on
     * @param out   those that go, and for each the block it goes with; the others are put in it
     */
    public static void fall(View land, LongFunction<BlockState> drawn, LongPredicate firm, Long2ObjectMap<Block> out) {
        Function<BlockPos, BlockState> before = p -> {
            var s = drawn.apply(p.asLong());
            return s != null && s != BlockMap.HOLLOW ? s : land.real(p.getX(), p.getY(), p.getZ());
        };
        var was = new Shown(land.level, before);
        var is = new Shown(land.level, p -> out.containsKey(p.asLong()) ? land.real(p.getX(), p.getY(), p.getZ()) : before.apply(p));
        var next = new LongArrayFIFOQueue();
        for (long k : out.keySet().toLongArray()) next.enqueue(k);
        while (!next.isEmpty()) {
            long k = next.dequeueLong();
            for (var d : Direction.values()) {
                long n = BlockPos.offset(k, d);
                var s = out.containsKey(n) ? null : drawn.apply(n);
                if (s == null || s.isAir() || firm.test(n) || !land.loaded(BlockPos.getX(n), BlockPos.getZ(n))) continue;
                var at = BlockPos.of(n);
                if (holds(is, at, s) || !holds(was, at, s)) continue;
                out.put(n, out.get(k));
                next.enqueue(n);
            }
        }
    }

    /** Of what would be put back in a drawing, that which would have nothing to stand on. */
    public static LongOpenHashSet loose(View land, LongFunction<BlockState> drawn, BlockMap back) {
        var not = new LongOpenHashSet();
        var world = new Shown(land.level, p -> {
            long k = p.asLong();
            var s = not.contains(k) ? null : back.get(k);
            if (s == null) s = drawn.apply(k);
            return s != null && s != BlockMap.HOLLOW ? s : land.real(p.getX(), p.getY(), p.getZ());
        });
        for (boolean any = true; any; ) {
            any = false;
            for (var e : back.cells.long2ObjectEntrySet()) {
                long k = e.getLongKey();
                if (not.contains(k) || !land.loaded(BlockPos.getX(k), BlockPos.getZ(k)) || holds(world, BlockPos.of(k), e.getValue())) continue;
                not.add(k);
                any = true;
            }
        }
        return not;
    }

    /** Whether it stays where it is put. Sand can be put anywhere, but where there is nothing under it, it does not stay. */
    static boolean holds(LevelReader world, BlockPos at, BlockState s) {
        try {
            return s.canSurvive(world, at) && !falls(world, at, s);
        } catch (RuntimeException e) { // a block of another mod that wants to know more of the world than it is told here
            return true;
        }
    }

    static boolean falls(BlockGetter world, BlockPos at, BlockState s) {
        return s.getBlock() instanceof FallingBlock && FallingBlock.isFree(world.getBlockState(at.below()));
    }

    /** How far from its log a leaf still lives. */
    private static final int LEAF = 6;

    /** The leaves that hung on logs that are not to be put. They are told to stay, or they would wither later and drop what nobody paid for. */
    static void keepLeaves(LongFunction<BlockState> drawn, LongOpenHashSet logs, LongPredicate firm, BlockMap got) {
        var seen = new LongOpenHashSet();
        var edge = logs;
        for (int step = 0; step < LEAF && !edge.isEmpty(); step++) {
            var next = new LongOpenHashSet();
            for (long k : edge) for (var d : Direction.values()) {
                long n = BlockPos.offset(k, d);
                var s = got.get(n) != null ? got.get(n) : drawn.apply(n);
                if (s == null || !s.hasProperty(LeavesBlock.PERSISTENT) || firm.test(n) || logs.contains(n) || !seen.add(n)) continue;
                next.add(n);
                if (!s.getValue(LeavesBlock.PERSISTENT)) got.put(n, s.setValue(LeavesBlock.PERSISTENT, true), false);
            }
            edge = next;
        }
    }

    /** The world with a drawing in it, for blocks that ask what is around them. Everything else that they may ask, the world itself answers. */
    private record Shown(Level level, Function<BlockPos, BlockState> seen) implements LevelReader {
        @Override
        public BlockState getBlockState(BlockPos p) {
            return seen.apply(p);
        }

        @Override
        public FluidState getFluidState(BlockPos p) {
            return seen.apply(p).getFluidState();
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos p) {
            return null;
        }

        @Nullable
        @Override
        public ChunkAccess getChunk(int x, int z, ChunkStatus status, boolean load) {
            return level.getChunk(x, z, status, false);
        }

        @SuppressWarnings("deprecation")
        @Override
        public boolean hasChunk(int x, int z) {
            return level.hasChunk(x, z);
        }

        @Override
        public int getHeight(Heightmap.Types type, int x, int z) {
            return level.getHeight(type, x, z);
        }

        @Override
        public int getSkyDarken() {
            return level.getSkyDarken();
        }

        @Override
        public BiomeManager getBiomeManager() {
            return level.getBiomeManager();
        }

        @Override
        public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) {
            return level.getUncachedNoiseBiome(x, y, z);
        }

        @Override
        public boolean isClientSide() {
            return level.isClientSide();
        }

        @SuppressWarnings("deprecation")
        @Override
        public int getSeaLevel() {
            return level.getSeaLevel();
        }

        @Override
        public DimensionType dimensionType() {
            return level.dimensionType();
        }

        @Override
        public RegistryAccess registryAccess() {
            return level.registryAccess();
        }

        @Override
        public FeatureFlagSet enabledFeatures() {
            return level.enabledFeatures();
        }

        @Override
        public float getShade(Direction d, boolean shade) {
            return level.getShade(d, shade);
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return level.getLightEngine();
        }

        @Override
        public WorldBorder getWorldBorder() {
            return level.getWorldBorder();
        }

        @Nullable
        @Override
        public BlockGetter getChunkForCollisions(int x, int z) {
            return this;
        }

        @Override
        public List<VoxelShape> getEntityCollisions(@Nullable Entity e, AABB box) {
            return List.of();
        }
    }
}
