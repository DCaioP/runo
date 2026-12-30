package runo.playtest;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;
import runo.book.Page;
import runo.client.BookScreen;
import runo.client.ClientBook;
import runo.core.Op;

import java.util.List;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/**
 * Two keys at once: sneaking and the mode key open the molds, in whatever order the fingers come down and go up, on the wing and with a line in the hand. Once through the window, where
 * all of it can fall into one tick, and once with the keys of a real keyboard, which are the only ones the game sees as held.
 */
final class ChordScene {
    private static final Page[] BAR = {Page.TRAIL, Page.PLAIN, Page.PLATE, Page.MOSS, Page.STAKE, Page.WIND};
    private static final int SNEAK = GLFW.GLFW_KEY_LEFT_CONTROL, SPRINT = GLFW.GLFW_KEY_LEFT_SHIFT;

    private interface Fingers {
        void down(int... keys);

        void up(int... keys);

        /** So many ticks with that key down, and it says so all the time. */
        void hold(int key, int ticks);
    }

    private static void press(int key, int ticks) {
        f.down(key);
        f.hold(key, ticks);
        f.up(key);
    }

    private static final Fingers WINDOW = new Fingers() {
        @Override
        public void down(int... keys) {
            game(() -> {
                for (int k : keys) Hands.down(k);
            });
        }

        @Override
        public void up(int... keys) {
            game(() -> {
                for (int k : keys) Hands.up(k);
            });
        }

        @Override
        public void hold(int key, int ticks) {
            for (int i = 0; i < ticks; i++) again(key);
        }
    }, REAL = new Fingers() {
        @Override
        public void down(int... keys) {
            Keyboard.down(keys);
            rest(1);
        }

        @Override
        public void up(int... keys) {
            Keyboard.up(keys);
            rest(1);
        }

        @Override
        public void hold(int key, int ticks) {
            rest(ticks + 20); // it takes a while before it begins to repeat
        }
    };

    private static String who = "";
    private static Fingers f = WINDOW;
    private static int mode;

    private ChordScene() {}

    static void run() {
        var o = MC.options;
        InputConstants.Key sneak = o.keyShift.getKey(), sprint = o.keySprint.getKey();
        mode = code("key.runo.mode");
        keys(InputConstants.Type.KEYSYM.getOrCreate(SNEAK), InputConstants.Type.KEYSYM.getOrCreate(SPRINT));
        try {
            who = "window";
            f = WINDOW;
            all();
            if (Keyboard.there()) {
                who = "keyboard";
                f = REAL;
                all();
            } else System.out.println("[playtest] chord: there is no keyboard to press, so only half of it was played");
        } finally {
            f.up(SNEAK, SPRINT, mode);
            game(() -> o.toggleCrouch().set(false));
            keys(sneak, sprint);
        }
    }

    private static void keys(InputConstants.Key sneak, InputConstants.Key sprint) {
        game(() -> {
            MC.options.keyShift.setKey(sneak);
            MC.options.keySprint.setKey(sprint);
            KeyMapping.resetMapping();
        });
    }

    private static int way() {
        return (int) kept("Gesture", "way");
    }

    private static void close() {
        for (int i = 0; i < 3 && MC.screen != null; i++) tap(GLFW.GLFW_KEY_ESCAPE);
        until(20, () -> MC.screen == null);
        rest(3);
    }

    /** Whatever the fingers do, the molds are there after it, and nothing else was done. */
    private static void opens(String how, Runnable fingers) {
        int was = way();
        fingers.run();
        boolean open = until(12, MoldScene::open);
        rest(4);
        check(who + ", " + how + ": the molds open, and stay", open && MoldScene.open() && way() == was, MC.screen + ", way " + was + " to " + way());
        close();
        if (way() != was) game(() -> {
            var w = Class.forName("runo.client.Gesture").getDeclaredField("way");
            w.setAccessible(true);
            w.setInt(null, was);
            return null;
        });
    }

    private static void usual() {
        f.down(SNEAK);
        rest(3);
        f.down(mode);
        rest(2);
        f.up(mode);
        rest(1);
        f.up(SNEAK);
    }

    private static void orders(String where) {
        opens(where + "one after the other", ChordScene::usual);
        opens(where + "both at once", () -> {
            f.down(SNEAK, mode);
            rest(2);
            f.up(mode, SNEAK);
        });
        opens(where + "the mode key a hair before", () -> {
            f.down(mode, SNEAK);
            rest(2);
            f.up(mode, SNEAK);
        });
        opens(where + "sneaking let go first", () -> {
            f.down(SNEAK);
            rest(3);
            f.down(mode);
            f.up(SNEAK);
            rest(3);
            f.up(mode);
        });
        opens(where + "with sprinting held", () -> {
            f.down(SPRINT);
            rest(2);
            usual();
            f.up(SPRINT);
        });
    }

    private static void all() {
        fresh(BAR);
        page(Page.TRAIL);
        rest(6);
        orders("on foot, ");
        hover(-3, Land.height(0, 0) + 9, -15, 0, Land.height(0, 0), 0);
        rest(4);
        orders("flying, ");
        if (f == WINDOW) {
            opens("all of it in one tick", () -> game(() -> {
                f.down(SNEAK, mode);
                f.up(mode, SNEAK);
            }));
            opens("the same, the mode key first", () -> game(() -> {
                f.down(mode, SNEAK);
                f.up(SNEAK, mode);
            }));
            opens("sneaking let go in that very moment", () -> {
                f.down(SNEAK);
                rest(4);
                game(() -> {
                    f.up(SNEAK);
                    f.down(mode);
                });
                rest(2);
                f.up(mode);
            });
        }
        // It is there while the keys are still down, and a finger that stays on them does not close it again.
        f.down(SNEAK);
        rest(3);
        f.down(mode);
        check(who + ": they open as the key goes down, not when it is let go", until(4, MoldScene::open), MC.screen);
        f.hold(mode, 12);
        check(who + ": and stay for as long as it is held", MoldScene.open(), MC.screen);
        f.up(mode);
        f.up(SNEAK);
        rest(3);
        int was = way();
        f.down(mode);
        check(who + ": the same key closes them", until(6, () -> MC.screen == null), MC.screen);
        f.hold(mode, 12);
        check(who + ": and held, it does nothing more", MC.screen == null && !(boolean) kept("Modes", "open"), MC.screen);
        f.up(mode);
        rest(4);
        check(who + ": nor when it is let go", MC.screen == null && way() == was, MC.screen + ", way " + was + " to " + way());

        // With a line in the hand, which stays there.
        for (int[] p : new int[][]{{-7, -7}, {1, -7}}) {
            look(p[0] + 0.5, Land.height(p[0], p[1]) + 1, p[1] + 0.5, 6);
            rest(3);
            click(USE);
            rest(3);
        }
        int marked = ((List<?>) kept("Gesture", "path")).size();
        opens("with a line in the hand", ChordScene::usual);
        check(who + ": and the line is still there", marked == 2 && ((List<?>) kept("Gesture", "path")).size() == 2, marked + " and " + kept("Gesture", "path"));
        tap(code("key.runo.clear"));
        rest(4);

        // Right after another screen, whose key may still be down.
        pages();
        check(who + ": the book opens", until(40, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(4);
        opens("right after another screen", () -> {
            f.down(GLFW.GLFW_KEY_ESCAPE);
            until(6, () -> MC.screen == null);
            f.down(SNEAK, mode);
            rest(2);
            f.up(mode, SNEAK, GLFW.GLFW_KEY_ESCAPE);
        });

        // Whoever sneaks by pressing once.
        game(() -> MC.options.toggleCrouch().set(true));
        opens("sneaking by one press", () -> {
            f.down(SNEAK);
            f.up(SNEAK);
            rest(3);
            f.down(mode);
            rest(2);
            f.up(mode);
        });
        if (!game(() -> MC.options.keyShift.isDown())) {
            f.down(SNEAK);
            f.up(SNEAK);
            rest(3);
        }
        if (f == REAL) opens("with a finger on the key that ends the sneaking", ChordScene::usual);
        game(() -> {
            MC.options.toggleCrouch().set(false);
            KeyMapping.releaseAll();
        });
        rest(4);

        // With a tool of the book in the hand, over the trail.
        tap(code("key.runo.tools"));
        check(who + ": a tool is in the hand", until(10, () -> game(() -> (boolean) call("ClientBook", "wields"))), "no");
        opens("with a tool in the hand", ChordScene::usual);
        tap(code("key.runo.tools")); // with it in the hand the numbers are of the tools
        rest(4);
        page(Page.PLAIN);
        rest(3);
        tap(code("key.runo.tools"));
        rest(6);
        usual();
        rest(3);
        check(who + ": where there is nothing to open it says why", MC.screen == null && says("runo.said.tool", "H"), MC.screen + ", " + kept("ClientBook", "said"));
        shot("chord-" + who + "-says");
        tap(code("key.runo.tools"));
        rest(6);

        // What the same two keys do for the others, once each.
        page(Page.PLAIN);
        rest(3);
        int plain = (int) kept("Gesture", "plain");
        usual();
        rest(3);
        int n = game(() -> ((List<?>) call("Modes", "of", Page.class, Page.PLAIN)).size());
        check(who + ": the plain goes one way back", (int) kept("Gesture", "plain") == Math.floorMod(plain - 1, n), plain + " to " + kept("Gesture", "plain"));
        f.down(mode);
        rest(1);
        f.up(mode);
        rest(3);
        check(who + ": and one on again", (int) kept("Gesture", "plain") == plain, plain + " and " + kept("Gesture", "plain"));
        page(Page.PLATE);
        boolean mirror = (boolean) kept("Gesture", "mirror");
        usual();
        rest(3);
        check(who + ": the plate is mirrored, once", (boolean) kept("Gesture", "mirror") != mirror, mirror);
        usual();
        rest(3);
        check(who + ": and back", (boolean) kept("Gesture", "mirror") == mirror, mirror);
        page(Page.MOSS);
        usual();
        check(who + ": the moss opens its blocks", until(20, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(4);
        close();

        // Whoever flies fast has the sprint key down all the time, and the other keys of the book are there as well.
        page(Page.TRAIL);
        was = way();
        f.down(SPRINT);
        rest(3);
        f.down(mode);
        rest(1);
        f.up(mode);
        rest(3);
        check(who + ": sprinting, the mode key still goes on by one", way() == was + 1, was + " to " + way());
        f.down(mode);
        rest(12);
        check(who + ": and held it opens the fan", (boolean) kept("Modes", "open"), "closed");
        f.up(mode);
        rest(4);
        f.down(GLFW.GLFW_KEY_N);
        check(who + ": and the list of blocks opens", until(20, () -> MC.screen instanceof BookScreen), MC.screen);
        f.hold(GLFW.GLFW_KEY_N, 12);
        check(who + ": and stays while its key is held", MC.screen instanceof BookScreen, MC.screen);
        f.up(GLFW.GLFW_KEY_N);
        f.up(SPRINT);
        close();

        if (f == REAL) steps(); // what the window hears of Ctrl comes with the key itself
        page(Page.TRAIL);
        while (way() != Op.GROUND) {
            tap(mode);
            rest(2);
        }
    }

    /** Undo and redo as in any editor: held, they are one step. */
    private static void steps() {
        page(Page.WIND);
        rest(6);
        for (int x = -8; x <= 4; x += 6) { // three bumps, and the wind over each
            int at = x, y = Land.height(x, -7);
            server(() -> {
                for (int i = 0; i < 8; i++) level().setBlock(new net.minecraft.core.BlockPos(at + (i & 1), y + 1 + (i >> 2), -7 + (i >> 1 & 1)), net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
            });
            look(x + 1, y + 2, -6, 6);
            int had = drawn();
            button(USE, true);
            rest(8);
            button(USE, false);
            rest(8);
            check(who + ": something is drawn", drawn() > had, drawn());
        }
        int all = drawn(), undo = code("key.runo.undo");
        f.down(SNEAK);
        press(undo, 12);
        f.up(SNEAK);
        rest(6);
        int one = drawn();
        check(who + ": Ctrl and the undo key, held: one step back", one > 0 && one < all, all + " to " + one);
        f.down(SNEAK, SPRINT);
        press(undo, 12);
        f.up(SNEAK, SPRINT);
        rest(6);
        check(who + ": and with Shift one forward, and none back after it", drawn() == all, one + " to " + drawn() + " of " + all);
        tap(code("key.runo.clear"));
        rest(4);
    }

    /** Whether the book says that, now, over the bar. */
    private static boolean says(String key, Object... with) {
        var want = game(() -> net.minecraft.network.chat.Component.translatable(key, with).getString());
        for (var s : List.copyOf((List<?>) kept("ClientBook", "said"))) if (((net.minecraft.network.chat.Component) LessonScene.field(s, "text")).getString().equals(want)) return true;
        return false;
    }

    private static Object call(String type, String name, Object... with) throws Exception {
        var c = Class.forName("runo.client." + type);
        var m = with.length == 0 ? c.getDeclaredMethod(name) : c.getDeclaredMethod(name, (Class<?>) with[0]);
        m.setAccessible(true);
        return with.length == 0 ? m.invoke(null) : m.invoke(null, with[1]);
    }
}
