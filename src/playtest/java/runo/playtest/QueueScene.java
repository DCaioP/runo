package runo.playtest;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import runo.Config;
import runo.book.BookData;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.ClientBook;
import runo.client.Words;
import runo.core.BlockMap;
import runo.core.Job;
import runo.net.ToClient;

import java.util.List;
import java.util.UUID;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** Several works, one after the other: put in with a key, looked at in the list, changed there, given up and gone on with. */
final class QueueScene {
    /** On the leaf: a row, its arrows and its cross, all of them together, and a line of the bill beside it. */
    private static final int TOP = 27, ROW = 24, NAME = 44, ARROWS = 113, OUT = 124, SUM = 181, LINE = 197;
    private static final int[] SLOW = {3, 400};

    private QueueScene() {}

    private static Object field(Object of, String name) {
        return game(() -> {
            var f = (of instanceof Class<?> c ? c : of.getClass()).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of instanceof Class<?> ? null : of);
        });
    }

    private static List<ToClient.Task> told() {
        return ((ToClient.Queue) field(ClientBook.class, "queue")).tasks();
    }

    /** The lines of the leaf beside the list: what is asked for, and how much of it is cut, in the bag, in the base and missing. */
    private static List<long[]> sums() {
        return game(() -> {
            var sheet = Class.forName("runo.client.Agenda").getDeclaredMethod("sheet");
            sheet.setAccessible(true);
            var of = sheet.invoke(null);
            var asks = of.getClass().getDeclaredMethod("asks");
            asks.setAccessible(true);
            var all = new java.util.ArrayList<long[]>();
            for (var l : (List<?>) asks.invoke(of)) {
                var n = new long[5];
                for (int i = 0; i < 5; i++) {
                    var get = l.getClass().getDeclaredMethod(new String[]{"need", "cut", "bag", "base", "missing"}[i]);
                    get.setAccessible(true);
                    n[i] = (long) get.invoke(l);
                }
                all.add(n);
            }
            return all;
        });
    }

    /** What is looked at in the list. */
    private static UUID at() {
        return game(() -> {
            var f = Class.forName("runo.client.Agenda").getDeclaredField("at");
            f.setAccessible(true);
            return (UUID) f.get(null);
        });
    }

    static void speed(int blocks) {
        server(() -> Playtest.speed(1, blocks));
    }

    private static void scale(int s) {
        game(() -> {
            MC.options.guiScale().set(s);
            MC.resizeDisplay();
        });
        rest(6);
    }

    private static void quietly() {
        game(() -> MC.getToasts().clear()); // they would cover the panel
        rest(2);
    }

    /** High over the slope to the south of where everybody starts, looking down at it. */
    private static void above() {
        hover(1, Land.height(1, -8) + 13, -21, 1, Land.height(1, -8), -7);
    }

    private static int has(Item i) {
        return server(() -> me().getInventory().items.stream().filter(s -> s.is(i)).mapToInt(ItemStack::getCount).sum());
    }

    private static void bag(ItemStack... bag) {
        server(() -> {
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, i <= bag.length ? bag[i - 1].copy() : ItemStack.EMPTY);
        });
        rest(2);
    }

    /** A hill or a pit there, with the button and the wheel. */
    private static void pull(Page p, int x, int z, int by) {
        look(x + 0.5, Land.height(x, z) + 1, z + 0.5);
        page(p);
        rest(3);
        button(USE, true);
        rest(2);
        for (int i = 0; i < by; i++) wheel(1);
        rest(2);
        button(USE, false);
        rest(6);
    }

    private static void go() {
        tap(code("key.runo.execute"));
        rest(3);
    }

    private static void list() {
        tap(code("key.runo.blocks"));
        check("the key opens the list", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(14);
    }

    private static void close() {
        while (MC.screen != null) {
            tap(GLFW.GLFW_KEY_ESCAPE);
            rest(4);
        }
    }

    private static List<UUID> ids() {
        return queue().stream().map(j -> j.id).toList();
    }

    static void run() {
        int scale = game(() -> MC.options.guiScale().get());
        game(() -> Words.choose("pt_br"));
        try {
            three();
            first();
            over();
        } finally {
            speed(24);
            scale(scale);
            game(() -> Words.choose("game"));
        }
    }

    private static void three() {
        fresh(BAR);
        bag(new ItemStack(Items.DIRT, 60), new ItemStack(Items.COBBLESTONE, 20), new ItemStack(Items.OAK_PLANKS, 64), new ItemStack(Items.STONE_BRICKS, 64), new ItemStack(Items.STONE_BRICKS, 64));
        speed(1); // on a big screen each picture takes its time, and the first must not end before the last is looked at
        above();
        pull(Page.WELL, -7, -8, 2);
        int first = drawn();
        check("a pit is drawn", first > 20, first);
        go();
        check("it is being dug", until(20, () -> server(() -> runo.book.Works.busy(me()))) && drawn() == 0, queue());
        pull(Page.SPROUT, 2, -8, 3);
        int hill = drawn();
        check("the next is drawn while it works", hill > 20 && queue().size() == 1, hill);
        quietly();
        shot("queue-0-drawn-while-working");
        go();
        check("the key puts it in the queue, and stops nothing", queue().size() == 2 && drawn() == 0 && server(() -> runo.book.Works.busy(me())), queue());
        pull(Page.SPROUT, 10, -9, 3);
        go();
        check("and a third one", queue().size() == 3, queue());
        go();
        check("the key alone changes nothing", queue().size() == 3, queue());
        quietly();
        rest(20);
        check("the corner was told", told().size() == 3 && told().get(2).lacks() > told().get(1).lacks(), told());
        int was = game(() -> MC.options.guiScale().get());
        for (int s : new int[]{was, 4}) {
            scale(s);
            shot("queue-1-panel-" + s);
        }
        scale(was);

        // The list: each with what it will take, all of them together, and what can be done there.
        list();
        for (int s : new int[]{4, was}) {
            scale(s);
            point(4, 4);
            rest(3);
            shot("queue-2-list-" + s);
        }
        check("the list opens on the one that will lack something", at() != null && ids().contains(at()), at());
        press(NAME, SUM);
        rest(12);
        check("all together", BookData.ALL.equals(at()), at());
        var sums = sums();
        check("each line is the sum of where it comes from", !sums.isEmpty() && sums.stream().allMatch(l -> l[0] == l[1] + l[2] + l[3] + l[4]) && sums.stream().anyMatch(l -> l[4] > 0), sums.stream().map(java.util.Arrays::toString).toList());
        shot("queue-3-total");
        press(NAME, TOP + 2 * ROW + 9);
        rest(12);
        check("the third", ids().get(2).equals(at()), at());
        shot("queue-4-third");
        // Other blocks for one that waits.
        var third = queue().get(2);
        long grass = server(() -> third.todo.map.cells.values().stream().filter(s -> s.is(net.minecraft.world.level.block.Blocks.STONE_BRICKS)).count());
        check("none of them yet", grass == 0, grass);
        press(LINE, 62);
        rest(8);
        shot("queue-5-choose");
        press(24, SlipScene.place(field(MC.screen, "choosing"), "top") + 8);
        rest(10);
        shot("queue-5-chosen");
        int planks = server(() -> (int) third.todo.map.cells.values().stream().filter(s -> !s.isAir() && !s.is(net.minecraft.world.level.block.Blocks.DIRT) && !s.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) && !s.is(net.minecraft.world.level.block.Blocks.STONE)).count());
        check("it will be of something else", planks > 0, planks);
        if (field(MC.screen, "choosing") != null) {
            tap(GLFW.GLFW_KEY_ESCAPE);
            rest(4);
        }
        if (MC.screen == null) list();
        // The order.
        var before = ids();
        press(ARROWS, TOP + 2 * ROW + 5);
        rest(12);
        check("the third goes before the second", ids().equals(List.of(before.get(0), before.get(2), before.get(1))), ids());
        point(4, 4);
        rest(2);
        shot("queue-6-order");
        // Out with the one in the middle.
        press(OUT, TOP + ROW + 10);
        rest(12);
        check("the one in the middle is out", ids().equals(List.of(before.get(0), before.get(1))), ids());
        check("and is a drawing again", drawn() == third.total, drawn());
        point(4, 4);
        rest(2);
        shot("queue-7-out");
        close();
        quietly();
        shot("queue-7-panel");

        // Shift and the key: the one that goes on is given up, and the next begins.
        var running = queue().get(0);
        check("it is under way", until(100, () -> running.begun()), running);
        tap(code("key.runo.clear")); // the one that came out is not wanted any more
        rest(4);
        tap(code("key.runo.cancel"), GLFW.GLFW_MOD_SHIFT);
        rest(6);
        check("the first is given up", queue().size() == 1 && !queue().contains(running), queue());
        check("what is left of it is a drawing", drawn() > 0 && drawn() < first && server(() -> data().halts.size()) == 1, drawn());
        check("and the next one has begun", until(20, () -> server(() -> runo.book.Works.busy(me()))), queue());
        look(-6.5, Land.height(-7, -8), -7.5);
        quietly();
        rest(10);
        shot("queue-8-cancelled");
        go();
        check("the key goes on with it, first of all", queue().size() == 2 && queue().get(0).id.equals(running.id) && queue().get(0).total == first, queue());
        quietly();
        shot("queue-9-goes-on");
        speed(SLOW[1]);
        check("the pit is done", until(900, () -> server(() -> runo.book.Works.of(level().getServer()).find(me().getUUID(), running.id) == null)), queue());
        server(() -> me().getInventory().add(new ItemStack(Items.DIRT, 64)));
        server(() -> me().getInventory().add(new ItemStack(Items.DIRT, 64)));
        go();
        check("and all the others", finish(1200), queue());
        rest(20);
        shot("queue-10-done");
        // One step at a time, back to the land as it was.
        for (int i = 0; i < 2; i++) {
            int steps = server(() -> data().undo.size());
            tap(code("key.runo.undo"));
            rest(3);
            check("one step back", finish(1200) && server(() -> data().undo.size()) == steps - 1, queue());
        }
        check("nothing else to take back", server(() -> data().undo.isEmpty()), server(() -> data().undo.size()));
    }

    /** It lacks a block: the next goes first, and it takes its turn when the block is there. */
    private static void first() {
        fresh(BAR);
        bag(new ItemStack(Items.DIRT, 8));
        speed(12);
        above();
        pull(Page.SPROUT, -7, -8, 3);
        go();
        pull(Page.WELL, 6, -8, 1);
        go();
        var hill = queue().get(0);
        check("the hill waits", until(600, () -> hill.aside), hill.status);
        rest(3);
        check("the pit goes first", queue().size() == 2 && queue().get(0) != hill, queue());
        rest(24);
        quietly();
        shot("queue-11-goes-first");
        speed(SLOW[1]);
        check("until it is done", until(900, () -> queue().size() == 1), queue());
        check("the hill still waits", hill.aside && hill.status == Job.Status.NO_MATERIAL, hill.status + ", " + has(Items.DIRT));
        rest(24);
        quietly();
        shot("queue-12-waits");
        list();
        point(4, 4);
        rest(2);
        shot("queue-12-list");
        close();
        server(() -> {
            for (int i = 0; i < 6; i++) me().getInventory().add(new ItemStack(Items.DIRT, 64));
        });
        check("the block is there, and it goes on by itself", finish(900), queue());
    }

    /** A plain that is still to come, and a hill on it: the hand draws on the land as it is going to be. */
    private static void over() {
        fresh(BAR);
        speed(SLOW[0]);
        above();
        int y = Land.height(-2, -9);
        page(Page.PLAIN);
        look(-1.5, y + 1, -8.5);
        rest(3);
        button(USE, true);
        for (int[] p : new int[][]{{3, -8}, {6, -6}, {2, -5}, {-3, -6}, {-1, -8}}) look(p[0] + 0.5, y + 1, p[1] + 0.5, 12);
        button(USE, false);
        rest(10);
        int plain = drawn();
        check("a plain is drawn", plain > 60, plain);
        go();
        rest(6);
        look(2.5, y + 1, -6.5);
        page(Page.PLAIN);
        rest(3);
        // Over a plain that is only told of, there is nothing to level.
        button(USE, true);
        rest(3);
        button(USE, false);
        rest(6);
        check("to level it again changes nothing", drawn() == 0, drawn());
        page(Page.SPROUT);
        look(2.5, y + 1, -6.5);
        rest(4);
        shot("queue-13-over-before");
        button(USE, true);
        rest(2);
        for (int i = 0; i < 3; i++) wheel(1);
        rest(3);
        var seen = (BlockMap) game(() -> ((BlockMap) field(Class.forName("runo.client.Gesture"), "ghost")).copy());
        shot("queue-13-over-seen");
        button(USE, false);
        rest(8);
        int low = server(() -> data().drafts[0].map.cells.keySet().longStream().mapToInt(net.minecraft.core.BlockPos::getY).min().orElse(0));
        check("the hill stands on the plain that is to come", low >= y, low + " under " + y);
        check("and is what was seen", server(() -> data().drafts[0].map.cells.keySet()).equals(seen.cells.keySet()), drawn() + " drawn, " + seen.size() + " seen");
        quietly();
        shot("queue-14-over-drawn");
        go();
        check("both are to be done", queue().size() == 2, queue());
        quietly();
        shot("queue-15-over-queued");
        speed(SLOW[1]);
        check("and are", finish(1500), queue());
        rest(10);
        shot("queue-16-over-done");
    }

    /** The panel and the list in every language, in the size that asks the most of them. */
    static void words() {
        fresh(BAR);
        bag(new ItemStack(Items.DIRT, 60));
        speed(1);
        above();
        pull(Page.WELL, -7, -8, 2);
        go();
        pull(Page.SPROUT, 0, -8, 3);
        go();
        pull(Page.SPROUT, 7, -8, 3);
        go();
        int was = game(() -> MC.options.guiScale().get());
        scale(4);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            quietly();
            shot("queue-tongue-0-" + code);
            list();
            point(4, 4);
            rest(2);
            shot("queue-tongue-1-" + code);
            press(NAME, SUM);
            rest(12);
            shot("queue-tongue-2-" + code);
            close();
        }
        pull(Page.SPROUT, 12, -10, 2);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            quietly();
            shot("queue-tongue-3-" + code);
        }
        game(() -> Words.choose("game"));
        scale(was);
        speed(24);
    }
}
