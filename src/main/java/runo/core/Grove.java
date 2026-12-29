package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * A remembered building sown like a wood: copies all over the brush, each turned its own way, never one inside another. Where each one stands belongs to the
 * land and not to the hand, so a brush that passes twice over a place plants it once.
 *
 * @param thin 0 for as close as they go, and up to 2
 */
public record Grove(BlockPos at, int radius, int thin) {
    public static final int WAYS = 3;

    public Grove {
        thin = Mth.clamp(thin, 0, WAYS - 1);
    }

    /** From the middle of one plot to the next, of which each has one building somewhere in it. */
    private static int plot(int wide, int thin) {
        int gap = thin == 0 ? 1 - (wide & 1) : // what is even has no middle, and turned it stands one block aside
                thin == 1 ? Math.max(2, wide / 2) : Math.max(5, wide * 3 / 2);
        return wide + gap + slack(wide, thin);
    }

    /** How far in its plot a building can be from where the others are in theirs. */
    private static int slack(int wide, int thin) {
        return Math.max(1, (wide + 1) / 3) + thin * 2;
    }

    /** Places for them on natural ground, from the middle of the brush outwards; no more than {@code most} blocks of them. */
    public List<Row.Spot> spots(View v, Vec3i size, int blocks, int most) {
        int wide = Math.max(size.getX(), size.getZ()), plot = plot(wide, thin), slack = slack(wide, thin);
        var all = new ArrayList<Row.Spot>();
        for (int cz = Math.floorDiv(at.getZ() - radius, plot) - 1; cz <= Math.floorDiv(at.getZ() + radius, plot); cz++) {
            int aside = (int) (HeightMath.noise(cz, 5, 977) * plot); // no two rows begin in the same place, or it would be an orchard
            for (int cx = Math.floorDiv(at.getX() - radius - aside, plot) - 1; cx <= Math.floorDiv(at.getX() + radius - aside, plot); cx++) {
                int x = cx * plot + aside + (int) (HeightMath.noise(cx, cz, 61) * (slack + 1)), z = cz * plot + (int) (HeightMath.noise(cx, cz, 67) * (slack + 1));
                double dx = x - at.getX(), dz = z - at.getZ();
                if (dx * dx + dz * dz > (radius + 0.5) * (radius + 0.5)) continue;
                int y = Terrain.surface(v, x, z, at.getY());
                if (y == Terrain.NONE || y >= v.maxY() || !v.get(x, y, z).is(Terrain.NATURAL) || !free(v.get(x, y + 1, z))) continue;
                all.add(new Row.Spot(new BlockPos(x, y + 1, z), (int) (HeightMath.noise(cx, cz, 71) * 4) & 3, HeightMath.noise(cx, cz, 73) > 0.5));
            }
        }
        all.sort(java.util.Comparator.comparingDouble(s -> s.at().distSqr(at.atY(s.at().getY()))));
        int room = Math.max(1, most / Math.max(1, blocks));
        return all.size() > room ? new ArrayList<>(all.subList(0, room)) : all;
    }

    /** Open air, or grass that goes away; not water. */
    private static boolean free(net.minecraft.world.level.block.state.BlockState s) {
        return s.getFluidState().isEmpty() && (s.isAir() || s.canBeReplaced() || Terrain.isGrowth(s) && !s.blocksMotion());
    }

    /**
     * One of them on that land: what would be inside the ground, or in another crown, is left out, and the rest stands. Null when it would touch something
     * that is built, or more than half of it is left out.
     */
    @Nullable
    public static BlockMap stand(Plan plan, Row.Spot s, View v) {
        var m = new BlockMap();
        int out = 0;
        for (var e : plan.blocks.cells.long2ObjectEntrySet()) {
            var p = plan.place(BlockPos.of(e.getLongKey()), s);
            var there = v.get(p);
            if (free(there)) m.put(p.asLong(), Plan.turn(e.getValue(), s.rotation(), s.flipped()), false);
            else if (there.is(Terrain.NATURAL) || Terrain.isGrowth(there) || !there.getFluidState().isEmpty()) out++;
            else return null;
        }
        return out * 2 > plan.blocks.size() ? null : m;
    }

    public BlockMap draw(Plan plan, View v, int most) {
        var all = new BlockMap();
        for (var s : spots(v, plan.size, plan.blocks.size(), most)) {
            var m = stand(plan, s, v);
            if (m == null) continue;
            all.cells.putAll(m.cells);
        }
        return all;
    }
}
