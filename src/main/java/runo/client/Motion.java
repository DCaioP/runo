package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import runo.Config;

/** What the body is doing, for whatever is in its hands: breathing, turning, falling, and when it last did each thing. */
final class Motion {
    enum Act { USE, LET_GO, STROKE, HIT, WHEEL, TURN, MODE, EXECUTE, UNDO, CLEAR, REFUSED, DONE }

    /** Goes to where it is told, overshooting a little, like anything with weight. */
    static final class Spring {
        float x, v;

        /** @param pull how hard it is drawn, @param calm 1 stops without swinging, less swings */
        float to(float goal, float pull, float calm, float dt) {
            for (float left = dt; left > 0; left -= 0.004f) {
                float h = Math.min(left, 0.004f);
                v += ((goal - x) * pull * pull - 2 * calm * pull * v) * h;
                x += v * h;
            }
            return x;
        }

        void set(float to) {
            x = to;
            v = 0;
        }
    }

    private static final double[] AT = new double[Act.values().length];
    /** Which way the wheel or the pages last went. */
    static int way = 1;
    private static double last;
    /** Seconds since the last frame. */
    static float dt;
    private static float phase, effort, held;
    private static float yaw, pitch;
    /** Degrees a second the head is turning, softened, and blocks a second up or down. */
    static float turning, nodding, rising;
    /** How far the hand lags behind the head. */
    static final Spring LAG_X = new Spring(), LAG_Y = new Spring(), DROP = new Spring();

    private Motion() {}

    static void did(Act a) {
        AT[a.ordinal()] = Light.time();
    }

    static void did(Act a, int which) {
        way = which < 0 ? -1 : 1;
        did(a);
    }

    /** Seconds since something was done; a long time if it never was. */
    static float since(Act a) {
        double at = AT[a.ordinal()];
        return at == 0 ? 1000 : (float) Math.max(0, Light.time() - at);
    }

    static void forget() {
        java.util.Arrays.fill(AT, 0);
        last = 0;
    }

    /** Once for each frame, before anything is drawn. */
    static void frame() {
        var p = Minecraft.getInstance().player;
        double now = Light.time();
        dt = last == 0 || now < last ? 0 : (float) Math.min(0.1, now - last);
        last = now;
        if (p == null || dt <= 0) return;
        float partial = Minecraft.getInstance().getFrameTime(), y = p.getViewYRot(partial), x = p.getViewXRot(partial);
        float soft = 1 - (float) Math.exp(-dt * 14);
        turning += (Mth.clamp(Mth.wrapDegrees(y - yaw) / dt, -900, 900) - turning) * soft;
        nodding += (Mth.clamp((x - pitch) / dt, -900, 900) - nodding) * soft;
        rising += ((float) (p.getY() - p.yo) * 20 - rising) * soft;
        yaw = y;
        pitch = x;
        // Running leaves one out of breath, and it takes a while to get it back.
        effort = Mth.clamp(effort + dt * (p.isSprinting() ? 0.16f : p.swinging ? 0.05f : -0.09f), 0, 1);
        // Drawing is done with the breath held.
        held += ((Gesture.dragging() ? 1 : 0) - held) * (1 - (float) Math.exp(-dt * 5));
        phase += dt * Mth.lerp(effort, 0.24f, 0.72f);
        phase -= Mth.floor(phase);
        LAG_X.to(Mth.clamp(turning * 0.00022f, -0.09f, 0.09f), 15, 0.6f, dt);
        LAG_Y.to(Mth.clamp(nodding * 0.00018f, -0.07f, 0.07f), 15, 0.6f, dt);
        DROP.to(Mth.clamp(-rising * 0.007f, -0.05f, 0.08f), 13, 0.5f, dt);
    }

    /** From -1, out, to 1, in. Air goes in faster than it comes out, and there is a rest at the end. */
    static float breath() {
        float in = 0.4f, out = 0.84f;
        float k = phase < in ? phase / in : phase < out ? 1 - (phase - in) / (out - in) : 0;
        return k * k * (3 - 2 * k) * 2 - 1;
    }

    /** How much the chest moves the hands, in blocks. */
    static float depth() {
        return Mth.lerp(effort, 0.011f, 0.024f) * (1 - 0.65f * held) * much();
    }

    static float effort() {
        return effort;
    }

    static float much() {
        return Config.HAND_MOTION.get() / 100f;
    }

    /** A line through (time, value) pairs, eased between them and still after the last. */
    static float beat(float t, float... keys) {
        if (t <= keys[0]) return keys[1];
        for (int i = 2; i < keys.length; i += 2)
            if (t < keys[i]) {
                float k = (t - keys[i - 2]) / (keys[i] - keys[i - 2]);
                return Mth.lerp(k * k * (3 - 2 * k), keys[i - 1], keys[i + 1]);
            }
        return keys[keys.length - 1];
    }

    static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
