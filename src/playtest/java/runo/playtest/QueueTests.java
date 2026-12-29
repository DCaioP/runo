package runo.playtest;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.Config;
import runo.book.BookData;
import runo.book.Grimoire;
import runo.book.Page;
import runo.book.Works;
import runo.core.Job;
import runo.net.ToServer.Action;
import runo.net.ToServer.With;

import java.util.List;
import java.util.UUID;

/** One work after the other: what is handed over while the book is busy, and all that can be done with it before its turn. */
@GameTestHolder("runo_queue")
@PrefixGameTestTemplate(false)
public final class QueueTests {
    private static final String T = "bench";
    private static final int LONG = 2400;

    private static Bench ready(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        return b;
    }

    /** A pit: it takes nothing, and gives earth. */
    private static void pit(Bench b, int x, int z) {
        b.op(Page.WELL, b.abs(x, 8, z), b.abs(x, 8, z), Direction.UP, 2, 3);
    }

    /** A hill, which takes earth. */
    private static void hill(Bench b, int x, int z) {
        b.op(Page.SPROUT, b.abs(x, 8, z), b.abs(x, 8, z), Direction.UP, 3, 3);
    }

    private static Works works(Bench b) {
        return Works.of(b.level.getServer());
    }

    /** What the book was last told about its queue. */
    private static List<runo.net.ToClient.Task> told(Bench b) {
        b.data.billNow = true;
        Grimoire.tick(b.player);
        return ((runo.net.ToClient.Queue) b.data.queue).tasks();
    }

    /** In the order in which they came, and never two at a time. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void one_after_the_other(GameTestHelper t) {
        var b = ready(t);
        int[][] at = {{8, 8}, {30, 8}, {8, 30}};
        for (var p : at) {
            pit(b, p[0], p[1]);
            b.act(Action.EXECUTE);
        }
        b.same(b.queue().size(), 3, "works to do");
        b.check(b.drawing().isEmpty(), "and nothing in hand");
        b.act(Action.EXECUTE);
        b.same(b.queue().size(), 3, "the key alone stops nothing");
        t.startSequence().thenWaitUntil(() -> {
            int begun = 0;
            for (var j : b.queue()) if (j.begun()) begun++;
            if (begun > 1) t.fail("two at a time");
            b.check(b.queue().size() == 2, "the first is not over");
        }).thenExecute(() -> {
            b.same(b.top(8, 8), 6, "the first is dug");
            b.same(b.top(8, 30), 8, "the third has not begun");
        });
        b.whenDone(() -> {
            for (var p : at) b.same(b.top(p[0], p[1]), 6, "dug at " + p[0] + ", " + p[1]);
            b.same(b.data.undo.size(), 3, "three steps to take back");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.top(8, 30), 8, "the last one is back");
                b.same(b.top(30, 8), 6, "and only that one");
                b.done();
            });
        });
    }

    /** The second one is told what it will lack once the first has taken its part, and what the first digs is there for it. Nothing is paid before its turn. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void each_one_counts_on_what_the_others_leave(GameTestHelper t) {
        var b = ready(t);
        var works = works(b);
        b.data.tools.setStackInSlot(0, ItemStack.EMPTY);
        b.data.tools.setStackInSlot(1, ItemStack.EMPTY);
        b.data.tools.setStackInSlot(2, ItemStack.EMPTY);
        hill(b, 10, 10);
        b.act(Action.EXECUTE);
        hill(b, 28, 10);
        b.act(Action.EXECUTE);
        var one = told(b);
        b.same(one.size(), 2, "two are told");
        long need = one.get(0).lacks();
        b.check(need > 20, "a hill of earth is missing: " + need);
        b.same(one.get(1).lacks(), need, "and the same for the other");
        b.give(Items.DIRT, (int) need + 10);
        int energy = b.energy();
        var two = told(b);
        b.same(two.get(0).lacks(), 0L, "enough for the first");
        b.same(two.get(1).lacks(), need - 10, "the second has what is left of it");
        b.check(two.get(1).energy() > 0 && two.get(1).seconds() > 0, "energy and time: " + two.get(1));
        b.same(b.has(Items.DIRT), (int) need + 10, "nothing was taken");
        b.same(b.energy(), energy, "nor energy");
        // A pit put before them gives them its earth.
        for (var j : List.copyOf(b.queue())) works.stop(b.level.getServer(), j, false);
        b.act(Action.CLEAR);
        b.act(Action.CLEAR);
        b.player.getInventory().clearOrCountMatchingItems(s -> s.is(Items.DIRT), 999, b.player.inventoryMenu.getCraftSlots());
        b.goodTools();
        pit(b, 20, 28);
        b.act(Action.EXECUTE);
        hill(b, 10, 10);
        b.act(Action.EXECUTE);
        var three = told(b);
        b.check(three.get(1).lacks() < need, "what is dug first is there for the second: " + three.get(1).lacks() + " of " + need);
        b.act(Action.CANCEL_ALL);
        b.check(b.queue().isEmpty(), "all are cancelled");
        b.done();
    }

    /** Cancelled and gone on with: it is the same work, one step back takes all of it, and the price is that of one. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_cancelled_work_goes_on(GameTestHelper t) {
        var b = ready(t);
        b.give(Items.DIRT, 512);
        b.give(Items.COBBLESTONE, 128);
        var before = b.snapshot();
        int matter = b.matter();
        b.op(Page.SPROUT, b.abs(12, 8, 12), b.abs(12, 8, 12), Direction.UP, 5, 5);
        int asked = b.draftSize();
        var bill = runo.core.Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player);
        int energy = b.energy();
        b.act(Action.EXECUTE);
        pit(b, 30, 30);
        b.act(Action.EXECUTE);
        t.startSequence().thenWaitUntil(() -> b.check(b.queue().get(0).placed > 10, "not half way")).thenExecute(() -> {
            var id = b.queue().get(0).id;
            b.act(Action.CANCEL);
            b.same(b.queue().size(), 1, "the other goes on");
            b.check(b.halt() != null && b.draftSize() > 0, "the rest is a drawing");
            b.act(Action.EXECUTE);
            b.same(b.queue().get(0).id, id, "the same work, and the first again");
            b.same(b.queue().get(0).total, asked, "as big as it was");
            b.check(b.queue().size() == 2 && b.halt() == null, "nothing in hand");
        });
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
            b.same(b.matter(), matter, "earth in the world");
            b.same(b.top(12, 12), 13, "the hill stands");
            b.same(b.top(30, 30), 6, "the pit is dug");
            b.check(energy - b.energy() > bill.energy, "paid: " + (energy - b.energy()) + ", the hill alone " + bill.energy);
            b.same(b.data.undo.size(), 2, "two steps");
            b.act(Action.UNDO);
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.snapshot(), before, "the land as it was");
                b.same(b.litter(), 0, "nothing on the floor");
                b.done();
            });
        });
    }

    /** One that lacks something waits, marked, and the next goes first; when the block is there, it takes its turn by itself. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_next_goes_first(GameTestHelper t) {
        var b = ready(t);
        b.op(Page.SPROUT, b.abs(10, 8, 10), b.abs(10, 8, 10), Direction.UP, 3, 3);
        Grimoire.swap(b.player, null, false, Blocks.GRASS_BLOCK, Blocks.BRICKS.defaultBlockState());
        b.give(Items.DIRT, 256);
        b.act(Action.EXECUTE);
        pit(b, 30, 30);
        b.act(Action.EXECUTE);
        var hill = b.queue().get(0);
        b.whenDone(() -> {
            b.same(b.top(30, 30), 6, "the pit went first");
            b.same(b.queue(), List.of(hill), "the hill waits");
            b.check(hill.aside && hill.missing == Items.BRICKS, "for its bricks: " + hill.status + " " + hill.missing);
            var task = told(b).get(0);
            b.check(task.aside() && task.lack() == Items.BRICKS && task.lacks() > 0, "and says so: " + task);
            b.give(Items.BRICKS, 1);
            t.startSequence().thenIdle(30).thenExecute(() -> {
                b.check(hill.aside, "one brick is not enough to begin again");
                b.give(Items.BRICKS, 128);
            }).thenWaitUntil(() -> b.check(b.queue().isEmpty(), "the hill is not done")).thenExecute(() -> {
                b.check(b.at(10, 11, 10).is(Blocks.BRICKS), "bricks on top: " + b.at(10, 11, 10));
                b.done();
            });
        });
    }

    /** Two in the same place are done in the order in which they were drawn, whatever is missing. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_same_place_keeps_the_order(GameTestHelper t) {
        var b = ready(t);
        b.give(Items.DIRT, 256);
        b.op(Page.SPROUT, b.abs(12, 8, 12), b.abs(12, 8, 12), Direction.UP, 3, 3);
        Grimoire.swap(b.player, null, false, Blocks.GRASS_BLOCK, Blocks.BRICKS.defaultBlockState());
        b.act(Action.EXECUTE);
        b.page(Page.PLAIN);
        b.op(Page.SPROUT, b.abs(12, 11, 12), b.abs(12, 11, 12), Direction.UP, 2, 1);
        b.check(b.draftSize() > b.queue().get(0).todo.map.size(), "drawn on top of a hill that is not there yet");
        b.act(Action.EXECUTE);
        pit(b, 30, 30);
        b.act(Action.EXECUTE);
        var all = List.copyOf(b.queue());
        Grimoire.task(b.player, With.UP, all.get(1).id);
        b.same(b.queue(), all, "what is on top does not go first");
        Grimoire.task(b.player, With.UP, all.get(2).id);
        b.same(b.queue(), List.of(all.get(0), all.get(2), all.get(1)), "the pit may");
        b.whenDone(() -> {
            b.same(b.top(30, 30), 6, "the pit is dug");
            b.same(b.queue(), List.of(all.get(0), all.get(1)), "the two wait");
            b.check(all.get(0).aside && all.get(1).kept && !all.get(1).begun(), "the second only for the first");
            b.give(Items.BRICKS, 128);
            t.startSequence().thenWaitUntil(() -> b.check(b.queue().isEmpty(), "not done")).thenExecute(() -> {
                b.same(b.top(12, 12), 13, "one on the other");
                b.done();
            });
        });
    }

    /** What is drawn over something still to be done starts from how it is going to be: the same as to wait for the end of it. */
    @GameTest(template = T, timeoutTicks = LONG * 2)
    public static void drawn_over_what_is_to_come(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        Bench.Height hills = (x, z) -> 9 + Bench.bump(x, z, 18, 18, 30, 6) - Bench.bump(x, z, 27, 27, 24, 4);
        b.land(hills);
        b.give(Items.DIRT, 640);
        Runnable plain = () -> b.op(Page.PLAIN, b.abs(20, 9, 20), b.abs(20, 9, 20), Direction.UP, 0, 12), wind = () -> {
            b.op(Page.SPROUT, b.abs(20, 9, 20), b.abs(20, 9, 20), Direction.UP, 4, 4);
            b.op(Page.WIND, b.abs(20, 11, 20), b.abs(20, 11, 20), Direction.UP, 0, 7);
        };
        plain.run();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            wind.run();
            var want = b.drawing();
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
                var one = b.snapshot();
                b.act(Action.UNDO);
                b.act(Action.UNDO);
                b.same(b.queue().size(), 1, "they are taken back one at a time");
                b.whenDone(() -> {
                    b.act(Action.UNDO);
                    b.whenDone(() -> {
                        plain.run();
                        b.act(Action.EXECUTE);
                        wind.run();
                        b.same(b.drawing(), want, "the same drawing, before anything was done");
                        b.act(Action.EXECUTE);
                        b.same(b.queue().size(), 2, "both to be done");
                        b.whenDone(() -> {
                            b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
                            b.same(b.snapshot(), one, "and the same land");
                            b.done();
                        });
                    });
                });
            });
        });
    }

    /** One step back takes out what was put in last, as a drawing; and forward, puts it in again. What is under another one stays. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void one_step_back_takes_it_out(GameTestHelper t) {
        var b = ready(t);
        pit(b, 8, 8);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 6, 6);
            Grimoire.swap(b.player, null, false, Blocks.GRASS_BLOCK, Blocks.BRICKS.defaultBlockState());
            b.act(Action.EXECUTE);
            b.op(Page.WELL, b.abs(8, 6, 8), b.abs(8, 6, 8), Direction.UP, 1, 1); // on the floor of the pit that is done
            var drawn = b.drawing();
            b.act(Action.EXECUTE);
            b.same(b.queue().size(), 2, "two to do");
            b.act(Action.UNDO);
            b.same(b.queue().size(), 1, "the last one is out");
            b.same(b.drawing(), drawn, "and is the drawing it was");
            b.check(b.halt() == null, "it had not begun");
            b.act(Action.REDO);
            b.same(b.queue().size(), 2, "and in again");
            var first = b.queue().get(0);
            b.act(Action.UNDO);
            b.act(Action.CLEAR);
            b.check(b.drawing().isEmpty(), "thrown away");
            works(b).stop(b.level.getServer(), first, false);
            b.act(Action.EXECUTE); // the hill again
            b.op(Page.WELL, b.abs(8, 6, 8), b.abs(8, 6, 8), Direction.UP, 1, 1);
            b.act(Action.EXECUTE);
            b.data.undo.removeIf(u -> u instanceof BookData.Queued); // straight to the pit that is done
            b.act(Action.UNDO);
            b.check(b.queue().stream().noneMatch(j -> j.undo), "the pit has another one drawn in it: it stays");
            b.done();
        });
    }

    /** Taking one out takes along what was drawn on it, as one drawing. The others stay where they are. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void what_is_on_top_comes_out_with_it(GameTestHelper t) {
        var b = ready(t);
        b.data.tools.setStackInSlot(0, ItemStack.EMPTY);
        b.data.tools.setStackInSlot(1, ItemStack.EMPTY);
        b.data.tools.setStackInSlot(2, ItemStack.EMPTY);
        pit(b, 30, 30);
        b.act(Action.EXECUTE);
        hill(b, 12, 12);
        b.act(Action.EXECUTE);
        pit(b, 30, 8);
        b.act(Action.EXECUTE);
        b.op(Page.SPROUT, b.abs(12, 11, 12), b.abs(12, 11, 12), Direction.UP, 2, 1);
        var over = b.drawing();
        b.act(Action.EXECUTE);
        var all = List.copyOf(b.queue());
        b.same(all.size(), 4, "four");
        Grimoire.task(b.player, With.OUT, all.get(1).id);
        b.same(b.queue(), List.of(all.get(0), all.get(2)), "the two pits are still to be done");
        var out = b.drawing();
        b.check(out.keySet().containsAll(over.keySet()) && out.size() > over.size(), "the hill and what is on it: " + out.size() + ", " + over.size());
        b.act(Action.EXECUTE);
        b.same(b.queue().size(), 3, "and in again, as one");
        b.done();
    }

    /** Another block for one that only waits: it is paid with that. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void blocks_of_one_that_waits_are_changed(GameTestHelper t) {
        var b = ready(t);
        b.give(Items.DIRT, 512);
        b.give(Items.OAK_PLANKS, 256);
        pit(b, 30, 30);
        b.act(Action.EXECUTE);
        hill(b, 12, 12);
        long grass = b.drawing().values().stream().filter(s -> s.is(Blocks.GRASS_BLOCK)).count();
        b.act(Action.EXECUTE);
        var waits = b.queue().get(1);
        Grimoire.swap(b.player, waits.id, false, Blocks.GRASS_BLOCK, Blocks.OAK_PLANKS.defaultBlockState());
        b.act(Action.UNDO);
        b.check(waits.todo.map.cells.values().stream().noneMatch(s -> s.is(Blocks.OAK_PLANKS)), "a step back");
        b.act(Action.REDO);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
            b.check(b.at(12, 11, 12).is(Blocks.OAK_PLANKS), "planks on top: " + b.at(12, 11, 12));
            b.same(256 - b.has(Items.OAK_PLANKS), (int) grass, "planks paid");
            b.done();
        });
    }

    /** Only so many, but the one that was just cancelled always goes back. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void there_is_an_end_to_it(GameTestHelper t) {
        var b = ready(t);
        b.data.tools.setStackInSlot(0, ItemStack.EMPTY);
        b.data.tools.setStackInSlot(1, ItemStack.EMPTY);
        b.data.tools.setStackInSlot(2, ItemStack.EMPTY);
        int most = Config.BOOK_QUEUE.get();
        for (int i = 0; i < most; i++) {
            b.op(Page.WELL, b.abs(4 + i % 4 * 9, 8, 6 + i / 4 * 12), b.abs(4 + i % 4 * 9, 8, 6 + i / 4 * 12), Direction.UP, 1, 1);
            b.act(Action.EXECUTE);
        }
        b.same(b.queue().size(), most, "full");
        b.act(Action.CANCEL);
        b.op(Page.WELL, b.abs(34, 8, 34), b.abs(34, 8, 34), Direction.UP, 1, 1);
        b.same(b.queue().size(), most - 1, "one less");
        b.act(Action.EXECUTE);
        b.act(Action.EXECUTE);
        b.check(b.queue().size() == most || b.halt() == null, "no more than that: " + b.queue().size());
        b.act(Action.CANCEL_ALL);
        b.check(b.queue().isEmpty(), "and none after all are cancelled");
        b.done();
    }

    private static void measure(Bench b, String what) {
        var works = works(b);
        long most = 0, began = System.nanoTime();
        int n = 400;
        for (int i = 0; i < n; i++) {
            long t = System.nanoTime();
            works.tick(b.level.getServer());
            Grimoire.tick(b.player);
            most = Math.max(most, System.nanoTime() - t);
        }
        long each = (System.nanoTime() - began) / n / 1000;
        int cells = b.queue().stream().mapToInt(j -> j.todo.map.size()).sum();
        runo.Runo.LOG.info("[queue] {}: {} us a tick, {} us at worst, with {} works of {} blocks", what, each, most / 1000, b.queue().size(), cells);
        b.check(each < 20_000, what + " takes too long: " + each + " us");
    }

    /** Eight great ones, each on top of the other, which is the worst there is. What it costs is in the log. */
    @GameTest(template = T, batch = "queue_cost", timeoutTicks = LONG)
    public static void many_blocks_cost_little(GameTestHelper t) {
        var b = ready(t);
        for (int i = 0, y = 8; i < 8; i++, y += 7) {
            b.op(Page.SPROUT, b.abs(20, y, 20), b.abs(20, y, 20), Direction.UP, 7, 15);
            b.check(b.draftSize() > 3000, "it is big: " + b.draftSize());
            if (i == 0) measure(b, "only a drawing");
            b.act(Action.EXECUTE);
            if (i == 0) measure(b, "one that waits");
        }
        b.same(b.queue().size(), 8, "eight");
        measure(b, "eight that wait");
        b.act(Action.SCREEN, 1);
        Grimoire.task(b.player, With.LOOK, BookData.ALL);
        measure(b, "eight that wait, with the list open");
        b.player.closeContainer();
        for (int i = 1; i < 36; i++) b.player.getInventory().setItem(i, new ItemStack(Items.DIRT, 64));
        b.act(Action.EXECUTE);
        measure(b, "eight, one of them under way");
        b.act(Action.CANCEL_ALL);
        b.done();
    }

    /** The server stops with some still to be done, one of them put aside: they are all there afterwards, in their order. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_queue_survives_a_restart(GameTestHelper t) {
        var b = ready(t);
        b.op(Page.SPROUT, b.abs(10, 8, 10), b.abs(10, 8, 10), Direction.UP, 3, 3);
        Grimoire.swap(b.player, null, false, Blocks.GRASS_BLOCK, Blocks.BRICKS.defaultBlockState());
        b.act(Action.EXECUTE);
        pit(b, 30, 30);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            pit(b, 30, 8);
            b.act(Action.EXECUTE);
            var saved = works(b).save(new net.minecraft.nbt.CompoundTag());
            var mine = saved.getList("jobs", 10).stream().map(x -> Job.load(b.level.holderLookup(Registries.BLOCK), (net.minecraft.nbt.CompoundTag) x)).filter(j -> j.owner.equals(b.player.getUUID())).toList();
            b.same(mine.stream().map(j -> j.id).toList(), b.queue().stream().map(j -> j.id).toList(), "the same ones, in order");
            var was = b.queue().stream().filter(j -> j.aside).findFirst().orElseThrow();
            var is = mine.stream().filter(j -> j.id.equals(was.id)).findFirst().orElseThrow();
            b.check(is.aside && is.missing == was.missing && is.todo.rune == Page.SPROUT.ordinal() && is.total == was.total, "it still knows what it lacks, and what it is");
            b.done();
        });
    }

    /** Whoever goes far, or to another world, finds the works where they were. Those that are near go on. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void it_waits_for_whoever_goes_away(GameTestHelper t) {
        var b = ready(t);
        pit(b, 12, 12);
        b.act(Action.EXECUTE);
        var there = b.queue().get(0);
        var home = b.player.position();
        var nether = b.level.getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        b.player.teleportTo(nether, home.x, 100, home.z, 0, 0);
        t.startSequence().thenIdle(60).thenExecute(() -> {
            b.same(b.queue(), List.of(there), "it is still to be done");
            b.check(!there.aside && there.status == Job.Status.AWAY, "it only waits: " + there.status);
            b.player.teleportTo(b.level, home.x, home.y, home.z, 0, 0);
        }).thenWaitUntil(() -> b.check(b.queue().isEmpty(), "not done")).thenExecute(() -> {
            b.same(b.top(12, 12), 6, "and is done afterwards");
            b.done();
        });
    }

    /** A drawing over what the book will do is not for the stone: both would work there at once. And nobody touches the works of somebody else. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void not_two_masters_in_one_place(GameTestHelper t) {
        var b = ready(t);
        b.data.tools.setStackInSlot(0, ItemStack.EMPTY);
        b.data.tools.setStackInSlot(1, ItemStack.EMPTY);
        b.data.tools.setStackInSlot(2, ItemStack.EMPTY);
        var m = WorkTests.monolith(b, 20, 9, 20);
        pit(b, 12, 12);
        b.act(Action.EXECUTE);
        b.op(Page.WELL, b.abs(13, 6, 13), b.abs(13, 6, 13), Direction.UP, 1, 1);
        b.check(b.draftSize() > b.queue().get(0).todo.map.size(), "drawn in the pit that is to come");
        Grimoire.deliver(b.player, m);
        b.same(works(b).waiting(b.level, m.getBlockPos()), 0, "the stone does not take it");
        var other = new UUID(1, 2);
        b.check(works(b).find(other, b.queue().get(0).id) == null, "it is not theirs");
        b.act(Action.CLEAR);
        pit(b, 30, 30);
        Grimoire.deliver(b.player, m);
        b.same(works(b).waiting(b.level, m.getBlockPos()), 1, "somewhere else it does");
        b.done();
    }
}
