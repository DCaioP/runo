package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import runo.book.Page;
import runo.client.Words;
import runo.core.BlockMap;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.LinesScene.pick;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** Hollow inside, turned on in the fan with the key and the wheel: a hill that costs less, is built, walked into and taken back; a dune, a pillar and a valley. */
final class HollowScene {
    private static final Page[] BAR = {Page.MOUNTAIN, Page.SPROUT, Page.PLAIN, Page.WELL};

    private HollowScene() {}

    private static void ground(int g, BlockState top, BlockState below) {
        server(() -> {
            for (int x = -34; x <= 34; x++)
                for (int z = -26; z <= 34; z++)
                    for (int y = Land.GROUND; y <= g + 34; y++) {
                        var at = new BlockPos(x, y, z);
                        var s = y > g ? Blocks.AIR.defaultBlockState() : y == g ? top : y > g - 5 ? below : Blocks.STONE.defaultBlockState(); // stone at the bottom: sand would go on falling
                        if (level().getBlockState(at) != s) level().setBlock(at, s, 2 | 16);
                    }
        });
    }

    private static int built() {
        return server(() -> {
            int n = 0;
            for (var d : data().drafts) if (d != null) n += d.map.built();
            return n;
        });
    }

    private static int empty() {
        return server(() -> {
            int n = 0;
            for (var d : data().drafts) if (d != null) n += d.map.hollows();
            return n;
        });
    }

    private static Map<Long, BlockState> all() {
        return server(() -> {
            var m = new HashMap<Long, BlockState>();
            for (var d : data().drafts) if (d != null) m.putAll(d.map.cells);
            return m;
        });
    }

    /** Presses there and looks up to there, and says what was seen just before the button was let go. */
    private static Map<Long, BlockState> pull(double x, double y, double z, double up, String shot) {
        look(x, y, z, 5);
        rest(6);
        if (shot != null) shot(shot + "-aim");
        button(USE, true);
        rest(2);
        look(x, up, z, 10);
        for (int i = 0; i < 3 && shot != null; i++) {
            rest(4);
            shot(shot + "-light-" + i);
        }
        rest(5);
        if (shot != null) shot(shot + "-pull");
        var seen = game(() -> kept("Gesture", "ghost") instanceof BlockMap m ? new HashMap<>(m.cells) : new HashMap<Long, BlockState>());
        button(USE, false);
        until(60, () -> drawn() > 0); // a server that is behind takes its time
        rest(14);
        return seen;
    }

    private static Map<Long, BlockState> pull(double x, double y, double z, double up) {
        return pull(x, y, z, up, null);
    }

    private static void wiped() {
        tap(code("key.runo.clear"));
        rest(6);
    }

    private static int inBag() {
        return server(() -> me().getInventory().countItem(Items.DIRT) + me().getInventory().countItem(Items.COBBLESTONE) + me().getInventory().countItem(Items.GRASS_BLOCK) + me().getInventory().countItem(Items.SAND) + me().getInventory().countItem(Items.SANDSTONE));
    }

    /** Level land, the fast book, and the Mountain in the hand. */
    private static int begin() {
        fresh(BAR);
        int g = Land.height(0, 0);
        ground(g, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        server(() -> {
            me().getInventory().setItem(0, book(2));
            for (int i = 9; i < 36; i++) me().getInventory().setItem(i, new ItemStack(i < 23 ? Items.DIRT : Items.COBBLESTONE, 64));
        });
        hover(0, g + 17, -30, 0, g, 4);
        page(Page.MOUNTAIN);
        rest(16);
        return g;
    }

    /** The same picture twice, the second one with nothing before it. */
    private static void both(String name) {
        shot(name);
        game(() -> {
            MC.options.hideGui = true;
            return null;
        });
        rest(2);
        shot(name + "-bare");
        game(() -> {
            MC.options.hideGui = false;
            return null;
        });
    }

    static void run() {
        int g = begin();
        while ((int) kept("Gesture", "heap") != 0) tap(code("key.runo.mode"));
        brush(4);
        rest(6);

        // Full, as always, and then the same one hollow.
        pull(0.5, g + 1, 4.5, g + 17);
        int full = drawn();
        check("it is full unless one asks", full > 1000 && empty() == 0, full + " with " + empty() + " empty");
        shot("hollow-0-full");
        wiped();
        pick("hollow");
        check("the fan turns it on", game(() -> ((java.util.Set<?>) kept("Gesture", "HOLLOW")).contains(Page.MOUNTAIN)), kept("Gesture", "HOLLOW"));
        shot("hollow-1-asked");
        var seen = pull(0.5, g + 1, 4.5, g + 17, "hollow-2");
        int put = built(), left = empty();
        runo.Runo.LOG.info("[hollow] full " + full + ", hollow " + put + ", saves " + left);
        check("hollow, it is the same hill", put + left == full, put + " and " + left + " of " + full);
        check("and costs less", put < full * 2 / 3, put + " of " + full);
        check("what is drawn is what was seen", seen.equals(all()), seen.size() + " and " + all().size());
        both("hollow-3-drawn");

        // Undone and drawn again.
        LinesScene.undo();
        check("undo takes it back", drawn() == 0, drawn());
        LinesScene.redo();
        check("and it comes again as it was", built() == put && empty() == left, built() + " and " + empty());

        var before = server(() -> {
            var m = new HashMap<Long, BlockState>();
            for (int x = -34; x <= 34; x++) for (int z = -26; z <= 34; z++) for (int y = g - 6; y <= g + 30; y++) m.put(BlockPos.asLong(x, y, z), level().getBlockState(new BlockPos(x, y, z)));
            return m;
        });
        int bag = inBag();
        tap(code("key.runo.execute"));
        rest(20);
        shot("hollow-4-work");
        check("it gets built", finish(3000) && until(20, () -> drawn() == 0), drawn() + " left");
        rest(10);
        check("the bag paid for the skin alone", bag - inBag() == put, bag - inBag() + " of " + put);
        var plan = seen;
        check("every block of the skin stands, and the inside is empty", server(() -> plan.entrySet().stream().allMatch(e -> level().getBlockState(BlockPos.of(e.getKey())).isAir() == (e.getValue() == BlockMap.HOLLOW))), "not so");
        shot("hollow-5-built");

        // Cut through the middle, only for whoever looks: it all goes back afterwards.
        var half = new HashMap<BlockPos, BlockState>();
        server(() -> {
            for (var e : plan.entrySet()) {
                var at = BlockPos.of(e.getKey());
                if (at.getZ() >= 4) continue;
                half.put(at, level().getBlockState(at));
                level().setBlock(at, Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        });
        hover(0, g + 8, -16, 0, g + 5, 4);
        rest(10);
        both("hollow-6-section");
        server(() -> half.forEach((at, s) -> level().setBlock(at, s, 2 | 16)));

        // A door, dug with the Well at the foot of it, and in one goes.
        int foot = server(() -> {
            for (int z = -20; z < 4; z++) if (!level().isEmptyBlock(new BlockPos(0, g + 3, z))) return z;
            return 0;
        });
        hover(0.5, g + 2, foot - 7, 0.5, g + 3.5, foot);
        page(Page.WELL);
        rest(6);
        brush(-8);
        brush(1);
        rest(4);
        button(USE, true);
        rest(3);
        for (int i = 0; i < 9 && ((Number) kept("Gesture", "pull")).intValue() < 5; i++) wheel(1);
        rest(4);
        shot("hollow-7-door");
        button(USE, false);
        rest(12);
        check("a door is drawn", drawn() > 5, drawn());
        tap(code("key.runo.execute"));
        check("and dug", finish(2000) && until(20, () -> drawn() == 0), drawn() + " left");
        rest(8); // until the game has heard of the last of them
        check("it leads into the hill", game(() -> {
            for (int y = g + 1; y < g + 5; y++) if (MC.level.clip(new ClipContext(new Vec3(0.5, y + 0.5, foot - 6), new Vec3(0.5, y + 0.5, 5), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, MC.player)).getType() == HitResult.Type.MISS) return true;
            return false;
        }), "a wall behind it");
        hover(0.5, g + 2, foot - 4, 0.5, g + 3.5, foot + 4);
        rest(4);
        shot("hollow-7-open");
        server(() -> {
            level().setBlock(new BlockPos(0, g + 1, 8), Blocks.TORCH.defaultBlockState(), 2);
            level().setBlock(new BlockPos(-4, g + 1, 5), Blocks.TORCH.defaultBlockState(), 2);
        });
        hover(3.5, g + 1, 0, -2, g + 4, 9);
        rest(10);
        int sky = server(() -> level().getBrightness(net.minecraft.world.level.LightLayer.SKY, new BlockPos(3, g + 2, 8)));
        runo.Runo.LOG.info("[hollow] light of the sky inside, with the door open: " + sky);
        both("hollow-8-inside");
        server(() -> {
            level().setBlock(new BlockPos(0, g + 1, 8), Blocks.AIR.defaultBlockState(), 2);
            level().setBlock(new BlockPos(-4, g + 1, 5), Blocks.AIR.defaultBlockState(), 2);
        });
        hover(0, g + 17, -30, 0, g, 4);
        page(Page.MOUNTAIN);
        for (int i = 0; i < 2; i++) { // the door, and then the hill
            LinesScene.undo();
            check("the work is undone", finish(3000), "still undoing");
            rest(10);
        }
        rest(10);
        var odd = server(() -> before.entrySet().stream().filter(e -> earth(level().getBlockState(BlockPos.of(e.getKey()))) != earth(e.getValue())).map(e -> BlockPos.of(e.getKey()).toShortString() + " " + level().getBlockState(BlockPos.of(e.getKey())).getBlock()).limit(5).toList());
        check("the land is as it was", odd.isEmpty(), odd);
        check("and the bag too", inBag() == bag, inBag() + " of " + bag);
        pick("full");
        check("the fan turns it off", !game(() -> ((java.util.Set<?>) kept("Gesture", "HOLLOW")).contains(Page.MOUNTAIN)), kept("Gesture", "HOLLOW"));
    }

    /** Grass that was covered may be dirt by now. */
    private static BlockState earth(BlockState s) {
        return s.is(Blocks.GRASS_BLOCK) ? Blocks.DIRT.defaultBlockState() : s;
    }

    /** A larger brush, or a smaller one. */
    private static void brush(int by) {
        down(sneak());
        rest(1);
        wheel(by);
        up(sneak());
        rest(2);
    }

    /** A dune, that would come down if nothing held it; a pillar and what sticks out of a wall; and a valley that is filled. */
    static void others() {
        int g = begin();
        ground(g, Blocks.SAND.defaultBlockState(), Blocks.SAND.defaultBlockState());
        server(() -> {
            for (int i = 9; i < 36; i++) me().getInventory().setItem(i, new ItemStack(i < 25 ? Items.SAND : i < 32 ? Items.SANDSTONE : Items.DIRT, 64));
        });
        rest(10);
        brush(4);
        for (int i = 0; i < 3; i++) {
            tap(code("key.runo.mode"));
            rest(3);
        }
        pick("hollow");
        pull(0.5, g + 1, 4.5, g + 15);
        check("a dune is hollow too", empty() > 100, built() + " and " + empty());
        shot("hollow-9-dune");
        tap(code("key.runo.execute"));
        check("it gets built", finish(3000) && until(20, () -> drawn() == 0), drawn() + " left");
        rest(30);
        int falling = server(() -> level().getEntitiesOfClass(FallingBlockEntity.class, new AABB(-40, g - 20, -40, 40, g + 60, 40)).size());
        int top = server(() -> {
            for (int y = g + 40; y > g; y--) if (!level().isEmptyBlock(new BlockPos(0, y, 1))) return y - g;
            return 0;
        });
        check("and it stands", falling == 0 && top > 5, falling + " falling, " + top + " high");
        both("hollow-10-dune-stands");
        while ((int) kept("Gesture", "heap") != 0) {
            tap(code("key.runo.mode"));
            rest(2);
        }

        // The Sprout, up and then sideways.
        ground(g, Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.DIRT.defaultBlockState());
        page(Page.SPROUT);
        rest(8);
        brush(5);
        rest(4);
        pull(0.5, g + 1, 4.5, g + 13);
        int full = drawn();
        check("the Sprout is full unless one asks for it there", full > 100 && empty() == 0, full + " with " + empty() + " empty");
        wiped();
        pick("hollow");
        var seen = pull(0.5, g + 1, 4.5, g + 13, "hollow-11-sprout");
        runo.Runo.LOG.info("[hollow] sprout: full " + full + ", hollow " + built() + ", saves " + empty());
        check("the Sprout too", built() + empty() == full && empty() > 0, built() + " and " + empty() + " of " + full);
        check("as it was seen", seen.equals(all()), seen.size());
        shot("hollow-12-sprout-drawn");
        wiped();

        // The Plain, over a valley.
        server(() -> {
            for (int x = -14; x <= 14; x++) for (int z = -10; z <= 18; z++) for (int y = g; y > g - 9 + (Math.max(Math.abs(x), Math.abs(z - 4)) > 10 ? 4 : 0); y--) level().setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), 2 | 16);
        });
        page(Page.PLAIN);
        rest(8);
        brush(6);
        pick("hollow");
        look(0.5, g + 1, -13.5, 5);
        rest(6);
        button(USE, true);
        rest(3);
        for (double z = -10; z <= 16; z += 3) look(0.5, g + 1, z, 3);
        rest(5);
        shot("hollow-13-plain");
        button(USE, false);
        rest(14);
        runo.Runo.LOG.info("[hollow] plain: hollow " + built() + ", saves " + empty());
        check("the Plain fills a valley and leaves it hollow", empty() > 200 && built() > empty() / 2, built() + " and " + empty());
        shot("hollow-14-plain-drawn");
        wiped();
        page(Page.MOUNTAIN);
        rest(6);
        guide();
    }

    /** All that is said about it, in every language, with the letters as large as they are for many. */
    static void words() {
        int g = begin(), was = game(() -> MC.options.guiScale().get());
        brush(4);
        pick("hollow");
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        for (var code : game(() -> List.copyOf(Words.all()))) {
            game(() -> Words.choose(code));
            rest(4);
            game(() -> MC.getToasts().clear());
            look(0.5, g + 1, 4.5, 5);
            button(USE, true);
            rest(2);
            look(0.5, g + 17, 4.5, 8);
            rest(5);
            shot("hollow-words-" + code + "-pull");
            button(USE, false);
            until(60, () -> drawn() > 0);
            rest(14);
            shot("hollow-words-" + code + "-bill");
            leaf();
            rest(70);
            shot("hollow-words-" + code + "-leaf");
            game(() -> MC.setScreen(null));
            rest(4);
            wiped();
        }
        game(() -> {
            Words.choose("en_us");
            MC.options.guiScale().set(was);
            MC.resizeDisplay();
        });
        rest(6);
    }

    /** The leaf that tells about it, with the hill that is cut through. */
    private static void guide() {
        leaf();
        rest(24);
        for (int i = 0; i < 6; i++) {
            rest(20);
            shot("hollow-15-guide-" + i);
        }
        game(() -> MC.setScreen(null));
        rest(6);
    }

    private static void leaf() {
        game(() -> {
            var m = runo.client.GuideScreen.class.getDeclaredMethod("over", String.class, net.minecraft.network.chat.Component.class);
            m.setAccessible(true);
            return m.invoke(null, "runo.guide.mountain.5", net.minecraft.network.chat.Component.literal("the field"));
        });
    }
}
