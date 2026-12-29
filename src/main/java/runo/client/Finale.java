package runo.client;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import runo.Config;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The end of a work. A wave of light goes over everything that was made, side by side and around every corner; behind it the drawing comes off the stone, edge by
 * edge, light rises from the tops, runes stay lit for a while, and at last all of it flies back into the book.
 */
final class Finale {
    /** Ticks that a side, its edges, and a rune on it stay lit once the wave is there, and those of the way back to the book. */
    private static final int SIDE = 18, EDGE = 30, RUNE = 36, HOME = 24;
    /** The last blocks are told to have landed a moment after the end of the work. */
    private static final int DELAY = 3;
    /** Places remembered, sides lit at the same time, and light on its way home, at most. */
    private static final int KEPT = 1 << 19, LIT = 8_000, COMETS = 34;
    /** Farther than this the lines of each block would only be a haze, and farther than that nobody misses the edges behind a block. */
    private static final double DETAIL = 56, BEHIND = 24;
    /** Colour of the light on the stone: deeper than the one of the threads, or it would only look pale there. */
    private static final int EMBER = 0xFFB52E;

    /** How the wave goes: from whoever made it, from the ground up, from the top down, or from the middle to the edge. */
    private enum Way { OUT, RISE, POUR, BLOOM }

    /** What each one worked on since the last end, as it was told. */
    private static final Map<Integer, LongArrayList> WORKED = new HashMap<>();
    /** Where buildings that were moved came down. Nobody says whose they are. */
    private static final int MOVED = Integer.MIN_VALUE;
    private static Way last = Way.OUT;

    /**
     * @param at    when the wave gets there, and to each of its corners
     * @param edges a bit for each direction in which there is an edge to be drawn
     * @param up    how high its thread goes
     */
    private record Side(AABB box, Direction face, Vec3 middle, Vec3[] corners, float at, float[] ats, int edges, int rune, float up) {}

    private record Comet(Vec3 from, float at, int rune, double bend) {}

    private final int entity;
    private final Vec3 home;
    /** Putting a hundred thousand places in order takes longer than a frame may, so the game goes on meanwhile. Until it is done nothing below is to be read. */
    private final CompletableFuture<Void> ready;
    /** Ticks from the first light to the last, and when the first one was; before that, -1. */
    private int time;
    private long began = -1;
    /** In the order of the wave. */
    private long[] places = {};
    private float[] when = {};
    private LongOpenHashSet all = new LongOpenHashSet();
    private int looked;
    /** How high light stands on the edges, and how much of it goes home in a tick. */
    private float high, homeward;

    private Way way = Way.OUT;
    private Vec3 first = Vec3.ZERO;
    private double midX, midZ, low, top, turn, swing, least, span;
    private float wave;

    /** Those of the ones before {@code gone} are out. */
    private final List<Side> sides = new ArrayList<>();
    private int gone;
    private final List<Comet> comets = new ArrayList<>();

    // ---- what was done

    static void worked(ToClient.Work w) {
        for (var some : new long[][]{w.cutAt(), w.fillAt()}) for (long p : some) worked(w.entity(), p);
    }

    /** Of a building in the air: where a block of it will be. */
    static void moved(BlockPos p) {
        worked(MOVED, p.asLong());
    }

    private static void worked(int who, long p) {
        var all = WORKED.computeIfAbsent(who, k -> new LongArrayList());
        if (all.size() >= KEPT) all.removeElements(0, KEPT / 8);
        all.add(p);
    }

    /** That one is not working any more: what was undone, or left half way, is no part of the next work. */
    static void forget(int who) {
        WORKED.remove(who);
        var me = Minecraft.getInstance().player;
        if (me != null && who == me.getId()) WORKED.remove(MOVED);
    }

    static void clear() {
        WORKED.clear();
    }

    private static boolean in(ToClient.Moment m, long p) {
        int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p);
        return x >= m.from().getX() && x <= m.to().getX() && y >= m.from().getY() && y <= m.to().getY() && z >= m.from().getZ() && z <= m.to().getZ();
    }

    /** Takes what lies in the box of the work. The rest may be of another one that is still going on. */
    private static void take(int who, ToClient.Moment m, LongArrayList to) {
        var them = WORKED.get(who);
        if (them == null) return;
        int left = 0;
        for (int i = 0; i < them.size(); i++) {
            long p = them.getLong(i);
            if (in(m, p)) to.add(p);
            else them.set(left++, p);
        }
        them.size(left);
    }

    // ---- the wave

    Finale(ToClient.Moment m) {
        entity = m.entity();
        home = Vec3.atCenterOf(m.from());
        var done = new LongArrayList();
        take(MOVED, m, done);
        if (entity < 0) take(entity, m, done); // all monoliths are one to whoever watches them
        var own = entity < 0 ? null : WORKED.remove(entity);
        boolean any = false;
        for (int i = 0; own != null && !any && i < own.size(); i++) any = in(m, own.getLong(i));
        // The box of a work that only moved a building is where the book was.
        if (!any && done.isEmpty() && WORKED.containsKey(MOVED)) done.addAll(WORKED.remove(MOVED));
        var mc = Minecraft.getInstance();
        if (!any && done.isEmpty() && mc.level != null) standing(mc.level, m, done);
        var eye = mc.player == null ? home : mc.player.position();
        boolean theirs = any;
        ready = CompletableFuture.runAsync(() -> {
            if (theirs) for (int i = 0; i < own.size(); i++) if (in(m, own.getLong(i))) done.add(own.getLong(i));
            order(done, eye);
        }, Util.backgroundExecutor());
    }

    /** Nobody here was told what was done: what stands there now has to do, or some of it. */
    private static void standing(ClientLevel level, ToClient.Moment m, LongArrayList to) {
        int most = 40_000;
        int w = m.to().getX() - m.from().getX() + 1, h = m.to().getY() - m.from().getY() + 1, d = m.to().getZ() - m.from().getZ() + 1;
        if ((long) w * h * d <= most) {
            for (var p : BlockPos.betweenClosed(m.from(), m.to())) if (!level.getBlockState(p).isAir()) to.add(p.asLong());
            return;
        }
        var r = level.random;
        var p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < most; i++) if (!level.getBlockState(p.setWithOffset(m.from(), r.nextInt(w), r.nextInt(h), r.nextInt(d))).isAir()) to.add(p.asLong());
    }

    /** Whether all of it was shown. */
    boolean over() {
        return ready.isCompletedExceptionally() || ready.isDone() && (places.length == 0 || began >= 0 && ClientBook.ticks - began > time);
    }

    /** Puts the places in the order in which the wave comes to them. */
    private void order(LongArrayList done, Vec3 eye) {
        all = new LongOpenHashSet(done); // what was cut and then filled was told twice
        var from = all.toLongArray();
        int n = from.length;
        if (n == 0) return;
        var r = RandomSource.create();
        int x0 = Integer.MAX_VALUE, y0 = x0, z0 = x0, x1 = Integer.MIN_VALUE, y1 = x1, z1 = x1;
        double near = Double.MAX_VALUE;
        long close = from[0];
        for (long p : from) {
            int x = BlockPos.getX(p), y = BlockPos.getY(p), z = BlockPos.getZ(p);
            x0 = Math.min(x0, x);
            x1 = Math.max(x1, x);
            y0 = Math.min(y0, y);
            y1 = Math.max(y1, y);
            z0 = Math.min(z0, z);
            z1 = Math.max(z1, z);
            double d = Mth.square(x + 0.5 - eye.x) + Mth.square(y + 0.5 - eye.y) + Mth.square(z + 0.5 - eye.z);
            if (d < near) {
                near = d;
                close = p;
            }
        }
        int w = x1 - x0 + 1, h = y1 - y0 + 1, d = z1 - z0 + 1;
        double size = Math.sqrt(w * w + h * h + d * d);
        high = (float) Mth.clamp(size * 0.09, 0.7, 2.6);
        first = Vec3.atCenterOf(BlockPos.of(close));
        midX = (x0 + x1 + 1) / 2.0;
        midZ = (z0 + z1 + 1) / 2.0;
        low = y0;
        top = y1 + 1;
        turn = r.nextDouble() * Math.PI * 2;
        swing = Math.min(1.8, h * 0.1);
        // What is long is gone along. What is not goes another way each time, so that it stays worth looking at.
        if (size > 5 && Math.max(w, d) <= 2.4 * Math.max(3, Math.min(w, d))) {
            var ways = h > 3 && h * 2.5 > Math.max(w, d) ? new Way[]{Way.RISE, Way.OUT, Way.POUR} : new Way[]{Way.BLOOM, Way.OUT};
            int i = r.nextInt(ways.length);
            way = ways[i] == last ? ways[(i + 1) % ways.length] : ways[i];
        }
        last = way;
        var at = new float[n];
        float least = Float.MAX_VALUE, most = -Float.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            float a = at[i] = (float) along(BlockPos.getX(from[i]) + 0.5, BlockPos.getY(from[i]) + 0.5, BlockPos.getZ(from[i]) + 0.5);
            least = Math.min(least, a);
            most = Math.max(most, a);
        }
        this.least = least;
        span = Math.max(1e-3, most - least);
        wave = (float) Mth.clamp(7 + size * 1.4, 9, 58);
        homeward = (float) Math.min(COMETS, 5 + Math.sqrt(n)) / wave;
        // Sorted by the tick alone, which is all that matters and takes no time.
        int[] of = new int[n], count = new int[(int) wave + 2];
        for (int i = 0; i < n; i++) count[(of[i] = (int) ((at[i] - least) / span * wave)) + 1]++;
        for (int i = 1; i < count.length; i++) count[i] += count[i - 1];
        places = new long[n];
        when = new float[n];
        for (int i = 0; i < n; i++) {
            int k = count[of[i]]++;
            places[k] = from[i];
            when[k] = DELAY + of[i];
        }
        time = DELAY + (int) wave + RUNE + 8;
    }

    /** How far along its way the wave has to be, to be there. It never comes as a straight line. */
    private double along(double x, double y, double z) {
        return switch (way) {
            case OUT -> Math.sqrt(Mth.square(x - first.x) + Mth.square(z - first.z) + Mth.square((y - first.y) * 1.6));
            case RISE -> y - low + swing * Math.sin(2 * Mth.atan2(z - midZ, x - midX) + turn + (y - low) * 0.25);
            case POUR -> top - y + swing * Math.sin(3 * Mth.atan2(z - midZ, x - midX) + turn + (top - y) * 0.2);
            case BLOOM -> Math.hypot(x - midX, z - midZ) * (1 + 0.12 * Math.sin(5 * Mth.atan2(z - midZ, x - midX) + turn)) + (top - y) * 0.7;
        };
    }

    private float when(Vec3 p) {
        return DELAY + (float) ((along(p.x, p.y, p.z) - least) / span) * wave;
    }

    // ---- sides

    /** Nothing can be seen through it. */
    private static boolean full(ClientLevel level, BlockState s, BlockPos p) {
        return s.isSolidRender(level, p);
    }

    /** Whether the side of that block is open there. */
    private static boolean open(ClientLevel level, BlockState s, BlockPos beside) {
        var there = level.getBlockState(beside);
        return !full(level, there, beside) && !there.is(s.getBlock());
    }

    /** Finds the sides of a place that can be seen. Of a hole it is the walls that are lit, and they belong to what stands around it. */
    private void look(ClientLevel level, long k, BlockPos.MutableBlockPos q) {
        var p = BlockPos.of(k);
        var s = level.getBlockState(p);
        if (s.isAir()) {
            for (var d : Direction.values()) {
                q.setWithOffset(p, d);
                if (all.contains(q.asLong())) continue;
                var there = level.getBlockState(q);
                if (!there.isAir() && !there.getCollisionShape(level, q).isEmpty()) add(level, there, q.immutable(), d.getOpposite(), false);
            }
        } else if (!(s.getBlock() instanceof LiquidBlock) && s.getCollisionShape(level, p).isEmpty()) { // a flower or a torch has no sides worth it, and only sparkles
            var b = shape(level, s, p);
            var c = b.getCenter();
            sides.add(new Side(b, Direction.UP, c, new Vec3[0], when(c), new float[0], 0, Light.GEM, 0.5f + level.random.nextFloat()));
        } else for (var d : Direction.values()) if (open(level, s, q.setWithOffset(p, d))) add(level, s, p, d, true);
    }

    /** @param own it was made, so all its open sides are here, and of two that meet in an edge only one has to draw it */
    private void add(ClientLevel level, BlockState s, BlockPos p, Direction face, boolean own) {
        int edges = 0;
        var q = new BlockPos.MutableBlockPos();
        for (var d : Direction.values()) {
            if (d.getAxis() == face.getAxis() || own && face != Direction.UP && (d == Direction.UP || d.ordinal() < face.ordinal())) continue;
            if (open(level, s, q.setWithOffset(p, d))) edges |= 1 << d.ordinal();
        }
        // Of stairs each part has sides of its own, or the light would stand in front of them.
        var parts = s.getBlock() instanceof LiquidBlock || full(level, s, p) ? List.<AABB>of() : s.getShape(level, p).toAabbs();
        if (parts.size() < 2 || parts.size() > 3) add(level, shape(level, s, p), face, edges);
        else for (var b : parts) add(level, b.move(p).inflate(0.012), face, edges);
    }

    private void add(ClientLevel level, AABB box, Direction face, int edges) {
        var r = level.random;
        var corners = Light.corners(box, face);
        var ats = new float[4];
        for (int i = 0; i < 4; i++) ats[i] = when(corners[i]);
        var middle = corners[0].add(corners[2]).scale(0.5);
        float extra = Config.EFFECTS.get() / 100f;
        sides.add(new Side(box, face, middle, corners, when(middle), ats, edges, r.nextFloat() < 0.09f * extra ? Light.GLYPH + r.nextInt(16) : -1,
                face == Direction.UP && r.nextFloat() < 0.12f * extra ? high * (0.8f + 1.4f * r.nextFloat()) : 0));
    }

    private static AABB shape(ClientLevel level, BlockState s, BlockPos p) {
        if (s.getBlock() instanceof LiquidBlock) return new AABB(p.getX(), p.getY(), p.getZ(), p.getX() + 1, p.getY() + 0.9, p.getZ() + 1).inflate(0.012);
        var v = s.getShape(level, p);
        return (v.isEmpty() ? new AABB(BlockPos.ZERO) : v.bounds()).move(p).inflate(0.012);
    }

    void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null || over() || !ready.isDone()) return;
        if (began < 0) began = ClientBook.ticks;
        long now = ClientBook.ticks - began;
        int before = sides.size();
        var q = new BlockPos.MutableBlockPos();
        // Found just before the wave is there: by then the last blocks have landed here too, and a big work takes no longer in any frame than a small one.
        for (; looked < places.length && when[looked] <= now + 3; looked++) look(level, places[looked], q);
        // The oldest light is the faintest: when there is too much of it, nobody sees that it is gone.
        while (gone < sides.size() && (now - sides.get(gone).at > RUNE || sides.size() - gone > LIT)) gone++;
        int fresh = sides.size() - before;
        if (fresh == 0) return;
        var r = level.random;
        for (int i = 0; i < 9; i++) if (Flight.wanted(0.7f)) { // sparks jump off where the wave is
            var s = sides.get(before + r.nextInt(fresh));
            var n = s.face.getNormal();
            level.addParticle(ModRegistry.SPARK.get(), s.middle.x + (r.nextDouble() - 0.5) * 0.7, s.middle.y, s.middle.z + (r.nextDouble() - 0.5) * 0.7, n.getX() * 0.09, 0.05 + n.getY() * 0.09 + r.nextDouble() * 0.06, n.getZ() * 0.09);
        }
        for (int i = 0; i < 2 && comets.size() < COMETS; i++) if (Flight.wanted(homeward / 2)) {
            var s = sides.get(before + r.nextInt(fresh));
            comets.add(new Comet(s.middle, s.at + 7 + r.nextInt(5), r.nextInt(3) == 0 ? Light.GLYPH + r.nextInt(16) : -1, 1.5 + 3 * r.nextDouble()));
        }
    }

    // ---- drawing

    /** Where two sides of a box meet, from one end to the other, and moved away from it. */
    private static Vec3 corner(AABB b, Direction one, Direction two, boolean end, double out) {
        double x = end ? b.maxX : b.minX, y = end ? b.maxY : b.minY, z = end ? b.maxZ : b.minZ;
        for (int i = 0; i < 2; i++)
            switch (i == 0 ? one : two) {
                case WEST -> x = b.minX - out;
                case EAST -> x = b.maxX + out;
                case DOWN -> y = b.minY - out;
                case UP -> y = b.maxY + out;
                case NORTH -> z = b.minZ - out;
                case SOUTH -> z = b.maxZ + out;
            }
        return new Vec3(x, y, z);
    }

    /** How high the light over an edge is there. The same for the block beside it, so that it is one curtain. */
    private double rise(Vec3 p, float now) {
        return high * (0.62 + 0.38 * Math.sin(p.x * 0.9 + now * 0.11) * Math.cos(p.z * 0.8 - now * 0.09));
    }

    /** The wave, that many ticks after its front: almost white, then gold, then nothing. */
    private static int glow(float age, float strength) {
        if (age <= 0 || age >= SIDE) return EMBER;
        float k = age / SIDE, in = Math.min(1, age / 2.5f);
        return Light.fade(Light.mix(Light.PALE, EMBER, Math.min(1, k * 2.6f)), strength * in * in * (1 - k) * (1 - k));
    }

    void draw(float partial) {
        if (began < 0) return;
        float now = ClientBook.ticks - began + partial;
        var cam = Minecraft.getInstance().gameRenderer.getMainCamera();
        var eye = cam.getPosition();
        var ahead = cam.getLookVector();
        boolean steady = Config.STEADY_LIGHT.get();
        var c = new int[4];
        for (int i = gone; i < sides.size(); i++) {
            var s = sides.get(i);
            float age = now - s.at;
            double x = s.middle.x - eye.x, y = s.middle.y - eye.y, z = s.middle.z - eye.z, far = Math.sqrt(x * x + y * y + z * z);
            if (age < -4 || x * ahead.x + y * ahead.y + z * ahead.z < far * 0.25 - 3) continue; // out of the picture, however wide it is
            // Whoever stands beside it sees the stone through the light.
            float soft = (float) Mth.clamp((far - 0.6) / 7, 0.16, 1) * (steady ? 0.65f : 1);
            if (s.corners.length == 0) {
                if (age > 0 && age < EDGE) star(s.middle, s.up, age / EDGE, soft);
                continue;
            }
            var n = s.face.getNormal();
            boolean seen = n.getX() * x + n.getY() * y + n.getZ() * z < 0;
            if (seen && age < SIDE + 3) {
                for (int j = 0; j < 4; j++) c[j] = glow(now - s.ats[j], 0.85f * soft);
                Light.quad(Light.SOLID, s.corners[0], s.corners[1], s.corners[2], s.corners[3], c[0], c[1], c[2], c[3]);
                if (far < DETAIL) Light.quad(Light.FACE, s.corners[0], s.corners[1], s.corners[2], s.corners[3], c[0], c[1], c[2], c[3]);
            }
            if (age <= 0) continue;
            if (age < EDGE && s.edges != 0 && (seen || far < BEHIND)) edges(s, age / EDGE, Math.min(1, age / 2), now, soft);
            if (s.rune >= 0 && seen && age < RUNE) rune(s, age / RUNE, Math.min(1, age / 4), soft);
            if (s.up > 0 && age < EDGE) thread(s.middle, s.up, age / EDGE, soft);
        }
        for (var o : comets) comet(o, now);
    }

    /** The drawing comes off: its edges light up, stay, and drift away from the stone; and over those of the tops light stands like a curtain. */
    private void edges(Side s, float k, float in, float now, float soft) {
        double out = 0.45 * k * k;
        int argb = Light.fade(Light.mix(Light.PALE, Light.GOLD, Math.min(1, k * 3)), in * (1 - k * k) * soft);
        for (var d : Direction.values()) {
            if ((s.edges & 1 << d.ordinal()) == 0) continue;
            Vec3 a = corner(s.box, s.face, d, false, out), b = corner(s.box, s.face, d, true, out);
            Light.line(a, b, 0.075f * (1 - 0.6f * k), argb);
            if (s.face != Direction.UP && d != Direction.UP || k > 0.95f) continue;
            float g = Mth.sqrt(Math.min(1, k * 2.2f));
            double lean = 0.16 * g;
            var n = (d == Direction.UP ? s.face : d).getNormal();
            Vec3 c = a.add(n.getX() * lean, rise(a, now) * g, n.getZ() * lean), e = b.add(n.getX() * lean, rise(b, now) * g, n.getZ() * lean);
            Light.quad(Light.SOLID, c, e, b, a, Light.fade(Light.GOLD, 0), Light.fade(Light.GOLD, 0.55f * in * (1 - k) * (1 - k) * soft));
        }
    }

    /** It lights up on the stone, and lets go of it. */
    private static void rune(Side s, float k, float in, float soft) {
        float lit = in * (1 - Mth.square(Math.max(0, k - 0.45f) / 0.55f));
        var n = s.face.getNormal();
        double out = 0.1 + 0.5 * k * k;
        var b = s.box.deflate(0.06).move(n.getX() * out, n.getY() * out, n.getZ() * out);
        Light.side(b.inflate(0.45 * (1 - Math.abs(n.getX())), 0.45 * (1 - Math.abs(n.getY())), 0.45 * (1 - Math.abs(n.getZ()))), s.face, Light.DOT, Light.fade(EMBER, 0.75f * lit * soft));
        Light.side(b, s.face, s.rune, Light.fade(Light.PALE, lit * Math.min(1, soft * 1.6f)));
    }

    /** What stood ready in the stone goes up. */
    private static void thread(Vec3 foot, float up, float k, float soft) {
        float g = Mth.sqrt(k);
        var tip = foot.add(0, up * g * 1.5, 0);
        Light.line(foot.add(0, up * k * k * 1.5, 0), tip, 0.07f * (1 - k) + 0.015f, Light.fade(Light.GOLD, 0.85f * (1 - k) * soft));
        Light.billboard(tip, 0.42f, 0, Light.DOT, Light.fade(EMBER, 0.8f * (1 - k) * soft));
        Light.billboard(tip, 0.17f * (1 - 0.5f * k), k * 3, Light.GEM, Light.fade(Light.PALE, (1 - k) * soft));
    }

    private static void star(Vec3 at, float up, float k, float soft) {
        float lit = Math.min(1, k * 8) * (1 - k) * soft;
        var p = at.add(0, 0.1 + up * k, 0);
        Light.billboard(p, 0.5f, 0, Light.DOT, Light.fade(EMBER, 0.8f * lit));
        Light.billboard(p, 0.2f, k * 2, Light.GEM, Light.fade(Light.PALE, lit));
    }

    /** Up from the stone, and in a bow to the book. */
    private static Vec3 bow(Comet c, Vec3 to, float k) {
        return c.from.lerp(to, k * k * (2 - k)).add(0, Math.sin(Math.PI * k) * c.bend, 0);
    }

    /** Light that goes home. */
    private void comet(Comet c, float now) {
        float k = (now - c.at) / HOME;
        if (k <= 0 || k > 1.3f) return;
        var to = Floating.homeOf(entity, home.add(0, 2, 0));
        if (k >= 1) { // it is in the book, which shows it
            Light.billboard(to, 0.34f, 0, Light.DOT, Light.fade(Light.GOLD, 0.5f * (1.3f - k) / 0.3f));
            return;
        }
        float lit = Math.min(1, k * 6);
        var at = bow(c, to, k);
        float size = (float) Mth.clamp(Light.far(at) / 9, 0.12, 1); // small beside the eye, or it would be a lamp in the face
        var from = at;
        for (int i = 1; i <= 9 && k - i * 0.02f > 0; i++) {
            var b = bow(c, to, k - i * 0.02f);
            Light.line(from, b, 0.1f * size * (1 - i / 10f), Light.fade(Light.GOLD, 0.8f * lit * (1 - i / 10f)));
            from = b;
        }
        Light.billboard(at, 0.52f * size, 0, Light.DOT, Light.fade(Light.GOLD, 0.7f * lit));
        Light.billboard(at, (c.rune < 0 ? 0.13f : 0.3f) * size, c.rune < 0 ? k * 5 : 0, c.rune < 0 ? Light.GEM : c.rune, Light.fade(Light.PALE, lit));
    }
}
