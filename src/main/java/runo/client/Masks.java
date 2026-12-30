package runo.client;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.core.Mask;
import runo.core.Pairs;
import runo.core.Soil;
import runo.core.Terrain;
import runo.core.View;

import java.util.ArrayList;
import java.util.List;

/** Where the moss paints and where it does not: which of the four ways it is in, what a stroke is of, and a thin line around what is under the brush and stays as it is. */
final class Masks {
    static final List<String> PICTURES = List.of("auto", "floor_only", "cliff_only", "all_of_it");
    /** The line is only there to be seen where one looks, and there is an end to how much of it there is. */
    private static final int NEAR = 14, MOST = 900;

    static int where;
    /** What the stroke is of: looked for while the pointer moves, and as it was when the button went down. */
    private static Soil.Of of = Soil.Of.LAND;
    @Nullable private static BlockPos at;
    private static long when;
    /** What is under the brush and stays, and the edges of it. */
    static final LongOpenHashSet SPARED = new LongOpenHashSet();
    private static final List<Vec3[]> EDGES = new ArrayList<>();
    @Nullable private static BlockPos from;

    private Masks() {}

    static void look(BlockPos p, View land) {
        if (p.equals(at) && ClientBook.ticks - when < 10) return;
        at = p.immutable();
        when = ClientBook.ticks;
        of = new Soil(land).of(p);
    }

    static Mask now() {
        return new Mask(where, of, ClientBook.pairs, Kin.known());
    }

    /** Whether the moss has nothing to paint with. */
    static boolean empty() {
        return ClientBook.book == null || ClientBook.book.palette().isEmpty() && !ClientBook.pairs.alone();
    }

    /** What it is in, for wherever there is room for a word, or null when it is as it always is. */
    @Nullable
    static Component name() {
        if (ClientBook.pairs.on()) return Component.translatable("runo.pairs.on", ClientBook.pairs.to().size());
        return where == Mask.AUTO ? null : Component.translatable("runo.mask." + where);
    }

    /** What the moss would do with the block that is pointed at, when it is not just painted. */
    static Component says(BlockPos p) {
        var c = Component.empty();
        var s = Gesture.seen(p);
        var to = ClientBook.pairs.on() ? ClientBook.pairs.of(s) : null;
        if (to != null) c.append(" → ").append(to == Pairs.MIX ? Component.translatable("runo.pairs.mix") : to.getName());
        if (SPARED.contains(p.asLong())) c.append("  ").append(Component.translatable(to == null ? "runo.mask.spared" : "runo.mask.no_shape").withStyle(ChatFormatting.GRAY));
        return c;
    }

    // ---- what stays

    static void forget() {
        SPARED.clear();
        EDGES.clear();
        from = null;
    }

    /** The line around them, where one looks: it is found again as the pointer goes on. */
    static void around(View land) {
        if (SPARED.isEmpty() || Gesture.aim == null) return;
        var eye = Gesture.aim.getBlockPos();
        if (from != null && from.distSqr(eye) < 9) return;
        from = eye;
        EDGES.clear();
        var it = SPARED.iterator();
        while (it.hasNext() && EDGES.size() < MOST) {
            var p = BlockPos.of(it.nextLong());
            if (p.distSqr(eye) <= NEAR * NEAR) for (var d : Direction.values()) if (open(land, p, d)) edges(land, p, d);
        }
    }

    private static boolean open(View land, BlockPos p, Direction d) {
        return SPARED.contains(p.asLong()) && !Terrain.isGround(land.get(p.getX() + d.getStepX(), p.getY() + d.getStepY(), p.getZ() + d.getStepZ()));
    }

    /** Those of one side of a block that no other of them goes on beyond. */
    private static void edges(View land, BlockPos p, Direction d) {
        var c = Vec3.atCenterOf(p).add(Vec3.atLowerCornerOf(d.getNormal()).scale(0.52));
        for (var e : Direction.values()) {
            if (e.getAxis() == d.getAxis() || open(land, p.relative(e), d)) continue;
            var side = Vec3.atLowerCornerOf(d.getNormal().cross(e.getNormal())).scale(0.5);
            var mid = c.add(Vec3.atLowerCornerOf(e.getNormal()).scale(0.5));
            EDGES.add(new Vec3[]{mid.subtract(side), mid.add(side)});
        }
    }

    static void draw(float shown) {
        for (var e : EDGES) Light.line(e[0], e[1], 0.018f, Light.fade(Light.PALE, 0.34f * shown));
    }

    /** One of those that are in the fan after the ways: where it paints, and after them whether it goes by the pairs. */
    static void take(int i) {
        if (i < Mask.WAYS) where = i;
        else ClientBook.act(runo.net.ToServer.Action.PAIRS, ClientBook.pairs.on() ? 0 : 1);
    }

    /** The picture of a way, for the fan. */
    static String picture(int i) {
        return "mask_" + PICTURES.get(i);
    }

    static boolean has(@Nullable Page p) {
        return p == Page.MOSS;
    }
}
