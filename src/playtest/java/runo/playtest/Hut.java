package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

import java.util.LinkedHashMap;
import java.util.Map;

/** A hut of oak with every shape that oak comes in, each turned some way of its own. */
final class Hut {
    static final int WIDE = 9, HIGH = 6, DEEP = 11;

    private Hut() {}

    /** Its blocks, from its lowest corner. The yard is to the north, where the door looks. */
    static Map<BlockPos, BlockState> blocks() {
        var m = new LinkedHashMap<BlockPos, BlockState>();
        var plank = Blocks.OAK_PLANKS.defaultBlockState();
        var log = Blocks.OAK_LOG.defaultBlockState();
        for (int x = 1; x < 8; x++) for (int z = 4; z < 11; z++) {
            boolean edge = x == 1 || x == 7 || z == 4 || z == 10, corner = (x == 1 || x == 7) && (z == 4 || z == 10);
            if (edge) for (int y = 0; y < 3; y++) m.put(new BlockPos(x, y, z), corner ? log : plank);
        }
        for (int x = 1; x < 8; x++) m.put(new BlockPos(x, 2, 4), Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X)); // the beam over the door
        // The roof: stairs up from both sides, a ridge of half blocks, and the underside of the eaves.
        for (int z = 3; z < 12 && z < DEEP; z++) {
            for (int i = 0; i < 4; i++) for (boolean west : new boolean[]{true, false})
                m.put(new BlockPos(west ? i : 8 - i, 2 + i, z), Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, west ? Direction.EAST : Direction.WEST));
            m.put(new BlockPos(4, 5, z), Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, z == 3 || z == 10 ? SlabType.DOUBLE : SlabType.BOTTOM));
        }
        for (int i = 2; i < 7; i++) for (int y = 3; y < 5; y++) if (y == 3 || i > 2 && i < 6) for (int z : new int[]{4, 10}) m.putIfAbsent(new BlockPos(i, y, z), plank);
        for (int x : new int[]{3, 5}) m.put(new BlockPos(x, 2, 3), Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HALF, Half.TOP).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
        m.put(new BlockPos(4, 2, 3), Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
        for (var half : DoubleBlockHalf.values()) m.put(new BlockPos(4, half == DoubleBlockHalf.LOWER ? 0 : 1, 4), Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, half));
        m.put(new BlockPos(5, 1, 3), Blocks.OAK_BUTTON.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, AttachFace.WALL).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        m.put(new BlockPos(4, 0, 3), Blocks.OAK_PRESSURE_PLATE.defaultBlockState());
        m.put(new BlockPos(2, 1, 3), Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        // The yard, with a gate in the middle.
        for (int x = 0; x < WIDE; x++) m.put(new BlockPos(x, 0, 0), x == 4 ? Blocks.OAK_FENCE_GATE.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH) : Blocks.OAK_FENCE.defaultBlockState());
        for (int z = 1; z < 3; z++) for (int x : new int[]{0, 8}) m.put(new BlockPos(x, 0, z), Blocks.OAK_FENCE.defaultBlockState());
        return m;
    }

    /** Puts it in the world, with fences that hold on to each other and stairs that turn their corners. */
    static void build(Level level, BlockPos at) {
        var all = blocks();
        all.forEach((p, s) -> level.setBlock(at.offset(p), s, 2 | 16));
        for (int pass = 0; pass < 2; pass++) for (var p : all.keySet()) {
            var to = at.offset(p);
            level.setBlock(to, Block.updateFromNeighbourShapes(level.getBlockState(to), level, to), 2 | 16);
        }
    }
}
