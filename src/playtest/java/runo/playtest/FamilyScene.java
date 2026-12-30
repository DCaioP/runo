package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import org.lwjgl.glfw.GLFW;
import runo.book.Grimoire;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.Words;
import runo.core.Choice;
import runo.core.Family;
import runo.net.ToServer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** A hut of oak is drawn, and it is to be of something else: on the list, one click takes every piece of it along, and what is going to change is seen before that. */
final class FamilyScene {
    /** On the leaf: the strip of the family, the first line of what is on offer under it and under the way to leave it out, and a line of the bill. */
    private static final int FIRST = 14 + 2, STRIP = 47, OFFER = 108, SEARCH = 72, LINE = 157 + 40;
    private static final BlockPos AT = new BlockPos(16, -54, 12);

    private FamilyScene() {}

    private static Object field(Object of, String name) {
        return game(() -> {
            var f = (of instanceof Class<?> c ? c : of.getClass()).getDeclaredField(name);
            f.setAccessible(true);
            return f.get(of instanceof Class<?> ? null : of);
        });
    }

    /** What is drawn on the server, block by block. */
    private static Map<Long, BlockState> hut() {
        return server(() -> {
            var m = new TreeMap<Long, BlockState>();
            for (var d : data().drafts) if (d != null) m.putAll(d.map.cells);
            return m;
        });
    }

    private static Map<Block, Integer> kinds() {
        return kinds(hut());
    }

    private static Map<Block, Integer> kinds(Map<Long, BlockState> hut) {
        var m = new HashMap<Block, Integer>();
        for (var s : hut.values()) if (!s.isAir()) m.merge(s.getBlock(), 1, Integer::sum);
        return m;
    }

    private static boolean of(String wood) {
        return kinds().keySet().stream().anyMatch(b -> b.getDescriptionId().contains("." + wood + "_") || b.getDescriptionId().contains("_" + wood + "_"));
    }

    private static Object choosing() {
        return MC.screen instanceof BookScreen s ? field(s, "choosing") : null;
    }

    /** What the pieces on the strip are seen as. */
    private static List<Block> strip() {
        var c = choosing();
        if (c == null) return List.of();
        return ((List<?>) field(field(c, "kin"), "all")).stream().map(o -> (Block) field(o, "now")).toList();
    }

    private static boolean along() {
        return (boolean) game(() -> {
            var f = Class.forName("runo.client.Kin").getDeclaredField("along");
            f.setAccessible(true);
            return f.get(null);
        });
    }

    /** The hut, remembered and laid on the level spot, and somebody in the air before it. */
    private static void draw(ItemStack... bag) {
        fresh(Page.PLATE, Page.STAKE, Page.PLUMB, Page.PLAIN, Page.WIND, Page.MOSS);
        page(Page.PLATE);
        hover(26.5, -48.5, 3.5, 20.5, -52, 15);
        server(() -> {
            for (var p : BlockPos.betweenClosed(10, -55, 6, 31, -36, 28)) level().setBlock(p, p.getY() == -55 ? Blocks.GRASS_BLOCK.defaultBlockState() : Blocks.AIR.defaultBlockState(), 2 | 16);
            var up = AT.above(11);
            for (var p : BlockPos.betweenClosed(up.below(), up.offset(Hut.WIDE - 1, -1, Hut.DEEP - 1))) level().setBlock(p, Blocks.STONE.defaultBlockState(), 2 | 16); // a door does not stand on air
            Hut.build(level(), up);
            var to = up.offset(Hut.WIDE - 1, Hut.HIGH - 1, Hut.DEEP - 1);
            Grimoire.select(me(), BoundingBox.fromCorners(up, to));
            Grimoire.point(me(), ToServer.Use.COPY, up, Direction.UP, 0);
            for (var p : BlockPos.betweenClosed(up.below(), to)) level().setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
            Grimoire.point(me(), ToServer.Use.PASTE, AT.offset(Hut.WIDE / 2, 0, Hut.DEEP / 2), Direction.UP, 0);
            data().selection = null;
            data().changed();
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, i <= bag.length ? bag[i - 1].copy() : ItemStack.EMPTY);
        });
        page(Page.STAKE); // the plate would show the hut it remembers under the crosshair, over the one that is drawn
        rest(24);
        game(() -> MC.getToasts().clear());
        check("the hut is drawn", drawn() > 150, drawn());
    }

    private static void list() {
        tap(code("key.runo.blocks"));
        check("the key opens the list", until(30, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(12);
    }

    /** Clicks on a line of the bill, rolling down to it when it is further on. */
    private static void line(Item of) {
        var s = (BookScreen) MC.screen;
        for (int i = 0; i < 12; i++) {
            int y = game(() -> {
                for (var l : (List<?>) field(s, "bill")) if (((ItemStack) field(l, "item")).is(of)) return (int) field(l, "y");
                return -1;
            });
            if (y >= 0) {
                press(LINE, y + 8);
                rest(6);
                return;
            }
            aim(s.getGuiLeft() + LINE, s.getGuiTop() + 150);
            wheel(-1);
            rest(2);
        }
        check("the bill has a line for " + of, false, "none");
    }

    private static void search(String text) {
        press(FIRST + 60, SEARCH + 5);
        for (int i = 0; i < 24; i++) tap(GLFW.GLFW_KEY_BACKSPACE);
        type(text);
        rest(4);
    }

    /** The pointer goes over that one, wherever it is on the leaf. */
    private static void over(Block b) {
        var s = (BookScreen) MC.screen;
        var found = (List<?>) field(choosing(), "found");
        int n = found.indexOf(b);
        check(b + " is on offer, at sight", n >= 0 && n < 30, n + " of " + found.size());
        aim(s.getGuiLeft() + FIRST + n % 6 * 19 + 8, s.getGuiTop() + OFFER + n / 6 * 19 + 8);
        rest(8);
    }

    private static void away() {
        point(4, 4);
        rest(8);
    }

    private static void close() {
        for (int i = 0; i < 4 && MC.screen != null; i++) {
            tap(GLFW.GLFW_KEY_ESCAPE);
            rest(4);
        }
    }

    static void run() {
        draw(new ItemStack(Items.STONE_BRICKS, 64), new ItemStack(Items.STONE_BRICKS, 64), new ItemStack(Items.STONE_BRICK_STAIRS, 64), new ItemStack(Items.STONE_BRICK_STAIRS, 32), new ItemStack(Items.STONE_BRICK_SLAB, 5), new ItemStack(Items.SPRUCE_PLANKS, 20));
        var oak = hut();
        shot("family-0-oak");
        list();
        line(Items.OAK_PLANKS);
        away();
        var there = strip();
        check("the strip has the other pieces of oak", there.contains(Blocks.OAK_STAIRS) && there.contains(Blocks.OAK_SLAB) && there.contains(Blocks.OAK_FENCE) && there.contains(Blocks.OAK_DOOR) && !there.contains(Blocks.OAK_PLANKS), there);
        shot("family-1-list");
        over(Blocks.STONE_BRICKS);
        check("each is seen as what it will be, and what stays is itself", strip().containsAll(List.of(Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICK_WALL, Blocks.OAK_DOOR)) && !strip().contains(Blocks.OAK_STAIRS), strip());
        check("and nothing has changed yet", hut().equals(oak), "it has");
        shot("family-2-before-the-click");
        film("family-2-turn", 1, 1);

        // Without them: one click on the strip.
        press(FIRST + 60, STRIP + 4);
        rest(4);
        check("a click on the strip, and they stay", !along(), along());
        over(Blocks.STONE_BRICKS);
        check("which is seen as well", strip().equals(there), strip());
        shot("family-3-alone");
        click(HIT);
        check("only the planks changed", until(20, () -> kinds().containsKey(Blocks.STONE_BRICKS)) && kinds().containsKey(Blocks.OAK_STAIRS) && !kinds().containsKey(Blocks.STONE_BRICK_STAIRS), kinds());
        rest(8);
        press(14 + 117 - 6, 204 + 4);
        check("undone from the leaf", until(20, () -> hut().equals(oak)), kinds());
        close();

        // All together.
        list();
        line(Items.OAK_PLANKS);
        press(FIRST + 60, STRIP + 14);
        check("another click, and they go along", along(), along());
        over(Blocks.STONE_BRICKS);
        click(HIT);
        check("stairs, slabs and fence went along", until(20, () -> kinds().containsKey(Blocks.STONE_BRICK_STAIRS)) && kinds().containsKey(Blocks.STONE_BRICK_SLAB) && kinds().containsKey(Blocks.STONE_BRICK_WALL) && !kinds().containsKey(Blocks.OAK_STAIRS) && !kinds().containsKey(Blocks.OAK_FENCE), kinds());
        check("the door is still a door", kinds().containsKey(Blocks.OAK_DOOR), kinds());
        rest(4);
        shot("family-4-changed-pointer-there");
        away();
        shot("family-4-changed");
        close();
        shot("family-5-bricks");
        tap(code("key.runo.undo"));
        check("one step back", until(20, () -> hut().equals(oak)), kinds());
        rest(4);

        // From a piece of it, by its name, to another wood: not even the trunks stay.
        list();
        line(Items.OAK_STAIRS);
        search("spruce stairs");
        over(Blocks.SPRUCE_STAIRS);
        shot("family-6-from-the-stairs");
        click(HIT);
        check("nothing of it is oak any more", until(20, () -> !of("oak")) && kinds().containsKey(Blocks.SPRUCE_LOG) && kinds().containsKey(Blocks.STRIPPED_SPRUCE_LOG) && kinds().containsKey(Blocks.SPRUCE_BUTTON), kinds());
        away();
        shot("family-7-spruce");
        close();
        rest(4);
        shot("family-8-spruce");

        // In creative, and done.
        game(() -> MC.player.connection.sendCommand("gamemode creative"));
        rest(8);
        list();
        line(Items.SPRUCE_PLANKS);
        search("");
        away();
        shot("family-9-creative");
        search("cherry");
        over(Blocks.CHERRY_PLANKS);
        shot("family-9-creative-cherry");
        click(HIT);
        check("in creative too", until(20, () -> kinds().containsKey(Blocks.CHERRY_STAIRS)) && !of("spruce"), kinds());
        close();
        var cherry = hut();
        tap(code("key.runo.execute"));
        check("it is made", finish(900) && until(20, () -> drawn() == 0), "still working, " + drawn());
        rest(20);
        int wrong = server(() -> {
            int n = 0;
            for (var e : cherry.entrySet()) if (level().getBlockState(BlockPos.of(e.getKey())) != e.getValue()) n++;
            return n;
        });
        check("and is what was drawn", wrong == 0, wrong + " of " + cherry.size());
        shot("family-10-made");
        server(() -> me().setGameMode(GameType.SURVIVAL));
        rest(6);
    }

    /** With whatever other mods are there: how many of their pieces belong somewhere, and the same hut out of what up to four of them have. */
    static void mods() {
        var pick = new java.util.LinkedHashMap<String, Block>();
        game(() -> {
            long at = System.nanoTime();
            var f = new Family(MC.level.getRecipeManager(), MC.level.registryAccess());
            System.out.println("[playtest] families found out in " + (System.nanoTime() - at) / 1_000_000 + " ms, of " + BuiltInRegistries.BLOCK.size() + " blocks");
            var all = new TreeMap<String, List<Block>>();
            for (var b : BuiltInRegistries.BLOCK) if (Choice.follows(b.defaultBlockState(), b.defaultBlockState()) && BuiltInRegistries.BLOCK.getKey(b).getPath().matches(".*(stairs?|slab|wall|fence|gate|door|button|pressure_plate|pane)(_.*)?"))
                all.computeIfAbsent(BuiltInRegistries.BLOCK.getKey(b).getNamespace(), x -> new java.util.ArrayList<>()).add(b);
            all.forEach((mod, l) -> {
                var lost = l.stream().filter(b -> f.place(b) == null).map(b -> BuiltInRegistries.BLOCK.getKey(b).getPath()).toList();
                System.out.println("[playtest] " + mod + ": " + (l.size() - lost.size()) + " of " + l.size() + " pieces are of a family; not " + lost.stream().limit(24).toList());
                if (!mod.equals("minecraft") && !mod.equals("runo_playtest") && pick.size() < 4) for (var b : l) {
                    var p = f.place(b);
                    if (p == null || p.kind() != Family.Kind.STAIRS || !Choice.can(p.of().defaultBlockState()) || !BuiltInRegistries.BLOCK.getKey(p.of()).getNamespace().equals(mod)) continue;
                    var c = f.change(Blocks.OAK_PLANKS, p.of());
                    var slab = c == null ? null : f.with(Blocks.OAK_SLAB, c);
                    if (slab == null) continue;
                    pick.put(mod, p.of());
                    break;
                }
            });
            return null;
        });
        System.out.println("[playtest] to be built of " + pick);
        check("some mod has a family of its own", !pick.isEmpty(), pick);
        pick.forEach((mod, b) -> {
            draw();
            var oak = hut();
            var key = game(() -> BuiltInRegistries.BLOCK.getKey(b));
            list();
            line(Items.OAK_PLANKS);
            search(key.toString());
            over(b);
            shot("mods-" + mod + "-0");
            var seen = strip();
            click(HIT);
            check("a hut of " + key, until(20, () -> kinds().containsKey(b)) && !kinds().containsKey(Blocks.OAK_STAIRS) && !kinds().containsKey(Blocks.OAK_SLAB), kinds());
            check("as the strip said", kinds().keySet().containsAll(seen), seen + " and " + kinds());
            int turned = 0;
            var now = hut();
            for (var e : oak.entrySet()) if (e.getValue().is(Blocks.OAK_STAIRS)) {
                var s = now.get(e.getKey());
                if (s != null && s.hasProperty(StairBlock.FACING) && s.getValue(StairBlock.FACING) == e.getValue().getValue(StairBlock.FACING) && s.getValue(StairBlock.HALF) == e.getValue().getValue(StairBlock.HALF)) turned++;
            }
            check("every stair looks where it looked", turned == kinds(oak).get(Blocks.OAK_STAIRS), turned);
            close();
            server(() -> me().setGameMode(GameType.CREATIVE));
            rest(8);
            tap(code("key.runo.execute"));
            check("it is made", finish(900) && until(20, () -> drawn() == 0), "still working, " + drawn());
            rest(20);
            int wrong = server(() -> {
                int n = 0;
                for (var e : now.entrySet()) if (level().getBlockState(BlockPos.of(e.getKey())) != e.getValue()) n++;
                return n;
            });
            check("and is what was drawn", wrong == 0, wrong + " of " + now.size());
            shot("mods-" + mod + "-1");
            server(() -> me().setGameMode(GameType.SURVIVAL));
            rest(4);
        });
    }

    /** The strip, and what it says over a block that takes some of them, in every language and at the size that asks the most. */
    static void words() {
        draw(new ItemStack(Items.STONE_BRICKS, 64), new ItemStack(Items.STONE_BRICKS, 64), new ItemStack(Items.STONE_BRICK_STAIRS, 64), new ItemStack(Items.STONE_BRICK_STAIRS, 32), new ItemStack(Items.STONE_BRICK_SLAB, 5));
        int was = game(() -> MC.options.guiScale().get());
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        rest(6);
        for (var code : Words.all()) {
            game(() -> Words.choose(code));
            rest(2);
            list();
            line(Items.OAK_PLANKS);
            over(Blocks.STONE_BRICKS);
            shot("kin-0-" + code);
            aim(((BookScreen) MC.screen).getGuiLeft() + FIRST + 40, ((BookScreen) MC.screen).getGuiTop() + STRIP + 4);
            rest(4);
            shot("kin-1-" + code);
            close();
        }
        game(() -> Words.choose("game"));
        game(() -> {
            MC.options.guiScale().set(was);
            MC.resizeDisplay();
        });
        rest(6);
        tap(code("key.runo.clear"));
        rest(4);
    }
}
