package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import runo.Config;
import runo.book.BookItem;
import runo.book.FarHand;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.Rack;
import runo.net.ToServer;
import runo.net.ToServer.Action;
import runo.registry.ModRegistry;

import java.util.function.Consumer;

/** The hand that goes as far as the eye: one block at a time, paid for, and nothing else but that. */
@GameTestHolder("runo_far")
@PrefixGameTestTemplate(false)
public final class FarTests {
    private static final String T = "bench";
    private static final ItemStack GLASS = new ItemStack(ModRegistry.SPYGLASS.get());

    /** Somebody high over a flat land, with the spyglass in the book, the rune put aside and {@code n} of that in the hand. */
    private static Bench far(GameTestHelper t, Item i, int n) {
        var b = new Bench(t);
        b.flat(8);
        b.data.tools.setStackInSlot(0, GLASS.copy());
        b.player.getInventory().setItem(1, new ItemStack(i, n));
        b.player.getInventory().selected = 1;
        b.data.bare = true;
        stand(b, 20, 60, 12);
        return b;
    }

    private static void stand(Bench b, int x, int y, int z) {
        var at = b.abs(x, y, z);
        b.player.teleportTo(b.level, at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
    }

    /** That point of that side, seen from where the eyes are. */
    private static ToServer.Far aim(Bench b, boolean back, BlockPos at, Direction face, double up) {
        var eye = b.player.getEyePosition();
        var to = Vec3.atCenterOf(at).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5)).add(0, face.getAxis().isHorizontal() ? up : 0, 0);
        var d = to.subtract(eye).normalize();
        return new ToServer.Far(back, false, eye, (float) (Mth.atan2(d.z, d.x) * Mth.RAD_TO_DEG) - 90, (float) -(Math.asin(d.y) * Mth.RAD_TO_DEG), at, face);
    }

    private static void put(Bench b, BlockPos at, Direction face) {
        FarHand.put(b.player, aim(b, false, at, face, 0));
    }

    private static void put(Bench b, BlockPos at, Direction face, double up) {
        FarHand.put(b.player, aim(b, false, at, face, up));
    }

    private static void back(Bench b, BlockPos at, Direction face) {
        FarHand.back(b.player, aim(b, true, at, face, 0));
    }

    /** One click after another, as far apart as the game asks for them. */
    private static void clicks(Bench b, Runnable... all) {
        var s = b.t.startSequence();
        for (var r : all) s = s.thenExecute(r).thenIdle(4);
        s.thenExecute(b::done);
    }

    private static int items(Bench b, Item i) {
        return b.has(i) + b.level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, b.player.getBoundingBox().inflate(80), e -> e.getItem().is(i)).stream().mapToInt(e -> e.getItem().getCount()).sum();
    }

    /** Sixty blocks away, for one block and its price; and not without the book, the spyglass, the energy, or the block in the hand. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void a_block_goes_as_far_as_the_eye(GameTestHelper t) {
        var b = far(t, Items.STONE, 20);
        var at = b.abs(20, 8, 20);
        int full = b.energy();
        double reach = b.player.getBlockReach();
        b.check(b.player.getEyePosition().distanceTo(Vec3.atCenterOf(at)) > 52, "far enough");
        Runnable no = () -> {
            put(b, at, Direction.UP);
            b.check(b.at(20, 9, 20).isAir(), "nothing is put");
            b.same(b.has(Items.STONE), 20, "nor spent");
            b.same(b.energy(), full, "nor paid");
        };
        clicks(b, () -> {
            b.act(Action.TOGGLE);
            b.check(!b.data.open, "the book is closed");
            no.run();
        }, () -> {
            b.act(Action.TOGGLE);
            b.check(b.data.open && !b.data.bare, "open, with the rune in the hand");
            b.page(Page.PLAIN);
            no.run();
        }, () -> {
            b.data.bare = true;
            b.data.tools.setStackInSlot(0, ItemStack.EMPTY);
            no.run();
        }, () -> {
            b.data.tools.setStackInSlot(0, GLASS.copy());
            b.player.getInventory().selected = 2;
            no.run();
            b.player.getInventory().setItem(2, new ItemStack(Items.WATER_BUCKET));
            no.run();
            b.player.getInventory().selected = 1;
        }, () -> {
            BookItem.setEnergy(b.book, Config.PLACE.get() - 1);
            put(b, at, Direction.UP);
            b.check(b.at(20, 9, 20).isAir(), "not without energy");
            b.same(b.energy(), Config.PLACE.get() - 1, "and what there was stays");
            BookItem.setEnergy(b.book, full);
        }, () -> {
            put(b, at, Direction.UP);
            b.check(b.at(20, 9, 20).is(Blocks.STONE), "it is there: " + b.at(20, 9, 20));
            b.same(b.has(Items.STONE), 19, "one less in the hand");
            b.same(full - b.energy(), Config.PLACE.get(), "the price of a block that is put down");
            b.same(b.player.getBlockReach(), reach, "and the arm is as long as it was");
        }, () -> {
            stand(b, 20, 80, 12);
            put(b, at.above(), Direction.UP);
            b.check(b.at(20, 10, 20).isAir(), "and no farther than what is written");
            b.same(b.has(Items.STONE), 19, "nor spent");
        });
    }

    /** From near it is the game that puts blocks, and from anywhere but where the eyes are nobody does. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void what_is_asked_has_to_be_true(GameTestHelper t) {
        var b = far(t, Items.STONE, 20);
        clicks(b, () -> {
            stand(b, 20, 10, 18);
            put(b, b.abs(20, 8, 20), Direction.UP);
            b.check(b.at(20, 9, 20).isAir(), "within the reach it has no say");
        }, () -> {
            stand(b, 20, 60, 12);
            var a = aim(b, false, b.abs(20, 8, 20), Direction.UP, 0);
            FarHand.put(b.player, new ToServer.Far(false, false, a.eye(), a.yaw(), a.pitch(), a.at().east(2), a.face()));
            FarHand.put(b.player, new ToServer.Far(false, false, a.eye(), a.yaw(), a.pitch(), a.at(), Direction.NORTH));
            FarHand.put(b.player, new ToServer.Far(false, false, a.eye().add(0, -9, 0), a.yaw(), a.pitch(), a.at(), a.face()));
            FarHand.put(b.player, new ToServer.Far(false, false, a.eye(), Float.NaN, a.pitch(), a.at(), a.face()));
            FarHand.put(b.player, new ToServer.Far(false, false, new Vec3(Double.NaN, 0, 0), a.yaw(), a.pitch(), a.at(), a.face()));
            b.same(b.has(Items.STONE), 20, "somewhere else, another side, other eyes: none of it");
            b.set(20, 30, 15, Blocks.GLASS);
            for (int x = 17; x < 24; x++) for (int z = 10; z < 22; z++) b.set(x, 30, z, Blocks.GLASS);
            put(b, b.abs(20, 8, 20), Direction.UP);
            b.same(b.has(Items.STONE), 20, "nor through what is in the way");
            for (int x = 17; x < 24; x++) for (int z = 10; z < 22; z++) b.set(x, 30, z, Blocks.AIR);
        }, () -> {
            for (int i = 0; i < 18; i++) put(b, b.abs(12 + i, 8, 20), Direction.UP);
            int n = 20 - b.has(Items.STONE);
            b.check(n > 0 && n <= 6, "many in one tick are not all listened to: " + n);
        });
    }

    /** As the game would have put it with the same eyes: the stairs, the slab, the log and the door. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void it_turns_the_right_way(GameTestHelper t) {
        var b = far(t, Items.OAK_STAIRS, 4);
        for (int x = 8; x < 32; x++) for (int y = 9; y < 20; y++) b.set(x, y, 36, Blocks.STONE);
        stand(b, 20, 12, 3);
        Consumer<Item> hold = i -> b.player.getInventory().setItem(1, new ItemStack(i, 4));
        clicks(b, () -> {
            put(b, b.abs(18, 13, 36), Direction.NORTH, 0.3);
            var s = b.at(18, 13, 35);
            b.check(s.is(Blocks.OAK_STAIRS) && s.getValue(BlockStateProperties.HORIZONTAL_FACING) == Direction.SOUTH && s.getValue(BlockStateProperties.HALF) == Half.TOP, "stairs: " + s);
            b.check(b.player.getYRot() == 0 && b.player.getXRot() == 0, "nobody was turned by it");
        }, () -> {
            put(b, b.abs(20, 13, 36), Direction.NORTH, -0.3);
            b.check(b.at(20, 13, 35).getValue(BlockStateProperties.HALF) == Half.BOTTOM, "the other way up: " + b.at(20, 13, 35));
        }, () -> {
            hold.accept(Items.OAK_SLAB);
            put(b, b.abs(22, 13, 36), Direction.NORTH, 0.3);
            b.check(b.at(22, 13, 35).getValue(BlockStateProperties.SLAB_TYPE) == SlabType.TOP, "slab: " + b.at(22, 13, 35));
        }, () -> {
            hold.accept(Items.OAK_LOG);
            put(b, b.abs(24, 13, 36), Direction.NORTH);
            b.check(b.at(24, 13, 35).getValue(BlockStateProperties.AXIS) == Direction.Axis.Z, "log: " + b.at(24, 13, 35));
        }, () -> {
            hold.accept(Items.OAK_DOOR);
            put(b, b.abs(26, 8, 30), Direction.UP);
            b.check(b.at(26, 9, 30).is(Blocks.OAK_DOOR) && b.at(26, 10, 30).is(Blocks.OAK_DOOR) && b.at(26, 10, 30).getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER, "door: " + b.at(26, 9, 30) + ", " + b.at(26, 10, 30));
        }, () -> {
            back(b, b.abs(26, 9, 30), Direction.NORTH);
            b.check(b.at(26, 9, 30).isAir() && b.at(26, 10, 30).isAir(), "and it leaves whole");
            b.same(items(b, Items.OAK_DOOR), 4, "one door, and not two halves");
        });
    }

    /** It puts blocks, and that is all: nothing far away is opened, pressed, broken or taken. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void nothing_else_goes_that_far(GameTestHelper t) {
        var b = far(t, Items.STONE, 20);
        b.set(16, 9, 30, Blocks.CHEST);
        ((ChestBlockEntity) b.level.getBlockEntity(b.abs(16, 9, 30))).setItem(0, new ItemStack(Items.DIAMOND, 9));
        b.set(20, 9, 30, Blocks.LEVER.defaultBlockState().setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR));
        b.set(24, 9, 30, Blocks.OAK_TRAPDOOR);
        b.set(28, 9, 30, Blocks.DIAMOND_BLOCK);
        stand(b, 20, 40, 8);
        clicks(b, () -> {
            put(b, b.abs(16, 9, 30), Direction.UP);
            b.check(b.player.containerMenu == b.player.inventoryMenu, "the chest is not opened");
            b.check(b.at(16, 10, 30).is(Blocks.STONE), "the block goes on it: " + b.at(16, 10, 30));
        }, () -> {
            var a = aim(b, false, b.abs(16, 9, 30), Direction.NORTH, 0);
            b.player.connection.handleUseItemOn(new ServerboundUseItemOnPacket(InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(a.at()), Direction.NORTH, a.at(), false), 0));
            b.check(b.player.containerMenu == b.player.inventoryMenu && b.at(16, 9, 29).isAir(), "nor by whoever asks the game itself");
        }, () -> {
            put(b, b.abs(20, 9, 30), Direction.UP);
            b.check(!b.at(20, 9, 30).getValue(BlockStateProperties.POWERED), "the lever is not pulled");
        }, () -> {
            put(b, b.abs(24, 9, 30), Direction.UP);
            b.check(!b.at(24, 9, 30).getValue(BlockStateProperties.OPEN), "the trapdoor stays closed");
        }, () -> {
            back(b, b.abs(28, 9, 30), Direction.UP);
            back(b, b.abs(28, 9, 30), Direction.NORTH);
            back(b, b.abs(30, 8, 30), Direction.UP);
            back(b, b.abs(16, 9, 30), Direction.NORTH);
            b.check(b.at(28, 9, 30).is(Blocks.DIAMOND_BLOCK) && b.at(30, 8, 30).is(Blocks.GRASS_BLOCK) && b.at(16, 9, 30).is(Blocks.CHEST), "what it did not put it does not take");
            b.same(b.has(Items.DIAMOND_BLOCK) + b.has(Items.DIRT) + b.has(Items.DIAMOND), 0, "and there is nothing of it in the bag");
        }, () -> {
            b.player.getInventory().setItem(1, new ItemStack(Items.CHEST, 2));
            put(b, b.abs(32, 8, 30), Direction.UP);
            b.check(b.at(32, 9, 30).is(Blocks.CHEST), "a chest can be put");
        }, () -> {
            back(b, b.abs(32, 9, 30), Direction.UP);
            b.check(b.at(32, 9, 30).is(Blocks.CHEST), "but what keeps things inside is not taken back from afar");
            b.same(items(b, Items.CHEST), 1, "chests");
        });
    }

    /** What was put by mistake comes back once, and only while it is still that. */
    @GameTest(template = T, timeoutTicks = 400)
    public static void a_mistake_comes_back(GameTestHelper t) {
        var b = far(t, Items.STONE, 20);
        stand(b, 20, 40, 8);
        var at = b.abs(20, 8, 26);
        for (int x = 11; x < 14; x++) for (int z = 24; z < 27; z++) b.set(x, 8, z, Blocks.WATER);
        clicks(b, () -> put(b, at, Direction.UP), () -> put(b, at.above(), Direction.UP), () -> {
            b.same(b.has(Items.STONE), 18, "two were put");
            back(b, at.above(2), Direction.UP);
            b.check(b.at(20, 10, 26).isAir() && b.at(20, 9, 26).is(Blocks.STONE), "only the one that is looked at");
            b.same(b.has(Items.STONE), 19, "and it is in the bag");
        }, () -> {
            back(b, at.above(), Direction.UP);
            back(b, at, Direction.UP);
            b.check(b.at(20, 9, 26).isAir() && b.at(20, 8, 26).is(Blocks.GRASS_BLOCK), "then the other, and the ground stays");
            b.same(items(b, Items.STONE), 20, "none more than there were");
        }, () -> put(b, at, Direction.UP), () -> {
            b.level.destroyBlock(at.above(), false);
            b.level.setBlock(at.above(), Blocks.STONE.defaultBlockState(), 3);
            back(b, at.above(), Direction.UP);
            b.check(b.at(20, 9, 26).is(Blocks.STONE), "the same block, but somebody else's");
            b.same(items(b, Items.STONE), 19, "and nothing out of nothing");
            b.level.setBlock(at.above(), Blocks.AIR.defaultBlockState(), 3);
        }, () -> {
            b.player.getInventory().setItem(1, new ItemStack(Items.OAK_SLAB, 4));
            put(b, at, Direction.UP);
        }, () -> put(b, at.above(), Direction.UP), () -> {
            b.check(b.at(20, 9, 26).getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE, "two slabs in one place: " + b.at(20, 9, 26));
            back(b, at.above(), Direction.UP);
            b.check(b.at(20, 9, 26).getValue(BlockStateProperties.SLAB_TYPE) == SlabType.BOTTOM, "one of them goes: " + b.at(20, 9, 26));
            b.same(items(b, Items.OAK_SLAB), 3, "slabs");
        }, () -> {
            back(b, at.above(), Direction.UP);
            b.check(b.at(20, 9, 26).isAir(), "and the other");
            b.same(items(b, Items.OAK_SLAB), 4, "slabs");
        }, () -> {
            b.player.getInventory().setItem(1, new ItemStack(Items.OAK_STAIRS, 2));
            put(b, b.abs(12, 7, 26), Direction.UP);
            b.check(b.at(12, 8, 26).is(Blocks.OAK_STAIRS) && b.at(12, 8, 26).getValue(BlockStateProperties.WATERLOGGED), "stairs in the water: " + b.at(12, 8, 26));
        }, () -> {
            back(b, b.abs(12, 8, 26), Direction.UP);
            b.check(b.at(12, 8, 26).is(Blocks.WATER) && b.at(12, 8, 26).getFluidState().isSource(), "the water stays: " + b.at(12, 8, 26));
        }, () -> {
            b.player.getInventory().setItem(1, new ItemStack(Items.STONE, 1));
            put(b, at, Direction.UP);
            b.check(b.player.getMainHandItem().isEmpty(), "that was the last one");
        }, () -> {
            back(b, at.above(), Direction.UP);
            b.check(b.player.getMainHandItem().is(Items.STONE) && b.player.getMainHandItem().getCount() == 1, "and it comes back to the hand it left: " + b.player.getMainHandItem());
        });
    }

    /** What closes the book, or takes somebody away, ends it: nothing is left to be undone afterwards. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void it_ends_with_the_book(GameTestHelper t) {
        var b = far(t, Items.STONE, 20);
        stand(b, 20, 40, 8);
        var at = b.abs(20, 8, 26);
        double reach = b.player.getBlockReach();
        clicks(b, () -> put(b, at, Direction.UP), () -> {
            b.act(Action.TOGGLE);
            b.act(Action.TOGGLE);
            b.data.bare = true;
            back(b, at.above(), Direction.UP);
            b.check(b.at(20, 9, 26).is(Blocks.STONE), "it was put before the book was closed");
        }, () -> put(b, b.abs(22, 8, 26), Direction.UP), () -> {
            b.player.getInventory().selected = 5;
            b.player.getInventory().setItem(5, new ItemStack(Items.DIAMOND_PICKAXE));
            back(b, b.abs(22, 9, 26), Direction.UP);
            b.check(b.at(22, 9, 26).is(Blocks.STONE), "a tool in the hand is for near");
            b.player.getInventory().selected = 1;
            MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(b.player));
        }, () -> {
            back(b, b.abs(22, 9, 26), Direction.UP);
            b.check(b.at(22, 9, 26).is(Blocks.STONE), "nor after leaving");
            b.data.open = true;
            b.data.bare = true;
            int had = b.has(Items.STONE);
            b.player.setHealth(0);
            put(b, b.abs(24, 8, 26), Direction.UP);
            b.same(b.has(Items.STONE), had, "nor by the dead");
            b.player.setHealth(20);
            b.same(b.player.getBlockReach(), reach, "the arm was never longer");
        });
    }

    /** Land that has an owner answers as it does for any hand, and answers for the place where the block would be. */
    @GameTest(template = T, timeoutTicks = 200)
    public static void land_with_an_owner_stays_as_it_is(GameTestHelper t) {
        var b = far(t, Items.STONE, 20);
        stand(b, 20, 40, 8);
        int full = b.energy();
        var at = b.abs(20, 8, 26);
        var asked = new java.util.ArrayList<BlockPos>();
        Consumer<PlayerInteractEvent.RightClickBlock> use = e -> {
            if (e.getEntity() != b.player) return;
            asked.add(e.getPos().immutable());
            e.setCanceled(true);
        };
        Consumer<BlockEvent.EntityPlaceEvent> place = e -> {
            if (e.getEntity() == b.player) e.setCanceled(true);
        };
        Consumer<BlockEvent.BreakEvent> cut = e -> {
            if (e.getPlayer() == b.player) e.setCanceled(true);
        };
        Runnable no = () -> {
            put(b, at, Direction.UP);
            b.check(b.at(20, 9, 26).isAir(), "nothing there");
            b.same(b.has(Items.STONE), 20, "nothing spent");
            b.same(b.energy(), full, "nothing paid");
        };
        clicks(b, () -> {
            MinecraftForge.EVENT_BUS.addListener(use);
            try { no.run(); } finally { MinecraftForge.EVENT_BUS.unregister(use); }
            b.same(asked, java.util.List.of(at.above()), "who was asked");
        }, () -> {
            MinecraftForge.EVENT_BUS.addListener(place);
            try { no.run(); } finally { MinecraftForge.EVENT_BUS.unregister(place); }
        }, () -> put(b, at, Direction.UP), () -> {
            MinecraftForge.EVENT_BUS.addListener(cut);
            try { back(b, at.above(), Direction.UP); } finally { MinecraftForge.EVENT_BUS.unregister(cut); }
            b.check(b.at(20, 9, 26).is(Blocks.STONE), "what was put stays, if nobody may break there");
            b.same(items(b, Items.STONE), 19, "stone");
        });
    }

    /** One of its kind in a book, in the place of a tool that then is not there. No work is done with it, and it is not to be locked. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void a_power_takes_the_place_of_a_tool(GameTestHelper t) {
        var b = new Bench(t);
        b.check(b.data.tools.isItemValid(1, GLASS), "it goes among the tools");
        b.data.tools.setStackInSlot(1, GLASS.copy());
        b.check(b.data.tools.isItemValid(1, GLASS) && !b.data.tools.isItemValid(0, GLASS), "one of them, and not two");
        b.check(b.data.holds(ModRegistry.SPYGLASS.get()), "and it is found there");
        b.data.lock = -1;
        b.act(Action.LOCK, 1);
        b.same(b.data.lock, -1, "a power is not a tool to be the only one");
        b.check(Rack.isGift(GLASS) && !Rack.isGift(new ItemStack(Items.SPYGLASS)), "the one of the game is not one");
        b.done();
    }

    /** With a block in the other hand, and in creative for nothing. */
    @GameTest(template = T, timeoutTicks = 100)
    public static void either_hand_will_do(GameTestHelper t) {
        var b = far(t, Items.STONE, 20);
        stand(b, 20, 40, 8);
        int full = b.energy();
        var at = b.abs(20, 8, 26);
        clicks(b, () -> {
            b.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH, 3));
            var a = aim(b, false, at, Direction.UP, 0);
            FarHand.put(b.player, new ToServer.Far(false, true, a.eye(), a.yaw(), a.pitch(), a.at(), a.face()));
            b.check(b.at(20, 9, 26).is(Blocks.TORCH), "from the other hand: " + b.at(20, 9, 26));
            b.same(b.player.getOffhandItem().getCount(), 2, "torches");
            b.same(full - b.energy(), Config.PLACE.get(), "paid");
        }, () -> {
            b.player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            int had = b.energy();
            put(b, b.abs(24, 8, 26), Direction.UP);
            b.check(b.at(24, 9, 26).is(Blocks.STONE), "in creative");
            b.same(b.has(Items.STONE), 20, "nothing spent");
            b.same(b.energy(), had, "nothing paid");
        }, () -> {
            back(b, b.abs(24, 9, 26), Direction.UP);
            b.check(b.at(24, 9, 26).isAir(), "and it goes");
            b.same(items(b, Items.STONE), 20, "with nothing given");
        });
    }
}
