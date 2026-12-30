package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.Config;
import runo.book.BookData;
import runo.book.BookItem;
import runo.book.BookMenu;
import runo.book.FarHand;
import runo.book.Grimoire;
import runo.book.Page;
import runo.book.Works;
import runo.core.Job;
import runo.core.Rack;
import runo.net.ToClient;
import runo.net.ToServer;
import runo.net.ToServer.Action;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

/** In creative the book asks for nothing and gives nothing, and going from one mode to the other, at any moment, makes no thing and loses none. */
@GameTestHolder("runo_creative")
@PrefixGameTestTemplate(false)
public final class CreativeTests {
    private static final String T = "bench";
    private static final int LONG = 2400;
    private static final GameType SURVIVAL = GameType.SURVIVAL, CREATIVE = GameType.CREATIVE;

    /** The mode, as the command changes it, and the tick that comes after it. */
    private static void mode(Bench b, GameType to) {
        b.player.setGameMode(to);
        Grimoire.tick(b.player);
    }

    /** A copper book with nothing in it, no energy, and nothing in the bag, on a land with a hill and a hollow. */
    private static Bench bare(GameTestHelper t) {
        var b = new Bench(t, 0);
        for (int i = 0; i < BookData.PAGES; i++) b.data.pages.setStackInSlot(i, ItemStack.EMPTY);
        BookItem.setEnergy(b.book, 0);
        rolling(b);
        return b;
    }

    /** A netherite book with all that a work asks for. */
    private static Bench rich(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        rolling(b);
        b.give(Items.DIRT, 640);
        b.give(Items.COBBLESTONE, 64);
        return b;
    }

    private static void rolling(Bench b) {
        b.land((x, z) -> 9 + Bench.bump(x, z, 14, 20, 30, 6) - Bench.bump(x, z, 27, 20, 30, 5));
    }

    /** The hill goes and the hollow is filled. */
    private static void level(Bench b) {
        b.op(Page.PLAIN, b.abs(20, 9, 20), b.abs(20, 9, 20), Direction.UP, 0, 12);
    }

    /** So that what is there before and after can be compared: wear is not what is being looked at. */
    private static void everlasting(Bench b) {
        for (int i = 0; i < Rack.SLOTS; i++) if (Rack.isTool(b.data.tools.getStackInSlot(i))) b.data.tools.getStackInSlot(i).getOrCreateTag().putBoolean("Unbreakable", true);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new GameTestAssertException(what);
    }

    /** All that somebody has: the bag, and what is really in the book. */
    private static Map<String, Integer> things(Bench b) {
        var all = new TreeMap<String, Integer>();
        Consumer<ItemStack> add = s -> {
            if (!s.isEmpty()) all.merge(s.getItem() + (s.isDamaged() ? " worn" : ""), s.getCount(), Integer::sum);
        };
        for (int i = 0; i < b.player.getInventory().getContainerSize(); i++) add.accept(b.player.getInventory().getItem(i));
        for (int i = 0; i < BookData.PAGES; i++) add.accept(b.data.pages.getStackInSlot(i));
        for (int i = 0; i < Rack.SLOTS; i++) add.accept(b.data.tools.getStackInSlot(i));
        return all;
    }

    private static List<ToClient.Task> told(Bench b) {
        b.data.billNow = true;
        Grimoire.tick(b.player);
        return ((ToClient.Queue) b.data.queue).tasks();
    }

    private static int count(Bench b, Consumer<int[]> each) {
        int[] n = new int[1];
        each.accept(n);
        return n[0];
    }

    // ---- what it is

    /** A new book, nothing in it and nothing in the bag: it draws, it is done, and nothing came out of it. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void nothing_is_asked_and_nothing_is_given(GameTestHelper t) {
        var b = bare(t);
        mode(b, CREATIVE);
        var had = things(b);
        level(b);
        b.check(b.draftSize() > 300, "it draws: " + b.draftSize());
        b.act(Action.EXECUTE);
        var task = told(b).get(0);
        b.check(task.lacks() == 0 && task.energy() == 0 && !task.tired() && task.cuts() > 100 && task.fills() > 100, "nothing is missing: " + task);
        int began = b.level.getServer().getTickCount();
        b.whenDone(() -> {
            int took = b.level.getServer().getTickCount() - began;
            b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
            b.check(took < 60, "it is soon over: " + took + " ticks");
            for (int x = 14; x < 28; x++) b.same(b.top(x, 20), 9, "level at " + x);
            b.same(things(b), had, "what one has");
            b.same(b.litter(), 0, "nothing on the floor");
            b.same(b.energy(), 0, "energy");
            b.same(b.player.totalExperience, 0, "experience");
            b.done();
        });
    }

    /** What is seen and what is there: every rune, none of them in the book. The one that was open stays open, both ways. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_runes_are_lent(GameTestHelper t) {
        var b = new Bench(t);
        b.check(java.util.EnumSet.copyOf(BookData.LENT).size() == Page.values().length && BookData.LENT.size() == BookData.PAGES, "each rune has one place");
        for (int i = 0; i < BookData.PAGES; i++) b.data.pages.setStackInSlot(i, ItemStack.EMPTY);
        b.data.pages.setStackInSlot(7, new ItemStack(ModRegistry.PAGES.get(Page.TIDE).get()));
        b.goodTools();
        b.data.page = 7;
        var had = things(b);
        CompoundTag kept = b.data.save();
        mode(b, CREATIVE);
        b.same(b.data.current(), Page.TIDE, "the same rune in the hand");
        for (var p : Page.values()) {
            b.check(b.data.has(p), p + " is there");
            b.page(p);
            b.same(b.data.current(), p, "and can be held");
        }
        b.page(Page.WIND);
        b.same(things(b), had, "what one has");
        b.same(b.data.save(), kept, "what is written in the book");
        mode(b, SURVIVAL);
        b.same(b.data.page, 7, "a rune that is not one's own is put down, and the page is the one of before");
        b.same(b.data.current(), Page.TIDE, "one's own");
        b.check(!b.data.has(Page.WIND) && b.data.has(Page.TIDE), "the others are gone");
        mode(b, CREATIVE);
        b.page(Page.TIDE);
        b.data.pages.setStackInSlot(12, b.data.pages.extractItem(7, 1, false));
        mode(b, SURVIVAL);
        b.same(b.data.page, 12, "wherever it is by then");
        b.same(things(b), had, "and nothing more");
        b.act(Action.TOGGLE);
        b.act(Action.TOGGLE);
        b.same(things(b), had, "opened and closed");
        b.done();
    }

    /** With every click there is, on every slot of the screen; thrown away, dropped all at once, and by dying. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_lent_rune_does_not_leave_the_book(GameTestHelper t) {
        var b = bare(t);
        mode(b, CREATIVE);
        var menu = new BookMenu(1, b.player.getInventory(), b.data);
        var pages = ModRegistry.PAGES.values().stream().map(r -> r.get()).toList();
        for (int i = 0; i < menu.slots.size(); i++) {
            b.check(!pages.contains(menu.slots.get(i).getItem().getItem()), "no slot has one: " + i);
            if (i >= BookMenu.OWN) continue;
            for (var how : ClickType.values()) for (int k = 0; k < 2; k++) menu.clicked(i, k, how, b.player);
            menu.setCarried(ItemStack.EMPTY);
        }
        b.act(Action.SCREEN);
        b.player.closeContainer();
        for (var p : Page.values()) {
            b.page(p);
            b.player.drop(false);
        }
        java.util.function.IntSupplier runes = () -> {
            int n = 0;
            for (int i = 0; i < b.player.getInventory().getContainerSize(); i++) if (pages.contains(b.player.getInventory().getItem(i).getItem())) n++;
            for (var e : b.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, b.player.getBoundingBox().inflate(30))) if (pages.contains(e.getItem().getItem())) n++;
            for (int i = 0; i < BookData.PAGES; i++) if (!b.data.pages.getStackInSlot(i).isEmpty()) n++;
            return n;
        };
        b.same(runes.getAsInt(), 0, "runes out of the book");
        b.player.getInventory().dropAll();
        Grimoire.tick(b.player);
        b.check(!b.data.open, "without the book there is none of it");
        b.same(runes.getAsInt(), 0, "runes on the floor");
        mode(b, SURVIVAL);
        b.same(runes.getAsInt(), 0, "runes in survival");
        for (var p : Page.values()) b.check(!b.data.has(p), p + " is not there");
        b.done();
    }

    /** What is really in the book can be taken out and put in as always, whatever is lent over it. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void what_is_ones_own_waits_in_the_book(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.data.tools.setStackInSlot(3, new ItemStack(ModRegistry.HOURGLASS.get(), 5));
        b.data.tools.setStackInSlot(4, new ItemStack(ModRegistry.PLUME.get()));
        var had = things(b);
        for (int i = 0; i < 3; i++) {
            mode(b, CREATIVE);
            b.act(Action.WIELD, Rack.ANY);
            b.same(b.data.wield, Rack.HAND, "no tool goes to the hand in creative");
            mode(b, SURVIVAL);
            b.act(Action.WIELD, 1);
            b.same(b.data.wield, 1, "and in survival it does");
        }
        mode(b, CREATIVE);
        b.same(b.data.wield, Rack.HAND, "the tool in the hand gives its place to the rune");
        b.same(things(b), had, "what one has");
        b.done();
    }

    /** Out of the creative tab comes a new one each time: any of them opens the same book. In survival a stranger's does not. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void any_book_opens(GameTestHelper t) {
        var b = new Bench(t, 0);
        mode(b, CREATIVE);
        var other = new ItemStack(ModRegistry.GRIMOIRE_NETHERITE.get());
        b.player.getInventory().setItem(3, other);
        Grimoire.openPages(b.player, other);
        b.check(b.player.containerMenu instanceof BookMenu, "a new one opens");
        b.same(BookItem.bookId(other), b.data.book, "as the same");
        b.player.closeContainer();
        mode(b, SURVIVAL);
        var third = new ItemStack(ModRegistry.GRIMOIRE.get());
        b.player.getInventory().setItem(4, third);
        Grimoire.openPages(b.player, third);
        b.check(!(b.player.containerMenu instanceof BookMenu), "in survival one is enough");
        b.done();
    }

    /** As wide as the best cover lets it be, with the first of them; and in survival no more than its own. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void as_wide_as_the_best_cover(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.flat(8);
        Runnable row = () -> { // near enough to each other to be one drawing
            for (int x = 2; x < 40; x += 12) b.op(Page.WELL, b.abs(x, 8, 20), b.abs(x, 8, 20), Direction.UP, 1, 0);
        };
        row.run();
        b.same(b.draftSize() % 3, 0, "the last is too far for copper: " + b.draftSize());
        int one = b.draftSize() / 3;
        mode(b, CREATIVE);
        row.run();
        b.same(b.draftSize(), 4 * one, "and not in creative");
        mode(b, SURVIVAL);
        b.op(Page.WELL, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 1, 0);
        b.same(b.draftSize(), 4 * one, "what was drawn stays, and does not grow in survival");
        b.done();
    }

    /** Whose land it is, and what has an owner, count as much as ever. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_land_of_others_stays(GameTestHelper t) {
        var b = bare(t);
        b.flat(8);
        b.set(18, 8, 20, Blocks.CHEST);
        ((ChestBlockEntity) b.level.getBlockEntity(b.abs(18, 8, 20))).setItem(0, new ItemStack(Items.DIAMOND, 3));
        var claimed = List.of(b.abs(21, 8, 20), b.abs(21, 9, 24));
        Consumer<BlockEvent.BreakEvent> cut = e -> {
            if (claimed.contains(e.getPos())) e.setCanceled(true);
        };
        Consumer<BlockEvent.EntityPlaceEvent> put = e -> {
            if (claimed.contains(e.getPos())) e.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(cut);
        MinecraftForge.EVENT_BUS.addListener(put);
        mode(b, CREATIVE);
        b.op(Page.WELL, b.abs(20, 8, 18), b.abs(20, 8, 18), Direction.UP, 2, 3);
        b.op(Page.SPROUT, b.abs(20, 8, 25), b.abs(20, 8, 25), Direction.UP, 2, 2);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            MinecraftForge.EVENT_BUS.unregister(cut);
            MinecraftForge.EVENT_BUS.unregister(put);
            b.check(b.at(18, 8, 20).is(Blocks.CHEST) && ((ChestBlockEntity) b.level.getBlockEntity(b.abs(18, 8, 20))).getItem(0).getCount() == 3, "the chest and what is in it");
            b.check(!b.at(21, 8, 20).isAir(), "what is claimed is not dug");
            b.check(b.at(21, 9, 24).isAir(), "nor built on: " + b.at(21, 9, 24));
            b.check(b.at(20, 8, 18).isAir() && !b.at(20, 9, 25).isAir(), "and the rest is done");
            b.same(b.litter(), 0, "nothing on the floor");
            b.done();
        });
    }

    /** With the option off, creative is what it was: no energy, and all the rest is asked for. */
    @GameTest(template = T, timeoutTicks = LONG, batch = "creative_off")
    public static void it_can_be_turned_off(GameTestHelper t) {
        Config.CREATIVE.set(false);
        var b = new Bench(t, 0);
        b.flat(8);
        mode(b, CREATIVE);
        b.check(!b.data.free, "nothing is lent");
        for (int i = 0; i < BookData.PAGES; i++) b.same(Page.of(b.data.rune(i)), Page.values()[i], "one's own pages");
        b.op(Page.WELL, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 1, 2);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
            b.check(b.has(Items.DIRT) > 0, "what is cut goes to the bag");
            b.op(Page.SPROUT, b.abs(30, 8, 30), b.abs(30, 8, 30), Direction.UP, 5, 3);
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                b.same(b.queue().size(), 1, "it waits for its blocks");
                b.same(b.queue().get(0).status, Job.Status.NO_MATERIAL, "and says so");
                Config.CREATIVE.set(true);
                Grimoire.tick(b.player);
                b.check(b.data.free, "turned on, it is there at once");
                t.startSequence().thenWaitUntil(() -> check(b.queue().isEmpty(), "it goes on")).thenExecute(b::done);
            });
        });
    }

    // ---- from one mode to the other

    /**
     * Done and taken back, in whatever modes, and with the mode changing while each of the two goes on: the land is as it was, and so is all that one has.
     *
     * @param doing  the mode it is begun in, and {@code undoing} that of the way back
     * @param change after how many ticks each of them goes on in the other mode; 0 for never
     */
    private static void there_and_back(GameTestHelper t, GameType doing, GameType undoing, int change) {
        var b = rich(t);
        everlasting(b);
        var land = b.snapshot();
        var had = things(b);
        mode(b, doing);
        level(b);
        int size = b.draftSize();
        var bill = runo.core.Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player, runo.core.Layers.NONE, doing == CREATIVE ? runo.core.Gratis.ALL : runo.core.Gratis.NONE);
        b.act(Action.EXECUTE);
        var job = b.queue().get(0);
        if (change > 0) t.startSequence().thenIdle(change).thenExecute(() -> {
            b.check(!b.queue().isEmpty() && job.begun(), "it was over before the mode changed");
            mode(b, doing == CREATIVE ? SURVIVAL : CREATIVE);
        });
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
            int put = job.journal.free.put().size(), took = job.journal.free.took().size();
            runo.Runo.LOG.info("[creative] {} then {}, changed after {}: {} of {} placed for nothing, {} taken away for nothing where {} were cut", doing, undoing, change, put, job.placed, took, job.cut);
            if (change > 0) b.check(put > 0 && put < job.placed || took > 0 && took < job.cut, "some of it paid, and some not: " + put + " of " + job.placed + ", " + took + " of " + job.cut);
            else b.check(doing == CREATIVE ? put == job.placed && took >= job.cut : put == 0 && took == 0, "all of it, or none");
            if (doing == CREATIVE && change == 0) b.same(things(b), had, "nothing was spent, and nothing came");
            b.check(size > 300 && job.cut > 100 && job.placed > 100, "it was worth it");
            b.same(job.cut + job.traded, bill.cuts, "as many are said to have gone as the bill had told, " + job.traded + " of them for another in their place");
            b.same(job.placed, bill.fills, "and as many to have come");
            mode(b, undoing);
            b.act(Action.UNDO);
            if (change > 0) t.startSequence().thenIdle(change).thenExecute(() -> mode(b, undoing == CREATIVE ? SURVIVAL : CREATIVE));
            b.whenDone(() -> {
                b.same(b.draftSize(), 0, "left to take back: " + b.leftovers());
                b.same(b.snapshot(), land, "the land as it was");
                b.same(things(b), had, "what one has");
                b.same(b.litter(), 0, "nothing on the floor");
                b.done();
            });
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void there_and_back_in_survival(GameTestHelper t) {
        there_and_back(t, SURVIVAL, SURVIVAL, 0);
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void there_and_back_in_creative(GameTestHelper t) {
        there_and_back(t, CREATIVE, CREATIVE, 0);
    }

    /** What was done for nothing gives nothing when it goes. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void done_in_creative_and_undone_in_survival(GameTestHelper t) {
        there_and_back(t, CREATIVE, SURVIVAL, 0);
    }

    /** What was cut went to the bag, and comes back out of it: it is not there twice. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void done_in_survival_and_undone_in_creative(GameTestHelper t) {
        there_and_back(t, SURVIVAL, CREATIVE, 0);
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void from_survival_to_creative_half_way(GameTestHelper t) {
        there_and_back(t, SURVIVAL, SURVIVAL, 7);
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void from_creative_to_survival_half_way(GameTestHelper t) {
        there_and_back(t, CREATIVE, CREATIVE, 2);
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void half_way_there_and_half_way_back(GameTestHelper t) {
        there_and_back(t, CREATIVE, SURVIVAL, 2);
    }

    /** Taken back, and done again in the other mode, and taken back once more. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void done_again_in_the_other_mode(GameTestHelper t) {
        var b = rich(t);
        var land = b.snapshot();
        int matter = b.matter();
        level(b);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            var done = b.snapshot();
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.snapshot(), land, "back");
                int dirt = b.has(Items.DIRT);
                mode(b, CREATIVE);
                b.act(Action.REDO);
                b.whenDone(() -> {
                    b.same(b.snapshot(), done, "done again");
                    b.same(b.has(Items.DIRT), dirt, "for nothing");
                    mode(b, SURVIVAL);
                    b.act(Action.UNDO);
                    b.whenDone(() -> {
                        b.same(b.snapshot(), land, "back again");
                        b.same(b.has(Items.DIRT), dirt, "and nothing came of it");
                        b.act(Action.REDO);
                        b.whenDone(() -> {
                            b.same(b.snapshot(), done, "and once more");
                            b.check(b.has(Items.DIRT) != dirt, "paid this time");
                            b.same(b.matter(), matter, "earth in the world");
                            b.done();
                        });
                    });
                });
            });
        });
    }

    /** With no more blocks it stands still; creative comes, and it goes on by itself; survival comes back, and what was paid for is all that ever comes back. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_whole_queue_goes_on(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        everlasting(b);
        b.flat(8);
        b.give(Items.DIRT, 30);
        var land = b.snapshot();
        var had = things(b);
        int most = Config.BOOK_QUEUE.get();
        for (int i = 0; i < most; i++) {
            int x = 6 + i % 4 * 9, z = 8 + i / 4 * 20;
            b.op(Page.SPROUT, b.abs(x, 8, z), b.abs(x, 8, z), Direction.UP, 3, 3);
            b.act(Action.EXECUTE);
        }
        b.same(b.queue().size(), most, "a full queue");
        b.whenDone(() -> {
            b.check(b.queue().size() >= most - 1 && b.queue().stream().allMatch(j -> j.aside || j.kept), "all of them wait: " + b.queue().size());
            int spent = 30 - b.has(Items.DIRT);
            b.check(told(b).stream().anyMatch(x -> x.lacks() > 0), "and say of what");
            mode(b, CREATIVE);
            for (var x : told(b)) b.check(x.lacks() == 0 && x.energy() == 0 && !x.tired(), "at once nothing is missing: " + x);
            t.startSequence().thenWaitUntil(() -> check(b.queue().isEmpty(), "not done yet")).thenIdle(3).thenExecute(() -> {
                b.same(30 - b.has(Items.DIRT), spent, "nothing more was spent");
                for (int i = 0; i < most; i++) b.same(b.top(6 + i % 4 * 9, 8 + i / 4 * 20), 11, "the hill " + i);
                mode(b, SURVIVAL);
                for (int i = 0; i < most; i++) b.act(Action.UNDO);
            }).thenWaitUntil(() -> check(b.queue().isEmpty(), "not back yet")).thenIdle(3).thenExecute(() -> {
                b.same(b.snapshot(), land, "the land as it was");
                b.same(things(b), had, "what one has");
                b.same(b.litter(), 0, "nothing on the floor");
                b.done();
            });
        });
    }

    /** From creative to survival with an empty bag: it stands still where it is, asks from then on, and the bill says so at once. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void survival_charges_from_then_on(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        mode(b, CREATIVE);
        var land = b.snapshot();
        b.whole(Page.SPROUT, b.abs(20, 8, 20), Direction.UP, 3);
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 6, 10);
        int size = b.draftSize();
        b.check(size > 1500, "a great one: " + size);
        b.act(Action.EXECUTE);
        t.startSequence().thenIdle(2).thenExecute(() -> {
            mode(b, SURVIVAL);
            var j = b.queue().get(0);
            b.check(j.begun() && j.todo.map.size() > 100, "half way: " + j.todo.map.size());
            var task = told(b).get(0);
            b.check(task.lacks() > 100 && task.energy() > 0, "the bill is of what is left: " + task);
        });
        b.whenDone(() -> {
            b.same(b.queue().get(0).status, Job.Status.NO_MATERIAL, "it waits for blocks");
            b.check(things(b).keySet().stream().noneMatch(x -> x.equals("dirt")), "none came of it");
            b.act(Action.CANCEL);
            b.act(Action.CLEAR);
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.snapshot(), land, "the land as it was");
                b.check(things(b).keySet().stream().noneMatch(x -> x.equals("dirt")), "and nothing in the bag: " + things(b));
                b.done();
            });
        });
    }

    /** The way back is written down with the rest: after the game was closed it still gives nothing for what cost nothing. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_way_back_is_kept(GameTestHelper t) {
        var b = rich(t);
        mode(b, CREATIVE);
        level(b);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            mode(b, SURVIVAL);
            var had = things(b);
            b.act(Action.UNDO);
            var works = Works.of(b.level.getServer());
            var job = b.queue().get(0);
            var again = Job.load(b.level.holderLookup(Registries.BLOCK), job.save());
            b.same(again.gratis(false), job.gratis(false), "what it knows");
            b.check(job.gratis(false).put().size() > 100, "and it knows a lot");
            works.stop(b.level.getServer(), job, false);
            b.act(Action.CLEAR);
            works.start(again);
            b.whenDone(() -> {
                b.same(b.top(14, 20), 15, "the hill is back");
                b.same(things(b), had, "what one has");
                b.done();
            });
        });
    }

    /** Cancelled in one mode and gone on with in the other: one step back takes all of it, and each part by what it cost. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void cancelled_in_one_mode_and_gone_on_in_the_other(GameTestHelper t) {
        var b = rich(t);
        var land = b.snapshot();
        var had = things(b);
        level(b);
        b.act(Action.EXECUTE);
        t.startSequence().thenIdle(8).thenExecute(() -> {
            b.act(Action.CANCEL);
            mode(b, CREATIVE);
            b.act(Action.EXECUTE);
        }).thenIdle(2).thenWaitUntil(() -> check(!b.busy(), "still at it")).thenIdle(2).thenExecute(() -> {
            b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
            mode(b, SURVIVAL);
            b.act(Action.UNDO);
        }).thenIdle(2).thenWaitUntil(() -> check(!b.busy(), "still at it")).thenIdle(2).thenExecute(() -> {
            b.same(b.snapshot(), land, "the land as it was");
            var has = things(b);
            has.keySet().removeIf(x -> x.contains("diamond_"));
            had.keySet().removeIf(x -> x.contains("diamond_"));
            b.same(has, had, "what one has");
            b.done();
        });
    }

    // ---- what else the book does

    private static ToServer.Far aim(Bench b, boolean back, BlockPos at) {
        var eye = b.player.getEyePosition();
        var d = Vec3.atCenterOf(at).add(0, 0.5, 0).subtract(eye).normalize();
        return new ToServer.Far(back, false, eye, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) -(Math.asin(d.y) * Mth.RAD_TO_DEG), at, Direction.UP);
    }

    /** The far hand is there without the Spyglass, and takes back by what was paid, whatever the mode is by then. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void the_far_hand_is_lent_too(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        var at = b.abs(20, 60, 12);
        b.player.teleportTo(b.level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        b.player.getInventory().setItem(1, new ItemStack(Items.STONE, 20));
        b.player.getInventory().selected = 1;
        b.data.bare = true;
        t.startSequence().thenExecute(() -> {
            FarHand.put(b.player, aim(b, false, b.abs(20, 8, 20)));
            b.check(b.at(20, 9, 20).isAir(), "not in survival, without the Spyglass");
            mode(b, CREATIVE);
            b.data.bare = true;
            FarHand.put(b.player, aim(b, false, b.abs(20, 8, 20)));
            b.check(b.at(20, 9, 20).is(Blocks.STONE), "and in creative it is");
            b.same(b.has(Items.STONE), 20, "nothing spent");
        }).thenIdle(4).thenExecute(() -> {
            b.data.tools.setStackInSlot(0, new ItemStack(ModRegistry.SPYGLASS.get()));
            mode(b, SURVIVAL);
            b.data.bare = true;
            FarHand.back(b.player, aim(b, true, b.abs(20, 9, 20)));
            b.check(b.at(20, 9, 20).isAir(), "it can be taken back in survival");
            b.same(b.has(Items.STONE), 20, "and gives nothing");
        }).thenIdle(4).thenExecute(() -> {
            FarHand.put(b.player, aim(b, false, b.abs(24, 8, 24)));
            b.same(b.has(Items.STONE), 19, "one is spent");
        }).thenIdle(4).thenExecute(() -> {
            mode(b, CREATIVE);
            b.data.bare = true;
            FarHand.back(b.player, aim(b, true, b.abs(24, 9, 24)));
            b.check(b.at(24, 9, 24).isAir(), "taken back in creative");
            b.same(b.has(Items.STONE), 20, "and it is not lost");
        }).thenIdle(4).thenExecute(b::done);
    }

    /** The stone charges whoever is in survival, and is as free as the book for an owner in creative; what it does for nothing gives nothing back. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_monolith_charges_by_the_mode_of_its_owner(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        var m = WorkTests.monolith(b, 20, 9, 20);
        b.set(21, 9, 20, Blocks.CHEST);
        var chest = (ChestBlockEntity) b.level.getBlockEntity(b.abs(21, 9, 20));
        for (int i = 0; i < 10; i++) chest.setItem(i, new ItemStack(Items.DIRT, 64));
        java.util.function.IntSupplier dirt = () -> count(b, n -> {
            for (int i = 0; i < 27; i++) if (chest.getItem(i).is(Items.DIRT)) n[0] += chest.getItem(i).getCount();
        });
        m.setEnergy(1_000_000);
        b.op(Page.SPROUT, b.abs(8, 8, 8), b.abs(8, 8, 8), Direction.UP, 3, 3);
        b.check(Grimoire.deliver(b.player, m), "it takes it");
        var works = Works.of(b.level.getServer());
        int[] left = new int[2];
        t.startSequence().thenWaitUntil(() -> check(works.waiting(b.level, m.getBlockPos()) == 0, "at the first")).thenExecute(() -> {
            left[0] = dirt.getAsInt();
            left[1] = m.energy();
            b.check(left[0] < 600 && left[1] < 1_000_000, "paid in survival: " + left[0] + ", " + left[1]);
            mode(b, CREATIVE);
            b.op(Page.SPROUT, b.abs(32, 8, 32), b.abs(32, 8, 32), Direction.UP, 3, 3);
            b.check(Grimoire.deliver(b.player, m), "it takes another");
        }).thenWaitUntil(() -> check(works.waiting(b.level, m.getBlockPos()) == 0, "at the second")).thenExecute(() -> {
            b.same(b.top(32, 32), 11, "the second stands");
            b.same(dirt.getAsInt(), left[0], "nothing out of the chest");
            b.same(m.energy(), left[1], "nor of its energy");
            mode(b, SURVIVAL);
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.top(32, 32), 8, "taken back");
                b.same(b.has(Items.DIRT) + dirt.getAsInt(), left[0], "and nothing came of it");
                b.done();
            });
        });
    }

    /** Ilara's debt is paid with blocks: what cost nothing does not count. */
    @GameTest(template = T, timeoutTicks = LONG, batch = "creative_debt")
    public static void a_debt_is_not_paid_for_nothing(GameTestHelper t) {
        int asks = Config.DEBT.get();
        Config.DEBT.set(100);
        var b = rich(t);
        b.flat(8);
        java.util.function.BooleanSupplier paid = () -> b.player.getAdvancements().getOrStartProgress(b.level.getServer().getAdvancements().getAdvancement(runo.Runo.id("debt_settled"))).isDone();
        mode(b, CREATIVE);
        b.op(Page.MOUNTAIN, b.abs(12, 8, 12), b.abs(12, 8, 12), Direction.UP, 6, 8);
        b.check(b.data.drafts[0].mountain > 100, "a mountain: " + b.data.drafts[0].mountain);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(!paid.getAsBoolean(), "not in creative");
            mode(b, SURVIVAL);
            b.op(Page.MOUNTAIN, b.abs(28, 8, 28), b.abs(28, 8, 28), Direction.UP, 6, 6);
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                Config.DEBT.set(asks);
                b.same(b.draftSize(), 0, "left to do: " + b.leftovers());
                b.check(paid.getAsBoolean(), "and in survival it is");
                b.done();
            });
        });
    }

    /** How long the server takes with the pace of creative: told in the log, as [creative]. */
    @GameTest(template = T, timeoutTicks = 6000, batch = "creative_cost")
    public static void what_the_pace_costs(GameTestHelper t) {
        var b = bare(t);
        mode(b, CREATIVE);
        int most = Config.TICK_TIME.get();
        var works = Works.of(b.level.getServer());
        var steps = t.startSequence();
        for (int round = 0; round < 3; round++) for (int pace : new int[]{2000, 4000, 6000, 8000}) {
            var spent = new ArrayList<Double>();
            long[] began = new long[1];
            Consumer<TickEvent.ServerTickEvent> first = e -> {
                if (e.phase == TickEvent.Phase.END && works.byBook(b.player.getUUID()) != null) began[0] = System.nanoTime();
            }, last = e -> {
                if (e.phase == TickEvent.Phase.END && began[0] != 0) spent.add((System.nanoTime() - began[0]) / 1e6);
                began[0] = e.phase == TickEvent.Phase.END ? 0 : began[0];
            };
            int[] size = new int[1];
            int n = round;
            steps = steps.thenExecute(() -> {
                Config.CREATIVE_PACE.set(pace);
                Config.TICK_TIME.set(n == 0 ? 0 : most);
                b.land((x, z) -> 10 + 6 * Math.sin(x * 0.5) * Math.cos(z * 0.5));
                b.op(Page.PLAIN, b.abs(20, 10, 20), b.abs(20, 10, 20), Direction.UP, 0, 24);
                size[0] = b.draftSize();
                MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, TickEvent.ServerTickEvent.class, first);
                MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, TickEvent.ServerTickEvent.class, last);
                b.act(Action.EXECUTE);
            }).thenIdle(2).thenWaitUntil(() -> check(b.queue().isEmpty(), "still at it")).thenExecute(() -> {
                MinecraftForge.EVENT_BUS.unregister(first);
                MinecraftForge.EVENT_BUS.unregister(last);
                var v = spent.stream().mapToDouble(Double::doubleValue).sorted().toArray();
                runo.Runo.LOG.info(String.format(java.util.Locale.ROOT, "[creative] %d a second, %s: %d blocks in %d ticks, %.0f a second; %.1f ms on average, 95%% under %.1f, at most %.1f", pace, n == 0 ? "without a limit" : "within " + most + " ms", size[0], v.length,
                        size[0] * 20.0 / v.length, java.util.Arrays.stream(v).average().orElse(0), v[(int) (v.length * 0.95)], v[v.length - 1]));
                b.data.undo.clear();
            }).thenIdle(5);
        }
        steps.thenExecute(() -> {
            Config.CREATIVE_PACE.set(8000);
            Config.TICK_TIME.set(most);
            b.done();
        });
    }

    /** The Plume does in creative what it does today: with it the wings are there and cost nothing, and without it there are none. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_plume_is_as_it_was(GameTestHelper t) {
        var b = new Bench(t);
        mode(b, CREATIVE);
        b.check(!b.data.holds(ModRegistry.PLUME.get()), "no plume, and none is lent");
        b.same(b.data.wings.shown(), 0, "no wings either");
        int had = b.energy();
        b.data.tools.setStackInSlot(0, new ItemStack(ModRegistry.PLUME.get()));
        for (int i = 0; i < 60; i++) {
            Grimoire.tick(b.player);
        }
        b.same(b.energy(), had, "energy");
        mode(b, SURVIVAL);
        b.check(b.data.holds(ModRegistry.PLUME.get()), "it is still there");
        b.done();
    }
}
