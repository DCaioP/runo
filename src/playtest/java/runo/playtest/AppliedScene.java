package runo.playtest;

import appeng.api.config.Actionable;
import appeng.api.crafting.PatternDetailsHelper;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.blockentity.crafting.PatternProviderBlockEntity;
import appeng.blockentity.networking.WirelessAccessPointBlockEntity;
import appeng.blockentity.storage.DriveBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraftforge.fml.ModList;
import runo.book.BookItem;
import runo.book.Page;
import runo.compat.Networks;
import runo.net.ToServer;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** A real Applied Energistics 2 network: energy cell, drive, access point, a pattern and a crafting processor. Only touched when that mod is there. */
final class AppliedScene {
    private static BlockPos c;

    private AppliedScene() {}

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.tryParse(id));
    }

    private static ItemStack item(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(ResourceLocation.tryParse(id)));
    }

    private static WirelessAccessPointBlockEntity point() {
        return (WirelessAccessPointBlockEntity) level().getBlockEntity(c.above());
    }

    private static IGrid grid() {
        return point().getGrid();
    }

    private static long stored(AEKey k) {
        return server(() -> grid().getStorageService().getInventory().getAvailableStacks().get(k));
    }

    private static long stored(Item i) {
        return stored(AEItemKey.of(i));
    }

    private static void store(AEKey k, long n) {
        grid().getStorageService().getInventory().insert(k, n, Actionable.MODULATE, IActionSource.empty());
    }

    private static boolean reaches(BlockPos from, Level where) {
        return Networks.stock(me(), from, where, GlobalPos.of(level().dimension(), c.above())) != null;
    }

    static void run() {
        fresh(Page.LINK, Page.PLAIN, Page.SPROUT, Page.WELL);
        c = new BlockPos(-6, Land.height(-6, -8) + 2, -8);
        server(() -> {
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, ItemStack.EMPTY); // everything has to come from the network
            level().setBlock(c, block("ae2:creative_energy_cell").defaultBlockState(), 3);
            level().setBlock(c.above(), block("ae2:wireless_access_point").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 3);
            level().setBlock(c.east(), block("ae2:drive").defaultBlockState(), 3);
            level().setBlock(c.west(), block("ae2:pattern_provider").defaultBlockState(), 3);
            level().setBlock(c.west().above(), block("ae2:molecular_assembler").defaultBlockState(), 3);
            level().setBlock(c.south(), block("ae2:1k_crafting_storage").defaultBlockState(), 3);
        });
        rest(10);
        boolean flux = ModList.get().isLoaded("appflux");
        server(() -> {
            var drive = ((DriveBlockEntity) level().getBlockEntity(c.east())).getInternalInventory();
            drive.setItemDirect(0, item("ae2:item_storage_cell_64k"));
            if (flux) drive.setItemDirect(1, item("appflux:fe_64k_cell"));
            var planks = (CraftingRecipe) level().getRecipeManager().byKey(ResourceLocation.tryParse("minecraft:oak_planks")).orElseThrow();
            var in = new ItemStack[9];
            java.util.Arrays.fill(in, ItemStack.EMPTY);
            in[0] = new ItemStack(Items.OAK_LOG);
            ((PatternProviderBlockEntity) level().getBlockEntity(c.west())).getLogic().getPatternInv().setItemDirect(0, PatternDetailsHelper.encodeCraftingPattern(planks, in, new ItemStack(Items.OAK_PLANKS, 4), false, false));
        });
        check("the network is on", until(100, () -> server(() -> point().isActive())), "off");
        server(() -> {
            store(AEItemKey.of(Items.DIRT), 9000);
            store(AEItemKey.of(Items.COBBLESTONE), 3000);
            store(AEItemKey.of(Items.OAK_LOG), 64);
        });
        rest(20);

        stand(-10, -14, -5.5, c.getY() + 1.5, -7.5);
        page(Page.LINK);
        rest(4);
        shot("applied-0-aim");
        click(USE);
        check("using an access point links the network", until(10, () -> data().link != null && c.above().equals(data().link.pos())), data().link);
        rest(8);
        shot("applied-1-linked");

        // Any block of the network will do; and what does not reach says so.
        server(() -> data().link = null);
        stand(-10, -14, c.getX() + 1.5, c.getY() + 0.5, c.getZ() + 0.2);
        click(USE);
        check("so does any of its blocks", until(10, () -> data().link != null && c.east().equals(data().link.pos())) && server(() -> Networks.reach(me(), me().blockPosition(), level(), data().link)) == Networks.Reach.NETWORK, data().link);
        pages();
        until(30, () -> MC.screen instanceof runo.client.BookScreen);
        rest(24);
        shot("applied-1b-leaf");
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        until(30, () -> MC.screen == null);
        server(() -> level().setBlock(c.above(), Blocks.AIR.defaultBlockState(), 3));
        rest(30);
        check("with no access point it is out of reach", server(() -> Networks.reach(me(), me().blockPosition(), level(), data().link)) == Networks.Reach.FAR, "it reaches");
        click(USE);
        rest(6);
        shot("applied-1c-far");
        server(() -> level().setBlock(c.above(), block("ae2:wireless_access_point").defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP), 3));
        check("the network is on again", until(100, () -> server(() -> point().isActive())), "off");

        // As with a wireless terminal: the book goes in the slot of the access point, and comes out tied.
        server(() -> data().link = null);
        tap(code("key.runo.book"));
        rest(6);
        stand(-6.5, -11, c.getX() + 0.5, c.getY() + 1.4, c.getZ() + 0.5);
        click(USE);
        check("closed, the access point opens as always", until(30, () -> MC.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>), MC.screen);
        rest(6);
        for (int round = 0; round < 2; round++) { // in, and out again
            int at = game(() -> {
                var all = ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) MC.screen).getMenu().slots;
                for (int i = 0; i < all.size(); i++) if (all.get(i).getItem().getItem() instanceof BookItem) return i;
                return -1;
            });
            check(round == 0 ? "the book is there" : "it is in the slot", at >= 0, at);
            if (at < 0) break;
            slot(at, true);
            rest(8);
            shot("applied-1d-slot-" + round);
        }
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        until(30, () -> MC.screen == null);
        check("the slot of the access point ties the book", until(20, () -> data().link != null && c.above().equals(data().link.pos())), data().link);
        check("and the book is back in the bag", server(() -> !runo.book.Grimoire.find(me()).isEmpty()), "no");
        if (!data().open) tap(code("key.runo.book"));
        rest(16);

        // The bill and the work, with an empty bag.
        stand(-10, -14, 4.5, Land.height(4, -8) + 1, -7.5);
        page(Page.PLAIN);
        button(USE, true);
        rest(3);
        button(USE, false);
        rest(12);
        shot("applied-2-bill");
        int cells = drawn();
        long before = stored(Items.DIRT) + stored(Items.COBBLESTONE);
        tap(code("key.runo.execute"));
        rest(6);
        check("the network pays for the work", finish(900) && drawn() == 0, drawn() + " of " + cells + " left");
        rest(4);
        long after = stored(Items.DIRT) + stored(Items.COBBLESTONE);
        check("the blocks came from the network", after != before, before + " to " + after);
        check("nothing went to the bag", server(() -> me().getInventory().countItem(Items.DIRT) + me().getInventory().countItem(Items.COBBLESTONE)) == 0, "it did");

        // What is missing can be made.
        var w = new BlockPos(-3, Land.height(-3, -9) + 1, -9);
        server(() -> {
            for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) level().setBlock(w.offset(x, y, 0), Blocks.OAK_PLANKS.defaultBlockState(), 3);
        });
        rest(6);
        page(Page.SPROUT);
        server(() -> runo.book.Grimoire.stroke(me(), new runo.core.Op(Page.SPROUT.op, w.offset(1, 1, 0), w.offset(1, 1, 0), Direction.NORTH, 3, 3, false, null, java.util.List.of()), -2));
        rest(12);
        check("the wall is drawn", drawn() == 27, drawn());
        shot("applied-3-missing");
        runo.net.Net.toServer(new ToServer.Act(ToServer.Action.ORDER, 0));
        check("the network makes what is missing", until(300, () -> stored(Items.OAK_PLANKS) >= 27), stored(Items.OAK_PLANKS));
        rest(10);
        shot("applied-4-made");

        if (flux) {
            var fe = flux();
            server(() -> {
                store(fe, 1_000_000);
                BookItem.setEnergy(me().getInventory().getItem(0), 0);
            });
            rest(20);
            long had = stored(fe);
            tap(code("key.runo.execute"));
            rest(6);
            check("an empty book works on the network's energy", finish(400) && drawn() == 0, drawn() + " left, " + had + " FE");
            check("and spends it", stored(fe) == had - 27L * runo.Config.PLACE.get(), had + " to " + stored(fe));
        }

        // A Monolith: tied with the Link, or with a block of the network against it.
        var s = new BlockPos(2, Land.height(2, -12) + 1, -12);
        server(() -> {
            for (int i = 0; i < 3; i++) level().setBlock(s.above(i), runo.registry.ModRegistry.MONOLITH.get().defaultBlockState().setValue(runo.block.MonolithBlock.PART, i), 3);
        });
        stand(-0.5, -14, s.getX() + 0.5, s.getY() + 1.4, s.getZ() + 0.5);
        page(Page.LINK);
        rest(4);
        click(USE);
        var stone = server(() -> (runo.block.MonolithBlockEntity) level().getBlockEntity(s));
        check("the Link ties the Monolith to the network of the book", until(10, () -> data().link.equals(stone.link())) && server(() -> stone.supply(me())) == 2, server(() -> stone.supply(me())));
        rest(4);
        shot("applied-5-monolith");
        tap(code("key.runo.book"));
        rest(6);
        click(USE);
        until(20, () -> MC.screen instanceof runo.client.MonolithScreen);
        rest(12);
        Hands.point(MC.screen.width / 2.0 - 88 + 108, MC.screen.height / 2.0 - 93 + 44);
        rest(3);
        shot("applied-6-monolith-screen");
        tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        rest(3);
        tap(code("key.runo.book"));
        rest(10);
        server(() -> stone.tie(null));
        rest(4);
        check("nothing ties it now", server(() -> stone.supply(me())) == 0, server(() -> stone.supply(me())));
        server(() -> { // a second little network, right against the stone
            level().setBlock(s.east(), block("ae2:creative_energy_cell").defaultBlockState(), 3);
            level().setBlock(s.east().above(), block("ae2:drive").defaultBlockState(), 3);
        });
        rest(20);
        server(() -> ((DriveBlockEntity) level().getBlockEntity(s.east().above())).getInternalInventory().setItemDirect(0, item("ae2:item_storage_cell_64k")));
        rest(20);
        check("a network that touches it is enough", server(() -> stone.supply(me())) == 4, server(() -> stone.supply(me())));
        page(Page.WELL);
        rest(4);
        server(() -> {
            stone.setEnergy(1_000_000);
            data().link = null;
            runo.book.Grimoire.stroke(me(), new runo.core.Op(Page.WELL.op, new BlockPos(6, Land.height(6, -4), -4), new BlockPos(6, Land.height(6, -4), -4), Direction.UP, 2, 2, false, null, java.util.List.of()), -3);
            runo.book.Grimoire.deliver(me(), stone);
        });
        check("it has work", server(() -> runo.book.Works.of(level().getServer()).byMonolith(level(), s) != null), "none");
        check("the Monolith works with it", until(400, () -> server(() -> runo.book.Works.of(level().getServer()).byMonolith(level(), s) == null)), "it does not");
        long dug = server(() -> {
            long n = 0;
            for (var e : appeng.api.networking.GridHelper.getNodeHost(level(), s.east()).getGridNode(Direction.UP).getGrid().getStorageService().getInventory().getAvailableStacks()) n += e.getLongValue();
            return n;
        });
        check("and what it digs goes there", dug > 10, dug);
        server(() -> {
            level().removeBlock(s.east().above(), false);
            level().removeBlock(s.east(), false);
            level().destroyBlock(s, false);
            data().link = GlobalPos.of(level().dimension(), c.above());
        });
        rest(4);

        check("near, it reaches", server(() -> reaches(c, level())), "no");
        check("far, it does not", !server(() -> reaches(c.offset(400, 0, 0), level())), "it does");
        if (ModList.get().isLoaded("aeinfinitybooster")) {
            var nether = server(() -> level().getServer().getLevel(Level.NETHER));
            server(() -> point().getInternalInventory().setItemDirect(0, item("aeinfinitybooster:infinity_card")));
            check("with the infinity card, far is fine", server(() -> reaches(c.offset(4000, 0, 0), level())), "no");
            check("but not another dimension", !server(() -> reaches(c, nether)), "it does");
            server(() -> point().getInternalInventory().setItemDirect(0, item("aeinfinitybooster:dimension_card")));
            check("with the dimension card, anywhere is fine", server(() -> reaches(c, nether)), "no");
        }
        HasteScene.linked("applied"); // the last: it changes the book, and that closes it

        server(() -> {
            for (var d : Direction.values()) level().removeBlock(c.relative(d), false);
            level().removeBlock(c.west().above(), false);
            level().removeBlock(c, false);
            for (int x = 0; x < 3; x++) for (int y = 0; y < 3; y++) level().removeBlock(w.offset(x, y, 0), false);
        });
    }

    private static AEKey flux() {
        try {
            var type = Class.forName("com.glodblock.github.appflux.common.me.key.type.EnergyType");
            return (AEKey) Class.forName("com.glodblock.github.appflux.common.me.key.FluxKey").getMethod("of", type).invoke(null, type.getField("FE").get(null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
