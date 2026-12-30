package runo.client;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import runo.Config;
import runo.core.BlockMap;
import runo.core.View;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** What is left out of a drawing goes away as light: for a moment it is still seen, fainter and fainter, and grains rise from where it was. */
final class Fading {
    private static final double WAIT = 2, GHOST = 1.1, RISE = 1.1, SPREAD = 0.6;
    private static final int GRAINS = 260;

    private static final Mesh MESH = new Mesh(false);
    private static final BlockMap GONE = new BlockMap();

    private record Grain(Vec3 at, double from, int rgb, float turn) {}

    private static final List<Grain> GRAINS_OF = new ArrayList<>();
    /** Whose block was asked to go, and which: the next that leaves that drawing is it. */
    @Nullable private static ClientBook.Drawn of;
    private static Block asked;
    private static double askedAt = -10, at = -10;
    /** The book was over most of it. Once it is closed, soon enough, it is seen once more. */
    private static boolean covered;
    private static final double SOON = 8;

    private Fading() {}

    static void ask(ClientBook.Drawn drawn, Block block) {
        of = drawn;
        asked = block;
        askedAt = Light.time();
    }

    /** That is about to leave a drawing, which still has it. A work that goes on, or an eraser, are none of this. */
    static void leaves(ClientBook.Drawn drawn, long[] gone) {
        if (drawn != of || gone.length == 0 || Light.time() - askedAt > WAIT) return;
        boolean first = false;
        for (long k : gone) first |= drawn.map.get(k) != null && drawn.map.get(k).is(asked);
        if (!first) return;
        var level = Minecraft.getInstance().level;
        if (level == null || !drawn.here()) return;
        clear();
        var where = new LongArrayList();
        for (long k : gone) {
            var s = drawn.map.get(k);
            if (s == null || s.isAir()) continue;
            GONE.put(k, s, false);
            where.add(k);
        }
        MESH.touchAll(GONE);
        at = Light.time();
        covered = Minecraft.getInstance().screen != null;
        var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        where.sort(Comparator.comparingDouble(k -> Vec3.atCenterOf(BlockPos.of(k)).distanceToSqr(eye)));
        var r = level.random;
        int most = Math.max(1, GRAINS * Config.EFFECTS.get() / 100), each = Mth.clamp(most / Math.max(1, where.size()), 1, 4);
        double step = Math.max(1, where.size() / (double) most); // of a large one some here and some there, and the near ones first
        for (double i = 0; i < where.size() && Config.EFFECTS.get() > 0; i += step) {
            long k = where.getLong((int) i);
            var p = BlockPos.of(k);
            int rgb = Light.mix(GONE.get(k).getMapColor(level, p).col, Light.PALE, 0.55f);
            for (int n = 0; n < each; n++) GRAINS_OF.add(new Grain(new Vec3(p.getX() + r.nextDouble(), p.getY() + 0.2 + 0.7 * r.nextDouble(), p.getZ() + r.nextDouble()), SPREAD * r.nextDouble(), rgb, r.nextFloat() * 6));
        }
    }

    static void leavesAll(ClientBook.Drawn drawn) {
        if (drawn == of) leaves(drawn, drawn.map.cells.keySet().toLongArray());
    }

    static void clear() {
        if (!GONE.isEmpty()) {
            GONE.clear();
            MESH.clear();
        }
        GRAINS_OF.clear();
        at = -10;
    }

    static boolean any() {
        return at > 0;
    }

    /** What is still seen of the blocks. Goes with everything else that is only drawn. */
    static void draw(Matrix4f pose, Matrix4f projection, Vec3 cam, Frustum frustum, float bright, long budget) {
        if (!any()) return;
        if (covered && Minecraft.getInstance().screen == null && Light.time() - at < SOON) {
            covered = false;
            at = Light.time();
        }
        double t = Light.time() - at;
        if (t > GHOST || GONE.isEmpty()) return;
        var level = Minecraft.getInstance().level;
        MESH.build(level, GONE, new View(level, null, ClientBook.ahead()), budget);
        float k = 1 - (float) (t / GHOST);
        MESH.draw(pose, projection, cam, frustum, null, 1, 0.93f, 0.72f, bright * k);
    }

    static void shine() {
        if (!any()) return;
        double now = Light.time();
        if (now - at > (covered ? SOON : Math.max(GHOST, RISE + SPREAD)) || now < at) {
            clear();
            return;
        }
        for (var g : GRAINS_OF) {
            float t = (float) ((now - at - g.from) / RISE);
            if (t <= 0 || t >= 1) continue;
            var p = g.at.add(0.12 * Math.sin(g.turn + 4 * t), 0.35 * t + 0.95 * t * t, 0.12 * Math.cos(g.turn + 4 * t));
            float a = Mth.sin(Mth.PI * (float) Math.sqrt(t)), size = (float) Math.max(0.09, 0.0085 * Light.far(p)) * (1 - 0.5f * t); // from afar they would be too small to be seen
            Light.billboard(p, size, g.turn + t, Light.DOT, Light.fade(g.rgb, 0.85f * a));
            Light.billboard(p, 0.42f * size, 0, Light.DOT, Light.fade(Light.PALE, a));
        }
    }
}
