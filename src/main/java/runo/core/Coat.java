package runo.core;

import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** One stroke of the moss, block by block: which of those under the brush it takes, and what each of them becomes. */
final class Coat {
    private final Mask mask;
    private final Soil soil;
    /** What is under the brush and stays as it is, for whoever wants to show it. */
    @Nullable private final LongSet spared;
    private final Map<Block, Map<Block, Optional<Block>>> shapes = new HashMap<>();

    Coat(View v, Mask mask, @Nullable LongSet spared) {
        this.mask = mask;
        this.spared = spared;
        soil = new Soil(v);
    }

    static boolean whole(BlockState s) {
        return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
    }

    /** Whether it could be painted at all. */
    boolean sees(BlockState s) {
        return Terrain.isGround(s) || mask.pairs().on() && s.is(BlockTags.LOGS);
    }

    /** Whether the brush takes it. */
    boolean takes(int x, int y, int z) {
        boolean yes = takes(soil.at(x, y, z), x, y, z);
        if (!yes) spare(x, y, z);
        return yes;
    }

    private void spare(int x, int y, int z) {
        if (spared != null) spared.add(BlockPos.asLong(x, y, z));
    }

    private boolean takes(BlockState s, int x, int y, int z) {
        if (mask.pairs().on() && (mask.pairs().of(s) == null || !Pairs.can(s))) return false;
        return switch (mask.where()) {
            case Mask.AUTO -> mask.pairs().on() || soil.of(x, y, z).with(mask.of()); // who says block by block has said it all
            case Mask.GROUND -> (mask.of() == Soil.Of.INSIDE ? soil.of(x, y, z) == Soil.Of.INSIDE : !soil.of(x, y, z).house()) && soil.walked(x, y, z);
            case Mask.CLIFF -> !soil.of(x, y, z).house() && !soil.walked(x, y, z);
            default -> true;
        };
    }

    /** What that one becomes whatever the mix is, or null when it is of the mix. */
    @Nullable
    BlockState own(int x, int y, int z) {
        var to = mask.pairs().on() ? mask.pairs().of(soil.at(x, y, z)) : null;
        return to == null || to == Pairs.MIX ? null : to.defaultBlockState();
    }

    /** Puts it there, in the shape and turned the way of what was there; where the material has no such shape, what was there stays. */
    void put(View v, BlockMap out, int x, int y, int z, BlockState to) {
        var was = soil.at(x, y, z);
        if (!whole(was) && !was.is(Terrain.NATURAL)) {
            var as = shape(was.getBlock(), to.getBlock());
            if (as != null) to = Choice.dress(as.defaultBlockState(), was);
            else if (mask.where() != Mask.ALL || mask.pairs().on()) {
                spare(x, y, z);
                return;
            }
        } else if (mask.pairs().on()) to = Choice.dress(to, was); // a log lies as the other one lay
        if (v.get(x, y, z) != to) out.put(x, y, z, to, false);
    }

    @Nullable
    private Block shape(Block piece, Block of) {
        return shapes.computeIfAbsent(piece, x -> new HashMap<>()).computeIfAbsent(of, x -> Optional.ofNullable(piece == of ? of : mask.kin() == null ? null : mask.kin().shaped(piece, of))).orElse(null);
    }
}
