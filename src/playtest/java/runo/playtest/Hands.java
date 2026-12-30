package runo.playtest;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Hands and eyes for a player that is not there. Keys, buttons and the wheel go in through the window callbacks,
 * the same door GLFW uses, so everything between the keyboard and the mod is tested too.
 */
final class Hands {
    static final Minecraft MC = Minecraft.getInstance();
    static final Path OUT = Path.of(System.getProperty("runo.playtest.out", "playtest"));
    private static final ArrayDeque<CountDownLatch> TICKS = new ArrayDeque<>();
    private static final ArrayDeque<Runnable> FRAMES = new ArrayDeque<>();
    static volatile double cursorX, cursorY;

    private Hands() {}

    @Mod.EventBusSubscriber(modid = "runo_playtest", value = Dist.CLIENT)
    static final class Clock {
        private static long frames, ticked;

        /** After a hitch the game runs many ticks in a row; no hand is that fast, so only one tick per frame counts. */
        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase != TickEvent.Phase.END || ticked == frames) return;
            ticked = frames;
            synchronized (TICKS) {
                while (!TICKS.isEmpty()) TICKS.poll().countDown();
            }
        }

        @SubscribeEvent
        public static void pointer(net.minecraftforge.client.event.ScreenEvent.Render.Pre e) {
            if (e.getScreen() != MC.screen) return;
            seenX = e.getMouseX();
            seenY = e.getMouseY();
        }

        @SubscribeEvent
        public static void frame(TickEvent.RenderTickEvent e) {
            if (e.phase != TickEvent.Phase.END) return;
            frames++;
            Runnable r;
            synchronized (FRAMES) {
                r = FRAMES.poll();
            }
            if (r != null) r.run();
        }
    }

    // ---- time

    static void rest(int ticks) {
        for (int i = 0; i < ticks; i++) {
            var l = new CountDownLatch(1);
            synchronized (TICKS) {
                TICKS.add(l);
            }
            await(l);
        }
    }

    private static void await(CountDownLatch l) {
        try {
            if (!l.await(240, TimeUnit.SECONDS)) throw new IllegalStateException("the game stopped answering");
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Asked from inside the game it is done at once: queued, it would wait for itself forever. */
    static <T> T game(Callable<T> c) {
        java.util.function.Supplier<T> s = () -> {
            try {
                return c.call();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        };
        return MC.isSameThread() ? s.get() : MC.submit(s).join();
    }

    static void game(Runnable r) {
        if (MC.isSameThread()) r.run();
        else MC.submit(r).join();
    }

    static ServerPlayer me() {
        return MC.getSingleplayerServer().getPlayerList().getPlayers().get(0);
    }

    /** The same of the server. */
    static <T> T server(Callable<T> c) {
        java.util.function.Supplier<T> s = () -> {
            try {
                return c.call();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        };
        var here = MC.getSingleplayerServer();
        return here.isSameThread() ? s.get() : here.submit(s).join();
    }

    static void server(Runnable r) {
        var here = MC.getSingleplayerServer();
        if (here.isSameThread()) r.run();
        else here.submit(r).join();
    }

    // ---- hands

    private static void key(int key, int action, int mods) {
        game(() -> {
            long w = MC.getWindow().getWindow();
            var cb = GLFW.glfwSetKeyCallback(w, null);
            GLFW.glfwSetKeyCallback(w, cb);
            cb.invoke(w, key, 0, action, mods);
        });
    }

    static void down(int key) {
        key(key, GLFW.GLFW_PRESS, 0);
    }

    /** What a keyboard does by itself while a key is held. */
    static void again(int key) {
        key(key, GLFW.GLFW_REPEAT, 0);
        rest(1);
    }

    static void up(int key) {
        key(key, GLFW.GLFW_RELEASE, 0);
    }

    static void tap(int key) {
        down(key);
        rest(2);
        up(key);
        rest(2);
    }

    /** With Ctrl or Shift held, as the window tells it: {@code GLFW_MOD_...}. */
    static void tap(int key, int mods) {
        key(key, GLFW.GLFW_PRESS, mods);
        rest(2);
        key(key, GLFW.GLFW_RELEASE, mods);
        rest(2);
    }

    static void tap(KeyMapping k) {
        tap(k.getKey().getValue());
    }

    static int code(String mapping) {
        for (var k : MC.options.keyMappings) if (k.getName().equals(mapping)) return k.getKey().getValue();
        throw new IllegalArgumentException(mapping);
    }

    static void button(int b, boolean down) {
        game(() -> {
            long w = MC.getWindow().getWindow();
            var cb = GLFW.glfwSetMouseButtonCallback(w, null);
            GLFW.glfwSetMouseButtonCallback(w, cb);
            cb.invoke(w, b, down ? GLFW.GLFW_PRESS : GLFW.GLFW_RELEASE, MC.options.keyShift.isDown() ? GLFW.GLFW_MOD_SHIFT : 0);
        });
    }

    static void click(int b) {
        button(b, true);
        rest(2);
        button(b, false);
        rest(2);
    }

    static final int USE = InputConstants.MOUSE_BUTTON_RIGHT, HIT = InputConstants.MOUSE_BUTTON_LEFT;

    /** The key that opens the screen of the book, wherever it was put. */
    static void pages() {
        tap(code("key.runo.leaves"));
    }

    static void wheel(int by) {
        game(() -> {
            long w = MC.getWindow().getWindow();
            var cb = GLFW.glfwSetScrollCallback(w, null);
            GLFW.glfwSetScrollCallback(w, cb);
            for (int i = 0; i < Math.abs(by); i++) cb.invoke(w, 0, Math.signum(by));
        });
        rest(1);
    }

    /** Moves the pointer over the open screen, in its own coordinates. */
    static void point(double x, double y) {
        game(() -> {
            long w = MC.getWindow().getWindow();
            double k = (double) MC.getWindow().getScreenWidth() / MC.getWindow().getGuiScaledWidth();
            var cb = GLFW.glfwSetCursorPosCallback(w, null);
            GLFW.glfwSetCursorPosCallback(w, cb);
            cb.invoke(w, x * k, y * k);
        });
        cursorX = x;
        cursorY = y;
        rest(1);
    }

    /** Where the screen that is open thinks that the pointer is: a pack may show it leaning. */
    private static volatile int seenX, seenY;

    /** Moves the pointer until the screen itself says that it is there. */
    static void aim(double x, double y) {
        double px = x, py = y;
        for (int i = 0; i < 9; i++) {
            point(px, py);
            rest(1);
            if (Math.hypot(x - seenX, y - seenY) < 1.6) return;
            px += x - seenX;
            py += y - seenY;
        }
    }

    /** Clicks inside the open container screen, counted from its corner. */
    static void press(int x, int y) {
        var s = (AbstractContainerScreen<?>) MC.screen;
        aim(s.getGuiLeft() + x, s.getGuiTop() + y);
        click(HIT);
    }

    static void slot(int i, boolean quick) {
        var s = ((AbstractContainerScreen<?>) MC.screen).getMenu().slots.get(i);
        if (!quick) {
            press(s.x + 8, s.y + 8);
            return;
        }
        // The game asks the real keyboard for shift, and there is none here.
        game(() -> MC.gameMode.handleInventoryMouseClick(((AbstractContainerScreen<?>) MC.screen).getMenu().containerId, i, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, MC.player));
        rest(2);
    }

    static void type(String s) {
        for (char c : s.toCharArray())
            game(() -> {
                long w = MC.getWindow().getWindow();
                var cb = GLFW.glfwSetCharModsCallback(w, null);
                GLFW.glfwSetCharModsCallback(w, cb);
                cb.invoke(w, c, 0);
            });
    }

    // ---- eyes

    static void look(double x, double y, double z) {
        look(x, y, z, 5);
    }

    /** Turns the head there, the way a mouse would: a little at a time. */
    static void look(double x, double y, double z, int ticks) {
        for (int i = 1; i <= ticks; i++) {
            float k = 1f / (ticks - i + 1);
            game(() -> {
                var e = MC.player.getEyePosition();
                var d = new Vec3(x, y, z).subtract(e);
                float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
                MC.player.setYRot(MC.player.getYRot() + Mth.wrapDegrees(yaw - MC.player.getYRot()) * k);
                MC.player.setXRot(MC.player.getXRot() + (pitch - MC.player.getXRot()) * k);
            });
            rest(1);
        }
    }

    static void shot(String name) {
        var l = new CountDownLatch(1);
        synchronized (FRAMES) {
            FRAMES.add(() -> {
                try (var im = Screenshot.takeScreenshot(MC.getMainRenderTarget())) {
                    Files.createDirectories(OUT);
                    im.writeToFile(OUT.resolve(name + ".png"));
                } catch (Exception e) {
                    e.printStackTrace();
                } finally {
                    l.countDown();
                }
            });
        }
        await(l);
    }

    /** The middle of what is on the screen, so many points to each side of its centre: red, green and blue, one after the other. */
    static int[] middle(int r) {
        var l = new CountDownLatch(1);
        var out = new int[(2 * r + 1) * (2 * r + 1) * 3];
        synchronized (FRAMES) {
            FRAMES.add(() -> {
                try (var im = Screenshot.takeScreenshot(MC.getMainRenderTarget())) {
                    int i = 0;
                    for (int y = -r; y <= r; y++)
                        for (int x = -r; x <= r; x++) {
                            int c = im.getPixelRGBA(im.getWidth() / 2 + x, im.getHeight() / 2 + y);
                            for (int k = 0; k < 24; k += 8) out[i++] = c >> k & 255;
                        }
                } finally {
                    l.countDown();
                }
            });
        }
        await(l);
        return out;
    }

    /** How far one picture is from another, from 0 to 255. */
    static double apart(int[] a, int[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) sum += Math.abs(a[i] - b[i]);
        return sum / a.length;
    }

    /** A few pictures in a row, to judge a movement. */
    static void film(String name, int frames, int every) {
        for (int i = 0; i < frames; i++) {
            shot(String.format("%s-%02d", name, i));
            rest(every);
        }
    }
}
