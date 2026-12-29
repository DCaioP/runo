package runo.playtest;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import runo.Config;
import runo.book.Page;
import runo.core.Shape;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.List;
import java.util.Locale;
import java.util.TreeMap;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** How a work ends, over works of every form: the light has to go over all that was made, in every direction, and then be gone. {@code FINALE=dome,well} plays only those. */
final class FinaleScene {
    private static final String ONLY = java.util.Objects.requireNonNullElse(System.getenv("FINALE"), "");

    private FinaleScene() {}

    /** How long the game takes for a frame, from its start to its end. */
    @Mod.EventBusSubscriber(modid = "runo_playtest", value = Dist.CLIENT)
    static final class Frames {
        private static final LongArrayList TOOK = new LongArrayList();
        private static boolean on;
        private static long start;

        @SubscribeEvent
        public static void frame(TickEvent.RenderTickEvent e) {
            if (!on) return;
            if (e.phase == TickEvent.Phase.START) start = System.nanoTime();
            else TOOK.add(System.nanoTime() - start);
        }

        static void start() {
            game(() -> {
                TOOK.clear();
                on = true;
            });
        }

        /** The one in the middle, and the one that only one in twenty is slower than, in milliseconds. */
        static double[] stop() {
            return game(() -> {
                on = false;
                TOOK.sort(null);
                int n = TOOK.size();
                return n == 0 ? new double[2] : new double[]{TOOK.getLong(n / 2) / 1e6, TOOK.getLong(n * 19 / 20) / 1e6};
            });
        }
    }

    private static void take(String name, Runnable play, Page... bar) {
        if (!ONLY.isEmpty() && !List.of(ONLY.split(",")).contains(name)) return;
        fresh(bar);
        play.run();
    }

    // ---- hands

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
        rest(3);
    }

    private static void shape(Shape.Kind k) {
        down(code("key.runo.mode"));
        rest(9);
        tap(MC.options.keyHotbarSlots[k.ordinal()]);
        rest(2);
        up(code("key.runo.mode"));
        rest(5);
        check("the fan gives the " + k.name().toLowerCase(Locale.ROOT), (int) kept("Gesture", "shape") == k.ordinal(), kept("Gesture", "shape"));
    }

    private static void drag(double x, double z, double tx, double tz, int wheel) {
        double y = Land.height((int) Math.floor(x), (int) Math.floor(z)) + 1;
        look(x, y, z);
        rest(3);
        button(USE, true);
        rest(3);
        look(tx, y, tz, 10);
        for (int i = 0; i < Math.abs(wheel); i++) wheel(wheel > 0 ? 1 : -1);
        rest(4);
        button(USE, false);
        rest(9);
    }

    private static void pull(double x, double y, double z, double by) {
        look(x, y, z, 6);
        rest(3);
        button(USE, true);
        rest(2);
        look(x, y + by, z, 14);
        rest(4);
        button(USE, false);
        rest(20);
    }

    // ---- eyes

    private static Object of(Object o, String field) {
        try {
            var f = o.getClass().getDeclaredField(field);
            f.setAccessible(true);
            return f.get(o);
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }

    /** The end that is being shown, or null. */
    private static Object playing() {
        var all = (List<?>) kept("Scenes", "PLAYING");
        return game(() -> all.stream().map(p -> of(p, "finale")).filter(java.util.Objects::nonNull).findFirst().orElse(null));
    }

    private static List<AABB> lit(Object finale) {
        return game(() -> ((List<?>) of(finale, "sides")).stream().map(s -> (AABB) of(s, "box")).toList());
    }

    private static BoundingBox drawing() {
        return server(() -> data().drafts[0] == null ? null : data().drafts[0].map.bounds());
    }

    /** Lets it work, goes to where it is seen from, and films the end. */
    private static void end(String name, int most, Runnable meanwhile, Runnable see) {
        var box = drawing();
        int n = drawn();
        boolean moves = server(() -> data().drafts[0] != null && !data().drafts[0].moves.isEmpty());
        check(name + " is drawn", moves || n > 0, n);
        tap(code("key.runo.execute"));
        see.run();
        for (int i = 0; i < most && playing() == null; i++) {
            meanwhile.run();
            rest(1);
        }
        var f = playing();
        check(name + " ends", f != null, "still working");
        if (f == null) return;
        for (int i = 0; i < 14 && playing() == f; i++) {
            shot(String.format("finale-%s-%02d", name, i));
            if (i == 5) System.out.println(String.format(Locale.ROOT, "[finale] %s: %.2f ms of each frame", name, cost(f)));
            rest(4);
        }
        gone(name, f, moves ? null : box);
        rest(10);
        shot("finale-" + name + "-after");
    }

    /** What drawing it takes, in milliseconds. What is drawn here is thrown away when the next frame begins. */
    private static double cost(Object f) {
        return game(() -> {
            var m = f.getClass().getDeclaredMethod("draw", float.class);
            m.setAccessible(true);
            long t = System.nanoTime();
            for (int i = 0; i < 10; i++) m.invoke(f, 0f);
            return (System.nanoTime() - t) / 1e7;
        });
    }

    /** That it ends by itself, and that it was over all of the work and not only on top of it. */
    private static void gone(String name, Object f, BoundingBox box) {
        check(name + ": the light goes by itself", until(160, () -> playing() != f), "still there");
        var lit = lit(f);
        var high = new TreeMap<Integer, Integer>();
        for (var b : lit) high.merge((int) Math.floor(b.getCenter().y), 1, Integer::sum);
        System.out.println("[finale] " + name + ": the light went " + of(f, "way") + " for " + of(f, "time") + " ticks over " + lit.size() + " sides, by height " + high);
        check(name + ": there is light", lit.size() > 8, lit.size());
        check(name + ": on more than one height", high.size() > 2, high);
        check(name + ": most of it is not on the last layer", high.isEmpty() || high.lastEntry().getValue() < lit.size() * 0.6, high);
        if (box == null) return;
        // The walls of a hole are one block outside of it.
        var in = new AABB(box.minX(), box.minY(), box.minZ(), box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1).inflate(1.05);
        long out = lit.stream().filter(b -> !in.contains(b.getCenter())).count();
        check(name + ": only where the work was", out == 0, out + " outside");
        check(name + ": from the bottom to the top of it", high.firstKey() <= box.minY() + 1 && high.lastKey() >= box.maxY() - 1, high + " in " + box);
    }

    // ---- works

    private static void dome(String name, int g, Runnable see) {
        bag(Items.STONE_BRICKS, Items.MOSSY_STONE_BRICKS);
        mix(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS);
        hover(-13, g + 13, -13, 0.5, g, 0.5);
        page(Page.COMPASS);
        shape(Shape.Kind.DOME);
        drag(0.5, 0.5, 6.5, 0.5, 3);
        end(name, 900, () -> {}, see);
    }

    static void run() {
        int g = Land.height(0, 0);
        fresh();
        server(() -> { // nothing to celebrate on the way
            var all = level().getServer();
            level().getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false, all);
            all.getCommands().performPrefixedCommand(me().createCommandSourceStack().withPermission(4).withSuppressedOutput(), "advancement grant @s everything");
        });
        rest(20);
        game(() -> MC.getToasts().clear());
        take("dome", () -> dome("dome", g, () -> hover(-14, g + 7, -14, 0.5, g + 3, 0.5)), Page.COMPASS, Page.MOSS);
        take("inside", () -> dome("inside", g, () -> hover(0.5, g + 1.2, -2.5, 0.5, g + 4, 6)), Page.COMPASS, Page.MOSS);
        take("bridge", () -> {
            TrailScene.canyon(g);
            bag(Items.COBBLESTONE);
            rest(10);
            hover(-3, g + 13, -19, 0, g + 2, 0);
            page(Page.TRAIL);
            rest(6);
            tap(code("key.runo.mode"));
            rest(4);
            look(-8, g + 3, 0.5, 6);
            rest(2);
            click(USE);
            rest(3);
            look(8.5, g + 3, 2.5, 6);
            for (int i = 0; i < 3; i++) wheel(1);
            rest(3);
            click(USE);
            rest(3);
            click(USE);
            rest(10);
            end("bridge", 1500, () -> {}, () -> hover(-10, g + 8, -13, 2, g + 1, 1.5));
            for (int i = 0; i < 3; i++) { // as the other scenes find it
                tap(code("key.runo.mode"));
                rest(4);
            }
        }, Page.TRAIL, Page.MOSS);
        take("well", () -> {
            int y = Land.height(-8, -9);
            hover(-10, y + 7, -14, -7.5, y + 1, -8.5);
            page(Page.WELL);
            rest(4);
            button(USE, true);
            rest(2);
            look(-7.5, y - 5, -8.5, 12);
            button(USE, false);
            rest(10);
            end("well", 900, () -> {}, () -> hover(-10, y + 7, -13, -7.5, y - 2, -8.5));
        }, Page.WELL, Page.MOSS);
        take("thin", () -> { // what is no whole block, and what has no sides at all
            bag(Items.OAK_FENCE, Items.STONE_SLAB, Items.TORCH);
            mix(Blocks.OAK_FENCE, Blocks.STONE_SLAB, Blocks.TORCH);
            hover(-9, g + 8, -9, 0.5, g, 0.5);
            page(Page.COMPASS);
            shape(Shape.Kind.TOWER);
            drag(0.5, 0.5, 4.5, 0.5, 0);
            end("thin", 900, () -> {}, () -> hover(-8, g + 5, -8, 0.5, g + 1, 0.5));
        }, Page.COMPASS, Page.MOSS);
        take("river", () -> {
            server(() -> {
                me().getInventory().setItem(0, book(2));
                for (int i = 1; i < 12; i++) me().getInventory().setItem(i, ItemStack.EMPTY); // room for what is dug
                me().getInventory().add(new ItemStack(Items.WATER_BUCKET));
            });
            rest(25);
            stand(-16, -20, -12.5, Land.height(-13, -10) + 1, -9.5);
            page(Page.RIVER);
            rest(3);
            button(USE, true);
            look(-4.5, Land.height(-5, -3) + 1, -2.5, 14);
            rest(4);
            button(USE, false);
            rest(10);
            end("river", 900, () -> {}, () -> hover(-16, Land.height(-16, -14) + 9, -14, -8, Land.height(-8, -6), -6));
        }, Page.RIVER, Page.MOSS);
        take("house", () -> {
            stand(8, 4, 20, Land.height(20, 18) + 3, 18);
            runo.net.Net.toServer(new runo.net.ToServer.Select(new BoundingBox(16, Land.height(20, 18) + 1, 14, 24, Land.height(20, 18) + 8, 21)));
            page(Page.PLATE);
            down(sneak());
            rest(2);
            click(HIT);
            up(sneak());
            until(20, () -> data().plan != null && data().plan.move);
            rest(20);
            look(-6.5, Land.height(-7, 14) + 1, 14.5, 8);
            rest(4);
            click(USE);
            rest(8);
            end("house", 900, () -> {}, () -> {
                rest(6);
                hover(6, g + 10, 2, -6, g + 3, 14);
                page(Page.PLUMB); // or the next place for it would be in the way
            });
        }, BAR);
        take("mountain", () -> {
            server(() -> {
                me().getInventory().setItem(0, book(2));
                for (int i = 3; i < 5; i++) data().tools.setStackInSlot(i, new ItemStack(ModRegistry.HOURGLASS.get(), 5));
                data().changed();
            });
            bag(Items.COBBLESTONE, Items.DIRT);
            hover(-28, g + 22, -28, 0.5, g + 1, 0.5);
            page(Page.MOUNTAIN);
            rest(6);
            down(sneak());
            rest(3);
            for (int i = 0; i < 9; i++) wheel(1);
            up(sneak());
            rest(3);
            pull(0.5, g + 1, 0.5, 16);
            int was = Config.SPEED[2].get();
            Config.SPEED[2].set(900);
            end("mountain", 1500, () -> bag(Items.COBBLESTONE, Items.DIRT), () -> hover(-28, g + 18, -28, 0.5, g + 6, 0.5));
            Config.SPEED[2].set(was);
            down(sneak());
            rest(3);
            for (int i = 0; i < 9; i++) wheel(-1);
            up(sneak());
        }, Page.MOUNTAIN, Page.MOSS);
        take("land", () -> land(g), Page.PLUMB);
        take("quiet", () -> { // for whoever cannot bear flashes, and for whoever wants nothing in the air
            Config.STEADY_LIGHT.set(true);
            Config.EFFECTS.set(0);
            dome("quiet", g, () -> hover(-14, g + 7, -14, 0.5, g + 3, 0.5));
            Config.STEADY_LIGHT.set(false);
            Config.EFFECTS.set(100);
        }, Page.COMPASS, Page.MOSS);
    }

    /** Nobody waits for a work as big as they can get: the client is told of one that never was, over all of the land here. */
    private static void land(int g) {
        int r = Land.R - 2;
        var all = new LongArrayList();
        for (int x = -r; x <= r; x++) for (int z = -r; z <= r; z++) for (int y = 0; y < 18; y++) all.add(BlockPos.asLong(x, Land.height(x, z) - y, z));
        hover(-r + 6, g + 26, -r + 6, 0, g, 0);
        rest(60);
        int limit = MC.options.framerateLimit().get();
        game(() -> MC.options.framerateLimit().set(260));
        rest(10);
        Frames.start();
        rest(60);
        var idle = Frames.stop();
        var box = new BoundingBox(-r, g - 30, -r, r, g + 30, r);
        double took = pretend(all, box);
        var f = playing();
        Frames.start();
        double most = 0;
        for (int i = 0; i < 40 && playing() == f; i++) {
            rest(4);
            most = Math.max(most, cost(f));
        }
        var busy = Frames.stop();
        System.out.println(String.format(Locale.ROOT, "[finale] land: %d places, made ready in %.1f ms; a frame takes %.1f ms, one in twenty over %.1f; without it %.1f and %.1f; the light at most %.2f of it", all.size(), took, busy[0], busy[1], idle[0], idle[1], most));
        check("a work as big as they get does not stop the game", took < 10, took + " ms");
        gone("land", f, null);
        System.out.println(String.format(Locale.ROOT, "[finale] land: and once more in %.1f ms", pretend(all, box)));
        film("finale-land", 8, 6);
        game(() -> MC.options.framerateLimit().set(limit));
    }

    /** Tells the client that all of it was made, and says how many milliseconds it took to begin with the end. */
    private static double pretend(LongArrayList all, BoundingBox b) {
        return game(() -> {
            tell("Finale", "worked", ToClient.Work.class, new ToClient.Work(MC.player.getId(), BlockPos.ZERO, List.of(), new long[0], List.of(), all.toLongArray(), new long[0]));
            long t = System.nanoTime();
            tell("Scenes", "receive", ToClient.Moment.class, new ToClient.Moment(ToClient.Scene.FINISH, MC.player.getId(), new BlockPos(b.minX(), b.minY(), b.minZ()), new BlockPos(b.maxX(), b.maxY(), b.maxZ())));
            return (System.nanoTime() - t) / 1e6;
        });
    }

    private static void tell(String type, String name, Class<?> what, Object it) throws ReflectiveOperationException {
        var m = Class.forName("runo.client." + type).getDeclaredMethod(name, what);
        m.setAccessible(true);
        m.invoke(null, it);
    }
}
