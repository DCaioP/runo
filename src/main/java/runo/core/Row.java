package runo.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;

import java.util.ArrayList;
import java.util.List;

/**
 * The copies of a building that one gesture of the Memory Plate puts down: one after the other from where the button went down to where it is let go, and
 * in several rows when the hand goes well to the side too. Server and preview count them with this very function.
 *
 * @param face what was touched: on the ground they go along the land, on a wall along it and up
 * @param gap blocks between one and the next; below zero they share as many
 * @param level all as high as the first, and not each on the land under it
 */
public record Row(BlockPos from, BlockPos to, Direction face, int turn, boolean mirror, int gap, boolean level) {
    public static final int WIDEST = 32;

    /** Where one of them goes, by the middle of its base, and how it is turned. */
    public record Spot(BlockPos at, int turn, boolean mirror) {
        public Rotation rotation() {
            return Rotation.values()[turn & 3];
        }

        public Mirror flipped() {
            return mirror ? Mirror.FRONT_BACK : Mirror.NONE;
        }
    }

    public Row {
        gap = Math.max(-WIDEST, Math.min(WIDEST, gap));
    }

    private Direction.Axis along() {
        return face.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
    }

    private Direction.Axis across() {
        return face.getAxis() == Direction.Axis.Y ? Direction.Axis.Z : Direction.Axis.Y;
    }

    private int wide(Vec3i size, Direction.Axis a) {
        return a == Direction.Axis.Y ? size.getY() : (a == Direction.Axis.X) == ((turn & 1) == 0) ? size.getX() : size.getZ();
    }

    /** From one to the next along that way. */
    private int step(Vec3i size, Direction.Axis a) {
        return Math.max(1, wide(size, a) + gap);
    }

    /**
     * How many there are each way. The one under the pointer is there as soon as the pointer is on it.
     *
     * @param blocks how many the building has, {@code side} and {@code most} what the cover has room for
     */
    public int[] count(Vec3i size, int blocks, int side, int most) {
        var u = along();
        var v = across();
        int du = Math.abs(to.get(u) - from.get(u)), dv = Math.abs(to.get(v) - from.get(v)), su = step(size, u), sv = step(size, v);
        int a = du * 3 < dv ? 1 : (du + su / 2) / su + 1, b = dv * 3 < du ? 1 : (dv + sv / 2) / sv + 1; // a hand that goes straight is never quite straight
        a = Math.max(1, Math.min(a, 1 + (side - wide(size, u)) / su));
        b = Math.max(1, Math.min(b, 1 + (side - wide(size, v)) / sv));
        while (a * b > 1 && (long) a * b * blocks > most)
            if (a > b) a--;
            else b--;
        return new int[]{a, b};
    }

    public List<Spot> spots(View land, Vec3i size, int blocks, int side, int most) {
        int[] n = count(size, blocks, side, most);
        var u = Direction.fromAxisAndDirection(along(), to.get(along()) < from.get(along()) ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
        var v = Direction.fromAxisAndDirection(across(), to.get(across()) < from.get(across()) ? Direction.AxisDirection.NEGATIVE : Direction.AxisDirection.POSITIVE);
        var all = new ArrayList<Spot>(n[0] * n[1]);
        for (int j = 0; j < n[1]; j++)
            for (int i = 0; i < n[0]; i++) {
                var at = from.relative(u, i * step(size, u.getAxis())).relative(v, j * step(size, v.getAxis()));
                if (!level && face == Direction.UP && i + j > 0) {
                    int y = Terrain.surface(land, at.getX(), at.getZ(), at.getY() - 1);
                    if (y != Terrain.NONE) at = at.atY(y + 1);
                }
                all.add(new Spot(at, turn, mirror));
            }
        return all;
    }
}
