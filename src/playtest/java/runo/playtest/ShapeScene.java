package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import org.lwjgl.glfw.GLFW;
import runo.book.BookMenu;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.MonolithScreen;
import runo.core.Op;
import runo.registry.ModRegistry;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The pebble in the hand, the leaf where blocks are chosen, the hourglass, and what is seen over the bar. */
final class ShapeScene {
    private static final Page[] SHAPING = {Page.PLAIN, Page.WIND, Page.SPROUT, Page.WELL, Page.MOSS, Page.PEBBLE};

    private ShapeScene() {}

    private static Map<Block, Integer> asked() {
        return server(() -> {
            var m = new TreeMap<Block, Integer>(java.util.Comparator.comparing(Block::getDescriptionId));
            for (var d : data().drafts) if (d != null) d.map.cells.forEach((p, s) -> m.merge(s.getBlock(), 1, Integer::sum));
            return m;
        });
    }

    /** A block of earth that is only drawn: three wide, pulled five up. Gives where its nearest upper corner is. */
    private static BlockPos tower() {
        look(-7.5, Land.height(-8, -9) + 1, -8.5);
        page(Page.SPROUT);
        rest(4);
        var at = aim().immutable();
        button(USE, true);
        rest(3);
        look(-7.5, Land.height(-8, -9) + 6, -8.5, 12);
        button(USE, false);
        rest(10);
        return at;
    }

    /** How many blocks would be put. */
    private static int put() {
        return asked().entrySet().stream().filter(e -> e.getKey() != Blocks.AIR).mapToInt(Map.Entry::getValue).sum();
    }

    private static Object field(Object of, String name) {
        try {
            for (Class<?> c = of.getClass(); ; c = c.getSuperclass()) try {
                var f = c.getDeclaredField(name);
                f.setAccessible(true);
                return f.get(of);
            } catch (NoSuchFieldException x) {
                if (c == Object.class) throw x;
            }
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }

    static void sculpt() {
        fresh(SHAPING);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        var at = tower();
        int all = drawn();
        check("there is a drawing to shape", all > 30, all);
        int high = server(() -> { // the land goes down, so its front may be lower than the rest
            int y = Integer.MIN_VALUE;
            for (var e : data().drafts[0].map.cells.entrySet()) {
                var c = BlockPos.of(e.getKey());
                if (c.getX() == at.getX() && c.getZ() == at.getZ() - 2 && !e.getValue().isAir()) y = Math.max(y, c.getY());
            }
            return y;
        });
        page(Page.PEBBLE);
        look(at.getX() + 0.5, high + 0.4, at.getZ() - 1.99); // on its front, at the upper edge
        rest(12);
        check("what is only drawn can be aimed at", game(() -> {
            var f = Class.forName("runo.client.Gesture").getDeclaredField("aim");
            f.setAccessible(true);
            return f.get(null) instanceof net.minecraft.world.phys.BlockHitResult h && h.getBlockPos().getZ() == at.getZ() - 2 && h.getBlockPos().getY() == high;
        }), at);
        shot("sculpt-0-over-a-drawing");
        // Held, over the edges of what is not there yet.
        button(USE, true);
        for (int i = 0; i < 4; i++) look(at.getX() - 1 + i, high + 0.4, at.getZ() - 1.99, 6);
        shot("sculpt-1-polishing");
        button(USE, false);
        rest(8);
        int worn = drawn();
        check("polishing changes what is only drawn", worn != all, all + " to " + worn);
        shot("sculpt-2-polished");
        tap(code("key.runo.undo"));
        rest(4);
        check("one sweep is one step", drawn() == all, drawn());

        // The key changes what it does, and with the sneak key it goes the other way.
        tap(code("key.runo.mode"));
        rest(10);
        look(at.getX() + 0.5, high - 2, at.getZ() - 1.99, 4);
        rest(6);
        shot("sculpt-3-carve");
        int full = put();
        button(USE, true);
        rest(5);
        button(USE, false);
        rest(8);
        int less = drawn();
        check("carving takes from the drawing", put() < full, full + " to " + put());
        shot("sculpt-4-carved");
        tap(code("key.runo.mode"));
        look(at.getX() + 0.5, high - 5, at.getZ() - 1.99, 4);
        rest(10);
        shot("sculpt-5-grow");
        button(USE, true);
        rest(20);
        button(USE, false);
        rest(8);
        check("growing adds to it", drawn() > less, less + " to " + drawn());
        shot("sculpt-6-grown");
        int before = drawn();
        button(HIT, true);
        rest(8);
        button(HIT, false);
        rest(6);
        check("the attack button takes back what is drawn", drawn() < before, before + " to " + drawn());
        down(sneak());
        rest(2);
        tap(code("key.runo.mode"));
        up(sneak());
        rest(4);
        check("with the sneak key it goes the other way", (int) kept("Gesture", "sculpt") == Op.CARVE, kept("Gesture", "sculpt"));

        // On a wall that is really there, from the side.
        server(() -> {
            for (int x = 0; x <= 5; x++) for (int y = -2; y <= 6; y++) for (int z = -14; z <= -10; z++) level().setBlock(new BlockPos(x, Land.height(2, -12) + y, z), Blocks.STONE_BRICKS.defaultBlockState(), 2);
        });
        int foot = Land.height(2, -12);
        rest(4);
        look(0, foot + 5.6, -13.5, 5);
        button(USE, true);
        look(0, foot + 5.6, -10.5, 20);
        button(USE, false);
        rest(8);
        shot("sculpt-7-wall");
        check("a wall is worked from the side", asked().getOrDefault(Blocks.AIR, 0) > 4, asked());
        var plan = server(() -> new java.util.HashMap<>(data().drafts[0].map.cells));
        tap(code("key.runo.execute"));
        check("and it is made", finish(900), "still working");
        int off = server(() -> (int) plan.entrySet().stream().filter(e -> level().getBlockState(BlockPos.of(e.getKey())).isAir() != e.getValue().isAir()).count());
        check("as it was drawn", off == 0 && drawn() == 0, off + " are not, " + drawn() + " still drawn");
        rest(16);
        shot("sculpt-8-done");
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        rest(8);
        shot("sculpt-9-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        rest(2);
        for (int i = 0; i < 3; i++) tap(code("key.runo.mode")); // as in a new book
    }

    /** A wall as flat as a table, made into a cliff; and then polished again. */
    static void chip() {
        fresh(SHAPING);
        int g = Land.height(0, 0);
        server(() -> {
            for (int x = -12; x <= 12; x++) for (int y = -3; y <= 24; y++) for (int z = -16; z <= 16; z++)
                level().setBlock(new BlockPos(x, g + y, z), (y <= 0 ? y == 0 ? Blocks.GRASS_BLOCK : Blocks.DIRT : z >= 0 && z <= 9 && y <= 14 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2 | 16);
            me().getInventory().setItem(0, book(2));
            for (int i = 9; i < 30; i++) me().getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        });
        hover(0, g + 7, -11, 0, g + 7, 0);
        page(Page.PEBBLE);
        rest(12);
        for (int i = 0; i < 3; i++) tap(code("key.runo.mode"));
        rest(12);
        check("the fourth way", (int) kept("Gesture", "sculpt") == Op.CHIP, kept("Gesture", "sculpt"));
        shot("chip-0-aim");
        button(USE, true);
        look(-3, g + 7, 0, 10);
        shot("chip-1-at-it");
        look(3, g + 8, 0, 20);
        button(USE, false);
        rest(10);
        int out = asked().getOrDefault(Blocks.AIR, 0), in = put();
        check("some is broken off and some stands out", out > 14 && in > 14, out + " off, " + in + " on");
        shot("chip-2-drawn");
        button(USE, true); // on the same place, and for long
        rest(16);
        int more = drawn();
        rest(80);
        check("a hand that rests does no more", drawn() == more, more + " to " + drawn());
        button(USE, false);
        rest(8);
        int deep = server(() -> data().drafts[0].map.cells.keySet().stream().mapToInt(k -> Math.abs(BlockPos.getZ(k))).max().orElse(0));
        check("the second time it goes deeper", drawn() > out + in && deep > 1 && deep <= 9, deep + " deep, " + (out + in) + " to " + drawn());
        shot("chip-3-long");
        tap(code("key.runo.execute"));
        check("it is made", finish(900) && until(20, () -> drawn() == 0), "still working, " + drawn());
        rest(10);
        shot("chip-4-done");
        hover(-9, g + 9, -9, 1, g + 7, 1);
        rest(4);
        shot("chip-5-aside");
        tap(code("key.runo.mode"));
        rest(4);
        check("and round to the first", (int) kept("Gesture", "sculpt") == Op.POLISH, kept("Gesture", "sculpt"));
        button(USE, true);
        look(2, g + 7, 0, 30);
        button(USE, false);
        rest(8);
        check("which rounds it again", drawn() > 10, drawn());
        shot("chip-6-polished");
        tap(code("key.runo.clear"));
        rest(4);
    }

    private static BookScreen drafts() {
        pages();
        until(40, () -> MC.screen instanceof BookScreen);
        rest(4);
        press(-10, 44);
        rest(12);
        return (BookScreen) MC.screen;
    }

    /** Clicks on the line of the bill that asks for that. */
    private static void line(BookScreen s, net.minecraft.world.item.Item of) {
        int y = game(() -> {
            for (var l : (List<?>) field(s, "bill")) if (((ItemStack) field(l, "item")).is(of)) return (int) field(l, "y");
            return -1;
        });
        check("the bill has a line for " + of, y >= 0, "none");
        press(157 + 40, y + 8);
        rest(6);
    }

    static void choose() {
        fresh(SHAPING);
        server(() -> {
            me().getInventory().add(new ItemStack(Items.STONE_BRICKS, 64));
            me().getInventory().add(new ItemStack(Items.SMOOTH_SANDSTONE, 40));
        });
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        tower();
        var first = asked();
        check("a hill of earth", first.containsKey(Blocks.GRASS_BLOCK), first);
        var s = drafts();
        point(4, 4);
        rest(2);
        shot("choose-0-bill");
        line(s, Items.DIRT);
        check("a line of the bill opens the leaf", game(() -> field(s, "choosing")) != null, "no");
        point(4, 4);
        rest(2);
        shot("choose-1-leaf");
        // What is carried comes first.
        aim(s.getGuiLeft() + 14 + 2 + 8 + 19, s.getGuiTop() + SlipScene.place(field(s, "choosing"), "top") + 8);
        rest(2);
        shot("choose-2-hover");
        press(14 + 2 + 60, 51 + 5);
        type("sandstone");
        rest(4);
        point(4, 4);
        rest(2);
        shot("choose-3-search");
        press(14 + 2 + 8, SlipScene.place(field(s, "choosing"), "top") + 8);
        check("the blocks are changed", until(20, () -> asked().keySet().stream().anyMatch(b -> b.getDescriptionId().contains("sandstone"))), asked());
        rest(8);
        point(4, 4);
        rest(2);
        shot("choose-4-changed");
        // Tried, and not liked: back with the word on the leaf.
        press(14 + 117 - 6, 204 + 4);
        rest(8);
        check("undone from the same leaf", asked().equals(first), asked());
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
        check("escape goes back to the drafts, and not out", MC.screen == s && game(() -> field(s, "choosing")) == null, MC.screen);
        // The part nobody sees.
        line(s, Items.AIR);
        point(4, 4);
        rest(2);
        shot("choose-5-buried");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(3);
        for (var code : new String[]{"pt_br", "de_de", "ru_ru", "ja_jp"}) {
            game(() -> runo.client.Words.choose(code));
            rest(4);
            point(4, 4);
            rest(2);
            shot("choose-6-" + code + "-draft");
            var open = (BookScreen) MC.screen;
            line(open, Items.DIRT);
            point(4, 4);
            rest(2);
            shot("choose-6-" + code + "-leaf");
            tap(GLFW.GLFW_KEY_ESCAPE);
            rest(3);
        }
        game(() -> runo.client.Words.choose("game"));
        rest(4);
        press(-10, 20);
        rest(6);
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);

        // With the moss in the hand, its key opens what it paints with.
        page(Page.MOSS);
        look(-5.5, Land.height(-6, -11) + 1, -10.5);
        rest(6);
        shot("choose-7-moss");
        down(sneak());
        rest(3);
        tap(code("key.runo.mode"));
        up(sneak());
        check("the key of the tool opens the palette", until(30, () -> MC.screen instanceof BookScreen b && field(b, "choosing") != null), MC.screen);
        rest(16);
        press(14 + 2 + 8, 67 + 8);
        rest(4);
        press(14 + 2 + 8 + 19 * 2, 67 + 8 + 19);
        rest(4);
        check("two blocks are in it", data().palette.size() == 2, data().palette);
        point(4, 4);
        rest(2);
        shot("choose-8-palette");
        // The wheel over one of them gives it more parts, and only that one.
        var open = (BookScreen) MC.screen;
        aim(open.getGuiLeft() + 14 + 2 + 8, open.getGuiTop() + 28 + 8);
        wheel(1);
        wheel(1);
        rest(5);
        shot("choose-9-parts");
        check("three parts of one to one of the other", data().palette.size() == 4 && runo.core.Mix.parts(data().palette, data().palette.get(0)) == 3, data().palette);
        for (int i = 0; i < 5; i++) wheel(-1);
        rest(5);
        check("and never fewer than one", data().palette.size() == 2, data().palette);
        wheel(1);
        rest(5);
        press(14 + 2 + 8, 28 + 8);
        rest(4);
        check("one is taken out, with all its parts", data().palette.size() == 1, data().palette);
        tap(GLFW.GLFW_KEY_ESCAPE);
        check("and it closes at once, as it came", until(20, () -> MC.screen == null), MC.screen);
        int had = drawn();
        button(USE, true);
        look(-3.5, Land.height(-4, -11) + 1, -10.5, 8);
        button(USE, false);
        rest(6);
        check("the moss paints with it", drawn() > had, had + " to " + drawn());
        // In the drafts, and what is next to the pointer.
        server(() -> {
            data().palette.clear();
            for (var b : List.of(Blocks.STONE, Blocks.MOSS_BLOCK, Blocks.ANDESITE)) data().palette.add(b.defaultBlockState());
            data().changed();
        });
        var in = drafts();
        aim(in.getGuiLeft() + 14 + 9 + 19, in.getGuiTop() + 128 + 9);
        for (int i = 0; i < 12; i++) wheel(1);
        rest(5);
        shot("choose-10-drafts");
        check("nine parts are the most", runo.core.Mix.parts(data().palette, Blocks.MOSS_BLOCK.defaultBlockState()) == 9 && data().palette.size() == 11, data().palette);
        for (int i = 0; i < 6; i++) wheel(-1);
        rest(4);
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(20, () -> MC.screen == null);
        rest(8);
        shot("choose-11-pointer");
    }

    static void glass() {
        fresh(BAR);
        server(() -> me().getInventory().add(new ItemStack(ModRegistry.HOURGLASS.get(), 9)));
        pages();
        until(40, () -> MC.screen instanceof BookScreen);
        rest(12);
        point(4, 4);
        rest(2);
        shot("glass-0-without");
        int from = game(() -> {
            var all = menu().slots;
            for (int i = BookMenu.OWN; i < all.size(); i++) if (all.get(i).getItem().is(ModRegistry.HOURGLASS.get())) return i;
            return -1;
        });
        check("it is in the bag", from >= 0, from);
        slot(from, true);
        rest(4);
        check("shift-click puts five in one place and four in the other", server(() -> data().tools.getStackInSlot(3).getCount() == 5 && data().tools.getStackInSlot(4).getCount() == 4), data().rack().glasses());
        shot("glass-1-nine");
        server(() -> data().tools.setStackInSlot(4, ItemStack.EMPTY));
        rest(4);
        var s = game(() -> menu().slots.get(BookMenu.OWN - 1));
        var on = (BookScreen) MC.screen;
        aim(on.getGuiLeft() + s.x + 8, on.getGuiTop() + s.y + 8);
        rest(2);
        shot("glass-2-tip");
        for (var code : new String[]{"pt_br", "de_de", "fr_fr", "ru_ru", "ja_jp", "zh_cn", "ko_kr", "pl_pl", "es_es"}) {
            game(() -> runo.client.Words.choose(code));
            rest(3);
            shot("glass-3-" + code);
        }
        game(() -> runo.client.Words.choose("game"));
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
        look(0, Land.GROUND + 14, 30);
        rest(20);
        film("glass-4-floating", 3, 8);

        // The same work with ten of them is over in less than a third of the time.
        int[] took = new int[2];
        for (int n = 0; n < 2; n++) {
            stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5); // the work lifts who is in its way, and who flies does not come down when it is undone
            int left = n == 0 ? 10 : 0;
            server(() -> {
                for (int i = 3; i < 5; i++) data().tools.setStackInSlot(i, left == 0 ? ItemStack.EMPTY : new ItemStack(ModRegistry.HOURGLASS.get(), left / 2));
            });
            page(Page.PLAIN);
            look(1.5, Land.height(1, 0) + 1, 0.5);
            button(USE, true);
            rest(3);
            look(6.5, Land.height(6, 3) + 1, 3.5, 10);
            button(USE, false);
            rest(8);
            int most = drawn();
            tap(code("key.runo.execute"));
            var done = until(1200, () -> server(() -> runo.book.Works.of(level().getServer()).byBook(me().getUUID()) != null)) ? 1 : 0;
            long t = level().getGameTime();
            if (n == 0) shot("glass-5-working");
            check("done", finish(1200) && done == 1, server(() -> {
                var j = runo.book.Works.of(level().getServer()).byBook(me().getUUID());
                return j == null ? "nothing to be done" : j.status + " " + j.missing + ", " + j.remaining() + " of " + j.total + ", aside " + j.aside;
            }));
            took[n] = (int) (level().getGameTime() - t);
            System.out.println("[playtest] " + left + " hourglasses: " + most + " blocks in " + took[n] + " ticks");
            tap(code("key.runo.undo"));
            rest(4);
            finish(1200);
            rest(10);
        }
        check("ten make it much faster", took[0] * 1.6 < took[1], took[0] + " against " + took[1]);

        // The Monolith has places for them too.
        give(new ItemStack(ModRegistry.HOURGLASS.get(), 9));
        var c = new BlockPos(-4, Land.height(-4, -6) + 1, -6);
        server(() -> {
            for (int i = 0; i < 3; i++) level().setBlock(c.above(i), ModRegistry.MONOLITH.get().defaultBlockState().setValue(runo.block.MonolithBlock.PART, i), 3);
            ((runo.block.MonolithBlockEntity) level().getBlockEntity(c)).setEnergy(1_000_000);
        });
        tap(code("key.runo.book"));
        rest(6);
        stand(-6.5, -8, -3.5, c.getY() + 1.4, -5.5);
        click(USE);
        check("the Monolith opens", until(20, () -> MC.screen instanceof MonolithScreen), MC.screen);
        rest(6);
        shot("glass-6-monolith-without");
        int bag = game(() -> {
            var all = menu().slots;
            for (int i = 0; i < all.size(); i++) if (all.get(i).container == MC.player.getInventory() && all.get(i).getItem().is(ModRegistry.HOURGLASS.get())) return i;
            return -1;
        });
        slot(bag, true);
        rest(6);
        check("all nine go into the stone", server(() -> ((runo.block.MonolithBlockEntity) level().getBlockEntity(c)).tempo().placing()) > runo.Config.MONOLITH_PLACING.get() * 7.2, "no");
        for (var code : new String[]{"game", "pt_br", "de_de", "fr_fr", "ru_ru", "ja_jp", "zh_cn", "ko_kr", "pl_pl", "es_es"}) {
            game(() -> runo.client.Words.choose(code));
            rest(3);
            shot("glass-7-" + code);
        }
        var on2 = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) MC.screen;
        for (var code : new String[]{"game", "pt_br", "ru_ru"}) {
            game(() -> runo.client.Words.choose(code));
            aim(on2.getGuiLeft() + 150, on2.getGuiTop() + 9);
            rest(3);
            shot("glass-7-why-" + code);
            aim(on2.getGuiLeft() + 9 + 4 * 20 + 8, on2.getGuiTop() + 44);
            rest(3);
            shot("glass-7-tip-" + code);
        }
        game(() -> runo.client.Words.choose("game"));
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
        rest(4);
        shot("glass-8-stone");
        tap(code("key.runo.book"));
        rest(8);
        server(() -> level().destroyBlock(c, false));
    }

    /** How high the rows of hearts and food have got to, once everything is drawn. */
    private static int[] rows() {
        return game(() -> new int[]{((ForgeGui) MC.gui).leftHeight, ((ForgeGui) MC.gui).rightHeight});
    }

    static void strip() {
        fresh(BAR);
        server(() -> {
            for (var s : List.of(Map.entry(EquipmentSlot.HEAD, Items.IRON_HELMET), Map.entry(EquipmentSlot.CHEST, Items.IRON_CHESTPLATE), Map.entry(EquipmentSlot.LEGS, Items.IRON_LEGGINGS))) me().setItemSlot(s.getKey(), new ItemStack(s.getValue()));
            me().setHealth(13);
            me().getFoodData().setFoodLevel(15);
            me().giveExperienceLevels(27);
            data().tools.setStackInSlot(3, new ItemStack(ModRegistry.HOURGLASS.get(), 3));
            data().tools.getStackInSlot(0).setDamageValue(900);
            data().tools.getStackInSlot(2).setDamageValue(Items.DIAMOND_AXE.getMaxDamage() - 4);
            data().changed();
        });
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        game(() -> MC.getToasts().clear());
        tap(code("key.runo.book"));
        rest(24);
        var closed = rows();
        shot("strip-0-closed");
        tap(code("key.runo.book"));
        film("strip-1-opening", 4, 3);
        rest(20);
        var open = rows();
        shot("strip-2-open");
        check("hearts, armour and food go up with the book open", open[0] - closed[0] == 18 && open[1] - closed[1] == 18, closed[0] + "," + closed[1] + " to " + open[0] + "," + open[1]);
        for (var p : BAR) {
            page(p);
            rest(14);
            shot("strip-3-" + p.name().toLowerCase(java.util.Locale.ROOT));
        }
        // One tool alone, and one that is used up.
        server(() -> {
            data().lock = 0;
            data().changed();
        });
        rest(6);
        shot("strip-4-locked");
        server(() -> {
            data().lock = -1;
            for (int i = 0; i < 3; i++) data().tools.setStackInSlot(i, ItemStack.EMPTY);
            data().changed();
        });
        rest(6);
        shot("strip-5-no-tools");
        server(() -> {
            data().tools.setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
            data().tools.setStackInSlot(1, new ItemStack(Items.NETHERITE_SHOVEL));
            data().changed();
        });
        // While it works, the tool that is out glows and its bar goes down.
        page(Page.PLAIN);
        look(1.5, Land.height(1, 0) + 1, 0.5);
        button(USE, true);
        rest(3);
        look(6.5, Land.height(6, 3) + 1, 3.5, 10);
        button(USE, false);
        rest(8);
        tap(code("key.runo.execute"));
        film("strip-6-working", 4, 6);
        finish(900);
        rest(24);
        int was = server(() -> data().tools.getStackInSlot(1).getDamageValue() + data().tools.getStackInSlot(0).getDamageValue()), told = game(() -> {
            var f = runo.client.ClientBook.class.getDeclaredField("book");
            f.setAccessible(true);
            return ((runo.net.ToClient.Book) f.get(null)).tools().stream().mapToInt(ItemStack::getDamageValue).sum();
        });
        check("how worn the tools are is up to date", was > 0 && told == was, told + " of " + was);
        int scale = game(() -> MC.options.guiScale().get());
        for (int s : new int[]{2, 4}) {
            game(() -> {
                MC.options.guiScale().set(s);
                MC.resizeDisplay();
            });
            rest(6);
            shot("strip-7-scale-" + s);
        }
        game(() -> {
            MC.options.guiScale().set(scale);
            MC.resizeDisplay();
        });
        for (var code : new String[]{"pt_br", "de_de", "ru_ru", "ja_jp"}) {
            game(() -> runo.client.Words.choose(code));
            page(code.equals("de_de") ? Page.SPROUT : Page.STAKE);
            rest(14);
            shot("strip-8-" + code);
        }
        game(() -> runo.client.Words.choose("game"));
        // On a horse there is another bar in the same place.
        server(() -> {
            var horse = EntityType.HORSE.create(level());
            horse.setTamed(true);
            horse.moveTo(me().getX(), me().getY(), me().getZ());
            horse.equipSaddle(net.minecraft.sounds.SoundSource.NEUTRAL);
            level().addFreshEntity(horse);
            me().startRiding(horse, true);
        });
        rest(16);
        shot("strip-9-riding");
        server(() -> {
            var on = me().getVehicle();
            me().stopRiding();
            if (on != null) on.discard();
            me().experienceLevel = 0;
            me().setHealth(20);
            me().getFoodData().setFoodLevel(20);
            for (var s : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS}) me().setItemSlot(s, ItemStack.EMPTY);
            for (int i = 3; i < 5; i++) data().tools.setStackInSlot(i, ItemStack.EMPTY);
            data().changed();
        });
        rest(6);
    }

    /** How far from flat the land would be with what is drawn: what each column is above or below the middle of them all, added up. */
    private static int rough(int x0, int z0, int r) {
        return server(() -> {
            var h = new java.util.ArrayList<Integer>();
            for (int i = -r; i <= r; i++) for (int k = -r; k <= r; k++) {
                int y = Land.GROUND + 16;
                while (!seen(new BlockPos(x0 + i, y, z0 + k)).blocksMotion()) y--;
                h.add(y);
            }
            double mean = h.stream().mapToInt(Integer::intValue).average().orElseThrow();
            return (int) Math.round(h.stream().mapToDouble(y -> Math.abs(y - mean)).sum());
        });
    }

    private static net.minecraft.world.level.block.state.BlockState seen(BlockPos p) {
        for (var d : data().drafts) if (d != null && d.map.cells.containsKey(p.asLong())) return d.map.cells.get(p.asLong());
        return level().getBlockState(p);
    }

    private static int wind() {
        return game(() -> {
            var f = Class.forName("runo.client.Gesture").getDeclaredField("wind");
            f.setAccessible(true);
            return f.getInt(null);
        });
    }

    /** The key makes the wind stronger and, with the sneak key, softer; the same stroke levels more or less of a hill. */
    static void gale() {
        fresh(SHAPING);
        hover(-9, Land.GROUND + 14, -9, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.WIND);
        rest(8);
        check("it begins in the middle", wind() == 3, wind());
        shot("gale-0-middle");
        down(sneak());
        rest(2);
        for (int i = 0; i < 4; i++) {
            wheel(1);
            rest(2);
        }
        for (int i = 0; i < 2; i++) tap(code("key.runo.mode"));
        up(sneak());
        rest(4);
        check("softer with the sneak key", wind() == 1, wind());
        hover(-9, Land.GROUND + 14, -9, 0.5, Land.height(0, 0) + 1, 0.5); // who flies goes down with that key
        int before = rough(0, 0, 5);
        var after = new int[5];
        for (int n = 1; n <= 5; n++) {
            check("strength " + n, wind() == n, wind());
            click(USE);
            rest(10);
            after[n - 1] = rough(0, 0, 5);
            shot("gale-1-strength-" + n);
            while (drawn() > 0) {
                tap(code("key.runo.undo"));
                rest(4);
            }
            if (n < 5) tap(code("key.runo.mode"));
            rest(4);
        }
        boolean falls = after[0] <= before && after[3] < after[1]; // a softer one only takes away what sticks out
        for (int n = 1; n < 5; n++) falls &= after[n] <= after[n - 1];
        check("each strength leaves it flatter than the one before", falls && after[4] < before * 0.85, before + " to " + java.util.Arrays.toString(after));
        // Held at full strength: the plain that was asked for.
        button(USE, true);
        for (int i = 0; i < 10; i++) look(-1 + i % 3, Land.height(0, 0) + 1, -1 + i / 3, 6);
        shot("gale-2-held");
        button(USE, false);
        rest(10);
        check("held, a hill comes out nearly flat", rough(0, 0, 5) < before / 2, before + " to " + rough(0, 0, 5));
        shot("gale-3-flat");
        tap(code("key.runo.mode"));
        rest(4);
        check("after the strongest comes the softest", wind() == 1, wind());
        for (var code : new String[]{"pt_br", "de_de", "fr_fr", "ru_ru", "ja_jp", "zh_cn", "ko_kr", "pl_pl", "es_es"}) {
            game(() -> runo.client.Words.choose(code));
            page(Page.PLAIN);
            page(Page.WIND);
            rest(12);
            shot("gale-4-" + code);
        }
        game(() -> runo.client.Words.choose("game"));
    }

    private static final int PICK = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE;

    private static net.minecraft.world.item.Item held() {
        return server(() -> me().getMainHandItem().getItem());
    }

    private static boolean bare() {
        return game(() -> field(clientBook(), "bare")).equals(true);
    }

    private static Object clientBook() throws ReflectiveOperationException {
        var f = Class.forName("runo.client.ClientBook").getDeclaredField("book");
        f.setAccessible(true);
        return f.get(null);
    }

    /** The button that picks blocks, with the book open: the block goes to the hand, is put by hand, and the rune comes back. */
    static void grab() {
        fresh(Page.PLAIN, Page.WIND);
        server(() -> {
            me().getInventory().clearContent();
            me().getInventory().setItem(0, new ItemStack(ModRegistry.GRIMOIRE_DIAMOND.get()));
            me().getInventory().setItem(20, new ItemStack(Items.BRICKS, 40));
            me().getInventory().setItem(3, new ItemStack(Items.DIRT, 30));
            me().getInventory().selected = 5;
            for (int i = 0; i < 3; i++) level().setBlock(new BlockPos(-8, Land.height(-8, -11) + 1 + i, -11), (i == 1 ? Blocks.OBSIDIAN : Blocks.BRICKS).defaultBlockState(), 3);
        });
        stand(-10, -14, -7.5, Land.height(-8, -11) + 1.5, -10.5);
        page(Page.PLAIN);
        rest(8);
        shot("grab-0-tool");
        click(PICK);
        rest(10);
        check("a block from the bag comes to the hand", held() == Items.BRICKS, held());
        check("and the tool makes room for it", bare(), bare());
        check("the book stays open", server(() -> data().open), "closed");
        shot("grab-1-by-hand");
        int had = server(() -> me().getInventory().countItem(Items.BRICKS));
        look(-8.5, Land.height(-9, -12) + 1, -11.5);
        rest(4);
        var on = aim().immutable();
        click(USE);
        rest(8);
        check("it is put by hand", server(() -> BlockPos.betweenClosedStream(on.offset(-1, 0, -1), on.offset(1, 1, 1)).anyMatch(c -> level().getBlockState(c).is(Blocks.BRICKS))) && server(() -> me().getInventory().countItem(Items.BRICKS)) == had - 1, on);
        check("and nothing is drawn", drawn() == 0, drawn());
        shot("grab-2-put");
        // Far beyond the reach of the arm.
        look(-14.5, Land.height(-15, 2) + 1, 2.5);
        rest(4);
        click(PICK);
        rest(8);
        check("from afar too, and grass that nobody has is earth", held() == Items.DIRT, held());
        // Something that is not there.
        look(-7.5, Land.height(-8, -11) + 2.5, -10.5);
        rest(4);
        click(PICK);
        rest(8);
        check("what one does not have stays where it is", held() == Items.DIRT, held());
        shot("grab-3-none");
        // The way back: one notch of the wheel, which only brings the rune.
        wheel(-1);
        rest(8);
        check("the wheel brings the rune back, the same one", !bare() && server(() -> data().page) == 0, server(() -> data().page));
        click(PICK);
        rest(6);
        tap(GLFW.GLFW_KEY_1);
        rest(8);
        check("so does the number of the page in use", !bare(), bare());
        // In the air it only gives the tool back.
        look(-7.5, Land.height(-8, -11) + 1.5, -10.5);
        click(PICK);
        rest(6);
        check("again by hand", bare(), bare());
        look(-10, Land.GROUND + 60, -13.5);
        rest(4);
        click(PICK);
        rest(6);
        check("pointed at nothing, it gives the rune back", !bare(), bare());
        // On a page without anything.
        page(Page.PLAIN);
        tap(GLFW.GLFW_KEY_5);
        rest(8);
        shot("grab-4-empty-page");
        look(-7.5, Land.height(-8, -11) + 1.5, -10.5);
        rest(4);
        click(PICK);
        rest(8);
        check("on an empty page too", held() == Items.BRICKS, held());
        shot("grab-5-empty-page-by-hand");
        // From what is only drawn.
        server(() -> me().getInventory().setItem(21, new ItemStack(Items.MOSS_BLOCK, 12)));
        page(Page.PLAIN);
        hover(-9, Land.GROUND + 12, -9, 0.5, Land.height(0, 0) + 1, 0.5);
        button(USE, true);
        look(5.5, Land.height(5, 3) + 1, 3.5, 12);
        button(USE, false);
        rest(10);
        var spot = server(() -> {
            BlockPos best = null;
            for (var d : data().drafts) if (d != null) for (var e : d.map.cells.entrySet()) {
                var c = BlockPos.of(e.getKey());
                if (!e.getValue().isAir() && seen(c.above()).isAir() && seen(c.above(2)).isAir() && (best == null || c.distToCenterSqr(me().getEyePosition()) < best.distToCenterSqr(me().getEyePosition()))) best = c;
            }
            if (best != null) for (var d : data().drafts) if (d != null && d.map.cells.containsKey(best.asLong())) {
                d.map.put(best.asLong(), Blocks.MOSS_BLOCK.defaultBlockState(), false);
                runo.book.Grimoire.sendAll(me(), data());
            }
            return best;
        });
        check("something is drawn over the ground", spot != null, drawn());
        look(spot.getX() + 0.5, spot.getY() + 1, spot.getZ() + 0.5);
        rest(8);
        shot("grab-6-over-a-drawing");
        click(PICK);
        rest(8);
        check("what is only drawn can be picked", held() == Items.MOSS_BLOCK, held() + " at " + spot);
        // The key of the book still opens it, and closing the book leaves the block in the hand.
        pages();
        check("the key opens the pages", until(40, () -> MC.screen instanceof runo.client.BookScreen), MC.screen);
        rest(10);
        shot("grab-7-screen");
        pages();
        check("and closes them", until(40, () -> MC.screen == null), MC.screen);
        tap(code("key.runo.book"));
        rest(20);
        check("with the book closed the block is still in the hand", held() == Items.MOSS_BLOCK, held());
        tap(code("key.runo.book"));
        rest(20);
        check("opened again, it has the rune", !bare(), bare());
        for (var code : new String[]{"pt_br", "de_de", "fr_fr", "ru_ru", "ja_jp", "zh_cn", "ko_kr", "pl_pl", "es_es"}) {
            game(() -> runo.client.Words.choose(code));
            page(Page.WIND);
            page(Page.PLAIN);
            click(PICK);
            rest(14);
            shot("grab-8-" + code);
        }
        game(() -> runo.client.Words.choose("game"));
    }
}
