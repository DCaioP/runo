package runo.playtest;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.Config;
import runo.block.MonolithBlockEntity;
import runo.book.BookData;
import runo.book.BookMenu;
import runo.book.Grimoire;
import runo.book.Works;
import runo.core.BlockMap;
import runo.core.Draft;
import runo.core.Job;
import runo.core.Power;
import runo.core.Rack;
import runo.core.Tempo;
import runo.core.Worker;
import runo.net.ToServer.Action;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/** How fast the work goes: tools, hourglasses, the places they share, and what was kept from before they shared them. */
@GameTestHolder("runo_pace")
@PrefixGameTestTemplate(false)
public final class PaceTests {
    private static final String T = "bench";
    private static final int LONG = 2400;

    private static ItemStack with(Item i, Object... levels) {
        var s = new ItemStack(i);
        for (int k = 0; k < levels.length; k += 2) s.enchant((Enchantment) levels[k], (Integer) levels[k + 1]);
        return s;
    }

    private static ItemStack glasses(int n) {
        return new ItemStack(ModRegistry.HOURGLASS.get(), n);
    }

    private static void only(Bench b, ItemStack... s) {
        for (int i = 0; i < Rack.SLOTS; i++) b.data.tools.setStackInSlot(i, i < s.length ? s[i] : ItemStack.EMPTY);
    }

    /** Everything in there is to be cut. */
    private static Draft hole(Bench b, int x0, int y0, int z0, int x1, int y1, int z1) {
        var d = new Draft(b.level.dimension());
        for (var p : BlockPos.betweenClosed(b.abs(x0, y0, z0), b.abs(x1, y1, z1))) d.map.put(p.asLong(), BlockMap.AIR, false);
        return d;
    }

    private static Job job(Bench b, Draft d, boolean undo) {
        return new Job(b.player.getUUID(), "runo", null, d, undo, Map.of());
    }

    /** So many blocks a second of each: cut with iron, and placed. */
    private static Tempo both(double a_second) {
        return new Tempo(a_second, a_second, Job.LIFT);
    }

    /** With the tools of the book, and a place without end for what comes out and what goes in. */
    private static Worker at(Bench b, Tempo tempo) {
        return new Worker(b.level, b.player, new runo.core.Stock() {
            @Override
            public long count(Item item) {
                return 1000;
            }

            @Override
            public void tell(java.util.function.ObjLongConsumer<Item> to) {}

            @Override
            public int take(Item item, int n) {
                return n;
            }

            @Override
            public int give(ItemStack stack, boolean simulate) {
                return 0;
            }
        }, Power.FREE, b.data.rack(), b.player.blockPosition(), tempo);
    }

    /** Ten seconds of digging with each tool, a hundred blocks a second with iron. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void how_much_each_tool_cuts_in_a_second(GameTestHelper t) {
        var b = new Bench(t);
        record Case(String name, ItemStack tool, Block block, double times) {}
        var netherite = with(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5);
        for (var c : List.of(
                new Case("hand", ItemStack.EMPTY, Blocks.DIRT, 0.8), new Case("wood", new ItemStack(Items.WOODEN_PICKAXE), Blocks.STONE, 0.8), new Case("stone", new ItemStack(Items.STONE_PICKAXE), Blocks.STONE, 0.8),
                new Case("iron", new ItemStack(Items.IRON_PICKAXE), Blocks.STONE, 1), new Case("diamond", new ItemStack(Items.DIAMOND_PICKAXE), Blocks.STONE, 8 / 6.0), new Case("netherite", new ItemStack(Items.NETHERITE_PICKAXE), Blocks.STONE, 1.5),
                new Case("iron and Efficiency III", with(Items.IRON_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 3), Blocks.STONE, 16 / 6.0), new Case("netherite and Efficiency V", netherite, Blocks.STONE, 35 / 6.0), new Case("the same on wood", netherite, Blocks.OAK_LOG, 0.8),
                new Case("netherite shovel on earth", new ItemStack(Items.NETHERITE_SHOVEL), Blocks.DIRT, 1.5),
                new Case("the most there is", with(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 10), Blocks.STONE, 8))) {
            for (int x = 2; x < 38; x++) for (int z = 2; z < 38; z++) for (int y = 2; y < 6; y++) b.set(x, y, z, c.block);
            c.tool.getOrCreateTag().putBoolean("Unbreakable", !c.tool.isEmpty()); // one of wood would be over before the ten seconds are
            only(b, c.tool);
            var draft = hole(b, 2, 2, 2, 37, 5, 37);
            int told = runo.core.Bill.of(b.level, draft, b.data.rack(), b.player).seconds(both(100), false);
            double takes = draft.map.size() / (c.times * 100);
            b.check(Math.abs(told - takes) < 1.6, c.name + ": the list says " + told + " s, and it takes " + takes);
            var job = job(b, draft, false);
            int ticks = Math.min(200, (int) (takes * 18)); // the best are over before the ten seconds are
            for (int i = 0; i < ticks; i++) job.tick(at(b, both(100)));
            double got = job.cut * 20.0 / ticks;
            runo.Runo.LOG.info("[pace] {}: {} blocks a second at 100", c.name, got);
            b.check(Math.abs(got - c.times * 100) < 2.5 * Math.max(1, c.times), c.name + ": " + got + " a second, want " + c.times * 100);
        }
        // What goes at a touch does not ask for a tool.
        only(b, netherite);
        for (int x = 2; x < 38; x++) for (int z = 2; z < 38; z++) {
            b.set(x, 1, z, Blocks.GRASS_BLOCK);
            for (int y = 3; y < 6; y++) b.set(x, y, z, Blocks.AIR);
            b.set(x, 2, z, Blocks.POPPY);
        }
        var job = job(b, hole(b, 2, 2, 2, 37, 2, 37), false);
        for (int i = 0; i < 200; i++) job.tick(at(b, both(100)));
        b.check(Math.abs(job.cut - 1000) < 25, "flowers: " + job.cut);
        b.done();
    }

    /** What is placed goes at the same pace with any tool, and what is taken back is never slower than it was. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void only_the_cutting_depends_on_the_tool(GameTestHelper t) {
        var b = new Bench(t);
        int[] placed = new int[2], painted = new int[2], undone = new int[3];
        var tools = List.of(ItemStack.EMPTY, with(Items.NETHERITE_SHOVEL, Enchantments.BLOCK_EFFICIENCY, 5));
        for (int n = 0; n < 2; n++) {
            only(b, tools.get(n));
            b.flat(4);
            var up = new Draft(b.level.dimension());
            for (var p : BlockPos.betweenClosed(b.abs(2, 5, 2), b.abs(37, 5, 37))) up.map.put(p.asLong(), Blocks.DIRT.defaultBlockState(), false);
            var job = job(b, up, false);
            for (int i = 0; i < 100; i++) job.tick(at(b, both(100)));
            placed[n] = up.map.size();
            b.flat(4);
            var other = new Draft(b.level.dimension());
            for (var p : BlockPos.betweenClosed(b.abs(2, 3, 2), b.abs(37, 3, 37))) other.map.put(p.asLong(), Blocks.CLAY.defaultBlockState(), false);
            job = job(b, other, false);
            for (int i = 0; i < 100; i++) job.tick(at(b, both(100)));
            painted[n] = other.map.size();
        }
        b.check(placed[0] < 36 * 36 - 480 && painted[0] < 36 * 36 - 480, "it does something: " + placed[0] + ", " + painted[0]);
        b.same(placed[0], placed[1], "left to place");
        b.same(painted[0], painted[1], "left to paint");
        for (int n = 0; n < 3; n++) { // iron is the pace it had before tools counted
            only(b, n == 0 ? ItemStack.EMPTY : n == 1 ? new ItemStack(Items.IRON_SHOVEL) : tools.get(1));
            b.flat(4);
            var job = job(b, hole(b, 2, 2, 2, 37, 4, 37), true);
            for (int i = 0; i < 100; i++) job.tick(at(b, both(100)));
            undone[n] = job.cut;
        }
        b.same(undone[0], undone[1], "taken back by hand");
        b.check(undone[2] > undone[1] * 2, "and faster with a better one: " + undone[2] + " against " + undone[1]);
        b.done();
    }

    /** Nobody loses with it: as fast as it was in 1.0.0 or faster, with any cover, any tool and as many hourglasses as fit beside it. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void nobody_is_slower_than_before(GameTestHelper t) {
        var b = new Bench(t);
        int[] was = {8, 24, 60, 100, 300};
        int[][] now = {{Config.CUTTING[0].get(), Config.PLACING[0].get()}, {Config.CUTTING[1].get(), Config.PLACING[1].get()}, {Config.CUTTING[2].get(), Config.PLACING[2].get()},
                {Config.MONOLITH_CUTTING.get(), Config.MONOLITH_PLACING.get()}, {Config.HEART_CUTTING.get(), Config.HEART_PLACING.get()}};
        var stone = Blocks.STONE.defaultBlockState();
        for (var item : List.of(Items.WOODEN_PICKAXE, Items.STONE_PICKAXE, Items.IRON_PICKAXE, Items.GOLDEN_PICKAXE, Items.DIAMOND_PICKAXE, Items.NETHERITE_PICKAXE)) for (int e = 0; e <= 10; e++) {
            var tool = e == 0 ? new ItemStack(item) : with(item, Enchantments.BLOCK_EFFICIENCY, e);
            double old = Math.max(0.6, Math.min(3, Math.sqrt((tool.getDestroySpeed(stone) + (e == 0 ? 0 : e * e + 1)) / 6))), bite = Rack.bite(tool, stone);
            for (int i = 0; i < was.length; i++) for (int n = 0; n <= (i < 3 ? 20 : 25); n++) { // a stone full of them breaks with the tools of the book
                var tempo = Tempo.of(now[i][0], now[i][1], n);
                double pace = was[i] * (1 + n * 0.25);
                b.check(tempo.cutting() * bite >= pace * old, "cutting with " + item + " " + e + " and " + n + ": " + tempo.cutting() * bite + ", and it was " + pace * old);
                b.check(tempo.placing() >= pace, "placing with " + n + ": " + tempo.placing() + ", and it was " + pace);
                b.check(tempo.back().cutting() * Math.max(1, bite) >= 2 * pace * Math.max(1, old), "taking back with " + item + " " + e + " and " + n);
            }
        }
        b.done();
    }

    /** A building that is moved is up in the air for less time with hourglasses, and whoever watches is told so. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void hourglasses_hurry_what_is_moved(GameTestHelper t) {
        var b = new Bench(t);
        int[] took = new int[2];
        for (int n = 0; n < 2; n++) {
            b.flat(4);
            b.set(10, 5, 10, Blocks.BRICKS);
            var d = new Draft(b.level.dimension());
            d.addMove(b.abs(20, 5, 20).asLong(), new Draft.Move(b.abs(10, 5, 10).asLong(), net.minecraft.world.level.block.Rotation.NONE, net.minecraft.world.level.block.Mirror.NONE));
            d.map.put(b.abs(20, 5, 20).asLong(), Blocks.BRICKS.defaultBlockState(), false);
            d.map.put(b.abs(10, 5, 10).asLong(), BlockMap.AIR, false);
            var job = job(b, d, false);
            var tempo = Tempo.of(450, 120, n * 10);
            while (!job.isDone() && took[n] < 200) {
                job.tick(at(b, tempo));
                took[n]++;
            }
            b.same(job.moved, 1, "it is moved");
            b.same(job.lift(), tempo.lift(), "as long as it was told");
            b.check(b.at(20, 5, 20).is(Blocks.BRICKS) && b.at(10, 5, 10).isAir(), "and is there");
        }
        b.check(took[1] * 1.8 < took[0], took[1] + " ticks, and " + took[0] + " without them");
        b.done();
    }

    /** The fastest for each block, with its Efficiency; but the lock wins, and what a Fortune or a Silk Touch would have done it still does. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_right_tool_for_each_block(GameTestHelper t) {
        var b = new Bench(t);
        ItemStack plain = new ItemStack(Items.NETHERITE_PICKAXE), quick = with(Items.DIAMOND_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5), lucky = with(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_FORTUNE, 3), silk = with(Items.NETHERITE_PICKAXE, Enchantments.SILK_TOUCH, 1);
        var stone = Blocks.STONE.defaultBlockState();
        only(b, plain, glasses(5), quick);
        b.same(b.data.rack().best(stone), 2, "Efficiency makes diamond faster than netherite");
        only(b, lucky, quick);
        b.same(b.data.rack().best(stone), 0, "Fortune keeps what was its own");
        only(b, silk, with(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5));
        b.same(b.data.rack().best(stone), 0, "and so does Silk Touch");
        only(b, with(Items.NETHERITE_PICKAXE, Enchantments.BLOCK_EFFICIENCY, 5), silk);
        b.same(b.data.rack().best(stone), 0, "between two alike the first one goes");
        only(b, plain, glasses(5), quick, new ItemStack(Items.IRON_SHOVEL));
        b.act(Action.LOCK, 0);
        b.same(b.data.rack().best(stone), 0, "the lock wins");
        b.act(Action.LOCK, 1);
        b.same(b.data.lock, -1, "hourglasses are not locked");
        b.act(Action.LOCK, 0);
        b.data.tools.setStackInSlot(0, ItemStack.EMPTY);
        b.same(b.data.locked(), -1, "a place that was emptied locks nothing");
        b.same(b.data.rack().best(stone), 2, "and the others go on");
        b.data.tools.setStackInSlot(0, plain);
        b.same(b.data.locked(), 0, "until a tool comes back");
        b.data.tools.setStackInSlot(0, glasses(2));
        b.same(b.data.lock, -1, "or hourglasses do");
        b.done();
    }

    private static double placing(Bench b) {
        return Grimoire.worker(b.player, false).tempo().placing();
    }

    private static void near(Bench b, double got, double want, String what) {
        b.check(Math.abs(got - want) < 0.01, what + ": " + got + ", want " + want);
    }

    private static int bag(Bench b) {
        int n = 0;
        for (var s : b.player.getInventory().items) if (Rack.isGlass(s)) n += s.getCount();
        return n;
    }

    /** The place of the hotbar there, among all of the menu. The bag comes before it. */
    private static int hotbar(int own, int i) {
        return own + 27 + i;
    }

    /** Shift and a click, which the game repeats for as long as something goes in. */
    private static void quick(Bench b, net.minecraft.world.inventory.AbstractContainerMenu menu, int place) {
        for (int k = 0; k < 20 && !menu.quickMoveStack(b.player, place).isEmpty(); k++) ;
    }

    /** Five in each place, and what the menu does with a click. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void five_in_each_place(GameTestHelper t) {
        var b = new Bench(t);
        var plain = Grimoire.worker(b.player, false).tempo();
        b.same(plain, new Tempo(Config.CUTTING[2].get(), Config.PLACING[2].get(), Job.LIFT), "without any");
        b.same(b.data.tools.insertItem(0, new ItemStack(Items.CLOCK), false).getCount(), 1, "a clock is not one");
        b.same(b.data.tools.insertItem(0, glasses(9), false).getCount(), 4, "room for five");
        b.same(b.data.tools.insertItem(0, new ItemStack(Items.IRON_PICKAXE), false).getCount(), 1, "or for a tool");
        near(b, placing(b), plain.placing() * 4.5, "each seventy in a hundred more");
        only(b);
        var menu = new BookMenu(1, b.player.getInventory(), b.data);
        var bag = b.player.getInventory();
        for (int i = 1; i <= 2; i++) {
            bag.setItem(i, glasses(16));
            quick(b, menu, hotbar(BookMenu.OWN, i));
        }
        b.same(b.data.rack().glasses(), 20, "four places full");
        b.same(bag(b), 12, "and the last one is kept for a tool");
        bag.setItem(3, new ItemStack(Items.IRON_PICKAXE));
        quick(b, menu, hotbar(BookMenu.OWN, 3));
        b.check(b.data.tools.getStackInSlot(4).is(Items.IRON_PICKAXE), "which goes there");
        only(b, new ItemStack(Items.NETHERITE_PICKAXE), new ItemStack(Items.NETHERITE_SHOVEL), glasses(2), new ItemStack(Items.NETHERITE_AXE));
        bag.setItem(1, glasses(16));
        bag.setItem(2, ItemStack.EMPTY);
        quick(b, menu, hotbar(BookMenu.OWN, 1));
        b.same(b.data.rack().glasses(), 10, "three tools leave room for ten");
        b.same(bag(b), 8, "and the others stay in the bag");
        near(b, placing(b), 960, "a second, with netherite");
        only(b, new ItemStack(Items.NETHERITE_PICKAXE), glasses(5), glasses(5), glasses(5), glasses(5));
        near(b, placing(b), 1800, "with one tool for all");
        b.same(Grimoire.worker(b.player, false).tempo().cutting(), plain.cutting(), "and none of them cuts");
        for (int i = 1; i < 9; i++) bag.setItem(i, ItemStack.EMPTY);
        quick(b, menu, BookData.PAGES + 1);
        b.same(bag(b), 5, "a click takes them out again");
        var back = BookData.load(b.level.holderLookup(Registries.BLOCK), b.data.save(), () -> {});
        b.same(back.rack().glasses(), 15, "kept on the disk");
        b.check(back.tools.getStackInSlot(0).is(Items.NETHERITE_PICKAXE), "with the tool");
        b.done();
    }

    /** What gives a power takes a whole place of the book, there is one of each, and it does nothing that a tool does. A stone has no use for it. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_gift_takes_a_whole_place(GameTestHelper t) {
        var b = new Bench(t);
        var feather = new ItemStack(PlaytestMod.FEATHER.get(), 9);
        var lens = new ItemStack(PlaytestMod.LENS.get());
        b.check(Rack.isGift(feather) && !Rack.isTool(feather) && Rack.isGift(lens) && !Rack.isTool(lens), "one that wears out is no tool");
        b.same(b.data.tools.insertItem(1, feather, false).getCount(), 8, "one in a place");
        b.same(b.data.tools.insertItem(3, feather, false).getCount(), 9, "and one in a book");
        b.same(b.data.tools.insertItem(1, glasses(3), false).getCount(), 3, "with nothing beside it");
        b.same(b.data.tools.insertItem(3, lens, false).getCount(), 0, "another kind has room");
        b.data.tools.setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
        b.same(b.data.rack().best(Blocks.STONE.defaultBlockState()), 0, "it breaks nothing");
        b.act(Action.LOCK, 3);
        b.same(b.data.lock, -1, "and has no lock");
        var menu = new BookMenu(1, b.player.getInventory(), b.data);
        var bag = b.player.getInventory();
        bag.setItem(1, glasses(16));
        quick(b, menu, hotbar(BookMenu.OWN, 1));
        b.same(b.data.rack().glasses(), 10, "two of them leave room for ten, with one tool");
        near(b, placing(b), 960, "blocks a second");
        var back = BookData.load(b.level.holderLookup(Registries.BLOCK), b.data.save(), () -> {});
        b.check(back.tools.getStackInSlot(1).is(PlaytestMod.FEATHER.get()) && back.tools.getStackInSlot(3).is(PlaytestMod.LENS.get()), "kept on the disk");
        only(b);
        bag.setItem(1, feather.copy());
        quick(b, menu, hotbar(BookMenu.OWN, 1));
        b.check(b.data.tools.getStackInSlot(0).is(feather.getItem()) && b.data.tools.getStackInSlot(0).getCount() == 1 && b.data.tools.getStackInSlot(1).isEmpty(), "a click puts one of them in");
        b.same(bag.getItem(1).getCount(), 8, "and leaves the others");
        bag.setItem(2, glasses(16));
        bag.setItem(3, glasses(16));
        for (int i = 2; i <= 3; i++) quick(b, menu, hotbar(BookMenu.OWN, i));
        b.same(b.data.rack().glasses(), 15, "with no tool one place is still kept");
        b.flat(4);
        var m = stone(b, 20, 5, 20);
        b.same(m.items.insertItem(0, lens, false).getCount(), 1, "a stone does not take it");
        b.done();
    }

    private static CompoundTag read(String s) {
        try {
            return TagParser.parseTag(s);
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    /** A book and a stone as they were written before hourglasses and tools shared their places: nothing is lost. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void what_was_kept_before_is_still_there(GameTestHelper t) {
        var b = new Bench(t);
        var blocks = b.level.holderLookup(Registries.BLOCK);
        var old = b.data.save();
        String pick = "{Slot:0,id:\"minecraft:netherite_pickaxe\",Count:1b,tag:{Damage:7,Enchantments:[{id:\"minecraft:efficiency\",lvl:5s}]}}", shovel = "{Slot:1,id:\"minecraft:diamond_shovel\",Count:1b}", axe = "{Slot:2,id:\"minecraft:iron_axe\",Count:1b}";
        old.put("tools", read("{Size:3,Items:[" + pick + "," + shovel + "," + axe + "]}"));
        old.put("glass", read("{Size:1,Items:[{Slot:0,id:\"runo:telurite_hourglass\",Count:4b}]}"));
        old.putInt("lock", 2);
        var d = BookData.load(blocks, old, () -> {});
        b.same(d.tools.getSlots(), Rack.SLOTS, "places");
        b.check(d.tools.getStackInSlot(0).is(Items.NETHERITE_PICKAXE) && d.tools.getStackInSlot(0).getDamageValue() == 7 && d.tools.getStackInSlot(1).is(Items.DIAMOND_SHOVEL) && d.tools.getStackInSlot(2).is(Items.IRON_AXE), "the tools are where they were");
        b.check(Rack.isGlass(d.tools.getStackInSlot(3)) && d.tools.getStackInSlot(3).getCount() == 4 && d.tools.getStackInSlot(4).isEmpty(), "the hourglasses are in the first free place");
        b.same(d.locked(), 2, "and the lock is on the axe");
        d = BookData.load(blocks, d.save(), () -> {});
        b.same(d.rack().glasses(), 4, "and it is only done once");
        old.put("tools", read("{Size:3,Items:[" + axe + "]}"));
        d = BookData.load(blocks, old, () -> {});
        b.check(Rack.isGlass(d.tools.getStackInSlot(0)) && d.tools.getStackInSlot(2).is(Items.IRON_AXE) && d.locked() == 2, "one that had a tool alone");
        old.remove("glass");
        b.same(BookData.load(blocks, old, () -> {}).rack().glasses(), 0, "and one from before there were any");

        b.flat(4);
        var m = stone(b, 20, 5, 20);
        var was = m.saveWithoutMetadata();
        String heart = "{Slot:3,id:\"runo:heart_of_the_mountain\",Count:1b}";
        was.put("items", read("{Size:5,Items:[" + pick + "," + axe + "," + heart + ",{Slot:4,id:\"runo:telurite_hourglass\",Count:4b}]}"));
        m.load(was);
        b.same(m.items.getSlots(), MonolithBlockEntity.SLOTS, "places in the stone");
        b.check(m.hasHeart(), "it keeps its heart");
        b.check(m.items.getStackInSlot(0).is(Items.NETHERITE_PICKAXE) && m.items.getStackInSlot(2).is(Items.IRON_AXE), "and its tools");
        b.same(m.items.getStackInSlot(1).getCount(), 4, "and its hourglasses");
        b.check(m.items.getStackInSlot(3).isEmpty() && m.items.getStackInSlot(4).isEmpty(), "and has nothing twice");
        near(b, m.tempo().placing(), Config.HEART_PLACING.get() * 3.8, "blocks a second");
        m.load(m.saveWithoutMetadata());
        b.check(m.hasHeart() && m.tempo().placing() > Config.HEART_PLACING.get() * 3.7, "and it is only done once");
        was.put("items", read("{Size:4,Items:[" + heart + "]}"));
        m.load(was);
        b.check(m.hasHeart() && m.tempo().placing() == Config.HEART_PLACING.get(), "and one from before there were hourglasses");
        b.done();
    }

    private static MonolithBlockEntity stone(Bench b, int x, int y, int z) {
        b.level.setBlock(b.abs(x, y, z), ModRegistry.MONOLITH.get().defaultBlockState(), 3);
        ModRegistry.MONOLITH.get().setPlacedBy(b.level, b.abs(x, y, z), ModRegistry.MONOLITH.get().defaultBlockState(), null, ItemStack.EMPTY);
        return (MonolithBlockEntity) b.level.getBlockEntity(b.abs(x, y, z));
    }

    /** The places of a stone: with hourglasses alone it uses the tools of the book. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_places_of_a_stone(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(4);
        var m = stone(b, 20, 5, 20);
        only(b, new ItemStack(Items.DIAMOND_PICKAXE));
        b.same(m.items.insertItem(0, glasses(9), false).getCount(), 4, "five in a place");
        b.same(m.items.insertItem(1, new ItemStack(ModRegistry.HEART.get()), false).getCount(), 1, "the heart is not a tool");
        b.same(m.items.insertItem(MonolithBlockEntity.HEART, glasses(1), false).getCount(), 1, "and hourglasses are no heart");
        near(b, m.tempo().placing(), Config.MONOLITH_PLACING.get() * 4.5, "blocks a second");
        var job = new Job(b.player.getUUID(), "runo", m.getBlockPos(), hole(b, 2, 2, 2, 5, 2, 5), false, Map.of());
        b.check(m.worker(b.level, job).rack().pick(Blocks.STONE.defaultBlockState()).is(Items.DIAMOND_PICKAXE), "the tools of the book");
        m.items.setStackInSlot(3, new ItemStack(Items.IRON_PICKAXE));
        b.check(m.worker(b.level, job).rack().pick(Blocks.STONE.defaultBlockState()).is(Items.IRON_PICKAXE), "its own");
        // On its screen, which keeps no place for a tool.
        for (int i = 0; i < Rack.SLOTS; i++) m.items.setStackInSlot(i, ItemStack.EMPTY);
        var menu = new runo.block.MonolithMenu(1, b.player.getInventory(), m);
        for (int i = 1; i <= 2; i++) {
            b.player.getInventory().setItem(i, glasses(16));
            quick(b, menu, hotbar(MonolithBlockEntity.SLOTS, i));
        }
        near(b, m.tempo().placing(), Config.MONOLITH_PLACING.get() * 18.5, "with twenty five");
        b.same(m.tempo().cutting(), (double) Config.MONOLITH_CUTTING.get(), "which cut nothing");
        b.same(bag(b), 7, "left in the bag");
        b.done();
    }

    /** An old file of settings still says how fast all of it was, and how much each hourglass was worth. It must not count for what they are now. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void old_settings_do_not_win(GameTestHelper t) {
        var b = new Bench(t);
        var c = CommentedConfig.inMemory();
        c.set("grimoire.hourglassBonus", 50);
        c.set("grimoire.hourglassSpeed", 25);
        c.set("grimoire.netherite.blocksPerSecond", 60);
        c.set("monolith.blocksPerSecond", 100);
        c.set("monolith.heartBlocksPerSecond", 300);
        c.set("grimoire.undoSteps", 7);
        Config.SERVER_SPEC.correct(c);
        b.same(c.<Integer>get("grimoire.hourglassHaste"), 70, "each");
        for (var old : List.of("grimoire.hourglassBonus", "grimoire.hourglassSpeed", "grimoire.netherite.blocksPerSecond", "monolith.blocksPerSecond", "monolith.heartBlocksPerSecond")) b.check(c.get(old) == null, old + " is gone");
        b.check(c.<Integer>get("grimoire.netherite.cutsPerSecond") == 450 && c.<Integer>get("grimoire.netherite.placesPerSecond") == 120, "the book has the two of them");
        b.check(c.<Integer>get("monolith.cutsPerSecond") == 750 && c.<Integer>get("monolith.heartPlacesPerSecond") == 600, "and so has the stone");
        b.same(c.<Integer>get("grimoire.undoSteps"), 7, "the others stay");
        b.same(c.<Boolean>get("grimoire.toolSpeed"), true, "tools count");
        b.done();
    }

    // ---- what it costs

    /** Milliseconds of each tick: what the works took, and the whole of it. */
    private static final class Watch {
        final List<Double> works = new ArrayList<>(), all = new ArrayList<>();
        private long from, began;
        private final Consumer<TickEvent.ServerTickEvent> first = e -> {
            if (e.phase == TickEvent.Phase.START) began = System.nanoTime();
            else from = System.nanoTime();
        }, last = e -> {
            if (e.phase != TickEvent.Phase.END || from == 0) return;
            works.add((System.nanoTime() - from) / 1e6);
            if (began != 0) all.add((System.nanoTime() - began) / 1e6);
        };

        Watch() {
            MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, TickEvent.ServerTickEvent.class, first);
            MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, TickEvent.ServerTickEvent.class, last);
        }

        String stop() {
            MinecraftForge.EVENT_BUS.unregister(first);
            MinecraftForge.EVENT_BUS.unregister(last);
            return said("the works", works) + "; " + said("the whole tick", all);
        }

        private static String said(String what, List<Double> all) {
            double[] v = all.stream().mapToDouble(Double::doubleValue).sorted().toArray();
            return String.format(java.util.Locale.ROOT, "%s %.2f ms, half under %.2f, 95%% under %.2f, at most %.2f", what, Arrays.stream(v).average().orElse(0), v[v.length / 2], v[(int) (v.length * 0.95)], v[v.length - 1]);
        }
    }

    /** Works at the greatest pace there is, one after the other: how long the server takes at each tick is told in the log, as [pace]. */
    @GameTest(template = T, timeoutTicks = 6000, batch = "cost")
    public static void what_a_fast_work_costs(GameTestHelper t) {
        var b = new Bench(t);
        var best = with(PlaytestMod.PAXEL.get(), Enchantments.BLOCK_EFFICIENCY, 10); // as good for everything as anything can be
        best.getOrCreateTag().putBoolean("Unbreakable", true);
        var works = Works.of(b.level.getServer());
        var steps = t.startSequence();
        record Case(String name, boolean stone, boolean undo, boolean level) {}
        for (int round = 0; round < 3; round++) for (var c : List.of(new Case("the book, a hole", false, false, false), new Case("the book, levelling", false, false, true), new Case("the book, a hole taken back", false, true, false),
                new Case("the stone with a heart, a hole", true, false, false), new Case("the stone with a heart, levelling", true, false, true))) {
            var job = new Job[1];
            var watch = new Watch[1];
            int[] blocks = new int[1], ticks = new int[1];
            int n = round;
            steps.thenExecute(() -> {
                Config.TICK_TIME.set(n < 2 ? 0 : 15); // first without a limit, to see what it is for
                b.land((x, z) -> c.level ? 10 + 6 * Math.sin(x * 0.5) * Math.cos(z * 0.5) : 16);
                b.player.getInventory().clearContent();
                b.player.getInventory().setItem(0, b.book);
                runo.book.BookItem.setEnergy(b.book, Integer.MAX_VALUE);
                only(b, best.copy(), glasses(5), glasses(5), glasses(5), glasses(5));
                BlockPos at = null;
                if (c.stone) {
                    var m = stone(b, 20, 20, 20);
                    at = m.getBlockPos();
                    m.setEnergy(Integer.MAX_VALUE);
                    m.items.setStackInSlot(MonolithBlockEntity.HEART, new ItemStack(ModRegistry.HEART.get()));
                    for (int i = 0; i < 5; i++) m.items.setStackInSlot(i, i == 0 ? best.copy() : glasses(5));
                    for (int up = 0; up < 3; up++) for (var d : Direction.Plane.HORIZONTAL) {
                        b.level.setBlock(at.above(up).relative(d), Blocks.CHEST.defaultBlockState(), 2);
                        if (c.level && up == 0 && b.level.getBlockEntity(at.above(up).relative(d)) instanceof ChestBlockEntity chest) for (int i = 0; i < 27; i++) chest.setItem(i, new ItemStack(Items.DIRT, 64));
                    }
                } else if (c.level) b.give(Items.DIRT, 1024);
                Draft d;
                if (c.level) {
                    d = new Draft(b.level.dimension());
                    for (int x = 2; x < 38; x++) for (int z = 2; z < 38; z++) for (int y = 4; y < 18; y++) {
                        var there = b.at(x, y, z);
                        if (y > 10 ? !there.isAir() : there.isAir()) d.map.put(b.abs(x, y, z).asLong(), y > 10 ? BlockMap.AIR : Blocks.DIRT.defaultBlockState(), false);
                    }
                } else d = hole(b, 2, 4, 2, c.stone ? 37 : 14, 16, 14 + (c.stone ? 23 : 0));
                blocks[0] = d.map.size();
                works.start(job[0] = new Job(b.player.getUUID(), "runo", at, d, c.undo, Map.of()));
                watch[0] = new Watch();
            }).thenWaitUntil(() -> {
                ticks[0]++;
                if (c.stone ? works.byMonolith(b.level, b.abs(20, 20, 20)) != null : works.byBook(b.player.getUUID()) != null) throw new net.minecraft.gametest.framework.GameTestAssertException("still at it: " + job[0].status + " " + job[0].missing);
            }).thenExecute(() -> {
                runo.Runo.LOG.info("[pace] {} {}: {} of {} blocks in {} ticks, {} a second; {}", c.name, n < 2 ? "without a limit" : "with one", job[0].cut + job[0].placed, blocks[0], ticks[0], Math.round((job[0].cut + job[0].placed) * 20.0 / ticks[0]), watch[0].stop());
                if (c.stone) for (int up = 0; up < 3; up++) for (var d : Direction.Plane.HORIZONTAL) {
                    if (b.level.getBlockEntity(b.abs(20, 20 + up, 20).relative(d)) instanceof ChestBlockEntity chest) chest.clearContent();
                    b.level.setBlock(b.abs(20, 20 + up, 20).relative(d), Blocks.AIR.defaultBlockState(), 2);
                }
                if (c.stone) for (int i = 0; i < 3; i++) b.set(20, 20 + i, 20, Blocks.AIR);
            }).thenIdle(20);
        }
        var idle = new Watch[1];
        steps.thenExecute(() -> idle[0] = new Watch()).thenIdle(100).thenExecute(() -> runo.Runo.LOG.info("[pace] nothing at all: {}", idle[0].stop())).thenExecute(b::done);
    }

    /** What the clock says of real works, with the bag and two chests: a netherite book, and some three thousand blocks that are cut, placed, painted, or half and half. It is told in the log, as [pace], and no work may take much longer than it was said to. */
    @GameTest(template = T, timeoutTicks = 12000, batch = "clock")
    public static void how_many_come_out_in_a_second(GameTestHelper t) {
        var b = new Bench(t);
        var works = Works.of(b.level.getServer());
        var steps = t.startSequence();
        record Kit(String name, Item[] tools, int efficiency, int glasses) {}
        Item[] iron = {Items.IRON_PICKAXE, Items.IRON_SHOVEL}, netherite = {Items.NETHERITE_PICKAXE, Items.NETHERITE_SHOVEL}, one = {PlaytestMod.PAXEL.get()};
        for (var kit : List.of(new Kit("iron", iron, 0, 0), new Kit("iron and 10", iron, 0, 10), new Kit("netherite and 10", netherite, 0, 10), new Kit("netherite, Efficiency V and 10", netherite, 5, 10), new Kit("one tool for all, Efficiency V and 20", one, 5, 20)))
            for (var what : List.of("cut", "placed", "painted", "half and half")) {
                var job = new Job[1];
                int[] blocks = new int[1], ticks = new int[1];
                steps.thenExecute(() -> {
                    b.flat(8);
                    b.player.getInventory().clearContent();
                    b.player.getInventory().setItem(0, b.book);
                    runo.book.BookItem.setEnergy(b.book, Integer.MAX_VALUE);
                    only(b);
                    int at = 0;
                    for (var i : kit.tools) {
                        var s = kit.efficiency == 0 ? new ItemStack(i) : with(i, Enchantments.BLOCK_EFFICIENCY, kit.efficiency);
                        s.getOrCreateTag().putBoolean("Unbreakable", true);
                        b.data.tools.setStackInSlot(at++, s);
                    }
                    for (int n = kit.glasses; n > 0; n -= 5) b.data.tools.setStackInSlot(at++, glasses(5));
                    var c = b.abs(1, 9, 1);
                    for (int i = 0; i < 2; i++) {
                        b.level.setBlock(c.east(i), Blocks.AIR.defaultBlockState(), 2);
                        b.level.setBlock(c.east(i), Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.TYPE, i == 0 ? net.minecraft.world.level.block.state.properties.ChestType.LEFT : net.minecraft.world.level.block.state.properties.ChestType.RIGHT), 2);
                        if (!what.equals("cut") && b.level.getBlockEntity(c.east(i)) instanceof ChestBlockEntity chest) for (int k = 0; k < (what.equals("placed") ? 27 : what.equals("painted") ? 24 : 0); k++) chest.setItem(k, new ItemStack(what.equals("painted") ? Items.COBBLESTONE : Items.DIRT, 64));
                    }
                    b.data.link = net.minecraft.core.GlobalPos.of(b.level.dimension(), c);
                    var d = new Draft(b.level.dimension());
                    for (int x = 4; x < 36; x++) for (int z = 4; z < 36; z++) for (int k = 0; k < 3; k++) {
                        boolean up = what.equals("placed") || what.equals("half and half") && x >= 20;
                        d.map.put(b.abs(x, up ? 9 + k : 8 - k, z).asLong(), up ? Blocks.DIRT.defaultBlockState() : what.equals("painted") ? Blocks.COBBLESTONE.defaultBlockState() : BlockMap.AIR, false);
                    }
                    blocks[0] = d.map.size();
                    works.start(job[0] = job(b, d, false));
                    ticks[0] = b.level.getServer().getTickCount();
                }).thenWaitUntil(() -> {
                    if (works.byBook(b.player.getUUID()) != null) throw new net.minecraft.gametest.framework.GameTestAssertException("still at it: " + job[0].status + " " + job[0].missing);
                }).thenExecute(() -> {
                    int took = b.level.getServer().getTickCount() - ticks[0];
                    b.same(job[0].todo.map.size(), 0, kit.name + ", " + what + ": left to do");
                    double flown = what.equals("cut") ? 0 : Job.FLIGHT; // the last ones are paid for, and on their way
                    runo.Runo.LOG.info(String.format(java.util.Locale.ROOT, "[pace] real, %s, %s: %d blocks in %d ticks, %.0f a second, and %.0f without the flight of the last", kit.name, what, blocks[0], took, blocks[0] * 20.0 / took, blocks[0] * 20.0 / Math.max(1, took - flown)));
                }).thenIdle(5);
            }
        steps.thenExecute(b::done);
    }

    /** A stone with a shovel in it, on land that nobody is near, wide enough for that much to be done around it. */
    private static MonolithBlockEntity remote(Bench b, BlockPos o, int wide) {
        for (int x = -16; x < wide + 16; x += 16) for (int z = -16; z < wide + 16; z += 16) b.level.getChunk(o.offset(x, 0, z));
        for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) b.level.setBlock(o.offset(x, 0, z), Blocks.GLASS.defaultBlockState(), 2); // it leaves nothing, so no chest has to take it
        var c = o.offset(-8, 0, -8);
        b.level.setBlock(c, ModRegistry.MONOLITH.get().defaultBlockState(), 3);
        ModRegistry.MONOLITH.get().setPlacedBy(b.level, c, ModRegistry.MONOLITH.get().defaultBlockState(), null, ItemStack.EMPTY);
        var m = (MonolithBlockEntity) b.level.getBlockEntity(c);
        m.setEnergy(Integer.MAX_VALUE);
        var shovel = new ItemStack(Items.IRON_SHOVEL);
        shovel.getOrCreateTag().putBoolean("Unbreakable", true);
        m.items.setStackInSlot(0, shovel);
        return m;
    }

    /** Nobody is near the stone: it keeps loaded what it works on, and must not stand still each time it comes to the next bit of land. */
    @GameTest(template = T, timeoutTicks = 6000, batch = "far")
    public static void a_stone_far_from_everybody_does_not_dawdle(GameTestHelper t) {
        var b = new Bench(t);
        var works = Works.of(b.level.getServer());
        var o = b.abs(0, 0, 0).offset(1600, 0, 0);
        int wide = 128;
        var m = remote(b, o, wide);
        double pace = m.tempo().cutting() * Rack.bite(new ItemStack(Items.IRON_SHOVEL), Blocks.GLASS.defaultBlockState());
        var d = new Draft(b.level.dimension());
        for (int x = 0; x < wide; x++) for (int z = 0; z < wide; z++) d.map.put(o.offset(x, 0, z).asLong(), BlockMap.AIR, false);
        var job = new Job(b.player.getUUID(), "runo", m.getBlockPos(), d, false, Map.of());
        int[] began = new int[1];
        t.startSequence().thenIdle(400).thenExecute(() -> { // until all of it was forgotten
            b.check(!b.level.isLoaded(o.offset(wide / 2, 0, wide / 2)), "the land is still there");
            works.start(job);
            began[0] = b.level.getServer().getTickCount();
        }).thenWaitUntil(() -> {
            if (!job.isDone()) throw new net.minecraft.gametest.framework.GameTestAssertException("still at it: " + job.status + ", " + job.remaining() + " left");
        }).thenExecute(() -> {
            int took = b.level.getServer().getTickCount() - began[0];
            runo.Runo.LOG.info("[pace] a stone far from everybody: {} blocks in {} ticks, {} a second of {}", job.cut, took, job.cut * 20 / took, pace);
            b.same(job.cut, wide * wide, "all of it is dug");
            b.check(took < wide * wide * 20 / pace * 1.15, took + " ticks for what takes " + Math.round(wide * wide * 20 / pace));
        }).thenIdle(100).thenExecute(() -> b.check(!b.level.isLoaded(o.offset(wide / 2, 0, wide / 2)), "it lets the land go when it is done")).thenExecute(b::done);
    }

    /** What goes from one end of that land to the other needs both of them at once. */
    @GameTest(template = T, timeoutTicks = 2000, batch = "farther")
    public static void a_stone_far_from_everybody_moves_things_far(GameTestHelper t) {
        var b = new Bench(t);
        var o = b.abs(0, 0, 0).offset(0, 0, 1600);
        int wide = 128;
        var m = remote(b, o, wide);
        BlockPos from = o.offset(2, 1, wide - 3), to = o.offset(wide - 3, 1, 2); // and neither is beside the stone
        b.level.setBlock(from, Blocks.BRICKS.defaultBlockState(), 2);
        var d = new Draft(b.level.dimension());
        d.addMove(to.asLong(), new Draft.Move(from.asLong(), net.minecraft.world.level.block.Rotation.NONE, net.minecraft.world.level.block.Mirror.NONE));
        d.map.put(to.asLong(), Blocks.BRICKS.defaultBlockState(), false);
        d.map.put(from.asLong(), BlockMap.AIR, false);
        var job = new Job(b.player.getUUID(), "runo", m.getBlockPos(), d, false, Map.of());
        t.startSequence().thenIdle(400).thenExecute(() -> {
            b.check(!b.level.isLoaded(to) && !b.level.isLoaded(from), "the land is still there");
            Works.of(b.level.getServer()).start(job);
        }).thenIdle(200).thenExecute(() -> {
            b.check(job.isDone(), "it never went: " + job.status);
            b.check(b.level.getBlockState(to).is(Blocks.BRICKS) && b.level.getBlockState(from).isAir(), "it is there");
        }).thenExecute(b::done);
    }

    /** However little time there is, each work goes on: one block in each tick at the least, and what one does not use is for the others. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_late_server_slows_the_work_and_does_not_stop_it(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(6);
        only(b, new ItemStack(Items.NETHERITE_SHOVEL));
        var job = job(b, hole(b, 2, 4, 2, 11, 6, 11), false);
        for (int i = 0; i < 20; i++) job.tick(at(b, both(1000)), System.nanoTime() - 1);
        b.same(job.cut, 20, "one in each tick");
        for (int i = 0; i < 100 && !job.isDone(); i++) job.tick(at(b, both(1000)), System.nanoTime() + 50_000_000);
        b.same(job.cut, 300, "and all of it once there is time");
        b.done();
    }
}
