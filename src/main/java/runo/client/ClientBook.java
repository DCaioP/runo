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
import runo.core.Rack;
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
        /** Those of its lines whose points can be taken. */
        List<ToClient.Strung> lines = List.of();
        /** Grows with every change. */
        int version;

        void set(BlockMap from, long[] gone) {
            Fading.leaves(this, gone);
            for (long g : gone) {
                map.remove(g);
                mesh.touch(g);
            }
            for (var e : from.cells.long2ObjectEntrySet()) {
                map.put(e.getLongKey(), e.getValue(), from.loose.contains(e.getLongKey()));
                mesh.touch(e.getLongKey());
            }
            version++;
        }

        /** What is under it is not what it was: where it has anything there, it looks different. */
        void stir(BlockMap under) {
            for (var it = under.cells.keySet().iterator(); it.hasNext(); ) {
                long k = it.nextLong();
                if (map.cells.containsKey(k)) mesh.touch(k);
            }
        }

        @Nullable private net.minecraft.world.level.levelgen.structure.BoundingBox bounds;
        private int bounded = -1, spared, counted = -1;

        /** How many blocks it does without, for being hollow. */
        int spared() {
            if (counted != version) {
                spared = map.hollows();
                counted = version;
            }
            return spared;
        }

        /** Asked for many times in every frame, and a large one takes a while to be gone over. */
        @Nullable
        net.minecraft.world.level.levelgen.structure.BoundingBox bounds() {
            if (bounded != version) {
                bounds = map.bounds();
                bounded = version;
            }
            return bounds;
        }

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

    // ---- what is to be done
    /** All that the book has to do, in order. */
    static ToClient.Queue queue = ToClient.Queue.EMPTY;
    /** What each of them will leave, in the same order. */
    static final java.util.LinkedHashMap<java.util.UUID, Drawn> pending = new java.util.LinkedHashMap<>();
    /** And the Monolith whose screen is open. */
    static List<ToClient.Task> stone = List.of();
    private static runo.core.Layers ahead = runo.core.Layers.NONE;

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
    /** The same of the tool that breaks by hand: what was asked for here, or UNASKED, and what the server said last. */
    private static int taken = -2, toldTool = Rack.HAND;
    private static final int UNASKED = -2;
    /** The tool that was taken up the last time, for the next one; and the one that is in the hand while whatever is best is wanted. */
    private static int usual = Rack.ANY, best = Rack.HAND;
    private static final int ANSWERS = 30;

    private ClientBook() {}

    public static void receive(Net.Packet m) {
        if (m instanceof ToClient.Book b) {
            var before = page();
            told = b.page();
            toldTool = b.wield();
            if (!b.open()) taken = UNASKED;
            book = asked >= 0 && b.open() ? at(b, asked) : b;
            if (taken != UNASKED && (taken == Rack.HAND || rack().wields(taken))) book = with(book, taken);
            if (page() != before) Gesture.settle();
        } else if (m instanceof ToClient.DraftPart d) draft(d);
        else if (m instanceof ToClient.Lines l) {
            if (l.slot() >= 0 && l.slot() < drafts.length) drafts[l.slot()].lines = l.all();
        } else if (m instanceof ToClient.Bills b) bills = b;
        else if (m instanceof ToClient.Stores s) stores = s;
        else if (m instanceof ToClient.Queue q) queue(q);
        else if (m instanceof ToClient.Layer l) layer(l);
        else if (m instanceof ToClient.Stone s) stone = s.tasks();
        else if (m instanceof ToClient.PlanPart p) plan(p);
        else if (m instanceof ToClient.Holder h) {
            Floating.receive(h);
            Plumes.receive(h);
        }
        else if (m instanceof ToClient.Work w) Flight.receive(w);
        else if (m instanceof ToClient.Lift l) Lifted.receive(l);
        else if (m instanceof ToClient.Say s) say(Words.filled(s.text()), s.tone());
        else if (m instanceof ToClient.Moment s) Scenes.receive(s);
        else if (m instanceof ToClient.Doing d) Seen.receive(d);
        else if (m instanceof ToClient.Far f) Spyglass.receive(f);
        else if (m instanceof ToClient.Molds c) {
            molds.clear();
            molds.addAll(c.all());
            molded = c.used();
        }
        else if (m instanceof ToClient.Paired c) {
            pairs = c.pairs();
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
            if (d.set().isEmpty()) Fading.leavesAll(t);
            t.mesh.touchAll(t.map);
            t.map.clear();
            t.sources.clear();
        }
        t.dim = d.dim();
        t.set(d.set(), d.gone());
        if (d.sources().length > 0) {
            t.sources.clear();
            for (long s : d.sources()) t.sources.add(s);
        }
        changedAt = ticks;
    }

    private static void queue(ToClient.Queue q) {
        queue = q;
        var ids = q.tasks().stream().map(ToClient.Task::id).toList();
        if (List.copyOf(pending.keySet()).equals(ids)) return;
        for (var it = pending.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (ids.contains(e.getKey())) continue;
            it.remove();
            Fading.leavesAll(e.getValue());
            e.getValue().mesh.clear();
            stir(e.getValue().map, null);
        }
        var had = new java.util.HashMap<>(pending);
        pending.clear();
        for (var id : ids) if (had.containsKey(id)) pending.put(id, had.get(id));
        ahead = before(null);
        changedAt = ticks;
    }

    private static void layer(ToClient.Layer l) {
        var t = pending.computeIfAbsent(l.work(), k -> new Drawn());
        if (l.reset()) {
            t.mesh.touchAll(t.map);
            t.map.clear();
        }
        t.dim = l.dim();
        t.set(l.set(), l.gone());
        if (!l.set().isEmpty()) stir(l.set(), t);
        ahead = before(null);
        if (!l.set().isEmpty()) changedAt = ticks;
    }

    /** What is drawn over that, in a work that comes after it or in a drawing, looks different now. */
    private static void stir(BlockMap changed, @Nullable Drawn from) {
        boolean after = from == null;
        for (var d : pending.values()) {
            if (after) d.stir(changed);
            after |= d == from;
        }
        for (var d : drafts) d.stir(changed);
    }

    /** What the works before that one will leave here, or all of them. */
    static runo.core.Layers before(@Nullable Drawn until) {
        var maps = new ArrayList<BlockMap>();
        for (var d : pending.values()) {
            if (d == until) break;
            if (d.here()) maps.add(d.map);
        }
        return maps.isEmpty() ? runo.core.Layers.NONE : new runo.core.Layers(maps);
    }

    /** What all the works will leave here: whatever is drawn now begins from that. */
    static runo.core.Layers ahead() {
        return ahead;
    }

    /** The land as it is going to be, with the drawing that a point there would continue. */
    static runo.core.View view(BlockPos at) {
        var d = draftAt(at);
        return new runo.core.View(Minecraft.getInstance().level, d == null ? null : d.map, ahead);
    }

    /** The one that is being done, or null. */
    @Nullable
    static ToClient.Task task() {
        if (working()) for (var t : queue.tasks()) if (!t.aside() && !t.kept()) return t;
        return null;
    }

    @Nullable
    static ToClient.Task task(@Nullable java.util.UUID id) {
        for (var t : queue.tasks()) if (t.id().equals(id)) return t;
        return null;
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
        taken = UNASKED;
        usual = Rack.ANY;
        bills = null;
        stores = null;
        queue = ToClient.Queue.EMPTY;
        pending.values().forEach(d -> d.mesh.clear());
        pending.clear();
        ahead = runo.core.Layers.NONE;
        said.clear();
        Fading.clear();
        for (var d : drafts) {
            d.map.clear();
            d.sources.clear();
            d.mesh.clear();
            d.lines = List.of();
            d.dim = null;
        }
        plan = new BlockMap();
        planMesh.clear();
        molds.clear();
        molded = -1;
        pairs = runo.core.Pairs.NONE;
        Gesture.forget();
        Lines.forget();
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

    /** In creative the book asks for nothing: the runes are lent, and there is no bill. */
    static boolean free() {
        return book != null && book.free();
    }

    @Nullable
    static Page page() {
        return !open() || book.bare() || book.wield() != Rack.HAND ? null : Page.of(book.pages().get(book.page()));
    }

    /** The rune in the place of the bar that is in use, also while a tool or a block of one's own is in the hand instead of it. */
    @Nullable
    static Page rune() {
        return open() ? Page.of(stackOf(book.page())) : null;
    }

    // ---- the tools of the book, over the bar: one of them can break blocks by hand

    /** Whether one of them is in the hand in the place of the rune. */
    static boolean wields() {
        return open() && book.wield() != Rack.HAND;
    }

    static boolean hasTools() {
        return open() && rack().hasTools();
    }

    /** The one that is locked is for the works, and has no say here. */
    private static Rack rack() {
        return new Rack(book.tools(), Rack.HAND);
    }

    /** The places that can be chosen, in the order in which they are seen: whatever is best, and each tool. */
    static int[] places() {
        return java.util.stream.IntStream.concat(java.util.stream.IntStream.of(Rack.ANY), java.util.stream.IntStream.range(0, Rack.SLOTS).filter(rack()::wields)).toArray();
    }

    /** Up to the tools, at the one of the last time, or down again to where one was. */
    static void climb(boolean up) {
        if (!open() || up == wields() || Gesture.busy() || free()) return;
        if (!up) wield(Rack.HAND);
        else if (!hasTools()) say(Component.translatable("runo.hud.no_tools"), ToClient.Tone.BAD);
        else wield(rack().wields(usual) ? usual : Rack.ANY);
    }

    /** The one so many places on. */
    static void stepTool(int by) {
        var all = places();
        for (int i = 0; i < all.length; i++) if (all[i] == book.wield()) {
            wield(all[Math.floorMod(i + by, all.length)]);
            return;
        }
    }

    static void wieldAt(int i) {
        if (i < places().length) wield(places()[i]);
    }

    /** Takes it up right away here; the server hears about it at the same time. */
    private static void wield(int chosen) {
        if (chosen == book.wield()) return;
        var mode = Minecraft.getInstance().gameMode;
        if (mode != null) mode.stopDestroyBlock(); // what was half broken was so with another one
        int from = book.wield();
        book = with(book, chosen);
        taken = chosen;
        askedAt = ticks;
        if (chosen != Rack.HAND) usual = chosen;
        Gesture.settle();
        Motion.did(Motion.Act.TURN, chosen == Rack.HAND || from != Rack.HAND && chosen % Rack.ANY < from % Rack.ANY ? -1 : 1);
        act(ToServer.Action.WIELD, chosen);
    }

    private static ToClient.Book with(ToClient.Book b, int wield) {
        return new ToClient.Book(b.present(), b.open(), b.floating(), b.inHand(), b.bare(), wield, b.page(), b.pages(), b.tools(), b.wings(), b.lock(), b.link(), b.linkDim(), b.selection(), b.flip(), b.palette(), b.plants(), b.cover(), b.side(), b.chapters(), b.settled(), b.free());
    }

    /** What breaks that block when it is not what is in the hand; the server finds the same. */
    @Nullable
    static ItemStack breaks(net.minecraft.world.level.block.state.BlockState s) {
        int i = !wields() || runo.book.Wield.asking() ? Rack.HAND : rack().wielded(book.wield(), s);
        return i < 0 ? null : book.tools().get(i);
    }

    /** The tool that is seen in the hand, by its place, or {@link Rack#HAND}. Whatever is best is so for what is looked at, and for the last thing that was. */
    static int inHand() {
        if (!wields()) return Rack.HAND;
        if (book.wield() != Rack.ANY) return book.wield();
        var mc = Minecraft.getInstance();
        int i = Rack.HAND;
        if (mc.level != null && mc.hitResult instanceof net.minecraft.world.phys.BlockHitResult h && h.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK) i = rack().wielded(Rack.ANY, mc.level.getBlockState(h.getBlockPos()));
        if (i >= 0) best = i;
        else if (!rack().wields(best)) best = java.util.Arrays.stream(places()).filter(p -> p != Rack.ANY).findFirst().orElse(Rack.HAND);
        return best;
    }

    /** The blow would be the last of that tool: then there is none, and it is told once. */
    static boolean refuses(net.minecraft.world.level.block.state.BlockState s, boolean tell) {
        int i = wields() ? rack().spent(book.wield(), s) : Rack.HAND;
        if (i >= 0 && tell) say(Component.translatable("runo.say.worn", book.tools().get(i).getHoverName()), ToClient.Tone.BAD);
        return i >= 0;
    }

    /** The block pointed at goes to the hand. The server answers when it is there, and until then the last page asked for no longer counts. */
    static void grab(BlockPos at, net.minecraft.core.Direction face) {
        asked = -1;
        taken = UNASKED;
        Net.toServer(new ToServer.Point(ToServer.Use.GRAB, at, face, 0));
    }

    static boolean has(Page p) {
        return book != null && book.pages().stream().anyMatch(s -> Page.of(s) == p);
    }

    /** Which block the moss puts in the place of which. */
    static runo.core.Pairs pairs = runo.core.Pairs.NONE;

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
        if (Lines.own != null) return Lines.own.op().mold(); // that one is made as it was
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
        return runo.Config.BLOCKS[net.minecraft.util.Mth.clamp(book == null ? 0 : free() ? 2 : book.cover(), 0, 2)].get();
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
            double r = runo.core.Draft.distance(d.bounds(), at);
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
        if (!open() || page < 0 || page >= BookData.PAGES || page == book.page() && !book.bare() && !wields()) return;
        int from = book.page();
        book = at(book, page);
        asked = page;
        taken = UNASKED;
        askedAt = ticks;
        Gesture.settle();
        Motion.did(Motion.Act.TURN, page - from);
        act(ToServer.Action.PAGE, page);
    }

    private static ToClient.Book at(ToClient.Book b, int page) {
        return new ToClient.Book(b.present(), b.open(), b.floating(), b.inHand(), false, Rack.HAND, page, b.pages(), b.tools(), b.wings(), b.lock(), b.link(), b.linkDim(), b.selection(), b.flip(), b.palette(), b.plants(), b.cover(), b.side(), b.chapters(), b.settled(), b.free());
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
        ahead = before(null); // another world has works of its own
        if (asked >= 0 && ticks - askedAt > ANSWERS) { // by now it has answered, and it has the last word
            asked = -1;
            if (book != null && book.page() != told) {
                book = at(book, told);
                Gesture.settle();
            }
        }
        if (taken != UNASKED && ticks - askedAt > ANSWERS) {
            taken = UNASKED;
            if (book != null && book.wield() != toldTool) {
                book = with(book, toldTool);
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
