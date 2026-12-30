package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.book.Page;
import runo.core.Line;
import runo.core.Op;
import runo.core.Shape;
import runo.core.Terrain;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToServer;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Trails, rivers, and the lines and walls of the compass go from point to point, and each point can be taken again: while the line is being marked, and
 * after it was drawn, until it is handed over to be done. What is under the pointer says what a button does, and it is lit.
 *
 * <p>There is one line in the hand at most: one that is being marked, or one that was drawn and is {@link #own}. That one is not in its drawing meanwhile,
 * and how the page is set is how that line is.
 */
final class Lines {
    /** How the next line goes from point to point: {@link Line#STRAIGHT} and {@link Line#DASHED}. */
    static int style;
    /** Whether its blocks change along it from the first that was picked to the last: how much they run together is {@link Gesture#blend}. */
    static boolean fades;
    /** The same, where the ways of a line are told by a number. */
    static final int BLEND = 1 << 8;
    /** Of the line in the hand: which points are as high as somebody said, and whether it comes back to the first. */
    static int held;
    static boolean loop;

    /** The line in the hand, when it was drawn before. */
    @Nullable static ToClient.Strung own;
    @Nullable private static Gesture.Set before;
    private static int gesture;
    /** It was changed; it goes back to its drawing by itself, once nobody touches it for a moment; and it was taken by the press that goes on. */
    private static boolean changed, brief, atOnce;
    private static long touched = -100, taken;

    /** What the pointer is on: a point, by its number, or a place between two, where one more would be the {@code ~point}th. Of a line that was drawn, or of the one in the hand. */
    record Spot(@Nullable ToClient.Strung line, int point, Vec3 at) {
        boolean between() {
            return point < 0;
        }
    }

    @Nullable static Spot lit;
    /** The point that goes with the pointer, or -1; and the one that was just put, which the pointer has not left yet. */
    static int grabbed = -1;
    private static int fresh = -1, wheeled = -1;
    private static boolean moved, placed;
    /** How it was taken: from where, looking where, at which height and how far away. */
    private static Vec3 eye = Vec3.ZERO, look = Vec3.ZERO, off = Vec3.ZERO;
    private static double plane, far, tall;
    private static boolean aloft, level;

    /** Of a sheet: how many of the points are of its first line, or 0 for as long as that one is not done. */
    static int split;

    /** Where the points of the line in the hand are, over it. */
    static List<Vec3> marks = List.of();
    private static List<Vec3> traced = List.of();

    private record Step(List<BlockPos> path, int held, boolean loop, int split, int wheel, Gesture.Set set) {}

    /** What was done to the line in the hand, to take it back one by one. */
    private static final ArrayDeque<Step> STEPS = new ArrayDeque<>();

    /** A line that was drawn, as it is to be seen. */
    record Seen(ToClient.Strung line, int version, List<Vec3> way, List<Vec3> marks, int gap) {}

    private static final Map<Integer, Seen> SEEN = new HashMap<>();

    private Lines() {}

    /** Whether that page draws lines now. */
    static boolean strung(@Nullable Page p) {
        return p == Page.TRAIL || p == Page.RIVER || p == Page.COMPASS && Gesture.shape().strung();
    }

    static boolean inHand() {
        return !Gesture.path.isEmpty();
    }

    // ---- a sheet is two lines, one after the other, in the same hand

    static boolean sheet() {
        return ClientBook.page() == Page.COMPASS && Gesture.shape() == Shape.Kind.SHEET;
    }

    /** How many points the first line has, or the only one. */
    static int first() {
        return split > 0 && sheet() ? split : path().size();
    }

    /** Whether the first line is done, and of the second there is no point yet. */
    static boolean waits() {
        return sheet() && split > 0 && split == path().size();
    }

    /** Where the pointer was when the wheel made it swell: until it goes elsewhere the sheet is shown as it is, and not on its way to one more point. */
    @Nullable private static BlockPos swollen;

    static boolean swells(@Nullable BlockPos at) {
        if (swollen != null && (at == null || !sheet() || at.distManhattan(swollen) > 2)) swollen = null;
        return swollen != null;
    }

    /** Whether a click on that point is the last one of the line. */
    static boolean ends(int point) {
        if (point == last()) return !waits();
        return sheet() && loop && split > 0 && point == split && path().size() - split > 2;
    }

    /** One of the two lines at once, from there to there. */
    static void whole(BlockPos a, BlockPos b) {
        add(a);
        add(b);
        if (split == 0) part();
        else finish();
    }

    /** The first line of a sheet is done: from here on the points are of the other. */
    static void part() {
        save();
        split = path().size();
        lit = null;
        Chime.note(8, 0.6f);
    }

    /** At which step of the way the second line of a sheet begins; far beyond it when there is none. */
    private static int gap(Op o, int[] at) {
        return o.isSheet() ? at[o.line().split()] : Integer.MAX_VALUE;
    }

    /** The line that is being told of: of a sheet, the one that is being made. */
    static List<Vec3> now() {
        var s = lit == null || lit.line == null ? null : SEEN.get(lit.line.id());
        var way = way();
        int cut = s == null ? gap : s.gap;
        return cut >= way.size() ? way : s != null && lit.point < s.line.op().line().split() ? way.subList(0, cut) : way.subList(cut, way.size());
    }

    private static List<BlockPos> path() {
        return Gesture.path;
    }

    private static int last() {
        return path().size() - 1;
    }

    /** What there is to say of it. A mold and a tunnel have no pieces, and neither has a river. */
    static Line how() {
        return new Line((dashes(ClientBook.page()) ? style : style & ~Line.DASHED) | (loop != closing() && first() > 2 ? Line.LOOP : 0), held, mix(), sheet() ? split : 0);
    }

    /** What is made of blocks that were picked, and not by a mold, can go from one of them to the next. */
    static boolean blends(@Nullable Page p) {
        return p == Page.COMPASS && strung(p) || p == Page.TRAIL && ClientBook.mold() == null;
    }

    static int mix() {
        return fades && blends(ClientBook.page()) ? Gesture.blend : 0;
    }

    /** What the line in the hand is made of, when it was drawn before. */
    static List<net.minecraft.world.level.block.state.BlockState> stuff() {
        return own == null ? List.of() : own.op().palette().stream().map(s -> own.dress().of(s, false)).toList();
    }

    /** From one block to the same there is no way: it takes two of them. */
    static boolean plain() {
        return (own != null ? stuff() : ClientBook.mix()).stream().distinct().count() < 2;
    }

    /** The wheel on the line itself, or, for a way over the ground, anywhere but on a point: how much its blocks run into each other. */
    static boolean blend(@Nullable Page p, int by) {
        if (!inHand() || mix() == 0 || !(lit != null && lit.between() || p == Page.TRAIL && Op.span(Gesture.way) != Op.BRIDGE)) return false;
        if (own != null) save();
        Gesture.blend(by);
        return true;
    }

    /** Whether a click where the pointer is would join the last point to the first, or part them again: then it is shown like that already. */
    static boolean closing() {
        return first() > 2 && !rests() && lit != null && lit.line == null && lit.point == 0 && fresh != 0 && (grabbed < 0 || grabbed == 0 && !moved && !atOnce);
    }

    /** Whether the wheel has just been at one of its points, or it goes back to its drawing by itself: nobody is about to put one more. */
    static boolean rests() {
        return brief || inHand() && wheeled >= 0 && ClientBook.ticks - touched < 16;
    }

    static boolean dashes(@Nullable Page p) {
        return p == Page.COMPASS && !sheet() || p == Page.TRAIL && ClientBook.mold() == null && Op.span(Gesture.way) != Op.TUNNEL;
    }

    /** The line in the hand, and with one more point. */
    static Op op(@Nullable BlockPos more) {
        return with(more == null ? List.of() : List.of(more));
    }

    static Op with(List<BlockPos> more) {
        var all = new ArrayList<>(path());
        all.addAll(more);
        var o = Gesture.strung(all.get(0), all.get(all.size() - 1)).through(all, how());
        if (own == null) return o;
        var was = own.op();
        return new Op(o.type(), o.a(), o.b(), was.face(), o.amount(), o.radius(), o.mode(), o.alt(), was.selection(), was.palette(), false, o.path(), null, was.mold(), o.line());
    }

    /** How far over what it is made of the light of a line goes. */
    private static double over(Op o) {
        return o.type() != Op.Type.COMPASS ? 1.1 : o.mode() == Shape.Kind.WALL.ordinal() ? Math.max(1, o.amount()) + 0.1 : o.mode() == Shape.Kind.SHEET.ordinal() ? 1.1 : 1.1 + (Math.max(1, o.radius()) - 1) / 2.0;
    }

    /** The way of a line and where its points are over it. */
    static List<List<Vec3>> trace(Op o, runo.core.View v) {
        var run = o.thread(v);
        double up = over(o);
        var way = run.line().stream().map(q -> new Vec3(q[0] + 0.5, q[1] + up, q[2] + 0.5)).toList();
        var points = o.points();
        var at = new ArrayList<Vec3>();
        for (int i = 0; i < points.size(); i++) at.add(new Vec3(points.get(i).getX() + 0.5, way.isEmpty() ? points.get(i).getY() + up : way.get(run.at()[Math.min(i, run.at().length - 1)]).y, points.get(i).getZ() + 0.5));
        return List.of(way, at);
    }

    // ---- what is under the pointer

    private static double reach, hit;

    /** How far the line of sight passes from a stretch, as a part of what is still near enough; where on it is in {@link #hit}, and how far away in {@link #reach}. */
    private static double near(Vec3 e, Vec3 dir, Vec3 a, Vec3 b, double least, double wide) {
        var u = b.subtract(a);
        var w = a.subtract(e);
        double uu = u.dot(u), ud = u.dot(dir), den = uu - ud * ud;
        hit = den < 1e-9 ? 0 : Mth.clamp((ud * dir.dot(w) - u.dot(w)) / den, 0, 1);
        var q = w.add(u.scale(hit));
        reach = q.dot(dir);
        if (reach < 0.3 || reach > Config.REACH.get()) return Double.MAX_VALUE;
        return q.subtract(dir.scale(reach)).length() / Math.max(least, reach * wide);
    }

    /** A point stands as a post with a gem on it, and from far away it is easier to hit than it looks. */
    private static final double POST = 1.7, POINT = 0.03, THREAD = 0.018;

    static void find(@Nullable Page p) {
        if (grabbed >= 0) return;
        lit = null;
        var mc = Minecraft.getInstance();
        if (!strung(p) || mc.player == null || Gesture.rub() != null || Gesture.dragging()) return;
        var e = mc.player.getEyePosition(1);
        var dir = mc.player.getViewVector(1);
        // What the land hides is not there, but for a tunnel, which is under it.
        double seen = Gesture.aim == null ? Double.MAX_VALUE : Gesture.aim.getLocation().distanceTo(e) + 2.5;
        double best = 1;
        if (inHand()) {
            boolean under = p == Page.TRAIL && Op.span(Gesture.way) == Op.TUNNEL;
            for (int i = 0; i < Math.min(marks.size(), path().size()); i++) {
                double d = near(e, dir, marks.get(i), marks.get(i).add(0, POST, 0), 0.4, POINT);
                if (d < best && (under || reach < seen)) {
                    best = d;
                    lit = new Spot(null, i, marks.get(i));
                }
            }
            if (lit == null && p == Page.TRAIL && Gesture.onLast()) lit = new Spot(null, last(), marks.size() > last() ? marks.get(last()) : Vec3.atCenterOf(path().get(last())));
            if (lit == null && p == Page.COMPASS && !brief) { // the post of a high wall is on top of it, and where it was put is at its foot
                int i = path().lastIndexOf(Gesture.place(p));
                if (i >= 0 && i < marks.size()) lit = new Spot(null, i, marks.get(i));
            }
            if (lit == null && path().size() > 1 && path().size() < Op.MAX_PATH && !brief) between(e, dir, under ? Double.MAX_VALUE : seen);
        } else for (var s : seen(p)) {
            boolean under = s.line.op().type() == Op.Type.TRAIL && Op.span(s.line.op().mode()) == Op.TUNNEL;
            for (int i = 0; i < s.marks.size(); i++) {
                double d = near(e, dir, s.marks.get(i), s.marks.get(i).add(0, POST, 0), 0.4, POINT);
                if (d >= best || !under && reach > seen) continue;
                best = d;
                lit = new Spot(s.line, i, s.marks.get(i));
            }
        }
        if (fresh >= 0 && (lit == null || lit.point != fresh)) fresh = -1;
    }

    /** On the line itself, between two points: up to the last one, and not on the way from there to the pointer. */
    private static void between(Vec3 e, Vec3 dir, double seen) {
        var way = Gesture.middle;
        var at = steps;
        if (at.length < path().size()) return;
        boolean around = loop && at.length == path().size() && (split == 0 ? path().size() : path().size() - split) > 2; // back to its first point, and not on to the pointer
        int end = waits() && loop ? Math.min(gap, way.size()) - 1 : around ? way.size() - 1 : at[last()];
        double best = 1;
        for (int i = 1; i <= Math.min(end, way.size() - 1); i++) {
            if (i == gap) continue; // from the one line of a sheet to the other
            double d = near(e, dir, way.get(i - 1), way.get(i), 0.3, THREAD);
            if (d >= best || reach > seen) continue;
            best = d;
            int n = 1;
            while (n < path().size() && at[n] < i) n++;
            lit = new Spot(null, ~n, way.get(i - 1).lerp(way.get(i), hit));
        }
        if (lit == null) return;
        for (var m : marks) if (m.distanceToSqr(lit.at) < 2.3) { // that near to one there is no room for another
            lit = null;
            return;
        }
    }

    /** At which steps of the way the points are. */
    private static int[] steps = {};
    private static int gap = Integer.MAX_VALUE;

    /** What was worked out for the preview of the line in the hand. */
    static void traced(Op o, runo.core.View v) {
        steps = o.thread(v).at();
        gap = gap(o, steps);
        traced = trace(o, v).get(1);
        marks = put();
    }

    /** Of the points of the preview, the ones that were put: the last may still be where the pointer is. */
    private static List<Vec3> put() {
        return traced.stream().limit(Math.max(1, path().size())).toList();
    }

    /** The lines of that page that were drawn here, but for the one in the hand. */
    static List<Seen> seen(@Nullable Page p) {
        var out = new ArrayList<Seen>();
        if (p == null || p.op == null || !strung(p)) return out;
        for (var d : ClientBook.drafts) {
            if (d.lines.isEmpty() || !d.here()) continue;
            for (var s : d.lines) {
                if (s.op().type() != p.op || own != null && own.id() == s.id()) continue;
                var was = SEEN.get(s.id());
                if (was == null || was.line != s || was.version != d.version) {
                    var t = trace(s.op(), Gesture.view(s.op().a()));
                    SEEN.put(s.id(), was = new Seen(s, d.version, t.get(0), t.get(1), gap(s.op(), s.op().thread(Gesture.view(s.op().a())).at())));
                }
                out.add(was);
            }
        }
        if (SEEN.size() > 64) SEEN.clear();
        return out;
    }

    // ---- the buttons

    private static void save() {
        STEPS.push(new Step(List.copyOf(path()), held, loop, split, Gesture.wheel(), Gesture.set()));
        if (STEPS.size() > 100) STEPS.removeLast();
        changed();
    }

    private static void changed() {
        changed = true;
        touched = ClientBook.ticks;
    }

    /** A line that was drawn comes into the hand, and the page is set as it is. */
    private static void take(ToClient.Strung s) {
        var seen = SEEN.get(s.id());
        STEPS.clear();
        path().clear();
        path().addAll(s.op().points());
        held = s.op().line().held();
        loop = s.op().line().loop();
        split = s.op().line().split();
        before = Gesture.set();
        own = s;
        Gesture.set(s.op());
        style = s.op().line().style() & ~Line.LOOP;
        marks = seen == null ? List.of() : seen.marks;
        changed = brief = false;
        fresh = -1;
        gesture = Gesture.next();
        touched = taken = ClientBook.ticks;
        lit = lit == null ? null : new Spot(null, lit.point, lit.at);
        Net.toServer(new ToServer.Lift(s.id(), gesture));
    }

    /** The use button went down on a point, or on the line: it is in the hand from now on. */
    static boolean press(@Nullable Page p) {
        find(p);
        if (brief && (lit == null || lit.between())) {
            finish();
            find(p);
        }
        if (lit == null) return false;
        atOnce = lit.line != null || brief;
        if (lit.line != null) take(lit.line);
        brief = false;
        placed = lit.between();
        if (placed) {
            int n = ~lit.point;
            save();
            var o = op(null);
            path().add(n, BlockPos.containing(lit.at.x, lit.at.y - over(o) + 0.5, lit.at.z));
            held = held & (1 << n) - 1 | (held & -(1 << n)) << 1;
            if (p == Page.COMPASS && aloft(lit.at, over(o))) held |= 1 << n;
            if (split > 0 && n <= split) split++;
            var more = new ArrayList<>(marks);
            more.add(Math.min(n, more.size()), lit.at);
            marks = List.copyOf(more);
            grab(n);
            Chime.note(Math.min(9, path().size()), 0.6f);
        } else {
            grab(lit.point);
            Chime.note(5, 0.5f);
        }
        return true;
    }

    private static boolean aloft(Vec3 at, double over) {
        int y = Mth.floor(at.y - over + 0.5), ground = ground(Mth.floor(at.x), Mth.floor(at.z), y);
        return ground == Terrain.NONE || Math.abs(y - ground - (ClientBook.page() == Page.COMPASS ? 1 : 0)) > 1;
    }

    /** The land there without the line in the hand. One that was just taken is still in its drawing until the server says so, and would be taken for the land. */
    private static int ground(int x, int z, int y) {
        return Terrain.surface(own != null && ClientBook.changedAt <= taken ? bare() : Gesture.view(new BlockPos(x, y, z)), x, z, y);
    }

    private static runo.core.View bare() {
        return new runo.core.View(Minecraft.getInstance().level, null, ClientBook.ahead());
    }

    private static void grab(int i) {
        var mc = Minecraft.getInstance();
        grabbed = i;
        moved = false;
        fresh = wheeled = -1;
        eye = mc.player.getEyePosition(1);
        look = mc.player.getViewVector(1);
        if (i >= marks.size()) {
            aloft = false;
            return;
        }
        // By which part of its post it was taken, and that is what stays under the pointer.
        var at = marks.get(i);
        boolean foot = near(eye, look, at, at.add(0, POST, 0), 0.4, POINT) >= 1 && ClientBook.page() == Page.COMPASS;
        if (foot) near(eye, look, at = at.with(net.minecraft.core.Direction.Axis.Y, path().get(i).getY()), at.add(0, 1, 0), 1, 1);
        var on = at.add(0, foot ? hit : POST * hit, 0);
        plane = on.y;
        far = reach;
        tall = on.y - path().get(i).getY() + 1;
        off = at.subtract(on).multiply(1, 0, 1);
        aloft = (held >> i & 1) != 0 || aloft(at, over(op0()));
        level = Math.abs(look.y) < 0.1;
    }

    private static Op op0() {
        return Gesture.strung(path().get(0), path().get(last()));
    }

    /** One more point at the end, that goes with the pointer for as long as the button is down. */
    static void add(BlockPos at) {
        if (path().size() >= Op.MAX_PATH) return;
        save();
        path().add(at.immutable());
        if (traced.size() >= path().size()) marks = put(); // what is seen is the same as before, and is not worked out again
        fresh = last();
        Chime.note(Math.min(9, path().size()), 0.6f);
    }

    static void addAndHold(BlockPos at) {
        add(at);
        placed = true;
        atOnce = false;
        int n = last();
        grab(n);
        aloft = false;
        fresh = n;
    }

    /** Once a tick, while a point goes with the pointer: along the ground, or at the height it is at when it is up in the air. */
    static void drag(@Nullable Page p) {
        if (grabbed < 0 || grabbed > last()) return;
        var mc = Minecraft.getInstance();
        var e = mc.player.getEyePosition(1);
        var dir = mc.player.getViewVector(1);
        if (!moved) { // a hand that clicks trembles
            if (dir.dot(look) > 0.9998 && e.distanceToSqr(eye) < 0.3) return;
            if (!placed) save();
            moved = true;
            fresh = -1;
        }
        var was = path().get(grabbed);
        BlockPos to;
        if (aloft) {
            double t = level ? far : (plane - e.y) / dir.y;
            if (!level && (Math.abs(dir.y) < 0.03 || t <= 0 || t > Config.REACH.get())) t = Math.min(far * 3, Config.REACH.get());
            var at = e.add(dir.scale(t)).add(off);
            int y = was.getY();
            if ((held >> grabbed & 1) == 0 && grabbed < marks.size()) y = (int) Math.round(marks.get(grabbed).y - over(op0()));
            to = new BlockPos(Mth.floor(at.x), y, Mth.floor(at.z));
        } else {
            to = over(op0()) > 2 ? under(e, dir) : null;
            if (to == null) to = Gesture.place(p);
        }
        if (to == null) return;
        to = within(to, grabbed);
        if (to.equals(was)) return;
        path().set(grabbed, to.immutable());
        changed();
        Motion.did(Motion.Act.STROKE);
    }

    /** The top of a wall is held high over the ground: where it stands is not where the pointer meets the land, but where the land is so far below it. */
    @Nullable
    private static BlockPos under(Vec3 e, Vec3 dir) {
        double was = 0;
        for (double t = 0.5; t < Config.REACH.get(); t += 0.5) {
            var q = e.add(dir.scale(t)).add(off);
            int x = Mth.floor(q.x), z = Mth.floor(q.z), y = ground(x, z, Mth.floor(q.y - tall));
            double now = y == Terrain.NONE ? 0 : q.y - tall - y;
            if (now * was < 0) return new BlockPos(x, y + 1, z);
            if (now != 0) was = now;
        }
        return null;
    }

    /** No farther from the others than a drawing can be wide. */
    private static BlockPos within(BlockPos to, int which) {
        int side = ClientBook.side() - 1, x0 = to.getX() - side, x1 = to.getX() + side, z0 = to.getZ() - side, z1 = to.getZ() + side;
        for (int i = 0; i < path().size(); i++) {
            if (i == which) continue;
            var q = path().get(i);
            x0 = Math.max(x0, q.getX() - side);
            x1 = Math.min(x1, q.getX() + side);
            z0 = Math.max(z0, q.getZ() - side);
            z1 = Math.min(z1, q.getZ() + side);
        }
        return new BlockPos(Mth.clamp(to.getX(), Math.min(x0, x1), Math.max(x0, x1)), to.getY(), Mth.clamp(to.getZ(), Math.min(z0, z1), Math.max(z0, z1)));
    }

    /** The use button is up again: what was only touched is a click on that point. */
    static void release() {
        int i = grabbed;
        grabbed = -1;
        if (moved) {
            if (atOnce) finish();
        } else if (placed) fresh = i;
        else if (atOnce) Chime.note(7, 0.5f); // it stays in the hand
        else if (i > 0 && ends(i)) {
            if (sheet() && split == 0) part();
            else finish();
        } else if (i == 0 && first() > 2) {
            save();
            lit = null; // what was only shown is now so
            loop = !loop;
            if (!sheet()) finish();
            else if (split == 0) {
                split = path().size();
                Chime.note(8, 0.6f);
            }
        }
    }

    /** The other button takes a point away: the one that is lit, or the last one. */
    static boolean hit(@Nullable Page p) {
        if (grabbed >= 0) { // it was not meant
            undo();
            return true;
        }
        find(p);
        if (!inHand()) {
            if (lit == null || lit.line.op().points().size() < 3) return false;
            if (alone(lit.line.op().line().split(), lit.line.op().points().size(), lit.point)) return true;
            take(lit.line);
            remove(lit.point);
            finish();
            return true;
        }
        if (own != null && (path().size() < 3 || alone(split, path().size(), lit != null && !lit.between() ? lit.point : last()))) return true;
        remove(lit != null && !lit.between() ? lit.point : last());
        return true;
    }

    /** The only point one of the two lines of a sheet has: without it there would be no sheet. */
    private static boolean alone(int split, int all, int point) {
        return split == 1 && point == 0 || split > 0 && split == all - 1 && point == split;
    }

    private static void remove(int i) {
        save();
        if (i < split && --split == path().size() - 1) split = 0; // of the second there is nothing yet: then the first goes on
        path().remove(i);
        held = held & (1 << i) - 1 | held >> i + 1 << i;
        if (first() < 3) loop = false;
        lit = null;
        Chime.note(Math.min(9, path().size() + 1), 0.4f);
        if (!path().isEmpty()) return;
        clear();
    }

    /** One step back. False when there is no line in the hand. */
    static boolean undo() {
        if (!inHand()) return false;
        grabbed = -1;
        lit = null;
        brief = false;
        if (STEPS.isEmpty()) {
            if (own != null) drop();
            else clear();
            return true;
        }
        var s = STEPS.pop();
        path().clear();
        path().addAll(s.path);
        held = s.held;
        loop = s.loop;
        split = s.split;
        if (own != null) Gesture.set(s.set);
        Gesture.wheel(s.wheel);
        changed = !STEPS.isEmpty();
        Gesture.settled();
        Chime.note(Math.min(9, path().size() + 1), 0.4f);
        if (path().isEmpty()) clear();
        return true;
    }

    /** What is in the hand becomes a drawing, or goes back to the one it was taken from. */
    static boolean finish() {
        if (path().size() < 2 || sheet() && (split == 0 || waits())) return false;
        if (own != null && !changed) {
            drop();
            return true;
        }
        var o = op(null);
        var say = Gesture.refuses(o);
        if (say != null) {
            ClientBook.say(Words.filled(say), ToClient.Tone.BAD);
            if (atOnce || brief) drop();
            return true;
        }
        Net.toServer(new ToServer.Stroke(o, own != null ? gesture : Gesture.next()));
        Gesture.sent();
        clear();
        return true;
    }

    /** It goes back to its drawing as it was, or, when it was in none, it is forgotten. */
    static void drop() {
        if (own != null && Minecraft.getInstance().getConnection() != null) Net.toServer(new ToServer.Lift(0, 0));
        clear();
    }

    private static void clear() {
        path().clear();
        STEPS.clear();
        marks = traced = List.of();
        held = split = 0;
        swollen = null;
        gap = Integer.MAX_VALUE;
        loop = changed = brief = atOnce = false;
        grabbed = fresh = wheeled = -1;
        lit = null;
        if (own != null && before != null) Gesture.set(before);
        own = null;
        before = null;
        Gesture.wheel(0);
        Gesture.settled();
    }

    /** Another page is turned to: what was only marked is given up, and what was drawn before is drawn again as it is now. */
    static void settle() {
        if (own != null && changed && path().size() > 1 && Minecraft.getInstance().getConnection() != null) finish();
        if (inHand() || own != null) drop();
        grabbed = -1;
        lit = null;
    }

    static void tick(@Nullable Page p) {
        if (Minecraft.getInstance().screen != null) {
            grabbed = -1;
            if (own != null) settle();
            return;
        }
        find(p);
        if (grabbed >= 0) drag(p);
        if (brief && grabbed < 0 && !Modes.up() && ClientBook.ticks - touched > 14) finish();
    }

    // ---- the wheel and the mode key

    /** With a point under the pointer it raises or sinks it; for a river it makes the bed deeper; and with the key to sneak the line gets wider. */
    static boolean wheel(@Nullable Page p, int by, boolean sneak) {
        if (!strung(p)) return false;
        int i = grabbed >= 0 ? grabbed : lit != null && !lit.between() ? lit.point : inHand() && wheeled >= 0 && ClientBook.ticks - touched < 16 ? wheeled : -1;
        if (i < 0 && sheet() && inHand() && !sneak) {
            if (split == 0) return true; // there is nothing yet that could swell
            if (path().size() > split + 1) swollen = Gesture.place(p);
        }
        if (i < 0 || sneak && lit != null && lit.line == null && own == null) return false;
        // Whoever just put a post is about to bend the bridge, or to say how tall the wall is.
        if (i == fresh && own == null && (p == Page.COMPASS && Gesture.shape() == Shape.Kind.WALL || p == Page.TRAIL && Op.span(Gesture.way) == Op.BRIDGE)) return false;
        if (lit != null && lit.line != null) {
            take(lit.line);
            brief = true;
        }
        if (sneak) {
            save();
            Gesture.widen(p, by);
            return true;
        }
        if (p == Page.RIVER) {
            if (own != null) save();
            Gesture.wheel(Mth.clamp(Gesture.amount() + by, 1, 12) - 3);
            return true;
        }
        raise(p, i, by);
        return true;
    }

    private static void raise(Page p, int i, int by) {
        if (wheeled != i || ClientBook.ticks - touched > 16 || STEPS.isEmpty()) {
            if (grabbed < 0 || !moved && !placed) save();
        } else changed();
        wheeled = i;
        moved |= grabbed >= 0;
        var was = path().get(i);
        double over = over(op0());
        if (p == Page.TRAIL && Op.span(Gesture.way) != Op.GROUND && i > 0 && i < last() && Gesture.arch() != 0) { // the arch it had stays, as heights of its points
            for (int k = 1; k < last() && k < marks.size(); k++) if ((held >> k & 1) == 0) hold(k, (int) Math.round(marks.get(k).y - over));
            Gesture.wheel(0);
            was = path().get(i);
        }
        int y = (held >> i & 1) != 0 || i >= marks.size() ? was.getY() : (int) Math.round(marks.get(i).y - over);
        int ground = ground(was.getX(), was.getZ(), y), to = y + by;
        var mc = Minecraft.getInstance();
        to = Mth.clamp(to, mc.level.getMinBuildHeight() + 1, mc.level.getMaxBuildHeight() - 2);
        if (ground != Terrain.NONE) to = Mth.clamp(to, ground - Op.MAX_AMOUNT, ground + Op.MAX_AMOUNT);
        hold(i, to);
        aloft = true;
        if (p == Page.TRAIL && Op.span(Gesture.way) == Op.GROUND && to == ground) { // on the land again, it goes with it
            held &= ~(1 << i);
            aloft = false;
        }
        if (grabbed >= 0) plane += by;
        Chime.note(Mth.clamp(4 + to - Math.max(ground, to - 6), 1, 9), 0.4f);
    }

    private static void hold(int i, int y) {
        path().set(i, path().get(i).atY(y));
        held |= 1 << i;
    }

    /** The way of the line that is meant, in the hand or drawn. */
    static List<Vec3> way() {
        var s = lit == null || lit.line == null ? null : SEEN.get(lit.line.id());
        return s == null ? Gesture.middle : s.way;
    }

    /** How high the point is that is told of. */
    static int high() {
        if (lit == null || lit.line == null) return high(told());
        var o = lit.line.op();
        if ((o.line().held() >> lit.point & 1) == 0) return 0;
        var at = o.points().get(lit.point);
        return over(bare(), at.getX(), at.getY(), at.getZ(), Terrain.surface(bare(), at.getX(), at.getZ(), at.getY()), o.type() == Op.Type.COMPASS);
    }

    /** How high that is over the land; and where it is under water, over the water, or, for a trail, over the bridge there would be. */
    private static int over(runo.core.View v, int x, int y, int z, int ground, boolean stands) {
        if (ground == Terrain.NONE) return 0;
        int top = ground;
        while (!v.get(x, top + 1, z).getFluidState().isEmpty()) top++;
        return y - (stands ? top + 1 : top > ground + 1 ? top + 1 : ground);
    }

    /** How high the point that is looked at is over the land, to say it. */
    static int high(int i) {
        if (i < 0 || i >= marks.size() || i >= path().size()) return 0;
        double over = over(op0());
        int y = (int) Math.round(marks.get(i).y - over), x = path().get(i).getX(), z = path().get(i).getZ(), ground = ground(x, z, y);
        return over(bare(), x, y, z, ground, ClientBook.page() == Page.COMPASS);
    }

    /** The point that is held or was just raised, and else the one under the pointer. */
    static int told() {
        return grabbed >= 0 ? grabbed : inHand() && wheeled >= 0 && ClientBook.ticks - touched < 16 ? wheeled : lit != null && lit.line == null && !lit.between() ? lit.point : -1;
    }

    /** The mode key is about the line under the pointer, or in the hand, and not about the next one. */
    static void aim() {
        if (inHand() || lit == null || lit.line == null) return;
        take(lit.line);
        brief = true;
    }

    /** Before how it goes is changed: for a line that was drawn that is a step of its own. */
    static void changing() {
        if (own != null) save();
    }

    /** Nothing came of it. */
    static void same() {
        if (own == null || STEPS.isEmpty()) return;
        var s = STEPS.pop();
        Gesture.set(s.set);
        Gesture.wheel(s.wheel);
        changed = !STEPS.isEmpty();
    }

    /** With the fan there is already a step for it, of a line that was drawn. */
    static void toggle(int what) {
        if (what == BLEND) {
            fades = !fades;
            if (fades && plain()) ClientBook.say(Component.translatable("runo.hud.fade.few"), ToClient.Tone.PLAIN);
        } else if (what != Line.LOOP) style ^= what;
        else if (first() > 2) {
            if (own == null) save();
            loop = !loop;
        }
        touched = ClientBook.ticks;
    }

    static boolean is(int what) {
        return what == BLEND ? fades : what == Line.LOOP ? loop : (style & what) != 0;
    }

    static void forget() {
        SEEN.clear();
        style = 0;
        fades = false;
    }

    // ---- what it looks like

    private static final int KNOT = 5;

    static void draw(Page p, int rgb, float shown) {
        double t = Light.time();
        if (inHand()) mine(p, rgb, t, shown);
        else if (Gesture.dragging()) rule(Gesture.middle, shown);
        else for (var s : seen(p)) {
            boolean on = lit != null && lit.line == s.line;
            if (on) {
                for (int i = 1; i < s.way.size(); i++) if (i != s.gap) Light.line(s.way.get(i - 1), s.way.get(i), 0.05f, Light.fade(rgb, 0.5f * shown));
                rules(s.way, s.gap, shown);
            }
            for (int i = 0; i < s.marks.size(); i++) {
                var at = s.marks.get(i);
                double far = Light.far(at);
                if (on && i == lit.point) mark(at, Light.GOLD, true, t, shown);
                else Light.billboard(at.add(0, 0.35, 0), (float) Math.max(0.15, far * 0.006), (float) t * 0.5f, Light.GEM, Light.fade(rgb, (on ? 0.9f : 0.55f) * shown));
            }
        }
    }

    private static void mine(Page p, int rgb, double t, float shown) {
        var mid = Gesture.middle;
        if (p == Page.TRAIL && Op.span(Gesture.way) == Op.TUNNEL) Light.through(() -> { // it is inside the hill, and has to be seen from outside
            for (int i = 1; i < mid.size(); i++) Light.line(mid.get(i - 1), mid.get(i), 0.09f, Light.fade(rgb, 0.5f * shown));
        });
        for (int i = 1; i < mid.size(); i++) {
            if (i == gap) continue;
            float walk = (float) Math.pow(Math.max(0, Math.cos((i * 0.5 - t * 7) * 0.42)), 18);
            Light.line(mid.get(i - 1), mid.get(i), 0.05f + 0.05f * walk, Light.fade(Light.mix(rgb, Light.PALE, walk), (0.55f + 0.45f * walk) * shown));
        }
        rules(mid, gap, shown);
        int n = Math.min(marks.size(), path().size()), told = told();
        for (int i = 0; i < n; i++) {
            boolean on = i == grabbed || grabbed < 0 && lit != null && lit.point == i;
            mark(marks.get(i), on ? Light.GOLD : i == n - 1 ? Light.PALE : rgb, on, t, shown);
        }
        if (told >= 0 && told < n) height(marks.get(told), high(told), shown);
        if (lit != null && lit.between() && grabbed < 0) { // one more would be here
            float size = (float) Math.max(0.3, Light.far(lit.at) * 0.014);
            Light.billboard(lit.at, size * 1.5f, 0, Light.RING, Light.fade(Light.GOLD, 0.9f * shown));
            Light.billboard(lit.at, size, 0, Light.PLUS, Light.fade(Light.PALE, shown));
        }
        if (n < 2 || grabbed >= 0 || waits()) return;
        // The place that ends it asks to be touched.
        boolean closes = Gesture.closes();
        WorldView.hoop(marks.get(n - 1), closes ? 1.1 : 0.75 + 0.2 * Light.pulse(3, 0), t * 2.4, closes ? Light.GOLD : rgb, closes ? shown : 0.6f * shown);
    }

    /** A post with a gem; what can be taken now is larger, in gold, with a ring at its foot, and never too small to be seen from where one is. */
    private static void mark(Vec3 at, int rgb, boolean on, double t, float shown) {
        WorldView.post(at, rgb, shown);
        float far = (float) Light.far(at);
        Light.billboard(at.add(0, 1.25, 0), Math.max(on ? 0.5f : 0.3f, far * (on ? 0.014f : 0.007f)), (float) t, Light.GEM, Light.fade(rgb, shown));
        if (on) WorldView.hoop(at, Math.max(0.8, far * 0.018), t * 2.4, Light.GOLD, shown);
    }

    private static void rules(List<Vec3> way, int gap, float shown) {
        rule(way.subList(0, Math.min(gap, way.size())), shown);
        if (gap < way.size()) rule(way.subList(gap, way.size()), shown);
    }

    /** A knot at every fifth block along it and a number at every tenth, or fewer when it is long. */
    private static void rule(List<Vec3> way, float shown) {
        double all = 0;
        for (int i = 1; i < way.size(); i++) all += way.get(i).distanceTo(way.get(i - 1));
        int every = all > 160 ? 50 : all > 80 ? 20 : 10;
        double gone = 0;
        for (int i = 1, next = KNOT; i < way.size(); i++) {
            double l = way.get(i).distanceTo(way.get(i - 1));
            for (; gone + l >= next && l > 0; next += KNOT) {
                var at = way.get(i - 1).lerp(way.get(i), (next - gone) / l);
                boolean big = next % every == 0;
                Light.billboard(at, big ? 0.2f : 0.11f, 0, Light.DOT, Light.fade(Light.PALE, 0.9f * shown));
                if (big && all - next > 2) number(at.add(0, 0.55, 0), next, shown);
            }
            gone += l;
        }
        if (all >= 3) number(way.get(way.size() - 1).add(0, 2.35, 0), (int) Math.round(all), shown);
    }

    /** The string from a point down to the land, with a knot at each block. */
    private static void height(Vec3 at, int high, float shown) {
        if (Math.abs(high) < 2) return;
        var foot = at.subtract(0, high, 0);
        Light.line(at, foot, 0.05f, Light.fade(Light.GOLD, 0.8f * shown));
        int n = Math.abs(high);
        for (int i = 1; i <= n; i++) Light.billboard(foot.lerp(at, (double) i / n), i % KNOT == 0 ? 0.22f : 0.1f, 0, Light.DOT, Light.fade(Light.PALE, 0.9f * shown));
        WorldView.hoop(foot, 0.5, 0, Light.GOLD, 0.6f * shown);
    }

    private static void number(Vec3 at, int n, float shown) {
        double far = Light.far(at);
        if (far > 90) return;
        Light.number(at, String.valueOf(n), (float) Math.max(0.22, far * 0.015), Light.fade(Light.PALE, (float) Math.min(1, (90 - far) / 20) * shown));
    }

    /** What can be done with what is under the pointer. */
    static List<Hints.Row> does() {
        if (grabbed >= 0 || lit == null || rests()) return List.of();
        if (lit.between()) {
            var more = new Hints.Row("one_here", Cue.use(Cue.How.CLICK).on(Cue.Where.LINE));
            return mix() == 0 ? List.of(more) : List.of(more, new Hints.Row("blend", Cue.wheel().on(Cue.Where.LINE)));
        }
        if (Gesture.closes()) return List.of(new Hints.Row(sheet() && split == 0 ? "other_line" : "done", Cue.use(Cue.How.CLICK).on(Cue.Where.LAST)));
        if (inHand() && lit.point == 0 && first() > 2 && fresh < 0) return List.of(new Hints.Row(loop ? "open" : "loop", Cue.use(Cue.How.CLICK).on(Cue.Where.FIRST)));
        return fresh >= 0 ? List.of() : List.of(new Hints.Row("move", Cue.use(Cue.How.HOLD).on(Cue.Where.POINT)), new Hints.Row(ClientBook.page() == Page.RIVER ? "depth" : "height", Cue.wheel().on(Cue.Where.POINT)));
    }

    /** Whether the first line of a surface is done and nothing was said of the other yet. */
    static boolean turnsOver() {
        return grabbed < 0 && !rests() && waits() && lit == null && !Gesture.dragging();
    }
}
