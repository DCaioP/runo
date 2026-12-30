package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraft.world.level.BlockGetter;
import java.util.List;
import runo.Config;
import runo.book.*;
import runo.core.*;
import runo.net.ToServer.Action;
import runo.net.ToServer.Use;
import runo.registry.ModRegistry;

import java.util.function.Consumer;

/** The rules of the mod, checked on a real server. */
@GameTestHolder("runo")
@PrefixGameTestTemplate(false)
public final class WorkTests {
    private static final String T = "bench";
    private static final int LONG = 2400;

    /** Law one: earth only changes place. Law two: the price is exact. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void levelling_conserves_earth(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 9 + Bench.bump(x, z, 14, 14, 20, 7) - Bench.bump(x, z, 27, 27, 24, 5));
        b.give(Items.DIRT, 640);
        int before = b.matter(), energy = b.energy();
        b.op(Page.PLAIN, b.abs(20, 9, 20), b.abs(20, 9, 20), Direction.UP, 0, 15);
        var bill = Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player);
        b.check(bill.cuts > 100 && bill.fills > 60, "the hill and the hole are in the draft: " + bill.cuts + ", " + bill.fills);
        b.check(bill.blocked == 0, "nothing is blocked");
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            for (int x = 8; x < 33; x++) for (int z = 8; z < 33; z++) if ((x - 20) * (x - 20) + (z - 20) * (z - 20) < 200) b.same(b.top(x, z), 9, "height at " + x + "," + z);
            b.same(b.matter(), before, "earth in the world");
            b.same(b.litter(), 0, "blocks on the floor");
            b.same((long) energy - b.energy(), bill.energy, "energy spent");
            b.check(b.at(20, 9, 20).is(Blocks.GRASS_BLOCK), "grass stays on top");
            b.check(b.draftSize() == 0, "draft left: " + b.leftovers());
            b.done();
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void undo_brings_everything_back(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 9 + Bench.bump(x, z, 18, 18, 30, 8) - Bench.bump(x, z, 27, 27, 24, 4));
        b.give(Items.DIRT, 512);
        var world = b.snapshot();
        int dirt = b.has(Items.DIRT);
        b.op(Page.PLAIN, b.abs(20, 9, 20), b.abs(20, 9, 20), Direction.UP, 0, 12);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            int energy = b.energy();
            b.act(Action.UNDO);
            b.whenDone(() -> {
                var now = b.snapshot();
                for (var e : world.entrySet()) if (now.get(e.getKey()) != e.getValue()) runo.Runo.LOG.info("undo differs {} {} -> {}", e.getKey(), e.getValue(), now.get(e.getKey()));
                for (var e : world.entrySet()) b.same(now.get(e.getKey()), e.getValue(), "block at " + e.getKey());
                b.same(now.size(), world.size(), "blocks in the world");
                b.same(b.has(Items.DIRT), dirt, "dirt in the bag");
                b.same(b.has(Items.COBBLESTONE), 0, "cobblestone in the bag");
                b.same(b.energy(), energy, "undoing is free, but gives no energy back");
                b.done();
            });
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void no_credit_for_blocks(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.give(Items.DIRT, 40);
        int before = b.matter();
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 3, 4);
        int asked = b.draftSize();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.has(Items.DIRT), 0, "all the dirt was used");
            b.same(b.matter(), before, "earth in the world");
            b.same(b.draftSize(), asked - 40, "the rest is a draft again");
            b.give(Items.DIRT, 640);
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                b.same(b.top(20, 20), 11, "finished after getting more");
                b.same(b.draftSize(), 0, "draft left");
                b.done();
            });
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void no_credit_for_energy(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        BookItem.setEnergy(b.book, 1_050);
        b.op(Page.WELL, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 2, 3);
        int asked = b.draftSize();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.energy(), 50, "energy left");
            b.check(b.draftSize() > 0 && b.draftSize() <= asked - 10, "ten blocks were cut and the rest was kept: " + b.draftSize() + " of " + asked);
            b.done();
        });
    }

    /** Law three. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void what_has_an_owner_stays(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(10);
        b.set(20, 9, 20, Blocks.CHEST);
        ((ChestBlockEntity) b.level.getBlockEntity(b.abs(20, 9, 20))).setItem(0, new ItemStack(Items.DIAMOND, 7));
        b.set(21, 9, 20, Blocks.BEDROCK);
        b.set(22, 9, 20, Blocks.BUDDING_AMETHYST);
        var claimed = b.abs(18, 9, 20);
        Consumer<BlockEvent.BreakEvent> claim = e -> {
            if (e.getPos().equals(claimed)) e.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(claim);
        b.op(Page.WELL, b.abs(20, 10, 20), b.abs(20, 10, 20), Direction.UP, 4, 4);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            MinecraftForge.EVENT_BUS.unregister(claim);
            b.check(b.at(20, 9, 20).is(Blocks.CHEST), "chest stays");
            b.same(((ChestBlockEntity) b.level.getBlockEntity(b.abs(20, 9, 20))).getItem(0).getCount(), 7, "with what it has");
            b.check(b.at(21, 9, 20).is(Blocks.BEDROCK), "bedrock stays");
            b.check(b.at(22, 9, 20).is(Blocks.BUDDING_AMETHYST), "geode heart stays");
            b.check(!b.level.getBlockState(claimed).isAir(), "a claimed block stays");
            b.check(b.at(19, 9, 19).isAir(), "the rest goes");
            b.done();
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void tools_do_the_breaking(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 3);
        for (int x = 18; x < 23; x++) for (int z = 18; z < 23; z++) b.set(x, 4, z, Blocks.IRON_ORE);
        b.set(20, 4, 20, Blocks.DIAMOND_ORE);
        b.tools(new ItemStack(Items.WOODEN_PICKAXE));
        b.op(Page.WELL, b.abs(19, 4, 19), b.abs(19, 4, 19), Direction.UP, 1, 6);
        b.select(18, 4, 18, 22, 4, 22);
        b.act(Action.CLEAR);
        b.op(Page.WELL, b.abs(19, 4, 19), b.abs(19, 4, 19), Direction.UP, 1, 6);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(b.at(19, 4, 19).is(Blocks.IRON_ORE), "wood cannot take iron ore");
            b.same(b.draftSize(), 25, "all of it waits in the draft");
            var worn = new ItemStack(Items.IRON_PICKAXE);
            worn.setDamageValue(worn.getMaxDamage() - 11);
            b.tools(worn);
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                b.same(b.has(Items.RAW_IRON) + b.has(Items.DIAMOND), 10, "ten uses, ten blocks");
                b.same(b.data.tools.getStackInSlot(0).getDamageValue(), worn.getMaxDamage() - 1, "the pickaxe survives");
                b.done();
            });
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void full_bag_stops_the_work(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(10);
        for (int i = 1; i < 36; i++) b.player.getInventory().setItem(i, new ItemStack(Items.STICK, 64));
        b.player.getInventory().setItem(5, new ItemStack(Items.DIRT, 60));
        b.op(Page.WELL, b.abs(20, 10, 20), b.abs(20, 10, 20), Direction.UP, 2, 3);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.has(Items.DIRT), 64, "the stack was filled");
            b.same(b.litter(), 0, "nothing on the floor");
            b.check(b.draftSize() > 0, "the rest waits");
            b.done();
        });
    }

    // ---- buildings

    private static void house(Bench b, int x, int y, int z) {
        for (int i = 0; i < 5; i++) for (int k = 0; k < 5; k++) {
            b.set(x + i, y, z + k, Blocks.OAK_PLANKS);
            boolean wall = i == 0 || k == 0 || i == 4 || k == 4;
            for (int h = 1; h < 4; h++) if (wall) b.set(x + i, y + h, z + k, Blocks.COBBLESTONE);
            b.set(x + i, y + 4, z + k, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, i == 2 ? SlabType.DOUBLE : SlabType.BOTTOM));
        }
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        b.set(x + 2, y + 1, z, door);
        b.set(x + 2, y + 2, z, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        b.set(x + 1, y + 2, z + 1, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.SOUTH));
        b.set(x + 1, y + 3, z + 4, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void copy_costs_its_blocks(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(6);
        house(b, 6, 7, 6);
        b.give(Items.OAK_PLANKS, 30);
        b.give(Items.COBBLESTONE, 60);
        b.give(Items.SPRUCE_SLAB, 40);
        b.give(Items.OAK_DOOR, 2);
        b.give(Items.TORCH, 2);
        b.give(Items.OAK_STAIRS, 2);
        b.select(6, 7, 6, 10, 11, 10);
        b.page(Page.PLATE);
        Grimoire.point(b.player, Use.COPY, b.abs(6, 7, 6), Direction.UP, 0);
        b.check(b.data.plan != null, "remembered");
        Grimoire.point(b.player, Use.PASTE, b.abs(25, 7, 25), Direction.UP, 1);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            int wrong = 0;
            for (int x = 0; x < 5; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 5; z++) {
                var from = b.at(6 + x, 7 + y, 6 + z).rotate(Rotation.CLOCKWISE_90);
                var to = b.at(25 - (z - 2), 7 + y, 25 + (x - 2));
                if (from != to) {
                    wrong++;
                    runo.Runo.LOG.info("copy differs at {} {} {}: {} -> {}", x, y, z, from, to);
                }
            }
            b.same(wrong, 0, "blocks that differ from the original");
            b.same(b.has(Items.OAK_PLANKS), 5, "planks left");
            b.same(b.has(Items.SPRUCE_SLAB), 40 - 30, "slabs left: a double one costs two");
            b.same(b.has(Items.OAK_DOOR), 1, "one door for both halves");
            b.same(b.has(Items.TORCH), 1, "torches left");
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    /** A door comes with its upper half. What stood there is broken like the rest, and not wiped out; and the bill says one door, as the book does at the end. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_door_in_a_wall_loses_no_block(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(6);
        var door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.NORTH);
        b.set(6, 7, 6, door);
        b.set(6, 8, 6, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        for (int x = 18; x <= 32; x++) for (int y = 7; y <= 10; y++) b.set(x, y, 25, Blocks.COBBLESTONE);
        b.set(28, 7, 25, Blocks.AIR); // one with a wall only over its head, and one with nothing in the way
        b.set(32, 7, 25, Blocks.AIR);
        b.set(32, 8, 25, Blocks.AIR);
        b.give(Items.OAK_DOOR, 3);
        b.select(6, 7, 6, 6, 8, 6);
        b.page(Page.PLATE);
        Grimoire.point(b.player, Use.COPY, b.abs(6, 7, 6), Direction.UP, 0);
        for (int x : new int[]{20, 28, 32}) Grimoire.point(b.player, Use.PASTE, b.abs(x, 7, 25), Direction.UP, 0);
        var bill = Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player);
        b.same(bill.fills, 3, "doors in the bill");
        b.same(bill.cuts, 3, "blocks to be broken, in the bill");
        b.same(bill.yield.getInt(Items.COBBLESTONE), 3, "what comes out of it, in the bill");
        int had = runo.book.BookItem.energy(b.book);
        b.act(Action.EXECUTE);
        var job = b.queue().get(0);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (int x : new int[]{20, 28, 32}) b.check(b.at(x, 7, 25).is(Blocks.OAK_DOOR) && b.at(x, 8, 25).is(Blocks.OAK_DOOR), "a whole door at " + x);
            b.same(b.has(Items.COBBLESTONE), 3, "nothing is lost");
            b.same(b.has(Items.OAK_DOOR), 0, "doors left");
            b.same(job.placed, bill.fills, "as many are said to have come");
            b.same(job.cut + job.traded, bill.cuts, "and to have gone");
            b.same((long) had - runo.book.BookItem.energy(b.book), (long) bill.energy, "and for as much energy");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.check(b.at(20, 7, 25).is(Blocks.COBBLESTONE) && b.at(20, 8, 25).is(Blocks.COBBLESTONE) && b.at(28, 8, 25).is(Blocks.COBBLESTONE), "the wall is back");
                b.check(b.at(28, 7, 25).isAir() && b.at(32, 7, 25).isAir() && b.at(32, 8, 25).isAir(), "and the holes that were in it");
                b.same(b.has(Items.COBBLESTONE), 0, "the wall took its stones back");
                b.same(b.has(Items.OAK_DOOR) + b.litter(), 3, "the doors are back");
                b.same(b.litter(), 0, "and none on the floor");
                b.done();
            });
        });
    }

    /** Side by side, apart, in rows, on the land there is or all level; and paid for one by one. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_plate_that_is_dragged_lays_a_row(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(6);
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) b.set(x, 7, z, Blocks.STONE_BRICKS);
        b.set(3, 8, 3, Blocks.GLOWSTONE);
        b.select(2, 7, 2, 4, 8, 4);
        b.page(Page.PLATE);
        Grimoire.point(b.player, Use.COPY, b.abs(3, 7, 3), Direction.UP, 0);
        b.same(b.data.plan.blocks.size(), 10, "remembered");
        var from = b.abs(8, 7, 10);
        Grimoire.lay(b.player, new Row(from, b.abs(15, 7, 11), Direction.UP, 0, false, 0, false));
        b.same(b.draftSize(), 30, "three, side by side");
        b.same(b.drawing().get(b.abs(14, 8, 10).asLong()), Blocks.GLOWSTONE.defaultBlockState(), "the third is where it should be");
        b.act(Action.UNDO);
        b.same(b.draftSize(), 0, "and one step");
        Grimoire.lay(b.player, new Row(from, b.abs(15, 7, 11), Direction.UP, 0, false, -1, false));
        b.same(b.draftSize(), 5 * 10 - 4 * 3, "with a shared wall there are five, and four walls less");
        b.act(Action.UNDO);
        for (int x = 11; x <= 13; x++) for (int z = 9; z <= 19; z++) b.set(x, 7, z, Blocks.DIRT); // a step in the land
        Grimoire.lay(b.player, new Row(from, b.abs(16, 7, 18), Direction.UP, 0, false, 1, false));
        b.same(b.draftSize(), 9 * 10, "three rows of three");
        b.same(b.drawing().get(b.abs(12, 9, 14).asLong()), Blocks.GLOWSTONE.defaultBlockState(), "the one on the step is higher");
        b.same(b.drawing().get(b.abs(16, 8, 14).asLong()), Blocks.GLOWSTONE.defaultBlockState(), "and the next is not");
        b.act(Action.UNDO);
        Grimoire.lay(b.player, new Row(from, b.abs(16, 7, 10), Direction.UP, 0, false, 1, true));
        b.same(b.drawing().get(b.abs(12, 8, 10).asLong()), Blocks.GLOWSTONE.defaultBlockState(), "all level");
        b.act(Action.UNDO);
        int side = runo.Config.SIDE[2].get();
        int[] n = new Row(from, from.offset(5000, 0, 5000), Direction.UP, 0, false, 0, false).count(b.data.plan.size, 10, side, 1000);
        b.check(n[0] * n[1] * 10 <= 1000 && n[0] * 3 <= side, "never more than the book holds: " + n[0] + " by " + n[1]);
        Grimoire.lay(b.player, new Row(from, b.abs(16, 7, 10), Direction.UP, 0, false, 1, false));
        b.give(Items.STONE_BRICKS, 30);
        b.give(Items.GLOWSTONE, 5);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.at(16, 8, 10), Blocks.GLOWSTONE.defaultBlockState(), "made");
            b.same(b.has(Items.STONE_BRICKS), 3, "bricks left");
            b.same(b.has(Items.GLOWSTONE), 2, "lamps left");
            b.done();
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_plate_sows_a_wood(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(6);
        for (int y = 7; y <= 9; y++) b.set(3, y, 3, Blocks.OAK_LOG); // a small tree of one's own
        for (int x = 2; x <= 4; x++) for (int z = 2; z <= 4; z++) b.set(x, 10, z, Blocks.OAK_WOOD);
        b.select(2, 7, 2, 4, 10, 4);
        b.page(Page.PLATE);
        Grimoire.point(b.player, Use.COPY, b.abs(3, 7, 3), Direction.UP, 0);
        b.same(b.data.plan.blocks.size(), 12, "remembered");
        for (int x = 22; x <= 30; x++) for (int z = 10; z <= 30; z++) b.set(x, 6, z, Blocks.OAK_PLANKS); // somebody's floor
        var at = b.abs(20, 6, 20);
        int[] n = new int[Grove.WAYS];
        for (int i = 0; i < n.length; i++) {
            Grimoire.sow(b.player, new Grove(at, 12, i), 50 + i);
            n[i] = b.draftSize() / 12;
            b.same(b.draftSize() % 12, 0, "whole ones, none in another");
            b.act(Action.UNDO);
            b.same(b.draftSize(), 0, "one step");
        }
        b.check(n[0] > n[1] && n[1] >= n[2] && n[0] >= 8, "fewer and fewer: " + java.util.Arrays.toString(n));
        // Where they stand belongs to the place in the world, and the thinnest wood may leave a small brush empty. All over the land there is room for some.
        Grimoire.sow(b.player, new Grove(at, 19, Grove.WAYS - 1), 59);
        b.check(b.draftSize() >= 12, "some, even when they are thin");
        b.act(Action.UNDO);
        Grimoire.sow(b.player, new Grove(at, 12, 0), 60);
        int once = b.draftSize();
        for (var k : b.drawing().keySet()) {
            var p = BlockPos.of(k);
            b.check(!b.level.getBlockState(new BlockPos(p.getX(), at.getY(), p.getZ())).is(Blocks.OAK_PLANKS) || p.getY() > at.getY() + 3, "no trunk on a floor");
        }
        Grimoire.sow(b.player, new Grove(at.offset(2, 0, 1), 9, 0), 60);
        Grimoire.sow(b.player, new Grove(at, 12, 0), 60);
        Grimoire.sow(b.player, new Grove(at, 12, 0), 61);
        b.same(b.draftSize(), once, "a place that was sown is not sown again");
        b.act(Action.UNDO);
        b.same(b.draftSize(), 0, "one sweep is one step");
        Grimoire.point(b.player, Use.TAKE, b.abs(3, 7, 3), Direction.UP, 0);
        Grimoire.sow(b.player, new Grove(at, 12, 0), 62);
        b.same(b.draftSize(), 0, "what is moved is only one");
        Grimoire.point(b.player, Use.COPY, b.abs(3, 7, 3), Direction.UP, 0);
        Grimoire.sow(b.player, new Grove(at, 3, 0), 63);
        int few = b.draftSize() / 12;
        b.check(few >= 1, "at least one: " + few);
        b.give(Items.OAK_LOG, 3 * few);
        b.give(Items.OAK_WOOD, 9 * few);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.has(Items.OAK_LOG) + b.has(Items.OAK_WOOD), 0, "every one is paid for");
            b.done();
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void moving_spends_no_blocks(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(6);
        house(b, 6, 7, 6);
        b.set(9, 8, 9, Blocks.CHEST);
        var was = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (var p : BlockPos.betweenClosed(6, 7, 6, 10, 11, 10)) was.put(p.immutable(), b.at(p.getX(), p.getY(), p.getZ()));
        b.select(6, 7, 6, 10, 11, 10);
        b.page(Page.PLATE);
        Grimoire.point(b.player, Use.TAKE, b.abs(6, 7, 6), Direction.UP, 0);
        int blocks = b.data.plan.blocks.size(), energy = b.energy();
        Grimoire.point(b.player, Use.PASTE, b.abs(9, 7, 9), Direction.UP, 0);
        b.same(b.draftSize(), 0, "an overlapping place is refused");
        Grimoire.point(b.player, Use.PASTE, b.abs(28, 7, 20), Direction.UP, 0);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            for (var e : was.entrySet()) {
                var p = e.getKey();
                var now = b.at(p.getX() + 20, p.getY(), p.getZ() + 12);
                if (e.getValue().is(Blocks.CHEST)) {
                    b.check(b.at(p.getX(), p.getY(), p.getZ()).is(Blocks.CHEST), "the chest stays behind");
                    continue;
                }
                b.same(now, e.getValue(), "moved block " + p);
                b.check(b.at(p.getX(), p.getY(), p.getZ()).isAir(), "nothing left at " + p);
            }
            b.same(energy - b.energy(), blocks * Config.MOVE.get(), "energy spent");
            b.same(b.litter(), 0, "blocks on the floor");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                for (var e : was.entrySet()) b.same(b.at(e.getKey().getX(), e.getKey().getY(), e.getKey().getZ()), e.getValue(), "back home " + e.getKey());
                b.same(b.litter(), 0, "blocks on the floor");
                b.done();
            });
        });
    }

    // ---- the other runes

    @GameTest(template = T, timeoutTicks = LONG)
    public static void every_rune_draws_and_works(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 9 + Bench.bump(x, z, 12, 12, 24, 6) + Math.sin(x * 0.7) * 0.9);
        b.give(Items.DIRT, 832); // enough for the mountain, with room for what the river digs
        b.give(Items.WATER_BUCKET, 1);
        int before = b.matter();
        b.op(Page.WIND, b.abs(12, b.top(12, 12), 12), b.abs(12, 9, 12), Direction.UP, 2, 8);
        int soft = b.draftSize();
        b.check(soft > 20, "wind smooths: " + soft);
        b.op(Page.SLOPE, b.abs(20, b.top(20, 8), 8), b.abs(32, b.top(32, 8), 8), Direction.UP, 0, 2);
        b.op(Page.RIVER, b.abs(6, b.top(6, 30), 30), b.abs(34, b.top(34, 30), 30), Direction.UP, 3, 3);
        int river = b.draftSize();
        b.check(river > soft + 100, "river carves: " + river);
        b.op(Page.MOUNTAIN, b.abs(28, b.top(28, 18), 18), b.abs(28, 9, 18), Direction.UP, 8, 6);
        b.check(b.data.drafts[0].mountain > 100, "mountain rises: " + b.data.drafts[0].mountain);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.matter(), before, "earth in the world");
            b.same(b.has(Items.WATER_BUCKET), 1, "the bucket is only borrowed");
            boolean water = false;
            for (int z = 26; z < 35; z++) for (int y = 0; y < 14; y++) water |= b.at(20, y, z).is(Blocks.WATER);
            b.check(water, "there is water in the river");
            b.check(b.top(28, 18) >= 14, "the mountain is there: " + b.top(28, 18));
            b.check(b.draftSize() == 0, "draft left: " + b.leftovers());
            b.done();
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void moss_paints_and_gives_back(GameTestHelper t) {
        var b = new Bench(t);
        b.tools(new ItemStack(Items.IRON_PICKAXE));
        b.flat(4);
        for (int x = 15; x < 20; x++) for (int y = 5; y < 10; y++) b.set(x, y, 20, Blocks.STONE_BRICKS);
        b.set(5, 5, 5, Blocks.MOSSY_STONE_BRICKS);
        b.set(6, 5, 5, Blocks.CRACKED_STONE_BRICKS);
        b.give(Items.MOSSY_STONE_BRICKS, 64);
        b.give(Items.CRACKED_STONE_BRICKS, 64);
        b.page(Page.MOSS);
        Grimoire.point(b.player, Use.PICK, b.abs(5, 5, 5), Direction.UP, 0);
        Grimoire.point(b.player, Use.PICK, b.abs(6, 5, 5), Direction.UP, 0);
        b.select(15, 5, 20, 19, 9, 20);
        int energy = b.energy();
        b.op(Page.MOSS, b.abs(17, 7, 20), b.abs(17, 7, 20), Direction.NORTH, 0, 3);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.has(Items.STONE_BRICKS), 25, "the old bricks came back");
            b.same(b.has(Items.MOSSY_STONE_BRICKS) + b.has(Items.CRACKED_STONE_BRICKS), 128 - 25, "the new ones were spent");
            b.check(b.has(Items.MOSSY_STONE_BRICKS) < 64 && b.has(Items.CRACKED_STONE_BRICKS) < 64, "both were used");
            b.same(energy - b.energy(), 25 * Config.PAINT.get(), "energy spent");
            b.done();
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void walls_can_be_pulled(GameTestHelper t) {
        var b = new Bench(t);
        b.tools(new ItemStack(Items.IRON_PICKAXE));
        b.flat(4);
        for (int x = 15; x < 20; x++) for (int y = 5; y < 8; y++) b.set(x, y, 20, Blocks.BRICKS);
        b.give(Items.BRICKS, 30);
        b.op(Page.SPROUT, b.abs(17, 6, 20), b.abs(17, 6, 20), Direction.NORTH, 2, 8);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            for (int x = 15; x < 20; x++) for (int y = 5; y < 8; y++) for (int z = 18; z < 21; z++) b.check(b.at(x, y, z).is(Blocks.BRICKS), "brick at " + x + " " + y + " " + z);
            b.same(b.has(Items.BRICKS), 0, "bricks left");
            b.op(Page.WELL, b.abs(17, 6, 18), b.abs(17, 6, 18), Direction.NORTH, 3, 8);
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                b.same(b.has(Items.BRICKS), 45, "all of it back in the bag");
                b.done();
            });
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void rising_ground_buries_nobody(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(4);
        b.give(Items.DIRT, 600);
        b.give(Items.COBBLESTONE, 128);
        var cow = t.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.COW, new BlockPos(20, 5, 20));
        b.op(Page.SPROUT, b.abs(20, 4, 20), b.abs(20, 4, 20), Direction.UP, 6, 3);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(b.draftSize() == 0, "draft left: " + b.leftovers());
            b.check(cow.isAlive() && cow.getHealth() == cow.getMaxHealth(), "the cow was hurt");
            b.check(cow.blockPosition().getY() == b.abs(20, 11, 20).getY(), "the cow is at " + cow.blockPosition() + ", not on the new ground");
            cow.discard();
            b.done();
        });
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void trees_go_with_their_ground(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        for (int y = 9; y < 14; y++) b.set(20, y, 20, Blocks.OAK_LOG);
        for (var p : BlockPos.betweenClosed(18, 12, 18, 22, 14, 22)) if (b.at(p.getX(), p.getY(), p.getZ()).isAir()) b.set(p.getX(), p.getY(), p.getZ(), Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.DISTANCE, Math.abs(p.getX() - 20) + Math.abs(p.getZ() - 20) + Math.max(0, p.getY() - 13)));
        b.set(17, 9, 20, Blocks.POPPY);
        b.op(Page.WELL, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 2, 3);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.has(Items.OAK_LOG), 5, "logs in the bag");
            b.same(b.has(Items.POPPY), 1, "the flower too");
            for (var p : BlockPos.betweenClosed(17, 9, 17, 23, 15, 23)) b.check(b.at(p.getX(), p.getY(), p.getZ()).isAir(), "nothing floats at " + p);
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    // ---- there and back

    /** The eraser gives back whole columns, only under the brush, and is a step like any other. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_eraser_takes_back_what_is_drawn(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 9 + Bench.bump(x, z, 16, 20, 20, 7) - Bench.bump(x, z, 26, 20, 16, 5));
        b.op(Page.PLAIN, b.abs(20, 9, 20), b.abs(20, 9, 20), Direction.UP, 0, 12);
        var all = b.drawing();
        b.rub(Page.PLAIN, b.abs(17, 9, 20), Direction.UP, 2);
        var less = b.drawing();
        for (var e : all.entrySet()) {
            var p = BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0));
            boolean under = (p.getX() - 17) * (p.getX() - 17) + (p.getZ() - 20) * (p.getZ() - 20) <= 6.25;
            b.same(less.get(e.getKey()), under ? null : e.getValue(), "drawn at " + p);
        }
        b.check(less.size() < all.size(), "something was taken back");
        // Over the hole: what was buried beside it is seen now, and is no longer just any block.
        int loose = b.data.drafts[0].map.loose.size();
        b.check(loose > 10, "the filling is buried: " + loose);
        b.rub(Page.PLAIN, b.abs(26, 9, 20), Direction.UP, 1);
        for (int y = 5; y < 9; y++) for (int x : new int[]{24, 28}) b.check(!b.data.drafts[0].map.loose.contains(b.abs(x, y, 20).asLong()), "exposed at " + x + "," + y);
        b.act(Action.UNDO);
        b.same(b.drawing(), less, "the eraser undone");
        b.same(b.data.drafts[0].map.loose.size(), loose, "buried again");
        b.act(Action.UNDO);
        b.same(b.drawing(), all, "and the one before");
        b.act(Action.UNDO);
        b.same(b.draftSize(), 0, "nothing drawn");
        for (int i = 0; i < 2; i++) b.act(Action.REDO);
        b.same(b.drawing(), less, "forward twice");
        b.act(Action.UNDO);
        // Something new, and there is nothing ahead any more.
        b.op(Page.WELL, b.abs(20, 9, 34), b.abs(20, 9, 34), Direction.UP, 1, 1);
        var now = b.drawing();
        b.act(Action.REDO);
        b.same(b.drawing(), now, "a new stroke ends the way forward");
        // All of it taken back, and something else drawn where the draft was: the steps still lead home.
        b.rub(Page.PLAIN, b.abs(20, 9, 20), Direction.UP, 24);
        b.same(b.draftSize(), 0, "rubbed out");
        b.op(Page.WELL, b.abs(6, 9, 6), b.abs(6, 9, 6), Direction.UP, 1, 1);
        b.act(Action.UNDO);
        b.act(Action.UNDO);
        b.same(b.drawing(), now, "back to before it was rubbed out");
        b.done();
    }

    @GameTest(template = T, timeoutTicks = 100)
    public static void the_eraser_on_walls_paint_mountains_and_moves(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        for (int x = 10; x < 21; x++) for (int y = 9; y < 16; y++) b.set(x, y, 20, Blocks.STONE_BRICKS);
        b.op(Page.SPROUT, b.abs(15, 12, 20), b.abs(15, 12, 20), Direction.NORTH, 4, 3);
        int all = b.draftSize();
        b.same(all, 7 * 7 * 4, "the wall is pulled out");
        b.rub(Page.SPROUT, b.abs(15, 12, 16), Direction.NORTH, 1);
        b.same(b.draftSize(), all - 9 * 4, "and a part of it goes back, all the way in");
        b.act(Action.CLEAR);
        b.data.palette.add(Blocks.MOSS_BLOCK.defaultBlockState());
        b.op(Page.MOSS, b.abs(30, 8, 30), b.abs(30, 8, 30), Direction.UP, 0, 4);
        all = b.draftSize();
        b.data.palette.clear();
        b.rub(Page.MOSS, b.abs(30, 8, 30), Direction.UP, 1);
        b.check(b.draftSize() < all && b.draftSize() > all - 10, "paint comes off with nothing to paint with: " + all + " to " + b.draftSize());
        b.act(Action.CLEAR);
        b.op(Page.MOUNTAIN, b.abs(20, 8, 32), b.abs(20, 8, 32), Direction.UP, 9, 6);
        int debt = b.data.drafts[0].mountain;
        b.rub(Page.MOUNTAIN, b.abs(20, 8, 32), Direction.UP, 2);
        b.check(b.data.drafts[0].mountain < debt, "what is no longer there does not count for the debt");
        b.act(Action.UNDO);
        b.same(b.data.drafts[0].mountain, debt, "and counts again");
        b.act(Action.CLEAR);
        b.select(10, 9, 20, 20, 15, 20);
        b.page(Page.PLATE);
        Grimoire.point(b.player, Use.TAKE, b.abs(6, 8, 6), Direction.UP, 0);
        Grimoire.point(b.player, Use.PASTE, b.abs(15, 9, 8), Direction.UP, 0);
        all = b.draftSize();
        int moves = b.data.drafts[0].moves.size();
        b.check(moves == 77, "the move is drawn: " + moves);
        b.rub(Page.PLAIN, b.abs(15, 9, 8), Direction.UP, 1);
        b.same(b.draftSize(), 0, "half a building does not move");
        b.check(b.data.drafts[0].moves.isEmpty() && b.data.drafts[0].sources.isEmpty(), "nothing is left of the move");
        b.act(Action.UNDO);
        b.same(b.data.drafts[0].moves.size(), moves, "the move is back");
        b.same(b.draftSize(), all, "whole");
        b.act(Action.UNDO);
        b.same(b.data.drafts[0].moves.size(), 0, "undone");
        b.act(Action.REDO);
        b.same(b.data.drafts[0].moves.size(), moves, "and redone");
        b.done();
    }

    /** Back and forth over a finished work: the land follows, and going forward is paid every time. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_work_is_done_again(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 9 + Bench.bump(x, z, 18, 18, 20, 6) - Bench.bump(x, z, 25, 25, 16, 4));
        b.give(Items.DIRT, 512);
        var before = b.snapshot();
        int matter = b.matter(), full = b.energy();
        b.op(Page.PLAIN, b.abs(20, 9, 20), b.abs(20, 9, 20), Direction.UP, 0, 9);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            var after = b.snapshot();
            int once = full - b.energy();
            b.act(Action.REDO);
            b.check(!b.busy(), "there is nothing ahead yet");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.same(b.snapshot(), before, "undone");
                int energy = b.energy();
                b.act(Action.REDO);
                b.whenDone(() -> {
                    b.same(b.snapshot(), after, "done again");
                    b.same(energy - b.energy(), once, "at the same price");
                    b.same(b.matter(), matter, "earth in the world");
                    b.act(Action.UNDO);
                    b.whenDone(() -> {
                        b.same(b.snapshot(), before, "and undone again");
                        b.same(b.matter(), matter, "earth in the world");
                        b.done();
                    });
                });
            });
        });
    }

    // ---- the whole face

    /** All that is flush with the grabbed block moves, whatever its shape and its blocks, and nothing else does. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_whole_face_moves(GameTestHelper t) {
        var b = new Bench(t, 1);
        b.flat(8);
        // A wall in the shape of an L, with a window of glass, a hole, a step forward, and a hill of dirt flush with it.
        int blocks = 0;
        for (int x = 8; x < 24; x++) for (int y = 9; y < 17; y++) {
            if (x >= 16 && y >= 12 || x == 10 && y == 11) continue;
            b.set(x, y, 20, x == 13 && y == 14 ? Blocks.GLASS : Blocks.STONE_BRICKS);
            blocks++;
        }
        for (int y = 9; y < 12; y++) {
            b.set(24, y, 20, Blocks.DIRT);
            b.set(7, y, 19, Blocks.STONE_BRICKS);
        }
        b.whole(Page.SPROUT, b.abs(9, 10, 20), Direction.NORTH, 3);
        b.same(b.draftSize(), blocks * 3, "the whole wall comes out");
        b.same(b.drawing().get(b.abs(13, 14, 17).asLong()), Blocks.GLASS.defaultBlockState(), "the window comes along");
        b.check(!b.drawing().containsKey(b.abs(24, 10, 19).asLong()), "the hill stays");
        b.act(Action.CLEAR);
        b.whole(Page.WELL, b.abs(9, 10, 20), Direction.NORTH, 1);
        b.same(b.draftSize(), blocks, "the whole wall goes in");
        b.check(b.drawing().values().stream().allMatch(s -> s.isAir()), "as air");
        b.act(Action.CLEAR);
        b.select(8, 9, 20, 12, 10, 20);
        b.whole(Page.SPROUT, b.abs(9, 10, 20), Direction.NORTH, 2);
        b.same(b.draftSize(), 5 * 2 * 2, "only what is inside the area, when there is one");
        b.act(Action.CLEAR);
        b.data.selection = null;
        // A terrace: its own level and no other, with grass on top.
        b.land((x, z) -> x >= 10 && x < 20 && z >= 26 && z < 34 ? 11 : 8);
        b.whole(Page.SPROUT, b.abs(12, 11, 30), Direction.UP, 2);
        b.same(b.draftSize(), 10 * 8 * 2, "the terrace rises");
        b.check(b.drawing().get(b.abs(12, 13, 30).asLong()).is(Blocks.GRASS_BLOCK), "with its grass");
        b.check(!b.drawing().containsKey(b.abs(9, 9, 30).asLong()), "and the ground around it does not");
        b.act(Action.CLEAR);
        // Open ground ends only where the cover does.
        b.whole(Page.SPROUT, b.abs(26, 8, 24), Direction.UP, 1);
        int side = runo.Config.SIDE[1].get();
        b.check(b.draftSize() > 200 && b.draftSize() <= side * side, "as wide as the cover: " + b.draftSize());
        b.done();
    }

    // ---- the book

    @GameTest(template = T, timeoutTicks = 100)
    public static void two_drafts_by_distance(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.flat(8);
        b.op(Page.WELL, b.abs(4, 8, 4), b.abs(4, 8, 4), Direction.UP, 1, 1);
        b.op(Page.WELL, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 1, 1);
        b.check(b.data.drafts[1] == null, "close by, it is the same draft");
        int one = b.data.drafts[0].map.size();
        b.op(Page.WELL, b.abs(38, 8, 38), b.abs(38, 8, 38), Direction.UP, 1, 1);
        b.same(b.data.drafts[0].map.size(), one, "wider than the cover allows is refused");
        var far = b.data.drafts[0];
        b.check(b.data.draftFor(b.level.dimension(), b.abs(400, 8, 4), 128) != far, "far away it is another one");
        b.data.drafts[1].map.put(b.abs(400, 8, 4).asLong(), BlockMap.AIR, false);
        b.check(b.data.draftFor(b.level.dimension(), b.abs(-400, 8, 4), 128) == null, "and there is no third");
        b.check(b.data.draftFor(b.level.dimension(), b.abs(30, 8, 4), 128) == far, "the first is still found");
        b.data.drafts[1] = null;
        b.act(Action.UNDO);
        b.check(b.data.drafts[0].map.size() < one, "a stroke can be taken back");
        b.act(Action.UNDO);
        b.same(b.draftSize(), 0, "and the first one too");
        b.done();
    }

    @GameTest(template = T, timeoutTicks = 100)
    public static void a_lost_book_never_doubles(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        var old = b.book.copy();
        b.player.getInventory().setItem(0, ItemStack.EMPTY);
        b.check(Grimoire.find(b.player).isEmpty(), "the book is gone");
        b.player.getInventory().setItem(3, new ItemStack(ModRegistry.GRIMOIRE.get()));
        var fresh = Grimoire.find(b.player);
        b.check(!fresh.isEmpty(), "a new one answers");
        b.check(b.data.tools.getStackInSlot(0).is(Items.DIAMOND_PICKAXE), "with everything still in it");
        b.player.getInventory().setItem(3, ItemStack.EMPTY);
        b.player.getInventory().setItem(0, old);
        b.check(Grimoire.find(b.player).isEmpty(), "the old one is only paper now");
        b.done();
    }

    @GameTest(template = T, timeoutTicks = 100)
    public static void the_apprentices_book_wakes_up(GameTestHelper t) {
        var b = new Bench(t);
        var bag = b.player.getInventory();
        bag.clearContent();
        b.data.awakened = false;
        bag.setItem(5, new ItemStack(ModRegistry.PRIMER.get()));
        b.check(Grimoire.find(b.player).isEmpty(), "it is no grimoire yet");
        Grimoire.awaken(b.player);
        b.check(bag.getItem(5).is(ModRegistry.GRIMOIRE.get()) && Grimoire.find(b.player) == bag.getItem(5), "the first shard turns it into one, where it was");
        Grimoire.awaken(b.player);
        b.same(bag.countItem(ModRegistry.GRIMOIRE.get()), 1, "grimoires");
        bag.clearContent();
        b.data.awakened = false;
        Grimoire.awaken(b.player);
        b.same(bag.countItem(ModRegistry.GRIMOIRE.get()), 1, "grimoires without an apprentice's book");
        b.done();
    }

    @GameTest(template = T, timeoutTicks = 100)
    public static void data_survives_the_disk(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.select(4, 8, 4, 9, 12, 9);
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 4, 4);
        var blocks = b.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        var back = BookData.load(blocks, b.data.save(), () -> {});
        b.same(back.drafts[0].map.cells, b.data.drafts[0].map.cells, "draft");
        b.same(back.drafts[0].map.loose, b.data.drafts[0].map.loose, "buried cells");
        b.same(back.selection, b.data.selection, "selection");
        b.check(ItemStack.matches(back.tools.getStackInSlot(1), b.data.tools.getStackInSlot(1)), "tools");
        b.done();
    }

    /** The server stops in the middle of a work: nothing is lost and nothing is made. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void work_survives_a_restart(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.goodTools();
        b.land((x, z) -> 9 + Bench.bump(x, z, 18, 18, 14, 6) - Bench.bump(x, z, 25, 25, 14, 4));
        b.give(Items.DIRT, 256);
        int before = b.matter();
        b.op(Page.PLAIN, b.abs(21, 9, 21), b.abs(21, 9, 21), Direction.UP, 0, 9);
        var draft = b.data.drafts[0];
        var job = new Job(b.player.getUUID(), "runo", null, draft, false, java.util.Map.of());
        b.data.drafts[0] = null;
        var holder = new Job[]{job};
        var blocks = b.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK);
        for (int i = 0; i < 4000 && !holder[0].isDone(); i++) {
            holder[0].tick(Grimoire.worker(b.player, false));
            if (i % 9 == 4) {
                CompoundTag saved = holder[0].save();
                holder[0] = Job.load(blocks, saved);
            }
        }
        b.check(holder[0].isDone(), "it ends, status " + holder[0].status);
        b.same(b.matter(), before, "earth in the world");
        b.same(b.top(18, 18), 9, "the hill is flat");
        b.same(b.top(25, 25), 9, "the hole is full");
        b.done();
    }

    // ---- the pebble, other blocks, the hourglass

    /** To chip takes about as much as it puts, stays in the ball, and only goes deeper when it is asked again. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_pebble_chips(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(4);
        for (int x = 8; x <= 32; x++) for (int y = 5; y <= 24; y++) for (int z = 20; z <= 29; z++) b.set(x, y, z, Blocks.STONE);
        var wall = b.abs(20, 14, 20);
        b.page(Page.PEBBLE);
        java.util.function.IntConsumer chip = gesture -> Grimoire.stroke(b.player, new Op(Op.Type.PEBBLE, wall, wall, Direction.NORTH, Op.CHIP, 8, false, null, java.util.List.of()), gesture);
        chip.accept(41);
        int off = 0, on = 0;
        for (var e : b.drawing().entrySet()) {
            var at = BlockPos.of(e.getKey());
            b.check(at.distSqr(wall) <= 8.5 * 8.5, "it stays in the ball: " + at.subtract(wall));
            if (e.getValue().isAir()) off++;
            else on++;
        }
        b.check(off > 25 && on > 25, "bites and bumps: " + off + " and " + on);
        var once = b.drawing();
        for (int i = 0; i < 12; i++) chip.accept(41);
        b.same(b.drawing(), once, "a hand that rests does no more");
        chip.accept(42);
        b.check(!b.drawing().equals(once), "and another gesture goes on from there");
        b.act(Action.UNDO);
        b.same(b.drawing(), once, "which is a step of its own");
        b.give(Items.STONE, 640);
        int before = b.matter();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(b.draftSize() == 0, "it is made: " + b.leftovers());
            b.same(b.matter(), before, "no stone appears or vanishes");
            b.done();
        });
    }

    /** The ball works on any side of a shape, also when the shape is only drawn, and is paid for like the rest. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_pebble_shapes_a_block(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        for (int x = 17; x <= 23; x++) for (int y = 9; y <= 15; y++) for (int z = 17; z <= 23; z++) b.set(x, y, z, Blocks.STONE);
        b.give(Items.STONE, 128);
        int before = b.matter();
        var corner = b.abs(23, 15, 17);
        b.op(Page.PEBBLE, corner, corner, Direction.UP, Op.POLISH, 4);
        var worn = b.drawing();
        b.check(worn.get(corner.asLong()) != null && worn.get(corner.asLong()).isAir(), "the corner is worn off");
        b.check(worn.values().stream().allMatch(net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase::isAir), "and nothing is put on a shape without hollows: " + worn.values());
        b.check(!worn.containsKey(b.abs(20, 15, 20).asLong()) && !worn.containsKey(b.abs(23, 12, 20).asLong()), "the flat sides stay");
        // Again, over what is only drawn: it goes on from there.
        b.op(Page.PEBBLE, corner, corner, Direction.UP, Op.POLISH, 4);
        b.check(b.draftSize() > worn.size(), "the second time it is rounder: " + worn.size() + " to " + b.draftSize());
        b.act(Action.UNDO);
        b.same(b.drawing(), worn, "and that is a step like any other");
        // A layer off a wall, and only what was seen of it.
        var wall = b.abs(17, 12, 20);
        b.op(Page.PEBBLE, wall, wall, Direction.WEST, Op.CARVE, 2);
        for (int y = 10; y <= 14; y++) for (int z = 18; z <= 22; z++) {
            boolean in = (y - 12) * (y - 12) + (z - 20) * (z - 20) <= 6;
            var s = b.drawing().get(b.abs(17, y, z).asLong());
            b.check(in == (s != null && s.isAir()), "one layer off at " + y + "," + z);
            b.check(!b.drawing().containsKey(b.abs(18, y, z).asLong()), "and no more at " + y + "," + z);
        }
        // A layer on the other side, of the same stuff.
        var east = b.abs(23, 12, 20);
        b.op(Page.PEBBLE, east, east, Direction.EAST, Op.GROW, 2);
        b.same(b.drawing().get(b.abs(24, 12, 20).asLong()), Blocks.STONE.defaultBlockState(), "stone grows on stone");
        b.check(!b.drawing().containsKey(b.abs(25, 12, 20).asLong()), "one layer");
        // The other button takes it back, as a ball too: what is drawn right below stays.
        int all = b.draftSize();
        b.rub(Page.PEBBLE, b.abs(24, 12, 20), Direction.EAST, 1);
        b.check(!b.drawing().containsKey(b.abs(24, 12, 20).asLong()) && b.drawing().containsKey(b.abs(24, 10, 20).asLong()) && b.draftSize() < all, "the eraser is a ball");
        b.act(Action.UNDO);
        var asked = b.drawing();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            for (var e : asked.entrySet()) {
                var now = b.level.getBlockState(BlockPos.of(e.getKey()));
                b.check(now.isAir() == e.getValue().isAir(), "made as drawn at " + BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0)) + ": " + now);
            }
            b.same(b.matter(), before, "earth and stone in the world");
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    /** Each of the shapes, of what it was begun on, only where there was nothing, and paid for block by block. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_compass_draws_every_shape(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.set(24, 9, 20, Blocks.OAK_LOG);
        b.set(20, 9, 24, Blocks.GRASS);
        var a = b.abs(20, 9, 20);
        for (var k : runo.core.Shape.Kind.values()) for (int thick = 0; thick < 3; thick++) {
            int high = Math.max(k == runo.core.Shape.Kind.LINE ? 3 : 4, runo.core.Shape.natural(k, 4)), n = thick;
            var want = new java.util.HashSet<Long>();
            runo.core.Shape.each(k, 4, 0, 0, high, thick, false, (x, y, z) -> {
                if (y >= 0 && !(x == 4 && y == 0 && z == 0)) want.add(a.offset(x, y, z).asLong());
            });
            b.shape(k, a, a.east(4), Direction.UP, high, thick, false);
            var got = b.drawing();
            b.same(new java.util.HashSet<>(got.keySet()), want, k + " " + n);
            b.check(got.values().stream().allMatch(s -> s.is(Blocks.DIRT)), k + " is made of the ground it was begun on: " + got.values());
            b.act(Action.UNDO);
            b.same(b.draftSize(), 0, k + " can be undone");
        }
        // Of a mix, begun on a wall, and really made.
        b.data.palette.add(Blocks.STONE_BRICKS.defaultBlockState());
        b.data.palette.add(Blocks.COBBLESTONE.defaultBlockState());
        b.shape(runo.core.Shape.Kind.TOWER, a, a.east(4), Direction.UP, 6, 1, false);
        var plan = b.drawing();
        b.check(plan.values().stream().anyMatch(s -> s.is(Blocks.STONE_BRICKS)) && plan.values().stream().anyMatch(s -> s.is(Blocks.COBBLESTONE)), "both blocks are used: " + plan.values());
        b.rub(Page.COMPASS, a.east(4).above(4), Direction.EAST, 2);
        b.check(b.draftSize() < plan.size() && b.draftSize() > plan.size() / 2, "the other button takes a piece back");
        b.act(Action.UNDO);
        b.same(b.drawing(), plan, "and that can be undone too");
        int bricks = (int) plan.values().stream().filter(s -> s.is(Blocks.STONE_BRICKS)).count(), cobble = plan.size() - bricks, power = b.energy();
        b.give(Items.STONE_BRICKS, bricks);
        b.give(Items.COBBLESTONE, cobble);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            for (var e : plan.entrySet()) b.same(b.level.getBlockState(BlockPos.of(e.getKey())), e.getValue(), "made as drawn");
            b.same(b.has(Items.STONE_BRICKS) + b.has(Items.COBBLESTONE), 0, "every block was paid, and none twice");
            b.check(b.energy() < power, "and so was the energy");
            b.check(b.at(24, 9, 20).is(Blocks.OAK_LOG), "what was there stays");
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    /** Over a hill and a pond: level across, never steeper than one can walk, through every post, and made of the earth that is there. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_trail_is_easy_to_walk(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 8 + Bench.bump(x, z, 20, 20, 60, 9));
        for (int x = 23; x <= 27; x++) for (int z = 24; z <= 33; z++) for (int y = 6; y <= 8; y++) b.set(x, y, z, y > 6 ? Blocks.WATER : Blocks.DIRT);
        b.give(Items.DIRT, 1200);
        b.give(Items.COBBLESTONE, 128);
        int before = b.matter();
        BlockPos[] posts = {b.abs(9, b.top(9, 9), 9), b.abs(18, b.top(18, 17), 17), b.abs(20, b.top(20, 28), 28), b.abs(30, b.top(30, 28), 28)};
        b.trail(1, posts);
        var top = new java.util.HashMap<Long, Integer>();
        b.drawing().forEach((k, s) -> {
            if (s.is(Blocks.DIRT_PATH)) top.put(BlockPos.asLong(BlockPos.getX(k), 0, BlockPos.getZ(k)), BlockPos.getY(k));
        });
        b.check(top.size() > 55, "there is a trail: " + top.size());
        for (var e : top.entrySet())
            for (var d : Direction.Plane.HORIZONTAL) {
                var n = top.get(BlockPos.of(e.getKey()).relative(d).asLong());
                b.check(n == null || Math.abs(n - e.getValue()) <= 1, "a step of more than one at " + BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0)));
            }
        for (var p : posts) b.check(top.keySet().stream().anyMatch(k -> Math.abs(BlockPos.getX(k) - p.getX()) <= 1 && Math.abs(BlockPos.getZ(k) - p.getZ()) <= 1), "it goes through every post");
        b.check(top.values().stream().min(Integer::compare).orElse(0) >= b.abs(0, 8, 0).getY() - 1, "and over the water, not under it");
        var plan = b.drawing();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (var e : plan.entrySet()) b.check(Cost.sameGround(b.level.getBlockState(BlockPos.of(e.getKey())), e.getValue()), "made as drawn at " + BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0)));
            b.same(b.matter(), before, "earth in the world");
            b.same(b.litter(), 0, "blocks on the floor");
            // Nothing that is sent may be too far.
            b.trail(1, b.abs(9, 8, 9), b.abs(5000, 8, 9));
            b.same(b.draftSize(), 0, "too far");
            b.done();
        });
    }

    /** Over a canyon three times: on piers, arched and hanging. Whoever crosses never meets a gap, a step of two or a low branch. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_bridge_can_be_crossed(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x > 9 && x < 31 ? 3 : 10);
        for (int x = 10; x <= 30; x++) for (int z = 0; z < Bench.SIZE; z++) b.set(x, 3, z, Blocks.WATER);
        b.set(8, 10, 6, Blocks.OAK_LOG);
        b.set(8, 11, 6, Blocks.OAK_LOG);
        b.give(Items.COBBLESTONE, 1600);
        int before = b.matter();
        int[] bend = {0, 4, -3}, row = {6, 18, 31};
        for (int i = 0; i < 3; i++) b.trail(Op.BRIDGE, bend[i], 1, b.abs(6, 9, row[i]), b.abs(34, 9, row[i]));
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (int i = 0; i < 3; i++) {
                int y = 9, low = 99, high = 0;
                for (int x = 6; x <= 34; x++) {
                    int now = -1;
                    for (int d = -1; d <= 1; d++) if (Terrain.isGround(b.at(x, y + d, row[i])) && !Terrain.isGround(b.at(x, y + d + 1, row[i]))) now = y + d;
                    b.check(now >= 0, "bridge " + i + " has a floor at " + x + ", one step from " + y);
                    y = now;
                    for (int d = -1; d <= 1; d++) b.check(b.at(x, y + 2, row[i] + d).isAir() && b.at(x, y + 3, row[i] + d).isAir(), "bridge " + i + " has room at " + x);
                    low = Math.min(low, y);
                    high = Math.max(high, y);
                }
                b.same(y, 9, "bridge " + i + " ends where it should");
                b.same(high, 9 + Math.max(0, bend[i]), "top of bridge " + i);
                b.same(low, 9 + Math.min(0, bend[i]), "bottom of bridge " + i);
            }
            int piers = 0;
            for (int x = 10; x <= 30; x++) if (b.at(x, 5, row[0] - 1).is(Blocks.COBBLESTONE) && b.at(x, 3, row[0] - 1).is(Blocks.COBBLESTONE) && b.at(x, 5, row[0] + 1).is(Blocks.COBBLESTONE)) piers++;
            b.check(piers >= 2, "the straight one stands on piers, down to the bed: " + piers);
            for (int x = 14; x <= 26; x++) for (int i = 1; i < 3; i++) b.check(b.at(x, 5, row[i]).isAir(), "the others do not");
            b.same(b.matter(), before, "earth in the world");
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    /** From one bank to one that is higher, straight and aslant: the floor lies on both of them, has no hole and no lonely step, and every pier under it reaches the bed. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_bridge_meets_both_banks(GameTestHelper t) {
        var b = new Bench(t);
        int[] rise = {0, 1, 4};
        b.land((x, z) -> x > 9 && x < 31 ? 3 : x <= 9 ? 10 : 10 + rise[Math.min(2, z / 14)]);
        for (int i = 0; i < 3; i++) for (int aslant = 0; aslant <= 5; aslant += 5) {
            b.act(Action.CLEAR);
            int z0 = 4 + 14 * i, top = 10 + rise[i];
            b.trail(Op.BRIDGE, 0, 1, b.abs(6, 10, z0), b.abs(34, top, z0 + aslant));
            var plan = b.drawing();
            var what = "rise " + rise[i] + ", aslant " + aslant;
            var floor = new java.util.TreeMap<Integer, java.util.Set<Integer>>(); // by x: the heights there are
            for (int x = 6; x <= 34; x++) {
                int z = z0 + (int) Math.round(aslant * (x - 6) / 28.0), wide = 0;
                for (int dz = -2; dz <= 2; dz++) for (int y = 10; y <= top; y++) {
                    var s = plan.get(b.abs(x, y, z + dz).asLong());
                    if (s == null || s.isAir() || plan.getOrDefault(b.abs(x, y + 1, z + dz).asLong(), Blocks.AIR.defaultBlockState()).blocksMotion()) continue;
                    floor.computeIfAbsent(x, k -> new java.util.TreeSet<>()).add(y);
                    if (Math.abs(dz) <= 1) wide++;
                }
                b.check(wide >= 3, what + ": the floor at " + x + " is only " + wide + " wide");
            }
            int was = 10, steps = 0;
            for (var e : floor.entrySet()) {
                int now = e.getValue().stream().mapToInt(Integer::intValue).max().orElse(0);
                b.check(Math.abs(now - was) <= 1, what + ": a step from " + was + " to " + now + " at " + e.getKey());
                if (now != was) {
                    steps++;
                    b.check(rise[i] > 2 || e.getKey() < 12, what + ": the only step is near the low bank, not at " + e.getKey());
                }
                was = now;
            }
            b.same(steps, rise[i], what + ": steps");
            int piers = 0;
            for (int x = 11; x <= 29; x++) for (int z = z0 - 2; z <= z0 + aslant + 2; z++) {
                if (plan.getOrDefault(b.abs(x, 6, z).asLong(), Blocks.AIR.defaultBlockState()).isAir()) continue;
                piers++;
                for (int y = 4; y <= 9; y++) b.check(!plan.getOrDefault(b.abs(x, y, z).asLong(), Blocks.AIR.defaultBlockState()).isAir(), what + ": the pier at " + x + ", " + z + " goes from the bed to the floor, and not at " + y);
            }
            b.same(piers, 4, what + ": two pairs of piers");
        }
        b.done();
    }

    /** Where a foot comes to rest on the topmost thing of a column near a height: coming from below, and going on. */
    private static double[] tread(BlockGetter w, BlockPos at, Direction to) {
        for (int y = 2; y >= -2; y--) {
            var p = at.above(y);
            var s = w.getBlockState(p).getCollisionShape(w, p);
            if (s.isEmpty() || !w.getBlockState(p.above()).getCollisionShape(w, p.above()).isEmpty()) continue;
            double in = 0, out = 0;
            for (var b : s.toAabbs()) {
                double u0 = to.getAxis() == Direction.Axis.X ? b.minX : b.minZ, u1 = to.getAxis() == Direction.Axis.X ? b.maxX : b.maxZ;
                if (to.getAxisDirection() == Direction.AxisDirection.NEGATIVE) {
                    double u = u0;
                    u0 = 1 - u1;
                    u1 = 1 - u;
                }
                if (u0 < 0.25) in = Math.max(in, b.maxY);
                if (u1 > 0.75) out = Math.max(out, b.maxY);
            }
            return new double[]{p.getY() + in, p.getY() + out};
        }
        return null;
    }

    /** Ramp, path and bridge in half steps: from one end to the other nobody has to jump. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void half_steps_need_no_jump(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x < 24 ? 6 : 12);
        var slope = new BlockPos[][]{{b.abs(8, 6, 4), b.abs(24, 12, 4)}, {b.abs(18, 6, 12), b.abs(24, 12, 12)}};
        b.page(Page.SLOPE);
        for (var s : slope) Grimoire.stroke(b.player, new Op(Op.Type.SLOPE, s[0], s[1], Direction.UP, 0, 1, Op.STEPS, false, null, List.of(), false), 0);
        b.trail(Op.STEPPED_GROUND, 0, 1, b.abs(6, 6, 21), b.abs(33, 12, 21));
        b.trail(Op.STEPPED_BRIDGE, 3, 1, b.abs(3, 6, 33), b.abs(21, 6, 33));
        int slabs = 0, stairs = 0, whole = 0;
        for (var s : b.drawing().values()) {
            if (s.is(Blocks.COBBLESTONE_SLAB)) slabs++;
            else if (s.is(Blocks.COBBLESTONE_STAIRS)) {
                stairs++;
                b.same(s.getValue(net.minecraft.world.level.block.StairBlock.FACING), Direction.EAST, "stairs rise the way the ramp does");
            } else if (s.is(Blocks.COBBLESTONE)) whole++;
        }
        b.check(slabs > 30 && stairs >= 12 && whole > 30, slabs + " slabs, " + stairs + " stairs, " + whole + " whole");
        b.give(Items.COBBLESTONE, 1000);
        b.give(Items.COBBLESTONE_SLAB, 400);
        b.give(Items.COBBLESTONE_STAIRS, 128);
        b.give(Items.DIRT, 128);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            int[][] walks = {{8, 24, 4, 6, 12}, {18, 24, 12, 6, 12}, {6, 33, 21, 6, 12}, {3, 21, 33, 6, 6}};
            for (var w : walks) {
                double foot = b.abs(0, w[3], 0).getY() + 1;
                for (int x = w[0]; x <= w[1]; x++) {
                    var on = tread(b.level, new BlockPos(b.abs(x, 0, w[2]).getX(), (int) Math.floor(foot - 0.01), b.abs(x, 0, w[2]).getZ()), Direction.EAST);
                    b.check(on != null && Math.abs(on[0] - foot) <= 0.5 && on[1] - on[0] <= 0.5, "row " + w[2] + ", a jump at " + x + ": from " + foot + " to " + java.util.Arrays.toString(on));
                    foot = on[1];
                }
                b.same(foot, b.abs(0, w[4], 0).getY() + 1.0, "row " + w[2] + " ends where it should");
            }
            b.same(b.litter(), 0, "blocks on the floor");
            b.done();
        });
    }

    /** Through a hill with a lake on top and a cave in the middle. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_tunnel_stays_dry(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x > 5 && x < 34 ? 16 : 6);
        for (int x = 14; x <= 18; x++) for (int z = 15; z <= 25; z++) for (int y = x < 17 ? 9 : 5; y <= 15; y++) b.set(x, y, z, Blocks.WATER); // comes down to the vault, and then right through the way
        for (int x = 24; x <= 27; x++) for (int z = 18; z <= 22; z++) for (int y = 3; y <= 6; y++) b.set(x, y, z, Blocks.AIR);
        b.give(Items.COBBLESTONE, 640);
        int before = b.matter();
        var land = b.snapshot();
        b.trail(Op.TUNNEL, 0, 1, b.abs(3, 5, 20), b.abs(36, 5, 20));
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (int x = 3; x <= 36; x++)
                for (int z = 19; z <= 21; z++) {
                    b.check(Terrain.isGround(b.at(x, 5, z)), "a floor at " + x + ", " + z);
                    for (int y = 6; y <= 8; y++) b.check(b.at(x, y, z).isAir(), "room at " + x + ", " + y + ", " + z + ": " + b.at(x, y, z));
                }
            b.check(b.at(16, 12, 20).is(Blocks.WATER), "the lake is still there");
            b.check(b.at(16, 7, 22).is(Blocks.COBBLESTONE) == (b.at(16, 7, 23).is(Blocks.WATER)), "and walled off where it was beside the way");
            b.check(Terrain.isGround(b.at(20, 12, 20)), "and so is the hill");
            b.same(b.matter(), before, "earth in the world");
            b.same(b.litter(), 0, "blocks on the floor");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                var now = b.snapshot();
                now.entrySet().removeIf(e -> land.get(e.getKey()) == e.getValue());
                b.check(now.isEmpty(), "undone, the hill and the lake are whole: " + now);
                b.same(b.snapshot().size(), land.size(), "blocks, undone");
                b.same(b.matter(), before, "earth in the world, undone");
                b.done();
            });
        });
    }

    /** Only on bare earth, once in each place, for bone meal; and saplings never side by side. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void what_is_sown_takes(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 8 + Bench.bump(x, z, 14, 14, 50, 4));
        for (int x = 24; x < 34; x++) for (int z = 5; z < 15; z++) b.set(x, 8, z, x < 29 ? Blocks.STONE : Blocks.WATER);
        b.set(20, 9, 30, Blocks.POPPY);
        b.give(Items.BONE_MEAL, 640);
        b.give(Items.POPPY, 10);
        int before = b.matter();
        b.op(Page.SEED, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 0, 16);
        var plan = b.drawing();
        b.check(plan.size() > 40 && plan.size() < 200, "neither bare nor full: " + plan.size());
        for (var e : plan.entrySet()) {
            var at = BlockPos.of(e.getKey());
            b.check(Plants.isPlant(e.getValue()), "only plants: " + e.getValue());
            b.check(b.level.getBlockState(at).isAir(), "nothing is taken out for them");
            var under = plan.containsKey(at.below().asLong()) ? plan.get(at.below().asLong()) : b.level.getBlockState(at.below());
            b.check(under.is(Blocks.GRASS_BLOCK) || under.hasProperty(net.minecraft.world.level.block.DoublePlantBlock.HALF), "on earth: " + under);
        }
        b.op(Page.SEED, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 0, 16);
        b.same(b.draftSize(), plan.size(), "twice is once");
        b.rub(Page.SEED, BlockPos.of(plan.keySet().iterator().next()).below(), Direction.UP, 3); // where something was sown: what comes up is by where in the world it is, and there may be none at a place chosen here
        b.check(b.draftSize() < plan.size(), "and some of it can be taken back");
        int left = b.draftSize(), poppies = (int) b.drawing().values().stream().filter(s -> s.is(Blocks.POPPY)).count(), halves = (int) b.drawing().values().stream().filter(s -> s.hasProperty(net.minecraft.world.level.block.DoublePlantBlock.HALF)).count() / 2;
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.same(b.matter(), before, "earth in the world");
            b.same(640 - b.has(Items.BONE_MEAL) + 10 - b.has(Items.POPPY), left - halves, "each was paid, a tall one once");
            b.same(b.has(Items.POPPY), Math.max(0, 10 - poppies), "with its own item while there was one");
            // What is touched is what is sown, and saplings want room.
            b.set(5, 9, 35, Blocks.OAK_SAPLING);
            b.set(5, 9, 5, Blocks.TALL_GRASS);
            Grimoire.pick(b.player, b.at(5, 9, 35));
            b.same(b.data.plants.size(), 1, "a sapling was picked");
            b.same(b.data.palette.size(), 0, "and the mix of the moss is another one");
            Grimoire.pick(b.player, Blocks.STONE.defaultBlockState());
            b.same(b.data.plants.size(), 1, "stone is not sown");
            for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) for (int y = 9; y < 15; y++) if (Plants.isPlant(b.at(x, y, z))) b.set(x, y, z, Blocks.AIR);
            b.op(Page.SEED, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 0, 16);
            var trees = b.drawing().keySet().stream().map(BlockPos::of).toList();
            b.check(trees.size() > 2 && trees.size() < 20, "a few trees: " + trees.size());
            for (var x : trees) for (var y : trees) b.check(x == y || Math.max(Math.abs(x.getX() - y.getX()), Math.abs(x.getZ() - y.getZ())) > 1, "side by side: " + x + ", " + y);
            b.act(Action.CLEAR);
            b.done();
        });
    }

    /** Dirt is missing for the first block, and there is some under the last one: it is fetched. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void what_is_missing_comes_from_further_on(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x < 26 ? 8 : 12); // the work goes from the bottom up
        b.give(Items.STONE_BRICKS, 9);
        b.op(Page.SPROUT, b.abs(10, 8, 10), b.abs(10, 8, 10), Direction.UP, 1, 1);
        b.data.palette.add(Blocks.STONE_BRICKS.defaultBlockState());
        b.op(Page.MOSS, b.abs(30, 12, 30), b.abs(30, 12, 30), Direction.UP, 0, 1);
        int all = b.draftSize();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(all >= 12, "both are drawn: " + all);
            b.check(b.at(10, 9, 10).is(Blocks.GRASS_BLOCK) || b.at(10, 9, 10).is(Blocks.DIRT), "raised with what was under the bricks: " + b.leftovers());
            b.check(b.at(30, 12, 30).is(Blocks.STONE_BRICKS), "and the bricks are there: " + b.leftovers());
            b.done();
        });
    }

    /** Two places left in the bag, and four times as much to cut: what is put makes room for the rest. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_full_bag_goes_on_by_putting(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x < 20 ? 14 : 8);
        for (int i = 1; i < 33; i++) b.player.getInventory().setItem(i, new ItemStack(Items.STICK, 64));
        b.give(Items.GRASS_BLOCK, 64); // grass for dirt: one more thing that comes out, and nothing gone
        b.select(10, 4, 10, 29, 20, 29);
        b.op(Page.PLAIN, b.abs(20, 11, 20), b.abs(20, 11, 20), Direction.UP, 0, 3);
        int all = b.draftSize();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(all >= 1100, "as much to cut as to put: " + all);
            b.check(b.draftSize() == 0, "nothing is left to do: " + b.draftSize() + " of " + all + ", " + b.leftovers());
            b.check(b.top(12, 12) == 11 && b.top(28, 28) == 11, "level: " + b.top(12, 12) + ", " + b.top(28, 28));
            b.done();
        });
    }

    /** With nothing in the bag: the bill says it is all there, and so it has to be. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void dirt_turns_to_grass_with_what_it_is(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        for (int x = 10; x < 30; x++) for (int z = 10; z < 30; z++) b.set(x, 8, z, Blocks.DIRT);
        b.data.palette.add(Blocks.GRASS_BLOCK.defaultBlockState());
        b.same(b.has(Items.DIRT) + b.has(Items.GRASS_BLOCK), 0, "earth in the bag");
        b.op(Page.MOSS, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 0, 4);
        int all = b.draftSize();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(all > 40, "it paints: " + all);
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.check(b.at(20, 8, 20).is(Blocks.GRASS_BLOCK), "and it is grass");
            b.same(b.has(Items.DIRT) + b.has(Items.GRASS_BLOCK), 0, "earth in the bag after it");
            b.done();
        });
    }

    /** Earth only changes place; what was built is not touched, and beyond the reach of the water nothing is. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void rain_moves_earth_and_loses_none(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 8 + Bench.bump(x, z, 20, 20, 70, 13));
        for (int x = 24; x < 27; x++) for (int z = 19; z < 22; z++) b.set(x, b.top(x, z), z, Blocks.OAK_PLANKS);
        int before = b.matter(), peak = b.top(20, 20);
        var ground = new int[Bench.SIZE][Bench.SIZE];
        for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) ground[x][z] = b.top(x, z);
        for (int i = 0; i < 4; i++) b.way(Page.RAIN, Op.STORM, b.abs(20, peak, 20), 9);
        var bill = runo.core.Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player);
        b.check(bill.cuts > 40, "it leaves its mark: " + bill.cuts);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.same(b.matter(), before, "earth in the world and in the bag");
            int lower = 0, higher = 0, sum = 0;
            for (int x = 0; x < Bench.SIZE; x++) for (int z = 0; z < Bench.SIZE; z++) {
                int d = b.top(x, z) - ground[x][z];
                sum += d;
                if (d < 0) lower++;
                if (d > 0) higher++;
                if (Math.hypot(x - 20, z - 20) > 9.5 + 11) b.same(d, 0, "beyond its reach at " + x + ", " + z);
            }
            b.same(sum, 0, "as much came as went");
            b.check(lower > 15 && higher > 15, "dug in " + lower + " places, left in " + higher);
            for (int x = 24; x < 27; x++) for (int z = 19; z < 22; z++) b.check(b.at(x, ground[x][z], z).is(Blocks.OAK_PLANKS) && b.at(x, ground[x][z] + 1, z).isAir(), "the floor of a house stays clean");
            // A wall of earth lies down.
            b.land((x, z) -> x < 20 ? 18 : 8);
            for (int i = 0; i < 12; i++) b.way(Page.RAIN, Op.SLIDE, b.abs(20, 8, 20), 6);
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                for (int x = 17; x < 23; x++) b.check(b.top(x, 20) - b.top(x + 1, 20) <= 2, "a slope from " + b.top(x, 20) + " to " + b.top(x + 1, 20));
                b.done();
            });
        });
    }

    /** Water comes to the height pointed at, but never over the rim; the bucket is only borrowed, and undoing it dries the place again. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_tide_fills_a_hollow_to_its_rim(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        // A bowl with a lower place in its rim, and a deeper hole in the middle.
        b.land((x, z) -> Math.max(5, Math.min(x > 20 && z == 20 ? 13 : 16, (int) (Math.hypot(x - 20, z - 20) * 1.1 + 3))));
        b.give(Items.WATER_BUCKET, 1);
        b.set(20, 6, 20, Blocks.TORCH);
        b.select(1, 1, 1, 38, 24, 38); // what there is beyond the plot is of other tests
        int matter = b.matter(), energy = b.energy();
        var before = b.snapshot();
        BlockPos high = null;
        for (int x = 20; x > 0 && high == null; x--) if (b.top(x, 20) == 16) high = b.abs(x, 16, 20);
        b.op(Page.TIDE, high, high, Direction.UP, 0, 8);
        int all = b.draftSize();
        b.check(all > 150, "it fills: " + all);
        var tide = new Op(Op.Type.TIDE, high, high.east(63), Direction.UP, 0, 8, false, b.data.selection, java.util.List.of()).tide(new View(b.level, null));
        b.check(tide.level == b.abs(0, 13, 0).getY(), "as high as the rim: " + (tide.level - b.abs(0, 0, 0).getY()) + " of " + (tide.asked - b.abs(0, 0, 0).getY()) + ", gate " + (tide.gate == null ? null : tide.gate.subtract(b.abs(0, 0, 0))) + ", " + b.data.selection);
        b.check(tide.gate != null && tide.gate.getZ() == b.abs(0, 0, 20).getZ() && tide.gate.getX() >= b.abs(28, 0, 0).getX(), "and it shows where it would run out: " + (tide.gate == null ? null : tide.gate.subtract(b.abs(0, 0, 0))));
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            int wet = 0;
            for (int x = 1; x < 39; x++) for (int z = 1; z < 39; z++) for (int y = 1; y < 24; y++) {
                var s = b.at(x, y, z);
                if (s.getFluidState().isEmpty()) {
                    b.check(y > 13 || !s.isAir() || Math.hypot(x - 20, z - 20) > 12, "dry at " + x + ", " + y + ", " + z);
                    continue;
                }
                wet++;
                b.check(y <= 13 && s.getFluidState().isSource(), "water at " + x + ", " + y + ", " + z + ", as high as the rim and still");
            }
            b.same(wet, all, "water");
            b.same(b.has(Items.WATER_BUCKET), 1, "the bucket is only borrowed");
            b.same(b.has(Items.TORCH), 1, "what was washed away is given back");
            b.same(b.matter(), matter, "earth");
            b.check(energy - b.energy() >= all * Config.PLACE.get(), "it is paid for");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                var after = b.snapshot();
                b.same(after, before, "the hollow as it was");
                b.done();
            });
        });
    }

    /** A click on the bottom dries a lake; a fence in it stays, and is dry too. Halfway up, only what is above that goes. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_tide_dries_a_lake(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(12);
        for (int x = 12; x < 28; x++) for (int z = 12; z < 28; z++) for (int y = 6; y <= 12; y++) b.set(x, y, z, Blocks.WATER);
        b.set(15, 6, 15, Blocks.OAK_FENCE.defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true));
        b.set(16, 6, 16, Blocks.SEAGRASS);
        for (int x = 12; x < 28; x++) for (int z = 12; z < 16; z++) for (int y = 6; y < 10; y++) if (z == 12) b.set(x, y, z, Blocks.DIRT);
        int matter = b.matter();
        b.op(Page.TIDE, b.abs(20, 9, 12), b.abs(20, 9, 12), Direction.UP, 0, 8);
        b.same(b.draftSize(), 16 * 16 * 3, "three layers of it");
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.check(b.at(20, 9, 20).is(Blocks.WATER) && b.at(20, 10, 20).isAir(), "it is lower");
            b.op(Page.TIDE, b.abs(20, 5, 20), b.abs(20, 5, 20), Direction.UP, 0, 8);
            b.act(Action.EXECUTE);
            b.whenDone(() -> {
                b.same(b.draftSize(), 0, "left: " + b.leftovers());
                for (int x = 11; x < 29; x++) for (int z = 11; z < 29; z++) for (int y = 5; y < 14; y++) b.check(b.at(x, y, z).getFluidState().isEmpty(), "still wet at " + x + ", " + y + ", " + z + ": " + b.at(x, y, z));
                b.check(b.at(15, 6, 15).is(Blocks.OAK_FENCE), "the fence stays");
                b.same(b.matter(), matter, "earth");
                b.done();
            });
        });
    }

    /** Water without an end: a piece of it is walled off, and the rest stays outside. Where nothing holds water there is no lake. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_tide_walls_off_open_water(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(5);
        b.op(Page.TIDE, b.abs(20, 5, 20), b.abs(20, 5, 20), Direction.UP, 4, 8);
        b.same(b.draftSize(), 0, "a plain holds no water");
        b.flat(12);
        for (int x = 2; x < 38; x++) for (int z = 2; z < 38; z++) for (int y = 8; y <= 12; y++) b.set(x, y, z, Blocks.WATER);
        b.give(Items.DIRT, 640);
        b.select(10, 7, 10, 30, 14, 30);
        int matter = b.matter();
        b.op(Page.TIDE, b.abs(20, 7, 20), b.abs(20, 7, 20), Direction.UP, 0, 8);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            for (int x = 11; x < 30; x++) for (int z = 11; z < 30; z++) for (int y = 8; y < 14; y++) b.check(b.at(x, y, z).isAir(), "inside, at " + x + ", " + y + ", " + z + ": " + b.at(x, y, z));
            // And with no stakes, where it goes on beyond what one drawing can hold: a round piece of it.
            var sea = new Op(Op.Type.TIDE, b.abs(33, 7, 20), b.abs(33, 7, 20).east(15), Direction.UP, 0, 4, 0, false, null, java.util.List.of(), false).tide(new View(b.level, null));
            b.check(sea.falls && sea.dam.size() >= 20 && sea.places.size() > 100, "a ring of a wall: " + sea.dam.size() + " and " + sea.places.size() + " inside");
            for (long k : sea.places) b.check(Math.hypot(BlockPos.getX(k) - b.abs(33, 0, 0).getX(), BlockPos.getZ(k) - b.abs(0, 0, 20).getZ()) <= 4.5, "nothing beyond it");
            for (int y = 8; y <= 12; y++) b.check(Terrain.isGround(b.at(10, y, 20)) && b.at(9, y, 20).getFluidState().isSource(), "a wall at " + y);
            b.same(b.matter(), matter, "earth");
            b.done();
        });
    }

    /** What grows goes, and a tree goes whole; a field and a cabin have an owner. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void what_is_cut_was_wild(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.tree(20, 8, 20);
        b.set(16, 9, 20, Blocks.POPPY);
        b.set(17, 9, 22, Blocks.GRASS);
        b.set(23, 9, 18, Blocks.TALL_GRASS.defaultBlockState());
        b.set(23, 10, 18, Blocks.TALL_GRASS.defaultBlockState().setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        for (int z = 14; z < 18; z++) {
            b.set(18, 8, z, Blocks.FARMLAND);
            b.set(18, 9, z, Blocks.WHEAT);
        }
        for (int x = 21; x < 26; x++) for (int y = 9; y < 12; y++) b.set(x, y, 24, Blocks.SPRUCE_LOG); // the wall of a cabin
        var at = b.abs(20, 8, 20);
        b.data.plants.add(Blocks.POPPY.defaultBlockState());
        b.way(Page.SEED, Op.MOW, at, 8);
        b.same(b.draftSize(), 1, "only what was picked");
        b.act(Action.CLEAR);
        b.data.plants.clear();
        b.way(Page.SEED, Op.MOW, at, 8);
        b.same(b.draftSize(), 4, "every plant, and nothing else");
        b.act(Action.CLEAR);
        b.way(Page.SEED, Op.FELL, at, 8);
        int all = b.draftSize();
        b.check(all > 60 && all < 90, "the tree with them: " + all);
        for (long k : b.drawing().keySet()) b.check(!b.level.getBlockState(BlockPos.of(k)).is(Blocks.SPRUCE_LOG) && !b.level.getBlockState(BlockPos.of(k)).is(Blocks.WHEAT), "what has an owner stays: " + BlockPos.of(k));
        b.rub(Page.SEED, at, Direction.UP, 1);
        b.same(b.draftSize(), 4, "one touch and the whole tree stands again");
        b.way(Page.SEED, Op.FELL, at, 8);
        b.same(b.draftSize(), all, "and is felled again");
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.same(b.has(Items.OAK_LOG), 5, "logs in the bag");
            b.same(b.has(Items.POPPY), 1, "and the flower");
            b.same(b.litter(), 0, "blocks on the floor");
            b.check(b.at(20, 13, 20).isAir() && b.at(18, 12, 18).isAir(), "nothing left in the air");
            b.check(b.at(22, 10, 24).is(Blocks.SPRUCE_LOG) && b.at(18, 9, 15).is(Blocks.WHEAT), "the cabin and the field");
            b.act(Action.UNDO);
            b.whenDone(() -> {
                b.check(b.at(20, 9, 20).is(Blocks.OAK_LOG) && b.at(16, 9, 20).is(Blocks.POPPY), "all of it stands again");
                b.done();
            });
        });
    }

    /** On uneven land a wall reaches the ground, a line bends to both sides, and nothing is drawn beyond what the book can hold. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_compass_minds_the_land(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> x < 20 ? 8 : 5);
        var a = b.abs(14, 9, 20);
        b.shape(runo.core.Shape.Kind.WALL, a, a.east(12), Direction.UP, 3, 1, false);
        var wall = b.drawing();
        for (int x = 14; x <= 26; x++) for (int y = x < 20 ? 9 : 6; y <= 11; y++) b.check(wall.containsKey(b.abs(x, y, 20).asLong()), "the wall has a hole at " + x + "," + y);
        b.same(wall.size(), 6 * 3 + 7 * 6, "and nothing else");
        b.act(Action.UNDO);
        for (boolean hangs : new boolean[]{false, true}) {
            var high = b.abs(8, 16, 20);
            b.shape(runo.core.Shape.Kind.LINE, high, high.east(20), Direction.WEST, 5, 1, hangs);
            b.check(b.drawing().containsKey(b.abs(18, hangs ? 11 : 21, 20).asLong()), hangs ? "a rope hangs" : "an arch rises");
            b.act(Action.UNDO);
        }
        // What is sent may be anything.
        b.shape(runo.core.Shape.Kind.BOX, a, a.offset(5000, 0, 0), Direction.UP, 3, 1, false);
        b.shape(runo.core.Shape.Kind.BOX, a, a.offset(3, 0, 3), Direction.UP, 3, 40, false);
        b.same(b.draftSize(), 0, "too far, or thicker than the rune goes");
        Grimoire.stroke(b.player, new Op(Op.Type.COMPASS, a, a.east(3), Direction.UP, 3, 1, 9999, false, null, java.util.List.of(), false), 0);
        b.check(b.draftSize() < 200, "a shape that does not exist is only the last one");
        b.done();
    }

    /** On ground it keeps the grass on top, inside an area it stays there, and it shapes a hill that nobody made yet. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_pebble_on_a_drawn_hill(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.give(Items.DIRT, 640);
        b.give(Items.COBBLESTONE, 128); // enough for the stone that shows, and not for what is buried too
        int before = b.matter();
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 6, 4);
        int hill = b.draftSize();
        var rim = b.abs(24, 14, 20);
        b.check(b.drawing().containsKey(rim.asLong()), "the edge is only drawn");
        for (int i = 0; i < 4; i++) b.op(Page.PEBBLE, rim, rim, Direction.UP, Op.POLISH, 5);
        b.check(b.draftSize() < hill, "what was drawn there is no longer: " + hill + " to " + b.draftSize());
        b.check(!b.drawing().containsKey(rim.asLong()), "and leaves no hole of air in the drawing");
        var draw = b.drawing();
        for (var e : draw.entrySet()) {
            var over = draw.get(BlockPos.of(e.getKey()).above().asLong());
            if (e.getValue().is(Blocks.GRASS_BLOCK)) b.check(over == null || over.isAir(), "grass under something at " + BlockPos.of(e.getKey()).subtract(b.abs(0, 0, 0)));
        }
        // Inside an area.
        b.select(6, 9, 6, 9, 12, 9);
        int was = b.draftSize();
        b.op(Page.PEBBLE, b.abs(8, 8, 8), b.abs(8, 8, 8), Direction.UP, Op.GROW, 5); // starts outside of it, so it is free
        b.check(b.draftSize() - was > 30, "free outside: " + (b.draftSize() - was));
        b.act(Action.UNDO);
        b.op(Page.PEBBLE, b.abs(8, 9, 8), b.abs(8, 9, 8), Direction.DOWN, Op.GROW, 5);
        for (long k : b.drawing().keySet()) {
            var p = BlockPos.of(k).subtract(b.abs(0, 0, 0));
            b.check(p.getX() >= 14 || p.getX() >= 6 && p.getX() <= 9 && p.getZ() >= 6 && p.getZ() <= 9 && p.getY() >= 8, "outside of the area: " + p);
        }
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.matter(), before, "earth in the world");
            b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
            b.check(b.top(20, 20) > 11 && b.at(20, b.top(20, 20), 20).is(Blocks.GRASS_BLOCK), "grass on top of the hill: " + b.top(20, 20) + " " + b.at(20, b.top(20, 20), 20));
            b.check(b.draftSize() == 0, "draft left: " + b.leftovers());
            b.done();
        });
    }

    /** Out of a block, the work waits. With others in its place it goes on by itself, as the same work: one step back takes all of it, and gives back all that was paid. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_stopped_work_goes_on_with_other_blocks(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.give(Items.DIRT, 40);
        b.give(Items.COBBLESTONE, 64); // the hill stands on some
        b.give(Items.OAK_PLANKS, 640);
        var before = b.snapshot();
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 5, 4);
        int asked = b.draftSize(), loose = b.data.drafts[0].map.loose.size();
        b.check(loose > 20, "some are buried: " + loose);
        var planks = Blocks.OAK_PLANKS.defaultBlockState();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(b.draftSize() > 0 && b.draftSize() < asked, "it stops half way: " + b.draftSize() + " of " + asked);
            b.same(b.has(Items.OAK_PLANKS), 640, "and takes nothing else without asking");
            b.same(b.queue().size(), 1, "it waits in the queue");
            var job = b.queue().get(0);
            b.check(job.aside && job.status == Job.Status.NO_MATERIAL, "and says for what: " + job.status + " " + job.missing);
            for (var from : job.todo.map.cells.values().stream().map(BlockBehaviour.BlockStateBase::getBlock).distinct().toList()) {
                Grimoire.swap(b.player, job.id, false, from, planks);
                b.check(!b.busy(), "what is buried is still missing, so it waits");
            }
            b.act(Action.UNDO);
            b.act(Action.REDO);
            b.check(!b.busy(), "a choice taken back and made again is no reason to begin");
            Grimoire.swap(b.player, job.id, true, Blocks.AIR, planks);
            b.check(b.busy(), "nothing is missing any more: it goes on by itself");
            b.check(job.total == asked && job.placed > 0, "it is the same work: " + job.placed + " of " + job.total);
            b.whenDone(() -> {
                b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
                b.check(b.at(20, 13, 20).is(Blocks.OAK_PLANKS), "the top is of planks: " + b.at(20, 13, 20));
                b.same(b.data.undo.size(), 1, "one work to take back");
                b.act(Action.UNDO);
                b.whenDone(() -> {
                    b.same(b.snapshot(), before, "the land as it was");
                    b.same(b.has(Items.OAK_PLANKS), 640, "all the planks are back");
                    b.same(b.has(Items.DIRT) + b.has(Items.COBBLESTONE), 104, "and all the earth and rock");
                    b.same(b.litter(), 0, "nothing on the floor");
                    b.done();
                });
            });
        });
    }

    /** With an empty bag, what goes back waits for what is still to be broken: the earth of the hollow is in the hill, under a coat of planks. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void undoing_waits_for_what_is_to_come(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.give(Items.OAK_PLANKS, 256);
        b.give(Items.DIRT, 512);
        b.give(Items.COBBLESTONE, 128);
        var before = b.snapshot();
        b.op(Page.WELL, b.abs(14, 8, 14), b.abs(14, 8, 14), Direction.UP, 2, 3);
        int hollow = b.draftSize();
        b.op(Page.SPROUT, b.abs(26, 8, 26), b.abs(26, 8, 26), Direction.UP, 6, 5);
        Grimoire.swap(b.player, null, false, Blocks.GRASS_BLOCK, Blocks.OAK_PLANKS.defaultBlockState());
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
            for (int i = 1; i < 36; i++) if (!b.player.getInventory().getItem(i).is(Items.OAK_PLANKS)) b.player.getInventory().setItem(i, net.minecraft.world.item.ItemStack.EMPTY);
            b.act(Action.UNDO);
            b.whenDone(() -> {
                int off = 0;
                for (var at : before.keySet()) if (b.at(at.getX(), at.getY(), at.getZ()).isAir()) off++;
                b.same(off, 0, "holes that are left, of " + hollow + ", with " + b.has(Items.DIRT) + " of dirt in the bag");
                b.done();
            });
        });
    }

    /** It is also the same work when the key makes it try again, with more of the block, and after it was cancelled; but not when something else was drawn, or when what was done is taken back. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_stopped_work_is_forgotten_by_what_is_drawn(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.give(Items.DIRT, 40);
        b.give(Items.COBBLESTONE, 64);
        var before = b.snapshot();
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 5, 4);
        int asked = b.draftSize();
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(b.queue().size() == 1 && b.queue().get(0).aside, "it stopped");
            b.give(Items.DIRT, 20);
            b.act(Action.EXECUTE);
            b.check(b.busy(), "the key makes it try again");
            b.whenDone(() -> {
                b.check(b.queue().size() == 1 && b.queue().get(0).total == asked, "and stopped again, as the same work");
                b.act(Action.UNDO);
                b.same(b.queue().size(), 1, "it is half done: it is cancelled first");
                b.act(Action.CANCEL);
                b.check(b.queue().isEmpty() && b.halt() != null && b.halt().rest() == b.data.drafts[0], "what is left is a drawing again");
                b.same(b.halt().done(), (asked - b.draftSize()) * 100 / asked, "how far it was");
                b.same(b.data.undo.size(), 1, "one work to take back");
                b.act(Action.UNDO);
                b.check(b.halt() == null, "it is being taken back: there is nothing to go on with");
                b.whenDone(() -> {
                    b.same(b.snapshot(), before, "the land as it was");
                    b.same(b.has(Items.DIRT) + b.has(Items.COBBLESTONE), 124, "with all the earth and rock");
                    b.act(Action.CLEAR);
                    b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 5, 4);
                    b.act(Action.EXECUTE);
                    b.whenDone(() -> {
                        b.act(Action.CANCEL);
                        b.check(b.halt() != null, "stopped a third time");
                        b.op(Page.WELL, b.abs(12, 8, 12), b.abs(12, 8, 12), Direction.UP, 2, 1);
                        b.check(b.halt() == null, "it is another drawing now");
                        b.give(Items.OAK_PLANKS, 640);
                        for (var from : b.drawing().values().stream().filter(s -> !s.isAir()).map(BlockBehaviour.BlockStateBase::getBlock).distinct().toList()) Grimoire.swap(b.player, null, false, from, Blocks.OAK_PLANKS.defaultBlockState());
                        Grimoire.swap(b.player, null, true, Blocks.AIR, Blocks.OAK_PLANKS.defaultBlockState());
                        b.check(!b.busy(), "and it does not begin before it is told to");
                        b.done();
                    });
                });
            });
        });
    }

    /** Which blocks a drawing asks for can be changed afterwards, line by line, and the new ones are what is paid. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void blocks_of_a_drawing_are_changed(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        b.give(Items.OAK_PLANKS, 640);
        b.give(Items.DIRT, 512);
        b.give(Items.COBBLESTONE, 128); // the hill stands on some
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 5, 4);
        var first = b.drawing();
        int loose = b.data.drafts[0].map.loose.size();
        b.check(loose > 20 && loose < first.size(), "some are buried: " + loose + " of " + first.size());
        var planks = Blocks.OAK_PLANKS.defaultBlockState();
        // Only the grass of the line of dirt.
        long grass = first.values().stream().filter(s -> s.is(Blocks.GRASS_BLOCK)).count(), dirt = first.entrySet().stream().filter(e -> e.getValue().is(Blocks.DIRT) && !b.data.drafts[0].map.loose.contains(e.getKey().longValue())).count();
        b.check(grass > 10 && dirt > 10, "both are seen: " + grass + ", " + dirt);
        Grimoire.swap(b.player, null, false, Blocks.GRASS_BLOCK, planks);
        b.same(b.drawing().values().stream().filter(planks::equals).count(), grass, "grass for planks");
        b.same(b.drawing().size(), first.size(), "nothing else is drawn");
        Grimoire.swap(b.player, null, false, Blocks.DIRT, planks);
        b.same(b.drawing().values().stream().filter(planks::equals).count(), grass + dirt, "and dirt for planks");
        b.same(b.data.drafts[0].map.loose.size(), loose, "what is buried is still whatever there is");
        b.act(Action.UNDO);
        b.act(Action.UNDO);
        b.same(b.drawing(), first, "two steps back");
        b.act(Action.REDO);
        b.act(Action.REDO);
        // What cannot be: nothing happens.
        var now = b.drawing();
        for (var no : new Block[]{Blocks.BEDROCK, Blocks.CHEST, Blocks.WATER, Blocks.OAK_DOOR, Blocks.TORCH, Blocks.AIR, Blocks.SPAWNER}) Grimoire.swap(b.player, null, false, Blocks.OAK_PLANKS, no.defaultBlockState());
        b.same(b.drawing(), now, "what cannot be asked for");
        // Turned as the old one was.
        var stairs = Choice.dress(Blocks.STONE_BRICK_STAIRS.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.WEST).setValue(StairBlock.HALF, Half.TOP));
        b.check(stairs.getValue(StairBlock.FACING) == Direction.WEST && stairs.getValue(StairBlock.HALF) == Half.TOP, "stairs keep their way: " + stairs);
        b.check(Choice.dress(Blocks.OAK_LEAVES.defaultBlockState(), planks).getValue(LeavesBlock.PERSISTENT), "leaves that do not fall");
        b.check(Choice.fits(Blocks.BIRCH_DOOR.defaultBlockState(), Blocks.OAK_DOOR.defaultBlockState()), "a door for a door");
        int had = b.has(Items.OAK_PLANKS), cut = Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player).cuts;
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "draft left: " + b.leftovers());
            b.same(had - b.has(Items.OAK_PLANKS), (int) (grass + dirt), "planks paid");
            b.same(b.has(Items.DIRT) + b.has(Items.COBBLESTONE), 640 - (first.size() - (int) (grass + dirt)) + cut, "and earth for the rest");
            b.check(b.at(20, 13, 20).is(Blocks.OAK_PLANKS) && b.at(16, 11, 20).is(Blocks.OAK_PLANKS), "top and side: " + b.at(20, 13, 20) + ", " + b.at(16, 11, 20));
            b.check(b.draftSize() == 0, "draft left: " + b.leftovers());
            b.done();
        });
    }

    /** The buried part may become something in particular, and a drawing that is nearly as big as the book allows can still be changed. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_big_drawing_is_changed_too(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.flat(8);
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 9, 15);
        int all = b.draftSize(), loose = b.data.drafts[0].map.loose.size();
        b.check(loose > 4096 && all <= 8192 && all + loose > 8192, "big: " + all + ", " + loose);
        Grimoire.swap(b.player, null, true, Blocks.AIR, Blocks.SANDSTONE.defaultBlockState());
        b.same(b.drawing().values().stream().filter(s -> s.is(Blocks.SANDSTONE)).count(), (long) loose, "all that was buried");
        b.same(b.draftSize(), all, "size");
        b.check(b.data.drafts[0].map.loose.isEmpty(), "and is no longer just any block");
        var line = Bill.of(b.level, b.data.drafts[0], b.data.rack(), b.player);
        b.check(line.fills == all, "the bill counts them all: " + line.fills);
        b.done();
    }

    /** The moss takes what is seen, also when it is only drawn, and the leaf puts in what is nowhere around. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_moss_takes_what_is_drawn(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        b.op(Page.SPROUT, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 3, 3);
        Grimoire.swap(b.player, null, false, Blocks.GRASS_BLOCK, Blocks.BRICKS.defaultBlockState());
        b.page(Page.MOSS);
        Grimoire.point(b.player, Use.PICK, b.abs(20, 11, 20), Direction.UP, 0);
        b.same(b.data.palette, java.util.List.of(Blocks.BRICKS.defaultBlockState()), "picked from the drawing");
        b.page(Page.PLAIN);
        Grimoire.pick(b.player, Blocks.PRISMARINE.defaultBlockState());
        b.same(b.data.palette.size(), 2, "chosen in the leaf, whatever is in the hand");
        Grimoire.pick(b.player, Blocks.BRICKS.defaultBlockState());
        b.same(b.data.palette, java.util.List.of(Blocks.PRISMARINE.defaultBlockState()), "and taken out again");
        Grimoire.pick(b.player, Blocks.BEDROCK.defaultBlockState());
        Grimoire.pick(b.player, Blocks.CHEST.defaultBlockState());
        b.same(b.data.palette.size(), 1, "not just anything");
        b.done();
    }

    @GameTest(template = T, timeoutTicks = LONG)
    public static void hourglasses_hurry_the_work(GameTestHelper t) {
        var b = new Bench(t, 0);
        b.goodTools();
        b.flat(8);
        var slow = Grimoire.worker(b.player, false).tempo();
        b.same(slow.placing(), (double) Config.PLACING[0].get(), "without any");
        // The same hill, and then the same hole, made with ten of them and without: they build, and it is the tools that break.
        int[] took = new int[4];
        for (int n = 0; n < 4; n++) {
            for (int i = 3; i < Rack.SLOTS; i++) b.data.tools.setStackInSlot(i, n % 2 == 1 ? ItemStack.EMPTY : new ItemStack(ModRegistry.HOURGLASS.get(), Rack.GLASSES));
            var tempo = Grimoire.worker(b.player, false).tempo();
            if (n == 0) b.check(Math.abs(tempo.placing() - slow.placing() * Config.haste(10)) < 0.01 && tempo.cutting() == slow.cutting(), "with ten: " + tempo);
            if (n < 2) b.give(Items.DIRT, 512);
            int x = 10 + 18 * (n % 2);
            if (n < 2) b.op(Page.SPROUT, b.abs(x, 8, 10), b.abs(x, 8, 10), Direction.UP, 4, 3);
            else {
                b.data.drafts[0] = new Draft(b.level.dimension()); // not with the rune: it puts the grass back at the bottom, and that is building
                for (int i = 0; i < 180; i++) b.data.drafts[0].map.put(b.abs(x - 3 + i % 6, 8 - i / 36, 25 + i / 6 % 6).asLong(), BlockMap.AIR, false);
            }
            var job = new Job(b.player.getUUID(), "runo", null, b.data.drafts[0], false, java.util.Map.of());
            b.data.drafts[0] = null;
            while (!job.isDone() && took[n] < 2000) {
                job.tick(Grimoire.worker(b.player, false));
                took[n]++;
            }
            b.check(job.isDone(), "it ends: " + job.status);
        }
        b.check(took[1] > took[0] * 2.5, "it takes much less to build: " + took[0] + " against " + took[1] + " ticks");
        b.check(Math.abs(took[2] - took[3]) < 3, "and as long to dig: " + took[2] + " against " + took[3]);
        b.done();
    }

    // ---- monolith, nest, story

    @GameTest(template = T, timeoutTicks = LONG)
    public static void monolith_works_alone(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 8 + Bench.bump(x, z, 26, 26, 24, 7));
        b.level.setBlock(b.abs(8, 9, 8), ModRegistry.MONOLITH.get().defaultBlockState(), 3);
        ModRegistry.MONOLITH.get().setPlacedBy(b.level, b.abs(8, 9, 8), ModRegistry.MONOLITH.get().defaultBlockState(), null, ItemStack.EMPTY);
        b.set(9, 9, 8, Blocks.CHEST);
        b.set(7, 9, 8, Blocks.CHEST);
        var m = (runo.block.MonolithBlockEntity) b.level.getBlockEntity(b.abs(8, 9, 8));
        m.setEnergy(1_000_000);
        b.op(Page.PLAIN, b.abs(26, 8, 26), b.abs(26, 8, 26), Direction.UP, 0, 8);
        int cuts = b.draftSize();
        b.check(Grimoire.deliver(b.player, m), "it takes the draft");
        b.same(b.draftSize(), 0, "which leaves the book");
        b.leave(); // the owner logs out
        t.succeedWhen(() -> {
            if (Works.of(b.level.getServer()).byMonolith(b.level, b.abs(8, 9, 8)) != null) throw new net.minecraft.gametest.framework.GameTestAssertException("still working");
            b.same(b.top(26, 26), 8, "the hill is flat");
            int stored = 0;
            for (int x : new int[]{7, 9}) for (int i = 0; i < 27; i++) stored += ((ChestBlockEntity) b.level.getBlockEntity(b.abs(x, 9, 8))).getItem(i).getCount();
            b.check(stored > cuts / 2, "the earth is in the chests: " + stored + " of " + cuts);
            b.check(m.energy() < 1_000_000, "energy was spent");
        });
    }

    static runo.block.MonolithBlockEntity monolith(Bench b, int x, int y, int z) {
        b.level.setBlock(b.abs(x, y, z), ModRegistry.MONOLITH.get().defaultBlockState(), 3);
        ModRegistry.MONOLITH.get().setPlacedBy(b.level, b.abs(x, y, z), ModRegistry.MONOLITH.get().defaultBlockState(), null, ItemStack.EMPTY);
        return (runo.block.MonolithBlockEntity) b.level.getBlockEntity(b.abs(x, y, z));
    }

    /** A great work comes in pieces: each waits for the one before it, and none is lost when the stone is broken. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_monolith_does_one_after_the_other(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        var m = monolith(b, 20, 9, 20);
        b.set(20, 11, 21, Blocks.CHEST); // beside the top of it, which counts as much as its foot
        var chest = (ChestBlockEntity) b.level.getBlockEntity(b.abs(20, 11, 21));
        int[][] at = {{8, 8}, {30, 8}, {8, 30}, {30, 30}};
        int[] cells = new int[4];
        for (int i = 0; i < 4; i++) {
            b.op(Page.WELL, b.abs(at[i][0], 8, at[i][1]), b.abs(at[i][0], 8, at[i][1]), Direction.UP, 2, 3);
            cells[i] = b.draftSize();
            b.check(cells[i] > 0 && Grimoire.deliver(b.player, m), "it takes draft " + i);
        }
        var works = Works.of(b.level.getServer());
        b.same(works.waiting(b.level, m.getBlockPos()), 4, "drafts it holds");
        b.same(m.waiting(), 3, "drafts that wait");
        t.startSequence().thenIdle(40).thenExecute(() -> {
            b.same(b.top(8, 8), 8, "without energy nothing moves");
            m.setEnergy(1_000_000);
        }).thenWaitUntil(() -> {
            if (works.waiting(b.level, m.getBlockPos()) > 3) throw new net.minecraft.gametest.framework.GameTestAssertException("the first one still");
        }).thenExecute(() -> {
            b.same(b.top(8, 8), 6, "the first is dug");
            b.same(b.top(8, 30), 8, "the third has not begun");
            b.check(!chest.isEmpty(), "the earth is in the chest");
            m.setEnergy(0);
            b.level.destroyBlock(m.getBlockPos(), false);
            b.same(works.waiting(b.level, b.abs(20, 9, 20)), 0, "no stone, no work");
            int kept = b.data.spare.size();
            for (var d : b.data.drafts) if (d != null && !d.isEmpty()) kept++;
            b.same(kept, 3, "every draft came back");
            b.same(b.data.spare.size(), 1, "one waits for a place");
            var again = BookData.load(b.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK), b.data.save(), () -> {});
            b.same(again.spare.size(), 1, "and is saved");
            b.act(Action.FORGET, 0);
            Grimoire.tick(b.player); // nobody plays this one, so its ticks are ours to give
            b.check(b.data.spare.isEmpty() && b.data.drafts[0] != null && !b.data.drafts[0].isEmpty(), "it took the place that was free");
            b.done();
        });
    }

    /** A chest anywhere near, by the Link: the stone is tied where the book is, says what it reaches, and is let go the same way. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_monolith_is_tied_with_the_link(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(8);
        var m = monolith(b, 8, 9, 8);
        m.setEnergy(1_000_000);
        b.set(30, 9, 30, Blocks.CHEST);
        var chest = (ChestBlockEntity) b.level.getBlockEntity(b.abs(30, 9, 30));
        b.page(Page.PLAIN);
        b.check(!Grimoire.tie(b.player, m), "another page does not tie it");
        b.page(Page.LINK);
        b.check(Grimoire.tie(b.player, m) && m.link() == null, "a book tied to nothing ties nothing");
        b.data.link = net.minecraft.core.GlobalPos.of(b.level.dimension(), chest.getBlockPos());
        b.same(m.supply(b.player), 0, "before");
        b.check(Grimoire.tie(b.player, m) && b.data.link.equals(m.link()), "tied");
        b.same(m.supply(b.player), 1, "a chest, on its screen");
        Grimoire.tie(b.player, m);
        b.check(m.link() == null, "and let go");
        Grimoire.tie(b.player, m);
        b.data.link = null;
        b.op(Page.WELL, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 2, 3);
        b.check(Grimoire.deliver(b.player, m), "it takes a draft");
        b.check(m.link() != null, "and keeps its own tie");
        t.succeedWhen(() -> {
            if (Works.of(b.level.getServer()).byMonolith(b.level, m.getBlockPos()) != null) throw new net.minecraft.gametest.framework.GameTestAssertException("still working");
            b.check(!chest.isEmpty(), "the earth went to the far chest");
            b.leave();
        });
    }

    /** To tie a chest is to have the hand in it: land with an owner says no from afar as it does from near, and so does a chest under a lock. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void the_link_asks_who_the_chest_is_of(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        b.set(30, 9, 30, Blocks.CHEST);
        var at = b.abs(30, 9, 30);
        var m = monolith(b, 34, 9, 30);
        b.page(Page.LINK);
        Runnable link = () -> Grimoire.point(b.player, runo.net.ToServer.Use.LINK, at, Direction.UP, 0);
        java.util.function.Consumer<net.minecraftforge.event.entity.player.PlayerInteractEvent.RightClickBlock> no = e -> {
            if (e.getEntity() == b.player) e.setCanceled(true);
        };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(no);
        try {
            link.run();
            b.check(b.data.link == null, "somebody else's chest was tied");
        } finally {
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(no);
        }
        var tag = new net.minecraft.nbt.CompoundTag();
        tag.putString("Lock", "key");
        b.level.getBlockEntity(at).load(tag);
        link.run();
        b.check(b.data.link == null, "a chest under a lock was tied");
        b.level.getBlockEntity(at).load(new net.minecraft.nbt.CompoundTag());
        link.run();
        b.check(b.data.link != null && b.data.link.pos().equals(at), "one's own chest is tied");
        // From farther than the hand goes the stone is tied as well, by any of its parts.
        Grimoire.point(b.player, runo.net.ToServer.Use.LINK, m.getBlockPos().above(2), Direction.UP, 0);
        b.check(b.data.link.equals(m.link()), "the stone is tied from afar");
        Grimoire.point(b.player, runo.net.ToServer.Use.LINK, m.getBlockPos(), Direction.UP, 0);
        b.check(m.link() == null, "and let go");
        b.done();
    }

    /** The button that picks blocks: from the bag, or a stack out of the base, and never out of nothing. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_block_for_the_hand(GameTestHelper t) {
        var b = new Bench(t);
        b.flat(8);
        b.set(20, 9, 20, Blocks.BRICKS);
        b.set(22, 9, 20, Blocks.OBSIDIAN);
        b.set(30, 9, 30, Blocks.CHEST);
        var chest = (ChestBlockEntity) b.level.getBlockEntity(b.abs(30, 9, 30));
        chest.setItem(0, new ItemStack(Items.BRICKS, 50));
        chest.setItem(1, new ItemStack(Items.BRICKS, 50));
        java.util.function.Consumer<BlockPos> grab = p -> Grimoire.point(b.player, runo.net.ToServer.Use.GRAB, p, Direction.UP, 0);
        b.page(Page.PLAIN);
        grab.accept(b.abs(20, 9, 20));
        b.same(b.has(Items.BRICKS), 0, "nothing comes out of a chest the book is not tied to");
        b.check(b.data.current() == Page.PLAIN, "and the tool stays in the hand");
        b.data.link = net.minecraft.core.GlobalPos.of(b.level.dimension(), chest.getBlockPos());
        grab.accept(b.abs(20, 9, 20));
        b.same(b.has(Items.BRICKS), 64, "a stack from the base");
        b.same(chest.countItem(Items.BRICKS), 36, "left in the chest");
        b.check(b.player.getMainHandItem().is(Items.BRICKS), "in the hand: " + b.player.getMainHandItem());
        b.check(b.data.current() == null && b.data.open, "the tool makes room, and the book stays open");
        grab.accept(b.abs(20, 9, 20));
        b.same(b.has(Items.BRICKS), 64, "what is there already is not brought again");
        grab.accept(b.abs(22, 9, 20));
        b.check(b.player.getMainHandItem().is(Items.BRICKS), "nobody has obsidian");
        b.give(Items.DIRT, 5);
        grab.accept(b.abs(12, 8, 12));
        b.check(b.player.getMainHandItem().is(Items.DIRT), "grass that nobody has is earth: " + b.player.getMainHandItem());
        b.act(Action.PAGE, b.data.page);
        b.check(b.data.current() == Page.PLAIN, "the same page brings the rune back");
        // From what is only drawn, and with a full bag.
        b.op(Page.PLAIN, b.abs(8, 11, 8), b.abs(8, 11, 8), Direction.UP, 0, 2);
        var top = b.abs(8, 11, 8);
        b.data.drafts[0].map.put(top.asLong(), Blocks.BRICKS.defaultBlockState(), false);
        grab.accept(top);
        b.check(b.player.getMainHandItem().is(Items.BRICKS), "from the drawing: " + b.player.getMainHandItem());
        for (int i = 0; i < 36; i++) if (b.player.getInventory().getItem(i).is(Items.BRICKS) || b.player.getInventory().getItem(i).isEmpty()) b.player.getInventory().setItem(i, new ItemStack(Items.STICK, 64));
        grab.accept(top);
        b.same(chest.countItem(Items.BRICKS), 36, "with no room nothing leaves the base");
        b.done();
    }

    /** A book written when it had room for fourteen pages. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void an_older_book_keeps_its_pages(GameTestHelper t) {
        var b = new Bench(t);
        var old = b.data.save();
        old.getCompound("pages").putInt("Size", 14);
        var d = BookData.load(b.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK), old, () -> {});
        b.same(d.pages.getSlots(), BookData.PAGES, "room");
        for (int i = 0; i < 12; i++) b.check(Page.of(d.pages.getStackInSlot(i)) == Page.values()[i], "page " + i);
        b.act(Action.PAGE, 11);
        b.same(b.data.page, 11, "any of them can be opened");
        b.act(Action.PAGE, BookData.PAGES);
        b.same(b.data.page, 11, "but not one that is not there");
        // What an access point of Applied writes on the book, or on its Link.
        var there = net.minecraft.core.GlobalPos.of(b.level.dimension(), b.abs(3, 3, 3));
        BookData.write(b.book, there);
        Grimoire.tick(b.player);
        b.check(there.equals(b.data.link), "the book takes it over");
        var link = new ItemStack(ModRegistry.PAGES.get(Page.LINK).get());
        var here = net.minecraft.core.GlobalPos.of(b.level.dimension(), b.abs(4, 4, 4));
        BookData.write(link, here);
        for (int i = 0; i < BookData.PAGES; i++) if (Page.of(b.data.pages.getStackInSlot(i)) == Page.LINK) b.data.pages.setStackInSlot(i, link);
        b.check(here.equals(b.data.link) && !link.hasTag(), "and from the page as well");
        b.done();
    }

    @GameTest(template = T, timeoutTicks = 200)
    public static void telurite_can_be_farmed(GameTestHelper t) {
        var b = new Bench(t);
        b.set(10, 5, 10, ModRegistry.NEST.get());
        var at = b.abs(10, 5, 10);
        for (int i = 0; i < 4000; i++) b.level.getBlockState(at).randomTick(b.level, at, b.level.random);
        int full = 0, shards = 0;
        for (var d : Direction.values()) if (b.level.getBlockState(at.relative(d)).is(ModRegistry.BUDS[3].get())) {
            full++;
            for (var s : Block.getDrops(b.level.getBlockState(at.relative(d)), b.level, at.relative(d), null)) if (s.is(ModRegistry.SHARD.get())) shards += s.getCount();
        }
        b.same(full, 6, "clusters grown");
        b.check(shards >= 6, "without a tool, as a machine would: " + shards);
        int found = 0;
        for (int i = 0; i < 4000; i++) for (var s : Block.getDrops(Blocks.AMETHYST_CLUSTER.defaultBlockState(), b.level, at, null)) if (s.is(ModRegistry.SHARD.get())) found++;
        b.check(found > 380 && found < 620, "about one amethyst cluster in eight: " + found + " of 4000");
        int plain = shards(b, at, ModRegistry.BUDS[3].get(), 0), lucky = shards(b, at, ModRegistry.BUDS[3].get(), 3);
        b.check(lucky > plain * 1.8 && lucky < plain * 2.6, "Fortune III on telurite: " + plain + " to " + lucky);
        int two = shards(b, at, Blocks.AMETHYST_CLUSTER, 2), three = shards(b, at, Blocks.AMETHYST_CLUSTER, 3), ten = shards(b, at, Blocks.AMETHYST_CLUSTER, 20);
        b.check(two > 850 && two < 1150, "Fortune II on amethyst, one in four: " + two + " of 4000");
        b.check(three > 1100 && three < 1400, "Fortune III on amethyst, five in sixteen: " + three + " of 4000");
        b.check(ten > 5200 && ten < 5800, "past certain, the rest is for another shard: " + ten + " of 4000");
        b.done();
    }

    private static int shards(Bench b, BlockPos at, Block of, int fortune) {
        var pick = new ItemStack(Items.IRON_PICKAXE);
        if (fortune > 0) pick.enchant(net.minecraft.world.item.enchantment.Enchantments.BLOCK_FORTUNE, fortune);
        int n = 0;
        for (int i = 0; i < 4000; i++) for (var s : Block.getDrops(of.defaultBlockState(), b.level, at, null, b.player, pick)) if (s.is(ModRegistry.SHARD.get())) n += s.getCount();
        return n;
    }

    /** What a machine about crystals asks before it does anything: is it one of ours, and does it take a hurried tick. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void machines_know_the_nest(GameTestHelper t) {
        java.util.function.Function<String, net.minecraft.tags.TagKey<Block>> tag = n -> net.minecraft.tags.BlockTags.create(net.minecraft.resources.ResourceLocation.tryParse(n));
        var nest = ModRegistry.NEST.get().defaultBlockState();
        t.assertTrue(nest.isRandomlyTicking(), "it answers to random ticks");
        t.assertTrue(nest.is(tag.apply("forge:budding")) && nest.is(tag.apply("ae2:growth_acceleratable")), "accelerators know it");
        for (int i = 0; i < 4; i++) t.assertTrue(ModRegistry.BUDS[i].get().defaultBlockState().is(tag.apply(i < 3 ? "forge:buds" : "forge:clusters")), "harvesters know what is grown: " + i);
        t.succeed();
    }

    /** The stake goes around what was built, and around one tree of many. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_stake_knows_a_building(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 8);
        for (int x = 6; x <= 12; x++) for (int z = 6; z <= 11; z++) for (int y = 9; y <= 12; y++) if (x == 6 || x == 12 || z == 6 || z == 11 || y == 12) b.set(x, y, z, Blocks.OAK_PLANKS);
        for (int x = 7; x <= 11; x++) b.set(x, 13, 8, Blocks.STONE_BRICK_SLAB);
        b.set(5, 9, 5, Blocks.LANTERN); // it only touches the house by an edge
        for (int[] at : new int[][]{{20, 20}, {23, 20}}) { // two trees with their leaves in each other
            for (int y = 9; y <= 13; y++) b.set(at[0], y, at[1], Blocks.OAK_LOG);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = 12; y <= 14; y++) {
                int far = Math.abs(x) + Math.abs(z) + Math.max(0, y - 13);
                var p = b.abs(at[0] + x, y, at[1] + z);
                var s = Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, Math.max(1, far));
                var was = b.level.getBlockState(p);
                if (was.isAir() || was.is(Blocks.OAK_LEAVES) && was.getValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE) > far) b.level.setBlock(p, s, 2 | 16);
            }
        }
        var v = new View(b.level, null);
        java.util.function.BiConsumer<BlockPos, int[]> is = (at, want) -> {
            var got = Whole.of(v, at, 31);
            var low = b.abs(want[0], want[1], want[2]);
            var high = b.abs(want[3], want[4], want[5]);
            b.check(got != null && got.equals(net.minecraft.world.level.levelgen.structure.BoundingBox.fromCorners(low, high)), "around " + at.subtract(b.abs(0, 0, 0)) + ": " + got + ", and not " + low + " to " + high);
        };
        is.accept(b.abs(6, 10, 8), new int[]{5, 9, 5, 12, 13, 11});
        is.accept(b.abs(5, 9, 5), new int[]{5, 9, 5, 12, 13, 11});
        b.check(Whole.of(v, b.abs(15, 8, 15), 31) == null, "the land is nobody's work");
        for (var at : List.of(b.abs(20, 10, 20), b.abs(18, 12, 20))) {
            var tree = Whole.of(v, at, 31);
            b.check(tree != null && tree.minX() == b.abs(18, 0, 0).getX() && tree.maxX() < b.abs(23, 0, 0).getX() && tree.minY() == b.abs(0, 9, 0).getY() && tree.maxY() == b.abs(0, 14, 0).getY(), "one tree of the two: " + tree);
        }
        b.done();
    }

    /** A geode like any other, then the luck of the world on it. */
    @GameTest(template = T, timeoutTicks = 200, batch = "geode")
    public static void a_geode_may_have_a_golden_heart(GameTestHelper t) {
        var b = new Bench(t);
        var features = b.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE);
        var gen = b.level.getChunkSource().getGenerator();
        var middle = b.abs(15, 9, 15);
        for (int seed = 5; seed < 45 && (count(b, Blocks.AMETHYST_CLUSTER) == 0 || count(b, Blocks.BUDDING_AMETHYST) < 4); seed++) { // now and then one has nothing that is fully grown: the world has a say in it
            for (var p : BlockPos.betweenClosed(b.abs(0, 0, 0), b.abs(Bench.SIZE - 1, Bench.HIGH - 1, Bench.SIZE - 1))) b.level.setBlock(p, Blocks.STONE.defaultBlockState(), 2);
            features.getOrThrow(net.minecraft.data.worldgen.features.CaveFeatures.AMETHYST_GEODE).place(b.level, gen, net.minecraft.util.RandomSource.create(seed), middle);
        }
        b.check(count(b, Blocks.BUDDING_AMETHYST) > 0, "a geode");
        var ours = features.get(runo.Runo.id("telurite_nest"));
        double usual = runo.Config.NEST_CHANCE.get();
        int hearts = count(b, Blocks.BUDDING_AMETHYST), full = count(b, Blocks.AMETHYST_CLUSTER);
        try {
            runo.Config.NEST_CHANCE.set(0d);
            b.check(!ours.place(b.level, gen, b.level.random, middle) && count(b, ModRegistry.NEST.get()) == 0, "never, when told so");
            boolean any = false;
            for (double chance = 0.05; !any && chance < 1; chance += 0.05) { // the luck of a heart comes from where it is, and this place may have little of it
                runo.Config.NEST_CHANCE.set(chance);
                any = ours.place(b.level, gen, b.level.random, middle);
            }
            b.check(any, "some of them");
            int some = count(b, ModRegistry.NEST.get());
            b.check(some > 0 && some < hearts, some + " of " + hearts);
            ours.place(b.level, gen, b.level.random, middle.offset(16, 0, 0));
            b.same(count(b, ModRegistry.NEST.get()), some, "nests, after the chunk beside it had its turn");
            runo.Config.NEST_CHANCE.set(1d);
            ours.place(b.level, gen, b.level.random, middle);
        } finally {
            runo.Config.NEST_CHANCE.set(usual);
        }
        b.same(count(b, ModRegistry.NEST.get()), hearts, "nests, when it is certain");
        b.same(count(b, Blocks.BUDDING_AMETHYST), 0, "budding amethyst left");
        b.check(full > 0 && count(b, ModRegistry.BUDS[3].get()) == full && count(b, Blocks.AMETHYST_CLUSTER) == 0, "what grew on them is telurite of the same age: " + full);
        b.done();
    }

    private static int count(Bench b, Block of) {
        int n = 0;
        for (var p : BlockPos.betweenClosed(b.abs(0, 0, 0), b.abs(Bench.SIZE - 1, Bench.HIGH - 1, Bench.SIZE - 1))) if (b.level.getBlockState(p).is(of)) n++;
        return n;
    }

    @GameTest(template = T, timeoutTicks = 100)
    public static void every_recipe_loads(GameTestHelper t) {
        var level = t.getLevel();
        for (var i : net.minecraftforge.registries.ForgeRegistries.ITEMS.getEntries()) {
            if (!i.getKey().location().getNamespace().equals("runo") || i.getValue().toString().contains("bud") || i.getValue().toString().contains("cluster")) continue;
            boolean made = level.getRecipeManager().getRecipes().stream().anyMatch(r -> r.getResultItem(level.registryAccess()).is(i.getValue()));
            if (!made) throw new net.minecraft.gametest.framework.GameTestAssertException("no recipe for " + i.getKey().location());
        }
        for (var name : new String[]{"apprentice", "root", "book_awake", "listen", "first_rune", "first_draft", "first_work", "nest", "remembered", "linked", "monolith", "delivered", "heart", "debt_settled"})
            if (level.getServer().getAdvancements().getAdvancement(runo.Runo.id(name)) == null) throw new net.minecraft.gametest.framework.GameTestAssertException("no advancement " + name);
        t.succeed();
    }

    /** The mix by height, by slope, and in place of one kind of block only; asked for with what the book itself would work out. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void moss_knows_where_each_block_belongs(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 7 + 14 * Math.exp(-((x - 20) * (x - 20) + (z - 20) * (z - 20)) / 60.0));
        b.data.palette.addAll(java.util.List.of(Blocks.MOSS_BLOCK.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.SNOW_BLOCK.defaultBlockState()));
        b.select(4, 4, 4, 36, 24, 36);
        b.page(Page.MOSS);
        var at = b.abs(20, b.top(20, 20), 20);
        var range = Op.range(new View(b.level, null), at, b.data.selection);
        b.same(range[1] - range[0], b.top(20, 20) - b.top(4, 4), "from the foot to the top");
        var found = Op.range(new View(b.level, null), b.abs(16, b.top(16, 18), 18), null); // the foot may be further down, on the land of another test
        b.check(found[1] == range[1] && found[0] <= range[0], "found from the side of the hill, too: " + java.util.Arrays.toString(found));
        Grimoire.stroke(b.player, new Op(Op.Type.MOSS, at, at.atY(range[0]), Direction.UP, range[1] - range[0], 3, Op.BY_HEIGHT, false, b.data.selection, java.util.List.of(), false), 0);
        double[] sum = new double[3];
        int[] n = new int[3];
        for (var e : b.drawing().entrySet()) {
            int i = b.data.palette.indexOf(e.getValue());
            sum[i] += BlockPos.getY(e.getKey()) - range[0];
            n[i]++;
        }
        b.check(n[0] > 20 && n[1] > 20 && n[2] > 5, "all three: " + java.util.Arrays.toString(n));
        b.check(sum[0] / n[0] + 3 < sum[1] / n[1] && sum[1] / n[1] + 3 < sum[2] / n[2], "one over the other: " + sum[0] / n[0] + ", " + sum[1] / n[1] + ", " + sum[2] / n[2]);
        b.same(b.drawing().get(at.asLong()), b.data.palette.get(2), "the top");
        b.act(Action.CLEAR);

        // Flat ground gets the first and the walls get the last, whatever their height.
        b.land((x, z) -> x < 20 ? 8 : 17);
        at = b.abs(10, 8, 20);
        Grimoire.stroke(b.player, new Op(Op.Type.MOSS, at, at, Direction.UP, 0, 3, Op.BY_SLOPE, false, b.data.selection, java.util.List.of(), false), 0);
        var all = b.drawing();
        b.same(all.get(b.abs(10, 8, 20).asLong()), b.data.palette.get(0), "low and flat");
        b.same(all.get(b.abs(30, 17, 20).asLong()), b.data.palette.get(0), "high and flat");
        b.same(all.get(b.abs(20, 13, 20).asLong()), b.data.palette.get(2), "the wall between them");
        b.act(Action.CLEAR);

        // Only the sand turns.
        for (int x = 8; x < 12; x++) b.set(x, 8, 20, Blocks.SAND);
        Grimoire.stroke(b.player, new Op(Op.Type.MOSS, at, at, Direction.UP, 0, 3, Op.ONLY, false, b.data.selection, java.util.List.of(), false, java.util.List.of(), Blocks.SAND.defaultBlockState()), 0);
        b.same(b.drawing().size(), 4, "in place of the sand, and of nothing else");
        b.done();
    }

    /** The crater costs what its rim takes less what its bowl gives; the mesa has a flat top, stone in its walls, and everything adds up when it is built. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void mountains_have_shapes(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.flat(10);
        b.page(Page.MOUNTAIN);
        var at = b.abs(20, 10, 20);
        var mesa = new Op(Op.Type.MOUNTAIN, at, at.south(16), Direction.UP, 9, 12, Op.MESA, false, null, java.util.List.of(), false);
        Grimoire.stroke(b.player, mesa, 0);
        var all = b.drawing();
        b.check(all.containsKey(b.abs(20, 19, 20).asLong()) && !all.containsKey(b.abs(20, 20, 20).asLong()), "as high as asked");
        b.check(all.values().stream().anyMatch(s -> s.is(Blocks.STONE)), "stone in the walls");
        b.act(Action.CLEAR);
        b.give(Items.DIRT, 640);
        b.give(Items.COBBLESTONE, 640);
        var before = b.matter();
        Grimoire.stroke(b.player, new Op(Op.Type.MOUNTAIN, at, at.south(16), Direction.UP, 5, 10, Op.CRATER, false, null, java.util.List.of(), false), 0);
        all = b.drawing();
        long gone = all.values().stream().filter(net.minecraft.world.level.block.state.BlockState::isAir).count();
        b.check(gone > 30 && all.size() - gone > 100, "a bowl and a rim: " + gone + " of " + all.size());
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.check(b.draftSize() == 0, "it is dug: " + b.leftovers());
            b.check(b.top(20, 20) < 10 && b.top(26, 20) > 11 && b.top(14, 20) > 11, "lower inside: " + b.top(14, 20) + ", " + b.top(20, 20) + ", " + b.top(26, 20));
            b.same(b.matter(), before, "nothing came from nowhere");
            b.done();
        });
    }

    /** A river goes through the bends it is given, at one height, which is that of the lowest of them. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_river_bends_where_it_is_told(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> x > 24 ? 9 : 12);
        b.page(Page.RIVER);
        var bends = java.util.List.of(b.abs(14, 12, 30), b.abs(28, 9, 30));
        Grimoire.stroke(b.player, new Op(Op.Type.RIVER, b.abs(8, 12, 8), b.abs(32, 9, 12), Direction.UP, 3, 1, 0, false, null, java.util.List.of(), false, bends), 0);
        var all = b.drawing();
        int high = all.entrySet().stream().filter(e -> e.getValue().is(Blocks.WATER)).mapToInt(e -> BlockPos.getY(e.getKey())).max().orElse(-99) - b.abs(0, 0, 0).getY();
        b.same(high, 8, "the water is under the lowest bank");
        for (int[] at : new int[][]{{8, 8}, {14, 30}, {21, 31}, {28, 30}, {32, 12}}) {
            boolean wet = false;
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                var s = all.get(b.abs(at[0] + x, 8, at[1] + z).asLong());
                wet |= s != null && s.is(Blocks.WATER);
            }
            b.check(wet, "water by " + at[0] + ", " + at[1]);
        }
        b.check(all.keySet().stream().noneMatch(k -> Math.abs(BlockPos.getX(k) - b.abs(20, 0, 0).getX()) < 2 && BlockPos.getZ(k) < b.abs(0, 0, 20).getZ()), "and it does not go straight");
        b.done();
    }

    /** What has three parts of four is on about three places of four, and in the bands it has the wider one. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_mix_has_parts(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 8);
        var stone = Blocks.STONE.defaultBlockState();
        var moss = Blocks.MOSS_BLOCK.defaultBlockState();
        b.page(Page.MOSS);
        Grimoire.pick(b.player, stone);
        Grimoire.pick(b.player, moss);
        Grimoire.weigh(b.player, stone, 2);
        b.same(b.data.palette, java.util.List.of(stone, stone, stone, moss), "three to one");
        Grimoire.weigh(b.player, stone, 100);
        b.same(b.data.palette.size(), 10, "nine at the most");
        Grimoire.weigh(b.player, stone, -6);
        Grimoire.weigh(b.player, Blocks.DIRT.defaultBlockState(), 3);
        b.same(b.data.palette.size(), 4, "and nothing that was not there");
        var again = runo.book.BookData.load(b.level.holderLookup(net.minecraft.core.registries.Registries.BLOCK), b.data.save(), () -> { });
        b.same(again.palette, b.data.palette, "kept with the book");
        b.op(Page.MOSS, b.abs(20, 8, 20), b.abs(20, 8, 20), Direction.UP, 0, 12);
        var all = b.drawing().values();
        double part = all.stream().filter(stone::equals).count() / (double) all.size();
        b.check(all.size() > 300 && part > 0.65 && part < 0.85, "three of four: " + part + " of " + all.size());
        for (var s : java.util.List.of(Blocks.DIRT, Blocks.SAND, Blocks.GRAVEL, Blocks.ANDESITE, Blocks.DIORITE)) Grimoire.pick(b.player, s.defaultBlockState());
        b.check(!b.data.palette.contains(stone) && b.data.palette.size() == 6, "a seventh kind takes the place of the first: " + b.data.palette);
        b.done();
    }

    /** The plain that only cuts leaves the hollows, the one that only fills leaves the bumps, and one after the other they are the plain. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_plain_may_only_cut_or_only_fill(GameTestHelper t) {
        var b = new Bench(t);
        b.land((x, z) -> 12 + 5 * Math.sin(x * 0.4));
        b.select(8, 4, 8, 32, 24, 32);
        b.page(Page.PLAIN);
        var at = b.abs(20, 12, 20);
        Grimoire.stroke(b.player, new Op(Op.Type.PLAIN, at, at, Direction.UP, 0, 3, Op.SHAVE, false, b.data.selection, java.util.List.of(), false), 0);
        var cut = b.drawing();
        b.check(cut.size() > 100 && cut.entrySet().stream().noneMatch(e -> !e.getValue().isAir() && b.level.getBlockState(BlockPos.of(e.getKey())).isAir()), "it only takes away: " + cut.size());
        b.check(cut.keySet().stream().allMatch(k -> BlockPos.getY(k) >= at.getY()), "and nothing under the level");
        b.act(runo.net.ToServer.Action.CLEAR);
        Grimoire.stroke(b.player, new Op(Op.Type.PLAIN, at, at, Direction.UP, 0, 3, Op.FILL, false, b.data.selection, java.util.List.of(), false), 1);
        var fill = b.drawing();
        b.check(fill.size() > 100 && fill.values().stream().noneMatch(s -> s.isAir()), "it only puts: " + fill.size());
        Grimoire.stroke(b.player, new Op(Op.Type.PLAIN, at, at, Direction.UP, 0, 3, Op.SHAVE, false, b.data.selection, java.util.List.of(), false), 2);
        var both = b.drawing();
        for (int x = 8; x <= 32; x++) for (int z = 8; z <= 32; z++) for (int y = 11; y <= 18; y++) {
            var s = both.get(b.abs(x, y, z).asLong());
            b.check((s == null ? b.at(x, y, z) : s).isAir() == y > 12, "level at " + x + ", " + y + ", " + z);
        }
        b.done();
    }

    /** The plain in steps: every column to the nearest one, counted from the block that was touched, and a second time over nothing changes. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void terraces_go_in_steps(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 7 + 14 * Math.exp(-((x - 20) * (x - 20) + (z - 20) * (z - 20)) / 90.0));
        b.select(6, 4, 6, 34, 24, 34);
        b.page(Page.PLAIN);
        int from = b.top(20, 8);
        var op = new Op(Op.Type.PLAIN, b.abs(20, from, 8), b.abs(20, from, 8), Direction.UP, 3, 3, Op.TERRACES, false, b.data.selection, java.util.List.of(), false);
        Grimoire.stroke(b.player, op, 0);
        var all = b.drawing();
        b.check(all.size() > 150, "it draws: " + all.size());
        int[] tops = new int[41 * 41];
        for (int x = 6; x <= 34; x++) for (int z = 6; z <= 34; z++) {
            int y = 27;
            for (; y > 0; y--) {
                var s = all.get(b.abs(x, y, z).asLong());
                if (!(s == null ? b.at(x, y, z) : s).isAir()) break;
            }
            tops[x * 41 + z] = y;
            b.check(Math.floorMod(y - from, 3) == 0, "on a step at " + x + ", " + z + ": " + y + " from " + from);
            b.check(Math.abs(y - b.top(x, z)) <= 3, "the nearest one at " + x + ", " + z + ": " + y + " for " + b.top(x, z));
        }
        b.check(tops[20 * 41 + 20] >= from + 9, "and the hill is still a hill");
        long cut = all.values().stream().filter(net.minecraft.world.level.block.state.BlockState::isAir).count();
        b.check(cut > 30 && cut < all.size() - 30, "some of it goes and some of it comes: " + cut + " of " + all.size());
        b.done();
    }

    private static void mirror(Bench b, int x, int z, int bits) {
        b.page(Page.PLUMB);
        Grimoire.point(b.player, runo.net.ToServer.Use.MIRROR, b.abs(x, 10, z), Direction.UP, bits);
    }

    /** Whatever is drawn beside a mirror is on both sides of it, block for block, or in all four corners; also where the brush itself goes over it. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_mirror_draws_the_other_side(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> 9 + 3 * Math.cos((x - 19.5) * 0.35) + 2 * Math.cos((z - 19.5) * 0.3)); // the same on every side
        for (int bits : new int[]{1 | 4 | 8, 2 | 4 | 8, 3 | 4 | 8}) { // between two blocks
            mirror(b, 19, 19, bits);
            b.check(b.data.flip != null, "it stands");
            for (var p : new Page[]{Page.PLAIN, Page.WIND, Page.SLOPE, Page.SPROUT, Page.WELL, Page.MOSS, Page.RIVER, Page.MOUNTAIN, Page.PEBBLE, Page.COMPASS, Page.TRAIL, Page.SEED, Page.RAIN})
                for (int x : new int[]{9, 17}) { // away from it, and over it
                    b.data.palette.clear();
                    if (p == Page.MOSS || p == Page.COMPASS) b.data.palette.addAll(java.util.List.of(Blocks.STONE_BRICKS.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState()));
                    var from = b.abs(x, b.top(x, 13), 13);
                    b.op(p, from, b.abs(x + 2, b.top(x + 2, 17), 17), Direction.UP, 3, 4);
                    var all = b.drawing();
                    b.check(p == Page.RAIN || all.size() > 1, p + " draws: " + all.size());
                    for (var f : b.data.flip.images())
                        all.forEach((k, s) -> {
                            var at = f.at(BlockPos.of(k));
                            var other = all.get(at.asLong());
                            b.check(other == f.at(s), p + " at " + x + ", " + bits + ": " + s + " but " + other + " across from it, at " + at.subtract(b.abs(0, 0, 0)));
                        });
                    b.rub(p, from, Direction.UP, Math.min(p.max, 12));
                    if (p != Page.SEED && !all.isEmpty()) b.check(b.drawing().size() < all.size(), p + " is taken back");
                    var left = b.drawing();
                    for (var f : b.data.flip.images()) left.forEach((k, s) -> b.check(left.get(f.at(BlockPos.of(k)).asLong()) == f.at(s), p + " is taken back on both sides"));
                    b.act(Action.CLEAR);
                    b.data.drafts[0] = null;
                }
        }
        // So far from it that both would not fit in one drawing it does nothing, and taken away neither.
        b.data.flip = new Flip(2 * b.abs(19, 0, 0).getX() + 400, 0, true, false);
        b.op(Page.SPROUT, b.abs(9, b.top(9, 9), 9), b.abs(9, b.top(9, 9), 9), Direction.UP, 2, 2);
        int alone = b.drawing().size();
        b.data.drafts[0] = null;
        mirror(b, 19, 19, 0);
        b.check(b.data.flip == null, "it is taken away");
        b.op(Page.SPROUT, b.abs(9, b.top(9, 9), 9), b.abs(9, b.top(9, 9), 9), Direction.UP, 2, 2);
        b.same(alone, b.drawing().size(), "the mirror rests when it is far");
        b.done();
    }

    /** The other side is worked on as what it is: another land, with things of its own that stay; and it is paid for. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void a_mirror_minds_what_is_there(GameTestHelper t) {
        var b = new Bench(t);
        b.goodTools();
        b.land((x, z) -> x < 20 ? 8 : 11);
        b.set(30, 12, 20, Blocks.CHEST);
        b.give(Items.DIRT, 400);
        int matter = b.matter();
        mirror(b, 20, 20, 1); // through the middle of a block
        b.op(Page.PLAIN, b.abs(10, 8, 20), b.abs(10, 8, 20), Direction.UP, 0, 4);
        b.op(Page.SPROUT, b.abs(10, 8, 20), b.abs(10, 8, 20), Direction.UP, 2, 3);
        b.act(Action.EXECUTE);
        b.whenDone(() -> {
            b.same(b.draftSize(), 0, "left: " + b.leftovers());
            b.same(b.top(10, 20), 10, "this side");
            b.check(b.at(30, 12, 20).is(Blocks.CHEST), "the chest stays");
            b.same(b.top(32, 20), 10, "the other side comes down to the same height, and up from there: " + b.top(32, 20));
            b.same(b.matter(), matter, "earth");
            b.done();
        });
    }

    /** Fifty random drawings, one after another, on random land. The amount of earth must never change. */
    @GameTest(template = T, timeoutTicks = LONG)
    public static void the_first_law_holds_for_anything(GameTestHelper t) {
        var b = new Bench(t);
        b.tools(ItemStack.EMPTY);
        var r = new java.util.Random(20261227);
        b.land((x, z) -> 9 + Bench.bump(x, z, 10, 25, 40, 5) - Bench.bump(x, z, 28, 12, 30, 4) + r.nextDouble());
        b.give(Items.DIRT, 1400);
        b.give(Items.COBBLESTONE, 500);
        int before = b.matter();
        var pages = new Page[]{Page.PLAIN, Page.WIND, Page.SLOPE, Page.SPROUT, Page.WELL, Page.MOUNTAIN, Page.PEBBLE, Page.COMPASS, Page.TRAIL, Page.SEED, Page.RAIN};
        for (int n = 0; n < 50; n++) {
            var pick = new ItemStack(Items.NETHERITE_PICKAXE);
            b.tools(pick, new ItemStack(Items.NETHERITE_SHOVEL));
            int x = 6 + r.nextInt(28), z = 6 + r.nextInt(28), x2 = 6 + r.nextInt(28), z2 = 6 + r.nextInt(28);
            var p = pages[r.nextInt(pages.length)];
            if (p == Page.TRAIL) { // its banks reach ten blocks to each side, and only what is inside the plot is counted
                x = Math.min(28, Math.max(11, x));
                z = Math.min(28, Math.max(11, z));
                x2 = Math.min(28, Math.max(11, x2));
                z2 = Math.min(28, Math.max(11, z2));
            }
            for (int s = 0; s <= r.nextInt(3); s++) b.op(p, b.abs(x, b.top(x, z), z), b.abs(x2, b.top(x2, z2), z2), Direction.UP, 1 + r.nextInt(4), 1 + r.nextInt(5));
            if (n % 4 == 3) mirror(b, 19, 19, 1 + n / 4 % 3 | 12); // some of them on both sides, or in all four corners
            else b.data.flip = null;
            if (b.data.drafts[0] == null || b.data.drafts[0].isEmpty()) continue;
            var job = new Job(b.player.getUUID(), "runo", null, b.data.drafts[0], false, java.util.Map.of());
            b.data.drafts[0] = null;
            for (int i = 0; i < 3000 && !job.isDone() && job.waited < 30; i++) job.tick(Grimoire.worker(b.player, false));
            job.stopAndReturn(Grimoire.worker(b.player, false));
            BookItem.setEnergy(b.book, Integer.MAX_VALUE);
            b.same(b.matter(), before, "earth after drawing " + n + " (" + p + ")");
        }
        b.done();
    }
}
