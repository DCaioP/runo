package runo.book;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeHooks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.block.MonolithBlock;
import runo.block.MonolithBlockEntity;
import runo.compat.Networks;
import runo.core.*;
import runo.net.Net;
import runo.net.ToClient;
import runo.net.ToClient.Tone;
import runo.net.ToServer;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;

/** Everything a grimoire does, on the server. */
public final class Grimoire {
    private Grimoire() {}

    // ---- the book itself

    /** The player's own book, wherever they carry it. A blank one becomes theirs the first time it is needed. */
    public static ItemStack find(ServerPlayer p) {
        var d = BookStore.of(p);
        ItemStack blank = ItemStack.EMPTY;
        for (var s : runo.compat.Carried.all(p)) {
            if (!(s.getItem() instanceof BookItem)) continue;
            var id = BookItem.bookId(s);
            if (id != null && id.equals(d.book)) return s;
            if (id == null && blank.isEmpty()) blank = s;
        }
        if (blank.isEmpty()) return ItemStack.EMPTY;
        d.book = UUID.randomUUID();
        d.awakened = true;
        BookItem.bind(blank, d.book, p);
        d.changed();
        return blank;
    }

    private static int cover(ItemStack book) {
        return book.getItem() instanceof BookItem b ? b.cover : 0;
    }

    /** The cover that says how much may be drawn: in creative any of them is as good as the best. */
    private static int cover(ServerPlayer p) {
        return free(p) ? Config.NETHERITE : cover(find(p));
    }

    /** Whether the book asks for nothing: the runes are lent, and a work takes nothing and gives nothing. */
    public static boolean free(ServerPlayer p) {
        return p.isCreative() && Config.CREATIVE.get();
    }

    /** Creative lends and forgives, and survival ends it, from one moment to the next and in the middle of a work as well. */
    private static void lend(ServerPlayer p, BookData d, boolean free) {
        d.lend(free);
        d.stamp++;
        for (var j : Works.of(p.server).of(p.getUUID())) {
            j.bill = null;
            if (free && j.aside) j.vain = 0; // what it stood still for may no longer be asked for
        }
    }

    public static void say(ServerPlayer p, Tone tone, String key, Object... args) {
        Net.to(p, new ToClient.Say(Component.translatable("runo.say." + key, args), tone));
    }

    private static void sound(ServerPlayer p, net.minecraftforge.registries.RegistryObject<net.minecraft.sounds.SoundEvent> s, float volume, float pitch) {
        p.level().playSound(null, p.getX(), p.getY() + 1, p.getZ(), s.get(), SoundSource.PLAYERS, volume, pitch);
    }

    public static void openPages(ServerPlayer p, ItemStack held) {
        var mine = find(p);
        var d = BookStore.of(p);
        // Out of the creative tab comes one book after another: they all open the same one.
        if (free(p) && !mine.isEmpty() && held.getItem() instanceof BookItem && BookItem.bookId(held) == null) BookItem.bind(held, d.book, p);
        if (mine.isEmpty() || held.getItem() instanceof BookItem && held != mine && !(free(p) && d.book.equals(BookItem.bookId(held)))) {
            say(p, Tone.BAD, "not_yours");
            p.displayClientMessage(Component.translatable("runo.say.not_yours"), true);
            return;
        }
        sendAll(p, d);
        d.stores = null;
        sendBill(p, d, mine); // the leaf with the list opens on what is missing
        NetworkHooks.openScreen(p, new net.minecraft.world.SimpleMenuProvider((id, inv, who) -> new BookMenu(id, inv, d), Component.translatable("runo.screen.title")));
        d.billNow = true;
    }

    // ---- each tick

    public static void tick(ServerPlayer p) {
        var d = BookStore.of(p);
        var book = d.book == null && p.tickCount % 20 != 0 ? ItemStack.EMPTY : find(p);
        if (free(p) != d.free) lend(p, d, !d.free);
        boolean had = d.open || d.floating || d.inHand;
        boolean hand = !book.isEmpty() && p.getOffhandItem() == book;
        if (hand != d.inHand) {
            d.inHand = hand;
            if (hand) {
                d.floating = false;
                setOpen(p, d, true);
            } else if (!d.floating) setOpen(p, d, false);
            d.stamp++;
        }
        if (had && (book.isEmpty() || !p.isAlive() || p.isSpectator())) {
            d.floating = d.inHand = false;
            setOpen(p, d, false);
            d.stamp++;
        }
        if (d.read(book)) {
            say(p, d.has(Page.LINK) ? Tone.GOOD : Tone.PLAIN, d.has(Page.LINK) ? "linked_network" : "linked_page");
            sound(p, ModRegistry.SOUND_LINK, 0.8f, 1);
            d.changed();
        }
        if (!d.spare.isEmpty()) for (int i = 0; i < BookData.DRAFTS; i++) if (d.drafts[i] == null || d.drafts[i].isEmpty()) {
            d.drafts[i] = d.spare.poll();
            d.changed();
            d.billNow = true;
            sendDraft(p, d, i);
            break;
        }
        if (d.open && p.tickCount % 20 == 0) { // a work wears the tools without anybody touching them
            int worn = 0;
            for (int i = 0; i < Rack.SLOTS; i++) worn = worn * 31 + d.tools.getStackInSlot(i).getDamageValue();
            if (worn != d.worn) d.stamp++;
            d.worn = worn;
        }
        if (d.wield != Rack.HAND && !d.rack().wields(d.wield)) d.wield(d.rack().hasTools() ? Rack.ANY : Rack.HAND); // it was taken out of its place
        if (d.stamp != d.sent) {
            d.sent = d.stamp;
            sendBook(p, d, book);
        }
        boolean waits = d.open || p.containerMenu instanceof BookMenu || d.queue instanceof ToClient.Queue q && !q.tasks().isEmpty();
        if (waits && (p.tickCount % 20 == 0 || d.billNow) || Works.busy(p) && p.tickCount % 5 == 0) {
            d.billNow = false;
            sendBill(p, d, book);
        }
    }

    private static void setOpen(ServerPlayer p, BookData d, boolean open) {
        if (d.open == open) return;
        putBack(p, d);
        d.open = open;
        d.bare = false;
        d.wield(Rack.HAND);
        FarHand.forget(p.getUUID());
        d.stamp++;
        if (open) {
            sendAll(p, d);
            d.billNow = true;
        }
        sound(p, open ? ModRegistry.SOUND_OPEN : ModRegistry.SOUND_CLOSE, 0.8f, 1);
    }

    public static void sendAll(ServerPlayer p, BookData d) {
        for (int i = 0; i < BookData.DRAFTS; i++) sendDraft(p, d, i);
        sendPlan(p, d);
        Net.to(p, new ToClient.Molds(List.copyOf(d.molds), d.mold));
        Net.to(p, new ToClient.Paired(d.pairs));
    }

    private static void sendBook(ServerPlayer p, BookData d, ItemStack book) {
        var pages = new ArrayList<ItemStack>();
        var tools = tools(d);
        for (int i = 0; i < BookData.PAGES; i++) pages.add(d.rune(i));
        boolean settled = settled(p);
        boolean here = d.selection != null && p.level().dimension().location().toString().equals(d.selectionDim);
        Net.to(p, new ToClient.Book(!book.isEmpty(), d.open, d.floating, d.inHand, d.bare, d.wield, d.page, pages, tools, d.wings.shown(), d.locked(), d.link == null ? null : d.link.pos(),
                d.link == null ? "" : d.link.dimension().location().toString(), here ? d.selection : null, flipHere(p, d), List.copyOf(d.palette), List.copyOf(d.plants), cover(book), Config.SIDE[cover(p)].get(), chapters(p), settled, d.free));
        Net.watching(p, holder(p, d, book));
    }

    public static ToClient.Holder holder(ServerPlayer p, BookData d, ItemStack book) {
        return new ToClient.Holder(p.getId(), d.floating, d.open, d.inHand, cover(book), d.bare || d.wield != Rack.HAND ? ItemStack.EMPTY : d.rune(d.page), d.wield == Rack.HAND ? Rack.HAND : d.wielded, tools(d), d.wings.shown(), List.copyOf(d.mix()), d.link != null, Works.busy(p), settled(p));
    }

    /** What is seen in its places. In creative only the powers are: the tools have nothing to do, and the Spyglass is there for everybody. */
    private static List<ItemStack> tools(BookData d) {
        var all = new ArrayList<ItemStack>();
        for (int i = 0; i < Rack.SLOTS; i++) all.add(d.free && !Rack.isGift(d.tools.getStackInSlot(i)) ? ItemStack.EMPTY : d.tools.getStackInSlot(i).copy());
        var glass = ModRegistry.SPYGLASS.get();
        if (d.free && !d.holds(glass)) for (int i = 0; i < Rack.SLOTS; i++) if (all.get(i).isEmpty()) {
            all.set(i, new ItemStack(glass));
            break;
        }
        return all;
    }

    private static boolean settled(ServerPlayer p) {
        var a = p.server.getAdvancements().getAdvancement(runo.Runo.id("debt_settled"));
        return a != null && p.getAdvancements().getOrStartProgress(a).isDone();
    }

    /** What opens each chapter of the diary, in order. The same list is in {@code diary.json}, for the texts. */
    public static final List<String> CHAPTERS = List.of("root", "listen", "first_rune", "first_work", "linked", "delivered");

    private static int chapters(ServerPlayer p) {
        int bits = 0;
        for (int i = 0; i < CHAPTERS.size(); i++) {
            var a = p.server.getAdvancements().getAdvancement(runo.Runo.id(CHAPTERS.get(i)));
            if (a != null && p.getAdvancements().getOrStartProgress(a).isDone()) bits |= 1 << i;
        }
        return bits;
    }

    private static void sendDraft(ServerPlayer p, BookData d, int slot) {
        var draft = d.drafts[slot];
        if (draft == null) {
            Net.to(p, new ToClient.DraftPart(slot, p.level().dimension().location(), true, new BlockMap(), new long[0], new long[0]));
            sendLines(p, d, slot);
            return;
        }
        var parts = draft.map.split(BlockMap.PART);
        for (int i = 0; i < parts.size(); i++)
            Net.to(p, new ToClient.DraftPart(slot, draft.dim.location(), i == 0, parts.get(i), new long[0], i == 0 ? draft.sources.toLongArray() : new long[0]));
        sendLines(p, d, slot);
    }

    /** The lines of a drawing whose points can be taken. */
    private static void sendLines(ServerPlayer p, BookData d, int slot) {
        var draft = d.drafts[slot];
        Net.to(p, new ToClient.Lines(slot, draft == null ? List.of() : draft.strands.stream().map(s -> new ToClient.Strung(s.id(), s.op(), s.flip(), s.dress())).toList()));
    }

    public static void keep(ServerPlayer p, int at, @Nullable Mold m) {
        BookStore.of(p).keep(at, m);
    }

    private static void sendPlan(ServerPlayer p, BookData d) {
        if (d.plan == null) {
            Net.to(p, new ToClient.PlanPart(true, false, BlockPos.ZERO, BlockPos.ZERO, false, 0, new BlockMap()));
            return;
        }
        var parts = d.plan.blocks.split(BlockMap.PART);
        for (int i = 0; i < parts.size(); i++)
            Net.to(p, new ToClient.PlanPart(i == 0, true, new BlockPos(d.plan.size), d.plan.from, d.plan.move, d.plan.skipped, parts.get(i)));
    }

    // ---- stock and power

    /** Bag first, then whatever the Link page reaches. Cut blocks go the other way round. */
    public static Stock stock(ServerPlayer p, BookData d) {
        var parts = new ArrayList<Stock>();
        parts.add(new Stock.OfPlayer(p));
        var n = network(p, d);
        if (n != null) parts.add(n);
        return new Stock.Of(parts);
    }

    @Nullable
    private static Stock network(ServerPlayer p, BookData d) {
        return d.link == null || !d.has(Page.LINK) ? null : Networks.stock(p, d.link);
    }

    private static Networks.Reach reach(ServerPlayer p, BookData d) {
        return d.has(Page.LINK) ? Networks.reach(p, p.blockPosition(), p.level(), d.link) : Networks.Reach.NONE;
    }

    private record BookPower(ServerPlayer player, BookData data, ItemStack book) implements Power {
        @Override
        public long stored() {
            if (player.getAbilities().instabuild) return Integer.MAX_VALUE;
            return BookItem.energy(book) + (data.link == null || !data.has(Page.LINK) ? 0 : Networks.energy(player, data.link));
        }

        @Override
        public boolean pay(int amount) {
            if (player.getAbilities().instabuild) return true;
            int own = Math.min(amount, BookItem.energy(book)), rest = amount - own;
            if (rest > 0 && (data.link == null || !data.has(Page.LINK) || !Networks.drain(player, data.link, rest))) return false;
            BookItem.setEnergy(book, BookItem.energy(book) - own);
            return true;
        }
    }

    /** What the book of a player has to spend, with what it is linked to. */
    @Nullable
    static Power power(ServerPlayer p, BookData d) {
        var book = find(p);
        return book.isEmpty() ? null : new BookPower(p, d, book);
    }

    @Nullable
    public static Worker worker(ServerPlayer p, boolean undo) {
        return worker(p, p.serverLevel(), undo);
    }

    @Nullable
    static Worker worker(ServerPlayer p, net.minecraft.server.level.ServerLevel level, boolean undo) {
        var book = find(p);
        if (book.isEmpty()) return null;
        var d = BookStore.of(p);
        var rack = d.rack();
        var tempo = tempo(p, book, rack);
        return new Worker(level, p, stock(p, d), new BookPower(p, d, book), rack, p.blockPosition().above(), undo ? tempo.back() : tempo, free(p));
    }

    private static Tempo tempo(ServerPlayer p, ItemStack book, Rack rack) {
        return free(p) ? Tempo.of(Config.CREATIVE_PACE.get()) : Tempo.of(Config.CUTTING[cover(book)].get(), Config.PLACING[cover(book)].get(), rack.glasses());
    }

    // ---- the bill

    /** All there is to be done and what it will take: the works of the queue, one after the other, and then the drawing at hand. */
    private static void sendBill(ServerPlayer p, BookData d, ItemStack book) {
        var works = Works.of(p.server);
        var mine = works.queue(p.getUUID());
        var power = new BookPower(p, d, book).stored();
        var net = network(p, d);
        var purse = new Purse(new Stock.OfPlayer(p), net);
        java.util.function.Predicate<net.minecraft.world.item.Item> craftable = i -> net != null && Networks.canCraft(p, d.link, i);
        boolean list = p.containerMenu instanceof BookMenu;
        if (d.looking != null && !BookData.ALL.equals(d.looking) && mine.stream().noneMatch(j -> j.id.equals(d.looking))) d.looking = null;
        d.wants.clear();
        tellLayers(p, d, mine);
        var tasks = new ArrayList<ToClient.Task>();
        var tempo = tempo(p, book, d.rack());
        boolean free = free(p);
        long left = power;
        boolean counted = false;
        for (var j : mine) {
            counted |= recount(p, d, works, j, counted);
            boolean at = j.id.equals(d.looking);
            if (at && list) sendStores(p, d, j.bill, purse);
            var lines = free && !j.undo ? granted(j.bill) : purse.pay(j.bill, craftable);
            if (j.undo) lines.clear(); // going back asks nobody for blocks
            long energy = j.undo ? 0 : j.bill.energy;
            left -= energy;
            var lacks = lines.stream().filter(l -> l.missing() > 0).toList();
            if (at || BookData.ALL.equals(d.looking)) lacks.forEach(l -> d.wants.merge(l.item().getItem(), l.missing(), Long::sum));
            tasks.add(new ToClient.Task(j.id, j.todo.rune, j.undo, j.aside, j.kept, j.status.ordinal(), Math.max(0, j.all() - j.remaining()), j.all(), j.bill.cuts, j.bill.fills, j.bill.moves, energy,
                    j.bill.seconds(j.undo ? tempo.back() : tempo, j.undo), energy > 0 && left < 0, works.beside(j, true) != null, works.beside(j, false) != null,
                    lacks.isEmpty() ? Items.AIR : lacks.get(0).item().getItem(), lacks.stream().mapToLong(ToClient.Line::missing).sum(), lacks.size(), list ? first(lines) : j.aside ? List.copyOf(lacks.subList(0, Math.min(3, lacks.size()))) : List.of(), list ? out(j.todo) : List.of()));
        }
        var queue = new ToClient.Queue(tasks, Config.BOOK_QUEUE.get());
        if (list && !tasks.isEmpty() || !queue.equals(d.queue)) Net.to(p, queue);
        d.queue = queue;

        int slot = d.slotAt(p.level().dimension(), p.blockPosition(), Config.DRAFT_DISTANCE.get());
        var job = mine.stream().filter(j -> !j.aside && !j.kept && j.status != Job.Status.AWAY).findFirst().orElse(null);
        int done = job == null ? 0 : Math.max(0, job.all() - job.remaining()), total = job == null ? 0 : job.all(), status = job == null ? 0 : job.status.ordinal();
        var b = slot < 0 ? null : count(p, d, d.drafts[slot]);
        if (list && (d.looking == null || BookData.ALL.equals(d.looking))) sendStores(p, d, b, purse);
        if (b == null) {
            Net.to(p, new ToClient.Bills(-1, 0, 0, 0, 0, 0, power, reach(p, d, free), List.of(), done, total, status, -1, List.of()));
            return;
        }
        var lines = free ? granted(b) : purse.pay(b, craftable);
        if (d.looking == null) for (var l : lines) if (l.missing() > 0) d.wants.merge(l.item().getItem(), l.missing(), Long::sum);
        var halt = d.halts.get(d.drafts[slot]);
        Net.to(p, new ToClient.Bills(slot, b.cuts, b.fills, b.moves, b.blocked, b.energy, power, reach(p, d, free), first(lines), done, total, status, halt == null ? -1 : halt.done(), list ? out(d.drafts[slot]) : List.of()));
    }

    /** What was left out of a drawing, for the list. What was drawn there since then is not counted. */
    private static List<ToClient.Out> out(Draft draft) {
        var all = new ArrayList<ToClient.Out>();
        draft.out().of().forEach((b, m) -> {
            var n = Leave.count(m, draft.map);
            int many = n.getOrDefault(b, 0), along = n.values().stream().mapToInt(Integer::intValue).sum() - many;
            if (many + along > 0) all.add(new ToClient.Out(b, many, along));
        });
        return all.size() > 64 ? all.subList(0, 64) : all;
    }

    /** What it is made of, when nobody is asked for any of it. */
    private static List<ToClient.Line> granted(Bill b) {
        var lines = new ArrayList<ToClient.Line>();
        b.need.forEach((i, n) -> lines.add(new ToClient.Line(new ItemStack(i), n, n, 0, 0, false)));
        if (b.loose > 0) lines.add(new ToClient.Line(ItemStack.EMPTY, b.loose, b.loose, 0, 0, false));
        lines.sort((x, y) -> Integer.compare(y.need(), x.need()));
        return lines;
    }

    /** In creative nothing is taken from what the book is tied to, so there is nothing to say about it. */
    private static Networks.Reach reach(ServerPlayer p, BookData d, boolean free) {
        return free ? Networks.Reach.NONE : reach(p, d);
    }

    private static List<ToClient.Line> first(List<ToClient.Line> lines) {
        return lines.size() > 64 ? lines.subList(0, 64) : lines;
    }

    /** The bill of the drawing at hand, worked out again only when there is something new in it, or after a while. */
    private static Bill count(ServerPlayer p, BookData d, Draft draft) {
        if (d.bill == null || d.billOf != draft || d.billVersion != draft.version || p.tickCount - d.billAt > 200) {
            d.bill = Bill.of(p.serverLevel(), draft, d.rack(), p, ahead(p), free(p) ? Gratis.ALL : Gratis.NONE);
            d.billOf = draft;
            d.billVersion = draft.version;
            d.billAt = p.tickCount;
        }
        return d.bill;
    }

    /**
     * The bill of a work that is to be done. It is kept up to date as the work goes on, so it is counted again only once in a long while, one of them at a
     * time, and the more seldom the longer that takes: eight big ones cost no more than one. True when it was.
     */
    private static boolean recount(ServerPlayer p, BookData d, Works works, Job j, boolean enough) {
        long now = p.server.getTickCount();
        if (j.bill != null && (enough || now - j.counted < j.took)) return false;
        var level = p.server.getLevel(j.todo.dim);
        var next = j.next();
        boolean there = level != null && (next == null || level.isLoaded(next));
        if (j.bill != null && !there) return false; // land that is not there cannot be counted
        long began = System.nanoTime();
        j.bill = level == null ? new Bill() : Bill.of(level, j.todo, d.rack(), p, works.layers(j.owner, j.todo.dim, j), j.gratis(free(p)));
        j.counted = now;
        j.took = there ? (int) Math.max(200, (System.nanoTime() - began) / 1_000_000 * 40) : 40;
        return true;
    }

    /** What a Monolith has to do and what each will take, for whoever has its screen open. */
    public static List<ToClient.Task> stone(ServerPlayer p, MonolithBlockEntity m) {
        var mine = Works.of(p.server).atStone(p.serverLevel(), m.getBlockPos());
        if (mine.isEmpty()) return List.of();
        var tasks = new ArrayList<ToClient.Task>();
        var purse = new Purse(m.worker(p.serverLevel(), mine.get(0)).stock(), null);
        long now = p.server.getTickCount();
        boolean counted = false, free = free(p);
        for (var j : mine) {
            if (!counted && (j.bill == null || now - j.counted > Math.max(j.took, 200))) {
                long began = System.nanoTime();
                var w = m.worker(p.serverLevel(), j);
                j.bill = Bill.of(p.serverLevel(), j.todo, w.rack(), w.actor(), runo.core.Layers.NONE, j.gratis(w.free()));
                j.counted = now;
                j.took = (int) ((System.nanoTime() - began) / 1_000_000 * 40);
                counted = true;
            }
            var b = j.bill == null ? new Bill() : j.bill;
            var lines = free && j.owner.equals(p.getUUID()) ? granted(b) : purse.pay(b, i -> false);
            var lacks = lines.stream().filter(l -> l.missing() > 0).toList();
            tasks.add(new ToClient.Task(j.id, j.todo.rune, false, false, j != mine.get(0), j.status.ordinal(), Math.max(0, j.all() - j.remaining()), j.all(), b.cuts, b.fills, b.moves, b.energy, b.seconds(m.tempo(), false), false, false, false,
                    lacks.isEmpty() ? Items.AIR : lacks.get(0).item().getItem(), lacks.stream().mapToLong(ToClient.Line::missing).sum(), lacks.size(), lines.size() > 8 ? List.copyOf(lines.subList(0, 8)) : lines, List.of()));
        }
        return tasks;
    }

    /** What the works will leave, for the one who draws over it: each of them whole once, and then only what changed. */
    private static void tellLayers(ServerPlayer p, BookData d, List<Job> mine) {
        d.layers.removeIf(id -> mine.stream().noneMatch(j -> j.id.equals(id)));
        for (var j : mine) {
            var dim = j.todo.dim.location();
            if (d.layers.add(j.id)) {
                var all = j.todo.map;
                if (!j.flying.isEmpty()) {
                    all = all.copy();
                    for (var e : j.flying.cells.long2ObjectEntrySet()) all.put(e.getLongKey(), e.getValue(), false);
                }
                var parts = all.split(BlockMap.PART);
                for (int i = 0; i < parts.size(); i++) Net.to(p, new ToClient.Layer(j.id, dim, i == 0, parts.get(i), new long[0]));
            } else if (!j.settled.isEmpty() || !j.dressed.isEmpty()) Net.to(p, new ToClient.Layer(j.id, dim, false, j.dressed.copy(), j.settled.toLongArray()));
            j.settled.clear();
            j.dressed.clear();
        }
    }

    /** What the open book is told there is to build with, by the time that work begins, together with what it is about to cut. Only when that changed. */
    private static void sendStores(ServerPlayer p, BookData d, @Nullable Bill b, Purse purse) {
        var have = purse.all();
        if (b != null) for (var e : b.yield.object2IntEntrySet()) have.merge(e.getKey(), (long) e.getIntValue(), Long::sum);
        long slack = Long.MAX_VALUE;
        if (b != null && b.loose > 0) {
            slack = -b.loose;
            for (var f : Bill.fillers()) slack += Math.max(0, have.getOrDefault(f.asItem(), 0L) - b.need.getOrDefault(f.asItem(), 0));
        }
        var all = new ArrayList<ToClient.Some>();
        for (var i : Choice.lines()) {
            var twin = Cost.alsoPays(i);
            long n = have.getOrDefault(i, 0L) + (twin == Items.AIR ? 0 : have.getOrDefault(twin, 0L));
            if (n > 0) all.add(new ToClient.Some(i, n, n - (b == null ? 0 : b.need.getOrDefault(i, 0))));
        }
        var told = new ToClient.Stores(Math.max(0, slack), all);
        if (told.equals(d.stores)) return;
        d.stores = told;
        Net.to(p, told);
    }

    /** Shows everybody around what a player is doing with the tool in their hand. */
    public static void doing(ServerPlayer p, ToServer.Doing what) {
        var d = BookStore.of(p);
        if (d.toldAt != p.tickCount) d.told = 0;
        d.toldAt = p.tickCount;
        if (d.open && ++d.told <= 8) Net.others(p, new ToClient.Doing(p.getId(), what));
    }

    // ---- actions

    public static void act(ServerPlayer p, ToServer.Action a, int arg) {
        var d = BookStore.of(p);
        var book = find(p);
        if (book.isEmpty()) return;
        putBack(p, d);
        switch (a) {
            case FLOAT -> {
                if (d.inHand || d.floating) return;
                d.floating = true;
                sound(p, ModRegistry.SOUND_FLOAT, 0.8f, 1);
                setOpen(p, d, true);
                d.changed();
                chapter(p, "book_awake");
            }
            case TOGGLE -> {
                if (!d.open && !d.floating && !d.inHand) d.floating = true;
                setOpen(p, d, !d.open);
            }
            case RECALL -> {
                d.floating = false;
                setOpen(p, d, false);
                d.stamp++;
            }
            case SCREEN -> {
                d.looking = null;
                openPages(p, book);
            }
            case PAGE -> {
                if (arg < 0 || arg >= BookData.PAGES || arg == d.page && !d.bare && d.wield == Rack.HAND) return;
                d.page = arg;
                d.bare = false;
                d.wield(Rack.HAND);
                d.stamp++;
                sound(p, ModRegistry.SOUND_PAGE, 0.5f, 0.95f + p.getRandom().nextFloat() * 0.15f);
            }
            case WIELD -> {
                d.stamp++; // told anyway: what the client took for granted may not be so
                if (!d.open || d.free || arg == d.wield || arg != Rack.HAND && !d.rack().wields(arg)) return;
                d.wield(arg);
                sound(p, ModRegistry.SOUND_PAGE, 0.4f, 1.2f + p.getRandom().nextFloat() * 0.1f);
            }
            case EXECUTE -> execute(p, d);
            case UNDO -> step(p, d, true);
            case REDO -> step(p, d, false);
            case CLEAR -> {
                int slot = d.slotAt(p.level().dimension(), p.blockPosition(), Config.DRAFT_DISTANCE.get());
                if (slot >= 0) forget(p, d, slot);
            }
            case FORGET -> {
                if (arg >= 0 && arg < BookData.DRAFTS && d.drafts[arg] != null) forget(p, d, arg);
            }
            case STOP, CANCEL -> cancel(p, null);
            case CANCEL_ALL -> Works.of(p.server).stopAll(p.server, p.getUUID());
            case ORDER -> order(p, d);
            case LOCK -> d.lock(arg);
            case PALETTE_CLEAR -> {
                if (!d.mix().isEmpty()) d.remember(d.picked(), Config.UNDO_STEPS.get());
                d.mix().clear();
                d.changed();
            }
            case UNLINK -> {
                d.link = null;
                d.changed();
                say(p, Tone.PLAIN, "unlinked");
            }
            case PAIRS -> pairs(p, d, arg < 0 ? Pairs.NONE : d.pairs.turned(arg > 0));
            case MOLD -> {
                d.mold = arg >= 0 && arg < d.molds.size() ? arg : -1;
                d.changed();
            }
        }
    }

    private static boolean ready(ServerPlayer p, BookData d, @Nullable Page page) {
        return d.open && !find(p).isEmpty() && (page == null || d.current() == page);
    }

    private static boolean near(ServerPlayer p, BlockPos at) {
        int r = Config.REACH.get() + 8;
        return at.distSqr(p.blockPosition()) <= (double) r * r;
    }

    /** A trail is begun in one place and ended in another, with whoever draws it on the way: it is its end that has to be near. */
    private static boolean near(ServerPlayer p, Op op) {
        if (op.type() == Op.Type.TIDE || op.type() == Op.Type.MOSS && op.mode() != Op.FADE || op.type() == Op.Type.MOUNTAIN) return near(p, op.a());
        if (op.type() != Op.Type.TRAIL) return near(p, op.a()) && near(p, op.b()) && op.path().stream().allMatch(q -> near(p, q));
        int far = Config.REACH.get() + 8 + Config.SIDE[2].get();
        return near(p, op.b()) && op.a().closerThan(op.b(), far) && op.path().stream().allMatch(q -> q.closerThan(op.b(), far));
    }

    /** Of a line that is moved it is the point in the hand that is near; the others are no farther from each other than a drawing can be. */
    private static boolean nearSome(ServerPlayer p, Op op) {
        int far = Config.REACH.get() + 8 + Config.SIDE[2].get();
        var all = op.points();
        return all.stream().anyMatch(q -> near(p, q)) && all.stream().allMatch(q -> q.closerThan(op.a(), far) && q.closerThan(op.b(), far));
    }

    // ---- drawing

    public static void stroke(ServerPlayer p, Op op, int gesture) {
        var d = BookStore.of(p);
        var page = d.current();
        if (!ready(p, d, null) || page == null || page.op != op.type() || op.radius() > page.max && !op.whole()) return;
        if (d.held != null && d.held.gesture() == gesture && op.isLine()) {
            relay(p, d, op, gesture);
            return;
        }
        putBack(p, d);
        if (op.isLine() && op.path().size() > 2 ? !nearSome(p, op) : !near(p, op)) return;
        var sel = op.selection() == null ? null : selectionHere(p, d);
        // The selection and the palette are the server's own, never the ones sent.
        if (op.erase()) {
            erase(p, d, Op.eraser(op.type(), op.a(), op.face(), op.radius()), gesture);
            return;
        }
        int radius = op.whole() ? (Config.SIDE[cover(p)].get() - 1) / 2 : op.radius(); // a whole face is as wide as the cover allows
        var b = op.type() == Op.Type.TIDE ? op.a().east(Config.SIDE[cover(p)].get() - 1) : op.b(); // so is a lake
        op = new Op(op.type(), op.a(), b, op.face(), op.amount(), radius, op.mode(), op.alt(), sel, op.type() == Op.Type.SEED ? d.plants : d.palette, false, op.path(), op.only(), op.mold(), op.line(), op.type() == Op.Type.MOSS ? op.mask().with(d.pairs, Relatives.of(p.server)) : Mask.NONE);
        if (op.type() == Op.Type.MOSS && d.palette.isEmpty() && !d.pairs.alone()) {
            say(p, Tone.BAD, "no_palette");
            return;
        }
        var draft = draftHere(p, d, op.a());
        if (draft == null) return;
        boolean chips = op.type() == Op.Type.PEBBLE && op.amount() == Op.CHIP;
        if (!chips) d.forget();
        if (op.isLine()) {
            var map = draft.map.copy();
            var line = Strand.draw(++d.strand, op, flipHere(p, d), Dress.NONE, map, hand(p, draft));
            var lines = new ArrayList<>(draft.strands);
            lines.add(line);
            var stays = lines.subList(Math.max(0, lines.size() - Strand.MOST), lines.size());
            var left = draft.left;
            for (var s : lines.subList(0, lines.size() - stays.size())) left = left.and(s.out()); // that one is a line no more
            merge(p, d, draft, change(p, draft.map, map), null, op, gesture, List.copyOf(stays), left);
            return;
        }
        var got = Flip.draw(op, new View(p.level(), chips ? d.before(draft, gesture) : draft.map, ahead(p)), flipHere(p, d), Config.SIDE[cover(p)].get());
        merge(p, d, draft, got, null, op, gesture);
    }

    // ---- lines whose points are moved

    /** How a line is drawn on a drawing: the same as any stroke, on both sides of a mirror, and without what would not be kept. */
    private static Strand.Hand hand(ServerPlayer p, Draft draft) {
        var level = p.serverLevel();
        var ahead = ahead(p);
        var world = new View(level, null, ahead);
        return (op, flip, dress, on, set, gone) -> {
            var land = new View(level, on, ahead);
            var got = Flip.draw(op, land, flip, Config.SIDE[cover(p)].get());
            var out = dress.put(got, land, on);
            var never = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            for (var e : got.cells.long2ObjectEntrySet()) {
                long k = e.getLongKey();
                var at = BlockPos.of(k);
                var real = world.real(at.getX(), at.getY(), at.getZ());
                if (level.isOutsideBuildHeight(at.getY()) || draft.isPinned(k) || Terrain.isOwned(level, at, real)) {
                    never.add(k);
                    continue;
                }
                if (real == e.getValue() && !world.isHollow(at.getX(), at.getY(), at.getZ())) {
                    if (on.cells.containsKey(k)) gone.add(k);
                } else if (on.get(k) != e.getValue() || on.loose.contains(k) != got.loose.contains(k)) set.put(k, e.getValue(), got.loose.contains(k));
            }
            return out.without(never);
        };
    }

    /** What makes one drawing of another: where there is nothing in it any more, it is as in the world. */
    private static BlockMap change(ServerPlayer p, BlockMap from, BlockMap to) {
        var world = new View(p.serverLevel(), null, ahead(p));
        var out = new BlockMap();
        for (var e : to.cells.long2ObjectEntrySet()) if (from.get(e.getLongKey()) != e.getValue() || from.loose.contains(e.getLongKey()) != to.loose.contains(e.getLongKey())) out.put(e.getLongKey(), e.getValue(), to.loose.contains(e.getLongKey()));
        for (var it = from.cells.keySet().iterator(); it.hasNext(); ) {
            long k = it.nextLong();
            int x = BlockPos.getX(k), y = BlockPos.getY(k), z = BlockPos.getZ(k);
            if (!to.cells.containsKey(k)) out.put(k, world.isHollow(x, y, z) ? BlockMap.HOLLOW : world.real(x, y, z), false);
        }
        Husk.mend(new View(p.serverLevel(), from, ahead(p)), out);
        return out;
    }

    /** Takes a line out of its drawing and into the hand: the drawing is as if it had never been there, until it is put back. */
    public static void lift(ServerPlayer p, int id, int gesture) {
        var d = BookStore.of(p);
        putBack(p, d);
        if (gesture == 0 || !ready(p, d, null) || d.current() == null) return;
        for (var draft : d.drafts) {
            if (draft == null || draft.dim != p.level().dimension()) continue;
            var line = draft.strands.stream().filter(s -> s.id() == id).findFirst().orElse(null);
            if (line == null || line.op().type() != d.current().op) continue;
            var t = Strand.take(draft.map, draft.strands, id, hand(p, draft));
            if (t == null || !merge(p, d, draft, change(p, draft.map, t.map()), null, null, gesture, t.rest(), null)) return;
            d.held = new BookData.Held(draft, t, gesture);
            return;
        }
    }

    /** Lays the line that is in the hand through other points. When it cannot be, it is again where it was. */
    private static void relay(ServerPlayer p, BookData d, Op op, int gesture) {
        var h = d.held;
        var was = h.line().line().op();
        if (d.slotOf(h.draft()) < 0 || h.draft().dim != p.level().dimension() || op.type() != was.type() || !nearSome(p, op)) {
            putBack(p, d);
            return;
        }
        // Of what is sent only how it goes counts; what it is made of is what it was made of.
        op = new Op(was.type(), op.a(), op.b(), was.face(), op.amount(), op.radius(), op.mode(), op.alt(), was.selection(), was.palette(), false, op.path(), null, was.mold(), op.line());
        var map = h.draft().map.copy();
        var line = h.line().lay(op, map, hand(p, h.draft()));
        var lines = new ArrayList<>(h.draft().strands);
        lines.add(line);
        d.held = null;
        d.forget();
        if (!op.isLine() || !merge(p, d, h.draft(), change(p, h.draft().map, map), null, op, gesture, List.copyOf(lines), null)) {
            d.held = h;
            putBack(p, d);
        }
    }

    /** Whatever line is in the hand goes back to its drawing as it was. */
    public static void putBack(ServerPlayer p, BookData d) {
        var h = d.held;
        if (h == null) return;
        d.held = null;
        if (!(d.undo.peek() instanceof BookData.Stroke s) || s.draft() != h.draft() || s.gesture() != h.gesture()) return;
        d.undo.pop();
        s.swap();
        d.changed();
        d.billNow = true;
        int slot = d.slotOf(h.draft());
        if (slot >= 0) sendDraft(p, d, slot);
    }

    /** The other button: what the brush touches goes back to how it was before the drawing. */
    private static void erase(ServerPlayer p, BookData d, Op op, int gesture) {
        int slot = d.slotNear(p.level().dimension(), op.a(), Config.DRAFT_DISTANCE.get());
        if (slot < 0) return;
        var draft = d.drafts[slot];
        var world = new View(p.level(), draft.map, ahead(p));
        var got = Flip.draw(op, world, flipHere(p, d), Config.SIDE[cover(p)].get());
        if (got.cells.keySet().longStream().anyMatch(draft::isPinned)) // half a building does not move: it goes back whole
            for (var pins : List.of(draft.moves.keySet(), draft.sources))
                for (var it = pins.iterator(); it.hasNext(); ) {
                    long k = it.nextLong();
                    got.put(k, world.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)), false);
                }
        merge(p, d, draft, got, null, op, gesture);
    }

    /** What the works that are to be done will leave where the player is: what is drawn now is drawn on that. */
    private static Layers ahead(ServerPlayer p) {
        return Works.of(p.server).layers(p.getUUID(), p.level().dimension(), null);
    }

    @Nullable
    private static Draft draftHere(ServerPlayer p, BookData d, BlockPos at) {
        var draft = d.draftFor(p.level().dimension(), at, Config.DRAFT_DISTANCE.get());
        if (draft == null) say(p, Tone.BAD, "two_drafts");
        return draft;
    }

    /** Adds changes to a draft, if they fit the cover, and remembers how to take them back. */
    private static boolean merge(ServerPlayer p, BookData d, Draft draft, BlockMap got, @Nullable java.util.Map<Long, Draft.Move> moves, @Nullable Op op, int gesture) {
        return merge(p, d, draft, got, moves, op, gesture, null, null);
    }

    /**
     * @param strands the lines there are in it then, when they are not the same as before
     * @param left    what is left out of it then, in the same way
     */
    private static boolean merge(ServerPlayer p, BookData d, Draft draft, BlockMap got, @Nullable java.util.Map<Long, Draft.Move> moves, @Nullable Op op, int gesture, @Nullable List<Strand> strands, @Nullable Left left) {
        boolean erase = op != null && op.erase(), mountain = op != null && !erase && op.type() == Op.Type.MOUNTAIN;
        var level = p.serverLevel();
        var world = new View(level, null, ahead(p));
        var set = new BlockMap();
        var gone = new ArrayList<Long>();
        var at = new BlockPos.MutableBlockPos();
        int owned = 0;
        for (var e : got.cells.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            at.set(k);
            if (level.isOutsideBuildHeight(at.getY()) || draft.isPinned(k) && moves == null && !erase) continue;
            var real = world.real(at.getX(), at.getY(), at.getZ());
            if (e.getValue() == BlockMap.HOLLOW) { // nobody touches what is there
                if (draft.map.get(k) != BlockMap.HOLLOW) set.put(k, BlockMap.HOLLOW, false);
                continue;
            }
            if (!erase && real != e.getValue() && Terrain.isOwned(level, at, real)) {
                owned++;
                continue;
            }
            boolean pinned = moves != null && (moves.containsKey(k) || e.getValue().isAir());
            // To take away what a work before it leaves empty is to open it, though there is nothing there.
            if (real == e.getValue() && !pinned && (erase || !world.isHollow(at.getX(), at.getY(), at.getZ()))) {
                if (draft.map.cells.containsKey(k)) gone.add(k);
            } else if (e.getValue() != draft.map.get(k) || got.loose.contains(k) != draft.map.loose.contains(k)) set.put(k, e.getValue(), got.loose.contains(k));
        }
        var last = gesture != 0 && d.undo.peek() instanceof BookData.Stroke s && s.draft() == draft && s.gesture() == gesture ? s : null;
        if (set.isEmpty() && gone.isEmpty() && (strands == null || op != null && last == null)) {
            if (last == null && !erase) say(p, Tone.PLAIN, owned > 0 ? "owned" : "nothing");
            return false;
        }
        int cover = cover(p), side = Config.SIDE[cover].get(), most = Config.BLOCKS[cover].get();
        var a = draft.map.bounds();
        var b = set.bounds();
        if (b != null) {
            var u = a == null ? b : new BoundingBox(Math.min(a.minX(), b.minX()), Math.min(a.minY(), b.minY()), Math.min(a.minZ(), b.minZ()), Math.max(a.maxX(), b.maxX()), Math.max(a.maxY(), b.maxY()), Math.max(a.maxZ(), b.maxZ()));
            if (u.getXSpan() > side || u.getZSpan() > side) {
                say(p, Tone.BAD, "too_wide", side, side);
                return false;
            }
        }
        if (!erase) {
            int all = draft.map.size(), built = draft.map.built();
            for (var e : set.cells.long2ObjectEntrySet()) {
                var old = draft.map.get(e.getLongKey());
                if (old == null) all++;
                if (e.getValue() != BlockMap.HOLLOW) built++;
                if (old != null && old != BlockMap.HOLLOW) built--;
            }
            if (built > most || all > (long) most * Husk.MOST) { // what is left empty asks for nothing, but has to be kept in mind all the same
                say(p, Tone.BAD, built > most ? "too_many" : "too_deep", String.format("%,d", built > most ? most : most * Husk.MOST));
                return false;
            }
        }
        var had = new BlockMap();
        var added = new ArrayList<Long>();
        for (var e : set.cells.long2ObjectEntrySet()) {
            var old = draft.map.get(e.getLongKey());
            if (old == null) added.add(e.getLongKey());
            else had.put(e.getLongKey(), old, draft.map.loose.contains(e.getLongKey()));
            draft.map.put(e.getLongKey(), e.getValue(), set.loose.contains(e.getLongKey()));
        }
        java.util.Map<Long, Draft.Move> dropped = java.util.Map.of();
        for (long k : gone) {
            had.put(k, draft.map.get(k), draft.map.loose.contains(k));
            draft.map.remove(k);
            if (!draft.isPinned(k)) continue;
            dropped = java.util.Map.copyOf(draft.moves);
            draft.moves.clear();
            draft.sources.clear();
        }
        int raised = 0;
        if (erase) raised = Math.min(0, (int) draft.map.cells.values().stream().filter(s -> !s.isAir()).count() - draft.mountain); // what is no longer there does not pay Ilara's debt
        if (mountain) for (var s : set.cells.values()) if (!s.isAir()) raised++;
        if (op == null && left != null) raised = !gone.isEmpty() ? Math.min(0, (int) draft.map.cells.values().stream().filter(s -> !s.isAir()).count() - draft.mountain) : draft.rune == Page.MOUNTAIN.ordinal() ? added.size() : 0;
        draft.mountain += raised;
        if (moves != null) moves.forEach(draft::addMove);
        draft.version++;
        var lines = draft.strands;
        if (strands != null) draft.strands = strands;
        var out = draft.left;
        if (left != null) draft.left = left;
        d.halts.remove(draft);
        if (d.cancelled != draft) d.cancelled = null; // something else is being looked at
        if (op != null && !erase && d.current() != null) draft.rune = d.current().ordinal();
        if (last != null) { // still the same gesture: what was there before it began is what counts
            d.undo.pop();
            var first = new it.unimi.dsi.fastutil.longs.LongOpenHashSet(last.added());
            for (var e : had.cells.long2ObjectEntrySet())
                if (!first.contains(e.getLongKey()) && !last.had().cells.containsKey(e.getLongKey())) last.had().put(e.getLongKey(), e.getValue(), had.loose.contains(e.getLongKey()));
            for (long k : added) if (!last.had().cells.containsKey(k)) first.add(k);
            d.remember(new BookData.Stroke(draft, last.had(), first.toLongArray(), dropped.isEmpty() ? last.moves() : dropped, last.mountain() + raised, gesture, last.strands(), last.left()), Config.UNDO_STEPS.get());
        } else d.remember(new BookData.Stroke(draft, had, added.stream().mapToLong(Long::longValue).toArray(), dropped, raised, gesture, lines, out), Config.UNDO_STEPS.get());
        d.fresh();
        d.changed();
        d.billNow = true;
        if (dropped.isEmpty()) sendChange(p, d, draft, set, gone.stream().mapToLong(Long::longValue).toArray());
        else sendDraft(p, d, d.slotOf(draft));
        if (strands != null) sendLines(p, d, d.slotOf(draft));
        sound(p, ModRegistry.SOUND_DRAW, last == null ? 0.6f : 0.25f, erase ? 0.7f : 0.9f + p.getRandom().nextFloat() * 0.2f);
        if (owned > 0 && last == null) say(p, Tone.PLAIN, "some_owned", owned);
        chapter(p, "first_draft");
        return true;
    }

    private static void sendChange(ServerPlayer p, BookData d, Draft draft, BlockMap set, long[] gone) {
        int slot = d.slotOf(draft);
        var parts = set.split(BlockMap.PART);
        for (int i = 0; i < parts.size(); i++)
            Net.to(p, new ToClient.DraftPart(slot, draft.dim.location(), false, parts.get(i), i == 0 ? gone : new long[0], i == 0 ? draft.sources.toLongArray() : new long[0]));
    }

    private static void forget(ServerPlayer p, BookData d, int slot) {
        var draft = d.drafts[slot];
        if (draft == null || draft.isEmpty()) return;
        d.drafts[slot] = null;
        d.drop(draft);
        d.undo.removeIf(u -> u instanceof BookData.Stroke s && s.draft() == draft);
        d.redo.removeIf(u -> u instanceof BookData.Stroke s && s.draft() == draft);
        d.changed();
        d.billNow = true;
        sendDraft(p, d, slot);
        say(p, Tone.PLAIN, "cleared");
        sound(p, ModRegistry.SOUND_CLOSE, 0.6f, 1.3f);
    }

    @Nullable
    private static BoundingBox selectionHere(ServerPlayer p, BookData d) {
        return d.selection != null && p.level().dimension().location().toString().equals(d.selectionDim) ? d.selection : null;
    }

    @Nullable
    private static Flip flipHere(ServerPlayer p, BookData d) {
        return d.flip != null && p.level().dimension().location().toString().equals(d.flipDim) ? d.flip : null;
    }

    public static void select(ServerPlayer p, @Nullable BoundingBox box) {
        var d = BookStore.of(p);
        if (!ready(p, d, null) || !d.has(Page.STAKE)) return;
        if (box != null) {
            int side = Config.SIDE[cover(p)].get();
            if (!near(p, box.getCenter())) return;
            if (box.getXSpan() > side || box.getZSpan() > side) {
                say(p, Tone.BAD, "too_wide", side, side);
                d.stamp++;
                return;
            }
            box = new BoundingBox(box.minX(), Math.max(box.minY(), p.level().getMinBuildHeight()), box.minZ(), box.maxX(), Math.min(box.maxY(), p.level().getMaxBuildHeight() - 1), box.maxZ());
        }
        d.selection = box;
        d.selectionDim = p.level().dimension().location().toString();
        d.changed();
        if (box != null) sound(p, ModRegistry.SOUND_STAKE, 0.7f, 1);
    }

    public static void point(ServerPlayer p, ToServer.Use use, BlockPos pos, Direction face, int arg) {
        var d = BookStore.of(p);
        if (!near(p, pos) || !p.level().isLoaded(pos)) return;
        switch (use) {
            case COPY, TAKE -> {
                var sel = selectionHere(p, d);
                if (!ready(p, d, Page.PLATE)) return;
                if (sel == null) {
                    say(p, Tone.BAD, "no_selection");
                    return;
                }
                long volume = (long) sel.getXSpan() * sel.getYSpan() * sel.getZSpan();
                if (volume > 4L * Config.BLOCKS[cover(p)].get()) {
                    say(p, Tone.BAD, "too_many", String.format("%,d", Config.BLOCKS[cover(p)].get()));
                    return;
                }
                var plan = Plan.capture(new View(p.level(), null), sel, use == ToServer.Use.TAKE);
                if (plan.blocks.isEmpty()) {
                    say(p, Tone.BAD, "empty_plan");
                    return;
                }
                if (plan.blocks.size() > Config.BLOCKS[cover(p)].get()) {
                    say(p, Tone.BAD, "too_many", String.format("%,d", Config.BLOCKS[cover(p)].get()));
                    return;
                }
                d.plan = plan;
                d.changed();
                sendPlan(p, d);
                Net.near(p.serverLevel(), sel.getCenter(), 96, new ToClient.Moment(ToClient.Scene.COPY, p.getId(), new BlockPos(sel.minX(), sel.minY(), sel.minZ()), new BlockPos(sel.maxX(), sel.maxY(), sel.maxZ())));
                sound(p, ModRegistry.SOUND_COPY, 1, use == ToServer.Use.COPY ? 1 : 0.8f);
                say(p, Tone.GOOD, use == ToServer.Use.COPY ? "copied" : "taken", plan.blocks.size());
                if (plan.skipped > 0) say(p, Tone.PLAIN, "skipped", plan.skipped);
                chapter(p, "remembered");
            }
            case GRAB -> {
                if (ready(p, d, null)) grab(p, d, pos, face);
            }
            case MIRROR -> {
                if (!ready(p, d, Page.PLUMB)) return;
                d.flip = (arg & 3) == 0 ? null : Flip.at(pos, arg);
                d.flipDim = p.level().dimension().location().toString();
                d.changed();
                sound(p, ModRegistry.SOUND_STAKE, 0.7f, d.flip == null ? 0.8f : 1.2f);
            }
            case PASTE -> lay(p, new Row(pos, pos, Direction.UP, arg & 3, (arg & 4) != 0, 0, true));
            case PICK -> {
                if (!ready(p, d, null) || d.current() == null || !d.current().picks()) return;
                pick(p, new View(p.level(), drawnHere(p, d, pos), ahead(p)).get(pos.getX(), pos.getY(), pos.getZ()));
            }
            case LINK -> {
                if (!ready(p, d, Page.LINK)) return;
                var seen = p.level().getBlockState(pos);
                if (seen.getBlock() instanceof MonolithBlock) { // farther than the hand goes: in reach, the stone itself is touched
                    if (!touches(p, pos)) say(p, Tone.BAD, "guarded");
                    else if (p.level().getBlockEntity(pos.below(seen.getValue(MonolithBlock.PART))) instanceof MonolithBlockEntity m) tie(p, m);
                    return;
                }
                boolean net = Networks.isNetwork(p.level(), pos);
                var be = p.level().getBlockEntity(pos);
                if (!net && (be == null || !be.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent())) {
                    say(p, Tone.BAD, "bad_link");
                    return;
                }
                if (!touches(p, pos)) {
                    say(p, Tone.BAD, "guarded");
                    return;
                }
                if (be instanceof BaseContainerBlockEntity box && !box.canOpen(p)) return; // under a lock, and it says so itself
                d.link = GlobalPos.of(p.level().dimension(), pos.immutable());
                d.changed();
                d.billNow = true;
                sound(p, ModRegistry.SOUND_LINK, 0.8f, 1);
                // Tied, but of no use here: better said now than found out from a bill that counts nothing.
                boolean far = net && reach(p, d) == Networks.Reach.FAR;
                say(p, far ? Tone.BAD : Tone.GOOD, far ? "linked_far" : net ? "linked_network" : "linked_chest");
                chapter(p, "linked");
            }
        }
    }

    /** Whether the land lets them use what is there. It is far, but whoever ties it has the hand in it from then on: it is asked for as a hand that touches it asks. */
    private static boolean touches(ServerPlayer p, BlockPos pos) {
        if (!p.level().mayInteract(p, pos)) return false;
        var asked = ForgeHooks.onRightClickBlock(p, InteractionHand.MAIN_HAND, pos, new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false));
        return !asked.isCanceled() && asked.getUseBlock() != Event.Result.DENY;
    }

    /** The drawing a point is in, to see it as it is seen. */
    @Nullable
    private static BlockMap drawnHere(ServerPlayer p, BookData d, BlockPos at) {
        int slot = d.slotNear(p.level().dimension(), at, Config.DRAFT_DISTANCE.get());
        return slot < 0 ? null : d.drafts[slot].map;
    }

    /** A block like the one that is seen there goes to the hand: from the bag, or else a stack of it from the base. The tool makes room for it, and the book stays open. */
    private static void grab(ServerPlayer p, BookData d, BlockPos at, Direction face) {
        var seen = new View(p.level(), drawnHere(p, d, at), ahead(p)).get(at.getX(), at.getY(), at.getZ());
        if (seen.isAir()) seen = p.level().getBlockState(at);
        var want = seen == p.level().getBlockState(at) ? seen.getCloneItemStack(new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at), face, at, false), p.level(), at, p)
                : seen.getBlock().getCloneItemStack(p.level(), at, seen);
        if (want.isEmpty()) return;
        var inv = p.getInventory();
        if (p.getAbilities().instabuild) inv.setPickedItem(want);
        else {
            int slot = inv.findSlotMatchingItem(want);
            if (slot < 0) slot = fetch(p, d, want.getItem());
            var other = new ItemStack(Bill.line(seen)); // grass that nobody has is earth, as on the bill
            if (slot < 0 && !other.isEmpty() && !other.is(want.getItem()) && (slot = inv.findSlotMatchingItem(other)) < 0) slot = fetch(p, d, other.getItem());
            if (slot < 0) {
                say(p, Tone.BAD, "none_of", want.getHoverName());
                return;
            }
            if (net.minecraft.world.entity.player.Inventory.isHotbarSlot(slot)) inv.selected = slot;
            else inv.pickSlot(slot);
        }
        p.connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(inv.selected));
        d.bare = true;
        d.wield(Rack.HAND);
        p.level().playSound(null, p.getX(), p.getY() + 1, p.getZ(), net.minecraft.sounds.SoundEvents.ITEM_PICKUP, SoundSource.PLAYERS, 0.25f, 0.8f + p.getRandom().nextFloat() * 0.3f);
    }

    /** Brings a stack from the base the book is tied to, if there is a place for it. Gives where it is now, or -1. */
    private static int fetch(ServerPlayer p, BookData d, net.minecraft.world.item.Item item) {
        var base = network(p, d);
        var inv = p.getInventory();
        int to = inv.getFreeSlot();
        if (base == null || to < 0) return -1;
        int got = base.take(item, item.getMaxStackSize());
        if (got <= 0) return -1;
        inv.setItem(to, new ItemStack(item, got));
        return to;
    }

    /** Puts a block in the palette of the moss, or a plant among those of the seed; or takes it out. */
    public static void pick(ServerPlayer p, BlockState seen) {
        var d = BookStore.of(p);
        if (find(p).isEmpty() || java.util.Arrays.stream(Page.values()).noneMatch(q -> q.picks() && d.has(q))) return;
        boolean plant = Plants.isPlant(seen) && d.has(Page.SEED);
        var s = plant ? Plants.young(seen) : Cost.plain(Terrain.clean(seen));
        var list = plant ? d.plants : d.palette;
        if (Cost.of(s).impossible() || Cost.of(s).free() || !plant && (!Terrain.isGround(s) || d.current() == Page.SEED) || s.hasBlockEntity()) {
            say(p, Tone.BAD, d.current() == Page.SEED ? "bad_plant" : "bad_palette");
            return;
        }
        putBack(p, d);
        d.remember(d.picked(), Config.UNDO_STEPS.get());
        if (Mix.pick(list, s)) say(p, Tone.GOOD, "picked", s.getBlock().getName());
        else say(p, Tone.PLAIN, "unpicked", s.getBlock().getName());
        d.changed();
        sound(p, ModRegistry.SOUND_DRAW, 0.5f, 1.4f);
    }

    /** That block becomes the other one, or some of the mix, wherever the moss goes over it; with none it stays as it is again. */
    public static void pair(ServerPlayer p, net.minecraft.world.level.block.Block from, @Nullable net.minecraft.world.level.block.Block to) {
        var d = BookStore.of(p);
        if (find(p).isEmpty() || !d.has(Page.MOSS)) return;
        if (to != null && (from == to || !(to == Pairs.MIX ? Pairs.can(from.defaultBlockState()) : Pairs.can(from.defaultBlockState(), to.defaultBlockState())))) {
            say(p, Tone.BAD, "bad_palette");
            return;
        }
        pairs(p, d, d.pairs.with(from, to));
    }

    private static void pairs(ServerPlayer p, BookData d, Pairs now) {
        if (now.equals(d.pairs)) return;
        putBack(p, d);
        d.remember(d.picked(), Config.UNDO_STEPS.get());
        d.pairs = now;
        d.changed();
        Net.to(p, new ToClient.Paired(now));
        sound(p, ModRegistry.SOUND_DRAW, 0.5f, now.on() ? 1.4f : 1);
    }

    /** More of that block in the mix it is in, or less. */
    public static void weigh(ServerPlayer p, BlockState of, int by) {
        var d = BookStore.of(p);
        if (find(p).isEmpty()) return;
        var list = d.plants.contains(of) ? d.plants : d.palette;
        int had = Mix.parts(list, of);
        if (had == 0) return;
        Mix.parts(list, of, had + by);
        if (Mix.parts(list, of) != had) d.changed();
    }

    /** One block for another in the whole drawing around the player, or in a work that is still to be done. A step like any other, so it can be undone. */
    public static void swap(ServerPlayer p, @Nullable UUID work, boolean loose, net.minecraft.world.level.block.Block from, BlockState to) {
        swap(p, work, loose, java.util.Map.of(from, to));
    }

    /** The same with all of its family: each block of those for the one beside it, in one step. The first is the one that was chosen. */
    public static void swap(ServerPlayer p, @Nullable UUID work, boolean loose, java.util.Map<net.minecraft.world.level.block.Block, BlockState> with) {
        if (with.isEmpty()) return;
        var d = BookStore.of(p);
        putBack(p, d);
        if (find(p).isEmpty()) return;
        var job = work == null ? null : Works.of(p.server).find(p.getUUID(), work);
        int slot = d.slotAt(p.level().dimension(), p.blockPosition(), Config.DRAFT_DISTANCE.get());
        if (work == null ? slot < 0 : job == null || job.undo) return;
        var draft = job == null ? d.drafts[slot] : job.todo;
        var chosen = with.values().iterator().next();
        var got = new BlockMap();
        for (var e : draft.map.cells.long2ObjectEntrySet()) {
            var was = e.getValue();
            boolean any = draft.map.loose.contains(e.getLongKey());
            var to = loose ? chosen : with.get(was.getBlock());
            if (was.isAir() || any != loose || to == null || draft.isPinned(e.getLongKey()) || !Choice.follows(to, was)) continue;
            got.put(e.getLongKey(), Choice.dress(to, was), false);
        }
        if (got.isEmpty()) return;
        var level = job == null ? p.serverLevel() : p.server.getLevel(job.todo.dim);
        if (level != null) {
            var land = new View(level, draft.map, Works.of(p.server).layers(p.getUUID(), draft.dim, job));
            // What falls has nothing to lie on there: it stays what it was.
            if (land.isHollowed()) got.cells.long2ObjectEntrySet().removeIf(e -> Husk.falls(e.getValue()) && land.isHollow(BlockPos.getX(e.getLongKey()), BlockPos.getY(e.getLongKey()) - 1, BlockPos.getZ(e.getLongKey())));
            if (got.isEmpty()) return;
            Joints.again(land, draft.map, got);
        }
        int many = got.size();
        if (job != null) {
            d.remember(new BookData.Dressed(job.journal, job.dress(got)), Config.UNDO_STEPS.get());
            d.fresh();
            d.billNow = true;
            sound(p, ModRegistry.SOUND_DRAW, 0.6f, 1);
            say(p, Tone.GOOD, with.size() > 1 ? "swapped_all" : "swapped", many, chosen.getBlock().getName());
            var w = p.level().dimension() == job.todo.dim ? worker(p, false) : null;
            if (job.aside && w != null && able(p, job, w)) goesOn(p, job);
            return;
        }
        var halt = d.halts.get(draft);
        var lines = draft.strands.isEmpty() ? null : draft.strands.stream().map(s -> s.dressed(with, loose, draft.map, got)).toList(); // one that is moved later is of the new blocks too
        if (!merge(p, d, draft, got, null, null, 0, lines, null)) return;
        say(p, Tone.GOOD, with.size() > 1 ? "swapped_all" : "swapped", many, chosen.getBlock().getName());
        if (halt != null && !halt.job().undo) d.halts.put(draft, halt);
    }

    /**
     * Leaves a block out of the drawing around the player, or of a work that is still to be done, with whatever would have nothing to stand on without it:
     * there the land stays as it is, and nothing is asked for. Or, {@code back}, lets it in again. A step like any other, so it can be undone.
     */
    public static void leave(ServerPlayer p, @Nullable UUID work, net.minecraft.world.level.block.Block of, boolean back) {
        var d = BookStore.of(p);
        putBack(p, d);
        if (find(p).isEmpty()) return;
        var works = Works.of(p.server);
        var job = work == null ? null : works.find(p.getUUID(), work);
        int slot = d.slotAt(p.level().dimension(), p.blockPosition(), Config.DRAFT_DISTANCE.get());
        if (work == null ? slot < 0 : job == null || job.undo) return;
        var draft = job == null ? d.drafts[slot] : job.todo;
        var level = p.server.getLevel(draft.dim);
        if (level == null) return;
        var land = new View(level, draft.map, works.layers(p.getUUID(), draft.dim, job));
        var now = back ? Leave.back(of, draft.map, draft::isPinned, draft.strands, draft.left, land) : Leave.out(of, draft.map, draft::isPinned, draft.strands, draft.left, land);
        if (now.many() + now.along() == 0) {
            if (now.still() > 0) say(p, Tone.BAD, "left_no_support", now.still());
            return;
        }
        boolean all = now.gone().size() == draft.map.built(); // there was nothing else in it
        if (job == null) {
            var halt = d.halts.get(draft);
            var got = now.set().copy();
            for (long k : now.gone()) got.put(k, land.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)), false);
            if (all) for (long k : draft.map.cells.keySet()) got.put(k, land.real(BlockPos.getX(k), BlockPos.getY(k), BlockPos.getZ(k)), false); // nor is there an inside without its skin
            if (!merge(p, d, draft, got, null, null, 0, now.lines(), now.left())) return;
            if (halt != null && !halt.job().undo && !all) d.halts.put(draft, halt);
        } else if (all && !job.begun()) takeApart(p, d, works, job, now);
        else {
            d.remember(new BookData.Dressed(job.journal, job.dress(now.set(), now.gone().toLongArray(), now.left())), Config.UNDO_STEPS.get());
            d.fresh();
            redone(p, d, works, job);
            sound(p, ModRegistry.SOUND_DRAW, 0.6f, back ? 1 : 0.7f);
        }
        if (back) say(p, Tone.GOOD, now.along() > 0 ? "back_in_along" : "back_in", now.many(), of.getName(), now.along());
        else if (all && (job == null || !job.begun())) say(p, Tone.PLAIN, "left_out_all", of.getName(), Component.keybind("key.runo.undo"));
        else say(p, Tone.GOOD, now.along() > 0 ? "left_out_along" : "left_out", now.many(), of.getName(), now.along());
        if (job == null || !job.aside) return;
        var w = p.level().dimension() == draft.dim ? worker(p, false) : null;
        if (w != null && (able(p, job, w) || !lacks(job))) goesOn(p, job);
    }

    /** Whether what a work stands still for is still asked for in it. When it is not, it goes on, for as far as it gets without anything else it may lack. */
    private static boolean lacks(Job j) {
        return !j.todo.map.isIdle() && (j.status != Job.Status.NO_MATERIAL || j.bill == null || j.bill.need.getInt(j.missing) > 0 || j.bill.loose > 0 && Bill.isFiller(j.missing));
    }

    /** A work that did nothing yet has nothing left to do: it leaves the queue, and a step back gives it back as a drawing. */
    private static void takeApart(ServerPlayer p, BookData d, Works works, Job job, Leave now) {
        works.drop(job);
        var draft = job.todo;
        var had = draft.map.copy();
        var left = draft.left;
        draft.map.clear();
        draft.left = now.left();
        draft.version++;
        for (var steps : List.of(d.undo, d.redo)) steps.removeIf(u -> u instanceof BookData.Queued q && q.journal() == job.journal || u instanceof BookData.Dressed x && x.journal() == job.journal);
        d.remember(new BookData.Stroke(draft, had, new long[0], java.util.Map.of(), 0, 0, List.of(), left), Config.UNDO_STEPS.get());
        d.fresh();
        redone(p, d, works, job);
        sound(p, ModRegistry.SOUND_CLOSE, 0.6f, 1.3f);
    }

    /** A work is not what it was: those after it were drawn on what it would have left, and are counted again. */
    private static void redone(ServerPlayer p, BookData d, Works works, Job job) {
        for (var j : works.queue(p.getUUID())) {
            j.lookUnder();
            if (j != job) j.counted = 0;
        }
        works.setDirty();
        d.bill = null;
        d.changed();
        d.billNow = true;
    }

    /** Draws the remembered building, once or many times. */
    public static void lay(ServerPlayer p, Row row) {
        var d = BookStore.of(p);
        putBack(p, d);
        if (!ready(p, d, Page.PLATE) || !near(p, row.from()) || !near(p, row.to())) return;
        var plan = d.plan;
        if (plan == null) {
            say(p, Tone.BAD, "no_plan");
            return;
        }
        var draft = draftHere(p, d, row.from());
        if (draft == null) return;
        int cover = cover(p), side = Config.SIDE[cover].get(), most = Config.BLOCKS[cover].get();
        var land = new View(p.level(), draft.map, ahead(p));
        if (!plan.move) {
            var got = Flip.draw(row.from(), v -> plan.lay(row.spots(v, plan.size, plan.blocks.size(), side, most)), land, flipHere(p, d), side);
            int[] n = row.count(plan.size, plan.blocks.size(), side, most);
            draft.rune = Page.PLATE.ordinal();
            if (merge(p, d, draft, got, null, null, 0)) say(p, Tone.GOOD, n[0] * n[1] > 1 ? "pasted_many" : "pasted", n[0] * n[1]);
            return;
        }
        // What is taken away to another place stays one.
        var spot = new Row.Spot(row.from(), row.turn(), row.mirror());
        var got = new BlockMap();
        var moves = new HashMap<Long, Draft.Move>();
        var sources = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (var e : plan.blocks.cells.long2ObjectEntrySet()) {
            var local = BlockPos.of(e.getLongKey());
            long dst = plan.place(local, spot).asLong(), src = plan.from.offset(local).asLong();
            got.put(dst, Plan.turn(e.getValue(), spot.rotation(), spot.flipped()), false);
            sources.add(src);
            moves.put(dst, new Draft.Move(src, spot.rotation(), spot.flipped()));
        }
        if (sources.longStream().anyMatch(got.cells::containsKey)) {
            say(p, Tone.BAD, "overlap");
            return;
        }
        for (long s : sources) got.put(s, BlockMap.AIR, false);
        if (!draft.moves.isEmpty()) {
            say(p, Tone.BAD, "one_move");
            return;
        }
        draft.rune = Page.PLATE.ordinal();
        if (merge(p, d, draft, got, moves, null, 0)) say(p, Tone.GOOD, "will_move");
    }

    /** The same building all over the brush. */
    public static void sow(ServerPlayer p, Grove grove, int gesture) {
        var d = BookStore.of(p);
        putBack(p, d);
        if (!ready(p, d, Page.PLATE) || !near(p, grove.at()) || grove.radius() < 0 || grove.radius() > Page.PLATE.max) return;
        var plan = d.plan;
        if (plan == null || plan.move) {
            say(p, Tone.BAD, plan == null ? "no_plan" : "one_only");
            return;
        }
        var draft = draftHere(p, d, grove.at());
        if (draft == null) return;
        int cover = cover(p);
        var got = Flip.draw(grove.at(), v -> grove.draw(plan, v, Config.BLOCKS[cover].get()), new View(p.level(), d.before(draft, gesture), ahead(p)), flipHere(p, d), Config.SIDE[cover].get());
        draft.rune = Page.PLATE.ordinal();
        merge(p, d, draft, got, null, null, gesture);
    }

    private static final HashMap<UUID, BlockMap> IMPORTING = new HashMap<>();

    public static void importPlan(ServerPlayer p, ToServer.Import m) {
        var d = BookStore.of(p);
        if (find(p).isEmpty() || !d.has(Page.PLATE)) return;
        int most = Config.BLOCKS[cover(p)].get();
        if (m.first()) IMPORTING.put(p.getUUID(), new BlockMap());
        var all = IMPORTING.get(p.getUUID());
        if (all == null) return;
        for (var e : m.part().cells.long2ObjectEntrySet()) {
            var s = Cost.plain(e.getValue());
            if (!s.isAir() && !Cost.of(s).impossible()) all.put(e.getLongKey(), s, false);
        }
        if (all.size() > most) {
            IMPORTING.remove(p.getUUID());
            say(p, Tone.BAD, "too_many", String.format("%,d", most));
            return;
        }
        if (!m.last()) return;
        IMPORTING.remove(p.getUUID());
        d.plan = new Plan(all, new Vec3i(Math.max(1, m.size().getX()), Math.max(1, m.size().getY()), Math.max(1, m.size().getZ())), BlockPos.ZERO, false, 0);
        d.changed();
        sendPlan(p, d);
        say(p, Tone.GOOD, "imported", all.size());
    }

    // ---- working

    /** Hands the draft around the player over to be done: at once when the book has nothing else to do, or else after all that it has. */
    private static void execute(ServerPlayer p, BookData d) {
        int slot = d.slotAt(p.level().dimension(), p.blockPosition(), Config.DRAFT_DISTANCE.get());
        if (slot >= 0) {
            start(p, d, slot);
            return;
        }
        var mine = Works.of(p.server).queue(p.getUUID());
        if (mine.isEmpty()) {
            say(p, Tone.BAD, "no_draft");
            return;
        }
        // Nothing to add to them. Those that stand still try once more, with whatever there is.
        boolean again = false;
        for (var j : mine) if (j.aside) {
            j.takeUp();
            again = true;
        }
        d.stamp++;
        d.billNow = true;
        if (again) sound(p, ModRegistry.SOUND_START, 0.8f, 1.1f);
        say(p, again ? Tone.GOOD : Tone.PLAIN, again ? "try_again" : mine.size() > 1 ? "in_queue" : "in_queue_one", mine.size());
    }

    /** When the draft is what was left of a work that had been cancelled, it goes on with that one, and one step back takes all of it. The last one cancelled goes on at once: it was a slip. */
    private static void start(ServerPlayer p, BookData d, int slot) {
        var works = Works.of(p.server);
        int ahead = works.queue(p.getUUID()).size();
        var draft = d.drafts[slot];
        var halt = d.halts.get(draft);
        boolean slip = halt != null && d.cancelled == draft;
        if (!slip && ahead >= Config.BOOK_QUEUE.get()) {
            say(p, Tone.BAD, "queue_full", ahead);
            return;
        }
        var bill = d.billOf == draft && d.billVersion == draft.version ? d.bill : null;
        var kept = halt != null && halt.job().undo ? java.util.Set.copyOf(d.returning) : java.util.Set.<UUID>of();
        var redo = kept.isEmpty() ? List.of() : List.copyOf(d.redo);
        takeDraft(p, d, slot);
        d.redo.addAll(redo);
        d.returning.addAll(kept);
        var job = halt != null ? halt.job().again(draft) : new Job(p.getUUID(), p.getGameProfile().getName(), null, draft, false, java.util.Map.of());
        for (var steps : List.of(d.undo, d.redo)) steps.removeIf(u -> u instanceof BookData.Work w && w.journal() == job.journal);
        if (!job.undo) d.remember(new BookData.Queued(job.journal, draft), Config.UNDO_STEPS.get());
        if (bill != null) {
            job.bill = bill;
            job.counted = p.server.getTickCount();
            job.took = 200;
        }
        if (slip) works.startFirst(job);
        else works.start(job);
        d.stamp++;
        if (halt != null || ahead == 0) say(p, Tone.GOOD, halt != null ? "goes_on" : "started");
        else say(p, Tone.GOOD, "queued_book", ahead + 1);
        sound(p, ModRegistry.SOUND_START, ahead == 0 || slip ? 1 : 0.6f, ahead == 0 || slip ? 1 : 1.25f);
        sendBill(p, d, find(p)); // at once, or what was drawn would not be seen for a moment
    }

    private static Draft takeDraft(ServerPlayer p, BookData d, int slot) {
        var draft = d.drafts[slot];
        d.drafts[slot] = null;
        d.drop(draft);
        draft.settle(); // what was handed over is as it is
        d.undo.removeIf(u -> u instanceof BookData.Stroke s && s.draft() == draft);
        d.fresh();
        d.bill = null;
        d.changed();
        d.billNow = true;
        sendDraft(p, d, slot);
        return draft;
    }

    /** Gives a work up: that one, or the one that is going on. What is left of it is a drawing again, and goes on from there with one key. */
    private static void cancel(ServerPlayer p, @Nullable UUID which) {
        var works = Works.of(p.server);
        var job = which == null ? works.byBook(p.getUUID()) : works.find(p.getUUID(), which);
        if (job == null) say(p, Tone.PLAIN, "nothing_to_cancel");
        else works.stop(p.server, job, true);
    }

    /** What is asked of one of the works in the list. */
    public static void task(ServerPlayer p, ToServer.With what, @Nullable UUID work) {
        var d = BookStore.of(p);
        if (find(p).isEmpty()) return;
        d.billNow = true;
        if (what == ToServer.With.LOOK) {
            d.looking = work;
            d.stores = null;
            return;
        }
        var works = Works.of(p.server);
        var job = work == null ? null : works.find(p.getUUID(), work);
        if (job == null) return;
        if (what == ToServer.With.OUT) {
            cancel(p, work);
            return;
        }
        boolean up = what == ToServer.With.UP;
        if (works.move(job, up)) sound(p, ModRegistry.SOUND_PAGE, 0.5f, up ? 1.15f : 0.9f);
        else say(p, Tone.BAD, "same_place");
    }

    /** So much of a block is worth going on for, when a work asks for more than that. */
    private static final int LOAD = 256;

    /** Whether what a work stands still for is there now. It takes all of it, or a good load: what is picked up one by one is not swallowed by the way. */
    static boolean able(ServerPlayer p, Job j, Worker w) {
        if (w.free() && !j.undo && j.status != Job.Status.AWAY) return true;
        return switch (j.status) {
            case NO_MATERIAL -> {
                var d = BookStore.of(p);
                recount(p, d, Works.of(p.server), j, false);
                var lines = new Purse(new Stock.OfPlayer(p), network(p, d)).pay(j.bill, i -> false);
                if (lines.stream().allMatch(l -> l.missing() == 0)) yield true;
                var of = lines.stream().filter(l -> l.item().is(j.missing)).findFirst().or(() -> lines.stream().filter(l -> l.item().isEmpty()).findFirst()).orElse(null);
                yield of != null && of.need() > of.fromCut() && of.inBag() + of.inNetwork() >= Math.min(LOAD, of.need() - of.fromCut());
            }
            case NO_ENERGY -> {
                long enough = BookItem.capacity(find(p)) / 2;
                yield w.power().stored() >= Math.max(1, j.bill == null ? enough : Math.min(enough, j.bill.energy));
            }
            case NO_ROOM -> j.full.isEmpty() || w.stock().give(j.full.copyWithCount(j.full.getMaxStackSize()), true) == 0;
            case NO_TOOL -> w.free() || !w.level().isLoaded(BlockPos.of(j.stuck)) || w.rack().pick(w.level().getBlockState(BlockPos.of(j.stuck))) != null;
            case AWAY -> w.level().isLoaded(BlockPos.of(j.stuck));
            default -> true;
        };
    }

    /** It has what it stood still for, and takes its turn. */
    static void goesOn(ServerPlayer p, Job j) {
        j.takeUp();
        var d = BookStore.of(p);
        d.stamp++;
        d.billNow = true;
        say(p, Tone.GOOD, "goes_on");
    }

    /** The book turned to another work, or has none that can go on. */
    static void turned(MinecraftServer server, UUID owner) {
        var d = BookStore.of(server).get(owner);
        d.stamp++;
        d.billNow = true;
    }

    /** A work stands still. It waits in the queue for what it lacks, and the next one goes first. */
    static void putAside(ServerPlayer p, Job job, boolean another) {
        var d = BookStore.of(p);
        d.stamp++;
        d.billNow = true;
        job.counted = 0; // it is worth counting well now
        if (job.vain > 0) return; // that was said already
        var why = switch (job.status) {
            case NO_MATERIAL -> Component.translatable("runo.say.no_material", new ItemStack(job.missing).getHoverName());
            case NO_ENERGY -> Component.translatable("runo.say.no_energy");
            case NO_ROOM -> Component.translatable("runo.say.no_room");
            case NO_TOOL -> Component.translatable("runo.say.no_tool");
            default -> Component.translatable("runo.say.away");
        };
        Net.to(p, new ToClient.Say(another ? Component.translatable("runo.say.next_first", why) : why, Tone.BAD));
        Net.watching(p, new ToClient.Moment(ToClient.Scene.NO_RESOURCE, p.getId(), p.blockPosition(), p.blockPosition()));
        sound(p, ModRegistry.SOUND_FAIL, 0.9f, 1);
    }

    /** Hands the closest draft to a monolith. */
    public static boolean deliver(ServerPlayer p, MonolithBlockEntity m) {
        var d = BookStore.of(p);
        putBack(p, d);
        if (find(p).isEmpty()) return false;
        var works = Works.of(p.server);
        int ahead = works.waiting(p.serverLevel(), m.getBlockPos());
        if (ahead >= Config.MONOLITH_QUEUE.get()) {
            say(p, Tone.BAD, "monolith_busy", ahead);
            return true;
        }
        int slot = d.slotNear(p.level().dimension(), m.getBlockPos(), m.range());
        if (slot < 0) {
            say(p, Tone.BAD, "no_draft_monolith");
            return true;
        }
        var b = d.drafts[slot].map.bounds();
        int side = m.side();
        if (b.getXSpan() > side || b.getZSpan() > side) {
            say(p, Tone.BAD, "monolith_too_wide", side, side);
            return true;
        }
        var drawn = d.drafts[slot];
        if (works.queue(p.getUUID()).stream().anyMatch(j -> j.todo.dim == drawn.dim && j.todo.map.meets(drawn.map))) { // both would work there at the same time
            say(p, Tone.BAD, "over_queue");
            return true;
        }
        m.adopt(p, d);
        works.start(new Job(p.getUUID(), p.getGameProfile().getName(), m.getBlockPos(), takeDraft(p, d, slot), false, java.util.Map.of()));
        if (ahead == 0) say(p, Tone.GOOD, "delivered");
        else say(p, Tone.GOOD, "queued", ahead);
        sound(p, ModRegistry.SOUND_START, 1, 0.7f);
        chapter(p, "delivered");
        return true;
    }

    /** With the Link open, touching a monolith ties it to where the book is tied, or lets it go. False when another page is open. */
    public static boolean tie(ServerPlayer p, MonolithBlockEntity m) {
        var d = BookStore.of(p);
        if (find(p).isEmpty() || d.current() != Page.LINK) return false;
        if (d.link == null) {
            say(p, Tone.BAD, "link_first");
            return true;
        }
        boolean on = !d.link.equals(m.link());
        m.tie(on ? d.link : null);
        boolean far = on && Networks.reach(p, m.getBlockPos(), p.level(), d.link) == Networks.Reach.FAR;
        say(p, far ? Tone.BAD : on ? Tone.GOOD : Tone.PLAIN, far ? "monolith_far" : on ? "monolith_linked" : "monolith_unlinked");
        sound(p, ModRegistry.SOUND_LINK, 0.8f, on ? 1 : 0.7f);
        return true;
    }

    /** What a work did can be taken back; what an undoing did can be done again. */
    private static void remember(BookData d, Job job) {
        if (!job.undo) d.done(job.journal, Config.UNDO_STEPS.get());
        else if (!job.journal.isEmpty() && d.returning.contains(job.id)) d.redo.push(new BookData.Work(job.journal));
    }

    /** It came back as part of the drawing of another one. What it had already done is a step of its own. */
    static void joined(MinecraftServer server, Job job) {
        remember(BookStore.of(server).get(job.owner), job);
    }

    /** @param more whether the book has another one to go on with: then this is not the end yet */
    static void finished(MinecraftServer server, Job job, Worker w, boolean more) {
        var d = BookStore.of(server).get(job.owner);
        remember(d, job);
        d.returning.remove(job.id);
        d.bill = null;
        d.changed();
        d.billNow = true;
        var p = server.getPlayerList().getPlayer(job.owner);
        if (!job.undo) {
            var c = job.next() != null ? job.next() : w.home();
            var b = job.journal.after.bounds();
            if (b != null) c = b.getCenter();
            Net.near(w.level(), c, 128, new ToClient.Moment(more ? ToClient.Scene.NEXT : ToClient.Scene.FINISH, p == null ? -1 : p.getId(), b == null ? c : new BlockPos(b.minX(), b.minY(), b.minZ()), b == null ? c : new BlockPos(b.maxX(), b.maxY(), b.maxZ())));
            if (!more) w.level().playSound(null, c, ModRegistry.SOUND_FINISH.get(), SoundSource.BLOCKS, 2, 1);
        }
        if (p == null) return;
        if (job.undo) say(p, Tone.GOOD, free(p) ? "undone_free" : "undone");
        else if (job.moved > 0) say(p, Tone.GOOD, "done_moved", job.cut + job.traded, job.placed, job.moved);
        else say(p, Tone.GOOD, "done", job.cut + job.traded, job.placed);
        int left = job.skipped.values().stream().mapToInt(Integer::intValue).sum();
        if (left > 0) p.displayClientMessage(skippedLine(job), false);
        if (!job.undo && !job.todo.left.isEmpty()) p.displayClientMessage(leftLine(job.todo.left), false);
        if (!job.undo && job.placed + job.cut > 0) chapter(p, "first_work");
        if (!job.undo && job.todo.mountain >= Config.DEBT.get() && job.placed - job.journal.free.put().size() >= Config.DEBT.get()) settle(p); // what was put for nothing pays for nothing
    }

    private static MutableComponent skippedLine(Job job) {
        var c = Component.translatable("runo.say.left");
        boolean first = true;
        for (var e : job.skipped.entrySet()) {
            c.append(first ? " " : ", ").append(Component.translatable("runo.skip." + e.getKey().name().toLowerCase(java.util.Locale.ROOT), e.getValue()));
            first = false;
        }
        return c;
    }

    /** What was left out because somebody asked for it, once the work is over: it does not go unsaid. */
    private static MutableComponent leftLine(Left left) {
        var all = new java.util.LinkedHashMap<net.minecraft.world.level.block.Block, Integer>();
        for (var m : left.of().values()) Leave.count(m, null).forEach((b, n) -> all.merge(b, n, Integer::sum));
        var c = Component.empty();
        int n = 0;
        for (var e : all.entrySet()) {
            if (n++ == 6) {
                c.append(", …");
                break;
            }
            c.append(n > 1 ? ", " : "").append(e.getValue() + " ").append(e.getKey().getName());
        }
        return Component.translatable("runo.say.left_out_end", c);
    }

    private static void settle(ServerPlayer p) {
        if (settled(p)) return;
        chapter(p, "debt_settled");
        Net.near(p.serverLevel(), p.blockPosition(), 160, new ToClient.Moment(ToClient.Scene.DEBT_SETTLED, p.getId(), p.blockPosition(), p.blockPosition()));
        p.level().playSound(null, p.blockPosition(), ModRegistry.SOUND_DEBT.get(), SoundSource.PLAYERS, 2, 1);
        BookStore.of(p).changed();
    }

    /** A job that was given up: what is left becomes a draft again. */
    static void stopped(MinecraftServer server, Job job, @Nullable Worker w, boolean tell) {
        var d = BookStore.of(server).get(job.owner);
        var p = server.getPlayerList().getPlayer(job.owner);
        var rest = job.todo;
        boolean book = job.monolith == null;
        remember(d, job);
        if (!rest.isEmpty() && (book || !job.undo)) {
            rest.version++;
            int slot = -1;
            for (int i = 0; i < BookData.DRAFTS && slot < 0; i++) if (d.drafts[i] == null || d.drafts[i].isEmpty()) slot = i;
            if (slot < 0 && book && p != null) { // it is to be seen, and to be gone on with: the one that is farthest makes way, and comes back afterwards
                double far = -1;
                for (int i = 0; i < BookData.DRAFTS; i++) {
                    double r = d.drafts[i] == d.cancelled ? 0 : d.drafts[i].dim != p.level().dimension() ? Double.MAX_VALUE : d.drafts[i].distance(p.blockPosition());
                    if (r > far) {
                        far = r;
                        slot = i;
                    }
                }
                d.spare.addFirst(d.drafts[slot]);
            }
            if (slot < 0) d.spare.add(rest);
            else {
                d.drafts[slot] = rest;
                if (book) {
                    d.halts.put(rest, new BookData.Halt(job, rest));
                    d.cancelled = rest;
                }
                if (p != null) sendDraft(p, d, slot);
            }
        }
        d.bill = null;
        d.stamp++;
        d.changed();
        d.billNow = true;
        if (p == null || !tell) return;
        if (book) {
            var h = d.halts.get(rest);
            say(p, Tone.PLAIN, h == null ? "stopped" : job.begun() ? "cancelled" : "taken_out", h == null ? 0 : h.done());
            sound(p, ModRegistry.SOUND_CLOSE, 0.6f, 1.2f);
            sendBill(p, d, find(p));
            return;
        }
        switch (job.status) {
            case NO_MATERIAL -> say(p, Tone.BAD, "no_material", new ItemStack(job.missing).getHoverName());
            case NO_ENERGY -> say(p, Tone.BAD, "no_energy");
            case NO_ROOM -> say(p, Tone.BAD, "no_room");
            case NO_TOOL -> say(p, Tone.BAD, "no_tool");
            case AWAY -> say(p, Tone.BAD, "away");
            default -> say(p, Tone.PLAIN, "stopped");
        }
        if (job.status != Job.Status.WORKING) {
            Net.watching(p, new ToClient.Moment(ToClient.Scene.NO_RESOURCE, p.getId(), p.blockPosition(), p.blockPosition()));
            sound(p, ModRegistry.SOUND_FAIL, 0.9f, 1);
        }
    }

    /** One step back, or forward again. */
    private static void step(ServerPlayer p, BookData d, boolean back) {
        var from = back ? d.undo : d.redo;
        var to = back ? d.redo : d.undo;
        var works = Works.of(p.server);
        var mine = works.queue(p.getUUID());
        var step = from.peek();
        if (step == null) {
            say(p, Tone.PLAIN, back ? "nothing_to_undo" : "nothing_to_redo");
            return;
        }
        if (!back && mine.stream().anyMatch(j -> j.undo)) { // what comes next is what is being taken back right now
            say(p, Tone.BAD, "busy");
            return;
        }
        if (step instanceof BookData.Stroke s) {
            int slot = d.slotFor(s.draft());
            if (slot < 0) {
                say(p, Tone.BAD, "two_drafts");
                return;
            }
            from.pop();
            to.push(s.swap());
            if (d.cancelled != s.draft()) d.cancelled = null;
            d.changed();
            d.billNow = true;
            sendDraft(p, d, slot);
            sound(p, ModRegistry.SOUND_DRAW, 0.5f, back ? 0.7f : 1);
            say(p, Tone.PLAIN, back ? "stroke_undone" : "stroke_redone");
        } else if (step instanceof BookData.Picked s) {
            from.pop();
            to.push(d.put(s));
            d.changed();
            Net.to(p, new ToClient.Paired(d.pairs));
            sound(p, ModRegistry.SOUND_DRAW, 0.5f, back ? 0.7f : 1);
            say(p, Tone.PLAIN, back ? "pick_undone" : "pick_redone");
        } else if (step instanceof BookData.Dressed s) {
            from.pop();
            var job = mine.stream().filter(j -> j.journal == s.journal()).findFirst().orElse(null);
            if (job == null) {
                step(p, d, back);
                return;
            }
            to.push(new BookData.Dressed(s.journal(), job.dress(s.was().had(), s.was().none(), s.was().left())));
            redone(p, d, works, job);
            sound(p, ModRegistry.SOUND_DRAW, 0.5f, back ? 0.7f : 1);
            say(p, Tone.PLAIN, back ? "stroke_undone" : "stroke_redone");
        } else if (step instanceof BookData.Queued q) {
            var job = mine.stream().filter(j -> j.journal == q.journal()).findFirst().orElse(null);
            int slot = d.slotOf(q.draft());
            if (back ? job == null : slot < 0) {
                from.pop();
                step(p, d, back);
                return;
            }
            if (!back) {
                from.pop();
                var rest = List.copyOf(d.redo);
                start(p, d, slot);
                d.redo.addAll(rest);
                return;
            }
            if (job.begun()) {
                say(p, Tone.BAD, "busy");
                return;
            }
            from.pop();
            works.stop(p.server, job, false);
            d.drop(q.draft()); // it had not begun: it is only a drawing, like before
            to.push(q);
            sound(p, ModRegistry.SOUND_DRAW, 0.6f, 0.7f);
            say(p, Tone.PLAIN, "taken_out");
            sendBill(p, d, find(p));
        } else if (step instanceof BookData.Work w) {
            if (w.journal().dim != p.level().dimension()) {
                say(p, Tone.BAD, "other_dimension");
                return;
            }
            if (mine.stream().anyMatch(j -> j.todo.dim == w.journal().dim && (w.journal().after.meets(j.todo.map) || w.journal().movedBack.map.meets(j.todo.map)))) {
                say(p, Tone.BAD, "under_queue");
                return;
            }
            from.pop();
            var land = w.journal().reverse(new View(p.level(), null));
            if (land.isEmpty()) {
                say(p, Tone.PLAIN, back ? "nothing_to_undo" : "nothing_to_redo");
                return;
            }
            d.halts.values().removeIf(h -> h.job().journal == w.journal());
            // Going back is a favour of the land; going forward again is a work like any other, and is paid as one.
            var job = new Job(p.getUUID(), p.getGameProfile().getName(), land, back, w.journal());
            if (back) d.returning.add(job.id);
            else d.undo.push(new BookData.Queued(job.journal, land));
            works.start(job);
            d.stamp++;
            d.billNow = true;
            say(p, Tone.PLAIN, back ? "undoing" : "redoing");
            sound(p, ModRegistry.SOUND_START, 1, back ? 1.4f : 1);
        }
    }

    /** Asks the network for what the work that is looked at will lack, or all of them. */
    private static void order(ServerPlayer p, BookData d) {
        var net = network(p, d);
        if (net == null || d.wants.isEmpty()) {
            say(p, Tone.BAD, net == null ? "no_network" : "cannot_order", 0);
            return;
        }
        int asked = 0;
        for (var e : d.wants.entrySet()) if (e.getKey() != Items.AIR && Networks.craft(p, d.link, e.getKey(), e.getValue())) asked++;
        say(p, asked > 0 ? Tone.GOOD : Tone.BAD, asked > 0 ? "ordered" : "cannot_order", asked);
    }

    /** Gives one of the mod's own advancements, which are also what opens the chapters of the diary. */
    public static void chapter(ServerPlayer p, String name) {
        var a = p.server.getAdvancements().getAdvancement(runo.Runo.id(name));
        if (a == null) return;
        var progress = p.getAdvancements().getOrStartProgress(a);
        if (!progress.isDone()) for (var c : progress.getRemainingCriteria()) p.getAdvancements().award(a, c);
    }

    private static int primer(ServerPlayer p) {
        for (int i = 0; i < p.getInventory().getContainerSize(); i++) if (p.getInventory().getItem(i).is(ModRegistry.PRIMER.get())) return i;
        return -1;
    }

    /** The first shard sings, and a book that was not there before opens in the air. */
    public static void awaken(ServerPlayer p) {
        var d = BookStore.of(p);
        if (d.awakened) return;
        d.awakened = true;
        d.changed();
        var book = new ItemStack(ModRegistry.GRIMOIRE.get());
        d.book = UUID.randomUUID();
        BookItem.bind(book, d.book, p);
        // It is the apprentice's own that wakes up, when there is one.
        int slot = primer(p);
        if (slot >= 0) p.getInventory().setItem(slot, book);
        else if (!p.getInventory().add(book)) p.drop(book, false);
        Net.watching(p, new ToClient.Moment(ToClient.Scene.AWAKEN, p.getId(), p.blockPosition(), p.blockPosition()));
        p.level().playSound(null, p.blockPosition(), ModRegistry.SOUND_AWAKEN.get(), SoundSource.PLAYERS, 1.5f, 1);
        say(p, Tone.GOOD, "awakened");
    }
}
