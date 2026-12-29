package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import runo.book.Page;
import runo.core.Op;

import static runo.client.Kit.*;

/** A piece of land that stands up from the open pages and shows, over and over, what the chosen page does. */
final class Diorama {
    private static final int W = 11, D = 7;
    /** One column of land, and one step of height, in blocks. */
    private static final float CELL = 0.05f, STEP = 0.026f;
    /** Seconds for each showing. */
    private static final float ROUND = 4.2f;

    private Diorama() {}

    /** @param start when the page was opened or last used, @param up 0 folded into the book, 1 standing */
    static void draw(PoseStack ps, MultiBufferSource buffers, int light, Page p, double start, float up) {
        if (up <= 0.02f) return;
        float t = (float) Math.max(0, Light.time() - start), u = t % ROUND / ROUND;
        // Up, a while to look at it, and back to how it was.
        float k = Motion.beat(u, 0.06f, 0, 0.52f, 1, 0.86f, 1, 1, 0);
        var at = new Matrix4f().translate(0, 0.075f, 0).scale(1, Math.max(0.02f, up), 1);
        Kit.draw(ps, at, buffers, light, 0.55f + 0.25f * Light.pulse(2.4, 0), kit -> {
            kit.fine(160);
            land(kit, p, k, t);
            extra(kit, p, k, t, u);
        });
    }

    private static float bumps(int x, int z) {
        return 2.2f + 1.3f * Mth.sin(x * 1.25f + z * 0.7f) + 0.9f * Mth.cos(z * 1.7f - x * 0.45f);
    }

    /** Height of a column, in steps. */
    private static float height(Page p, int x, int z, float k, float t) {
        float b = Math.round(bumps(x, z)), cx = x - (W - 1) / 2f, cz = z - (D - 1) / 2f, r = Mth.sqrt(cx * cx + cz * cz);
        return switch (p) {
            case PLUMB, MOSS, SEED -> b;
            case RAIN -> { // the water finds its ways down, and at the foot lies what it took
                double g = Math.atan2(cz, cx), way = Math.max(0, Math.cos(g * 5 + r * 0.5 + 0.6 * Math.sin(r)));
                float hill = Math.max(1, 8.4f - r * 1.55f);
                yield hill - k * 3f * (float) (way * way * way) * Mth.clamp((r - 0.4f) / 1.6f, 0, 1) * Mth.clamp((5.2f - r) / 2, 0, 1) + k * 0.9f * Mth.clamp(1.3f - Math.abs(r - 5), 0, 1);
            }
            case TIDE -> r < 5.6f ? 1 + 0.16f * r * r + 0.5f * Mth.sin(x * 1.3f + z * 0.9f) * Mth.clamp(r - 1.5f, 0, 1) : 6;
            case TRAIL -> { // the land gives way under it
                float off = Math.abs(cz - way(x)), done = Mth.clamp((k * (W + 3) - x) / 2, 0, 1);
                float to = 2.4f + 1.1f * Mth.sin(x * 0.45f);
                yield Mth.lerp(off < 0.8f ? done : off < 1.8f ? done * 0.5f : 0, b, x > 4 && off < 0.8f ? Math.round(to * 2) / 2f : to);
            }
            case STAKE, LINK, PLATE, COMPASS -> 1.6f;
            // Levelled from one side to the other, as the board passes.
            case PLAIN -> { // first all to one height, and then, the hill being back, to steps
                float hill = Math.max(1, 7.6f - r * 1.35f), u = t % ROUND / ROUND, done = Mth.clamp((sweep(u) * (W + 3) - x) / 3, 0, 1);
                yield Mth.lerp(done, hill, u < 0.5f ? 2 : 1 + 2 * Math.round((hill - 1) / 2));
            }
            case WIND -> Mth.lerp(k, b + (x * 7 + z * 5) % 3 * 0.9f, 2.2f + 0.9f * Mth.sin(x * 0.55f + 1) + 0.3f * Mth.sin(z * 0.8f));
            case SLOPE -> { // two ways up the same bank: one of earth, and one in half steps
                float to = 1 + 5 * Mth.clamp((x - 0.5f) / 9.5f, 0, 1);
                yield cz < 0 ? Mth.lerp(k, x < 4 ? 1 : 6, to) : k * (W + 3) > x + 1 ? 1 + Math.round((to - 1) * 2) / 2f : x < 4 ? 1 : 6;
            }
            case SPROUT -> 1.5f + (Math.abs(cx) <= 1 && Math.abs(cz) <= 1 ? 5 * k : 0);
            case WELL -> 4 - (Math.abs(cx) <= 1.1f && Math.abs(cz) <= 1.1f ? 3.7f * k : 0);
            case RIVER -> {
                float bank = Math.abs(cz - 1.4f * Mth.sin(x * 0.62f));
                yield 3.2f - (bank < 1.1f ? 2.4f * k * Mth.clamp((k * (W + 4) - x) / 4, 0, 1) : 0);
            }
            case PEBBLE -> { // a square block of stone, what the water of a river would leave of it, and what a chisel would
                float round = 1 + 5.4f * Mth.sqrt(Math.max(0, 1 - cx * cx / 17 - cz * cz / 10)), rough = chipped(t), h = Mth.lerp(worn(t), Math.abs(cx) <= 3.6f && Math.abs(cz) <= 2.6f ? 6 : 1, round);
                yield Math.max(1, h > 1.3f ? h + rough * 4.6f * (float) (runo.core.HeightMath.noise(x / 1.3, z / 1.3, 21) - 0.5) : h);
            }
            case MOUNTAIN -> switch (heap(t)) { // one after the other, from the one that is chosen
                case Op.RANGE -> 1 + k * Math.max(0, 6.4f - Math.abs(cz - 0.7f * Mth.sin(x * 0.9f)) * 2.6f + 1.5f * Mth.sin(x * 1.5f + 0.4f)) * (Math.abs(cx) > 4.6f ? 0.3f : 1);
                case Op.MESA -> 1 + k * (r < 2.9f ? 5.6f : r < 3.6f ? 3 : r < 4.4f ? 1 : 0);
                case Op.DUNE -> 1 + k * (float) runo.core.HeightMath.dune(cx, cz * 1.35f, 4.6, 6);
                case Op.CRATER -> 2.6f + k * (r < 1.2f ? -2.2f : r < 2 ? 0.6f : r < 3 ? 3.4f + 0.7f * Mth.sin(x * 2.3f + z) : r < 4 ? 1.6f : 0);
                default -> 1 + k * Math.max(0, 9.5f - r * 2.1f + 0.9f * Mth.sin(x * 2.3f + z * 1.7f)) * (r > 4.4f ? 0 : 1);
            };
        };
    }

    /** Which mountain it shows this time. */
    private static int heap(float t) {
        return (Gesture.heap + (int) (t / ROUND)) % 5;
    }

    /** Where the houses stand when they are sown. */
    private static final double[][] SOWN = {{-0.15, -0.075}, {-0.04, -0.05}, {0.075, -0.085}, {-0.17, 0.05}, {-0.07, 0.075}, {0.03, 0.03}, {0.14, 0.0}, {0.11, 0.1}};

    /** The house of the Memory Plate. */
    private static void small(Kit kit) {
        kit.box(PLANK, -0.05, 0, -0.04, 0.05, 0.05, 0.04).box(WOOD, -0.055, 0, -0.045, -0.045, 0.055, -0.035).box(WOOD, 0.045, 0, 0.035, 0.055, 0.055, 0.045).box(WOOD, -0.055, 0, 0.035, -0.045, 0.055, 0.045).box(WOOD, 0.045, 0, -0.045, 0.055, 0.055, -0.035);
        for (int i = 0; i < 4; i++) kit.box(ROOF, -0.062, 0.05 + i * 0.011, -0.054 + i * 0.013, 0.062, 0.062 + i * 0.011, 0.054 - i * 0.013);
        kit.lit(HEART, 0.7, -0.051, 0.018, -0.012, 0.051, 0.036, 0.012).box(WOOD, -0.01, 0, 0.0395, 0.01, 0.028, 0.0415);
    }

    /** How far the board of the plain has gone, twice in each round. */
    private static float sweep(float u) {
        return Motion.beat(u, 0.03f, 0, 0.24f, 1, 0.42f, 1, 0.49f, 0, 0.55f, 0, 0.76f, 1, 0.94f, 1, 1, 0);
    }

    /** How round the stone is by now, and how much of that the chisel has broken again. */
    private static float worn(float t) {
        return Motion.beat(t % ROUND / ROUND, 0.06f, 0, 0.36f, 1, 0.92f, 1, 1, 0);
    }

    private static float chipped(float t) {
        return Motion.beat(t % ROUND / ROUND, 0.5f, 0, 0.72f, 1, 0.92f, 1, 1, 0);
    }

    /** Where the small trail goes. */
    private static float way(float x) {
        return 1.7f * Mth.sin(x * 0.62f + 0.4f);
    }

    private static int top(Page p, int x, int z, float h, float k, float t) {
        float cx = x - (W - 1) / 2f, cz = z - (D - 1) / 2f, r = Mth.sqrt(cx * cx + cz * cz);
        return switch (p) {
            case MOSS -> r < k * 7.2f ? (int) (t / ROUND) % 2 == 1 ? h > 3 ? SNOW : h > 2 ? STONE : Kit.MOSS : new int[]{Kit.MOSS, STONE, Kit.MOSS, GRASS, LEAF}[(x * 5 + z * 3) % 5] : EARTH;
            case PEBBLE -> h > 1.3f ? STONE : GRASS;
            case TRAIL -> Math.abs(cz - way(x)) < 0.8f && k * (W + 3) - x > 1 ? x > 4 ? STONE : PLANK : GRASS;
            case SLOPE -> cz >= 0 && k * (W + 3) > x + 1 ? STONE : GRASS;
            case MOUNTAIN -> switch (heap(t)) {
                case Op.MESA -> h > 5 ? ROOF : h > 1.8f ? EARTH : GRASS;
                case Op.DUNE -> h > 1.3f ? HORN : GRASS;
                case Op.CRATER -> h < 1.2f ? HEART : h > 4 ? STONE : h > 2.9f ? EARTH : GRASS;
                default -> h > 6.6f ? SNOW : h > 3.4f ? STONE : GRASS;
            };
            case WELL -> Math.abs(cx) <= 1.1f && Math.abs(cz) <= 1.1f && k > 0.1f ? STONE : GRASS;
            default -> GRASS;
        };
    }

    private static void land(Kit kit, Page p, float k, float t) {
        var h = new float[W][D];
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) h[x][z] = Math.max(0.3f, height(p, x, z, k, t));
        for (int x = 0; x < W; x++)
            for (int z = 0; z < D; z++) {
                float a = h[x][z], low = Math.min(x > 0 ? h[x - 1][z] : 0, Math.min(x < W - 1 ? h[x + 1][z] : 0, Math.min(z > 0 ? h[x][z - 1] : 0, z < D - 1 ? h[x][z + 1] : 0)));
                int faces = 2; // only the sides that can be seen
                if (z == 0 || h[x][z - 1] < a) faces |= 4;
                if (z == D - 1 || h[x][z + 1] < a) faces |= 8;
                if (x == 0 || h[x - 1][z] < a) faces |= 16;
                if (x == W - 1 || h[x + 1][z] < a) faces |= 32;
                double x0 = (x - W / 2.0) * CELL, z0 = (z - D / 2.0) * CELL, y1 = a * STEP, y0 = Math.min(low, a - 1) * STEP;
                int top = top(p, x, z, a, k, t), side = top == GRASS && a - low < 1.6f ? GRASS_SIDE : top == GRASS ? EARTH : top == SNOW ? STONE : top;
                kit.box(side, top, x0, Math.max(0, y0), z0, x0 + CELL, y1, z0 + CELL, faces, 0);
                if (side == EARTH && top == GRASS) kit.box(GRASS, GRASS, x0 - 0.0006, y1 - 0.012, z0 - 0.0006, x0 + CELL + 0.0006, y1 + 0.0004, z0 + CELL + 0.0006, faces & ~2, 0);
                if (p == Page.RIVER && a < 2.9f && k > 0.05f) { // water follows the cut
                    double w = (1.5 + 0.22 * Math.sin(t * 4 - x * 0.9)) * STEP;
                    if (w > y1) kit.box(WATER, WATER, x0, y1, z0, x0 + CELL, w, z0 + CELL, 2 | faces & 0x30, 0.55f);
                }
                if (p == Page.TIDE) { // it comes and goes
                    double w = (1.1 + 3.6 * k + 0.12 * Math.sin(t * 3 - x * 0.7 + z * 0.5)) * STEP;
                    if (w > y1) kit.box(WATER, WATER, x0, y1, z0, x0 + CELL, w, z0 + CELL, 2 | faces & 0x3C, 0.4f);
                }
                // Contour lines, lit one height after another.
                if (p == Page.PLUMB && t % ROUND < 0.46f * ROUND && (int) (t % ROUND / ROUND * 13) == (int) a) kit.lit(HEART, 0.8, x0, y1, z0, x0 + CELL, y1 + 0.003, z0 + CELL);
            }
    }

    /** What is not land: the weight on its cord, the stakes, the board, the house that moves. */
    private static void extra(Kit kit, Page p, float k, float t, float u) {
        double w = W * CELL / 2, d = D * CELL / 2;
        switch (p) {
            case PLUMB -> {
                float two = Motion.beat(u, 0.48f, 0, 0.62f, 1, 0.92f, 1, 1, 0); // by turns a mirror: what grows on one side does on the other
                if (two > 0) {
                    kit.lit(GLASS, 0.5 + 0.15 * Math.sin(t * 2.4), -0.0015, 0.02, -d, 0.0015, 0.02 + 0.2 * two, d);
                    for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 3; i++) {
                        double x = s * (0.42 + 0.2 * i) * w, up = Mth.clamp(two * 3 - i * 0.6f, 0, 1) * (0.05 + 0.03 * i);
                        if (up > 0) kit.box(COPPER, x - 0.012, 2 * STEP, -0.012 + (i - 1) * 0.05, x + 0.012, 3 * STEP + up, 0.012 + (i - 1) * 0.05).box(HEART, x - 0.007, 3 * STEP + up, -0.007 + (i - 1) * 0.05, x + 0.007, 3 * STEP + up + 0.012, 0.007 + (i - 1) * 0.05);
                    }
                }
                kit.push().move(0, 0.3, 0).turnZ(Math.sin(t * 2.1) * 13);
                kit.box(ROPE, -0.003, -0.13, -0.003, 0.003, 0, 0.003).box(COPPER, -0.016, -0.15, -0.016, 0.016, -0.13, 0.016).box(TELURITE, -0.011, -0.172, -0.011, 0.011, -0.15, 0.011).box(HEART, -0.005, -0.19, -0.005, 0.005, -0.172, 0.005).pop();
            }
            case STAKE -> {
                double x0 = -w * 0.72, z0 = -d * 0.68, x1 = Mth.lerp(k, x0 + 0.02, w * 0.72), z1 = Mth.lerp(k, z0 + 0.02, d * 0.68), y = 1.6 * STEP, top = y + 0.03 + 0.1 * Mth.clamp((u - 0.4f) * 5, 0, 1) * k;
                for (double x : new double[]{x0, x1}) for (double z : new double[]{z0, z1}) {
                    kit.box(PALE_WOOD, x - 0.007, y - 0.01, z - 0.007, x + 0.007, top + 0.012, z + 0.007).box(HEART, x - 0.009, top + 0.012, z - 0.009, x + 0.009, top + 0.028, z + 0.009);
                }
                for (double h : new double[]{y + 0.012, top}) {
                    for (double z : new double[]{z0, z1}) kit.box(HEART, x0, h, z - 0.002, x1, h + 0.004, z + 0.002);
                    for (double x : new double[]{x0, x1}) kit.box(HEART, x - 0.002, h, z0, x + 0.002, h + 0.004, z1);
                }
            }
            case PLAIN -> {
                double x = -w + (sweep(u) * (W + 3) - 1.2) * CELL;
                if (u < 0.25f && x < w) kit.box(PLANK, x - 0.012, 2 * STEP + 0.002, -d, x + 0.012, 2 * STEP + 0.03, d).box(HEART, x - 0.014, 2 * STEP, -d, x + 0.014, 2 * STEP + 0.006, d);
            }
            case WIND -> {
                for (int i = 0; i < 5; i++) {
                    double c = (t * 0.55 + i * 0.2) % 1, z = (i - 2) * 0.06 + 0.02 * Math.sin(c * 9 + i), y = 0.14 + 0.025 * Math.sin(c * 12 + i * 2), x = -w + c * 2 * w, l = 0.045 * Math.sin(c * Math.PI);
                    kit.lit(SNOW, 0.9, x - l, y, z - 0.003, x + l, y + 0.005, z + 0.003);
                }
            }
            case SLOPE -> {
                kit.push().move(-w + 0.02, STEP + 0.012, d + 0.004).turnZ(Math.toDegrees(Math.atan2(5 * STEP, 9.5 * CELL)) * k);
                kit.lit(HEART, 0.9 * k, 0, 0, 0, 0.5, 0.005, 0.005).pop();
            }
            case SPROUT -> {
                double y = (1.5 + 5 * k) * STEP;
                for (int i = 0; i < 4; i++) kit.push().move(0, y, 0).turnY(i * 90 + t * 20).move(0.02, 0, 0).turnZ(40 - 15 * k).box(LEAF, 0, 0, -0.014, 0.05 * k + 0.001, 0.006, 0.014).pop();
                kit.box(TELURITE, -0.009, y, -0.009, 0.009, y + 0.035 * k + 0.001, 0.009).box(HEART, -0.012, y + 0.035 * k, -0.012, 0.012, y + 0.035 * k + 0.02, 0.012);
            }
            case WELL -> {
                for (int i = 0; i < 3; i++) { // rings of light that go down
                    double c = (t * 0.5 + i / 3.0) % 1, y = Mth.lerp(c, 5.4, 0.6) * STEP, r = 0.075 - 0.01 * c;
                    if (y < (4 - 3.7 * k) * STEP) continue;
                    for (int s = -1; s <= 1; s += 2) kit.lit(HEART, 0.9 * (1 - c), -r, y, s * r - 0.002, r, y + 0.004, s * r + 0.002).lit(HEART, 0.9 * (1 - c), s * r - 0.002, y, -r, s * r + 0.002, y + 0.004, r);
                }
            }
            case PLATE -> {
                double fold = Motion.beat(u, 0.92f, 1, 1, 0);
                if ((int) (t / ROUND) % 2 == (Gesture.grove > 0 ? 0 : 1)) { // the other time they come up all over, each turned its own way
                    for (int i = 0; i < SOWN.length; i++) {
                        double g = (i == 0 ? 1 : Motion.beat(u, 0.06f + 0.07f * i, 0, 0.12f + 0.07f * i, 1.15f, 0.17f + 0.07f * i, 1)) * (i == 0 ? 1 : fold);
                        if (g < 0.02) continue;
                        kit.push().move(SOWN[i][0], 1.6 * STEP, SOWN[i][1]).turnY(i * 90 + 14 * Math.sin(i * 2.3)).scale(0.62 * g);
                        small(kit);
                        kit.pop();
                    }
                    break;
                }
                for (int i = -1; i < 3; i++) { // one stands at the back; its copy comes to the front, and goes on into a row
                    float come = i < 0 ? 1 : i == 0 ? Motion.beat(u, 0.08f, 0, 0.3f, 1) : Motion.beat(u, 0.34f + 0.16f * i, 0, 0.46f + 0.16f * i, 1);
                    if (come * fold < 0.02) continue;
                    double arc = Math.sin(Math.PI * come) * (i == 0 ? 0.12 : 0.03), x = i < 0 ? -0.15 : i == 0 ? -0.15 : -0.15 + 0.15 * (i - 1 + come), z = i < 0 ? -0.075 : i == 0 ? Mth.lerp(come, -0.075, 0.07) : 0.07;
                    if (i >= 0) kit.lit(HEART, 0.6 * come * fold, -0.15 + 0.15 * i - 0.062, 1.6 * STEP + 0.001, 0.015, -0.15 + 0.15 * i + 0.062, 1.6 * STEP + 0.003, 0.125);
                    kit.push().move(x, 1.6 * STEP + arc, z).turnY(i < 0 ? 0 : i == 0 ? come * 360 : 0).turnZ(i == 0 ? Math.sin(Math.PI * come) * 8 : 0).scale(i < 0 ? 0.92 : 0.92 * fold * (i == 0 ? 1 : 0.4 + 0.6 * come));
                    small(kit);
                    kit.pop();
                }
            }
            case LINK -> {
                for (int s = -1; s <= 1; s += 2) kit.box(s < 0 ? PLANK : COPPER, s * 0.2 - 0.035, 1.6 * STEP, -0.03, s * 0.2 + 0.035, 1.6 * STEP + 0.05, 0.03).box(s < 0 ? IRON : TELURITE, s * 0.2 - 0.008, 1.6 * STEP + 0.02, 0.029, s * 0.2 + 0.008, 1.6 * STEP + 0.036, 0.034);
                for (int i = 0; i < 9; i++) { // the thread between them, and what travels on it
                    double c = i / 8.0;
                    if (c > k * 1.1) break;
                    double x = Mth.lerp(c, -0.18, 0.18), y = 1.6 * STEP + 0.055 + Math.sin(Math.PI * c) * 0.075, big = 0.006 + 0.006 * Math.max(0, 1 - 5 * Math.abs(c - t * 0.7 % 1));
                    kit.box(i % 2 == 0 ? HEART : TELURITE, x - big, y - big, -big, x + big, y + big, big);
                }
            }
            case COMPASS -> { // a tower goes round and up, and its roof closes over it
                double y = 1.6 * STEP, s = CELL * 0.92;
                int n = 11, floors = 4, made = (int) (k * n * (floors + 3)), i = 0;
                for (int f = 0; f < floors; f++)
                    for (int c = 0; c < n; c++, i++) {
                        if (i >= made) break;
                        double g = c * Math.PI * 2 / n + f * 0.22, r = 0.082;
                        kit.push().move(Math.cos(g) * r, y + f * s, Math.sin(g) * r).turnY(-Math.toDegrees(g)).box(f == 2 && c % 3 == 0 ? HEART : STONE, -s / 2, 0, -s * 0.52, s / 2, s, s * 0.52).pop();
                    }
                for (int f = 0; f < 3 && made >= n * (floors + f); f++) kit.push().move(0, y + (floors + f) * s, 0).turnY(f * 22.5).box(ROOF, -0.105 + f * 0.034, 0, -0.105 + f * 0.034, 0.105 - f * 0.034, s, 0.105 - f * 0.034).pop();
                double g = t * 2.2; // what draws it goes round it
                for (int c = 0; c < 28; c++) {
                    double a = c * Math.PI * 2 / 28, near = Math.pow(Math.max(0, Math.cos((a - g) * 0.5)), 12);
                    kit.lit(HEART, 0.35 + 0.6 * near, Math.cos(a) * 0.135 - 0.004, y + 0.001, Math.sin(a) * 0.135 - 0.004, Math.cos(a) * 0.135 + 0.004, y + 0.005 + 0.02 * near, Math.sin(a) * 0.135 + 0.004);
                }
            }
            case SEED -> { // from the middle outwards, one after another
                for (int x = 0; x < W; x++)
                    for (int z = 0; z < D; z++) {
                        int kind = (x * 7 + z * 13 + x * z * 3) % 9;
                        double cx = (x - (W - 1) / 2.0), cz = (z - (D - 1) / 2.0), g = Mth.clamp((k * 8.4 - Math.hypot(cx, cz)) * 0.9, 0, 1);
                        if (kind > 4 || g <= 0) continue;
                        g = g < 1 ? g * (1 + 0.5 * Math.sin(g * Math.PI)) : 1; // up, a little too far, and back
                        kit.push().move(cx * CELL, Math.round(bumps(x, z)) * STEP, cz * CELL).turnY(kind * 40 + x * 17).turnZ(4 * Math.sin(t * 2 + x * 0.8 + z * 0.5));
                        if (kind < 2) for (int i = 0; i < 3; i++) kit.push().turnY(i * 120).turnZ(18).box(LEAF, -0.002, 0, -0.004, 0.002, 0.026 * g, 0.004).pop();
                        else kit.box(LEAF, -0.0018, 0, -0.0018, 0.0018, 0.024 * g, 0.0018).box(kind == 2 ? PETAL : kind == 3 ? HEART : SNOW, -0.0075 * g, 0.022 * g, -0.0075 * g, 0.0075 * g, 0.033 * g, 0.0075 * g);
                        kit.pop();
                    }
            }
            case RAIN -> { // a cloud that goes round over it
                double g = t * 0.7, x = Math.cos(g) * 0.045, z = Math.sin(g) * 0.03, y = 0.21 + 0.004 * Math.sin(t * 2);
                for (int i = 0; i < 4; i++) kit.box(SNOW, x + (i - 2) * 0.03, y - 0.004 * (i % 2), z - 0.024 + 0.006 * (i % 3), x + (i - 2) * 0.03 + 0.036, y + 0.017 + 0.006 * (i % 2), z + 0.02 + 0.006 * (i % 2));
                for (int i = 0; i < 16; i++) {
                    double c = (t * 1.6 + i * 0.618) % 1, dx = x - 0.055 + 0.11 * ((i * 0.37) % 1), dz = z - 0.02 + 0.04 * ((i * 0.71) % 1), dy = y - c * 0.13;
                    kit.lit(GLASS, 0.9 * (1 - c * c), dx - 0.0012, dy - 0.016, dz - 0.0012, dx + 0.0012, dy, dz + 0.0012);
                }
            }
            case TIDE -> { // and a boat with it
                double g = t * 0.5, y = (1.1 + 3.6 * k + 0.12 * Math.sin(t * 3)) * STEP;
                kit.push().move(Math.cos(g) * 0.014 * (0.4 + k), y, Math.sin(g) * 0.014 * (0.4 + k)).turnY(-Math.toDegrees(g) + 90).turnZ(5 * Math.sin(t * 2.4)).scale(0.025);
                kit.box(PLANK, -0.85, -0.1, -0.36, 0.85, 0.32, 0.36).box(PLANK, -1.15, 0.2, -0.2, 1.15, 0.5, 0.2).box(PALE_WOOD, -0.07, 0.3, -0.07, 0.07, 2, 0.07).box(WHITE, 0.07, 0.75, -0.05, 0.85, 1.8, 0.05).pop();
            }
            case TRAIL -> { // somebody goes along it with a light, and the posts are lit one after another
                double x = Mth.clamp(k * (W + 3) - 1.5, 0, W - 1), y = (2.4 + 1.1 * Math.sin(x * 0.45) + 0.2) * STEP, hop = 0.008 * Math.abs(Math.sin(t * 9)) * (u < 0.55f ? 1 : 0);
                kit.push().move((x - (W - 1) / 2.0) * CELL, y + hop, way((float) x) * CELL);
                kit.box(LEATHER, -0.009, 0, -0.007, 0.009, 0.03, 0.007).box(PALE_WOOD, -0.008, 0.03, -0.008, 0.008, 0.046, 0.008).box(HEART, 0.012, 0.014, -0.005, 0.022, 0.026, 0.005).pop();
                for (int i = 0; i < 3; i++) {
                    float at = 1 + i * 4, on = Mth.clamp((k * (W + 3) - at - 1) * 1.5f, 0, 1), z = way(at) + 1.35f;
                    double h = Math.round(bumps((int) at, Math.round(z + (D - 1) / 2f))) * STEP;
                    kit.push().move((at - (W - 1) / 2f) * CELL, h, z * CELL).box(WOOD, -0.004, 0, -0.004, 0.004, 0.05, 0.004).box(on > 0.5f ? HEART : ROPE, -0.009, 0.05, -0.009, 0.009, 0.066, 0.009).pop();
                }
            }
            case PEBBLE -> { // what wears it goes round and round over it
                float rough = chipped(t);
                double g = t * 2.1, x = Math.cos(g) * 0.115, z = Math.sin(g) * 0.075, y = Math.max(1.4, height(p, (int) Math.round(x / CELL + (W - 1) / 2.0), (int) Math.round(z / CELL + (D - 1) / 2.0), k, t)) * STEP + 0.016;
                kit.push().move(x, y, z).turnY(-Math.toDegrees(g)).turnX(t * 260);
                for (int i = 0; i < 2; i++) kit.push().turnX(i * 45).box(STONE, -0.016, -0.011, -0.011, 0.016, 0.011, 0.011).box(HEART, -0.004, -0.0135, -0.0135, 0.004, 0.0135, 0.0135).pop();
                if (rough > 0.02f) for (int i = 0; i < 5; i++) kit.push().turnX(i * 72).box(IRON, -0.005, 0.008, -0.005, 0.005, 0.011 + 0.009 * rough, 0.005).pop();
                kit.pop();
                for (int i = 0; i < 5; i++) { // and the dust it leaves
                    double c = (t * 1.3 + i * 0.2) % 1, b = g - 0.25 - c * 0.9;
                    if (rough > 0.02f && rough < 0.98f) { // or the chips that jump off
                        double far = 0.6 + 0.6 * c, a = g - 0.2 + i * 1.3, up = y + 0.07 * c * (1.4 - c * 1.6);
                        kit.push().move(Math.cos(a) * 0.115 * far, up, Math.sin(a) * 0.075 * far).turnX(c * 400).turnY(i * 70).box(STONE, -0.006, -0.004, -0.005, 0.006, 0.004, 0.005).pop();
                    } else if (worn(t) < 0.97f) kit.lit(SNOW, 0.6 * (1 - c), Math.cos(b) * 0.115 - 0.003, y + 0.02 * c, Math.sin(b) * 0.075 - 0.003, Math.cos(b) * 0.115 + 0.003, y + 0.02 * c + 0.006, Math.sin(b) * 0.075 + 0.003);
                }
            }
            case MOUNTAIN -> {
                for (int i = 0; i < 4; i++) { // clouds, when it is tall enough to have them
                    double g = t * 0.5 + i * Math.PI / 2, x = Math.cos(g) * 0.15, z = Math.sin(g) * 0.11;
                    if (k > 0.6f) kit.box(SNOW, x - 0.026 * k, 0.16 + 0.006 * Math.sin(t + i), z - 0.012, x + 0.026 * k, 0.172 + 0.006 * Math.sin(t + i), z + 0.012);
                }
            }
            default -> { }
        }
    }
}
