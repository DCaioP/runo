package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.jetbrains.annotations.Nullable;
import runo.book.BookData;
import runo.book.Page;
import runo.core.BlockMap;
import runo.core.Mold;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToServer;

import java.util.ArrayList;
import java.util.List;

/** What this client knows about its own grimoire. */
public final class ClientBook {
    /** A draft as it is drawn here. */
    static final class Drawn {
        @Nullable ResourceLocation dim;
        final BlockMap map = new BlockMap();
        final it.unimi.dsi.fastutil.longs.LongOpenHashSet sources = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        final Mesh mesh = new Mesh(false);

        boolean here() {
            var level = Minecraft.getInstance().level;
            return !map.isEmpty() && level != null && level.dimension().location().equals(dim);
        }
    }

    record Said(Component text, ToClient.Tone tone, double at) {}

    @Nullable static ToClient.Book book;
    @Nullable static ToClient.Bills bills;
    /** What there is to build with, while the book is open on the table. */
    @Nullable static ToClient.Stores stores;
    static final Drawn[] drafts = {new Drawn(), new Drawn()};
    static final List<Said> said = new ArrayList<>();

    // ---- the remembered plan
    static BlockMap plan = new BlockMap();
    static BlockPos planSize = BlockPos.ZERO, planFrom = BlockPos.ZERO;
    static boolean planMoves;
    static int planSkipped;
    static final Mesh planMesh = new Mesh(true);

    // ---- the molds of the trail
    static final List<Mold> molds = new ArrayList<>();
    static int molded = -1;

    /** Time for the effects: stops with the game. */
    static double seconds;
    static long ticks;
    /** How far the book is open, for the page bar: 0 to 1. */
    static float shown, shownBefore;
    /** When the last change to a draft came, to let the preview go at the right moment. */
    static long changedAt;

    /** The page turned to here, or -1. For a moment it wins over the server, whose answers to earlier turns are still on the way. */
    private static int asked = -1;
    private static long askedAt;
    /** The page of the last answer of the server. */
    private static int told;
    private static final int ANSWERS = 30;

    private ClientBook() {}

    public static void receive(Net.Packet m) {
        if (m instanceof ToClient.Book b) {
            var before = page();
            told = b.page();
            book = asked >= 0 && b.open() ? at(b, asked) : b;
            if (page() != before) Gesture.settle();
        } else if (m instanceof ToClient.DraftPart d) draft(d);
        else if (m instanceof ToClient.Bills b) bills = b;
        else if (m instanceof ToClient.Stores s) stores = s;
        else if (m instanceof ToClient.PlanPart p) plan(p);
        else if (m instanceof ToClient.Holder h) {
            Floating.receive(h);
            Plumes.receive(h);
        }
        else if (m instanceof ToClient.Work w) Flight.receive(w);
        else if (m instanceof ToClient.Lift l) Lifted.receive(l);
        else if (m instanceof ToClient.Say s) say(s.text(), s.tone());
        else if (m instanceof ToClient.Moment s) Scenes.receive(s);
        else if (m instanceof ToClient.Doing d) Seen.receive(d);
        else if (m instanceof ToClient.Far f) Spyglass.receive(f);
        else if (m instanceof ToClient.Molds c) {
            molds.clear();
            molds.addAll(c.all());
            molded = c.used();
        }
    }

    static void say(Component text, ToClient.Tone tone) {
        if (tone == ToClient.Tone.BAD) Motion.did(Motion.Act.REFUSED);
        said.removeIf(s -> s.text.getString().equals(text.getString()));
        said.add(new Said(text, tone, seconds));
        while (said.size() > 3) said.remove(0);
    }

    private static void draft(ToClient.DraftPart d) {
        if (d.slot() < 0 || d.slot() >= drafts.length) return;
        var t = drafts[d.slot()];
        if (d.reset()) {
            t.mesh.touchAll(t.map);
            t.map.clear();
            t.sources.clear();
        }
        t.dim = d.dim();
        for (long g : d.gone()) {
            t.map.remove(g);
            t.mesh.touch(g);
        }
        for (var e : d.set().cells.long2ObjectEntrySet()) {
            t.map.put(e.getLongKey(), e.getValue(), d.set().loose.contains(e.getLongKey()));
            t.mesh.touch(e.getLongKey());
        }
        if (d.sources().length > 0) {
            t.sources.clear();
            for (long s : d.sources()) t.sources.add(s);
        }
        changedAt = ticks;
    }

    private static void plan(ToClient.PlanPart p) {
        if (p.first()) {
            if (!p.size().equals(planSize) || !p.from().equals(planFrom)) { // another building starts straight
                Gesture.turn = Gesture.gap = 0;
                Gesture.mirror = false;
            }
            plan = new BlockMap();
            planMesh.clear();
        }
        planSize = p.size();
        planFrom = p.from();
        planMoves = p.move();
        planSkipped = p.skipped();
        plan.cells.putAll(p.part().cells);
        planMesh.touchAll(p.part());
    }

    static void forgetAll() {
        book = null;
        asked = -1;
        bills = null;
        stores = null;
        said.clear();
        for (var d : drafts) {
            d.map.clear();
            d.sources.clear();
            d.mesh.clear();
            d.dim = null;
        }
        plan = new BlockMap();
        planMesh.clear();
        molds.clear();
        molded = -1;
        Gesture.forget();
        Floating.HOLDERS.clear();
        Flight.clear();
        Plumes.clear();
        Lifted.clear();
        Scenes.clear();
        Spyglass.clear();
        shown = shownBefore = 0;
    }

    // ---- questions

    public static boolean open() {
        return book != null && book.open();
    }

    @Nullable
    static Page page() {
        return !open() || book.bare() ? null : Page.of(book.pages().get(book.page()));
    }

    /** The block pointed at goes to the hand. The server answers when it is there, and until then the last page asked for no longer counts. */
    static void grab(BlockPos at, net.minecraft.core.Direction face) {
        asked = -1;
        Net.toServer(new ToServer.Point(ToServer.Use.GRAB, at, face, 0));
    }

    static boolean has(Page p) {
        return book != null && book.pages().stream().anyMatch(s -> Page.of(s) == p);
    }

    /** What the page in use works with: blocks, or plants for the seed. */
    static java.util.List<net.minecraft.world.level.block.state.BlockState> mix() {
        return book == null ? java.util.List.of() : page() == Page.SEED ? book.plants() : book.palette();
    }

    /** Whether some page of the book works with blocks that are picked. */
    static boolean mixes() {
        return java.util.Arrays.stream(Page.values()).anyMatch(p -> p.picks() && has(p));
    }

    /** What the trail is made by, or null when it is made of the blocks that were picked. */
    @Nullable
    static Mold mold() {
        return molded < 0 || molded >= molds.size() || molds.get(molded).isEmpty() ? null : molds.get(molded);
    }

    static void mold(int i) {
        if (i == molded) return;
        molded = i;
        Gesture.wider = 0;
        act(ToServer.Action.MOLD, i);
    }

    /** A mold as it is now, in its place or after the last one; none takes it away. The server does the same with it. */
    static void keep(int at, @Nullable Mold m) {
        if (m == null) {
            molds.remove(at);
            if (molded == at) molded = -1;
            else if (molded > at) molded--;
        } else if (at == molds.size()) molds.add(m);
        else molds.set(at, m);
        Net.toServer(new ToServer.Keep(at, m));
    }

    static boolean working() {
        return bills != null && bills.jobTotal() > 0;
    }

    /** Something was done with the page: the book shows it from the start again. */
    static void shown() {
        var p = Minecraft.getInstance().player;
        var mine = p == null ? null : Floating.HOLDERS.get(p.getId());
        if (mine != null) mine.shownAt = Light.time();
    }

    static int side() {
        return book == null ? 32 : book.side();
    }

    /** How many blocks a drawing can have in this book. */
    static int most() {
        return runo.Config.BLOCKS[net.minecraft.util.Mth.clamp(book == null ? 0 : book.cover(), 0, 2)].get();
    }

    @Nullable
    static BoundingBox selection() {
        return book == null ? null : book.selection();
    }

    @Nullable
    static runo.core.Flip flip() {
        return book == null ? null : book.flip();
    }

    /** The draft that a point would continue, the same way the server picks it. */
    @Nullable
    static Drawn draftAt(BlockPos at) {
        Drawn best = null;
        double near = runo.Config.DRAFT_DISTANCE.get();
        for (var d : drafts) {
            if (!d.here()) continue;
            double r = runo.core.Draft.distance(d.map.bounds(), at);
            if (r < near) {
                near = r;
                best = d;
            }
        }
        return best;
    }

    static void act(ToServer.Action a, int arg) {
        Net.toServer(new ToServer.Act(a, arg));
    }

    static void act(ToServer.Action a) {
        act(a, 0);
    }

    /** Turns the page right away here; the server hears about it at the same time. */
    static void turnTo(int page) {
        if (!open() || page < 0 || page >= BookData.PAGES || page == book.page() && !book.bare()) return;
        int from = book.page();
        book = at(book, page);
        asked = page;
        askedAt = ticks;
        Gesture.settle();
        Motion.did(Motion.Act.TURN, page - from);
        act(ToServer.Action.PAGE, page);
    }

    private static ToClient.Book at(ToClient.Book b, int page) {
        return new ToClient.Book(b.present(), b.open(), b.floating(), b.inHand(), false, page, b.pages(), b.tools(), b.wings(), b.lock(), b.link(), b.linkDim(), b.selection(), b.flip(), b.palette(), b.plants(), b.cover(), b.side(), b.chapters(), b.settled());
    }

    /** Which of the two bars is in use. */
    static int bar() {
        return book == null ? 0 : book.page() / BookData.BAR;
    }

    /** Whether there is anything on the bar that is not in use. */
    static boolean otherBar() {
        if (book == null) return false;
        for (int i = 0; i < BookData.BAR; i++) if (!stackOf((1 - bar()) * BookData.BAR + i).isEmpty()) return true;
        return false;
    }

    /** The other bar, at the page in the same place; or at the first one there is, when that place is empty. */
    static void swapBar() {
        if (!open()) return;
        int from = (1 - bar()) * BookData.BAR, to = from + book.page() % BookData.BAR;
        for (int i = 0; i < BookData.BAR && stackOf(to).isEmpty(); i++) if (!stackOf(from + i).isEmpty()) to = from + i;
        turnTo(to);
    }

    static ItemStack stackOf(int page) {
        return book == null ? ItemStack.EMPTY : book.pages().get(page);
    }

    static void tick() {
        ticks++;
        if (asked >= 0 && ticks - askedAt > ANSWERS) { // by now it has answered, and it has the last word
            asked = -1;
            if (book != null && book.page() != told) {
                book = at(book, told);
                Gesture.settle();
            }
        }
        shownBefore = shown;
        shown += ((open() ? 1 : 0) - shown) * 0.35f;
        if (shown < 0.01f) shown = 0;
        if (shown > 0.99f) shown = 1;
        said.removeIf(s -> seconds - s.at > 4);
    }
}
