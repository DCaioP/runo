package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import runo.core.HeightMath;
import runo.core.Op;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** A piece of land small enough for a leaf, of the game's own blocks: it can be drawn on, and it does what was drawn, block by block. */
final class Plot {
    static final int W = 9, MOST = 7;
    /** Pixels to a block. */
    static final float SIZE = 8;
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), DIRT = Blocks.DIRT.defaultBlockState(), ROCK = Blocks.STONE.defaultBlockState(), PATH = Blocks.DIRT_PATH.defaultBlockState();

    int[][] high = new int[W][W], want = new int[W][W];
    BlockState[][] skin = new BlockState[W][W], paint = new BlockState[W][W];
    boolean[][] wet = new boolean[W][W], soak = new boolean[W][W];
    /** How high the water stands in each column, from the bottom of the land, or 0; and how high it should. */
    int[][] pool = new int[W][W], wantPool = new int[W][W];
    /** What the blocks that come in are made of, when it is not the land itself; and in each column, how many blocks up it starts. */
    @Nullable BlockState stuff;
    private final int[][] built = new int[W][W];
    /** What grows on it. */
    BlockState[][] grown = new BlockState[W][W], sow = new BlockState[W][W];
    /** Plants to be cut. */
    boolean[][] reap = new boolean[W][W];
    /** Where a tree stands, if there is one: 1 when it is there, and whether it is to go. */
    int treeX = -1, treeZ;
    boolean tree, axe;
    private final int[][] coming = new int[W][W];
    private final List<Flight> air = new ArrayList<>();
    private final ArrayDeque<Memory> past = new ArrayDeque<>();
    /** Where blocks come from and go to when there is no other place for them on the land. */
    float storeX = -2, storeY = 9, storeZ = -1;
    /** What is drawn is being done, so many blocks a second; and how many were moved. */
    boolean working;
    float rate = 24;
    int moved;
    /** What was drawn after that, and waits for its turn; only shown. */
    @Nullable int[][] later;
    /** What is to be painted is shown as it will be, and not only where: when which block goes where is what there is to see. */
    boolean telling;
    /** It makes no noise: what goes on by itself, over and over, is not to be listened to. */
    boolean quiet;
    private float clock;
    private double heard;

    private record Flight(float x0, float y0, float z0, float x1, float y1, float z1, double start, float time, BlockState what, boolean from, boolean to, Runnable land) {}

    private record Memory(int[][] high, BlockState[][] skin, boolean[][] wet, BlockState[][] grown, boolean tree, int[][] pool) {}

    Plot(Shape s) {
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                high[x][z] = want[x][z] = Mth.clamp(s.at(x, z), 1, MOST);
                skin[x][z] = GRASS;
                built[x][z] = MOST + 1;
            }
    }

    interface Shape {
        int at(int x, int z);
    }

    /** From that height up it is of the {@link #stuff}, and not of the land. */
    void rock(int x, int z, int from) {
        built[x][z] = from;
    }

    /** Flat but for a hill, with some hollows beside it. */
    static Plot hill() {
        return new Plot((x, z) -> {
            double r = Math.hypot(x - 4.6, z - 3.6);
            return r < 4 ? 2 + (int) Math.round(4.2 * Math.pow(Math.cos(r / 4 * Math.PI / 2), 1.3)) : (x * 7 + z * 11) % 13 < 2 ? 1 : 2;
        });
    }

    /** A hollow, with a lower place in its rim. */
    static Plot bowl() {
        var p = new Plot((x, z) -> {
            double r = Math.hypot(x - 4, z - 4);
            return r < 2.3 ? 1 : r < 3.3 ? 2 : z == 8 && (x == 3 || x == 4) ? 4 : x + z < 8 ? 6 : 5;
        });
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) if (p.high[x][z] < 2) p.pool[x][z] = p.wantPool[x][z] = 2; // a small lake in it
        return p;
    }

    /** A square block, with nothing round about it. */
    static Plot block() {
        return new Plot((x, z) -> Math.abs(x - 4) <= 2 && Math.abs(z - 4) <= 2 ? 6 : 2);
    }

    static Plot rough() {
        return new Plot((x, z) -> Math.round(3.1f + 1.2f * Mth.sin(x * 1.15f + z * 0.6f) + 0.9f * Mth.cos(z * 1.4f - x * 0.5f)));
    }

    static Plot flat(int high) {
        return new Plot((x, z) -> high);
    }

    static int[][] copy(int[][] a) {
        var b = new int[W][];
        for (int i = 0; i < W; i++) b[i] = a[i].clone();
        return b;
    }

    private Memory now() {
        var s = new BlockState[W][];
        var w = new boolean[W][];
        var p = new BlockState[W][];
        for (int i = 0; i < W; i++) {
            p[i] = grown[i].clone();
            s[i] = skin[i].clone();
            w[i] = wet[i].clone();
        }
        return new Memory(copy(high), s, w, p, tree, copy(pool));
    }

    // ---- drawing on it

    static boolean in(int x, int z) {
        return x >= 0 && z >= 0 && x < W && z < W;
    }

    interface Each {
        void at(int x, int z);
    }

    static void around(int cx, int cz, float r, Each e) {
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) if (Math.hypot(x - cx, z - cz) <= r + 0.4) e.at(x, z);
    }

    void level(int cx, int cz, float r, int to) {
        level(cx, cz, r, to, 0);
    }

    /** All of it, or only what is over that height, or only what is under it. */
    void level(int cx, int cz, float r, int to, int way) {
        around(cx, cz, r, (x, z) -> want[x][z] = way == 1 ? Math.min(want[x][z], to) : way == 2 ? Math.max(want[x][z], to) : to);
    }

    /** The same in steps, up and down from that height. */
    void terrace(int cx, int cz, float r, int from, int step) {
        around(cx, cz, r, (x, z) -> want[x][z] = Mth.clamp(from + (int) Math.floor((want[x][z] - from) / (float) step + 0.5) * step, 1, 7));
    }

    private static final BlockState[] WILD = {Blocks.GRASS.defaultBlockState(), Blocks.POPPY.defaultBlockState(), Blocks.FERN.defaultBlockState(), Blocks.CORNFLOWER.defaultBlockState(), Blocks.DANDELION.defaultBlockState()};

    /** What grows there is to go, and the tree with it if there is one. */
    void reap(int cx, int cz, float r, boolean trees) {
        around(cx, cz, r, (x, z) -> {
            if (grown[x][z] != null) reap[x][z] = true;
            if (trees && tree && x == treeX && z == treeZ) axe = true;
        });
    }

    private int fallen;

    /** On so little land each drop can be followed: it runs down the steepest way, takes earth along, and leaves it where it stops. Or a landslide, the same as outside. */
    void rain(int cx, int cz, float r, int how) {
        if (how == runo.core.Op.SLIDE) {
            double[] h = new double[W * W], all = new double[W * W];
            java.util.Arrays.fill(all, 1);
            for (int i = 0; i < h.length; i++) h[i] = want[i % W][i / W];
            var change = runo.core.Erosion.slide(h, all, all, W, W, 1);
            for (int i = 0; i < h.length; i++) want[i % W][i / W] = Mth.clamp(want[i % W][i / W] + change[i], 1, MOST);
            return;
        }
        for (int n = 0; n < 2 + how * 2; n++) {
            double g = ++fallen * 2.4, far = fallen * 0.618 % 1 * Math.min(r, 3);
            int x = Mth.clamp((int) Math.round(cx + Math.cos(g) * far), 0, W - 1), z = Mth.clamp((int) Math.round(cz + Math.sin(g) * far), 0, W - 1), load = 0;
            while (true) {
                int[] to = lowest(x, z);
                if (want[to[0]][to[1]] >= want[x][z]) break;
                if (load < 3 && want[x][z] > 1) {
                    want[x][z]--;
                    load++;
                    if (want[to[0]][to[1]] >= want[x][z] && load > 1) { // it does not dig itself a hole
                        want[x][z]++;
                        load--;
                    }
                }
                x = to[0];
                z = to[1];
            }
            for (; load > 0; load--) {
                int[] to = lowest(x, z);
                if (want[to[0]][to[1]] >= want[x][z]) to = new int[]{x, z};
                want[to[0]][to[1]]++;
            }
        }
    }

    private interface Where {
        boolean is(int x, int z);
    }

    /** All that hangs together, from one column on. */
    private static List<int[]> flood(int x, int z, Where w) {
        var all = new ArrayList<int[]>();
        var seen = new boolean[W][W];
        if (w.is(x, z)) all.add(new int[]{x, z});
        seen[x][z] = true;
        for (int n = 0; n < all.size(); n++)
            for (var d : Direction.Plane.HORIZONTAL) {
                int i = all.get(n)[0] + d.getStepX(), k = all.get(n)[1] + d.getStepZ();
                if (!in(i, k) || seen[i][k] || !w.is(i, k)) continue;
                seen[i][k] = true;
                all.add(new int[]{i, k});
            }
        return all;
    }

    /** The lake that is touched goes up by that much, or down; from the land, water comes to the height of that column, and so much more. As outside, it does not go over the rim. */
    void tide(int x, int z, int by) {
        int to = Mth.clamp((pool[x][z] > 0 ? pool[x][z] : high[x][z]) + by, 0, MOST);
        if (pool[x][z] == to) return;
        if (pool[x][z] > to) {
            for (var c : flood(x, z, (i, k) -> pool[i][k] > to)) wantPool[c[0]][c[1]] = to > high[c[0]][c[1]] ? to : 0;
            return;
        }
        int[] from = {x, z};
        double near = by > 0 ? 0 : 99;
        for (int i = 0; i < W; i++) for (int k = 0; k < W; k++) if (high[i][k] < to && Math.hypot(i - x, k - z) < near) {
            near = Math.hypot(i - x, k - z);
            from = new int[]{i, k};
        }
        for (int l = to; l > 1; l--) {
            int level = l;
            var all = flood(from[0], from[1], (i, k) -> high[i][k] < level);
            boolean out = false;
            for (var c : all) {
                if (high[c[0]][c[1]] < high[from[0]][from[1]]) from = c;
                out |= c[0] == 0 || c[1] == 0 || c[0] == W - 1 || c[1] == W - 1;
            }
            if (out || all.isEmpty()) continue;
            for (var c : all) wantPool[c[0]][c[1]] = Math.max(pool[c[0]][c[1]], level);
            return;
        }
    }

    /** Whether water is to go away. */
    boolean sinks() {
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) if (pool[x][z] > wantPool[x][z]) return true;
        return false;
    }

    private int[] lowest(int x, int z) {
        int[] to = {x, z};
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                int i = x + dx, k = z + dz;
                if (i >= 0 && k >= 0 && i < W && k < W && want[i][k] < want[to[0]][to[1]]) to = new int[]{i, k};
            }
        return to;
    }

    /** Here and there, where nothing grows yet; {@code much} from 0 to 2. */
    void sow(int cx, int cz, float r, int much) {
        around(cx, cz, r, (x, z) -> {
            int n = x * 37 + z * 17 + x * z * 5;
            if (n % 5 < (much == 0 ? 1 : 2 * much) && grown[x][z] == null && !wet[x][z] && !(tree && x == treeX && z == treeZ)) sow[x][z] = WILD[n / 3 % WILD.length];
        });
    }

    /** What was drawn there is given up. */
    /** What would be there is what will be on the other side as well: over the middle row, and over the middle column if there are two mirrors. */
    void mirror(boolean both) {
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                int from = want[x][z];
                if (from == high[x][z]) continue;
                want[W - 1 - x][z] = from;
                if (both) want[x][W - 1 - z] = want[W - 1 - x][W - 1 - z] = from;
            }
    }

    void rub(int cx, int cz, float r) {
        around(cx, cz, r, (x, z) -> want[x][z] = high[x][z]);
    }

    /** Each goes to the middle of its neighbours. */
    void smooth(int cx, int cz, float r) {
        var was = copy(want);
        around(cx, cz, r, (x, z) -> {
            float sum = 0;
            int n = 0;
            for (int i = -1; i <= 1; i++) for (int k = -1; k <= 1; k++) if (in(x + i, z + k)) {
                sum += was[x + i][z + k];
                n++;
            }
            want[x][z] = Math.round(sum / n);
        });
    }

    /** The other way round: what is flat gets bites and bumps, always the same ones in the same place. */
    void chip(int cx, int cz, float r) {
        around(cx, cz, r, (x, z) -> want[x][z] = Mth.clamp(high[x][z] + (int) Math.round(5.6 * (HeightMath.noise(x / 1.35 + 3.3, z / 1.35, 9) - 0.5)), 1, MOST));
    }

    /** How far along the way from one point to the other a column is, and how far from it: both in blocks but the first from 0 to 1. */
    private static float[] along(float x0, float z0, float x1, float z1, int x, int z) {
        float dx = x1 - x0, dz = z1 - z0, l = Math.max(0.01f, dx * dx + dz * dz), t = Mth.clamp(((x - x0) * dx + (z - z0) * dz) / l, 0, 1);
        return new float[]{t, (float) Math.hypot(x - x0 - dx * t, z - z0 - dz * t)};
    }

    /** The same, paved: a slab where it is half a block higher, and stairs where that is not enough. */
    void steps(int x0, int z0, int x1, int z1, float r) {
        int a = high[x0][z0], b = high[x1][z1];
        var h = new double[W * W];
        var on = new boolean[W * W];
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                var t = along(x0, z0, x1, z1, x, z);
                h[z * W + x] = Mth.lerp(t[0], a, b);
                on[z * W + x] = t[1] <= r + 0.4f;
            }
        var of = runo.core.Steps.of(Blocks.COBBLESTONE.defaultBlockState());
        new runo.core.Steps.Floor(h, on, W).each((i, ground, piece) -> {
            int x = i % W, z = i / W;
            want[x][z] = Mth.clamp(ground, 1, MOST);
            if (piece.isAir()) paint[x][z] = of.whole();
            else sow[x][z] = piece;
        }, of);
    }

    void ramp(int x0, int z0, int x1, int z1, float r) {
        int a = high[x0][z0], b = high[x1][z1];
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                var t = along(x0, z0, x1, z1, x, z);
                if (t[1] <= r + 0.4f) want[x][z] = Math.round(Mth.lerp(t[0], a, b));
            }
    }

    void river(int x0, int z0, int x1, int z1, float r) {
        float bend = (float) Math.min(1.3, Math.hypot(x1 - x0, z1 - z0) * 0.18);
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                var t = along(x0, z0, x1, z1, x, z);
                float off = bend * Mth.sin(t[0] * Mth.TWO_PI), l = (float) Math.max(0.01, Math.hypot(x1 - x0, z1 - z0));
                var c = along(x0 - (z1 - z0) / l * off, z0 + (x1 - x0) / l * off, x1 - (z1 - z0) / l * off, z1 + (x1 - x0) / l * off, x, z);
                if (c[1] <= r) {
                    want[x][z] = 1;
                    soak[x][z] = true;
                } else if (c[1] <= r + 1) want[x][z] = Math.min(want[x][z], 2);
            }
    }

    void pull(int cx, int cz, float r, int by) {
        int from = high[cx][cz];
        around(cx, cz, r, (x, z) -> want[x][z] = Mth.clamp(from + by, 1, MOST));
    }

    /** One layer less, or one more. */
    void layer(int cx, int cz, float r, int by) {
        around(cx, cz, r, (x, z) -> want[x][z] = Mth.clamp(want[x][z] + by, 1, MOST));
    }

    void mountain(int cx, int cz, float r, int way, int by) {
        int from = high[cx][cz];
        if (way != Op.PEAK) {
            around(cx, cz, r + 1, (x, z) -> {
                int u = cx - x + cz - z, w = x - cx - z + cz; // the farther corner is ahead
                double far = r + 0.7, a = u * 0.71, b = w * 0.71;
                double h = way == Op.RANGE ? HeightMath.range(a, b, far + 1, 1.9, by, 5) : way == Op.MESA ? HeightMath.mesa(a, b, far, by, 2) : way == Op.DUNE ? HeightMath.dune(a, b, far, by) : HeightMath.crater(a, b, far + 0.4, by, 5);
                want[x][z] = Mth.clamp(from + (int) Math.round(h), 1, MOST);
            });
            return;
        }
        around(cx, cz, r + 1, (x, z) -> {
            double d = Math.hypot(x - cx, z - cz) / (r + 1);
            want[x][z] = Mth.clamp(Math.max(want[x][z], from + (int) Math.round(by * (1 - d * d) + 0.5 * Math.sin(x * 2.3 + z * 1.7))), 1, MOST);
        });
    }

    /** A way over the land, through the columns that were passed: never more than a step from one to the next, and worn to earth. */
    void trail(List<Integer> route, float r) {
        float h = high[route.get(0) / W][route.get(0) % W];
        for (int c : route) {
            int cx = c / W, cz = c % W;
            h += Mth.clamp(high[cx][cz] - h, -0.5f, 0.5f);
            int to = Math.round(h);
            around(cx, cz, r - 0.4f, (x, z) -> {
                want[x][z] = Mth.clamp(to, 1, MOST);
                paint[x][z] = PATH;
            });
        }
    }

    /** One of the shapes of the compass, as far as a land of columns can show it. */
    void shape(runo.core.Shape.Kind k, int x0, int z0, int x1, int z1) {
        int from = high[x0][z0], r = runo.core.Shape.radius(x1 - x0, z1 - z0), tall = switch (k) {
            case LINE, FLOOR, DISC -> 1;
            case WALL, BOX -> 3;
            case TOWER -> 4;
            default -> Math.min(MOST - from, runo.core.Shape.natural(k, r));
        };
        runo.core.Shape.each(k, x1 - x0, 0, z1 - z0, k == runo.core.Shape.Kind.LINE ? 0 : tall, k == runo.core.Shape.Kind.BOX || k == runo.core.Shape.Kind.TOWER ? 1 : 0, false, (x, y, z) -> {
            if (in(x0 + x, z0 + z)) want[x0 + x][z0 + z] = Mth.clamp(Math.max(want[x0 + x][z0 + z], from + y + 1), 1, MOST);
        });
    }

    /** A hut of planks on that corner of the land, two by two. */
    void hut(int x0, int z0) {
        stuff = Blocks.OAK_PLANKS.defaultBlockState();
        int from = 1;
        for (int i = 0; i < 4; i++) from = Math.max(from, high[x0 + i / 2][z0 + i % 2]);
        for (int i = 0; i < 4; i++) {
            built[x0 + i / 2][z0 + i % 2] = high[x0 + i / 2][z0 + i % 2];
            high[x0 + i / 2][z0 + i % 2] = want[x0 + i / 2][z0 + i % 2] = from + 2;
        }
    }

    /** How high the land is there, without what stands on it. */
    int ground(int x, int z) {
        return Math.min(high[x][z], built[x][z]);
    }

    boolean drawn() {
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) if (want[x][z] != high[x][z] || paint[x][z] != null || sow[x][z] != null || reap[x][z] || soak[x][z] != wet[x][z] || pool[x][z] != wantPool[x][z]) return true;
        return axe;
    }

    int[] bill() {
        int cut = 0, fill = 0;
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                cut += Math.max(0, high[x][z] - want[x][z]);
                fill += Math.max(0, want[x][z] - high[x][z]);
            }
        return new int[]{cut, fill};
    }

    /** Lets go of what was drawn. */
    void forget() {
        want = copy(high);
        paint = new BlockState[W][W];
        sow = new BlockState[W][W];
        reap = new boolean[W][W];
        axe = false;
        wantPool = copy(pool);
        for (int i = 0; i < W; i++) soak[i] = wet[i].clone();
    }

    // ---- doing it

    void work() {
        if (!drawn()) return;
        past.push(now());
        working = true;
    }

    /** The land remembers. */
    boolean undo() {
        if (past.isEmpty() || working || !air.isEmpty()) return false;
        var m = past.pop();
        want = m.high;
        paint = m.skin;
        wantPool = m.pool;
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                reap[x][z] = m.grown[x][z] == null && grown[x][z] != null;
                if (grown[x][z] == null) sow[x][z] = m.grown[x][z];
            }
        axe = tree && !m.tree;
        tree |= m.tree;
        for (int i = 0; i < W; i++) soak[i] = m.wet[i].clone();
        working = true;
        return true;
    }

    boolean busy() {
        return working || !air.isEmpty();
    }

    private void fly(float x0, float y0, float z0, float x1, float y1, float z1, BlockState what, boolean from, boolean to, Runnable land) {
        float far = (float) Math.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0) + (z1 - z0) * (z1 - z0));
        air.add(new Flight(x0, y0, z0, x1, y1, z1, Light.time(), 0.28f + far * 0.028f, what, from, to, land));
    }

    /** Takes the top off a column and gives it to the lowest place that is missing one, if there is any. */
    void take(int x, int z, @Nullable int[] to) {
        var what = built[x][z] < high[x][z] ? stuff : skin[x][z];
        int y = --high[x][z];
        if (built[x][z] >= y) built[x][z] = MOST + 1;
        grown[x][z] = null;
        wet[x][z] &= y < 2;
        moved++;
        rustle(true);
        if (to == null) fly(x, y, z, storeX, storeY, storeZ, what, true, false, () -> {});
        else send(x, y, z, to[0], to[1], true);
    }

    void send(float x, float y, float z, int tx, int tz, boolean from) {
        int ty = high[tx][tz] + coming[tx][tz]++;
        fly(x, y, z, tx, ty, tz, stuff != null ? stuff : skin[tx][tz], from, true, () -> {
            coming[tx][tz]--;
            if (stuff != null) built[tx][tz] = Math.min(built[tx][tz], high[tx][tz]);
            high[tx][tz]++;
            grown[tx][tz] = null;
            rustle(false);
        });
    }

    /** The lowest column that does not have all it should. */
    @Nullable
    int[] missing(int[][] goal) {
        int[] best = null;
        int low = 99;
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                int h = high[x][z] + coming[x][z];
                if (h < goal[x][z] && h < low) {
                    low = h;
                    best = new int[]{x, z};
                }
            }
        return best;
    }

    private boolean one() {
        int[] top = null;
        for (int x = 0; x < W; x++) for (int z = 0; z < W; z++) if (high[x][z] > want[x][z] && coming[x][z] == 0 && (top == null || high[x][z] > high[top[0]][top[1]])) top = new int[]{x, z};
        var low = missing(want);
        if (top != null) {
            take(top[0], top[1], low);
            return true;
        }
        if (low != null) {
            moved++;
            send(storeX, storeY, storeZ, low[0], low[1], false);
            return true;
        }
        if (!air.isEmpty()) return true;
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                if (paint[x][z] != null && paint[x][z] != skin[x][z]) {
                    skin[x][z] = paint[x][z];
                    paint[x][z] = null;
                    moved++;
                    rustle(false);
                    return true;
                }
                paint[x][z] = null;
                if (reap[x][z]) {
                    reap[x][z] = false;
                    if (grown[x][z] == null) continue;
                    fly(x, high[x][z], z, storeX, storeY, storeZ, grown[x][z], true, false, () -> {});
                    grown[x][z] = null;
                    moved++;
                    rustle(true);
                    return true;
                }
                if (sow[x][z] != null) {
                    grown[x][z] = sow[x][z];
                    sow[x][z] = null;
                    moved++;
                    rustle(false);
                    return true;
                }
                if (soak[x][z] != wet[x][z]) {
                    wet[x][z] = soak[x][z];
                    return true;
                }
            }
        int[] next = null;
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) { // rising from the bottom, falling from the top
                int h = pool[x][z], to = wantPool[x][z];
                if (h != to && (next == null || (to > h ? Math.max(h, high[x][z]) : -h) < next[2])) next = new int[]{x, z, to > h ? Math.max(h, high[x][z]) : -h};
            }
        if (next != null) {
            int x = next[0], z = next[1], h = pool[x][z];
            pool[x][z] = wantPool[x][z] > h ? Math.max(h, high[x][z]) + 1 : h - 1 <= high[x][z] ? 0 : h - 1;
            if (Light.time() - heard > 0.09) {
                heard = Light.time();
                Paper.play(SoundEvents.BUBBLE_COLUMN_BUBBLE_POP, (wantPool[x][z] > h ? 0.7f : 0.5f) + 0.12f * pool[x][z] + 0.1f * (float) Math.random(), 0.25f);
            }
            return true;
        }
        if (axe) { // from the top
            axe = tree = false;
            moved++;
            each((x, y, z, s) -> fly(x, y, z, storeX, storeY, storeZ, s, true, false, () -> {}));
            Paper.play(SoundEvents.WOOD_BREAK, 0.9f, 0.5f);
            return true;
        }
        return false;
    }

    private interface Piece {
        void at(int x, int y, int z, BlockState s);
    }

    private void each(Piece p) {
        int h = high[treeX][treeZ];
        BlockState log = Blocks.OAK_LOG.defaultBlockState(), leaf = Blocks.AZALEA_LEAVES.defaultBlockState();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (in(treeX + x, treeZ + z)) p.at(treeX + x, h + 2, treeZ + z, leaf);
        p.at(treeX, h + 3, treeZ, leaf);
        for (int y = 1; y >= 0; y--) p.at(treeX, h + y, treeZ, log);
    }

    private void rustle(boolean off) {
        double t = Light.time();
        if (quiet || t - heard < 0.045) return;
        heard = t;
        Paper.play(off ? SoundEvents.GRASS_BREAK : SoundEvents.GRASS_PLACE, 0.85f + 0.4f * (float) Math.random(), 0.3f);
    }

    void tick(float dt) {
        double t = Light.time();
        for (int i = air.size() - 1; i >= 0; i--)
            if (t - air.get(i).start >= air.get(i).time) air.remove(i).land.run();
        if (!working) return;
        for (clock = Math.min(4, clock + dt * rate); clock >= 1 && working; clock--) working = one();
    }

    // ---- what it looks like

    static void block(PoseStack ps, MultiBufferSource buffers, BlockState s, float x, float y, float z, float size) {
        block(ps, buffers, s, x, y, z, size, LightTexture.FULL_BRIGHT);
    }

    static void block(PoseStack ps, MultiBufferSource buffers, BlockState s, float x, float y, float z, float size, int light) {
        ps.pushPose();
        ps.translate(x, y, z);
        if (size != 1) {
            ps.translate(0.5f, 0.5f, 0.5f);
            ps.scale(size, size, size);
            ps.translate(-0.5f, -0.5f, -0.5f);
        }
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(s, ps, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        ps.popPose();
    }

    void draw(GuiGraphics g) {
        var ps = g.pose();
        var buffers = g.bufferSource();
        double now = Light.time();
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                int h = high[x][z], low = Math.min(h - 1, Math.min(x < W - 1 ? high[x + 1][z] : 0, z < W - 1 ? high[x][z + 1] : 0)); // only what can be seen from here
                for (int y = Math.max(0, low); y < h; y++) block(ps, buffers, y >= built[x][z] ? stuff : y == Math.min(h, built[x][z]) - 1 ? telling && paint[x][z] != null ? paint[x][z] : skin[x][z] : y >= h - 3 ? DIRT : ROCK, x, y, z, 1);
                if (grown[x][z] != null) block(ps, buffers, grown[x][z], x, h, z, 1);
                else if (sow[x][z] != null) block(ps, buffers, sow[x][z], x, h - 0.15f, z, 0.6f + 0.08f * Light.pulse(3, x + z));
            }
        if (tree) each((x, y, z, s) -> block(ps, buffers, s, x, y, z, 1));
        for (var f : air) {
            float t = Mth.clamp((float) ((now - f.start) / f.time), 0, 1), e = t * t * (3 - 2 * t), size = 0.86f * Math.min(f.from ? 1 : 0.25f + 0.75f * t, f.to ? 1 : 1 - 0.75f * t);
            ps.pushPose();
            ps.translate(Mth.lerp(e, f.x0, f.x1) + 0.5f, Mth.lerp(e, f.y0, f.y1) + 0.5f + 2.6f * Mth.sin(t * Mth.PI), Mth.lerp(e, f.z0, f.z1) + 0.5f);
            ps.mulPose(Axis.YP.rotationDegrees(180 * t));
            ps.mulPose(Axis.XP.rotationDegrees(90 * Mth.sin(t * Mth.PI)));
            block(ps, buffers, f.what, -0.5f, -0.5f, -0.5f, size);
            ps.popPose();
        }
        g.flush();
        water(g, now);
        plan(g, now);
    }

    private void water(GuiGraphics g, double now) {
        boolean any = false;
        for (var row : wet) for (boolean w : row) any |= w;
        for (var row : pool) for (int h : row) any |= h > 0;
        if (!any) return;
        Lesson.kit(g, 0, k -> {
            k.fine(12);
            for (int x = 0; x < W; x++)
                for (int z = 0; z < W; z++)
                    if (pool[x][z] > high[x][z]) k.box(Kit.WATER, x, high[x][z], z, x + 1, pool[x][z] - 0.22 + 0.07 * Math.sin(now * 3 - x * 0.9 + z * 0.6), z + 1);
                    else if (wet[x][z] && high[x][z] < 2) k.box(Kit.WATER, x, high[x][z], z, x + 1, 1.78 + 0.07 * Math.sin(now * 3 - x * 0.9 + z * 0.6), z + 1);
        });
    }

    /** What was drawn: red goes away, blue comes in, as in the world. */
    private void plan(GuiGraphics g, double now) {
        float k = 0.75f + 0.25f * Light.pulse(3, 0);
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                int h = high[x][z] + coming[x][z], w = later != null && later[x][z] != high[x][z] ? later[x][z] : want[x][z];
                for (int y = w; y < high[x][z]; y++) Pen.box(g, Light.CUT, Light.fade(0xFF4030, 0.85f * k), x - 0.02f, y, z - 0.02f, x + 1.02f, y + 1.02f, z + 1.02f);
                for (int y = h; y < w; y++) Pen.box(g, Light.FILL, Light.fade(0x5FB4FF, 0.8f * k), x + 0.03f, y + 0.03f, z + 0.03f, x + 0.97f, y + 0.97f, z + 0.97f);
                if (paint[x][z] != null && paint[x][z] != skin[x][z]) top(g, x, z, Light.FILL, Light.fade(telling ? 0x5FB4FF : Light.GREEN, (telling ? 0.45f : 0.8f) * k));
                if (sow[x][z] != null) top(g, x, z, Light.FILL, Light.fade(Light.GREEN, 0.8f * k));
                if (reap[x][z]) Pen.box(g, Light.CUT, Light.fade(0xFF4030, 0.85f * k), x + 0.1f, h, z + 0.1f, x + 0.9f, h + 0.8f, z + 0.9f);
                int stands = Math.max(high[x][z], pool[x][z]), then = Math.max(high[x][z], wantPool[x][z]);
                if (stands != then) {
                    float y = Math.max(stands, then) - (then > stands ? 0.18f : 0.1f); // what goes is seen over its waves
                    Pen.face(g, then > stands ? Light.FILL : Light.CUT, Light.fade(then > stands ? 0x2F6FE0 : 0xFF4030, (then > stands ? 0.6f : 0.75f) * k), x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1);
                }
                if (soak[x][z] && !wet[x][z]) top(g, x, z, Light.FILL, Light.fade(0x2F6FE0, 0.5f * k));
            }
        if (axe) each((x, y, z, s) -> Pen.box(g, Light.CUT, Light.fade(0xFF4030, 0.85f * k), x - 0.02f, y - 0.02f, z - 0.02f, x + 1.02f, y + 1.02f, z + 1.02f));
        Pen.flush(g);
    }

    private void top(GuiGraphics g, int x, int z, int cell, int argb) {
        float y = Math.max(high[x][z], want[x][z]) + 0.05f;
        Pen.face(g, cell, argb, x, y, z, x + 1, y, z, x + 1, y, z + 1, x, y, z + 1);
    }

    void brush(GuiGraphics g, int cx, int cz, float r, int rgb) {
        around(cx, cz, r, (x, z) -> top(g, x, z, Light.FACE, Light.fade(rgb, 0.75f)));
        Pen.flush(g);
    }

    /** All of the lake that is there, by its face; or only that column, where it is dry. */
    void lake(GuiGraphics g, int x, int z, int rgb) {
        if (pool[x][z] <= high[x][z]) {
            brush(g, x, z, 0, rgb);
            return;
        }
        for (var c : flood(x, z, (i, k) -> pool[i][k] > high[i][k])) {
            float y = pool[c[0]][c[1]] - 0.1f;
            Pen.face(g, Light.FILL, Light.fade(rgb, 0.45f), c[0], y, c[1], c[0] + 1, y, c[1], c[0] + 1, y, c[1] + 1, c[0], y, c[1] + 1);
        }
        Pen.flush(g);
    }

    // ---- being pointed at

    /** The column under the pointer, as {@code x * W + z}, or -1. */
    int at(Lesson l) {
        int best = -1;
        float near = -1e9f;
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++) {
                float h = Math.max(high[x][z], pool[x][z]); // water is pointed at by its face, not by what is under it
                float[] d = {hit(l, x, h, z, x + 1, h, z, x + 1, h, z + 1, x, h, z + 1), hit(l, x, h, z + 1, x + 1, h, z + 1, x + 1, 0, z + 1, x, 0, z + 1), hit(l, x + 1, h, z + 1, x + 1, h, z, x + 1, 0, z, x + 1, 0, z + 1)};
                for (float q : d) if (q > near) {
                    near = q;
                    best = x * W + z;
                }
            }
        if (tree) { // its crown is what one points at
            int h = high[treeX][treeZ], x0 = treeX - 1, z0 = treeZ - 1, x1 = treeX + 2, z1 = treeZ + 2;
            float[] d = {hit(l, x0, h + 3, z0, x1, h + 3, z0, x1, h + 3, z1, x0, h + 3, z1), hit(l, x0, h + 3, z1, x1, h + 3, z1, x1, h + 2, z1, x0, h + 2, z1), hit(l, x1, h + 3, z1, x1, h + 3, z0, x1, h + 2, z0, x1, h + 2, z1),
                    hit(l, treeX, h + 2, treeZ + 1, treeX + 1, h + 2, treeZ + 1, treeX + 1, h, treeZ + 1, treeX, h, treeZ + 1), hit(l, treeX + 1, h + 2, treeZ + 1, treeX + 1, h + 2, treeZ, treeX + 1, h, treeZ, treeX + 1, h, treeZ + 1)};
            for (float q : d) if (q > near) {
                near = q;
                best = treeX * W + treeZ;
            }
        }
        return best;
    }

    /** How near to the viewer that flat piece is where the pointer touches it; very far if it does not. */
    private static float hit(Lesson l, float... p) {
        var c = new Vector3f[4];
        for (int i = 0; i < 4; i++) c[i] = l.where(p[i * 3], p[i * 3 + 1], p[i * 3 + 2]);
        boolean left = false, right = false;
        for (int i = 0; i < 4; i++) {
            var a = c[i];
            var b = c[(i + 1) % 4];
            float s = (b.x - a.x) * (l.my - a.y) - (b.y - a.y) * (l.mx - a.x);
            left |= s > 0;
            right |= s < 0;
        }
        return left && right ? -1e9f : (c[0].z + c[1].z + c[2].z + c[3].z) / 4;
    }

    // ---- a house, for what needs one

    private record Part(int x, int y, int z, BlockState what) {}

    private static final List<Part> HOUSE = new ArrayList<>();

    static {
        var log = Blocks.OAK_LOG.defaultBlockState();
        var wall = Blocks.OAK_PLANKS.defaultBlockState();
        var glass = Blocks.GLASS.defaultBlockState();
        var roof = Blocks.SPRUCE_STAIRS.defaultBlockState();
        var door = Blocks.SPRUCE_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        for (int y = 0; y < 2; y++)
            for (int x = 0; x < 3; x++)
                for (int z = 0; z < 3; z++) {
                    if (x == 1 && z == 1) continue;
                    boolean corner = x != 1 && z != 1;
                    HOUSE.add(new Part(x, y, z, corner ? log : x == 1 && z == 2 ? door.setValue(DoorBlock.HALF, y == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER) : y == 1 ? glass : wall));
                }
        for (int z = 0; z < 3; z++) {
            HOUSE.add(new Part(0, 2, z, roof.setValue(StairBlock.FACING, Direction.EAST)));
            HOUSE.add(new Part(2, 2, z, roof.setValue(StairBlock.FACING, Direction.WEST)));
            HOUSE.add(new Part(1, 2, z, Blocks.SPRUCE_PLANKS.defaultBlockState()));
            HOUSE.add(new Part(1, 3, z, Blocks.SPRUCE_SLAB.defaultBlockState()));
        }
    }

    /** Built block by block while {@code k} goes from 0 to 1, each coming down into its place. */
    static void house(GuiGraphics g, float x, float y, float z, float k, int turn) {
        g.pose().pushPose();
        g.pose().translate(x + 1.5f, 0, z + 1.5f);
        g.pose().mulPose(com.mojang.math.Axis.YP.rotationDegrees(turn * -90));
        g.pose().translate(-x - 1.5f, 0, -z - 1.5f);
        for (int i = 0; i < HOUSE.size(); i++) {
            var p = HOUSE.get(i);
            float t = Mth.clamp((k * 1.25f - (float) i / HOUSE.size()) * 5, 0, 1);
            if (t > 0) block(g.pose(), g.bufferSource(), p.what, x + p.x, y + p.y + 2.5f * (1 - t) * (1 - t), z + p.z, t);
        }
        g.flush();
        g.pose().popPose();
    }

    /** Only its light: where it would stand. */
    static void ghost(GuiGraphics g, float x, float y, float z, int rgb, float alpha) {
        for (int h = 0; h < 3; h++) for (int i = 0; i < 3; i++) for (int k = 0; k < 3; k++) if (i == 2 || k == 2 || h == 2) Pen.box(g, Light.FILL, Light.fade(rgb, alpha), x + i, y + h, z + k, x + i + 1, y + h + 1, z + k + 1);
        Pen.flush(g);
    }
}
