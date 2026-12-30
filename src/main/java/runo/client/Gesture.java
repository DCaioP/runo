package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.block.MonolithBlock;
import runo.book.Page;
import runo.core.BlockMap;
import runo.core.Flip;
import runo.core.Grove;
import runo.core.HeightMath;
import runo.core.Line;
import runo.core.Mix;
import runo.core.Op;
import runo.core.Row;
import runo.core.Shape;
import runo.core.Terrain;
import runo.core.Tide;
import runo.core.View;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToServer;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** What the mouse is doing while the grimoire is open: where it points, what is being dragged, how it will look. */
final class Gesture {
    private static final Map<Page, Integer> SIZE = new EnumMap<>(Page.class);
    /** River without water, plate mirrored. */
    static boolean dry, mirror;
    /** What the pebble does: {@link Op#POLISH}, {@link Op#CARVE}, {@link Op#GROW} or {@link Op#CHIP}. */
    static int sculpt;
    /** How strong the wind blows, from 1 to {@link HeightMath#STRONGEST}. */
    static int wind = 3;
    /** Sprout and well move the whole face, and not only what the brush covers. */
    static boolean whole;
    /** What the compass draws, as in {@link Shape.Kind}; how tall each was made last, over what is natural to it; and where the other point is. */
    static int shape = Shape.Kind.TOWER.ordinal();
    private static final int[] TALL = {0, 4, 1, 4, 1, 6, 0, 0, 0, 0};
    /** How thick the outside of each is; 0 is full, as floors are for most. */
    private static final int[] THICK = {1, 1, 0, 1, 0, 1, 1, 1, 1, 1};
    /** How far over the paint, or under it, there may be a roof that hides it. */
    private static final int EAVES = 8;
    @Nullable private static BlockPos tip;
    /** The points the trail goes through so far; whether it is being drawn by hand, without letting go; and the middle of it, as it will be. */
    static final List<BlockPos> path = new java.util.ArrayList<>();
    private static boolean loose;
    /** How the trail goes on: on the ground, as a bridge or as a tunnel. */
    static int way;
    /** Whether the ramp goes in half steps. */
    static int ramp;
    /** How much is sown. */
    static int sown = Op.EVEN;
    static int rain = Op.SHOWER;
    /** Whether the plain makes one level of it, only takes away, only fills, or makes steps, and of how many blocks each. */
    static int plain;
    static final int[] STEPS = {2, 3, 4, 6};
    /** What the mountain is, and the way that was ahead when it was begun: it does not turn with the head while it is pulled up. */
    static int heap;
    @Nullable private static BlockPos ahead;

    /** The runes that raise with nothing inside, each of them as it was left. */
    private static final java.util.Set<Page> HOLLOW = java.util.EnumSet.noneOf(Page.class);
    /** How many blocks what is about to be drawn does without; and how many times that was made anew. */
    static int spared, previews;

    /** Whether it can be asked for: of whatever raises the land. */
    static boolean raises(@Nullable Page p) {
        return p == Page.PLAIN || p == Page.MOUNTAIN || p == Page.SPROUT;
    }

    static boolean hollow(@Nullable Page p) {
        return raises(p) && HOLLOW.contains(p);
    }

    static void hollow(Page p, boolean on) {
        if (!on) HOLLOW.remove(p);
        else if (HOLLOW.add(p)) Cavity.ask();
    }

    /** The way one looks, so many blocks on, over the ground. */
    static BlockPos ahead(BlockPos from) {
        if (pressing && ahead != null) return from.offset(ahead);
        double g = Math.toRadians(Minecraft.getInstance().player.getYRot());
        return from.offset((int) Math.round(-Math.sin(g) * 16), 0, (int) Math.round(Math.cos(g) * 16));
    }

    /** How the moss lays its mix; from which height to which, when it goes by height; and what was touched first. */
    static int moss;
    /** How much two blocks that follow each other run together, in a gradient: of the moss, and along a line. */
    static int blend = runo.core.Blend.PLAIN;
    static int[] range = {0, 0};
    @Nullable private static BlockPos rangeAt;
    private static long rangeWhen;
    @Nullable static BlockState touched;

    /** Looked at again as the pointer moves, and left alone while the button is down: one sweep has one foot and one top. */
    private static void survey() {
        if (ClientBook.page() != Page.MOSS || aim == null || pressing) return;
        var at = aim.getBlockPos();
        touched = seen(at);
        Masks.look(at, view(at));
        if (moss != Op.BY_HEIGHT || rangeAt != null && rangeAt.distManhattan(at) < 3 && ClientBook.ticks - rangeWhen < 20) return;
        rangeAt = at;
        rangeWhen = ClientBook.ticks;
        range = Op.range(view(at), at, ClientBook.selection());
    }

    /** Which block of the mix belongs where the pointer is, or -1. */
    static int band() {
        return moss == Op.MIXED || moss == Op.ONLY || moss == Op.FADE || aim == null || ClientBook.page() != Page.MOSS ? -1 : make(Page.MOSS, aim.getBlockPos(), aim.getBlockPos(), Direction.UP).band(view(aim.getBlockPos()), aim.getBlockPos());
    }

    /** Whether the moss paints from one place to another, and not wherever it passes. */
    static boolean fades() {
        return fades(ClientBook.page());
    }

    private static boolean fades(@Nullable Page p) {
        return p == Page.MOSS && moss == Op.FADE;
    }

    /** Whether that page draws from where the button went down to where it is let go. */
    private static boolean goes(Page p) {
        return p.dragsAlong() || fades(p);
    }

    /** More or less of it: true when there was any more to have. */
    static boolean blend(int by) {
        int was = blend;
        blend = Mth.clamp(blend + by, 1, runo.core.Blend.MOST);
        Chime.note(blend, 0.4f);
        return was != blend;
    }

    /** The way the tool in the hand is in, for the ones that show it. */
    static int posture() {
        return ClientBook.page() == Page.PLUMB ? fold : ClientBook.page() == Page.MOSS ? moss : ClientBook.page() == Page.PLAIN ? plain : ClientBook.page() == Page.MOUNTAIN ? heap : ClientBook.page() == Page.PLATE && grove > 0 ? 3 + grove : ClientBook.page() == Page.SLOPE ? ramp : ClientBook.page() == Page.TRAIL ? way : turn;
    }

    /** What the Plumb is: a plumb, a mirror, or two of them. */
    static int fold;

    /** The mirror as a click would stand it: along the way one looks, through the middle of the block, or between two when it is their edge that is pointed at. */
    @Nullable
    static Flip folded() {
        if (aim == null || fold == 0 || ClientBook.page() != Page.PLUMB) return null;
        var at = aim.getBlockPos();
        var on = aim.getLocation();
        var look = Minecraft.getInstance().player.getViewVector(1);
        boolean x = fold == 2 || Math.abs(look.z) >= Math.abs(look.x);
        return new Flip(2 * at.getX() + edge(on.x - at.getX()), 2 * at.getZ() + edge(on.z - at.getZ()), x, fold == 2 || !x);
    }

    private static int edge(double in) {
        return in < 0.25 ? -1 : in > 0.75 ? 1 : 0;
    }

    /** Whether a click there takes away the mirror that stands: it is the same one. */
    static boolean unfolds(@Nullable Flip f) {
        var now = ClientBook.flip();
        return f != null && now != null && f.x() == now.x() && f.z() == now.z() && (!f.x() || Math.abs(f.x2() - now.x2()) < 2) && (!f.z() || Math.abs(f.z2() - now.z2()) < 2);
    }

    /** The mirror, when what is drawn there has another side. */
    @Nullable
    static Flip mirror(@Nullable BlockPos at) {
        var f = ClientBook.flip();
        return f != null && at != null && f.near(at, ClientBook.side()) ? f : null;
    }

    private static void stand(@Nullable Flip f) {
        var at = f == null ? Minecraft.getInstance().player.blockPosition() : f.block(aim.getBlockPos().getY());
        Net.toServer(new ToServer.Point(ToServer.Use.MIRROR, at, Direction.UP, f == null ? 0 : f.bits()));
    }

    /** The seed is turned round, and cuts instead. */
    static boolean reaping() {
        return ClientBook.page() == Page.SEED && sown >= Op.MOW;
    }

    /** The tool in the hand has another side, and that is the one in use. */
    static boolean turned() {
        return ClientBook.page() == Page.PLUMB ? fold > 0 : ClientBook.page() == Page.SEED ? reaping() : ClientBook.page() == Page.TIDE ? tide != null && tide.falls : dry;
    }
    /** Where the water would come to from here, or null: see Shore. */
    @Nullable static Tide tide;
    private static long pressedAt;
    static List<Vec3> middle = List.of();
    /** The face that would move, or null: what it was worked out from, and when. */
    @Nullable static Side side;
    @Nullable private static Op sideOf;
    private static long sideWhen;
    static int turn;
    /** Height that counts as zero for the Plumb: under the feet, until another one is marked. */
    static int zero;
    /** Where it was marked: distances are counted from there. */
    @Nullable static BlockPos mark;

    /** The block pointed at, in the land as it is drawn. */
    @Nullable static BlockHitResult aim;
    private static boolean pressing, hitting;
    @Nullable private static BlockPos start;
    private static Direction face = Direction.UP;
    private static Vec3 grab = Vec3.ZERO;
    private static double pull;
    private static int wheel, id, wait;
    /** How far each tool was pulled the last time, and the farthest it went in this one: a click that pulls nothing does the last measure again. */
    private static final java.util.Map<Page, Integer> LAST = new java.util.EnumMap<>(Page.class);
    private static int farthest;
    @Nullable private static BlockPos lastDab;

    /** The attack button is taking back what was drawn; or it was let through and is mining, until it is let go. */
    private static boolean rubbing, mining;
    @Nullable private static BlockPos rub;
    private static Direction rubFace = Direction.UP;
    private static Vec3 rubFrom = Vec3.ZERO;

    /** The selection while it is being changed here, before the server knows. */
    @Nullable static BoundingBox box;
    @Nullable static Direction boxFace;
    private static double boxGrab;
    /** Where on the face it was taken. */
    private static Vec3 boxAt = Vec3.ZERO;
    @Nullable private static BoundingBox boxFrom;

    // ---- the preview
    @Nullable static Op op;
    static final BlockMap ghost = new BlockMap();
    static final Mesh ghostMesh = new Mesh(false);
    private static long letGo = -1;

    private Gesture() {}

    static void forget() {
        settle();
        mark = null;
        box = null;
        letGo = -1;
        Shore.forget();
        dropGhost();
        aim = null;
    }

    /** Whatever was being dragged is given up. */
    static void settle() {
        pressing = rubbing = false;
        boxFace = null;
        start = tip = null;
        Lines.settle();
        wheel = 0;
        path.clear();
        BENDS.clear();
        loose = false;
    }

    // ---- the line in the hand, whose settings are those of its page: see Lines

    /** How a page that draws lines is set. */
    record Set(int way, int shape, boolean dry, boolean led, int wider, int style, boolean fades, int blend, int[] tall, int[] thick, @Nullable Integer trail, @Nullable Integer river) {}

    static Set set() {
        return new Set(way, shape, dry, led, wider, Lines.style, Lines.fades, blend, TALL.clone(), THICK.clone(), SIZE.get(Page.TRAIL), SIZE.get(Page.RIVER));
    }

    static void set(Set s) {
        way = s.way;
        shape = s.shape;
        dry = s.dry;
        led = s.led;
        wider = s.wider;
        Lines.style = s.style;
        Lines.fades = s.fades;
        blend = s.blend;
        System.arraycopy(s.tall, 0, TALL, 0, TALL.length);
        System.arraycopy(s.thick, 0, THICK, 0, THICK.length);
        SIZE.put(Page.TRAIL, s.trail == null ? Page.TRAIL.size : s.trail);
        SIZE.put(Page.RIVER, s.river == null ? Page.RIVER.size : s.river);
    }

    /** As a line is that was drawn before. */
    static void set(Op o) {
        int by = o.alt() ? -o.amount() : o.amount();
        Lines.fades = o.line().mix() > 0;
        if (Lines.fades) blend = o.line().mix();
        switch (o.type()) {
            case TRAIL -> {
                way = o.mode();
                if (o.mold() == null) SIZE.put(Page.TRAIL, o.radius());
                else wider = o.radius();
                wheel = by;
            }
            case RIVER -> {
                dry = o.alt();
                SIZE.put(Page.RIVER, o.radius());
                wheel = o.amount() - 3;
            }
            default -> {
                shape = o.mode();
                THICK[shape] = o.radius();
                wheel = shape() == Shape.Kind.LINE || shape() == Shape.Kind.SHEET ? by : o.amount() - TALL[shape];
            }
        }
        middle = List.of(); // that is of what was there before
    }

    static int wheel() {
        return wheel;
    }

    static void wheel(int n) {
        wheel = n;
    }

    /** A gesture of its own: what is sent with the same number is one step to take back. */
    static int next() {
        return ++id;
    }

    /** What was in the hand is on its way: until it is there, what is seen is what was. */
    static void sent() {
        letGo = ClientBook.ticks;
    }

    static void settled() {
        start = tip = null;
        loose = false;
    }

    static void widen(Page p, int by) {
        if (p == Page.COMPASS) THICK[shape] = Mth.clamp(THICK[shape] + by, 1, p.max);
        else if (p == Page.TRAIL && ClientBook.mold() != null) wider = Mth.clamp(wider + by, 0, p.max);
        else SIZE.put(p, Mth.clamp(size(p) + by, p.min, p.max));
    }

    /** Where a point would be put: what a line of the compass touches is beside it, and the others are in it. */
    @Nullable
    static BlockPos place(@Nullable Page p) {
        return p == Page.TRAIL ? foot() : aim == null ? null : p == Page.COMPASS ? aim.getBlockPos().relative(aim.getDirection()) : aim.getBlockPos();
    }

    /** What is made of the settings there are, from one point to another. */
    static Op strung(BlockPos a, BlockPos b) {
        var p = ClientBook.page();
        if (p != Page.TRAIL) return make(p, a, b, inHand() ? Direction.UP : face);
        return new Op(Op.Type.TRAIL, a, b, Direction.UP, Math.abs(arch()), ClientBook.mold() == null ? size(Page.TRAIL) : wider, way, arch() < 0, null, ClientBook.book == null ? List.of() : ClientBook.book.palette(), false, List.of(), null, ClientBook.mold());
    }

    private static boolean inHand() {
        return Lines.inHand();
    }

    /** What the server would say to it, or null: what was marked with care is not lost for being too much. */
    @Nullable
    static net.minecraft.network.chat.Component refuses(Op o) {
        var got = cells(o, view(o.a()));
        var d = ClientBook.draftAt(o.a());
        var all = new BlockMap();
        all.lay(got);
        if (d != null) all.lay(d.map);
        var b = all.bounds();
        int side = ClientBook.side(), most = ClientBook.most();
        if (b != null && (b.getXSpan() > side || b.getZSpan() > side)) return net.minecraft.network.chat.Component.translatable("runo.say.too_wide", side, side);
        return all.built() > most ? net.minecraft.network.chat.Component.translatable("runo.say.too_many", String.format("%,d", most)) : null;
    }

    /** Whether the way the trail goes was set by the mold that was chosen, and not by hand: then the next mold may set it back. */
    static boolean led;
    /** How much wider than its mold the trail is, to each side. */
    static int wider;

    static int size(Page p) {
        if (p == Page.COMPASS) return THICK[shape];
        if (p == Page.TRAIL && ClientBook.mold() != null) return ClientBook.mold().half() + wider;
        int max = Math.min(p.max, (ClientBook.side() - 1) / 2);
        return Mth.clamp(SIZE.getOrDefault(p, p.size), p.min, Math.max(p.min, max));
    }

    static boolean whole(@Nullable Page p) {
        return whole && (p == Page.SPROUT || p == Page.WELL);
    }

    static boolean dragging() {
        return pressing;
    }

    /** Whether the tool is at work, one way or the other. */
    static boolean busy() {
        return pressing || rubbing || !path.isEmpty();
    }

    /** Whether a button is down on something: then the mode key has to wait. */
    static boolean handling() {
        return pressing || rubbing;
    }

    /** Where the drawing is being taken back, or null. */
    @Nullable
    static BlockPos rub() {
        return rubbing ? rub : null;
    }

    static Direction rubFace() {
        return rubFace;
    }

    @Nullable
    static BlockPos start() {
        return start;
    }

    static Direction face() {
        return face;
    }

    static Vec3 grab() {
        return grab;
    }

    /** Blocks pulled, pushed, raised or dug so far. */
    static int amount() {
        var p = ClientBook.page();
        if (p == Page.RIVER) return Mth.clamp(3 + wheel, 1, 12);
        if (p == Page.WIND) return wind;
        if (p == Page.PLAIN) return step(plain);
        if (p == Page.PEBBLE) return sculpt;
        if (p == Page.RAIN) return rain;
        if (fades(p)) return blend;
        if (p == Page.COMPASS) return Math.abs(tall());
        if (p == Page.TRAIL) return Math.abs(arch());
        if (p == Page.TIDE) return Math.min(Math.abs(raised()), Op.MAX_AMOUNT);
        if (p == null || !p.pulls()) return 0;
        return Mth.clamp((int) Math.round(p == Page.WELL ? -pull : pull) + wheel, 0, Op.MAX_AMOUNT);
    }

    /** How far the water is pulled up, or down below zero. */
    static int raised() {
        return start == null ? 0 : (int) Math.round(pull) + wheel; // the start is there until the letting go is done with
    }

    /** How high the steps of the plain are in that way of it, or 0 when it makes none. */
    static int step(int way) {
        return way < 3 ? 0 : STEPS[Math.min(way - 3, STEPS.length - 1)];
    }

    /** Where the river that is being drawn bends, between where it was begun and the pointer. */
    static final List<BlockPos> BENDS = new java.util.ArrayList<>();

    /** One more bend, or, on the last one again, one fewer. */
    private static void bend() {
        var at = aim.getBlockPos().immutable();
        var last = BENDS.isEmpty() ? start : BENDS.get(BENDS.size() - 1);
        if (flat(at, last) > 2) {
            if (BENDS.size() >= Op.MAX_PATH - 2) return;
            BENDS.add(at);
        } else if (!BENDS.isEmpty()) BENDS.remove(BENDS.size() - 1);
        Chime.note(Math.min(9, BENDS.size() + 2), 0.6f);
        Motion.did(Motion.Act.HIT, BENDS.size());
    }

    /** What a click that pulls nothing would do: the measure of the last time, or 0. */
    static int again(@Nullable Page p) {
        return p != null && p.pulls() && p != Page.TIDE ? LAST.getOrDefault(p, 0) : 0;
    }

    /** What the shape is made of, or would be if it began here. */
    static List<BlockState> stuff() {
        if (ClientBook.page() == Page.TRAIL && ClientBook.mold() != null) return ClientBook.mold().kinds().stream().limit(Mix.KINDS).map(net.minecraft.world.level.block.Block::defaultBlockState).toList();
        if (ClientBook.page() == Page.TRAIL) return ClientBook.book == null ? List.of() : Lines.own != null ? Lines.stuff() : way == Op.GROUND || path.isEmpty() ? ClientBook.book.palette() : Lines.op(null).stuff(view(path.get(0)));
        if (ClientBook.page() == Page.SLOPE) {
            var at = start != null ? start : aim == null ? null : aim.getBlockPos();
            return at == null || ClientBook.book == null ? List.of() : make(Page.SLOPE, at, at, Direction.UP).stuff(view(at));
        }
        if (Lines.own != null && !Lines.own.op().palette().isEmpty()) return Lines.stuff();
        var from = start != null ? start : aim == null ? null : aim.getBlockPos().relative(aim.getDirection());
        if (from == null || ClientBook.book == null) return List.of();
        return new Op(Op.Type.COMPASS, from, from, start != null ? face : aim.getDirection(), 0, 0, false, null, ClientBook.book.palette()).stuff(view(from));
    }

    static Shape.Kind shape() {
        return Shape.Kind.of(shape);
    }

    /** Layers of the shape being drawn. For a line, how far its middle is from straight, and below zero when it hangs. */
    static int tall() {
        var k = shape();
        if (k == Shape.Kind.LINE || k == Shape.Kind.SHEET) return Mth.clamp(wheel, -Op.MAX_AMOUNT, Op.MAX_AMOUNT);
        return Mth.clamp(Shape.natural(k, across()) + TALL[shape] + wheel, 1, Op.MAX_AMOUNT);
    }

    /** Blocks from the centre of the shape to its edge, or from one of its ends to the other. */
    static int across() {
        if (start == null || tip == null) return 0;
        int x = tip.getX() - start.getX(), z = tip.getZ() - start.getZ();
        return shape() == Shape.Kind.LINE || shape() == Shape.Kind.SHEET ? (int) Math.round(Math.sqrt(start.distSqr(tip))) : Shape.radius(x, z);
    }

    /** Where what is being drawn ends, for the runes that go from one place to another. */
    @Nullable
    static BlockPos end() {
        return ClientBook.page() == Page.COMPASS ? tip : aim == null ? null : aim.getBlockPos();
    }

    /** For the tool in the hand: how much is pulled, or how far apart its legs are. */
    static int pulled() {
        if (ClientBook.page() == Page.PLATE) return laying() ? spots.size() : grove > 0 ? 4 : 1;
        return ClientBook.page() == Page.COMPASS ? pressing ? Math.min(across(), 100) : 0 : amount();
    }

    /** How steep the ramp being drawn is, in degrees. */
    static int steep() {
        if (start == null || aim == null || aim.getBlockPos().equals(start)) return 4;
        var b = aim.getBlockPos();
        double run = Math.max(0.5, Math.hypot(b.getX() - start.getX(), b.getZ() - start.getZ()));
        return (int) Mth.clamp(Math.toDegrees(Math.atan2(Math.abs(b.getY() - start.getY()), run)), 2, 85);
    }

    // ---- where it points

    static void look(float partial) {
        var mc = Minecraft.getInstance();
        aim = null;
        if (mc.player == null || mc.level == null || !ClientBook.open()) return;
        var from = mc.player.getEyePosition(partial);
        var dir = mc.player.getViewVector(partial);
        aim = trace(view(mc.player.blockPosition()), from, from.add(dir.scale(Config.REACH.get())), ClientBook.page() == Page.LINK);
        if (mark == null) zero = mc.player.getBlockY() - 1;
    }

    @Nullable
    private static BlockHitResult trace(View view, Vec3 from, Vec3 to, boolean raw) {
        return BlockGetter.traverseBlocks(from, to, view, (v, p) -> {
            BlockState s = raw ? v.now(p.getX(), p.getY(), p.getZ()) : v.get(p);
            var wet = ClientBook.page() == Page.TIDE ? Shore.touch(v, p, s, from, to) : null;
            if (wet != null) return wet;
            if (s.isAir() || s.canBeReplaced() || !raw && Terrain.isGrowth(s) && !s.canOcclude() && !s.is(net.minecraft.tags.BlockTags.LEAVES)) return null;
            var hit = v.level.clipWithInteractionOverride(from, to, p, s.getShape(v.level, p), s);
            if (hit == null && s.getShape(v.level, p).isEmpty()) hit = net.minecraft.world.phys.shapes.Shapes.block().clip(from, to, p);
            return hit;
        }, v -> null);
    }

    static View view(BlockPos at) {
        return ClientBook.view(at);
    }

    // ---- buttons

    /** The use button went down. True when the page took it. */
    static boolean use() {
        var mc = Minecraft.getInstance();
        var p = ClientBook.page();
        if (p == null || mc.level == null) return false;
        if (pressing) return true;
        // A monolith in reach is touched as always: that is how a draft is handed over.
        if (mc.hitResult instanceof BlockHitResult h && h.getType() == HitResult.Type.BLOCK && mc.level.getBlockState(h.getBlockPos()).getBlock() instanceof MonolithBlock) return false;
        if (Lines.press(p)) {
            pressing = true;
            start = null;
            mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            Motion.did(Motion.Act.USE);
            ClientBook.shown();
            return true;
        }
        if (aim == null) return p != Page.PLUMB;
        var at = aim.getBlockPos();
        switch (p) {
            case PLUMB -> {
                var f = folded();
                if (f != null) stand(unfolds(f) ? null : f);
                else {
                    mark = at.equals(mark) ? null : at.immutable(); // once more on the same place, and it is gone
                    zero = at.getY();
                }
            }
            case PLATE -> {
                if (sowing()) {
                    pressing = true;
                    start = at;
                    lastDab = null;
                    id++;
                } else if (ClientBook.plan.isEmpty() || ClientBook.planMoves) Net.toServer(new ToServer.Point(ToServer.Use.PASTE, pasteAt(), aim.getDirection(), turn | (mirror ? 4 : 0)));
                else { // from here to wherever the button is let go
                    pressing = true;
                    start = pasteAt();
                    face = aim.getDirection();
                    row = null;
                    spots = List.of();
                }
            }
            case LINK -> Net.toServer(new ToServer.Point(ToServer.Use.LINK, at, aim.getDirection(), 0));
            default -> {
                ahead = ahead(BlockPos.ZERO);
                survey(); // of what is pointed at now, and not a moment ago
                Deed.forget();
                pressing = true;
                start = at;
                face = aim.getDirection();
                grab = aim.getLocation();
                pull = 0;
                farthest = 0;
                BENDS.clear();
                if (path.isEmpty() && p != Page.TRAIL) wheel = 0;
                wait = 0;
                lastDab = null;
                id++;
                if (p == Page.MOUNTAIN || p == Page.TIDE) face = Direction.UP;
                if (p == Page.COMPASS) tip = start = at.relative(face); // a shape stands on what was touched
                if (p == Page.TRAIL) mark(foot());
                else if (!path.isEmpty() && !Lines.waits()) { // one more point, that goes with the pointer until the button is up
                    var to = place(p);
                    start = tip = null;
                    if (!to.equals(path.get(path.size() - 1))) Lines.addAndHold(to);
                }
            }
        }
        if (p == Page.PLUMB || p == Page.PLATE && !pressing || p == Page.LINK) {
            pressing = true; // one click, one action
            start = null;
        }
        mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        Motion.did(Motion.Act.USE);
        ClientBook.shown();
        return true;
    }

    /** The attack button went down. True when the page took it; anything else mines as usual. */
    static boolean hit() {
        var mc = Minecraft.getInstance();
        var p = ClientBook.page();
        if (p == null || mc.player == null) return false;
        if (rubbing || hitting) return true;
        if (p == Page.RIVER && pressing && start != null) {
            hitting = true;
            if (aim != null) bend();
            return true;
        }
        if (Lines.strung(p) && !mining && Lines.hit(p)) {
            hitting = true;
            Motion.did(Motion.Act.HIT, -1);
            return true;
        }
        if (p == Page.PLUMB && fold > 0 && ClientBook.flip() != null) {
            hitting = true;
            Motion.did(Motion.Act.HIT, -1);
            stand(null);
            return true;
        }
        if (!mining && rub(p)) return true;
        if (p == Page.TIDE && !mining && Shore.hit()) return hitting = true;
        if (p != Page.STAKE && !mixes(p) && p != Page.PLATE) {
            mining = true;
            return false;
        }
        hitting = true;
        Motion.did(Motion.Act.HIT);
        boolean sneak = mc.player.isShiftKeyDown();
        if (p == Page.STAKE) {
            if (sneak) Net.toServer(new ToServer.Select(null));
            else grabFace();
        } else if (mixes(p)) {
            if (sneak) ClientBook.act(ToServer.Action.PALETTE_CLEAR);
            else {
                var at = picks(p);
                if (at != null && !Deed.again(at, rubber(p)) && !near(p)) Net.toServer(new ToServer.Point(ToServer.Use.PICK, at, Direction.UP, 0));
            }
        } else Net.toServer(new ToServer.Point(sneak ? ToServer.Use.TAKE : ToServer.Use.COPY, mc.player.blockPosition(), Direction.UP, 0));
        return true;
    }

    /** Whether the other button picks blocks now: a ramp of earth needs none, and one in half steps does; a trail with a mold has its own. */
    static boolean mixes(Page p) {
        return p.mixes() && (p != Page.TRAIL || ClientBook.mold() == null) || p == Page.SLOPE && ramp == Op.STEPS;
    }

    /** The block that a click of the other button would put into what the page works with. */
    @Nullable
    static BlockPos picks(Page p) {
        return p == Page.SEED ? plant() : aim == null ? null : aim.getBlockPos();
    }

    /** The plant pointed at, which the pointer of the other tools goes through; or else whatever is there. */
    @Nullable
    private static BlockPos plant() {
        var mc = Minecraft.getInstance();
        var from = mc.player.getEyePosition();
        var hit = mc.level.clip(new net.minecraft.world.level.ClipContext(from, from.add(mc.player.getViewVector(1).scale(64)), net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, mc.player));
        return hit.getType() == HitResult.Type.BLOCK ? hit.getBlockPos() : aim == null ? null : aim.getBlockPos();
    }

    // ---- the eraser: the attack button over what is drawn

    /** Whether the attack button would take something back, if it went down now. */
    static boolean overDrawn() {
        var p = ClientBook.page();
        return p != null && !rubbing && rubs(p);
    }

    /** True when there was something under the brush to take back. Anywhere else the button does what it always did. */
    private static boolean rub(Page p) {
        if (!rubs(p)) return false;
        rubbing = true;
        lastDab = null;
        id++;
        Motion.did(Motion.Act.HIT, -1);
        wipe(p);
        return true;
    }

    /** Whether there is something of the drawing in reach of it, however little: then the button is of the eraser, also for the runes that pick blocks with it. With the sneak key it forgets them, unless it is on the paint itself. */
    static boolean rubs(Page p) {
        var mc = Minecraft.getInstance();
        if (p.op == null || aim == null || pressing || mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.ENTITY) return false;
        var at = aim.getBlockPos();
        var d = ClientBook.draftAt(at);
        if (d == null || mixes(p) && mc.player.isShiftKeyDown() && !d.map.cells.containsKey((p == Page.SEED ? at.above() : at).asLong())) return false;
        boolean wall = (p == Page.SPROUT || p == Page.WELL) && aim.getDirection().getAxis() != Direction.Axis.Y && !view(at).get(at).is(Terrain.NATURAL);
        rubFace = wall ? aim.getDirection() : Direction.UP;
        rubFrom = aim.getLocation();
        rub = under(p);
        return rub != null && !eraser(p).apply(view(rub)).isEmpty();
    }

    /** Whether there is something drawn right over what is pointed at or right under it: the eaves hang over the paint around a house, and seen from above they are only one block away from it. */
    static boolean near(Page p) {
        var at = aim == null ? null : aim.getBlockPos();
        var d = at == null ? null : ClientBook.draftAt(at);
        if (d == null || d.map.cells.isEmpty()) return false;
        int r = Math.min(rubber(p), 6);
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) if (x * x + z * z <= (r + 0.5) * (r + 0.5))
            for (int y = -EAVES; y <= EAVES; y++) if (d.map.cells.containsKey(BlockPos.asLong(at.getX() + x, at.getY() + y, at.getZ() + z))) return true;
        return false;
    }

    private static Op eraser(Page p) {
        return Op.eraser(p.op, rub, rubFace, rubber(p));
    }

    /** How wide the other button takes back. What is chosen for the compass is how thick its walls are, which says nothing of that. */
    static int rubber(Page p) {
        return p == Page.COMPASS ? 2 : p == Page.TIDE ? 1 : p == Page.TRAIL ? Math.max(2, size(p)) : size(p);
    }

    /** Where the brush is. The land rises and sinks as it comes back, so it goes along the plane the gesture began on, not over the land. */
    @Nullable
    private static BlockPos under(Page p) {
        if (mixes(p) || p == Page.TRAIL || p == Page.PEBBLE) {
            if (aim == null) return null;
            var at = aim.getBlockPos();
            var d = p == Page.PEBBLE && size(p) == 0 ? ClientBook.draftAt(at) : null;
            // One block that was taken away cannot be pointed at: what is seen is the one behind it.
            return d != null && !d.map.cells.containsKey(at.asLong()) && d.map.cells.containsKey(at.relative(aim.getDirection()).asLong()) ? at.relative(aim.getDirection()) : at;
        }
        var mc = Minecraft.getInstance();
        var e = mc.player.getEyePosition(1);
        var look = mc.player.getViewVector(1);
        var n = Vec3.atLowerCornerOf(rubFace.getNormal());
        double k = n.dot(look), t = n.dot(rubFrom.subtract(e)) / k;
        return Math.abs(k) < 1e-4 || t <= 0 || t > Config.REACH.get() ? null : BlockPos.containing(e.add(look.scale(t)).subtract(n.scale(0.01)));
    }

    private static void wipe(Page p) {
        var at = under(p);
        if (at == null) return;
        rub = at;
        double step = Math.max(1, rubber(p) * 0.5);
        if (lastDab != null && lastDab.distSqr(at) < step * step) return;
        lastDab = at;
        Deed.rubbed(at);
        var op = eraser(p);
        if (op.apply(view(at)).isEmpty()) return;
        Motion.did(Motion.Act.STROKE);
        Net.toServer(new ToServer.Stroke(op, id));
    }

    /** The mouse wheel. True when it did something here. */
    static boolean scroll(int by, boolean sneak, boolean sprint) {
        var p = ClientBook.page();
        if (!ClientBook.open()) return false;
        if (Modes.isOpen()) {
            Modes.scroll(by);
            return true;
        }
        if (ClientBook.wields()) { // the wheel is of the tools, and down is the way back to the runes
            if (sprint && !sneak) ClientBook.climb(by > 0);
            else ClientBook.stepTool(-by);
            return true;
        }
        if (sprint && !sneak && by > 0 && !busy() && ClientBook.bar() == 0 && ClientBook.hasTools()) { // over the first bar are the tools
            ClientBook.climb(true);
            return true;
        }
        if (ClientBook.book.bare()) { // the first thing that comes back is the tool that was put aside
            ClientBook.turnTo(ClientBook.book.page());
            return true;
        }
        if (Lines.wheel(p, by, sneak) || !sneak && !sprint && Lines.blend(p, by)) { }
        else if (pressing && fades(p)) blend(by);
        else if (p == Page.TRAIL && Op.span(way) == Op.BRIDGE && !path.isEmpty() && !sneak) {
            int most = most();
            Lines.changing();
            wheel = Mth.clamp(arch() + by, -most, most);
        } else if (p == Page.TRAIL && path.size() > 1 && !sneak && !sprint) return true; // a slip would turn the page, and all that was marked would be gone
        else if (!path.isEmpty() && p != Page.TRAIL && !sneak && !sprint) {
            Lines.changing();
            wheel = p == Page.RIVER ? Mth.clamp(amount() + by, 1, 12) - 3 : wheel + by;
        } else if (sneak && p == Page.TIDE && !Shore.sized()) return true; // the whole lake has the size it has
        else if (pressing && p != null && !(sneak && p == Page.TIDE) && (p.pulls() || p == Page.RIVER || p == Page.COMPASS)) wheel += by;
        else if (sneak && p != null && (p != Page.PLATE || grove > 0) && p.max > 0) {
            if (whole(p)) whole = false; // whoever asks for a size wants the brush
            else if (p == Page.COMPASS) THICK[shape] = Mth.clamp(THICK[shape] + by, shape().strung() ? 1 : 0, p.max); // a line has no inside
            else if (p == Page.TRAIL && ClientBook.mold() != null) wider = Mth.clamp(wider + by, 0, p.max);
            else SIZE.put(p, Mth.clamp(size(p) + by, p.min, p.max));
        }
        else if (sneak && p == Page.PLATE) turn = turn + by & 3;
        else if (laying()) gap = Mth.clamp(gap + by, 1 - Math.min(ClientBook.planSize.getX(), ClientBook.planSize.getZ()), Row.WIDEST);
        else {
            int bar = runo.book.BookData.BAR, page = ClientBook.book.page();
            if (sprint && !sneak && ClientBook.otherBar()) ClientBook.swapBar();
            else ClientBook.turnTo(page / bar * bar + Math.floorMod(page - by, bar));
            return true;
        }
        Motion.did(Motion.Act.WHEEL, by);
        return true;
    }

    /** The button that picks blocks in the game: also from afar, and from what is only drawn. In the air it gives the tool back. */
    static void pick() {
        if (busy()) return;
        if (aim != null) ClientBook.grab(aim.getBlockPos(), aim.getDirection());
        else if (ClientBook.book != null && ClientBook.book.bare()) ClientBook.turnTo(ClientBook.book.page());
    }

    /** A tap of the mode key. */
    static void mode(boolean sneak) {
        var p = ClientBook.page();
        if (ClientBook.rune() == Page.TRAIL && sneak) MoldScreen.open(); // also from under a tool, or a block of one's own
        else if (p == null) ClientBook.say(ClientBook.wields() ? Component.translatable("runo.said.tool", Words.key(Keys.TOOLS)) : Component.translatable(ClientBook.rune() == null ? "runo.said.empty" : "runo.said.aside"), ToClient.Tone.BAD);
        else if ((p == Page.MOSS || p == Page.SEED) && sneak) BookScreen.choose();
        else if (p == Page.PLATE && sneak) mirror = !mirror;
        else {
            Lines.aim();
            Modes.step(p, sneak ? -1 : 1);
        }
    }

    /** What is there, as it is drawn. */
    static BlockState seen(BlockPos at) {
        var d = ClientBook.draftAt(at);
        var s = d == null ? null : d.map.get(at.asLong());
        return s != null ? s : Minecraft.getInstance().level.getBlockState(at);
    }

    /** Where a remembered building goes: on top of the ground, or against the face pointed at. */
    static BlockPos pasteAt() {
        return aim == null ? BlockPos.ZERO : aim.getBlockPos().relative(aim.getDirection());
    }

    /** Whether a row of buildings is being pulled out. */
    static boolean laying() {
        return pressing && start != null && grove == 0 && ClientBook.page() == Page.PLATE;
    }

    /** 0 while the plate puts buildings one by one, and else how thinly it sows them, from 1. */
    static int grove;

    /** Whether the plate would sow, and has something that can be sown. */
    static boolean sowing() {
        return grove > 0 && ClientBook.page() == Page.PLATE && !ClientBook.plan.isEmpty() && !ClientBook.planMoves;
    }

    @Nullable private static Grove wood;

    /** Goes over the land with the button down. */
    private static void sow() {
        if (!pressing || start == null || aim == null || !sowing()) return;
        var at = aim.getBlockPos();
        double step = Math.max(1, size(Page.PLATE) * 0.5);
        if (lastDab != null && lastDab.distSqr(at) < step * step) return;
        lastDab = at;
        Motion.did(Motion.Act.STROKE);
        Net.toServer(new ToServer.Sow(new Grove(at, size(Page.PLATE), grove - 1), id));
    }

    /** Where they would come up. */
    private static List<Row.Spot> woods() {
        var now = new Grove(aim.getBlockPos(), size(Page.PLATE), grove - 1);
        if (now.equals(wood) && rowAt >= ClientBook.changedAt) return spots;
        wood = now;
        row = null;
        rowAt = ClientBook.ticks;
        var land = view(now.at());
        var plan = new runo.core.Plan(ClientBook.plan, ClientBook.planSize, BlockPos.ZERO, false, 0);
        spots = now.spots(land, ClientBook.planSize, ClientBook.plan.size(), ClientBook.most());
        spots.removeIf(s -> Grove.stand(plan, s, land) == null);
        return spots;
    }

    /** Blocks between one building of a row and the next. */
    static int gap;
    /** The row there is now, the land it was counted on, and where each building goes. */
    @Nullable private static Row row;
    private static long rowAt;
    private static List<Row.Spot> spots = List.of();

    /** Where the remembered building goes: in one place, or for as long as the button is held in a row. */
    static List<Row.Spot> rows() {
        if (aim == null) return laying() ? spots : List.of();
        if (sowing()) return woods();
        wood = null;
        var at = pasteAt();
        boolean many = laying();
        var now = new Row(many ? start : at, many ? aim.getBlockPos().relative(face) : at, many ? face : aim.getDirection(), turn, mirror, gap, many && Minecraft.getInstance().player.isShiftKeyDown());
        if (now.equals(row) && rowAt >= ClientBook.changedAt) return spots;
        int was = spots.size();
        row = now;
        rowAt = ClientBook.ticks;
        spots = now.spots(view(now.from()), ClientBook.planSize, ClientBook.plan.size(), ClientBook.side(), ClientBook.most());
        if (many && was > 0 && spots.size() != was) { // one more, or one less
            Motion.did(Motion.Act.STROKE);
            Chime.note(Math.min(8, spots.size()), 0.5f);
        }
        return spots;
    }

    /** How many there are each way. */
    static int[] rowCount() {
        return row == null ? new int[]{1, 1} : row.count(ClientBook.planSize, ClientBook.plan.size(), ClientBook.side(), ClientBook.most());
    }

    // ---- selection faces

    private static AABB bounds(BoundingBox b) {
        return new AABB(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
    }

    /** The side of the selection being looked at, from outside or from inside. */
    @Nullable
    static Direction facing(BoundingBox b, float partial) {
        var mc = Minecraft.getInstance();
        var from = mc.player.getEyePosition(partial);
        var dir = mc.player.getViewVector(partial);
        var a = bounds(b);
        Direction best = null;
        double near = a.contains(from) ? Double.MAX_VALUE : -1;
        for (var d : Direction.values()) {
            double plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? a.max(d.getAxis()) : a.min(d.getAxis());
            double k = dir.get(d.getAxis());
            if (Math.abs(k) < 1e-6) continue;
            double t = (plane - from.get(d.getAxis())) / k;
            if (t <= 0 || t > Config.REACH.get()) continue;
            var at = from.add(dir.scale(t));
            if (!a.inflate(0.01).contains(at)) continue;
            // From outside the first side crossed is the one seen; from inside there is only one ahead.
            boolean outside = !a.contains(from);
            if (outside ? best == null || t < near : t < near) {
                near = t;
                best = d;
            }
        }
        return best;
    }

    /** The point of a side that is being looked at, or the one it was taken by. */
    static Vec3 touch(BoundingBox b, Direction d, float partial) {
        var a = bounds(b);
        var axis = d.getAxis();
        double plane = d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? a.max(axis) : a.min(axis);
        var at = boxAt;
        if (boxFace == null) {
            var mc = Minecraft.getInstance();
            var from = mc.player.getEyePosition(partial);
            var dir = mc.player.getViewVector(partial);
            at = from.add(dir.scale((plane - from.get(axis)) / dir.get(axis)));
        }
        return new Vec3(Mth.clamp(at.x, a.minX, a.maxX), Mth.clamp(at.y, a.minY, a.maxY), Mth.clamp(at.z, a.minZ, a.maxZ)).with(axis, plane);
    }

    /** Blocks a side was pulled out so far, or pushed in, below zero. */
    static int stretched() {
        if (boxFace == null || box == null || boxFrom == null) return 0;
        return box.getXSpan() + box.getYSpan() + box.getZSpan() - boxFrom.getXSpan() - boxFrom.getYSpan() - boxFrom.getZSpan();
    }

    private static void grabFace() {
        var sel = ClientBook.selection();
        if (sel == null) return;
        var d = facing(sel, 1);
        if (d == null) return;
        boxAt = touch(sel, d, 1);
        boxFace = d;
        boxFrom = sel;
        box = sel;
        boxGrab = along(center(sel, d), d);
    }

    private static Vec3 center(BoundingBox b, Direction d) {
        var a = bounds(b);
        var c = a.getCenter();
        return c.add(d.getStepX() * a.getXsize() / 2, d.getStepY() * a.getYsize() / 2, d.getStepZ() * a.getZsize() / 2);
    }

    /** How far along a face's normal the eye is pointing: the closest point between that line and the line of sight. */
    private static double along(Vec3 on, Direction d) {
        var mc = Minecraft.getInstance();
        var e = mc.player.getEyePosition(1);
        var look = mc.player.getViewVector(1);
        var n = Vec3.atLowerCornerOf(d.getNormal());
        var w = e.subtract(on);
        double b = n.dot(look), den = 1 - b * b;
        if (den < 0.02) return 0;
        return Mth.clamp((n.dot(w) - b * look.dot(w)) / den, -Op.MAX_AMOUNT, Op.MAX_AMOUNT);
    }

    // ---- each tick

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        var p = ClientBook.page();
        if (!ClientBook.open() || mc.screen != null) {
            pressing = hitting = rubbing = mining = false;
            Lines.tick(p);
            if (!ClientBook.open()) settle();
            boxFace = null;
            box = null;
            side = null;
            sideOf = null;
            deep = 0;
            dropGhost();
            op = null;
            return;
        }
        look(1);
        Lines.tick(p);
        Shore.tick(p, mc.options.keyAttack.isDown());
        if (!mc.options.keyAttack.isDown()) {
            if (hitting && boxFace != null && box != null) Net.toServer(new ToServer.Select(box));
            if (rubbing) Motion.did(Motion.Act.LET_GO);
            hitting = rubbing = mining = false;
            boxFace = null;
        } else if (boxFace != null) stretch();
        if (rubbing && p != null && p.op != null) wipe(p);
        if (pressing && !mc.options.keyUse.isDown()) release(p);
        if (pressing && start != null && p != null && p.pulls()) {
            pull = along(grab, face);
            farthest = Math.max(farthest, Math.abs((int) Math.round(pull)) + Math.abs(wheel));
        }
        if (pressing && start != null && p == Page.COMPASS) point();
        if (pressing && start != null && p == Page.TRAIL) sketch();
        if (p == Page.STAKE && pressing && start != null && aim != null) {
            var b = aim.getBlockPos();
            box = limit(BoundingBox.fromCorners(start, b), start);
        }
        if (boxFace == null && !pressing && box != null && letGo < 0) letGo = ClientBook.ticks;
        if (boxFace == null && !pressing && box != null && ClientBook.ticks - letGo > 10) box = null;
        dab(p);
        sow();
        survey();
        preview(p);
        Deed.tick(p);
        light(p);
        deep = deep();
    }

    /** Works out which face would move, when it is another one or the land may have changed. */
    private static void light(@Nullable Page p) {
        var at = pressing && start != null ? start : aim == null ? null : aim.getBlockPos();
        if (p != Page.SPROUT && p != Page.WELL || at == null || rubbing) {
            side = null;
            sideOf = null;
            return;
        }
        var f = pressing && start != null ? face : aim.getDirection();
        var now = new Op(p.op, at, at, f, 0, whole(p) ? (ClientBook.side() - 1) / 2 : size(p), whole(p), ClientBook.selection(), List.of());
        if (now.equals(sideOf) && ClientBook.ticks - sideWhen < 10) return;
        sideOf = now;
        sideWhen = ClientBook.ticks;
        var land = view(at);
        // On open ground the brush is a ring, and it is shown as one.
        var all = !now.whole() && f == Direction.UP && land.get(at).is(Terrain.NATURAL) ? List.<BlockPos>of() : now.wall(land);
        side = all.isEmpty() ? null : new Side(all, f);
    }

    /** The other point of the compass. A line ends on whatever is looked at; everything else lies on the plane it was begun on, whatever the land does there. */
    private static void point() {
        if (shape() == Shape.Kind.LINE || shape() == Shape.Kind.SHEET || shape() == Shape.Kind.WALL && aim != null && aim.getDirection() == Direction.UP) {
            if (aim != null) tip = within(aim.getBlockPos().relative(aim.getDirection()));
            return;
        }
        var mc = Minecraft.getInstance();
        var e = mc.player.getEyePosition(1);
        var look = mc.player.getViewVector(1);
        double t = (start.getY() - e.y) / look.y;
        if (Math.abs(look.y) > 1e-4 && t > 0 && t <= Config.REACH.get()) tip = within(BlockPos.containing(e.x + look.x * t, start.getY(), e.z + look.z * t));
    }

    /** As far as the cover of the book allows, in the same direction: the shape stops growing there instead of being refused. */
    private static BlockPos within(BlockPos to) {
        double x = to.getX() - start.getX(), z = to.getZ() - start.getZ();
        double far = shape().round() ? Math.hypot(x, z) : Math.max(Math.abs(x), Math.abs(z)), most = shape().round() ? (ClientBook.side() - 1) / 2 : ClientBook.side() - 1;
        return far <= most ? to : new BlockPos(start.getX() + (int) (x * most / far), to.getY(), start.getZ() + (int) (z * most / far));
    }

    // ---- the trail, point by point

    private static double flat(BlockPos a, BlockPos b) {
        return Math.hypot(a.getX() - b.getX(), a.getZ() - b.getZ());
    }

    /** Where a post would stand. Against a wall a tunnel begins at the foot of it. */
    @Nullable
    private static BlockPos foot() {
        if (aim == null) return null;
        var at = aim.getBlockPos();
        if (way != Op.TUNNEL || aim.getDirection().getAxis() == Direction.Axis.Y) return at;
        var front = at.relative(aim.getDirection());
        int y = Terrain.surface(view(at), front.getX(), front.getZ(), front.getY());
        return at.atY(y == Terrain.NONE || y < at.getY() - 6 ? at.getY() - 1 : y);
    }

    /** How far the middle of the bridge is from straight, and how far it can be: below zero it hangs. */
    static int arch() {
        int most = most();
        return Op.span(way) == Op.BRIDGE ? Mth.clamp(wheel, -most, most) : 0;
    }

    private static int most() {
        double l = 0;
        for (int i = 1; i < middle.size(); i++) l += Math.hypot(middle.get(i).x - middle.get(i - 1).x, middle.get(i).z - middle.get(i - 1).z);
        return middle.size() < 2 ? Op.MAX_AMOUNT : Op.bend(l, middle.get(middle.size() - 1).y - middle.get(0).y);
    }

    /** Whether a click here would end the trail: on its last point again. From far away that is a small thing to hit. */
    static boolean closes() {
        if (path.size() < 2 || pressing && loose || Lines.grabbed >= 0 || Lines.rests()) return false;
        var on = Lines.lit;
        return on != null ? on.line() == null && Lines.ends(on.point()) : ClientBook.page() == Page.TRAIL && onLast();
    }

    /** Whether the pointer is on the last point of the trail, or on the ground close to it. */
    static boolean onLast() {
        if (aim == null || path.size() < 2 || pressing && loose) return false;
        var last = path.get(path.size() - 1);
        return flat(aim.getBlockPos(), last) <= 1.5 + Math.sqrt(last.distToCenterSqr(Minecraft.getInstance().player.position())) / 30;
    }

    private static void mark(BlockPos at) {
        pressedAt = ClientBook.ticks;
        if (path.isEmpty() || flat(at, path.get(path.size() - 1)) > 1) Lines.add(at);
        if (path.size() < Op.MAX_PATH) return;
        pave();
        start = null;
    }

    /** What was done last to the line that is being marked is taken back. False when there is none. */
    static boolean unmark() {
        return Lines.undo();
    }

    /** Where the pointer went since the button is down, and the posts there were before. */
    private static final List<BlockPos> TRACK = new java.util.ArrayList<>(), BEFORE = new java.util.ArrayList<>();
    /** Blocks from one point to the next of what is drawn by hand; and over how many blocks, and how far to the side, its tremble is taken out. */
    private static final double APART = 6, STEADY = 4, ASIDE = 2.5;

    /** With the button held it is drawn by hand: the way follows the pointer, but steadier than any hand is. */
    private static void sketch() {
        if (aim == null || ClientBook.ticks - pressedAt < 5 || path.isEmpty()) return;
        var at = foot();
        if (!loose) {
            if (flat(at, path.get(path.size() - 1)) < 4) return;
            loose = true;
            BEFORE.clear();
            BEFORE.addAll(path);
            TRACK.clear();
            TRACK.add(path.get(path.size() - 1));
        }
        if (flat(at, TRACK.get(TRACK.size() - 1)) < 1) return;
        TRACK.add(at);
        var line = runo.core.Curve.soft(TRACK.stream().map(p -> new double[]{p.getX(), p.getZ()}).toList(), STEADY, ASIDE);
        int n = Mth.clamp((int) Math.round(runo.core.Curve.length(line) / APART), 1, Math.max(1, Op.MAX_PATH - 1 - BEFORE.size()));
        int had = path.size();
        path.clear();
        path.addAll(BEFORE);
        for (int i = 1; i <= n; i++) {
            var q = line.get((line.size() - 1) * i / n);
            var by = TRACK.stream().min(java.util.Comparator.comparingDouble(p -> Math.hypot(p.getX() - q[0], p.getZ() - q[1]))).orElse(at);
            path.add(i == n ? at : new BlockPos((int) Math.round(q[0]), by.getY(), (int) Math.round(q[1])));
        }
        if (path.size() != had) Motion.did(Motion.Act.STROKE);
    }

    /** What was marked becomes a drawing. */
    static boolean pave() {
        return Lines.finish();
    }

    /** Keeps a selection inside what the cover allows, growing from where it started. */
    private static BoundingBox limit(BoundingBox b, BlockPos from) {
        int s = ClientBook.side() - 1;
        return new BoundingBox(Math.max(b.minX(), from.getX() - s), b.minY(), Math.max(b.minZ(), from.getZ() - s), Math.min(b.maxX(), from.getX() + s), b.maxY(), Math.min(b.maxZ(), from.getZ() + s));
    }

    private static void stretch() {
        int by = (int) Math.round(along(center(boxFrom, boxFace), boxFace) - boxGrab);
        var b = boxFrom;
        int[] v = {b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()};
        int axis = boxFace.getAxis().ordinal();
        int most = boxFace.getAxis() == Direction.Axis.Y ? 384 : ClientBook.side();
        if (boxFace.getAxisDirection() == Direction.AxisDirection.POSITIVE) v[axis + 3] = Mth.clamp(v[axis + 3] + by, v[axis], v[axis] + most - 1);
        else v[axis] = Mth.clamp(v[axis] - by, v[axis + 3] - most + 1, v[axis + 3]);
        box = new BoundingBox(v[0], v[1], v[2], v[3], v[4], v[5]);
        letGo = -1;
    }

    /** Runes that paint while the button is held: level, smooth, moss, pebble. */
    private static void dab(@Nullable Page p) {
        if (!pressing || start == null || p == null || p.op == null || goes(p) || p.pulls() || p == Page.TRAIL || aim == null) return;
        if (wait > 0) wait--;
        var at = aim.getBlockPos();
        boolean whole = p != Page.PEBBLE && inSelection(start); // the pebble works by hand in there too, and only stays inside
        if (whole && lastDab != null && !p.wears()) return;
        double step = Math.max(1, size(p) * 0.5);
        boolean again = p.wears() && !(p == Page.PEBBLE && sculpt == Op.CHIP); // where the hand rests, it goes on
        boolean layer = p == Page.PEBBLE && (sculpt == Op.CARVE || sculpt == Op.GROW); // one after the other where the hand rests, and at once where it has not been yet
        if (lastDab != null && (again ? wait > 0 && !(layer && lastDab.distSqr(at) > size(p) * size(p) + 1) : lastDab.distSqr(at) < step * step)) return;
        if (p == Page.PLAIN) at = at.atY(start.getY()); // the height is the one of the first block touched
        wait = layer ? 12 : p == Page.RAIN ? 8 : 5;
        lastDab = aim.getBlockPos();
        Motion.did(Motion.Act.STROKE);
        Net.toServer(new ToServer.Stroke(make(p, whole ? start : at, at, aim.getDirection()), id));
    }

    private static boolean inSelection(BlockPos at) {
        var s = ClientBook.selection();
        return s != null && at.getX() >= s.minX() && at.getX() <= s.maxX() && at.getZ() >= s.minZ() && at.getZ() <= s.maxZ();
    }

    private static Op make(Page p, BlockPos a, BlockPos b, Direction f) {
        if (p == Page.TIDE) b = (a = Shore.still(a)).east(ClientBook.side() - 1); // as far as a lake can go
        if (p == Page.MOUNTAIN) b = ahead(a);
        boolean high = p == Page.MOSS && moss == Op.BY_HEIGHT;
        if (high) b = a.atY(range[0]);
        var op = new Op(p.op, a, b, f, high ? range[1] - range[0] : amount(), whole(p) ? (ClientBook.side() - 1) / 2 : size(p), p == Page.COMPASS ? shape : p == Page.SEED ? sown : p == Page.RAIN ? rain : p == Page.MOSS ? moss : p == Page.PLAIN ? List.of(Op.LEVEL, Op.SHAVE, Op.FILL, Op.TERRACES).get(Math.min(plain, 3)) : p == Page.MOUNTAIN ? heap : p == Page.SLOPE ? ramp : p == Page.SPROUT && hollow(p) ? Op.HOLLOW : p == Page.TIDE && Shore.walls ? Tide.WALL : 0,
                p == Page.RIVER && dry || whole(p) || p == Page.COMPASS && tall() < 0 || p != Page.SPROUT && hollow(p) || p == Page.TIDE && raised() < 0, ClientBook.selection(), ClientBook.mix(), false, p == Page.RIVER ? BENDS : p == Page.TIDE ? Shore.lines() : List.of(), p == Page.MOSS && moss == Op.ONLY ? touched : null, null, Lines.strung(p) ? new Line(Lines.dashes(p) ? Lines.style : Lines.style & ~Line.DASHED, 0, Lines.mix()) : Line.PLAIN);
        return Masks.has(p) ? op.with(Masks.now()) : op;
    }

    private static void release(@Nullable Page p) {
        if (laying()) rows(); // as it is at the very end
        pressing = false;
        Motion.did(Motion.Act.LET_GO);
        if (Lines.grabbed >= 0) {
            Lines.release();
            return;
        }
        if (p == null || start == null) return;
        if (p == Page.TRAIL && loose) {
            if (aim != null && flat(aim.getBlockPos(), path.get(path.size() - 1)) > 1) path.add(foot());
            pave();
        }
        if (p == Page.PLATE && grove > 0) lastDab = null;
        else if (p == Page.PLATE) {
            if (row != null) Net.toServer(new ToServer.Lay(row));
        } else if (p == Page.STAKE) {
            if (box != null && box.getXSpan() * box.getYSpan() * box.getZSpan() == 1) { // a click: all of what was built there, and only that block when it is marked already
                var all = runo.core.Whole.of(view(start), start, ClientBook.side());
                if (all != null && !all.equals(ClientBook.selection())) box = all;
            }
            if (box != null) Net.toServer(new ToServer.Select(box));
            letGo = -1;
        } else if (p.op != null && (goes(p) || p.pulls())) {
            var end = goes(p) ? end() : start;
            if (Lines.strung(p) && start.equals(end) && BENDS.isEmpty()) Lines.add(start); // a click begins one that goes from point to point
            else if (Lines.sheet() && end != null) { // and drawn from one end to the other, it is one of the two lines of a sheet
                Lines.whole(start, end);
                start = tip = null;
                return;
            }
            if (again(p) > 0 && farthest == 0) wheel = again(p);
            if (p == Page.TIDE && ghost.isEmpty() && make(p, start, end, face).equals(op)) { // nothing holds water here; or a lake was only looked at
                if (tide == null || tide.lake == null || raised() != 0) Motion.did(Motion.Act.REFUSED);
            }
            else if (end != null && (!p.pulls() || p == Page.TIDE || amount() > 0) && (!goes(p) || !end.equals(start))) {
                Net.toServer(new ToServer.Stroke(make(p, start, end, face), id));
                letGo = ClientBook.ticks;
                if (p.pulls()) LAST.put(p, amount());
                if (p == Page.COMPASS && shape() != Shape.Kind.LINE && shape() != Shape.Kind.SHEET && Shape.natural(shape(), 1) == 0) TALL[shape] = tall(); // the next tower is as tall as this one
            }
        }
        start = tip = null;
        BENDS.clear();
        if (path.isEmpty() && p != Page.TRAIL) wheel = 0; // the bend of a bridge is of the whole bridge, and not of one post
    }

    // ---- the preview, made with the very same function the server uses

    private static void preview(@Nullable Page p) {
        Op now = null;
        if (p != null && p.op != null && !rubbing) {
            if (Lines.strung(p) && !path.isEmpty()) {
                var more = Lines.grabbed >= 0 || Lines.lit != null || Lines.rests() || closes() || path.size() >= Op.MAX_PATH ? null : place(p);
                if (Lines.swells(more) || more != null && (p == Page.COMPASS ? more.equals(path.get(path.size() - 1)) : flat(more, path.get(path.size() - 1)) <= 1)) more = null;
                boolean other = pressing && start != null && Lines.waits(); // the second line of a sheet, from one end to the other
                now = other ? Lines.with(end() == null || end().equals(start) ? List.of(start) : List.of(start, end())) : path.size() + (more == null ? 0 : 1) < 2 ? null : Lines.op(more);
                if (now == null) Lines.marks = path.stream().map(q -> new Vec3(q.getX() + 0.5, q.getY() + (p == Page.COMPASS ? 0.1 : 1.1), q.getZ() + 0.5)).toList();
            } else if (goes(p)) now = pressing && start != null && end() != null && !end().equals(start) && !(p == Page.MOSS && Masks.empty()) ? make(p, start, end(), face) : null;
            else if (p == Page.TRAIL) now = null;
            else if (p == Page.TIDE) {
                var at = pressing ? start : aim == null ? null : aim.getBlockPos();
                now = at == null ? null : make(p, at, at, Direction.UP);
            } else if (p.pulls()) now = pressing && start != null && amount() > 0 ? make(p, start, start, face) : null;
            else if (aim != null && !(p == Page.MOSS && Masks.empty()) && !(pressing && p == Page.PEBBLE && sculpt == Op.CHIP)) { // chipped once in each gesture
                var at = aim.getBlockPos();
                now = make(p, p == Page.PLAIN && pressing && start != null ? at.atY(start.getY()) : at, at, aim.getDirection());
            }
        }
        if (now == null && op != null && letGo >= 0 && ClientBook.changedAt < letGo && ClientBook.ticks - letGo < 20) return; // until the real one arrives
        boolean same = (now == null ? op == null : now.same(op)) && (now == null || ClientBook.changedAt + 1 < ClientBook.ticks);
        if (p == Page.TIDE && now != null && !same && !Shore.ready(now, pressing)) return; // a whole valley is not looked at while the pointer runs over it
        if (now != null) letGo = -1;
        if (same) {
            if (now != null && Masks.has(p)) Masks.around(view(now.a()));
            return;
        }
        op = now;
        ghostMesh.touchAll(ghost);
        ghost.clear();
        spared = 0;
        previews++;
        middle = List.of();
        tide = null;
        Masks.forget();
        if (now == null) return;
        var land = view(now.a());
        if (now.isLine()) {
            middle = Lines.trace(now, land).get(0);
            if (!path.isEmpty()) Lines.traced(now, land);
        }
        ghost.lay(cells(now, land));
        spared = now.hollow() ? ghost.hollows() : 0;
        if (Masks.has(p)) Masks.around(land);
        ghostMesh.telling = now.line().mix() > 0 || now.isSheet() || now.type() == Op.Type.MOSS && now.mode() == Op.FADE;
        ghostMesh.touchAll(ghost);
    }

    /** What that would change in the drawing there is. */
    private static BlockMap cells(Op now, View land) {
        var out = new BlockMap();
        var level = Minecraft.getInstance().level;
        BlockMap got;
        if (now.type() == Op.Type.TIDE) {
            var sides = Shore.tides().iterator();
            tide = Shore.tides().get(0);
            got = Flip.draw(now.a(), v -> {
                var one = new BlockMap();
                sides.next().draw(v, one);
                return one;
            }, land, mirror(now.a()), ClientBook.side());
        } else if (now.type() == Op.Type.MOSS) got = Flip.draw(now.a(), v -> now.apply(v, v == land ? Masks.SPARED : null), land, ClientBook.flip(), ClientBook.side());
        else got = Flip.draw(now, land, Lines.own != null ? Lines.own.flip() : ClientBook.flip(), ClientBook.side());
        var d = ClientBook.draftAt(now.a());
        if (Lines.own != null) Lines.own.dress().put(got, land, d == null ? new BlockMap() : d.map);
        for (var e : got.cells.long2ObjectEntrySet()) {
            if (d != null && d.map.get(e.getLongKey()) == e.getValue()) continue;
            var at = BlockPos.of(e.getLongKey());
            var there = land.real(at.getX(), at.getY(), at.getZ());
            boolean empty = e.getValue() == BlockMap.HOLLOW;
            if (there == e.getValue() && (d == null || !d.map.cells.containsKey(e.getLongKey())) && !land.isHollow(at.getX(), at.getY(), at.getZ()) || !empty && Terrain.isOwned(level, at, there)) continue;
            out.put(e.getLongKey(), e.getValue(), false);
        }
        return out;
    }

    /** How many blocks go away in the column that is pointed at, one under the other, drawn already or about to be. */
    static int deep;

    private static int deep() {
        if (aim == null) return 0;
        var d = ClientBook.draftAt(aim.getBlockPos());
        var land = new View(Minecraft.getInstance().level, null, ClientBook.ahead());
        var at = aim.getBlockPos().mutable();
        int n = 0;
        // Down from here with what the button would do, and up from here through what was drawn before it.
        for (; n < Op.MAX_AMOUNT && leaves(land, ghost.get(at.asLong()), at); at.move(Direction.DOWN)) n++;
        at.set(aim.getBlockPos()).move(Direction.UP);
        for (int up = 0; d != null && up < Op.MAX_AMOUNT && leaves(land, d.map.get(at.asLong()), at); at.move(Direction.UP), up++) n++;
        return n;
    }

    private static boolean leaves(View land, @Nullable BlockState want, BlockPos at) {
        return want != null && want.isAir() && Terrain.isGround(land.get(at));
    }

    private static void dropGhost() {
        if (ghost.isEmpty()) return;
        ghost.clear();
        spared = 0;
        ghostMesh.clear();
    }
}
