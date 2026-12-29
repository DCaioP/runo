package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import runo.book.BookData;
import runo.book.Page;
import runo.book.Works;
import runo.core.Shape;
import runo.net.Net;
import runo.net.ToServer;
import runo.registry.ModRegistry;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/**
 * Every page at work, one after the other, each on land that suits it, for whoever films the screen meanwhile. Nothing is checked here but that the
 * works end, with nothing missing. {@code SHOW=river,tide} plays only those. What the log says after {@code [show]} is where to cut: the name of the page, {@code fast} and
 * {@code slow} around what takes long, and {@code end}, each with the hour in milliseconds.
 */
final class ShowScene {
    private static final String ONLY = java.util.Objects.requireNonNullElse(System.getenv("SHOW"), "");

    private ShowScene() {}

    // ---- the film

    private static void mark(String what) {
        System.out.println("[show] " + what + " " + System.currentTimeMillis());
    }

    /** A page, the land it is shown on, and what is done with it. */
    private static void take(Page p, Page with, Runnable land, Runnable play) {
        var name = p.name().toLowerCase(java.util.Locale.ROOT);
        take(name, land, play, p, with);
    }

    private static void take(String name, Runnable land, Runnable play, Page... bar) {
        if (!ONLY.isEmpty() && !List.of(ONLY.split(",")).contains(name)) return;
        fresh(bar);
        server(() -> {
            var d = data();
            me().getInventory().setItem(0, book(2));
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, ItemStack.EMPTY);
            d.glass.setStackInSlot(0, new ItemStack(ModRegistry.HOURGLASS.get(), 4));
            d.tools.setStackInSlot(0, new ItemStack(Items.NETHERITE_PICKAXE));
            d.tools.setStackInSlot(1, new ItemStack(Items.NETHERITE_SHOVEL));
            d.tools.setStackInSlot(2, new ItemStack(Items.NETHERITE_AXE));
            d.changed();
            level().setDayTime(3000);
        });
        land.run();
        page(bar[0]);
        int was = ways();
        sized = 0;
        rest(50); // for the light to settle and the last messages to go
        game(() -> MC.getToasts().clear());
        mark(name);
        play.run();
        rest(60); // the music of the work ends after the work
        mark("end");
        page(bar[0]); // as the other scenes find it
        for (int n = 0; n < 9 && ways() != was; n++) {
            tap(code("key.runo.mode"));
            rest(3);
        }
        if (sized != 0) size(-sized);
    }

    private static void bag(Item... all) {
        server(() -> {
            for (int i = 9; i < 36; i++) me().getInventory().setItem(i, new ItemStack(all[(i - 9) % all.length], all[(i - 9) % all.length].getDefaultInstance().getMaxStackSize()));
        });
    }

    private static void mix(Block... all) {
        server(() -> {
            data().palette.clear();
            for (var b : all) data().palette.add(b.defaultBlockState());
            data().changed();
        });
    }

    private static void work(int most) {
        tap(code("key.runo.execute"));
        rest(22);
        mark("fast");
        check("the work ends", finish(most), "still working");
        mark("slow");
        check("with nothing left to do", drawn() == 0, drawn() + " left");
        rest(16);
    }

    /** To one of the ways of the page in hand, through the fan, slowly enough to be read. */
    private static void way(int i) {
        down(code("key.runo.mode"));
        rest(12);
        for (int n = 0; n < 9 && ways() != i; n++) {
            wheel(-1);
            rest(4);
        }
        rest(9);
        up(code("key.runo.mode"));
        rest(9);
    }

    private static Page hand() {
        return server(() -> Page.of(data().pages.getStackInSlot(data().page)));
    }

    private static int ways() {
        var p = hand();
        return game(() -> {
            var m = Class.forName("runo.client.Modes").getDeclaredMethod("at", Page.class);
            m.setAccessible(true);
            return (int) m.invoke(null, p);
        });
    }

    /** How much the brush of the page in hand grew, to be given back. */
    private static int sized;

    private static void size(int by) {
        sized += by;
        down(sneak());
        rest(3);
        for (int i = 0; i < Math.abs(by); i++) {
            wheel(Integer.signum(by));
            rest(1);
        }
        up(sneak());
        rest(3);
    }

    /** Held down from one place to the others, as smooth as a hand. */
    private static void sweep(int ticks, double[]... to) {
        button(USE, true);
        rest(4);
        for (var t : to) look(t[0], t[1], t[2], ticks);
        rest(4);
        button(USE, false);
        rest(12);
    }

    private static double ground(double x, double z) {
        return Land.height((int) Math.floor(x), (int) Math.floor(z)) + 1;
    }

    private static double[] on(double x, double z) {
        return new double[]{x, ground(x, z), z};
    }

    private static void at(double x, double z, int ticks) {
        look(x, ground(x, z), z, ticks);
    }

    private interface Height {
        double at(int x, int z);
    }

    /** Land of another form, down to stone, with some grass and flowers on it. */
    private static void land(int g, Height h, Block top, Block under) {
        server(() -> {
            var r = net.minecraft.util.RandomSource.create(11);
            for (int x = -40; x <= 40; x++)
                for (int z = -34; z <= 44; z++) {
                    int t = g + (int) Math.round(h.at(x, z));
                    for (int y = g - 18; y <= g + 36; y++) level().setBlock(new BlockPos(x, y, z), (y > t ? Blocks.AIR : y == t ? top : y > t - 4 ? under : Blocks.STONE).defaultBlockState(), 2 | 16);
                    if (top == Blocks.GRASS_BLOCK && r.nextInt(14) == 0) level().setBlock(new BlockPos(x, t + 1, z), (r.nextInt(5) == 0 ? Blocks.CORNFLOWER : Blocks.GRASS).defaultBlockState(), 2 | 16);
                }
        });
        rest(20);
    }

    private static double hill(double x, double z, double high, double wide) {
        return high * Math.exp(-(x * x + z * z) / (wide * wide));
    }

    private static void turn(double x, double y, double z, double lx, double ly, double lz) {
        hover(x, y, z, lx, ly, lz);
    }

    // ---- the pages

    static void run() {
        game(() -> org.lwjgl.glfw.GLFW.glfwSetWindowPos(MC.getWindow().getWindow(), 0, 0)); // all of it on the screen
        server(() -> { // nothing to celebrate on the way
            var all = level().getServer();
            level().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, all);
            all.getCommands().performPrefixedCommand(me().createCommandSourceStack().withPermission(4).withSuppressedOutput(), "advancement grant @s everything");
            all.getCommands().performPrefixedCommand(me().createCommandSourceStack().withPermission(4).withSuppressedOutput(), "recipe give @s *");
        });
        rest(20);
        game(() -> MC.getToasts().clear());
        int g = Land.height(0, 0);
        take(Page.PLUMB, Page.MOUNTAIN, () -> {
            bag(Items.COBBLESTONE, Items.DIRT);
            land(g, (x, z) -> 1.5 * Math.sin(x * 0.2) + 2 * Math.cos(z * 0.16) + hill(x + 16, z - 24, 9, 9) + hill(x - 18, z - 26, 7, 10), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(0, g + 13, -16, -6, g, -2);
        }, () -> {
            look(-6, g + 2, -2, 8);
            rest(10);
            click(USE);
            rest(10);
            look(-14, g + 8, 20, 22);
            rest(14);
            look(12, g + 1, 8, 20);
            rest(10);
            way(1);
            look(0, g, 2, 14);
            rest(10);
            click(USE);
            rest(14);
            page(Page.MOUNTAIN);
            rest(8);
            look(11, g + 1, 6, 10);
            rest(6);
            button(USE, true);
            rest(3);
            look(11, g + 11, 6, 20);
            rest(8);
            button(USE, false);
            rest(26);
        });

        take(Page.STAKE, Page.MOSS, () -> turn(9, Land.height(8, 6) + 7, 4, 20, Land.height(20, 18) + 2, 18), () -> {
            look(20, Land.height(20, 18) + 3, 15.2, 12);
            rest(14);
            click(USE);
            rest(30);
            look(20, Land.height(20, 18) + 9, 17, 10);
            rest(10);
            button(HIT, true);
            rest(2);
            look(20, Land.height(20, 18) + 14, 17, 18);
            rest(4);
            button(HIT, false);
            rest(16);
            at(4.5, 10.5, 16);
            rest(6);
            sweep(24, on(-7.5, 20.5));
            rest(16);
        });

        take(Page.PLAIN, Page.MOSS, () -> {
            bag(Items.DIRT);
            land(g, (x, z) -> 2.2 * Math.sin(x * 0.42) * Math.cos(z * 0.37) + hill(x - 4, z - 24, 13, 9), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(-2, g + 14, -13, 0, g, 0);
        }, () -> {
            size(1);
            look(-6, g + 1, -3, 8);
            rest(6);
            sweep(16, new double[]{6, g + 1, -2}, new double[]{7, g + 1, 5}, new double[]{-5, g + 1, 5});
            work(900);
            way(4);
            look(2, g + 7, 18, 16);
            rest(12);
            sweep(14, new double[]{8, g + 6, 18}, new double[]{4, g + 11, 22}, new double[]{-3, g + 5, 18}, new double[]{3, g + 13, 24});
            work(900);
        });

        take(Page.WIND, Page.MOSS, () -> {
            bag(Items.DIRT, Items.AIR); // and room for what the wind takes
            land(g, (x, z) -> 3 * Math.sin(x * 0.9 + z * 0.3) * Math.cos(z * 0.8) + hill(x, z - 6, 5, 12), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(0, g + 15, -14, 0, g + 2, 0);
        }, () -> {
            way(4);
            size(3);
            look(-8, g + 2, -2, 8);
            sweep(26, new double[]{8, g + 2, -2}, new double[]{9, g + 3, 8}, new double[]{-8, g + 3, 8}, new double[]{0, g + 5, 4});
            work(900);
            rest(10);
        });

        take(Page.SLOPE, Page.MOSS, () -> {
            bag(Items.DIRT, Items.DIRT, Items.COBBLESTONE, Items.STONE_BRICKS, Items.STONE_BRICK_SLAB, Items.STONE_BRICK_STAIRS);
            land(g, (x, z) -> (z > 3 + Math.sin(x * 0.4) * 1.4 ? 9 : 0) + 0.8 * Math.sin(x * 0.3), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(-3, g + 14, -20, -2, g + 3, 0);
        }, () -> {
            look(-8, g + 1, -12, 10);
            rest(6);
            sweep(24, new double[]{-6, g + 10, 7});
            work(900);
            bag(Items.DIRT, Items.DIRT, Items.COBBLESTONE, Items.STONE_BRICKS, Items.STONE_BRICK_SLAB, Items.STONE_BRICK_STAIRS);
            mix(Blocks.STONE_BRICKS);
            way(1);
            look(6, g + 1, -12, 12);
            rest(6);
            sweep(24, new double[]{5, g + 10, 7});
            work(900);
            look(5, g + 5, -1, 14);
        });

        take(Page.SPROUT, Page.MOSS, () -> {
            bag(Items.DIRT, Items.OAK_PLANKS, Items.COBBLESTONE);
            server(() -> { // a wall to pull a whole face of
                for (int x = 6; x <= 14; x++) for (int y = -3; y <= 6; y++) for (int z = 2; z <= 7; z++) level().setBlock(new BlockPos(x, Land.height(10, 2) + y, z), Blocks.OAK_PLANKS.defaultBlockState(), 2);
                for (int x = -14; x < 6; x++) for (int z = -10; z < 12; z++) for (int y = 1; y < 14; y++) if (level().getBlockState(new BlockPos(x, Land.height(x, z) + y, z)).canBeReplaced()) level().setBlock(new BlockPos(x, Land.height(x, z) + y, z), Blocks.AIR.defaultBlockState(), 2);
            });
            turn(-2, g + 10, -17, -4, g, -2);
        }, () -> {
            at(-7.5, -2.5, 8);
            rest(8);
            button(USE, true);
            rest(3);
            look(-7.5, ground(-7.5, -2.5) + 6, -2.5, 20);
            rest(6);
            button(USE, false);
            rest(12);
            at(-0.5, 0.5, 10);
            rest(8);
            click(USE);
            rest(16);
            way(1);
            look(10, Land.height(10, 2) + 3, 2, 14);
            rest(12);
            button(USE, true);
            rest(2);
            for (int i = 0; i < 4; i++) {
                wheel(1);
                rest(4);
            }
            button(USE, false);
            rest(14);
            work(900);
        });

        take(Page.WELL, Page.MOSS, () -> {
            bag(Items.DIRT);
            server(() -> {
                for (int x = 4; x <= 16; x++) for (int y = -3; y <= 9; y++) for (int z = 2; z <= 10; z++) level().setBlock(new BlockPos(x, Land.height(10, 2) + y, z), Blocks.STONE.defaultBlockState(), 2);
            });
            turn(-2, g + 11, -15, -4, g, -2);
        }, () -> {
            at(-6.5, -2.5, 8);
            rest(8);
            button(USE, true);
            rest(3);
            look(-6.5, ground(-6.5, -2.5) - 6, -2.5, 18);
            rest(6);
            button(USE, false);
            rest(12);
            look(9.5, Land.height(10, 2) + 4, 2, 14);
            rest(8);
            size(1);
            button(USE, true);
            rest(2);
            for (int i = 0; i < 6; i++) {
                wheel(1);
                rest(3);
            }
            button(USE, false);
            rest(14);
            work(900);
        });

        take(Page.MOSS, Page.STAKE, () -> {
            bag(Items.SNOW_BLOCK, Items.SNOW_BLOCK, Items.STONE, Items.MOSS_BLOCK, Items.STONE);
            mix(Blocks.MOSS_BLOCK, Blocks.STONE, Blocks.STONE, Blocks.SNOW_BLOCK);
            land(g, (x, z) -> hill((x - 1) * 0.9, z - 8, 22, 10) + 1.4 * Math.sin(x * 0.7) * Math.cos(z * 0.6), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(1, g + 21, -21, 1, g + 9, 4);
        }, () -> {
            size(5);
            way(1);
            look(-9, g + 5, 3, 10);
            rest(6);
            sweep(16, new double[]{1, g + 6, 0}, new double[]{11, g + 5, 3}, new double[]{6, g + 13, 5}, new double[]{-4, g + 13, 5}, new double[]{1, g + 19, 7});
            work(1200);
            rest(10);
        });

        take(Page.PEBBLE, Page.MOSS, () -> {
            bag(Items.STONE, Items.DIRT, Items.ANDESITE);
            land(g, (x, z) -> 0.7 * Math.sin(x * 0.2 + z * 0.13), Blocks.GRASS_BLOCK, Blocks.DIRT);
            server(() -> {
                for (int x = -5; x <= 5; x++) for (int z = -3; z <= 5; z++) for (int y = 0; y <= 9; y++) level().setBlock(new BlockPos(x, g + y, z), (y < 3 ? Blocks.ANDESITE : Blocks.STONE).defaultBlockState(), 2);
            });
            turn(-9, g + 12, -13, 0, g + 5, 0);
        }, () -> {
            size(2);
            look(-5, g + 9.9, -3, 8);
            rest(6);
            sweep(16, new double[]{0, g + 9.9, -3}, new double[]{5.8, g + 9.9, -3}, new double[]{5.8, g + 9.9, 5}, new double[]{-4.9, g + 9.9, 5}, new double[]{-5, g + 6, -2}, new double[]{4, g + 7, -3});
            way(3);
            look(-2, g + 5, -3, 10);
            sweep(16, new double[]{4, g + 4, -3}, new double[]{-4.9, g + 5, 2});
            work(900);
        });

        take(Page.COMPASS, Page.MOSS, () -> {
            bag(Items.STONE_BRICKS, Items.MOSSY_STONE_BRICKS, Items.CRACKED_STONE_BRICKS);
            mix(Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS);
            land(g, (x, z) -> 0.6 * Math.sin(x * 0.25) + hill(x - 24, z - 26, 9, 10), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(0, g + 14, -18, 0, g + 2, 0);
        }, () -> {
            way(Shape.Kind.TOWER.ordinal());
            look(-8, g + 1, -2, 10);
            button(USE, true);
            rest(3);
            look(-4, g + 1, -2, 12);
            for (int i = 0; i < 6; i++) {
                wheel(1);
                rest(2);
            }
            rest(6);
            button(USE, false);
            rest(10);
            way(Shape.Kind.DOME.ordinal());
            look(7, g + 1, 0, 12);
            button(USE, true);
            rest(3);
            look(12.5, g + 1, 0, 14);
            rest(6);
            button(USE, false);
            rest(10);
            work(1200);
        });

        take(Page.TRAIL, Page.MOSS, () -> {
            bag(Items.DIRT, Items.COBBLESTONE, Items.STONE_BRICKS);
            land(g, (x, z) -> Math.abs(x - 7 - Math.sin(z * 0.3)) < 5 ? -8 : 1.6 * Math.sin(x * 0.16 + 1) * Math.cos(z * 0.13) + hill(x + 12, z - 22, 9, 10), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(-1, g + 17, -15, -4, g, 1);
        }, () -> {
            for (var p : new double[][]{{-15, -4}, {-8, 3}, {-9, 9}, {-2, 8}, {-0.5, 2}}) {
                look(p[0], aimed(p[0], p[1], g), p[1], 10);
                rest(4);
                click(USE);
                rest(4);
            }
            click(USE);
            rest(14);
            work(900);
            mix(Blocks.STONE_BRICKS);
            way(1);
            look(0.5, aimed(0.5, 2, g), 2, 10);
            rest(6);
            click(USE);
            rest(6);
            look(14.5, aimed(14.5, 3, g), 3, 16);
            for (int i = 0; i < 3; i++) {
                wheel(1);
                rest(3);
            }
            rest(6);
            click(USE);
            rest(6);
            click(USE);
            rest(14);
            work(900);
            look(7, g + 1, 3, 10);
        });

        take("mold", () -> {
            bag(Items.POLISHED_ANDESITE, Items.STONE_BRICKS, Items.STONE_BRICK_WALL, Items.LANTERN, Items.POLISHED_ANDESITE, Items.DIRT);
            land(g, (x, z) -> Math.abs(x - 7 - Math.sin(z * 0.3)) < 6 ? -9 : 1.6 * Math.sin(x * 0.16 + 1) * Math.cos(z * 0.13) + hill(x + 12, z - 24, 9, 10), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(0, g + 13, -16, 5, g, 1);
        }, () -> {
            MoldScene.enter();
            rest(8);
            for (int i = 2; i < 5; i++) {
                MoldScene.line(i);
                rest(16);
            }
            MoldScene.word("molds.add");
            rest(8);
            MoldScene.take(Blocks.POLISHED_ANDESITE, "polished andesite");
            MoldScene.at(-3, 0);
            button(HIT, true);
            for (int s = -3; s <= 0; s++) {
                MoldScene.at(s, 0);
                rest(3);
            }
            button(HIT, false);
            rest(6);
            MoldScene.take(Blocks.STONE_BRICK_WALL, "brick wall");
            MoldScene.at(3, 1);
            rest(3);
            click(HIT);
            for (int i = 0; i < 5; i++) {
                MoldScene.to(MoldScene.n("LEFT") + MoldScene.n("WIDE") - 3, 149);
                click(HIT);
                rest(2);
            }
            MoldScene.slice(0);
            rest(6);
            MoldScene.take(Blocks.LANTERN, "lantern");
            MoldScene.at(3, 2);
            rest(3);
            click(HIT);
            rest(5);
            MoldScene.take(Blocks.STONE_BRICKS, "stone bricks");
            for (int s = 1; s < 3; s++) {
                MoldScene.at(s, -1);
                rest(2);
                click(HIT);
                MoldScene.to(MoldScene.n("GRID_X") + (s + 5.5) * MoldScene.n("CELL"), MoldScene.n("FEET_Y") + 3);
                rest(2);
                click(HIT);
                rest(3);
            }
            MoldScene.slice(0);
            MoldScene.to(MoldScene.n("RIGHT") + 30, MoldScene.n("SHOWN_Y") + 40);
            button(HIT, true);
            for (int i = 0; i < 14; i++) MoldScene.to(MoldScene.n("RIGHT") + 30 + i * 5, MoldScene.n("SHOWN_Y") + 40);
            button(HIT, false);
            rest(12);
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
            rest(8);
            way(1);
            look(-1.5, aimed(-1.5, 2, g), 2, 10);
            rest(6);
            click(USE);
            rest(6);
            look(15.5, aimed(15.5, 3, g), 3, 16);
            rest(12);
            click(USE);
            rest(6);
            click(USE);
            rest(14);
            work(900);
            look(5, g - 2, 3, 12);
            rest(20);
            way(0);
            for (var p : new double[][]{{-3, 2}, {-9, 3}, {-13, 10}}) {
                look(p[0], aimed(p[0], p[1], g), p[1], 10);
                rest(4);
                click(USE);
                rest(5);
            }
            click(USE);
            rest(14);
            work(900);
            look(0, g + 1, 4, 14);
            rest(10);
            MoldScene.enter();
            MoldScene.line(0);
            tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        }, Page.TRAIL, Page.MOSS);

        take(Page.SEED, Page.MOSS, () -> {
            bag(Items.BONE_MEAL);
            land(g, (x, z) -> 2 * Math.sin(x * 0.15) * Math.cos(z * 0.13) + hill(x + 6, z - 26, 7, 12), Blocks.GRASS_BLOCK, Blocks.DIRT);
            server(() -> {
                var tree = level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.CONFIGURED_FEATURE).getOrThrow(net.minecraft.data.worldgen.features.TreeFeatures.OAK);
                var r = net.minecraft.util.RandomSource.create(3);
                for (int[] t : new int[][]{{14, 6}, {17, 11}, {11, 13}}) tree.place(level(), level().getChunkSource().getGenerator(), r, new BlockPos(t[0], top(t[0], t[1], g) + 1, t[1]));
            });
            turn(0, g + 13, -14, 0, g, 0);
        }, () -> {
            size(3);
            look(-9, g + 1, -3, 8);
            sweep(16, new double[]{0, g + 1, -4}, new double[]{6, g + 1, 0}, new double[]{0, g + 1, 6}, new double[]{-9, g + 1, 5});
            work(900);
            rest(8);
            way(runo.core.Op.FELL);
            look(14, g + 1, 7, 14);
            rest(10);
            sweep(14, new double[]{17, g + 1, 11}, new double[]{11, g + 1, 13});
            work(900);
        });

        take(Page.RAIN, Page.WIND, () -> {
            bag(Items.DIRT, Items.AIR);
            land(g, (x, z) -> hill(x - 1, z - 6, 19, 9.5), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(-9, g + 20, -17, 1, g + 8, 4);
        }, () -> {
            size(4);
            way(1);
            look(1, g + 15, 3, 8);
            rest(8);
            button(USE, true);
            rest(24);
            mark("fast");
            rest(70);
            mark("slow");
            rest(10);
            button(USE, false);
            rest(12);
            work(1200);
        });

        take(Page.TIDE, Page.STAKE, () -> {
            bag(Items.DIRT);
            server(() -> me().getInventory().setItem(8, new ItemStack(Items.WATER_BUCKET)));
            land(g, (x, z) -> {
                double a = Math.atan2(z - 6, x), r = Math.hypot(x, z - 6) / (1 + 0.14 * Math.sin(3 * a) + 0.08 * Math.sin(5 * a + 1));
                return r > 17 ? 1.4 * Math.sin(x * 0.2) + 1.4 : -11 + 12 * Math.pow(r / 17, 2.1);
            }, Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(0, g + 14, -17, 0, g - 6, 6);
        }, () -> {
            look(0, g - 10, 10, 8);
            rest(16);
            button(USE, true);
            rest(4);
            for (int i = 0; i < 7; i++) {
                wheel(1);
                rest(4);
            }
            rest(8);
            button(USE, false);
            rest(12);
            work(1200);
            page(Page.STAKE); // or it would show how to dry it, over the lake
            look(0, g - 3, 12, 14);
            rest(24);
        });

        take(Page.RIVER, Page.MOSS, () -> {
            server(() -> me().getInventory().setItem(8, new ItemStack(Items.WATER_BUCKET)));
            land(g, (x, z) -> 1.2 * Math.sin(x * 0.17) + hill(x + 16, z - 24, 12, 9) + hill(x - 20, z - 24, 9, 10), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(0, g + 19, -17, 0, g, 0);
        }, () -> {
            look(-15, g + 1, -6, 8);
            rest(6);
            button(USE, true);
            rest(4);
            wheel(-1);
            look(-5, g + 1, 5, 16);
            click(HIT);
            rest(3);
            look(5, g + 1, -5, 16);
            click(HIT);
            rest(3);
            look(15, g + 1, 5, 16);
            rest(8);
            button(USE, false);
            rest(14);
            work(1500);
            look(4, g, -2, 14);
            rest(14);
        });

        take(Page.MOUNTAIN, Page.MOSS, () -> {
            bag(Items.COBBLESTONE, Items.DIRT);
            land(g, (x, z) -> 1.3 * Math.sin(x * 0.17) * Math.cos(z * 0.12), Blocks.GRASS_BLOCK, Blocks.DIRT);
            turn(0, g + 20, -21, 0, g + 4, 5);
        }, () -> {
            look(0.5, g + 1, 5, 8);
            rest(8);
            button(USE, true);
            rest(3);
            look(0.5, g + 17, 5, 30);
            rest(8);
            button(USE, false);
            rest(12);
            for (int i = 0; i < 4; i++) {
                tap(code("key.runo.clear"));
                rest(6);
                way(i + 1);
                look(0.5, g + 1, 5, 6);
                rest(5);
                button(USE, true);
                rest(2);
                look(0.5, g + 15, 5, 12);
                rest(3);
                button(USE, false);
                rest(18);
            }
            tap(code("key.runo.clear"));
            rest(6);
            way(0);
            look(0.5, g + 1, 5, 6);
            rest(4);
            button(USE, true);
            rest(2);
            look(0.5, g + 14, 5, 14);
            rest(3);
            button(USE, false);
            rest(12);
            work(2400);
            rest(14);
        });

        take(Page.PLATE, Page.STAKE, () -> {
            bag(Items.OAK_PLANKS, Items.SPRUCE_STAIRS, Items.COBBLESTONE, Items.OAK_PLANKS, Items.OAK_LOG, Items.SPRUCE_STAIRS, Items.COBBLESTONE, Items.GLASS, Items.SPRUCE_PLANKS, Items.LANTERN, Items.CHEST, Items.BONE_MEAL);
            land(g, (x, z) -> 0, Blocks.GRASS_BLOCK, Blocks.DIRT);
            server(() -> {
                Land.house(level(), new BlockPos(-17, g + 1, 2));
                level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, me().getBoundingBox().inflate(80)).forEach(net.minecraft.world.entity.Entity::discard);
            });
            turn(-3, g + 13, -17, -12, g + 2, 4);
            Net.toServer(new ToServer.Select(new BoundingBox(-18, g + 1, 1, -10, g + 9, 8)));
        }, () -> {
            look(-14, g + 4, 2, 8);
            rest(8);
            click(HIT);
            rest(26);
            look(-4, g + 1, 6, 12);
            rest(8);
            down(sneak());
            rest(2);
            wheel(1);
            up(sneak());
            rest(10);
            down(sneak());
            rest(2);
            wheel(-1);
            up(sneak());
            rest(6);
            button(USE, true);
            rest(3);
            look(16, g + 1, 7, 24);
            rest(8);
            button(USE, false);
            rest(14);
            work(1500);
        });

        take("move", () -> {
            land(g, (x, z) -> x > 2 ? 5 + Math.sin(x * 0.2) : Math.sin(x * 0.3), Blocks.GRASS_BLOCK, Blocks.DIRT);
            server(() -> Land.house(level(), new BlockPos(-14, g + 1, 2)));
            turn(-3, g + 14, -17, -8, g + 3, 4);
            Net.toServer(new ToServer.Select(new BoundingBox(-15, g + 1, 1, -7, g + 9, 8)));
        }, () -> {
            look(-11, g + 4, 2, 8);
            rest(8);
            down(sneak());
            rest(2);
            click(HIT);
            up(sneak());
            rest(20);
            look(11, g + 6, 6, 20);
            rest(8);
            click(USE);
            rest(14);
            tap(code("key.runo.execute"));
            look(2, g + 8, 5, 12);
            check("the house moves", finish(900) && drawn() == 0, drawn() + " left");
            look(11, g + 9, 5, 10);
            rest(14);
        }, Page.PLATE, Page.STAKE); // no area is marked by a book without the stake

        take(Page.LINK, Page.PLAIN, () -> {
            land(g, (x, z) -> 1.8 * Math.sin(x * 0.4) * Math.cos(z * 0.35), Blocks.GRASS_BLOCK, Blocks.DIRT);
            var c = new BlockPos(-5, top(-5, -6, g) + 1, -6);
            server(() -> {
                level().setBlock(c, Blocks.CHEST.defaultBlockState(), 3);
                if (level().getBlockEntity(c) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity b) for (int i = 0; i < 20; i++) b.setItem(i, new ItemStack(Items.DIRT, 64));
            });
            turn(-3, g + 8, -14, -5, g + 1, -6);
        }, () -> {
            look(-4.5, top(-5, -6, g) + 0.5, -5.5, 8);
            rest(8);
            click(USE);
            rest(30);
            page(Page.PLAIN);
            rest(8);
            look(2, g + 2, 1, 12);
            rest(4);
            sweep(14, new double[]{8, g + 1, 2}, new double[]{4, g + 1, 7});
            rest(10);
            work(900);
        });

        take("monolith", () -> {
            land(g, (x, z) -> 2 * Math.sin(x * 0.4) * Math.cos(z * 0.35), Blocks.GRASS_BLOCK, Blocks.DIRT);
            var c = new BlockPos(-6, top(-6, -6, g) + 1, -6);
            server(() -> {
                for (int i = 0; i < 3; i++) level().setBlock(c.above(i), ModRegistry.MONOLITH.get().defaultBlockState().setValue(runo.block.MonolithBlock.PART, i), 3);
                level().setBlock(c.west(), Blocks.CHEST.defaultBlockState(), 3);
                if (level().getBlockEntity(c.west()) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity b) {
                    for (int i = 0; i < 14; i++) b.setItem(i, new ItemStack(Items.DIRT, 64));
                    b.setItem(20, new ItemStack(Items.NETHERITE_PICKAXE));
                    b.setItem(21, new ItemStack(Items.NETHERITE_SHOVEL));
                }
                level().getBlockEntity(c).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY).ifPresent(e -> {
                    for (int i = 0; i < 400; i++) e.receiveEnergy(1_000_000, false);
                });
            });
            turn(-3, g + 8, -15, 2, g + 1, 0);
        }, () -> {
            look(4, g + 1, -1, 8);
            sweep(14, new double[]{9, g + 1, 0}, new double[]{7, g + 1, 5});
            int y = top(-6, -6, g) - 1; // the middle one of its three stones
            look(-5.5, y + 0.5, -5.5, 14);
            turn(-3.5, y + 0.4, -9, -5.5, y + 0.5, -5.5);
            rest(8);
            click(USE);
            check("the monolith takes it", until(20, () -> server(() -> Works.of(level().getServer()).byMonolith(level(), new BlockPos(-6, y - 1, -6)) != null)), "no work");
            rest(16);
            turn(-9, y + 5, -13, 3, g + 1, 1);
            rest(90);
            look(-5.5, y + 0.5, -5.5, 14);
            rest(20);
        }, Page.PLAIN);

        server(() -> { // as the other scenes find it
            for (int i = 0; i < data().glass.getSlots(); i++) data().glass.setStackInSlot(i, ItemStack.EMPTY);
            data().changed();
        });
    }

    /** The ground as it is now, for land that is not the usual one. */
    private static int top(int x, int z, int g) {
        return server(() -> {
            for (int y = g + 36; y > g - 20; y--) if (!level().getBlockState(new BlockPos(x, y, z)).canBeReplaced()) return y;
            return g;
        });
    }

    private static double aimed(double x, double z, int g) {
        return top((int) Math.floor(x), (int) Math.floor(z), g) + 1;
    }
}
