package telurica.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Hills, a few trees and a small house, always the same, over the flat world. */
final class Land {
    static final int R = 56, GROUND = -61;

    private Land() {}

    static int height(int x, int z) {
        double h = 7 + 4.5 * Math.sin(x * 0.075 + 1) * Math.cos(z * 0.06) + 2.4 * Math.sin(z * 0.13 + x * 0.05) + 1.2 * Math.sin(x * 0.31) * Math.sin(z * 0.27);
        double flat = Mth.clamp((Math.hypot(x - 20, z - 18) - 9) / 8, 0, 1); // a level spot for the house
        return GROUND + Math.max(1, (int) Math.round(Mth.lerp(flat, 6, h)));
    }

    static void build(ServerLevel level) {
        var at = new BlockPos.MutableBlockPos();
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                int h = height(x, z);
                for (int y = GROUND; y <= h + 26; y++) {
                    BlockState s = y > h ? Blocks.AIR.defaultBlockState() : y == h ? Blocks.GRASS_BLOCK.defaultBlockState() : y > h - 4 ? Blocks.DIRT.defaultBlockState() : Blocks.STONE.defaultBlockState();
                    at.set(x, y, z);
                    if (level.getBlockState(at) != s) level.setBlock(at, s, 2 | 16);
                }
            }
        var tree = level.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(TreeFeatures.OAK);
        var r = RandomSource.create(7);
        int[][] trees = {{-20, 12}, {-28, -8}, {-12, -26}, {34, -6}, {8, 34}, {-34, 24}, {30, 34}};
        for (var t : trees) tree.place(level, level.getChunkSource().getGenerator(), r, new BlockPos(t[0], height(t[0], t[1]) + 1, t[1]));
        for (int i = 0; i < 260; i++) {
            int x = r.nextInt(R * 2) - R, z = r.nextInt(R * 2) - R;
            var p = new BlockPos(x, height(x, z) + 1, z);
            if (level.isEmptyBlock(p) && level.getBlockState(p.below()).is(Blocks.GRASS_BLOCK)) level.setBlock(p, (r.nextInt(6) == 0 ? Blocks.POPPY : Blocks.GRASS).defaultBlockState(), 2);
        }
        house(level, new BlockPos(17, height(20, 18), 15));
    }

    /** 7 by 6, with a roof, a door, a chest and a lamp. */
    static void house(ServerLevel level, BlockPos o) {
        for (int x = 0; x < 7; x++)
            for (int z = 0; z < 6; z++) {
                set(level, o.offset(x, 0, z), Blocks.COBBLESTONE.defaultBlockState());
                boolean wall = x == 0 || z == 0 || x == 6 || z == 5, post = (x == 0 || x == 6) && (z == 0 || z == 5);
                for (int y = 1; y <= 3; y++) if (wall) set(level, o.offset(x, y, z), post ? Blocks.OAK_LOG.defaultBlockState() : y == 2 && (x == 3 || z == 2) ? Blocks.GLASS.defaultBlockState() : Blocks.OAK_PLANKS.defaultBlockState());
            }
        for (int k = 0; k < 4; k++)
            for (int z = -1; z < 7; z++) {
                set(level, o.offset(k - 1, 4 + k, z), Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST));
                set(level, o.offset(7 - k, 4 + k, z), Blocks.SPRUCE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
            }
        for (int z = -1; z < 7; z++) set(level, o.offset(3, 7, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
        for (int k = 1; k < 3; k++) for (int x = k; x < 7 - k; x++) for (int z : new int[]{0, 5}) set(level, o.offset(x, 3 + k, z), Blocks.OAK_PLANKS.defaultBlockState());
        set(level, o.offset(3, 1, 0), Blocks.AIR.defaultBlockState());
        set(level, o.offset(3, 2, 0), Blocks.AIR.defaultBlockState());
        set(level, o.offset(5, 1, 4), Blocks.CHEST.defaultBlockState());
        set(level, o.offset(1, 1, 4), Blocks.LANTERN.defaultBlockState());
    }

    private static void set(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, 2);
    }
}
