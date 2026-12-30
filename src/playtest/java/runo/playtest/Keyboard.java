package runo.playtest;

import org.lwjgl.glfw.GLFW;
import org.lwjgl.glfw.GLFWNativeX11;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static runo.playtest.Hands.*;

/**
 * The keyboard of the screen that the game is on, with its keys really down. The game asks the window itself whether Shift, Ctrl or Alt is held, and what comes in through the callbacks
 * leaves nothing there: a key that was dead for as long as one sprints was never dead for the robot. It is pressed by xdotool; where there is none, {@link #there} says no.
 */
final class Keyboard {
    private static long window;

    private Keyboard() {}

    /** Whether there is one, with the game listening to it. */
    static boolean there() {
        try {
            window = game(() -> GLFWNativeX11.glfwGetX11Window(MC.getWindow().getWindow()));
            return window != 0 && ask(List.of("windowfocus", "--sync", String.valueOf(window)));
        } catch (Throwable e) {
            return false;
        }
    }

    static void down(int... keys) {
        all("keydown", keys);
    }

    static void up(int... keys) {
        all("keyup", keys);
    }

    private static void all(String what, int... keys) {
        var l = new ArrayList<String>();
        for (int k : keys) l.addAll(List.of(what, name(k)));
        if (!ask(l)) throw new IllegalStateException("the keyboard does not answer");
    }

    private static String name(int key) {
        return switch (key) {
            case GLFW.GLFW_KEY_LEFT_SHIFT -> "Shift_L";
            case GLFW.GLFW_KEY_LEFT_CONTROL -> "Control_L";
            case GLFW.GLFW_KEY_ESCAPE -> "Escape";
            default -> {
                if (key < GLFW.GLFW_KEY_A || key > GLFW.GLFW_KEY_Z) throw new IllegalArgumentException("no name for the key " + key);
                yield String.valueOf((char) (key - GLFW.GLFW_KEY_A + 'a'));
            }
        };
    }

    private static boolean ask(List<String> what) {
        try {
            var l = new ArrayList<>(List.of("xdotool"));
            l.addAll(what);
            var b = new ProcessBuilder(l).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD);
            b.environment().remove("LD_PRELOAD"); // what draws the game on the graphics card has no business there
            var p = b.start();
            if (p.waitFor(10, TimeUnit.SECONDS)) return p.exitValue() == 0;
            p.destroyForcibly();
        } catch (java.io.IOException e) {
            return false;
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
        return false;
    }
}
