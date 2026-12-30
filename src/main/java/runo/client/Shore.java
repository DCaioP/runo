package runo.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.book.Page;
import runo.core.Flip;
import runo.core.Lake;
import runo.core.Op;
import runo.core.Tide;
import runo.core.View;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * The Tide in the hand: first the lake, then the height. The water that is pointed at lights up, all of it; pulled, it comes up or goes down. Where it goes on into
 * the sea, a fence is shown before anything is drawn, and the other button draws the line where it should be instead.
 */
final class Shore {
    /** What is worked out in one tick, in nanoseconds: the rest comes in the next ones, and until then the last one stays. */
    private static final long SLICE = 6_000_000;
    /** Ticks that the pointer rests before what is under it is looked at. */
    private static final int REST = 3;
    /** Ticks that it stays as it was seen while the pointer goes over it: somebody else may have changed the land since. */
    private static final int KEPT = 60;
    private static final int FENCE = 0xE8A25C;

    /** Whether a wall is built where the rim is too low. */
    static boolean walls;
    /** Where a lake was said to end: two points for each line. */
    private static final List<BlockPos> LINES = new ArrayList<>();
    /** The line that is being drawn. */
    @Nullable private static BlockPos from, to;

    /** All that the water is looked for by. */
    private record Asked(BlockPos at, int wide, @Nullable BoundingBox only, List<BlockPos> lines, @Nullable Flip flip, int side) {}

    @Nullable private static Asked asked, soon;
    private static long since, soonAt;
    /** The water here and, with a mirror, on its other sides; and how it would come to stand. */
    private static List<Tide.Basin> basins = List.of();
    private static List<Tide> tides = List.of();
    /** The water that is lit. */
    @Nullable private static Lake lake;
    private static double chosen = -10;
    private static Vec3 middle = Vec3.ZERO;
    /** The longest it took in one tick, in milliseconds, for the tests. */
    static double slowest;

    private Shore() {}

    static void forget() {
        asked = soon = null;
        basins = List.of();
        tides = List.of();
        lake = null;
        from = to = null;
    }

    // ---- what is pointed at

    /** Where the pointer meets the water, which the other tools look through; or null. Whoever is in it already looks at what is under it. */
    @Nullable
    static BlockHitResult touch(View v, BlockPos p, BlockState s, Vec3 eye, Vec3 end) {
        if (!Lake.isWet(s) || Lake.isWet(v.get(BlockPos.containing(eye)))) return null;
        return Shapes.box(0, 0, 0, 1, Lake.isWet(v.get(p.above())) ? 1 : 8 / 9.0, 1).clip(eye, end, p);
    }

    /** The place the water was looked at from, for as long as it is the same water: also with the button down, so that nothing is looked for twice. */
    static BlockPos still(BlockPos at) {
        return asked != null && since > ClientBook.changedAt && (Gesture.dragging() || ClientBook.ticks - since < KEPT) && asked.lines.equals(lines()) && basins.size() == 1 && basins.get(0).same(at) ? asked.at : at;
    }

    /** Blocks up, or down below zero. */
    static int by(Op op) {
        return op.alt() ? -op.amount() : op.amount();
    }

    /**
     * Works out what that would do, as far as there is time for in one tick. True once it is all known; until then what was shown before stays.
     *
     * @param held whether it is in the hand: then it is not waited for
     */
    static boolean ready(Op op, boolean held) {
        long began = System.nanoTime();
        boolean all = works(op, held, began);
        slowest = Math.max(slowest, (System.nanoTime() - began) / 1e6);
        return all;
    }

    private static boolean works(Op op, boolean held, long began) {
        var land = Gesture.view(op.a());
        var now = new Asked(op.a(), op.radius(), op.usesSelection() ? op.selection() : null, op.path(), Gesture.mirror(op.a()), ClientBook.side());
        if (!now.equals(asked) || since <= ClientBook.changedAt) {
            if (!held && from == null) {
                if (!now.equals(soon)) {
                    soon = now;
                    soonAt = ClientBook.ticks;
                    glimpse(op, land);
                }
                if (ClientBook.ticks - soonAt < REST) return false;
            }
            var all = new ArrayList<Tide.Basin>();
            all.add(basin(land, now));
            if (now.flip != null) for (var i : now.flip.images()) all.add(basin(land.flipped(i), now));
            basins = all;
            asked = now;
            since = ClientBook.ticks;
        }
        var all = new ArrayList<Tide>();
        for (var b : basins) {
            var t = b.at(by(op), op.mode() == Tide.WALL, began + SLICE);
            if (t == null) return false;
            all.add(t);
        }
        tides = all;
        light(all.get(0).lake);
        return true;
    }

    private static Tide.Basin basin(View land, Asked a) {
        return new Tide.Basin(land, a.at, a.side, a.wide, a.only, a.lines);
    }

    /** Over open water the round piece goes along with the pointer; whether there is anything better to close it is seen when that rests. */
    private static void glimpse(Op op, View land) {
        if (!sized() || !Lake.isWet(land.get(op.a())) || op.usesSelection()) return;
        lake = Lake.round(land, op.a(), ClientBook.side(), op.radius());
    }

    private static void light(@Nullable Lake now) {
        var aim = Gesture.aim;
        if (now != null && aim != null && !Gesture.dragging() && from == null && (lake == null || !lake.has(aim.getBlockPos().getX(), aim.getBlockPos().getZ()) || lake.level != now.level)) {
            chosen = Light.time();
            middle = aim.getLocation();
        }
        lake = now;
    }

    /** What is worked out for each side of the mirror, this one first. */
    static List<Tide> tides() {
        return tides;
    }

    /** Whether the size of the piece says anything: only where nothing else ends it. */
    static boolean sized() {
        return lake != null && lake.end == Lake.End.ROUND;
    }

    // ---- the line that ends it

    /** All of them, and the one that is being drawn. */
    static List<BlockPos> lines() {
        if (from == null || to == null || from.equals(to)) return List.copyOf(LINES);
        var all = new ArrayList<>(LINES);
        all.add(from);
        all.add(to);
        return List.copyOf(all.size() > Op.MAX_PATH ? all.subList(all.size() - Op.MAX_PATH, all.size()) : all);
    }

    /** The attack button went down over water that is not drawn: a line begins there. */
    static boolean hit() {
        var aim = Gesture.aim;
        if (aim == null || Gesture.dragging()) return false;
        var land = Gesture.view(aim.getBlockPos());
        if (!Lake.isWet(land.get(aim.getBlockPos())) || Lake.isWet(land.get(aim.getBlockPos().above()))) return false;
        from = to = aim.getBlockPos().immutable();
        Motion.did(Motion.Act.HIT, LINES.isEmpty() ? 1 : -1);
        return true;
    }

    static void tick(@Nullable Page p, boolean down) {
        if (p != Page.TIDE) {
            if (asked != null || lake != null || !LINES.isEmpty()) {
                forget();
                LINES.clear();
            }
            return;
        }
        if (Gesture.aim == null && !Gesture.dragging() && from == null) lake = null;
        if (from == null) return;
        if (Gesture.aim != null) {
            var at = Gesture.aim.getBlockPos().atY(from.getY());
            int far = ClientBook.side();
            to = new BlockPos(Mth.clamp(at.getX(), from.getX() - far, from.getX() + far), at.getY(), Mth.clamp(at.getZ(), from.getZ() - far, from.getZ() + far));
        }
        if (down) return;
        if (from.distManhattan(to) < 2) { // a click: whatever was drawn goes
            if (!LINES.isEmpty()) Chime.note(2, 0.5f);
            LINES.clear();
        } else {
            LINES.add(from);
            LINES.add(to);
            while (LINES.size() > Op.MAX_PATH) LINES.subList(0, 2).clear();
            Chime.note(6, 0.5f);
        }
        from = to = null;
    }

    // ---- what is said about it

    /** How large it is and how high it stands; or what becomes of it. */
    @Nullable
    static Component says() {
        var t = Gesture.tide;
        int n = Gesture.ghost.size();
        if (t == null || n == 0 && t.lake != null) {
            if (lake == null) return null;
            return Component.translatable("runo.hud.tide.lake", lake.x1 - lake.x0 + 1, lake.z1 - lake.z0 + 1).append(gray("  y " + lake.level));
        }
        if (n == 0) return Component.translatable(t.surface.isEmpty() ? "runo.hud.tide.none" : "runo.hud.tide.same");
        int up = t.level - t.base;
        var c = up == 0 ? Component.empty() : Component.literal((up > 0 ? "+" : "−") + Math.abs(up) + "  ").withStyle(ChatFormatting.GOLD);
        c = Component.empty().append(c).append(Component.translatable(t.falls ? "runo.hud.tide.fall" : "runo.hud.tide.fill", t.level)).append("  ")
                .append(Component.translatable("runo.hud.pull", Hud.number(n)).withStyle(n > ClientBook.most() ? ChatFormatting.RED : ChatFormatting.GRAY));
        return t.dam.isEmpty() ? c : c.append("  ").append(Component.translatable(t.falls || lake != null && lake.goesOn() && !walls ? "runo.hud.tide.fence" : "runo.hud.tide.wall", Hud.number(t.dam.size())).withStyle(s -> s.withColor(FENCE)));
    }

    private static Component gray(String s) {
        return Component.literal(s).withStyle(ChatFormatting.GRAY);
    }

    /** Whether the water itself is pointed at, and not the bank beside it. */
    static boolean wet() {
        var at = Gesture.aim == null ? null : Gesture.aim.getBlockPos();
        return at != null && lake != null && at.getY() == lake.level && lake.has(at.getX(), at.getZ());
    }

    static boolean lined() {
        return !LINES.isEmpty();
    }

    private static boolean drawing() {
        return from != null && to != null && !from.equals(to);
    }

    /** Whether it stands at the brim, and more was asked for. */
    private static boolean full() {
        var t = Gesture.tide;
        return t != null && !t.far && !t.much && t.gate != null && t.level < t.asked && !t.surface.isEmpty();
    }

    /** Why it is only that, or null when there is nothing to explain. */
    @Nullable
    static Component why() {
        var t = Gesture.tide;
        if (drawing()) return Component.translatable(lake != null && lake.loose ? "runo.hud.tide.loose" : "runo.hud.tide.line");
        if (t != null && t.far) return Component.translatable("runo.hud.tide.far");
        if (t != null && t.much) return Component.translatable("runo.hud.tide.much");
        if (full()) return Component.translatable("runo.hud.tide.gate");
        if (lake == null || !lake.goesOn() || lake.end == Lake.End.DRAWN) return null;
        if (lake.loose) return Component.translatable("runo.hud.tide.loose");
        return lake.end == Lake.End.ROUND ? Component.translatable("runo.hud.tide.round", asked == null ? Gesture.size(Page.TIDE) : asked.wide) : Component.translatable("runo.hud.tide." + lake.end.name().toLowerCase(java.util.Locale.ROOT));
    }

    /** What can be done about it. */
    static List<Hints.Row> does() {
        if (drawing()) return List.of();
        if (full()) return walls ? List.of() : List.of(Hints.named("dam", Cue.of(Keys.MODE, Cue.How.CLICK), "runo.mode.tide.1"));
        if (lake == null || lake.end == Lake.End.DRAWN || !Config.HINTS.get() || Gesture.dragging()) return List.of();
        if (lake.end == Lake.End.ROUND) return List.of(new Hints.Row("size", Cue.wheel().sneaking()), new Hints.Row("lake_end", Cue.hit(Cue.How.DRAG)));
        return Gesture.ghost.isEmpty() ? List.of(new Hints.Row("height", Cue.use(Cue.How.BOTH))) : List.of();
    }

    // ---- light

    /** What was drawn of it last: how the water meets the land, and the outside of the fence. */
    @Nullable private static Object edgeOf, wallOf;
    private static List<Vec3> edge = List.of();
    /** All of its face, in as few pieces as its rows allow: a chosen lake shines, and is not only drawn around. */
    private static List<Vec3> skin = List.of();
    private static final List<Vec3> WALL = new ArrayList<>();

    static void draw(int rgb, float shown) {
        boolean on = Gesture.dragging() && Gesture.start() != null;
        var at = on ? Gesture.start() : Gesture.aim == null ? null : Gesture.aim.getBlockPos();
        if (at == null) return;
        var t = Gesture.tide;
        boolean moves = t != null && !Gesture.ghost.isEmpty();
        double now = Light.time();
        boolean wet = lake != null && at.getY() == lake.level && lake.has(at.getX(), at.getZ());
        double top = at.getY() + (wet ? 0.93 : 1.04);
        if (from == null) Light.flat(new Vec3(at.getX() + 0.5, top, at.getZ() + 0.5), 0.6f, (float) now * 0.7f, Light.GLYPH + Page.TIDE.ordinal(), Light.fade(Light.PALE, 0.8f * shown));
        if (on && t != null && t.level != t.base) {
            var foot = new Vec3(at.getX() + 0.5, t.base + (wet ? 0.93 : 1), at.getZ() + 0.5);
            Light.through(() -> WorldView.ruler(foot, new Vec3(0, t.level > t.base ? 1 : -1, 0), Math.abs(t.level - t.base), rgb, shown));
        }
        if (moves) {
            if (edgeOf != t) {
                edgeOf = t;
                edge = edge(t.surface, t.falls ? t.level + 1.04 : t.level + 0.93);
            }
        } else if (lake != null && edgeOf != lake) {
            edgeOf = lake;
            edge = edge(lake.face, lake.level + 0.93);
            skin = skin(lake.face, lake.level + 0.91);
        }
        if (moves || lake != null) {
            if (moves && t.falls) Light.through(() -> edge(rgb, now, shown));
            else edge(rgb, now, shown);
        }
        if (!moves && lake != null) {
            int lit = Light.fade(Light.mix(rgb, Light.PALE, 0.35f), (0.13f + 0.05f * Light.pulse(1.6, 0)) * shown);
            for (int i = 0; i + 3 < skin.size(); i += 4) Light.quad(Light.SOLID, skin.get(i), skin.get(i + 1), skin.get(i + 2), skin.get(i + 3), lit);
            ripple(rgb, now, shown);
        }
        fence(moves ? t : null, now, shown);
        for (int i = 0; i + 1 < LINES.size(); i += 2) line(LINES.get(i), LINES.get(i + 1), shown);
        if (from != null && to != null) line(from, to, shown);
        if (t != null && t.gate != null && t.level < t.asked) gate(t.gate, rgb, now, shown);
    }

    private static void edge(int rgb, double now, float shown) {
        for (int i = 0; i + 1 < edge.size(); i += 2) {
            var a = edge.get(i);
            float wave = Config.STEADY_LIGHT.get() ? 0.3f : (float) Math.pow(0.5 + 0.5 * Math.cos((a.x + a.z) * 0.22 - now * 1.6), 4);
            float wide = Mth.clamp((float) Light.far(a) * 0.006f, 0.08f, 0.3f); // a thin line would be lost on the far side
            Light.line(a, edge.get(i + 1), wide * (1 + 0.6f * wave), Light.fade(Light.mix(rgb, Light.PALE, wave), (0.75f + 0.25f * wave) * shown));
        }
    }

    private static List<Vec3> skin(it.unimi.dsi.fastutil.longs.LongOpenHashSet face, double y) {
        var all = new ArrayList<Vec3>();
        for (long k : face) {
            if (face.contains(BlockPos.offset(k, Direction.WEST))) continue; // another one has it
            int n = 1;
            for (long q = BlockPos.offset(k, Direction.EAST); face.contains(q); q = BlockPos.offset(q, Direction.EAST)) n++;
            double x = BlockPos.getX(k), z = BlockPos.getZ(k);
            all.add(new Vec3(x, y, z));
            all.add(new Vec3(x + n, y, z));
            all.add(new Vec3(x + n, y, z + 1));
            all.add(new Vec3(x, y, z + 1));
            if (all.size() >= 4000) return all;
        }
        return all;
    }

    /** One ring over its face, from where it was touched to the shore, when it is chosen. */
    private static void ripple(int rgb, double now, float shown) {
        double far = (now - chosen) * 26, y = lake.level + 0.92;
        if (far < 0 || far > 44 || Config.STEADY_LIGHT.get()) return;
        float a = 0.42f * (float) (1 - far / 44) * shown;
        for (long k : lake.face) {
            double x = BlockPos.getX(k) + 0.5 - middle.x, z = BlockPos.getZ(k) + 0.5 - middle.z, d = Math.abs(Math.sqrt(x * x + z * z) - far);
            if (d < 2) Light.flat(new Vec3(BlockPos.getX(k) + 0.5, y, BlockPos.getZ(k) + 0.5), 0.5f, 0, Light.SOLID, Light.fade(Light.mix(rgb, Light.PALE, 0.5f), a * (float) (1 - d / 2)));
        }
    }

    /** Where the fence would stand, in a colour of its own: a strip over the water before anything is pulled, and then all of it. */
    private static void fence(@Nullable Tide t, double now, float shown) {
        Object of = t != null ? t : lake;
        if (of == null) return;
        if (of != wallOf) {
            wallOf = of;
            WALL.clear();
            if (t != null) sides(t);
            else for (long k : lake.fence) top(BlockPos.getX(k), lake.level + 0.94, BlockPos.getZ(k));
        }
        float beat = Light.pulse(2.4, 0);
        for (int i = 0; i + 3 < WALL.size(); i += 4) Light.quad(Light.SOLID, WALL.get(i), WALL.get(i + 1), WALL.get(i + 2), WALL.get(i + 3), Light.fade(FENCE, (t == null ? 0.42f + 0.16f * beat : 0.24f + 0.08f * beat) * shown));
    }

    private static void top(double x, double y, double z) {
        WALL.add(new Vec3(x, y, z));
        WALL.add(new Vec3(x + 1, y, z));
        WALL.add(new Vec3(x + 1, y, z + 1));
        WALL.add(new Vec3(x, y, z + 1));
    }

    /** The outside of what is built, column by column. */
    private static void sides(Tide t) {
        var columns = new LinkedHashMap<Long, int[]>();
        for (long k : t.dam) {
            int y = BlockPos.getY(k);
            var c = columns.computeIfAbsent(BlockPos.asLong(BlockPos.getX(k), 0, BlockPos.getZ(k)), q -> new int[]{y, y});
            c[0] = Math.min(c[0], y);
            c[1] = Math.max(c[1], y);
        }
        double o = 0.01;
        for (var e : columns.entrySet()) {
            if (WALL.size() > 12_000) return;
            long k = e.getKey();
            double x = BlockPos.getX(k), z = BlockPos.getZ(k), y0 = e.getValue()[0], y1 = e.getValue()[1] + 1;
            top(x, y1 + o, z);
            for (var d : Direction.Plane.HORIZONTAL) {
                var n = columns.get(BlockPos.offset(k, d));
                if (n != null && n[0] <= y0 && n[1] + 1 >= y1) continue;
                boolean ew = d.getAxis() == Direction.Axis.X;
                double ax = ew ? x + (d == Direction.EAST ? 1 + o : -o) : x, az = ew ? z : z + (d == Direction.SOUTH ? 1 + o : -o), bx = ew ? ax : x + 1, bz = ew ? z + 1 : az;
                WALL.add(new Vec3(ax, y1, az));
                WALL.add(new Vec3(bx, y1, bz));
                WALL.add(new Vec3(bx, y0, bz));
                WALL.add(new Vec3(ax, y0, az));
            }
        }
    }

    private static void line(BlockPos a, BlockPos b, float shown) {
        var p = new Vec3(a.getX() + 0.5, a.getY() + 1.05, a.getZ() + 0.5);
        var q = new Vec3(b.getX() + 0.5, b.getY() + 1.05, b.getZ() + 0.5);
        Light.line(p, q, 0.08f, Light.fade(FENCE, 0.95f * shown));
        for (var e : List.of(p, q)) {
            Light.billboard(e, 0.3f, (float) Light.time(), Light.GEM, Light.fade(Light.PALE, shown));
            Light.billboard(e, 0.7f, 0, Light.DOT, Light.fade(FENCE, 0.5f * shown));
        }
    }

    /** Where it would run out. */
    private static void gate(BlockPos at, int rgb, double now, float shown) {
        var gate = Vec3.atCenterOf(at);
        float beat = Light.pulse(4, 0);
        Light.billboard(gate, 0.5f + 0.1f * beat, (float) now, Light.GEM, Light.fade(Light.GOLD, shown));
        Light.billboard(gate, 1.3f, 0, Light.DOT, Light.fade(Light.GOLD, (0.35f + 0.2f * beat) * shown));
        for (int i = 0; i < 4; i++) { // and drops that do run out
            double c = (now * 0.8 + i / 4.0) % 1;
            Light.billboard(gate.add(0.35 * Math.cos(i * 2.4) * c, 0.3 - 1.5 * c * c, 0.35 * Math.sin(i * 2.4) * c), 0.14f, 0, Light.DOT, Light.fade(rgb, (float) (1 - c) * shown));
        }
    }

    /** The edges of the water at its height, each run of them cut into pieces short enough for the light to go along it. */
    private static List<Vec3> edge(it.unimi.dsi.fastutil.longs.LongOpenHashSet face, double y) {
        var all = new ArrayList<Vec3>();
        for (long k : face)
            for (var d : Direction.Plane.HORIZONTAL) {
                if (face.contains(BlockPos.offset(k, d))) continue;
                var along = d.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
                int at = along == Direction.EAST ? BlockPos.getX(k) : BlockPos.getZ(k);
                long before = BlockPos.offset(k, along.getOpposite());
                if (Math.floorMod(at, 4) != 0 && face.contains(before) && !face.contains(BlockPos.offset(before, d))) continue; // another one has it
                int n = 1;
                for (long q = BlockPos.offset(k, along); Math.floorMod(at + n, 4) != 0 && face.contains(q) && !face.contains(BlockPos.offset(q, d)); q = BlockPos.offset(q, along)) n++;
                double x = BlockPos.getX(k) + (d == Direction.EAST ? 1 : 0), z = BlockPos.getZ(k) + (d == Direction.SOUTH ? 1 : 0);
                all.add(new Vec3(x, y, z));
                all.add(new Vec3(x + (along == Direction.EAST ? n : 0), y, z + (along == Direction.SOUTH ? n : 0)));
                if (all.size() >= 3000) return all;
            }
        return all;
    }
}
