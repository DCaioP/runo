package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.glfw.GLFW;
import runo.book.BookData;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.Words;
import runo.core.Job;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.LessonScene.field;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** A work stands still for want of a block while something else is being made: the key of the blocks is for what is in the hand, and the slips beside the leaf lead to all the rest. */
final class SlipScene {
    private static final Page[] BAR = {Page.MOSS, Page.TRAIL, Page.COMPASS, Page.PLAIN, Page.STAKE};

    private SlipScene() {}

    private static void mix(Block... all) {
        server(() -> {
            data().palette.clear();
            for (var b : all) data().palette.add(b.defaultBlockState());
            data().changed();
        });
        rest(8);
    }

    private static Object choosing() {
        return MC.screen instanceof BookScreen s ? field(s, "choosing") : null;
    }

    private static boolean palette() {
        return choosing() != null && (boolean) field(choosing(), "palette");
    }

    private static Object lit() {
        return game(() -> {
            var f = BookScreen.class.getDeclaredMethod("lit");
            f.setAccessible(true);
            return f.invoke(MC.screen);
        });
    }

    private static List<?> slips() {
        return List.copyOf((List<?>) field(MC.screen, "slip"));
    }

    /** Clicks the slip of that work, or the one of that kind. */
    private static void slip(Object of) {
        var all = slips();
        int i = 0;
        while (i < all.size() && !(field(all.get(i), "task") == null ? field(all.get(i), "kind").toString() : field(field(all.get(i), "task"), "id")).equals(of)) i++;
        check("there is a slip for it", i < all.size(), of + " in " + all);
        var s = (BookScreen) MC.screen;
        aim(s.getGuiLeft() + 288 + 14, s.getGuiTop() + (int) kept("Slips", "TOP") + i * (int) kept("Slips", "STEP") + 11);
        rest(3);
        click(HIT);
        rest(8);
    }

    private static void list() {
        game(() -> MC.getToasts().clear());
        tap(code("key.runo.blocks"));
        check("the key opens the list", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(14);
    }

    private static void close() {
        tap(code("key.runo.blocks"));
        check("and closes it", until(10, () -> MC.screen == null), MC.screen);
        rest(4);
    }

    private static void line(Item of) {
        var s = (BookScreen) MC.screen;
        int y = game(() -> {
            for (var l : (List<?>) field(s, "bill")) if (((ItemStack) field(l, "item")).is(of)) return (int) field(l, "y");
            return -1;
        });
        check("the bill has a line for " + of, y >= 0, "none");
        press(157 + 40, y + 6);
        rest(6);
    }

    /** Where something of that leaf begins: lower, when there is a family over it. */
    static int place(Object c, String what) {
        return game(() -> {
            var f = c.getClass().getDeclaredMethod(what);
            f.setAccessible(true);
            return (int) f.invoke(c);
        });
    }

    /** Looks for it by name and takes it. */
    private static void take(Block b, String name) {
        var s = (BookScreen) MC.screen;
        var c = choosing();
        check("a block is being chosen", c != null, "none");
        if (c == null) return;
        int top = place(c, "top");
        press(14 + 60, place(c, "first") - 16 + 5); // between the search and the blocks is the way to have none of it
        for (int i = 0; i < 24; i++) tap(GLFW.GLFW_KEY_BACKSPACE);
        type(name);
        rest(4);
        int n = ((List<?>) field(c, "found")).indexOf(b);
        check(b + " is on offer", n >= 0 && n < 36, n);
        aim(s.getGuiLeft() + 16 + n % 6 * 19 + 8, s.getGuiTop() + top + n / 6 * 19 + 8);
        rest(3);
        click(HIT);
        rest(10);
    }

    private static Map<Long, BlockState> cells(Job j) {
        return server(() -> new HashMap<>(j == null ? data().drafts[0].map.cells : j.todo.map.cells));
    }

    private static long of(Map<Long, BlockState> all, Block b) {
        return all.values().stream().filter(s -> s.is(b)).count();
    }

    private static void go() {
        tap(code("key.runo.execute"));
        rest(4);
    }

    /** With the button down over the ground there. */
    private static void stroke(Page p, double x, double z, double tx, double tz) {
        page(p);
        look(x, Land.height((int) Math.floor(x), (int) Math.floor(z)) + 1, z, 5);
        rest(4);
        button(USE, true);
        rest(3);
        look(tx, Land.height((int) Math.floor(tx), (int) Math.floor(tz)) + 1, tz, 12);
        rest(3);
        button(USE, false);
        rest(9);
    }

    /** A painting that runs out of what it is painted with. */
    private static Job stuck() {
        fresh(BAR);
        Playtest.speed(1, 24);
        server(() -> {
            var bag = List.of(new ItemStack(Items.STONE_BRICKS, 3), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.COBBLESTONE, 64), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64), new ItemStack(Items.SMOOTH_SANDSTONE, 64),
                    new ItemStack(Items.SMOOTH_SANDSTONE, 64));
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, i <= bag.size() ? bag.get(i - 1).copy() : ItemStack.EMPTY);
        });
        int g = Land.height(0, 0);
        hover(0, g + 13, -21, 0, g, -6);
        mix(Blocks.STONE_BRICKS);
        stroke(Page.MOSS, -8.5, -8.5, -4.5, -6.5);
        go();
        var job = queue().get(0);
        check("it runs out of a block, and waits", until(600, () -> job.aside) && server(() -> job.status) == Job.Status.NO_MATERIAL, job);
        rest(10);
        return job;
    }

    static void run() {
        drawing();
        trail();
        moss();
    }

    /** The very case: a work that waits, and another tool with a drawing that lacks nothing. */
    private static void drawing() {
        var job = stuck();
        mix(Blocks.OAK_PLANKS);
        stroke(Page.COMPASS, 1.5, -8.5, 5.5, -6.5);
        int n = drawn();
        check("something else is drawn, and there is enough for it", n > 4 && n <= 192 && of(cells(null), Blocks.OAK_PLANKS) == n, cells(null).values());
        game(() -> MC.getToasts().clear());
        rest(3);
        shot("slips-0-panel");
        list();
        point(4, 4);
        rest(4);
        shot("slips-1-list");
        check("the key opens on what is drawn", "DRAWING".equals(lit().toString()) && choosing() == null, lit());
        check("there is a slip for each: the drawing, the rune, the work", slips().size() == 3, slips());
        line(Items.OAK_PLANKS);
        point(4, 4);
        rest(4);
        shot("slips-2-choosing");
        var waits = cells(job);
        take(Blocks.SMOOTH_SANDSTONE, "smooth sandstone");
        check("the block of the drawing changed", until(20, () -> of(cells(null), Blocks.SMOOTH_SANDSTONE) == n), cells(null).values());
        check("and nothing of the work", cells(job).equals(waits) && server(() -> job.aside), job);
        var mine = cells(null);
        slip(job.id);
        check("one click, and it is about what the work lacks", job.id.equals(lit()) && choosing() != null && !palette(), lit());
        check("what was looked for is not looked for there", ((net.minecraft.client.gui.components.EditBox) field(MC.screen, "search")).getValue().isEmpty(), field(MC.screen, "search"));
        point(4, 4);
        rest(6);
        shot("slips-3-the-work");
        take(Blocks.COBBLESTONE, "cobblestone");
        check("it goes on, and is done", until(600, () -> server(() -> runo.book.Works.of(level().getServer()).find(me().getUUID(), job.id) == null)), job);
        check("made of the other block", server(() -> {
            int c = 0;
            for (var p : BlockPos.betweenClosed(-12, Land.height(-6, -7) - 4, -12, -1, Land.height(-6, -7) + 4, -3)) if (level().getBlockState(p).is(Blocks.COBBLESTONE)) c++;
            return c;
        }) > 3, "none");
        check("and the drawing is as it was", cells(null).equals(mine), drawn());
        check("the leaf goes away when there is nothing more to see", until(80, () -> MC.screen == null), MC.screen);
        rest(4);
        shot("slips-4-done");
    }

    /** With the posts of a trail in the hand. */
    private static void trail() {
        var job = stuck();
        var waits = cells(job);
        page(Page.TRAIL);
        rest(4);
        for (double x : new double[]{0.5, 9.5}) {
            look(x, Land.height((int) Math.floor(x), -9) + 1, -8.5, 6);
            rest(3);
            click(USE);
            rest(3);
        }
        list();
        point(4, 4);
        rest(4);
        shot("slips-5-trail");
        check("the key opens on the trail", "TOOL".equals(lit().toString()), lit());
        ShelfScene.take("runo.mold.wood");
        slip(job.id);
        check("the molds stay where they are beside the work that waits", choosing() != null && job.id.equals(lit()), lit());
        point(4, 4);
        rest(4);
        shot("slips-6-trail-work");
        slip("TOOL");
        check("and back", "TOOL".equals(lit().toString()), lit());
        close();
        check("the posts are still in the hand", ((List<?>) kept("Gesture", "path")).size() == 2, kept("Gesture", "path"));
        look(9.5, Land.height(9, -9) + 1, -8.5, 6);
        rest(3);
        click(USE);
        rest(12);
        check("one more click on the last and it is drawn", drawn() > 0, kept("Gesture", "path") + ", " + kept("Lines", "lit") + ", moved " + kept("Lines", "moved"));
        var m = MoldScene.mold();
        var drawn = new java.util.HashSet<Block>();
        for (var s : cells(null).values()) drawn.add(s.getBlock());
        check("the trail is made by that mold", m != null && m.name.equals("runo.mold.wood") && drawn.containsAll(m.kinds()), m + ", " + drawn);
        check("and the work still waits, as it was", server(() -> job.aside) && cells(job).equals(waits), job);
        list();
        check("now it is drawn, and lacks something: the key opens there", "DRAWING".equals(lit().toString()) && choosing() != null, lit());
        point(4, 4);
        rest(4);
        shot("slips-7-trail-drawn");
        close();
    }

    /** The mix of the Moss, with a work in the queue and nothing drawn. */
    private static void moss() {
        var job = stuck();
        var waits = cells(job);
        page(Page.MOSS);
        rest(4);
        list();
        point(4, 4);
        rest(4);
        shot("slips-8-moss");
        check("the key opens on what the rune paints with", "TOOL".equals(lit().toString()) && palette(), lit());
        take(Blocks.OAK_PLANKS, "oak planks");
        check("one more block in the mix", until(20, () -> server(() -> data().palette.stream().anyMatch(s -> s.is(Blocks.OAK_PLANKS)))), server(() -> data().palette));
        check("nothing of the work has changed", cells(job).equals(waits) && server(() -> job.aside), job);
        press(14 + 6, 204 + 4); // back to the list
        rest(6);
        check("behind it is the list, and the rune stays", choosing() == null && "TOOL".equals(lit().toString()), lit());
        point(4, 4);
        rest(4);
        shot("slips-9-moss-list");
        slip(job.id);
        check("one click to the block that is missing", choosing() != null && !palette() && job.id.equals(lit()), lit());
        close();

        // With a rune that has nothing to choose, it is about the work that waits, as ever.
        page(Page.PLAIN);
        rest(4);
        list();
        check("with nothing in the hand the key opens on what is missing", choosing() != null && job.id.equals(lit()), lit());
        check("and one thing alone needs no slip", slips().isEmpty(), slips());
        point(4, 4);
        rest(4);
        shot("slips-10-plain");
        close();

        // More of them than there is room for.
        server(() -> me().getInventory().add(new ItemStack(Items.DIRT, 64)));
        mix(Blocks.MOSS_BLOCK);
        for (int i = 0; i < 9 && queue().size() < runo.Config.BOOK_QUEUE.get(); i++) {
            stroke(Page.MOSS, 0.5 + 3 * (i % 4), -9.5 + 4 * (i / 4), 1.5 + 3 * (i % 4), -9.5 + 4 * (i / 4));
            go();
        }
        check("many works", queue().size() > 3, queue().size());
        list();
        point(4, 4);
        rest(4);
        shot("slips-11-many");
        check("they all have room", slips().size() <= (int) kept("Slips", "MOST"), slips().size());
        close();
        stroke(Page.MOSS, 12.5, -9.5, 13.5, -9.5);
        check("one more is drawn", drawn() > 0, drawn());
        list();
        check("with a drawing as well, the last one is of all of them", slips().size() == (int) kept("Slips", "MOST"), slips().size());
        slip("ALL");
        point(4, 4);
        rest(4);
        shot("slips-12-all");
        check("and leads to the whole list", BookData.ALL.equals(lit()) || "ALL".equals(lit().toString()), lit());
        close();
    }

    /** In every language, as large as it gets. */
    static void words() {
        int was = game(() -> MC.options.guiScale().get());
        stuck();
        mix(Blocks.OAK_PLANKS);
        stroke(Page.COMPASS, 1.5, -8.5, 5.5, -6.5);
        page(Page.TRAIL);
        scale(4);
        try {
            for (var code : Words.all()) {
                game(() -> Words.choose(code));
                rest(2);
                list();
                point(4, 4);
                rest(2);
                shot("slips-tongue-" + code);
                close();
            }
        } finally {
            if (MC.screen != null) tap(GLFW.GLFW_KEY_ESCAPE);
            game(() -> Words.choose("game"));
            scale(was);
        }
    }

    private static void scale(int s) {
        game(() -> {
            MC.options.guiScale().set(s);
            MC.resizeDisplay();
        });
        rest(6);
    }
}
