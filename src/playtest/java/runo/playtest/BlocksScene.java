package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import org.lwjgl.glfw.GLFW;
import runo.book.Page;
import runo.book.Works;
import runo.client.BookScreen;
import runo.client.ClientBook;
import runo.client.Words;
import runo.core.Job;
import runo.net.ToClient;

import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** A block is missing: the corner says which, a key opens the list, and one click puts another in its place. Before the work, and in the middle of it. */
final class BlocksScene {
    /** Where the first of the blocks on offer is on the leaf, and a line of the bill. */
    private static final int FIRST = 14 + 2 + 8, OFFER = 67 + 8, LINE = 157 + 40;

    private BlocksScene() {}

    private static Object field(Object of, String name) {
        return game(() -> {
            var f = (of instanceof Class<?> c ? c : of.getClass()).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of instanceof Class<?> ? null : of);
        });
    }

    private static ToClient.Bills bills() {
        return (ToClient.Bills) field(ClientBook.class, "bills");
    }

    /** What the client was told is missing: to the drawing, or else to the first work that waits. */
    private static List<ToClient.Line> missing() {
        var b = bills();
        var lines = b == null ? List.<ToClient.Line>of() : b.lines();
        if (b != null && b.slot() < 0) for (var t : ((ToClient.Queue) field(ClientBook.class, "queue")).tasks()) if (t.aside()) lines = t.lines();
        return lines.stream().filter(l -> l.missing() > 0).toList();
    }

    private static Job job() {
        return server(() -> Works.of(level().getServer()).byBook(me().getUUID()));
    }

    private static int has(Item i) {
        return server(() -> me().getInventory().items.stream().filter(s -> s.is(i)).mapToInt(ItemStack::getCount).sum());
    }

    private static void list() {
        tap(code("key.runo.blocks"));
        check("the key opens the list", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(12);
    }

    private static boolean chosen() {
        return MC.screen instanceof BookScreen s && field(s, "choosing") != null;
    }

    /** Clicks on the first line that lacks something, and then on the first block on offer, until nothing is missing. */
    private static int fix(String name) {
        int clicks = 0;
        while (clicks < 8 && !missing().isEmpty() && MC.screen instanceof BookScreen s) {
            var l = missing().get(0);
            if (clicks > 0) {
                int y = game(() -> {
                    for (var x : (List<?>) field(s, "bill")) if (ItemStack.isSameItem((ItemStack) field(x, "item"), l.item())) return (int) field(x, "y");
                    return -1;
                });
                if (y < 0) break;
                press(LINE, y + 8);
                rest(6);
            }
            aim(s.getGuiLeft() + FIRST, s.getGuiTop() + OFFER);
            rest(2);
            shot(name + "-" + clicks + "-offer");
            press(FIRST, OFFER);
            clicks++;
            until(30, () -> missing().stream().noneMatch(x -> ItemStack.isSameItem(x.item(), l.item())) || MC.screen == null);
            rest(6);
            if (MC.screen == null) break;
            point(4, 4);
            rest(2);
            shot(name + "-" + clicks + "-changed");
        }
        return clicks;
    }

    /** Land with holes in it, and the Wind over them, with almost no earth in the bag. */
    private static void gale(ItemStack... bag) {
        fresh(Page.PLUMB, Page.STAKE, Page.PLAIN, Page.WIND, Page.SLOPE, Page.SPROUT, Page.WELL, Page.MOSS, Page.PLATE, Page.LINK);
        server(() -> {
            for (int x = -12; x <= 0; x++) for (int z = -11; z <= -1; z++) if ((x * 7 + z * 5 & 7) < 3) for (int k = 0; k < 3; k++) level().setBlock(new BlockPos(x, Land.height(x, z) - k, z), Blocks.AIR.defaultBlockState(), 2 | 16);
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, i <= bag.length ? bag[i - 1].copy() : ItemStack.EMPTY);
        });
        game(() -> MC.getToasts().clear());
        hover(-6, Land.height(-6, -6) + 9, -15, -6, Land.height(-6, -6), -5.5);
        page(Page.WIND);
        rest(6);
        button(USE, true);
        for (int[] p : new int[][]{{-9, -8}, {-3, -8}, {-3, -3}, {-9, -3}}) look(p[0], Land.height(p[0], p[1]), p[1], 14);
        button(USE, false);
        rest(12);
        check("the Wind fills the holes", drawn() > 20, drawn());
        game(() -> MC.getToasts().clear()); // they would cover the panel
        rest(2);
    }

    /** Every block around the holes. Grass spreads, and flowers that were in the way are not counted. */
    private static List<net.minecraft.world.level.block.Block> land() {
        return server(() -> {
            var all = new java.util.ArrayList<net.minecraft.world.level.block.Block>();
            for (var p : BlockPos.betweenClosed(-20, Land.height(-6, -6) - 12, -19, 8, Land.height(-6, -6) + 12, 7)) {
                var s = level().getBlockState(p);
                all.add(s.is(Blocks.GRASS_BLOCK) ? Blocks.DIRT : s.blocksMotion() ? s.getBlock() : Blocks.AIR);
            }
            return all;
        });
    }

    private static void scale(int s) {
        game(() -> {
            MC.options.guiScale().set(s);
            MC.resizeDisplay();
        });
        rest(6);
    }

    static void run() {
        game(() -> Words.choose("pt_br"));
        gale(new ItemStack(Items.DIRT, 6), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.STONE_BRICKS, 9), new ItemStack(Items.OAK_PLANKS, 64));
        check("a block is missing", until(40, () -> !missing().isEmpty()), bills());
        shot("blocks-0-panel");
        int was = game(() -> MC.options.guiScale().get());
        for (int s : new int[]{2, 4}) {
            scale(s);
            shot("blocks-0-panel-" + s);
        }
        list();
        check("it is on what is missing", chosen(), "nothing is being chosen");
        point(4, 4);
        rest(2);
        shot("blocks-1-list-4");
        scale(was);
        check("a list that is open stays through another size", chosen(), "gone");
        point(4, 4);
        rest(2);
        shot("blocks-1-list");

        // The key again, and Esc: back in the world at once.
        tap(code("key.runo.blocks"));
        check("the same key goes back", until(4, () -> MC.screen == null), MC.screen);
        rest(4);
        list();
        tap(GLFW.GLFW_KEY_ESCAPE);
        check("so does Esc, in one step", until(4, () -> MC.screen == null), MC.screen);
        rest(4);

        list();
        var stores = (ToClient.Stores) field(ClientBook.class, "stores");
        check("the book was told what there is", stores != null && stores.of(Items.SMOOTH_SANDSTONE) != null && stores.of(Items.SMOOTH_SANDSTONE).all() == 192, stores);
        int clicks = fix("blocks-2");
        check("a click or two and nothing is missing", missing().isEmpty() && clicks > 0 && clicks < 4, clicks + ", " + missing());
        point(4, 4);
        rest(20);
        shot("blocks-3-all-here");
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(20, () -> MC.screen == null);
        rest(6);
        shot("blocks-4-panel");
        tap(code("key.runo.execute"));
        check("the work is done", finish(900) && until(20, () -> drawn() == 0), "still working, " + drawn());
        rest(12);
        shot("blocks-5-done");

        halfway();
        chest();
        game(() -> Words.choose("game"));
    }

    /** It runs out in the middle: the corner says of what, and with another block it goes on by itself. */
    private static void halfway() {
        gale(new ItemStack(Items.DIRT, 30), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64));
        int asked = drawn();
        var before = land();
        tap(code("key.runo.execute"));
        check("it runs out", quiet(600) && job() != null && job().aside && job().status == Job.Status.NO_MATERIAL, job());
        rest(20);
        game(() -> MC.getToasts().clear());
        shot("blocks-6-waits");
        check("it says of what while it waits", !missing().isEmpty() && bills().slot() < 0, bills());
        check("half way", job().remaining() > 0 && job().remaining() < asked && job().total == asked, job().remaining() + " of " + asked);
        // A little more of the same is not enough to begin again, but the key makes it try.
        int left = job().remaining();
        server(() -> me().getInventory().add(new ItemStack(Items.DIRT, 5)));
        rest(30);
        check("it does not swallow what is picked up by the way", job().aside && has(Items.DIRT) >= 5, has(Items.DIRT));
        tap(code("key.runo.execute"));
        check("the key makes it try again", until(100, () -> job() != null && job().remaining() < left), job());
        check("until it runs out again", quiet(600) && job() != null && job().aside, job());
        rest(20);
        shot("blocks-7-again");
        list();
        check("the list opens on what it lacks", job() != null && chosen(), job());
        int dirt = has(Items.DIRT);
        fix("blocks-8");
        check("with another block it goes on by itself", until(20, () -> job() == null || !job().aside), job());
        shot("blocks-9-goes-on");
        check("and the book makes way for it", until(80, () -> MC.screen == null), MC.screen);
        rest(4);
        shot("blocks-9-working");
        check("to the end", finish(900) && until(20, () -> drawn() == 0), "still working, " + drawn());
        rest(12);
        shot("blocks-10-done");
        int paid = 256 - has(Items.SMOOTH_SANDSTONE);
        check("the others were paid", paid > 0, paid);
        tap(code("key.runo.undo"));
        check("one step back takes all of it", until(40, () -> job() != null) && finish(1200), job());
        rest(6);
        check("and gives all of it back", has(Items.SMOOTH_SANDSTONE) == 256 && has(Items.DIRT) + has(Items.COBBLESTONE) >= 35, has(Items.SMOOTH_SANDSTONE) + ", " + has(Items.DIRT) + " and " + has(Items.COBBLESTONE) + " of earth, " + dirt + " before");
        check("with nothing left to take back", server(() -> data().undo.isEmpty()), server(() -> data().undo));
        shot("blocks-11-undone");
        check("and the land is as it was", land().equals(before), "it is not");
    }

    /** What is in the chest tied to the book is on offer too. */
    private static void chest() {
        gale(new ItemStack(Items.DIRT, 3), new ItemStack(Items.OAK_PLANKS, 12));
        var c = new BlockPos(-6, Land.height(-6, -13) + 1, -13);
        server(() -> {
            level().setBlock(c, Blocks.CHEST.defaultBlockState(), 3);
            if (level().getBlockEntity(c) instanceof ChestBlockEntity b) for (int i = 0; i < 6; i++) b.setItem(i, new ItemStack(i < 5 ? Items.STONE_BRICKS : Items.DIRT, i < 5 ? 64 : 4));
            data().link = GlobalPos.of(level().dimension(), c);
            data().changed();
        });
        rest(24);
        list();
        point(4, 4);
        rest(4);
        shot("blocks-12-chest");
        check("the chest counts", bills().network() && !missing().isEmpty(), bills());
        var s = (BookScreen) MC.screen;
        var found = (List<?>) field(field(s, "choosing"), "found");
        check("and what it has enough of comes first", found.get(0) == Blocks.STONE_BRICKS, found.subList(0, 3));
        press(LINE, 60);
        rest(3);
        tap(code("key.runo.blocks"));
        until(20, () -> MC.screen == null);
        server(() -> level().setBlock(c, Blocks.AIR.defaultBlockState(), 3));
        tap(code("key.runo.clear"));
        rest(6);
    }

    /** The panel and the leaf in every language, in the size that asks the most of them. */
    static void words() {
        gale(new ItemStack(Items.DIRT, 2), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64));
        int was = game(() -> MC.options.guiScale().get());
        scale(4);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(2);
            shot("tongue-0-" + code);
            list();
            var s = (BookScreen) MC.screen;
            int y = (int) field(((List<?>) field(s, "bill")).get(0), "y");
            aim(s.getGuiLeft() + LINE, s.getGuiTop() + y + 6);
            rest(3);
            shot("tongue-1-" + code);
            // The line where anything does, when there is one.
            int any = game(() -> {
                for (var x : (List<?>) field(s, "bill")) if (((ItemStack) field(x, "item")).isEmpty()) return (int) field(x, "y");
                return -1;
            });
            if (any >= 0) {
                press(LINE, any + 6);
                rest(4);
                shot("tongue-2-" + code);
            }
            tap(GLFW.GLFW_KEY_ESCAPE);
            until(20, () -> MC.screen == null);
            rest(4);
        }
        tap(code("key.runo.execute"));
        quiet(600);
        rest(20);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(2);
            shot("tongue-3-" + code);
        }
        game(() -> Words.choose("game"));
        scale(was);
    }
}
