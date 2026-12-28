package telurica.playtest;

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
import telurica.book.BookItem;
import telurica.book.Page;
import telurica.compat.Networks;
import telurica.net.ToServer;

import static telurica.playtest.Hands.*;
import static telurica.playtest.Playtest.*;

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
        fresh(Page.LINK, Page.PLAIN, Page.SPROUT);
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
            store(AEItemKey.of(Items.DIRT), 6000);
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
        tap(code("key.telurica.execute"));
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
        server(() -> telurica.book.Grimoire.stroke(me(), new telurica.core.Op(Page.SPROUT.op, w.offset(1, 1, 0), w.offset(1, 1, 0), Direction.NORTH, 3, 3, false, null, java.util.List.of()), -2));
        rest(12);
        check("the wall is drawn", drawn() == 27, drawn());
        shot("applied-3-missing");
        telurica.net.Net.toServer(new ToServer.Act(ToServer.Action.ORDER, 0));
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
            tap(code("key.telurica.execute"));
            rest(6);
            check("an empty book works on the network's energy", finish(400) && drawn() == 0, drawn() + " left, " + had + " FE");
            check("and spends it", stored(fe) == had - 27L * telurica.Config.PLACE.get(), had + " to " + stored(fe));
        }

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
