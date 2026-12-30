package runo.core;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

/** What a finished job changed, so the land can be asked to go back. */
public final class Journal {
    public final ResourceKey<Level> dim;
    public final BlockMap before = new BlockMap(), after = new BlockMap();
    public final Draft movedBack;
    /** What each cut block turned into, so stone cut as cobblestone goes back in as cobblestone. */
    public final Map<BlockState, Item> gave = new HashMap<>();
    /** Where it was all for nothing. */
    public final Gratis free = new Gratis();

    public Journal(ResourceKey<Level> dim) {
        this.dim = dim;
        this.movedBack = new Draft(dim);
    }

    public boolean isEmpty() {
        return after.isEmpty() && movedBack.moves.isEmpty();
    }

    /** The draft that undoes it, leaving alone whatever was changed since by someone else. */
    public Draft reverse(View now) {
        var d = new Draft(dim);
        for (var e : after.cells.long2ObjectEntrySet()) {
            long p = e.getLongKey();
            int x = net.minecraft.core.BlockPos.getX(p), y = net.minecraft.core.BlockPos.getY(p), z = net.minecraft.core.BlockPos.getZ(p);
            if (now.loaded(x, z) && same(now.real(x, y, z), e.getValue())) d.map.put(p, before.get(p).isAir() && !e.getValue().getFluidState().isEmpty() ? BlockMap.DRY : before.get(p), false);
        }
        movedBack.moves.long2ObjectEntrySet().fastForEach(e -> d.addMove(e.getLongKey(), e.getValue()));
        movedBack.map.cells.long2ObjectEntrySet().fastForEach(e -> d.map.put(e.getLongKey(), e.getValue(), false));
        return d;
    }

    private static boolean same(BlockState a, BlockState b) {
        return a == b || a.isAir() == b.isAir() && Cost.sameGround(a, b);
    }
}
