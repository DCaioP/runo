package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.BlockItem;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.book.Page;
import runo.client.Cue.How;
import runo.client.Cue.Where;
import runo.core.Op;
import runo.core.Shape;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What the hands can do now, beside the view: a line for each thing, the gesture as a picture before the word for it. The line of what is being done
 * answers. It leaves once it had time to be read.
 */
final class Hints {
    /**
     * One thing that can be done.
     *
     * @param id   its word is runo.do.id, unless it says another
     * @param rank what goes first where there is no room for all: the highest
     */
    record Row(String id, Cue cue, Component says, int rank) {
        Row(String id, Cue cue, int rank) {
            this(id, cue, word(id), rank);
        }

        Row(String id, Cue cue) {
            this(id, cue, 0);
        }

        boolean same(Row o) {
            return id.equals(o.id) && cue.equals(o.cue) && says.equals(o.says);
        }
    }

    /** A line of the panel: when it came, and when it was last done. */
    private static final class Line {
        final Row row;
        final double from;
        double done = -9;

        Line(Row row, double from) {
            this.row = row;
            this.from = from;
        }
    }

    /** Seconds the panel stays, and those that a line which was just used is kept for, though something else is in its place already. */
    private static final double STAYS = 14, KEPT = 0.35;
    /** The most and the least a line is high, and the widest the words of one may be, in every language. */
    private static final int LOOSE = 15, TIGHT = 13, HEAD = 13, FOOT = 16;
    static final int WORDS = 104;

    /** Xaero's minimap lives in the upper left corner: this goes to the other side then, above the bill. */
    private static boolean right = net.minecraftforge.fml.ModList.get().isLoaded("xaerominimap") || net.minecraftforge.fml.ModList.get().isLoaded("xaerominimapfair");

    private static List<Line> lines = new ArrayList<>();
    @Nullable private static Page page;
    private static boolean bare, wields;
    private static double since = -99;

    private Hints() {}

    private static Component word(String id) {
        return Component.translatable("runo.do." + id);
    }

    // ---- what each page does

    /** What a page does with nothing begun and nothing chosen: what the guide tells of it. */
    static List<Row> of(Page p) {
        var l = new ArrayList<Row>();
        switch (p) {
            case PLUMB -> {
                l.add(new Row("measure", Cue.use(How.CLICK)));
                l.add(new Row("mirror", Cue.of(Keys.MODE, How.CLICK)));
            }
            case STAKE -> {
                l.add(new Row("area", Cue.use(How.DRAG)));
                l.add(new Row("whole", Cue.use(How.CLICK)));
                l.add(new Row("face", Cue.hit(How.DRAG)));
                l.add(new Row("unmark", Cue.hit(How.CLICK).sneaking()));
            }
            case PLAIN -> l.add(new Row("level", Cue.use(How.HOLD)));
            case WIND -> l.add(new Row("smooth", Cue.use(How.HOLD)));
            case SLOPE -> l.add(new Row("ramp", Cue.use(How.DRAG)));
            case SPROUT, MOUNTAIN -> l.add(new Row("raise", Cue.use(How.PULL)));
            case WELL -> l.add(new Row("sink", Cue.use(How.PUSH)));
            case MOSS -> {
                l.add(new Row("pick", Cue.hit(How.CLICK)));
                l.add(new Row("paint", Cue.use(How.HOLD)));
                l.add(new Row("forget", Cue.hit(How.CLICK).sneaking(), 1));
            }
            case PLATE -> {
                l.add(new Row("copy", Cue.hit(How.CLICK)));
                l.add(new Row("carry", Cue.hit(How.CLICK).sneaking(), 2));
                l.add(new Row("place", Cue.use(How.CLICK)));
                l.add(new Row("row", Cue.use(How.DRAG)));
            }
            case LINK -> {
                l.add(new Row("tie", Cue.use(How.CLICK)));
                l.add(new Row("tie_monolith", Cue.use(How.CLICK)));
            }
            case RIVER -> {
                l.add(new Row("river", Cue.use(How.DRAG)));
                l.add(new Row("bend", Cue.hit(How.CLICK).drawing()));
            }
            case PEBBLE -> l.add(new Row("sculpt", Cue.use(How.HOLD)));
            case RAIN -> l.add(new Row("rain", Cue.use(How.HOLD)));
            case TIDE -> {
                l.add(new Row("height", Cue.use(How.BOTH)));
                l.add(new Row("water", Cue.use(How.CLICK)));
            }
            case SEED -> {
                l.add(new Row("sow", Cue.use(How.HOLD)));
                l.add(new Row("pick_plant", Cue.hit(How.CLICK)));
                l.add(new Row("forget", Cue.hit(How.CLICK).sneaking(), 1));
            }
            case TRAIL -> {
                l.add(new Row("post", Cue.use(How.CLICK)));
                l.add(new Row("done", Cue.use(How.CLICK).on(Where.LAST)));
                l.add(new Row("freehand", Cue.use(How.DRAG)));
                l.add(new Row("pick", Cue.hit(How.CLICK)));
            }
            case COMPASS -> {
                l.add(new Row("shape", Cue.use(How.DRAG)));
                l.add(new Row("tall", Cue.wheel().drawing()));
                l.add(new Row("pick", Cue.hit(How.CLICK)));
            }
        }
        if (p.max > 0 && p != Page.PLATE) l.add(size(p));
        return l;
    }

    /** What the wheel does with the key to sneak. */
    private static Row size(Page p) {
        return new Row(p == Page.SLOPE || p == Page.RIVER || p == Page.TRAIL ? "width" : p == Page.COMPASS ? "hollow" : "size", Cue.wheel().sneaking(), 1);
    }

    /** Its other ways, which are as good as other pages: the guide has scenes of them too. */
    static List<Row> of(String way) {
        var l = new ArrayList<Row>();
        switch (way) {
            case "mirrored" -> {
                l.add(new Row("same", Cue.use(How.HOLD)));
                l.add(new Row("quarters", Cue.of(Keys.MODE, How.CLICK)));
            }
            case "steps" -> {
                l.add(new Row("steps", Cue.use(How.DRAG)));
                l.add(new Row("pick", Cue.hit(How.CLICK)));
                l.add(size(Page.SLOPE));
            }
            case "grove" -> {
                l.add(new Row("sow_copies", Cue.use(How.HOLD)));
                l.add(new Row("copy", Cue.hit(How.CLICK)));
                l.add(size(Page.PLATE));
            }
            case "reap" -> {
                l.add(new Row("cut", Cue.use(How.HOLD)));
                l.add(new Row("only_this", Cue.hit(How.CLICK)));
                l.add(new Row("any_plant", Cue.hit(How.CLICK).sneaking()));
                l.add(size(Page.SEED));
            }
            case "fade" -> {
                l.add(new Row("fade", Cue.use(How.DRAG)));
                l.add(new Row("blend", Cue.wheel().drawing()));
                l.add(new Row("pick", Cue.hit(How.CLICK)));
                l.add(size(Page.MOSS));
            }
            case "far" -> {
                l.add(new Row("far_place", Cue.use(How.CLICK)));
                l.add(new Row("far_take", Cue.hit(How.CLICK)));
            }
            default -> throw new IllegalArgumentException(way);
        }
        return l;
    }

    /** What can really be done at this moment. */
    static List<Row> now() {
        var l = new ArrayList<Row>();
        var o = Minecraft.getInstance().options;
        var me = Minecraft.getInstance().player;
        var p = ClientBook.page();
        if (ClientBook.book == null || me == null) return l;
        if (ClientBook.wields()) {
            l.add(new Row("break", Cue.hit(How.HOLD)));
            l.add(new Row("other_tool", Cue.wheel().orDigits()));
            l.add(new Row("to_runes", Cue.of(Keys.TOOLS, How.CLICK)));
        } else if (ClientBook.book.bare()) {
            boolean block = me.getMainHandItem().getItem() instanceof BlockItem, far = Spyglass.ready();
            if (block) l.add(new Row("place_block", Cue.use(How.CLICK)));
            l.add(new Row("break", Cue.hit(How.HOLD)));
            if (far && block) l.add(of("far").get(0));
            if (far) l.add(of("far").get(1));
            l.add(new Row("take_block", Cue.of(o.keyPickItem, How.CLICK)));
            l.add(new Row("to_rune", Cue.wheel().orDigits()));
        } else if (p != null) page(l, p, me.blockPosition());
        l.removeIf(r -> !r.cue.works());
        return l;
    }

    private static void page(List<Row> l, Page p, net.minecraft.core.BlockPos at) {
        if (Lines.sheet() || Lines.strung(p) && Lines.inHand()) {
            line(l, p);
            return;
        }
        boolean stuff = !ClientBook.plan.isEmpty();
        if (p == Page.PLUMB && Gesture.fold > 0) {
            l.add(new Row("mirror_here", Cue.use(How.CLICK)));
            if (ClientBook.flip() != null) l.add(new Row("mirror_off", Cue.hit(How.CLICK)));
        } else if (p == Page.SLOPE && Gesture.ramp > 0) l.addAll(of("steps"));
        else if (p == Page.PLATE && Gesture.grove > 0 && stuff) l.addAll(of("grove"));
        else if (Gesture.reaping()) l.addAll(of("reap"));
        else if (Gesture.fades()) l.addAll(of("fade"));
        else l.addAll(of(p));

        switch (p) { // what is only sometimes so
            case STAKE -> {
                if (ClientBook.selection() == null) drop(l, "face", "unmark");
            }
            case SPROUT, WELL, MOUNTAIN -> {
                l.add(1, new Row("by_one", Cue.wheel().drawing(), 2));
                if (Gesture.whole(p)) drop(l, "size");
                if (p != Page.MOUNTAIN) l.add(new Row(Gesture.whole(p) ? "brush" : "whole_face", Cue.of(Keys.MODE, How.CLICK)));
            }
            case WIND -> {
                l.add(new Row("stronger", Cue.of(Keys.MODE, How.CLICK)));
                l.add(new Row("softer", Cue.of(Keys.MODE, How.CLICK).sneaking()));
            }
            case MOSS, SEED -> {
                if (ClientBook.mix().isEmpty()) drop(l, "forget", "any_plant");
                l.add(new Row("list", Cue.of(Keys.MODE, How.CLICK).sneaking()));
                if (p == Page.MOSS && !Agenda.drawn()) l.add(new Row("pairs", Cue.of(Keys.BLOCKS, How.CLICK), Component.translatable("runo.pairs.title"), 1));
            }
            case PLATE -> {
                if (!stuff) drop(l, "place", "row");
                if (!stuff || Gesture.grove > 0) break;
                if (ClientBook.planMoves) drop(l, "row");
                else l.add(new Row("gap", Cue.wheel().drawing(), 3));
                l.add(new Row("turn", Cue.of(Keys.MODE, How.CLICK)));
                l.add(new Row("flip", Cue.of(Keys.MODE, How.CLICK).sneaking()));
            }
            case RIVER -> {
                l.add(2, new Row("depth", Cue.wheel().drawing()));
                l.add(1, new Row("by_points", Cue.use(How.CLICK)));
            }
            case TRAIL -> {
                drop(l, "done");
                if (!Gesture.mixes(p)) drop(l, "pick");
                l.add(new Row("molds", Cue.of(Keys.MODE, How.CLICK).sneaking()));
            }
            case COMPASS -> {
                var k = Gesture.shape();
                if (!k.strung()) break;
                l.set(1, new Row(k == Shape.Kind.LINE ? "arch" : "tall", Cue.wheel().drawing()));
                l.add(1, new Row("by_points", Cue.use(How.CLICK)));
                l.set(l.size() - 1, new Row("thick", Cue.wheel().sneaking(), 1));
            }
            case TIDE -> {
                l.add(1, new Row("by_one", Cue.wheel().drawing(), 1));
                l.add(new Row("lake_end", Cue.hit(How.DRAG), 2));
                if (Shore.lined()) l.add(new Row("no_line", Cue.hit(How.CLICK), 2));
                if (!Shore.sized()) drop(l, "size");
            }
            default -> { }
        }
        for (int i = 0; i < l.size(); i++) { // these say what the way they are in is called
            if (l.get(i).id.equals("sculpt")) l.set(i, new Row("sculpt." + Gesture.sculpt, l.get(i).cue, called("runo.mode.pebble." + Gesture.sculpt), 0));
            if (l.get(i).id.equals("rain") && Gesture.rain > 0) l.set(i, new Row("rain." + Gesture.rain, l.get(i).cue, called("runo.mode.rain." + Gesture.rain), 0));
        }
        if (Gesture.raises(p)) l.add(new Row("hollow", Cue.of(Keys.MODE, How.HOLD), 1));
        if (p.op != null && (ClientBook.draftAt(at) != null || Gesture.aim != null && ClientBook.draftAt(Gesture.aim.getBlockPos()) != null)) l.add(new Row("rub", Cue.hit(How.HOLD).on(Where.DRAWN)));
    }

    /** With points in the hand, or about to: also of a surface, which is made of two such lines. */
    private static void line(List<Row> l, Page p) {
        boolean sheet = Lines.sheet(), begun = Lines.inHand(), second = sheet && Lines.split > 0;
        if (!begun) {
            l.add(new Row("first_line", Cue.use(How.CLICK)));
            l.add(new Row("line_once", Cue.use(How.DRAG)));
            l.add(new Row("pick", Cue.hit(How.CLICK)));
            l.add(new Row("thick", Cue.wheel().sneaking(), 1));
            return;
        }
        l.add(new Row("one_more", Cue.use(How.CLICK)));
        boolean two = Gesture.path.size() > 1;
        if (two && !Lines.waits()) l.add(new Row(sheet && !second ? "other_line" : "done", Cue.use(How.CLICK).on(Where.LAST)));
        if (Lines.first() > 2 && !second) l.add(new Row(Lines.loop ? "open" : "loop", Cue.use(How.CLICK).on(Where.FIRST), 3));
        if (two) l.add(new Row("between", Cue.use(How.CLICK).on(Where.LINE), 1));
        l.add(new Row("move", Cue.use(How.HOLD).on(Where.POINT)));
        if (p != Page.RIVER) l.add(new Row("height", Cue.wheel().on(Where.POINT)));
        l.add(new Row("remove", Cue.hit(How.CLICK).on(Where.POINT)));
        l.add(new Row("last_back", Cue.hit(How.CLICK).on(Where.BESIDE)));
        if (Lines.mix() > 0) l.add(new Row("blend", Cue.wheel().on(Where.LINE), 2));
        if (p == Page.RIVER) l.add(new Row("depth", Cue.wheel()));
        else if (second) l.add(new Row("swell", Cue.wheel().on(Where.BESIDE)));
        else if (p == Page.TRAIL && Op.span(Gesture.way) == Op.BRIDGE || p == Page.COMPASS && Gesture.shape() == Shape.Kind.LINE) l.add(new Row("arch", Cue.wheel().on(Where.BESIDE)));
        else if (p == Page.COMPASS && !sheet) l.add(new Row("tall", Cue.wheel().on(Where.BESIDE)));
        l.add(new Row(p == Page.COMPASS ? "thick" : "width", Cue.wheel().sneaking(), 4));
    }

    private static void drop(List<Row> l, String... ids) {
        l.removeIf(r -> List.of(ids).contains(r.id));
    }

    /** A line that is called what something else is called already. */
    static Row named(String id, Cue cue, String key) {
        return new Row(id, cue, called(key), 0);
    }

    private static Component called(String key) {
        return Component.literal(Hud.capital(Component.translatable(key).getString()));
    }

    /** The same in words, for where there is only room for those. */
    static List<String> told(List<Row> rows) {
        return rows.stream().filter(r -> r.cue.works()).map(r -> r.cue.told() + ": " + r.says.getString()).toList();
    }

    /** What is true of every page. */
    private static List<Row> foot() {
        var l = new ArrayList<Row>();
        var p = ClientBook.page();
        if (p != null && (Modes.of(p).size() > 1 || Lines.strung(p))) l.add(new Row("modes", Cue.of(Keys.MODE, How.HOLD)));
        l.add(new Row("undo", Cue.of(Keys.UNDO, How.CLICK)));
        l.add(new Row("close", Cue.of(Keys.BOOK, How.CLICK)));
        l.removeIf(r -> !r.cue.works());
        return l;
    }

    // ---- what is being done

    /** Something that went down: when, on what, and when it came up again. */
    private static final class Press {
        final double at = ClientBook.seconds;
        final boolean sneak = down(Minecraft.getInstance().options.keyShift);
        @Nullable final Where on = pointed();
        final boolean apart = apart();
        final boolean idle = Deed.kind() == Deed.Kind.NEAR || ClientBook.page() == Page.TIDE && Shore.wet(); // with paint so near that click picks nothing, and on the water it brings none
        double up = Double.MAX_VALUE;
    }

    /** Seconds a tap is seen for at least, and after which it is no tap. */
    private static final double SEEN = 0.18, TAP = 0.24;
    private static final Map<InputConstants.Key, Press> PRESSES = new HashMap<>();
    private static double turnedAt = -9;
    private static int turned;
    private static boolean turnedLow;
    @Nullable private static Where turnedOn;

    static boolean down(KeyMapping k) {
        return k.isDown();
    }

    /** Any key or button, as it goes down or up, before the game knows of it: what it is on may be gone right after. */
    static void struck(InputConstants.Key key, boolean down) {
        var was = PRESSES.get(key);
        if (!down) {
            if (was != null && was.up == Double.MAX_VALUE) was.up = ClientBook.seconds;
        } else if (ClientBook.open() && Minecraft.getInstance().screen == null && (was == null || was.up != Double.MAX_VALUE)) {
            PRESSES.put(key, new Press());
            mark(); // now, for the lines of a moment later may be others already
        }
    }

    static void turned(int by) {
        turnedAt = ClientBook.seconds;
        turned = by;
        turnedLow = down(Minecraft.getInstance().options.keyShift);
        turnedOn = pointed();
        mark();
    }

    /** What the pointer is on, of what makes a difference. */
    @Nullable
    private static Where pointed() {
        var p = ClientBook.page();
        if (p == null) return null;
        if (Gesture.closes()) return Where.LAST;
        var on = Lines.strung(p) && !Lines.rests() ? Lines.lit : null;
        if (on != null) return on.between() ? Where.LINE : on.line() == null && on.point() == 0 && Lines.first() > 2 ? Where.FIRST : Where.POINT;
        return Gesture.overDrawn() ? Where.DRAWN : null;
    }

    /** Two lines with the same gesture: the one, and the other. */
    private static final List<String> NEAR = List.of("tie", "place_block", "break"), FAR = List.of("tie_monolith", "far_place", "far_take");

    /** Whether what is pointed at asks for the other of the two: a Monolith to tie, a block out of reach. */
    private static boolean apart() {
        var mc = Minecraft.getInstance();
        if (ClientBook.book != null && ClientBook.book.bare()) return Spyglass.aim != null;
        return ClientBook.page() == Page.LINK && mc.level != null && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult hit && mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof runo.block.MonolithBlock;
    }

    /** How well a line goes with where the pointer was: 0 not at all. */
    private static int suits(Cue c, @Nullable Where on) {
        var at = c.where();
        if (at == on) return 3;
        if (on == Where.LAST || on == Where.FIRST) return at == Where.POINT ? 2 : at == null && c.how() == How.WHEEL ? 1 : 0;
        if (on == Where.POINT || on == Where.LINE) return c.how() == How.WHEEL && (at == null || on == Where.LINE && at == Where.BESIDE) ? 1 : 0;
        return at == null || at == Where.BESIDE ? 1 : 0;
    }

    /** Which of them is being done with that key: at first the one that is a tap, if there is any, and then the one that takes longer. */
    @Nullable
    private static Row done(List<Row> rows, InputConstants.Key key, Press w) {
        double now = ClientBook.seconds;
        if (now > Math.max(w.up, w.at + SEEN)) return null;
        Row tap = null, hold = null;
        int best = 0, most = 0;
        for (var r : rows) {
            var c = r.cue;
            if (c.sneak() != w.sneak || !(c.key() != null && c.key().getKey().equals(key) || c.digits() && digit(key))) continue;
            if (c.during() != null && !down(c.during()) || (w.apart ? NEAR : FAR).contains(r.id)) continue;
            if (w.idle && (r.id.equals("pick") || r.id.equals("water"))) continue;
            int k = suits(c, w.on) == 0 ? 0 : suits(c, w.on) + (c.during() != null ? 4 : 0);
            if (c.how() == How.CLICK || c.how() == How.WHEEL ? k > best : k > most) {
                if (c.how() == How.CLICK || c.how() == How.WHEEL) {
                    tap = r;
                    best = k;
                } else {
                    hold = r;
                    most = k;
                }
            }
        }
        boolean brief = Math.min(now, w.up) - w.at < TAP;
        return tap == null || most > best || !brief && hold != null ? hold : tap;
    }

    private static boolean digit(InputConstants.Key key) {
        for (var k : Minecraft.getInstance().options.keyHotbarSlots) if (k.getKey().equals(key)) return true;
        return false;
    }

    /** And with the wheel. */
    @Nullable
    private static Row spun(List<Row> rows) {
        if (since(turnedAt) > 0.3) return null;
        Row best = null;
        int most = 0;
        for (var r : rows) {
            var c = r.cue;
            if (c.how() != How.WHEEL || c.sneak() != turnedLow || c.during() != null && !down(c.during())) continue;
            int k = suits(c, turnedOn) == 0 ? 0 : suits(c, turnedOn) + (c.during() != null ? 4 : 0);
            if (k > most) {
                most = k;
                best = r;
            }
        }
        return best;
    }

    private static double since(double at) {
        return ClientBook.seconds - at;
    }

    /** All that are being done now. */
    private static List<Row> doing(List<Row> rows) {
        var l = new ArrayList<Row>();
        PRESSES.forEach((key, w) -> {
            var r = done(rows, key, w);
            if (r != null) l.add(r);
        });
        var r = spun(rows);
        if (r != null) l.add(r);
        return l;
    }

    private static void mark() {
        for (var r : doing(lines.stream().map(x -> x.row).toList())) for (var x : lines) if (x.row == r) x.done = ClientBook.seconds;
    }

    // ---- once a tick

    static void tick() {
        if (Minecraft.getInstance().screen != null || !ClientBook.open()) PRESSES.clear();
        PRESSES.values().removeIf(w -> since(Math.max(w.up, w.at)) > 2 && w.up != Double.MAX_VALUE);
        if (ClientBook.book == null || !ClientBook.open()) {
            lines = new ArrayList<>();
            return;
        }
        var want = now();
        var p = ClientBook.page();
        boolean other = p != page || bare != ClientBook.book.bare() || wields != ClientBook.wields();
        if (!other && want.size() == lines.size()) {
            boolean same = true;
            for (int i = 0; i < want.size() && same; i++) same = want.get(i).same(lines.get(i).row);
            if (same) return;
        }
        if (!other && lines.stream().anyMatch(x -> since(x.done) < KEPT)) return; // what was just done is seen to be done first
        boolean gone = since(since) > STAYS, fresh = other || gone;
        page = p;
        bare = ClientBook.book.bare();
        wields = ClientBook.wields();
        var next = new ArrayList<Line>();
        int late = 0;
        boolean told = false;
        for (var r : want) {
            var old = fresh ? null : lines.stream().filter(x -> x.row.same(r)).findFirst().orElse(null);
            if (old == null) told |= lines.stream().noneMatch(x -> x.row.same(r));
            next.add(old != null ? old : new Line(r, ClientBook.seconds + 0.045 * late++));
        }
        lines = next;
        if (fresh && told || other) since = ClientBook.seconds;
        else if (told) since = ClientBook.seconds - 0.2; // it is there already; with something new to tell it stays for as long again
    }

    // ---- as it is seen

    /** What was drawn last, for whoever wants to know: where it began, how wide and how high it is, and how many lines there were no room for. */
    static int[] seen = new int[5];

    static void draw(GuiGraphics g, Font f, int w, int h, int bill) {
        double t = since(since);
        float a = (float) Math.min(1, Math.min(t * 5, (STAYS - t) * 1.5));
        seen[2] = 0;
        if (lines.isEmpty() || a < 0.05f) return;
        boolean still = Config.EFFECTS.get() == 0 || Config.STEADY_LIGHT.get();
        var rows = new ArrayList<>(lines);
        int top = 6, low = right ? bill - 6 : Math.max(h * 2 / 5, Math.min(h * 11 / 20, 20 + HEAD + rows.size() * LOOSE + FOOT));
        // Less air between them first, and then the ones that matter least go.
        int room = low - top - HEAD - FOOT, high = Mth.clamp(room / Math.max(1, rows.size()), TIGHT, LOOSE);
        while (rows.size() * high > room && rows.size() > 2) {
            var least = rows.get(rows.size() - 1);
            for (var x : rows) if (x.row.rank > least.row.rank) least = x;
            rows.remove(least);
            high = Mth.clamp(room / rows.size(), TIGHT, LOOSE);
        }
        if (rows.size() * high > room) return; // a long bill has more to say
        mark();

        var foot = foot();
        boolean spots = rows.stream().anyMatch(x -> x.row.cue.where() != null);
        int keys = rows.stream().mapToInt(x -> x.row.cue.wide(f)).max().orElse(0) + Cue.SIGN, words = rows.stream().mapToInt(x -> f.width(x.row.says)).max().orElse(0);
        var name = bare || wields ? called("runo.hud.by_hand") : ClientBook.stackOf(ClientBook.book.page()).getHoverName();
        int text = 6 + keys + 5 + (spots ? Cue.SPOT + 3 : 0);
        int wide = Math.max(Math.max(text + words + 6, 12 + f.width(name)), 12 + Mth.ceil(footWide(f, foot) * less())), tall = HEAD + rows.size() * high + FOOT;
        int x = right ? w - wide - 6 : 4, y = low - tall;
        seen = new int[]{x, y, wide, tall, lines.size() - rows.size()};

        g.fill(x, y, x + wide, y + tall, Light.fade(0x140C0A, 0.58f * a));
        g.fill(x, y, x + 1, y + tall, Light.fade(0xFFC94A, a));
        g.drawString(f, name, x + 6, y + 3, Light.fade(0xFFE6A0, a), true);
        y += HEAD;
        for (int i = 0; i < rows.size(); i++) {
            var r = rows.get(i);
            float in = still ? 1 : Motion.ease((float) (since(r.from) / 0.22)), b = a * in, glow = Mth.clamp(1 - (float) (since(r.done) - 0.05) / 0.3f, 0, 1);
            boolean lit = since(r.done) < 0.05;
            int off = still ? 0 : Math.round((1 - in) * (right ? 10 : -10)), ry = y + i * high;
            if (i % 2 == 0) g.fill(x + 1, ry, x + wide, ry + high, Light.fade(0xFFE6A0, 0.075f * a));
            if (glow > 0) {
                g.fill(x + 1, ry, x + wide, ry + high, Light.fade(0xFFB52E, 0.3f * glow * a));
                g.fill(x + 1, ry, x + 3, ry + high, Light.fade(0xFFE08A, glow * a));
            }
            if (b < 0.05f) continue;
            var c = r.row.cue;
            int cy = ry + (high - Cue.HIGH) / 2;
            boolean spinning = spinning(r.row, lit);
            c.draw(g, f, x + 6 + keys - Cue.SIGN - c.wide(f) + off, cy, lit, spinning ? (float) since(turnedAt) : 9, spinning ? turned : 0, b, Cue.Ink.NIGHT);
            if (c.where() != null) Cue.spot(g, c.where(), x + text - Cue.SPOT - 3 + off, ry + (high - Cue.SPOT) / 2, b);
            g.drawString(f, r.row.says, x + text + off, ry + (high - 8) / 2 + 1, Light.fade(Light.mix(0xEFE0BD, 0xFFFFFF, glow), b), true);
        }
        y += rows.size() * high;
        g.fill(x + 6, y + 2, x + wide - 6, y + 3, Light.fade(0xB89A5A, 0.4f * a));
        g.pose().pushPose();
        g.pose().translate(x + 6, y + 4, 0);
        g.pose().scale(less(), less(), 1);
        foot(g, f, foot, a);
        g.pose().popPose();
    }

    /** The last line is smaller, by one whole point of the screen for each of its own: so its letters stay as sharp as the others. */
    private static float less() {
        int k = (int) Minecraft.getInstance().getWindow().getGuiScale();
        return k < 3 ? 1 : (k - 1f) / k;
    }

    private static boolean spinning(Row r, boolean lit) {
        return lit && since(turnedAt) < 0.3 && (r.cue.how() == How.WHEEL);
    }

    private static int footWide(Font f, List<Row> foot) {
        int w = -7;
        for (var r : foot) w += r.cue.wide(f) + (r.cue.how() == How.CLICK ? 0 : Cue.SIGN) + 3 + f.width(r.says) + 7;
        return w;
    }

    private static void foot(GuiGraphics g, Font f, List<Row> foot, float a) {
        int x = 0, y = 0;
        var on = doing(foot);
        for (var r : foot) {
            boolean lit = on.contains(r);
            r.cue.draw(g, f, x, y, lit, 9, 0, a * (lit ? 1 : 0.75f), Cue.Ink.NIGHT);
            x += r.cue.wide(f) + (r.cue.how() == How.CLICK ? 0 : Cue.SIGN) + 3;
            g.drawString(f, r.says, x, y + 2, Light.fade(lit ? 0xFFE6A0 : 0xA89878, a), true);
            x += f.width(r.says) + 7;
        }
    }

    // ---- the same pictures elsewhere

    /** One after the other on a single line, its middle there: under the crosshair, for what it is on. */
    static void strip(GuiGraphics g, Font f, List<Row> rows, int x, int y, float a) {
        rows = rows.stream().filter(r -> r.cue.works()).toList();
        if (rows.isEmpty()) return;
        int w = stripWide(f, rows);
        x -= w / 2;
        g.fill(x - 4, y - 3, x + w + 4, y + Cue.HIGH + 2, Light.fade(0x140C0A, 0.45f * a));
        var on = doing(rows);
        for (var r : rows) {
            boolean lit = on.contains(r), spins = spinning(r, lit);
            r.cue.draw(g, f, x, y, lit, spins ? (float) since(turnedAt) : 9, spins ? turned : 0, a, Cue.Ink.NIGHT);
            x += r.cue.wide(f) + (r.cue.how() == How.CLICK ? 0 : Cue.SIGN) + 3;
            g.drawString(f, r.says, x, y + 2, Light.fade(lit ? 0xFFF3C4 : 0xFFE08A, a), true);
            x += f.width(r.says) + 9;
        }
    }

    static int stripWide(Font f, List<Row> rows) {
        int w = -9;
        for (var r : rows) w += r.cue.wide(f) + (r.cue.how() == How.CLICK ? 0 : Cue.SIGN) + 3 + f.width(r.says) + 9;
        return w;
    }

    /** A key and what it is for, in a panel, where the words were written with the key in them. */
    record Keyed(KeyMapping key, Component says) {
        /** {@code words} begin with the place for the key, in every language. */
        static Keyed of(KeyMapping key, String words) {
            return new Keyed(key, Component.literal(Component.translatable(words, "").getString().strip()));
        }

        int wide(Font f) {
            return Cue.keys(f, key) + 3 + f.width(says);
        }

        /** {@code y} is where the words would be written. */
        void draw(GuiGraphics g, Font f, int x, int y, int room, int rgb) {
            boolean lit = PRESSES.entrySet().stream().anyMatch(e -> e.getKey().equals(key.getKey()) && ClientBook.seconds < Math.max(e.getValue().up, e.getValue().at + SEEN));
            int w = Cue.keys(g, f, key, x, y - 2, lit, 1, Cue.Ink.NIGHT) + 3;
            Hud.fit(g, f, says, x + w, y, room - w, 1, lit ? 0xFFF3C4 : rgb);
        }
    }
}
