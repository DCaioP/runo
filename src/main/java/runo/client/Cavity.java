package runo.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.core.BlockMap;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;

/**
 * The inside of what is raised with nothing in it, seen through its skin: a line of light around it at every few layers. They are lit one after the other, from
 * the ground up, when it was just asked for, and are only a glimmer afterwards, for as long as it is being pulled.
 */
final class Cavity {
    /** More lines than these would be a cage, and not a hill with room in it. */
    private static final int RINGS = 9;
    /** Seconds it takes to be seen whole, and until it is but a glimmer. */
    private static final double RISES = 0.9, STAYS = 3;
    private static final float GLIMMER = 0.22f;

    private static List<Side> rings = List.of();
    /** Of what they were made, so that they are made again only when it is another. */
    private static long made = -1;
    /** It was asked for, and nothing of it could be seen yet. */
    private static boolean asked;
    private static double since = -100, last;
    private static float held;

    private Cavity() {}

    /** It was just asked for: the next hill shows what it is like. */
    static void ask() {
        asked = true;
    }

    static void draw(@Nullable Page p, float shown) {
        double now = Light.time();
        float dt = (float) Mth.clamp(now - last, 0, 0.1);
        last = now;
        boolean there = Gesture.spared > 0 && Gesture.op != null;
        if (there && asked) {
            asked = false;
            since = now;
        }
        held = Mth.clamp(held + (there && Gesture.dragging() ? 4 : -2) * dt, 0, 1);
        double age = now - since;
        if (!Gesture.hollow(p) || held <= 0.01f && age > STAYS) return;
        if (there) make(Gesture.op.a());
        for (int i = 0; i < rings.size(); i++) {
            double up = age - RISES * i / rings.size(); // each a little after the one under it
            float lit = up < 0 ? 0 : (float) (Math.min(1, up * 6) * Mth.clamp((STAYS - age) / 1.2, 0, 1));
            float wave = (float) Math.pow(0.5 + 0.5 * Math.cos(i * 0.9 - now * 2.4), 6);
            float a = Math.max(lit * 0.75f, held * GLIMMER * (0.7f + 0.6f * wave)) * shown;
            if (a > 0.01f) rings.get(i).ring(Light.mix(Light.GREEN, Light.PALE, 0.35f + 0.4f * wave), a);
        }
    }

    /** The inside of what is drawn already counts too: dab after dab it is one. */
    private static void make(BlockPos at) {
        var d = ClientBook.draftAt(at);
        long key = (long) Gesture.previews << 32 | (d == null ? 0 : d.version & 0xFFFFFFFFL);
        if (key == made) return;
        made = key;
        var layers = new TreeMap<Integer, List<BlockPos>>();
        if (d != null && d.map.isHollowed()) d.map.cells.forEach((k, s) -> {
            if (s == BlockMap.HOLLOW && !Gesture.ghost.cells.containsKey(k.longValue())) put(layers, k);
        });
        Gesture.ghost.cells.forEach((k, s) -> {
            if (s == BlockMap.HOLLOW) put(layers, k);
        });
        rings = new ArrayList<>();
        int n = 0, each = Math.max(1, Mth.ceil(layers.size() / (float) RINGS));
        for (var l : layers.values()) if (n++ % each == 0) rings.add(new Side(l, Direction.DOWN));
    }

    private static void put(TreeMap<Integer, List<BlockPos>> layers, long k) {
        layers.computeIfAbsent(BlockPos.getY(k), y -> new ArrayList<>()).add(BlockPos.of(k));
    }
}
