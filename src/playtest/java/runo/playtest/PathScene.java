package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import runo.book.Page;
import runo.core.Op;

import java.util.HashMap;
import java.util.List;
import java.util.Random;

import static runo.playtest.Hands.*;
import static runo.playtest.MoldScene.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** Ways as people draw them, over real hills, and what they look like when they are made: from above, from the side, and from where one walks. */
final class PathScene {
    private static final Page[] BAR = {Page.TRAIL, Page.STAKE, Page.PLAIN, Page.WIND};

    private PathScene() {}

    private static int high(double x, double z) {
        return server(() -> level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(x), (int) Math.floor(z)));
    }

    private static void at(double x, double z, int ticks) {
        look(x, high(x, z), z, ticks);
    }

    /** Sets those posts, and ends with the last one. Gives what the light showed before it was drawn. */
    private static HashMap<Long, BlockState> posts(double[]... all) {
        HashMap<Long, BlockState> seen = null;
        for (var p : all) {
            at(p[0], p[1], 6);
            rest(3);
            if (p == all[all.length - 1]) seen = ghost();
            click(USE);
            rest(3);
        }
        click(USE);
        rest(10);
        return seen;
    }

    /** With the button down along those points, by a hand that trembles. */
    private static HashMap<Long, BlockState> hand(int seed, double tremble, double[]... all) {
        var r = new Random(seed);
        at(all[0][0], all[0][1], 6);
        button(USE, true);
        rest(7);
        for (int i = 1; i < all.length; i++) {
            double far = Math.hypot(all[i][0] - all[i - 1][0], all[i][1] - all[i - 1][1]);
            for (double d = 2; d <= far; d += 2) at(all[i - 1][0] + (all[i][0] - all[i - 1][0]) * d / far + tremble * r.nextGaussian(), all[i - 1][1] + (all[i][1] - all[i - 1][1]) * d / far + tremble * r.nextGaussian(), 1);
        }
        rest(4);
        var seen = ghost();
        button(USE, false);
        rest(10);
        return seen;
    }

    private static void pay() {
        server(() -> {
            var need = new HashMap<Block, Integer>();
            for (var s : data().drafts[0].map.cells.values()) if (!s.isAir() && s.getBlock().asItem() != net.minecraft.world.item.Items.AIR) need.merge(s.getBlock(), s.hasProperty(net.minecraft.world.level.block.SlabBlock.TYPE) && s.getValue(net.minecraft.world.level.block.SlabBlock.TYPE) == net.minecraft.world.level.block.state.properties.SlabType.DOUBLE ? 2 : 1, Integer::sum);
            me().getInventory().clearContent();
            me().getInventory().setItem(0, book(2));
            for (var e : need.entrySet()) for (int left = e.getValue(); left > 0; left -= 64) me().getInventory().add(new ItemStack(e.getKey(), Math.min(64, left)));
        });
    }

    private static void make(String what) {
        tap(code("key.runo.execute"));
        check(what + " is made", finish(1500), "still working");
        check("all of it", drawn() == 0, drawn());
        rest(10);
    }

    /** The largest step from one block of the floor to the next, and how many blocks of it stand alone. */
    private static void walked(String what, HashMap<Long, BlockState> plan, java.util.function.Predicate<BlockState> floor) {
        var top = new HashMap<Long, Integer>();
        plan.forEach((k, s) -> {
            if (floor.test(s)) top.merge(BlockPos.asLong(BlockPos.getX(k), 0, BlockPos.getZ(k)), BlockPos.getY(k), Math::max);
        });
        int most = 0, alone = 0;
        for (var e : top.entrySet()) {
            int by = 0;
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                var n = top.get(BlockPos.of(e.getKey()).relative(d).asLong());
                if (n == null) continue;
                by++;
                most = Math.max(most, Math.abs(n - e.getValue()));
            }
            if (by < 2) alone++;
        }
        check(what + ": no step is higher than one, and nothing sticks out", most <= 1 && alone <= 2 && top.size() > 40, most + " high, " + alone + " alone, of " + top.size());
    }

    /** Only the land: no hand, no words, and no hints over it. */
    private static void bare(String name) {
        game(() -> MC.options.hideGui = true);
        rest(3);
        shot(name);
        game(() -> MC.options.hideGui = false);
    }

    private static HashMap<Long, BlockState> plan() {
        return server(() -> new HashMap<>(data().drafts[0].map.cells));
    }

    /** On the ground: by hand up and down the hills, post by post between the trees, and one that was picked. */
    static void ground() {
        fresh(BAR);
        page(Page.TRAIL);
        int g = Land.height(0, 0);
        hover(-20, g + 24, -34, -8, g, -12);
        var seen = hand(3, 0.8, new double[]{-36, -20}, new double[]{-26, -16}, new double[]{-16, -8}, new double[]{-4, -10}, new double[]{6, -20}, new double[]{16, -18});
        shot("paths-0-by-hand");
        same("by hand", seen);
        walked("by hand", plan(), s -> s.is(Blocks.DIRT_PATH));
        make("the first");
        hover(-22, g + 12, 24, -14, g, 8);
        seen = posts(new double[]{-32.5, 6.5}, new double[]{-22.5, 8.5}, new double[]{-13.5, 14.5}, new double[]{-3.5, 8.5}, new double[]{5.5, 12.5});
        same("between the trees", seen);
        walked("between the trees", plan(), s -> s.is(Blocks.DIRT_PATH));
        make("the second");
        server(() -> {
            data().palette.clear();
            data().palette.addAll(List.of(Blocks.STONE_BRICKS.defaultBlockState(), Blocks.COBBLESTONE.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState()));
            data().changed();
        });
        rest(4);
        hover(4, g + 20, -30, 2, g, -4);
        seen = posts(new double[]{-10.5, -28.5}, new double[]{-2.5, -20.5}, new double[]{0.5, -8.5}, new double[]{-4.5, 2.5}, new double[]{8.5, 3.5});
        same("paved", seen);
        walked("paved", plan(), s -> !s.isAir() && !s.is(Blocks.DIRT) && !s.is(Blocks.GRASS_BLOCK));
        pay();
        make("the third");
        hover(-8, g + 42, -6.1, -8, g, -6);
        rest(40);
        bare("paths-1-above");
        hover(-34, g + 13, -30, -12, g, -8);
        rest(30);
        bare("paths-2-side");
        double[][] eye = {{-30, -17.6, -16, -8}, {0.5, -14, 0.5, -6}, {-20.5, 9.5, -12, 14}};
        for (int i = 0; i < eye.length; i++) {
            var e = eye[i];
            hover(e[0], high(e[0], e[1]), e[1], e[2], high(e[2], e[3]) + 1, e[3]);
            rest(20);
            bare("paths-3-walk-" + i);
        }
    }

    /** A lake from north to south, with a shore on each side. */
    static void water(int g) {
        server(() -> { // shallow at its edge, and too deep to stand in after a few steps
            for (int x = -24; x <= 24; x++) for (int z = -26; z <= 26; z++) {
                int deep = (int) Math.round(Mth.clamp((13 - Math.abs(x + 1.5 * Math.sin(z * 0.25))) * 0.9, 0, 6)), bed = g - deep;
                for (int y = g - 9; y <= g + 14; y++) level().setBlock(new BlockPos(x, y, z), (y < bed - 2 ? Blocks.STONE : y < bed ? Blocks.DIRT : y == bed ? deep > 0 ? Blocks.SAND : Blocks.GRASS_BLOCK : y <= g ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2);
            }
        });
    }

    /** Over the ground, with a lake in the way: where the water is deep it is a bridge by itself, and nobody asked for one. */
    static void lake() {
        fresh(BAR);
        page(Page.TRAIL);
        int g = Land.height(0, 0);
        water(g);
        rest(10);
        var names = List.of("earth", "gravel", "garden");
        double[][][] at = {{{-19.5, -15.5}, {0.5, -9.5}, {19.5, -14.5}}, {{-19.5, 2.5}, {19.5, 0.5}}, {{-19.5, 17.5}, {2.5, 13.5}, {19.5, 18.5}}};
        for (int i = 0; i < at.length; i++) {
            boolean gravel = i == 1;
            server(() -> {
                data().palette.clear();
                if (gravel) data().palette.add(Blocks.GRAVEL.defaultBlockState());
                data().changed();
            });
            rest(4);
            if (i == 2) {
                enter();
                card("runo.mold.garden");
                use();
            }
            check(names.get(i) + ": it is told to go over the ground", (int) kept("Gesture", "way") == Op.GROUND, kept("Gesture", "way"));
            hover(-6, g + 16, at[i][0][1] - 19, 0, g, at[i][0][1]);
            var seen = posts(at[i]);
            shot("lake-0-" + names.get(i));
            same(names.get(i), seen);
            var plan = plan();
            int floor = 0, low = 0, earth = 0;
            for (var e : plan.entrySet()) {
                var p = BlockPos.of(e.getKey());
                if (Math.abs(p.getX()) > 8 || e.getValue().isAir()) continue;
                if (p.getY() == g + 1) floor++;
                if (p.getY() < g) low++;
                if (e.getValue().is(Blocks.DIRT) || e.getValue().is(Blocks.SAND)) earth++;
            }
            check(names.get(i) + ": over the water it is a floor on piers, and no wall of earth", floor > 30 && low > 0 && low < floor && earth == 0, floor + " of floor, " + low + " under the water, " + earth + " of earth");
            walked(names.get(i), plan, s -> !s.isAir() && !s.is(Blocks.DIRT) && !s.is(Blocks.GRASS_BLOCK) && !s.is(Blocks.SAND) && s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO) || s.is(Blocks.DIRT_PATH));
            pay();
            server(() -> { // a path of earth is paid with earth
                for (int k = 0; k < 6; k++) me().getInventory().add(new ItemStack(Blocks.DIRT, 64));
            });
            make(names.get(i));
        }
        int fallen = server(() -> level().getEntitiesOfClass(net.minecraft.world.entity.item.FallingBlockEntity.class, me().getBoundingBox().inflate(60)).size());
        check("nothing of it falls", fallen == 0, fallen);
        hover(-26, g + 9, -30, 0, g, -8);
        rest(40);
        bare("lake-1-side");
        hover(0.5, g + 44, 0.4, 0.5, g, 0.5);
        rest(20);
        bare("lake-2-above");
        for (int i = 0; i < at.length; i++) {
            double x = -17, z = at[i][0][1];
            hover(x, g + 2.6, z, 4, g + 1, i == 1 ? 1.5 : z - 4);
            rest(12);
            bare("lake-3-walk-" + names.get(i));
        }
        hover(-3, g - 1.4, -19, 0, g - 1, -10);
        rest(30);
        bare("lake-4-under");
        enter();
        card("runo.screen.molds.without");
        use();
    }

    /** Over water and over nothing, with ends that are not of one height. */
    static void over() {
        fresh(BAR);
        page(Page.TRAIL);
        int g = Land.height(0, 0);
        server(() -> { // a valley with a river in it, whose east side is two blocks higher
            for (int x = -20; x <= 20; x++) for (int z = -30; z <= 30; z++) {
                int bank = x < 0 ? g : g + 2, deep = (int) Math.round(Math.max(0, 9 - Math.max(0, Math.abs(x + 1.5 * Math.sin(z * 0.2)) - 5) * 1.3)), top = bank - deep;
                for (int y = g - 12; y <= g + 14; y++) level().setBlock(new BlockPos(x, y, z), (y < top - 2 ? Blocks.STONE : y < top ? Blocks.DIRT : y == top ? deep > 5 ? Blocks.SAND : Blocks.GRASS_BLOCK : y <= g - 5 ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2);
            }
        });
        rest(10);
        way(Op.BRIDGE);
        double[][][] at = {{{-14.5, -22.5}, {14.5, -20.5}}, {{-14.5, -11.5}, {14.5, -12.5}}, {{-15.5, 0.5}, {-2.5, 3.5}, {14.5, 0.5}}, {{-14.5, 13.5}, {14.5, 11.5}}};
        var names = List.of("plain", "arched", "stepped", "wooden");
        server(() -> {
            data().palette.clear();
            data().palette.addAll(List.of(Blocks.STONE_BRICKS.defaultBlockState()));
            data().changed();
        });
        rest(4);
        for (int i = 0; i < at.length; i++) {
            if (i == 2) way(Op.STEPPED_BRIDGE);
            if (i == 3) {
                way(Op.GROUND);
                enter();
                card("runo.mold.wood");
                use();
                check("the wooden one is a bridge at once", (int) kept("Gesture", "way") == Op.BRIDGE, kept("Gesture", "way"));
            }
            double z = at[i][0][1];
            hover(-6, g + 14, z - 14, 0, g, z);
            at(at[i][0][0], at[i][0][1], 6);
            rest(3);
            click(USE);
            rest(3);
            if (i == 1) for (int k = 0; k < 4; k++) wheel(1);
            HashMap<Long, BlockState> seen = null;
            for (int k = 1; k < at[i].length; k++) {
                at(at[i][k][0], at[i][k][1], 6);
                rest(4);
                seen = ghost();
                click(USE);
                rest(3);
            }
            click(USE);
            rest(10);
            same(names.get(i), seen);
            var plan = plan();
            int from = (int) Math.ceil(at[i][0][0]), holes = 0;
            for (int x = from; x <= 13; x++) {
                boolean some = false;
                for (var e : plan.entrySet()) some |= BlockPos.getX(e.getKey()) == x && !e.getValue().isAir() && BlockPos.getY(e.getKey()) >= g - 1;
                if (!some) holes++;
            }
            check(names.get(i) + ": its floor goes from one end to the other", holes == 0, holes + " holes");
            pay();
            make(names.get(i));
        }
        hover(-1, g + 8, -44, 0, g - 1, -20);
        rest(40);
        bare("over-0-north");
        hover(-24, g + 6, -17, 0, g - 1, -14);
        rest(20);
        bare("over-1-plain-and-arched");
        hover(-22, g + 7, 22, 0, g - 1, 8);
        rest(20);
        bare("over-2-stepped-and-wooden");
        hover(0.5, g + 40, 0.4, 0.5, g, 0.5);
        rest(20);
        bare("over-3-above");
        for (int i = 0; i < 4; i++) {
            double x = -13, z = at[i][0][1];
            hover(x - 2, g + 1.2, z, 4, g + 2, at[i][1][1]);
            rest(12);
            bare("over-4-walk-" + names.get(i));
        }
        enter();
        card("runo.screen.molds.without");
        use();
        check("the plain path is on the ground again", (int) kept("Gesture", "way") == Op.GROUND, kept("Gesture", "way"));
    }

    /** A street and a bridge of slabs, stairs and grass, all picked at once: each piece lies where it fits. */
    static void street() {
        fresh(BAR);
        page(Page.TRAIL);
        int g = Land.height(0, 0);
        server(() -> { // hills on one side, and a valley with a river on the other
            for (int x = -30; x <= 30; x++) for (int z = -30; z <= 30; z++) {
                double hill = z < 2 ? 6 * Math.exp(-(Mth.square(x + 4) + Mth.square(z + 16)) / 90.0) + 3 * Math.exp(-(Mth.square(x - 20) + Mth.square(z + 10)) / 60.0) : 0;
                int deep = z < 6 ? 0 : (int) Math.round(Math.max(0, 9 - Math.max(0, Math.abs(x) - 5) * 1.3)), top = g + (int) Math.round(hill) - deep;
                for (int y = g - 12; y <= g + 14; y++) level().setBlock(new BlockPos(x, y, z), (y < top - 2 ? Blocks.STONE : y < top ? Blocks.DIRT : y == top ? deep > 5 ? Blocks.SAND : Blocks.GRASS_BLOCK : z >= 6 && y <= g - 5 ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2);
            }
            data().palette.clear();
            data().palette.addAll(List.of(Blocks.STONE_BRICK_SLAB.defaultBlockState(), Blocks.BLACKSTONE_SLAB.defaultBlockState(), Blocks.STONE_BRICK_STAIRS.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState()));
            data().changed();
        });
        rest(10);
        way(Op.GROUND);
        hover(-4, g + 22, -36, -3, g, -14);
        var seen = posts(new double[]{-24.5, -8.5}, new double[]{-10.5, -20.5}, new double[]{2.5, -14.5}, new double[]{8.5, -1.5});
        same("a street of slabs and stairs", seen);
        shot("street-0-drawn");
        var plan = plan();
        check("its stairs climb, and lie nowhere else", fits(plan), "one of them does not");
        check("there are stairs in it", plan.values().stream().filter(s -> s.is(Blocks.STONE_BRICK_STAIRS)).count() > 8, plan.size());
        pay();
        make("the street");
        hover(20, g + 20, -34, 20, g, -12); // and one that goes right between two sides of the world
        seen = posts(new double[]{8.5, -23.5}, new double[]{29.5, -2.5});
        same("a street on a slant", seen);
        check("its stairs climb too", fits(plan()), "one of them does not");
        pay();
        make("the slanted one");
        way(Op.BRIDGE);
        hover(-2, g + 14, 0, 0, g, 16);
        at(-14.5, 16.5, 6);
        rest(3);
        click(USE);
        rest(3);
        for (int k = 0; k < 4; k++) wheel(1);
        at(14.5, 18.5, 6);
        rest(4);
        seen = ghost();
        click(USE);
        rest(3);
        click(USE);
        rest(10);
        same("a bridge of them", seen);
        plan = plan();
        check("on the bridge too", fits(plan), "one of them does not");
        shot("street-1-bridge-drawn");
        pay();
        make("the bridge");
        hover(-4, g + 17, -36, -3, g, -14);
        rest(30);
        bare("street-2-above");
        hover(-19, g + 7, -21, -8, g + 3, -17);
        rest(20);
        bare("street-3-up-the-hill");
        hover(4, g + 9, -24, 2, g + 3, -14);
        rest(20);
        bare("street-4-down-the-hill");
        hover(-16, g + 5, 6, -2, g, 17);
        rest(20);
        bare("street-5-bridge");
        hover(10, g + 8, -29, 20, g + 1, -12);
        rest(20);
        bare("street-7-slant");
        hover(20, g + 17, -12.4, 20, g, -12);
        rest(20);
        bare("street-8-slant-above");
        hover(-15, g + 2.5, 16.5, 0, g + 3, 17.4);
        rest(20);
        bare("street-6-on-the-bridge");
        way(Op.GROUND);
        server(() -> {
            data().palette.clear();
            data().changed();
        });
    }

    /** Whether each of the stairs begins on a floor that is one block lower, and has nothing over it. */
    private static boolean fits(HashMap<Long, BlockState> plan) {
        return server(() -> {
            java.util.function.Function<BlockPos, BlockState> there = p -> plan.getOrDefault(p.asLong(), level().getBlockState(p));
            for (var e : plan.entrySet()) {
                if (!(e.getValue().getBlock() instanceof net.minecraft.world.level.block.StairBlock)) continue;
                var p = BlockPos.of(e.getKey());
                var back = p.relative(e.getValue().getValue(net.minecraft.world.level.block.StairBlock.FACING).getOpposite());
                if (!there.apply(back).isAir() || there.apply(back.below()).isAir() || !there.apply(p.above()).isAir()) return false;
            }
            return true;
        });
    }

    private static void way(int to) {
        for (int i = 0; i < 6 && (int) kept("Gesture", "way") != to; i++) {
            tap(code("key.runo.mode"));
            rest(4);
        }
        check("the mode key goes there", (int) kept("Gesture", "way") == to, kept("Gesture", "way"));
    }

    /** Somebody who never saw the molds, with nothing to go by but what the screen says: from the rune in the hand to a bridge that stands. */
    static void molds() {
        int had = game(() -> MC.options.guiScale().get());
        scale(4); // as large as the window lets it be
        try {
            throughMolds();
        } finally {
            scale(had);
        }
    }

    private static void scale(int to) {
        game(() -> {
            MC.options.guiScale().set(to);
            MC.resizeDisplay();
        });
        rest(4);
    }

    private static void throughMolds() {
        fresh(BAR);
        int g = Land.height(0, 0);
        TrailScene.canyon(g);
        rest(10);
        hover(-3, g + 13, -19, 0, g + 2, 0);
        page(Page.TRAIL);
        rest(12);
        shot("molds-0-in-hand");
        rest(320); // the hints are gone by now
        shot("molds-0-later");
        down(code("key.runo.mode"));
        check("the fan opens", until(40, () -> (boolean) kept("Modes", "open")), "it does not"); // by the clock, and not by the ticks
        rest(3);
        wheel(1); // back over the first one is the last
        rest(8);
        shot("molds-1-fan");
        check("the wheel only went to the door", (int) kept("Gesture", "way") == Op.GROUND, kept("Gesture", "way"));
        up(code("key.runo.mode"));
        check("letting go there opens the molds", until(20, MoldScene::open), MC.screen);
        point(4, 4);
        rest(8);
        shot("molds-2-open");
        rest(30);
        runo.Runo.LOG.info("[molds] {} pictures a second with all the small models", game(() -> MC.getFps()));
        int had = server(() -> data().molds.size());
        card("runo.mold.garden");
        shot("molds-3-garden");
        card("runo.mold.wall");
        point(4, 4);
        rest(4);
        shot("molds-4-wall");
        card("runo.mold.lane");
        rest(4);
        check("looking at the ready ones takes no place in the book", server(() -> data().molds.size()) == had, server(() -> data().molds.size()));
        card("runo.mold.wood");
        take(Blocks.STONE_BRICKS, "stone bricks");
        MoldScene.at(0, 0);
        rest(3);
        shot("molds-5-over-it");
        click(HIT);
        rest(2);
        check("a click paints over it at once", mold().at(0, 0, 0).is(Blocks.STONE_BRICKS), mold().at(0, 0, 0));
        point(4, 4);
        rest(3);
        shot("molds-6-painted");
        use();
        shot("molds-7-back");
        saved();
        check("it is a bridge now", (int) kept("Gesture", "way") == Op.BRIDGE, kept("Gesture", "way"));
        var seen = over(g, 0.5, 2.5);
        shot("molds-8-drawn");
        same("the wooden bridge", seen);
        pay();
        make("the wooden bridge");
        hover(-12, g + 8, -12, 0, g + 1, 1);
        rest(30);
        bare("molds-9-made");

        // One that is ready and in no book yet: used as it is, on the ground.
        enter();
        card("runo.mold.garden");
        use();
        check("now the book has it", until(40, () -> server(() -> data().molds.size()) == had + 1), server(() -> data().molds.size()));
        check("and the trail is on the ground again", (int) kept("Gesture", "way") == Op.GROUND, kept("Gesture", "way"));
        hover(-30, g + 16, -32, -22, g, -18);
        seen = posts(new double[]{-38.5, -20.5}, new double[]{-28.5, -14.5}, new double[]{-18.5, -20.5});
        same("the garden path", seen);
        pay();
        make("the garden path");
        hover(-36, g + 9, -31, -27, g, -17);
        rest(30);
        bare("molds-10-garden");
        enter();
        card("runo.mold.wall");
        use();
        hover(-30, g + 20, 34, -24, g, 22);
        seen = posts(new double[]{-38.5, 16.5}, new double[]{-26.5, 24.5}, new double[]{-12.5, 22.5});
        same("the wall", seen);
        pay();
        make("the wall");
        hover(-38, g + 11, 36, -24, g + 2, 22);
        rest(30);
        bare("molds-11-wall");
        enter();
        card("runo.screen.molds.without");
        point(4, 4);
        rest(4);
        shot("molds-12-plain");
        use();
        check("and back to the plain path", mold() == null && server(() -> data().mold) == -1, mold());
    }

    private static HashMap<Long, BlockState> over(int g, double z0, double z1) {
        hover(-3, g + 13, -19, 0, g + 2, 0);
        return posts(new double[]{-8, z0}, new double[]{8.5, z1});
    }
}
