package runo.client;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.level.block.state.BlockState;
import runo.book.Page;
import runo.client.Arm.Grip;
import runo.client.Motion.Act;
import runo.client.Motion.Spring;

import java.util.List;

import static runo.client.Kit.*;
import static runo.client.Motion.beat;

/**
 * The tools the pages turn into: how each is made, how it is held, and what it does when its owner does something.
 * <p>
 * Each is built around the place where it is held, handle along +y, away from the player towards -z. One unit is a pixel, 1/24 of a block.
 */
final class Tools {
    static final float SIZE = 0.041f;
    /** The one in this player's own hand. Everybody else in sight has another. */
    static final Tools MINE = new Tools();
    /** The hand the book flew out of. */
    private static final float[] EMPTY = {0.53f, -0.36f, -0.88f, 0, 0, 0};
    /** An empty hand and how it is turned: the fingers ahead, in the line of the forearm, and the palm in and a little down. */
    private static final Matrix4f OPEN = turned(new Vector3f(-0.10f, 0.70f, -0.70f), new Vector3f(-0.75f, -0.50f, -0.30f));

    // ---- what its owner is doing, as far as is known
    private final double[] at = new double[Act.values().length];
    /** Which way the wheel or the pages last went. */
    int way = 1;
    /** The button is down; a block is being broken with a real tool; the plate is mirrored; the river is dry; the book has a link. */
    boolean busy, mining, mirror, dry, tied;
    /** Quarter turns of the plate, blocks pulled so far, and degrees of the ramp. */
    int turn, pulled, steep = 4;
    List<BlockState> palette = List.of();

    // ---- what comes of it
    /** What is in the hand, and how much of it has taken shape. */
    @Nullable Page showing;
    float form, formBefore;
    /** Where the tool is, on its way to where {@link #pose} wants it. */
    final Spring[] place = {new Spring(), new Spring(), new Spring(), new Spring(), new Spring(), new Spring()};
    private boolean seen;
    /** What the free parts hang from and swing with. */
    private final Spring swingX = new Spring(), swingZ = new Spring();
    /** The part that gives its tool its character: cord let out, legs apart, petals open, bristles bent, plate turned. */
    private final Spring part = new Spring(), second = new Spring(), third = new Spring(), fourth = new Spring();
    /** Degrees something has gone round, and how fast it is going. */
    private float spin, speed;
    /** 0 to 1: the button is down; and how much has been pulled, raised or dug. */
    private float hold, amount;
    /** Where the head of the tool ended up, in the space it was drawn in, for the light around it. */
    final Vector3f head = new Vector3f();

    void clear() {
        for (var s : place) s.set(0);
        for (var s : new Spring[]{swingX, swingZ, part, second, third}) s.set(0);
        spin = speed = hold = amount = form = formBefore = 0;
        java.util.Arrays.fill(at, 0);
        showing = null;
        seen = false;
    }

    void did(Act a) {
        at[a.ordinal()] = Light.time();
    }

    /** Seconds since something was done; a long time if it never was. */
    float since(Act a) {
        double t = at[a.ordinal()];
        return t == 0 ? 1000 : (float) Math.max(0, Light.time() - t);
    }

    /** Once a tick: one tool goes before the next one comes. */
    void tick(@Nullable Page want) {
        formBefore = form;
        if (want == showing) form = Math.min(1, form + 0.11f);
        else {
            form = Math.max(0, form - 0.34f);
            if (form > 0) return;
            showing = want;
        }
    }

    /** How much of it there is, from nothing to all of it. */
    float whole(float partial) {
        float k = Mth.lerp(partial, formBefore, form);
        return showing == null ? 0 : 1 - (1 - k) * (1 - k) * (1 - k);
    }

    /** Once a frame: everything that has weight moves on. {@code turning} and {@code nodding} are degrees a second of whoever holds it. */
    void frame(float dt, float turning, float nodding) {
        float[] want = showing != null ? pose(showing) : this == MINE && Wielded.about() ? Wielded.pose() : EMPTY;
        for (int i = 0; i < 6; i++) {
            if (!seen) place[i].set(want[i] - (i == 1 ? 0.5f : 0));
            place[i].to(want[i], 25, 0.62f, dt);
        }
        seen = true;
        if (showing != null) parts(showing, dt, place[0].v, place[2].v, turning, nodding);
    }

    // ---- how it is held

    private static Matrix4f turned(Vector3f fingers, Vector3f palm) {
        var y = fingers.normalize();
        var z = palm.sub(new Vector3f(y).mul(palm.dot(y))).normalize();
        var x = new Vector3f(y).cross(z);
        return new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, 0, 0, 0, 1);
    }

    /** From the hand to the tool, in blocks; of the hand by itself, when there is none. */
    static Matrix4f held(@Nullable Page p) {
        float u = Arm.PX;
        if (p == null) return new Matrix4f(OPEN);
        return switch (p) {
            // Over a bar, palm down.
            case PLAIN -> new Matrix4f(-1, 0, 0, 0, 0, 0, -1, 0, 0, -1, 0, 0, 0, 0.8f * u, 0.1f * u, 1);
            // Behind the corner of a plate, thumb in front.
            case PLATE -> new Matrix4f().translate(-0.005f, -0.02f, -0.78f * SIZE).rotateZ(rad(38)).translate(0, -0.4f * u, 0);
            // Around a handle, thumb up.
            default -> new Matrix4f().rotateY(rad(-26)).mul(new Matrix4f(0, 1, 0, 0, 0, 0, -1, 0, -1, 0, 0, 0, 0.8f * u, 0, 0.1f * u, 1)).rotateZ(rad(-9));
        };
    }

    Grip grip(Page p) {
        var g = switch (p) {
            case PLATE -> Grip.PLATE;
            case WELL -> Grip.HOLD;
            default -> Grip.FIST;
        };
        float squeeze = Math.max(hold, beat(since(Act.EXECUTE), 0, 1, 0.5f, 0)) * 5;
        if (p != Page.PLATE) for (int i = 0; i < 4; i++) g = g.lift(i, squeeze, squeeze * 0.5f); // there is no room between those and the plate
        // The wheel is turned with the index finger, and a mode is a tap of it.
        g = g.lift(0, -beat(since(Act.WHEEL), 0, 1, 0.22f, 0) * 26 - beat(since(Act.MODE), 0, 1, 0.3f, 0) * 34, 0);
        return g.alive(Light.time(), (p == Page.PLATE ? 0.1f : 0.35f) * (1 - hold) * Motion.much());
    }

    // ---- how it moves

    /** Where the tool wants to be: x, y, z in blocks from the eye, then how much it leans forward, turns left and falls to the left. */
    float[] pose(Page p) {
        float t = (float) (Light.time() % 1000), use = since(Act.USE), hit = since(Act.HIT), off = since(Act.LET_GO), stroke = since(Act.STROKE);
        float h = hold;
        float[] a = switch (p) {
            case PLUMB -> new float[]{0.60f, -0.24f + beat(use, 0, 0, 0.09f, 0.05f, 0.22f, -0.05f, 0.6f, 0), -0.95f, 2, 0, -5};
            case STAKE -> new float[]{0.53f - 0.05f * h, -0.30f + beat(use, 0, 0, 0.09f, 0.13f, 0.2f, -0.12f, 0.3f, -0.08f) * Math.max(h, use < 0.3f ? 1 : 0) + beat(off, 0, 0, 0.12f, 0.11f, 0.4f, 0), -0.92f - 0.12f * h,
                    14 - 24 * h + beat(hit, 0, 0, 0.08f, 34, 0.17f, -30, 0.4f, 0), 4, 9 + 6 * h};
            case PLAIN -> new float[]{0.44f - (0.14f * Mth.sin(t * 5.2f) + 0.03f) * h, -0.33f - 0.03f * h - beat(use, 0, 0, 0.12f, 0.05f, 0.3f, 0), -0.98f - 0.12f * h - 0.04f * h * Mth.cos(t * 5.2f), 30 - 6 * h, -12 + 9 * Mth.cos(t * 5.2f) * h, 5 * Mth.sin(t * 5.2f) * h};
            case WIND -> {
                float c = t * 1.15f % 1, reach = beat(c, 0, 0, 0.35f, 1, 0.45f, 1, 0.95f, 0) * h; // out in the air, back along the ground
                yield new float[]{0.55f - 0.10f * h, -0.44f + 0.05f * reach - 0.05f * h, -0.90f - 0.22f * reach + 0.05f * h, -14 - 44 * reach - 12 * h, 6 + 8 * h, 12 + 6 * h};
            }
            case RAIN -> { // held over the land, going round slowly; the harder it falls the more it pulls at the hand
                float c = t * 2.3f, wild = pulled == runo.core.Op.STORM ? 0.012f * h : pulled == runo.core.Op.SLIDE ? 0.02f * h : 0;
                yield new float[]{0.57f - 0.10f * h + 0.05f * h * Mth.cos(c) + wild * Mth.sin(t * 37), -0.47f + 0.02f * h + 0.02f * h * Mth.sin(c * 2) + wild * Mth.sin(t * 31), -0.92f - 0.13f * h + 0.04f * h * Mth.sin(c),
                        -8 - 24 * h + beat(use, 0, 0, 0.1f, 10, 0.3f, 0), 8 + 6 * h * Mth.cos(c), 10 - 6 * h + 5 * h * Mth.sin(c)};
            }
            case TIDE -> { // upright, or it would spill; it goes up with the water, and shakes a little when that goes away
                float c = t * 1.7f, low = dry ? h : 0;
                yield new float[]{0.53f - 0.05f * h + 0.012f * h * Mth.cos(c), -0.47f + (0.02f + 0.17f * amount) * h - 0.04f * low + beat(use, 0, 0, 0.1f, -0.04f, 0.3f, 0), -0.92f - 0.09f * h,
                        -3 - 5 * h + 2 * Mth.sin(c), 10 + 6 * h * Mth.sin(c * 0.8f), 5 + (3 + 3 * low) * Mth.sin(c * 1.3f)};
            }
            case SLOPE -> new float[]{0.60f - 0.06f * h, -0.44f + 0.09f * h, -0.95f, -6, 10, 2 + beat(use, 0, 0, 0.1f, 12, 0.3f, 0)};
            case SPROUT -> new float[]{0.55f - 0.04f * h, -0.45f + (-0.03f + 0.2f * amount) * h + beat(use, 0, 0, 0.12f, -0.07f, 0.35f, 0), -0.92f - 0.06f * h, -16 + 10 * h, 6, 12 - 4 * h};
            case WELL -> {
                float shake = 0.004f * h * (0.4f + amount);
                yield new float[]{0.57f - 0.08f * h + Mth.sin(t * 71) * shake, -0.46f - 0.07f * amount * h + Mth.sin(t * 57) * shake, -0.86f - 0.14f * h + beat(use, 0, 0, 0.08f, 0.07f, 0.2f, 0), -2 - 14 * h, 24, 6 + Mth.sin(t * 43) * h * 1.5f};
            }
            case MOSS -> {
                float s = Mth.sin(t * 9.5f) * h, dip = beat(hit, 0, 0, 0.14f, 1, 0.3f, 1, 0.6f, 0);
                yield new float[]{0.54f - 0.10f * h + 0.10f * s, -0.44f + 0.03f * h - 0.04f * dip, -0.92f - 0.12f * h - 0.18f * dip, -14 - 26 * h - 46 * dip, 6 + 22 * s, 10 - 14 * s + 40 * dip * Mth.sin(hit * 14)};
            }
            case SEED -> { // shaken over the ground, from side to side; with the blade out it goes in wide arcs, close to the ground
                if (dry) {
                    float c = t * 5.2f, s = Mth.sin(c) * h, lean = beat(use, 0, 0, 0.08f, -0.4f, 0.2f, 1, 0.5f, 0);
                    yield new float[]{0.56f - 0.06f * h + 0.20f * s - 0.06f * lean, -0.42f - 0.03f * h + 0.03f * h * Mth.cos(c * 2), -0.92f - 0.12f * h - 0.06f * lean, -16 - 34 * h - 14 * lean, 10 + 34 * s, 16 + 20 * h - 26 * s + 18 * lean};
                }
                float s = Mth.sin(t * 7.5f) * h, r = Mth.sin(t * 27) * h;
                yield new float[]{0.55f - 0.08f * h + 0.09f * s, -0.43f + 0.05f * h + 0.012f * r, -0.92f - 0.12f * h, -12 - 44 * h - 30 * beat(hit, 0, 0, 0.14f, 1, 0.5f, 0), 8 + 16 * s, 8 - 10 * s + 3 * r};
            }
            case PLATE -> {
                float out = beat(use, 0, 0, 0.08f, -0.3f, 0.22f, 1, 0.42f, 0.7f, 0.8f, 0), in = beat(hit, 0, 0, 0.12f, 1, 0.3f, 1, 0.6f, 0);
                float press = turn > 3 ? h * Math.abs(Mth.sin(t * 6)) : 0; // pressed on the ground again and again
                yield new float[]{0.72f - 0.10f * out - 0.14f * in - 0.05f * h * (turn > 3 ? 1 : 0), -0.40f + 0.07f * out + 0.08f * in + 0.05f * press, -0.98f - 0.18f * out - 0.10f * in - 0.07f * press, -10 - 16 * out + 6 * in, 16 - 8 * in, -3 + beat(since(Act.MODE), 0, 0, 0.12f, 9, 0.4f, 0)};
            }
            case LINK -> new float[]{0.62f - beat(use, 0, 0, 0.09f, -0.05f, 0.22f, 0.12f, 0.6f, 0), -0.19f + beat(use, 0, 0, 0.12f, 0.08f, 0.24f, -0.04f, 0.6f, 0), -0.95f - beat(use, 0, 0, 0.24f, 0.14f, 0.6f, 0), 0, 12, beat(use, 0, 0, 0.1f, -18, 0.24f, 22, 0.6f, 0)};
            case RIVER -> {
                float c = t * 4.4f;
                yield new float[]{0.55f - 0.08f * h + 0.05f * h * Mth.sin(c), -0.45f + 0.05f * h * Mth.cos(c), -0.92f - 0.08f * h - 0.10f * h * Mth.sin(c), -14 - (16 - 26 * Mth.cos(c)) * h, 6 + 10 * h, 12 + (8 + 12 * Mth.sin(c)) * h};
            }
            case PEBBLE -> { // small circles, leaning on it; to carve it goes forth and back instead
                float c = t * 7.5f, carve = pulled == runo.core.Op.CARVE ? 1 : 0, chip = pulled == runo.core.Op.CHIP ? 1 : 0, x = Mth.cos(c) * (1 - carve) * (1 - 0.8f * chip), y = Mth.sin(c) * (1 - chip);
                float blow = h * chip * (float) Math.pow(Math.max(0, Mth.sin(t * 15)), 3); // and to chip it strikes
                yield new float[]{0.55f - 0.10f * h + 0.05f * h * x, -0.44f + 0.03f * h + 0.035f * h * y * (1 - carve) + beat(use, 0, 0, 0.1f, 0.05f, 0.3f, 0), -0.92f - 0.13f * h - 0.07f * h * y * carve - 0.10f * blow,
                        -14 - 34 * h - 7 * h * y - 16 * blow, 6 + 9 * h * x, 11 + 8 * h * x};
            }
            case COMPASS -> { // one leg stands, the other goes round
                float c = t * 3.1f;
                yield new float[]{0.56f - 0.12f * h + 0.03f * h * Mth.cos(c), -0.44f + 0.04f * h + beat(use, 0, 0, 0.1f, 0.06f, 0.24f, -0.05f, 0.5f, 0), -0.92f - 0.10f * h - 0.03f * h * Mth.sin(c), -10 - 14 * h, 8 + 4 * h * Mth.cos(c), 8 - 4 * h + 4 * h * Mth.sin(c)};
            }
            case TRAIL -> new float[]{0.56f - 0.02f * h, -0.42f - 0.07f * h + beat(use, 0, 0, 0.09f, 0.08f, 0.2f, -0.05f, 0.4f, 0) + 0.006f * h * Mth.sin(spin * 0.2f), -0.90f - 0.10f * h, -10 - 24 * h, 10, 8 + 2 * h};
            case MOUNTAIN -> {
                float blow = h * (0.35f + 0.65f * amount);
                yield new float[]{0.56f - 0.10f * h + Mth.sin(t * 61) * 0.003f * blow, -0.42f + 0.05f * h + Mth.sin(t * 53) * 0.003f * blow, -0.90f + 0.10f * h - beat(use, 0, 0, 0.1f, 0.06f, 0.3f, 0), -4 - 28 * h, 8 + 6 * h, 8 - 4 * h};
            }
        };
        // What every tool answers the same way.
        float go = beat(since(Act.EXECUTE), 0, 0, 0.1f, -0.45f, 0.24f, 1, 0.45f, 0.85f, 0.85f, 0);
        a[1] += 0.11f * go;
        a[2] -= 0.17f * go;
        a[3] -= 30 * go;
        float back = beat(since(Act.UNDO), 0, 0, 0.13f, 1, 0.45f, 0) - beat(since(Act.REDO), 0, 0, 0.13f, 1, 0.45f, 0);
        a[2] += 0.07f * back;
        a[4] += 28 * back;
        a[5] += 46 * back;
        float wipe = since(Act.CLEAR);
        a[0] += beat(wipe, 0, 0, 0.1f, 0.08f, 0.26f, -0.16f, 0.42f, 0.05f, 0.6f, 0);
        a[5] += beat(wipe, 0, 0, 0.1f, -16, 0.26f, 26, 0.42f, -8, 0.6f, 0);
        float no = since(Act.REFUSED);
        a[0] += Mth.sin(no * 40) * 0.022f * (float) Math.exp(-no * 5.5f);
        a[3] += beat(no, 0, 0, 0.15f, 15, 0.5f, 10, 0.9f, 0);
        a[1] += beat(since(Act.DONE), 0, 0, 0.14f, 0.07f, 0.34f, -0.01f, 0.5f, 0);
        a[5] += way * beat(since(Act.WHEEL), 0, 0, 0.05f, 9, 0.2f, 0);
        a[1] += beat(stroke, 0, 0, 0.06f, -0.012f, 0.18f, 0);
        return a;
    }

    /** The parts of the tool. {@code vx} is how fast the hand is going sideways. */
    private void parts(Page p, float dt, float vx, float vz, float turning, float nodding) {
        float soft = 1 - (float) Math.exp(-dt * 13);
        hold += ((busy ? 1 : 0) - hold) * soft;
        amount += (Mth.clamp(pulled / 14f, 0, 1) - amount) * soft;
        swingZ.to(Mth.clamp(turning * 0.14f + vx * 60, -55, 55), 7.5f, 0.13f, dt);
        swingX.to(Mth.clamp(-nodding * 0.10f - vz * 60, -45, 45), 7.5f, 0.13f, dt);
        float t = (float) (Light.time() % 1000), idle = 0.5f + 0.5f * Mth.sin(t * 1.4f), go = beat(since(Act.EXECUTE), 0, 1, 1.1f, 0), use = since(Act.USE);
        switch (p) {
            case PLUMB -> {
                part.to(beat(use, 0, 0, 0.1f, 0, 0.26f, 5.5f, 0.7f, 5.5f, 1.2f, 0), 15, 0.5f, dt);
                second.to(dry ? 1 : 0, 10, 0.5f, dt); // its weights part
                third.to(dry && turn == 2 ? 1 : 0, 10, 0.5f, dt); // and part again
            }
            case PLAIN -> {
                part.to(Mth.clamp(-swingZ.x * 0.05f, -1.6f, 1.6f), 9, 0.3f, dt); // the bubble
                second.to(turn < 3 ? 0.6f : 0.4f + 0.3f * Gesture.step(turn), 11, 0.45f, dt); // how high its steps are
                third.to(turn < 3 ? 0 : 1, 10, 0.6f, dt); // and how far they have come out
                fourth.to(turn == 1 ? -1 : turn == 2 ? 1 : 0, 10, 0.5f, dt); // a blade before it, or a load of earth on it
            }
            case SLOPE -> {
                part.to(hold > 0.3f ? steep : 24 + 7 * idle + 30 * go, 11, 0.42f, dt);
                second.to(turn == 1 ? 1 : 0, 11, 0.45f, dt); // the steps come out of the ruler
            }
            case TRAIL -> second.to(turn > 2 ? 1 : 0, 11, 0.45f, dt); // and out of the wheel
            case MOUNTAIN -> second.to(beat(since(Act.MODE), 0, 0, 0.08f, 1, 0.3f, 0), 16, 0.4f, dt); // the new one jumps
            case SPROUT -> part.to(hold > 0.3f ? 14 + 62 * amount : 7 + 6 * idle + 50 * go, 12, 0.35f, dt);
            case MOSS -> {
                part.to(Mth.clamp(-vx * 75 * hold, -48, 48), 20, 0.3f, dt);
                second.to(turn == 2 ? 1 : 0, 11, 0.5f, dt); // cut aslant
                third.to(turn == 3 ? 1 : 0, 10, 0.55f, dt); // the stencil swings before it
            }
            case PLATE -> {
                float want = turn > 3 ? part.x - 40 : turn * -90; // when it sows, each one is turned another way
                if (turn <= 3) part.x += Math.round((want - part.x) / 360) * 360; // the short way round
                part.to(want, turn > 3 ? 5 : 13, turn > 3 ? 1 : 0.4f, dt);
                part.x %= 360;
                third.to(turn > 3 ? 0 : Mth.clamp(pulled - 1, 0, 3), 12, 0.5f, dt); // the others of the row
                second.to(beat(use, 0, 1, 0.16f, 1, 0.24f, 0, 0.6f, 0, 0.95f, 1) * beat(since(Act.HIT), 0, 1, 0.12f, 0, 0.35f, 0, 0.7f, 1), 18, 0.55f, dt);
            }
            case LINK -> part.to(beat(use, 0, 0, 0.12f, -0.5f, 0.24f, 1, 0.5f, 1, 0.9f, 0), 18, 0.35f, dt);
            case RIVER -> part.to(dry ? 180 : 0, 11, 0.45f, dt);
            case COMPASS -> part.to(hold > 0.3f ? 12 + 58 * amount : 15 + 6 * idle + 45 * go + beat(since(Act.LET_GO), 0, 18, 0.5f, 0), 11, 0.36f, dt);
            case SEED -> {
                part.to(dry ? 0 : hold * 13 * Mth.sin(t * 27) + 16 * go, 24, 0.25f, dt);
                second.to(dry ? 0 : hold, 9, 0.45f, dt);
                third.to(dry ? 1 : 0, 12, 0.42f, dt);
            }
            case TIDE -> {
                part.to(dry ? 0.22f - 0.12f * hold : 0.42f + 0.55f * amount * hold + 0.25f * go, 6, 0.4f, dt); // how full it is
                second.to(dry ? 0.35f + 0.65f * hold : 0, 6, 0.6f, dt); // the whirl
            }
            case RAIN -> {
                part.to(pulled == runo.core.Op.SLIDE ? 1 : 0, 10, 0.5f, dt);
                second.to(hold, 8, 0.5f, dt);
                third.to(pulled == runo.core.Op.DRIZZLE ? 0.35f : pulled == runo.core.Op.STORM ? 1 : 0.65f, 8, 0.5f, dt);
            }
            case PEBBLE -> {
                part.to(pulled == runo.core.Op.CARVE ? 1 : 0, 13, 0.45f, dt);
                second.to(pulled == runo.core.Op.GROW ? 1 : 0, 13, 0.45f, dt);
                third.to(pulled == runo.core.Op.CHIP ? 1 : 0, 13, 0.42f, dt);
            }
            default -> part.to(hold, 14, 0.5f, dt);
        }
        float want = switch (p) {
            case WIND -> (130 + 1500 * hold + 900 * go) * (this == MINE ? 0.5f + 0.25f * Gesture.wind : 1);
            case WELL -> 40 + 1300 * hold + 700 * go;
            case STAKE -> 720 * hold;
            case PEBBLE -> 50 + 700 * hold * (1 - part.x) * (1 - 0.8f * Mth.clamp(third.x, 0, 1)) + 700 * go;
            case PLUMB -> part.v * 30;
            case COMPASS -> 40 + 420 * hold + 600 * go;
            case TIDE -> 25 + 500 * hold * (dry ? 1 : 0.15f) + 500 * go;
            case TRAIL -> Math.min(1400, 30 + (Math.abs(turning) + Math.abs(nodding)) * (2 + 5 * hold)) + 700 * go; // it rolls as far as the eye goes
            default -> 60 + 200 * go;
        };
        speed += (want - speed) * (1 - (float) Math.exp(-dt * 4));
        spin = (spin + speed * dt) % 36000;
    }

    /** How bright its light is. */
    float glow() {
        float flash = beat(since(Act.EXECUTE), 0, 0, 0.2f, 1, 1.1f, 0) + 0.8f * beat(since(Act.USE), 0, 0, 0.12f, 1, 0.5f, 0) + 0.5f * beat(since(Act.STROKE), 0, 1, 0.3f, 0) + 0.6f * beat(since(Act.DONE), 0, 1, 0.8f, 0);
        return Mth.clamp(0.34f + 0.16f * Light.pulse(2.6, 0) + 0.2f * hold + (runo.Config.STEADY_LIGHT.get() ? 0 : flash) * 0.5f, 0, 1);
    }

    // ---- how it is made

    private static void handle(Kit k, double from, double to) {
        k.rod(WOOD, 1.3, from, to).rod(LEATHER, 1.66, -2.4, 2.4).rod(COPPER, 1.95, 2.4, 2.9).rod(COPPER, 1.95, -2.9, -2.4);
    }

    /** A telurite crystal in a copper claw, pointing down. */
    private void pommel(Kit k, double y) {
        k.push().move(0, y, 0);
        k.rod(COPPER, 1.8, -0.5, 0);
        for (int i = 0; i < 4; i++) {
            k.push().turnY(i * 90).box(COPPER, 0.62, -1.4, -0.25, 0.92, -0.5, 0.25).pop();
        }
        k.turnY(45 + spin * 0.4).rod(TELURITE, 1.05, -1.9, -0.4).rod(HEART, 0.6, -2.4, -1.9).pop();
    }

    private static void ring(Kit k, int tile, int other, double r, double w, double lit) {
        for (int i = 0; i < 8; i++) {
            double half = r * 0.44;
            int m = i % 2 == 0 ? tile : other;
            k.push().turnZ(i * 45).move(r, 0, 0);
            if (m == TELURITE) k.lit(m, lit, -w / 2, -half, -w / 2, w / 2, half, w / 2);
            else k.box(m, -w / 2, -half, -w / 2, w / 2, half, w / 2);
            k.pop();
        }
    }

    void build(Page p, Kit k) {
        float t = (float) (Light.time() % 1000);
        switch (p) {
            case PLUMB -> plumb(k);
            case STAKE -> stake(k, t);
            case PLAIN -> trowel(k);
            case WIND -> rake(k);
            case SLOPE -> square(k);
            case SPROUT -> sprout(k, t);
            case WELL -> drill(k);
            case MOSS -> brush(k);
            case SEED -> gourd(k, t);
            case RAIN -> cloud(k, t);
            case TIDE -> tank(k, t);
            case PLATE -> plate(k, t);
            case LINK -> rings(k);
            case RIVER -> oar(k, t);
            case MOUNTAIN -> horn(k);
            case PEBBLE -> pebble(k, t);
            case COMPASS -> dividers(k, t);
            case TRAIL -> wheel(k, t);
        }
    }

    /** A small gallows with a pulley. The weight itself is hung afterwards, because it always points to the real ground. */
    private void plumb(Kit k) {
        handle(k, -4, 5);
        pommel(k, -4);
        k.box(COPPER, -0.9, 4.6, -0.9, 0.9, 6.2, 0.9);
        k.box(WOOD, -5.2, 5, -0.55, 0.7, 6, 0.55).box(COPPER, -5.6, 4.8, -0.75, -4.6, 6.2, 0.75);
        k.push().move(-2.4, 3.4, 0).turnZ(45).box(WOOD, -0.4, -2.2, -0.4, 0.4, 2.2, 0.4).pop(); // the brace
        k.push().move(-5.8, 5.4, 0).turnZ(spin);
        ring(k, IRON, COPPER, 0.95, 0.55, 0);
        k.box(TELURITE, -0.3, -0.3, -0.45, 0.3, 0.3, 0.45).pop();
        head.set(k.where(-6.7f, 5.3f, 0));
    }

    /** The cord and the brass weight, in the space of the view: {@code down} is where the ground is. */
    void weight(Kit k) {
        float s = Mth.clamp(second.x, 0, 1.15f), q = Mth.clamp(third.x, 0, 1.15f);
        if (s < 0.03f) {
            bob(k, 1, 1);
            return;
        }
        // One is what the other is in a mirror: they swing against each other, with a pane of light between them.
        double wide = 3.1 * s, deep = 3.1 * q;
        k.box(COPPER, -wide - 0.35, -0.35, -0.35, wide + 0.35, 0.35, 0.35).box(TELURITE, -0.5, -0.5, -0.5, 0.5, 0.5, 0.5);
        if (q > 0.03f) k.box(COPPER, -0.35, -0.35, -deep - 0.35, 0.35, 0.35, deep + 0.35);
        double glow = 0.35 + 0.2 * Math.sin(Light.time() * 2.4), high = 10.5 + part.x;
        k.lit(GLASS, glow, -0.08, -high * s, -3.4, 0.08, -0.7, 3.4);
        if (q > 0.03f) k.lit(GLASS, glow, -3.4, -high * q, -0.08, 3.4, -0.7, 0.08);
        for (int x = -1; x <= 1; x += 2)
            for (int z = -1; z <= (q > 0.03f ? 1 : -1); z += 2) {
                k.push().move(x * wide, 0, z * deep).scale(1 - 0.28 * s);
                bob(k, x, q > 0.03f ? z : 1);
                k.pop();
            }
        head.set(k.where(0, -7, 0));
    }

    private void bob(Kit k, int x, int z) {
        float l = 5.5f + part.x;
        k.turnZ(swingZ.x * 0.6 * x).turnX(swingX.x * 0.5 * z);
        k.rod(ROPE, 0.22, -l, 0);
        k.move(0, -l, 0).turnY((spin * 0.3 + swingZ.x) * x * z);
        k.rod(COPPER, 0.9, -0.5, 0.1).rod(IRON, 1.9, -1.1, -0.5).rod(TELURITE, 2.5, -2.2, -1.1).rod(COPPER, 2.1, -2.9, -2.2).rod(COPPER, 1.5, -3.6, -2.9).rod(IRON, 0.95, -4.3, -3.6).rod(HEART, 0.45, -5.2, -4.3);
        head.set(k.where(0, -2, 0));
    }

    private void stake(Kit k, float t) {
        k.rod(PALE_WOOD, 1.5, -6.4, 4.6).rod(LEATHER, 1.75, -2, 2.2).rod(COPPER, 2, 2.2, 2.7).rod(COPPER, 2, -2.5, -2);
        k.rod(IRON, 1.8, -7, -6.2).rod(IRON, 1.3, -8.1, -7).rod(IRON, 0.85, -9.1, -8.1).rod(IRON, 0.4, -10, -9.1);
        // The line that is let out while an area is being marked.
        k.push().turnY(spin);
        for (int i = 0; i < 4; i++) k.push().turnZ(7).move(0, -3 - i * 0.62, 0).rod(ROPE, 2.1 + 0.15 * (i & 1), -0.28, 0.28).pop();
        k.pop();
        k.rod(COPPER, 2.1, 4.4, 5.3);
        for (int i = 0; i < 4; i++) k.push().turnY(i * 90).box(COPPER, 0.7, 5.3, -0.28, 1.05, 6.6, 0.28).pop();
        k.push().move(0, 5.2, 0).turnY(45 + Light.time() * 40 % 360).rod(TELURITE, 1.25, 0, 2).rod(HEART, 0.75, 2, 3).pop();
        // A flag, blown by the hand's own speed.
        k.push().move(-0.7, 3.4, 0);
        for (int i = 0; i < 5; i++) {
            k.turnY(Math.sin(t * (4.5 + 5 * hold) - i * 1.1) * (9 + 9 * hold) + swingZ.x * 0.16).turnZ(3.5 - Mth.clamp(swingZ.x * 0.12f, -8, 8));
            double tail = i == 4 ? 0.35 : 0;
            k.box(CLOTH, -1.15, -1 + tail, -0.1, 0.03, 1 - tail, 0.1).move(-1.12, 0, 0);
        }
        k.pop();
        head.set(k.where(0, 6.6f, 0));
    }

    /** A plasterer's float with a level on its back. */
    private void trowel(Kit k) {
        k.push().turnZ(90).rod(WOOD, 1.3, -3.4, 3.4).rod(LEATHER, 1.66, -2.4, 2.4).rod(COPPER, 1.95, 2.4, 2.9).rod(COPPER, 1.95, -2.9, -2.4).pop();
        for (int i = -1; i <= 1; i += 2) {
            k.box(COPPER, i * 3.5 - 0.45, -2.6, -0.6, i * 3.5 + 0.45, 0.8, 0.6).box(COPPER, i * 3.5 - 0.9, -3, -1.1, i * 3.5 + 0.9, -2.5, 1.1);
            k.box(COPPER, i > 0 ? 6.6 : -7.4, -4, -3.2, i > 0 ? 7.4 : -6.6, -2.8, 3.2);
            for (int j = -1; j <= 1; j += 2) k.box(TELURITE, i * 7 - 0.35, -2.9, j * 2.3 - 0.35, i * 7 + 0.35, -2.5, j * 2.3 + 0.35);
        }
        k.box(PLANK, -6.8, -3.8, -3, 6.8, -3, 3).box(IRON, -7.1, -4.3, -3.3, 7.1, -3.8, 3.3).box(RULER, -6.6, -3.75, 2.95, 6.6, -3.05, 3.12);
        if (third.x > 0.03f) for (int i = 1; i <= 2; i++) { // steps that come out at its end, one lower than the other
            double x = -7.2 - 2.7 * i * third.x, y = -3 - second.x * i, w = 3.1 - 0.25 * i;
            k.box(PLANK, x, y - 0.8, -w, x + 3.1, y, w).box(IRON, x - 0.1, y - 1.2, -w - 0.2, x + 3.1, y - 0.8, w + 0.2).box(COPPER, x - 0.35, y - 1, -w - 0.1, x + 0.15, y + 0.14, w + 0.1);
            k.box(IRON, x + 2.5, y - 0.1, -w + 0.4, x + 2.9, y + second.x - 0.5, w - 0.4);
            for (int j = -1; j <= 1; j += 2) k.box(TELURITE, x - 0.45, y - 0.1, j * 2.1 - 0.3, x + 0.25, y + 0.3, j * 2.1 + 0.3);
        }
        if (fourth.x < -0.03f) { // the blade that shaves, let down before the board
            float out = Math.min(1.15f, -fourth.x);
            for (int i = -1; i <= 1; i += 2) k.box(COPPER, i * 5.4 - 0.4, -4, -3.2 - 1.6 * out, i * 5.4 + 0.4, -3.3, -2.6).box(TELURITE, i * 5.4 - 0.3, -3.4, -3 - 1.6 * out, i * 5.4 + 0.3, -3, -2.4 - 1.6 * out);
            k.push().move(0, -3.6, -3.1 - 1.6 * out).turnX(-34 * out).box(IRON, -6.9, -1.9, -0.2, 6.9, 0.3, 0.2).box(SNOW, -6.9, -2.15, -0.12, 6.9, -1.9, 0.12).pop();
        }
        if (fourth.x > 0.03f) { // the earth it carries along
            float up = Math.min(1.15f, fourth.x);
            for (int i = 0; i < 5; i++) {
                double x = -5.2 + i * 2.6, h = (1.1 + 0.8 * Math.sin(i * 2.3 + 1)) * up;
                k.box(i % 2 == 0 ? EARTH : GRASS, x - 1.25, -3.8, -3 - 2.3 * up, x + 1.25, -3.8 + h, -3.02);
            }
            k.box(IRON, -7.1, -4.3, -3.3 - 2.3 * up, 7.1, -3.8, -3.2);
        }
        // The level: its bubble goes where the hand comes from.
        k.box(IRON, -2.9, -3, 1.3, -2.3, -2, 2.6).box(IRON, 2.3, -3, 1.3, 2.9, -2, 2.6).box(IRON, -2.4, -3, 1.4, 2.4, -2.75, 2.5);
        k.lit(GLASS, 0.45, -2.3, -2.75, 1.5, 2.3, -2.15, 2.4).box(HEART, part.x - 0.4, -2.5, 1.7, part.x + 0.4, -1.98, 2.3);
        k.box(IRON, -0.72, -2.8, 1.45, -0.6, -2.08, 2.45).box(IRON, 0.6, -2.8, 1.45, 0.72, -2.08, 2.45);
        head.set(k.where(0, -3.5f, 0));
    }

    /** A fan of long tines with a pinwheel at its heart. */
    private void rake(Kit k) {
        handle(k, -5, 5);
        pommel(k, -5);
        k.rod(COPPER, 2, 4.6, 5.8).rod(GREEN_COPPER, 2.2, 5, 5.4);
        for (int i = -3; i <= 3; i++) {
            float bend = Mth.clamp(swingX.x * 0.25f, -14, 14) + (float) Math.sin(Light.time() * 3 + i) * 1.2f;
            k.push().move(0, 5.4, 0).turnZ(-i * 13).turnX(bend * 0.4);
            k.box(IRON, -0.22, 0, -0.16, 0.22, 4.4, 0.16).move(0, 4.4, 0).turnX(-14 + bend);
            k.box(IRON, -0.2, 0, -0.14, 0.2, 2.2, 0.14).move(0, 2.2, 0).turnX(-62);
            k.box(TELURITE, -0.24, 0, -0.18, 0.24, 1.3, 0.18).pop();
        }
        for (int i = -3; i < 3; i++) k.push().move(0, 5.4, 0).turnZ(-(i + 0.5) * 13).box(ROPE, -0.52, 3.1, -0.28, 0.52, 3.55, 0.28).pop(); // what ties them together
        k.push().move(0, 5.6, 1).turnZ(-spin);
        for (int i = 0; i < 4; i++) k.push().turnZ(i * 90).turnY(28).box(i % 2 == 0 ? CLOTH : SNOW, 0.2, 0.05, -0.08, 2.3, 1.15, 0.08).pop();
        k.box(HEART, -0.42, -0.42, -0.2, 0.42, 0.42, 0.5).pop();
        head.set(k.where(0, 9, 0));
    }

    /** Two rulers on a hinge: they open to the slope being drawn. */
    private void square(Kit k) {
        handle(k, -4, 4.2);
        pommel(k, -4);
        k.box(COPPER, -0.95, 3.8, -0.95, 0.95, 5, 0.95);
        k.push().move(0, 6, 0);
        for (int i = 0; i < 2; i++) {
            k.push().turnZ(i == 0 ? 0 : -part.x).move(0, 0, i == 0 ? -0.45 : 0.45);
            k.box(RULER, -9, -0.65, -0.3, 0, 0.65, 0.3).box(COPPER, -9.9, -0.8, -0.42, -8.8, 0.8, 0.42).box(i == 0 ? GREEN_COPPER : COPPER, -1.4, -0.8, -0.42, 1, 0.8, 0.42);
            if (i == 1) {
                for (int s = 0; s < 5; s++) { // level, however the ruler lies
                    float come = Mth.clamp(second.x * 1.8f - s * 0.16f, 0, 1.1f);
                    if (come > 0.02f) k.push().move(-2.2 - s * 1.4, 0.6, 0).turnZ(part.x).box(STONE, -0.75 * come, -0.05, -0.62 * come, 0.75 * come, 0.6 * come, 0.62 * come).pop();
                }
                head.set(k.where(-9, 0, 0));
            }
            k.pop();
        }
        for (int i = 0; i < 2; i++) k.push().turnZ(i * 45).box(IRON, -0.95, -0.95, -1, 0.95, 0.95, 1).pop();
        k.push().turnZ(spin).box(HEART, -0.5, -0.5, -1.25, 0.5, 0.5, 1.25).pop();
        // The angle itself, as an arc of light.
        for (int i = 0; i * 7 < part.x; i++) k.push().turnZ(-i * 7).lit(HEART, 0.8, -5.6, -0.14, -0.1, -5.3, 0.3, 0.1).pop();
        k.pop();
    }

    /** A living branch; its bud opens as the ground is pulled up. */
    private void sprout(Kit k, float t) {
        k.rod(WOOD, 1.4, -4.6, 1).rod(LEATHER, 1.66, -2.2, 2).rod(ROPE, 1.8, 2, 2.4).rod(ROPE, 1.8, -2.6, -2.2);
        k.push().move(0, -4.6, 0);
        for (int i = 0; i < 3; i++) k.push().turnY(i * 120 + 20).turnZ(24 + Math.sin(t * 1.7 + i) * 4).rod(WOOD, 0.5, -1.7, 0.2).pop(); // roots
        k.pop();
        k.push().move(0, 1, 0).turnZ(-7).rod(WOOD, 1.25, 0, 3.2);
        leaf(k, 1.6, 70, t, 0);
        k.move(0, 3.1, 0).turnZ(13).rod(WOOD, 1.05, 0, 2.6);
        leaf(k, 0.7, 200, t, 1.3);
        leaf(k, 1.9, 320, t, 2.1);
        k.move(0, 2.5, 0).turnZ(-6);
        k.rod(GREEN_COPPER, 1.5, -0.3, 0.5);
        float open = part.x;
        k.push().move(0, 0.4 + open * 0.018, 0).turnY(spin);
        k.rod(TELURITE, 0.95, 0, 1.5).rod(HEART, 0.6, 1.5, 2.3 + open * 0.012).pop();
        for (int ring = 0; ring < 2; ring++)
            for (int i = 0; i < 4; i++) {
                k.push().move(0, 0.3, 0).turnY(i * 90 + ring * 45 + spin * 0.12).move(0.55 - ring * 0.12, 0, 0).turnZ(-open * (ring == 0 ? 1.15 : 0.8) + 4);
                k.box(PETAL, -0.12, 0, -0.75, 0.14, 2, 0.75).move(0, 1.95, 0).turnZ(12 + open * 0.55);
                k.box(PETAL, -0.1, 0, -0.5, 0.12, 1.1, 0.5).pop();
            }
        head.set(k.where(0, 2, 0));
        k.pop();
    }

    private void leaf(Kit k, double y, double round, float t, double phase) {
        k.push().move(0, y, 0).turnY(round).move(0.5, 0, 0).turnZ(28 + Math.sin(t * 2.1 + phase) * 7 + swingZ.x * 0.2).turnX(Math.sin(t * 1.6 + phase) * 8);
        k.box(LEAF, 0, -0.1, -0.55, 1.5, 0.1, 0.55).move(1.45, 0, 0).turnZ(-22).box(LEAF, 0, -0.08, -0.38, 1.1, 0.08, 0.38).pop();
    }

    /** A hand drill whose bit goes round for as long as the well goes down. */
    private void drill(Kit k) {
        handle(k, -4, 3.4);
        pommel(k, -4);
        k.box(COPPER, -1.5, 3, -2.6, 1.5, 6, 2.2).box(GREEN_COPPER, -1.7, 3.5, -1.9, 1.7, 5.5, -1.1).box(GREEN_COPPER, -1.7, 3.5, 0.8, 1.7, 5.5, 1.5).box(IRON, -0.7, 5.9, -1.6, 0.7, 6.5, 1.2);
        k.lit(TELURITE, 0.9, -0.9, 3.8, 2.1, 0.9, 5.2, 2.5);
        for (int i = -1; i <= 1; i += 2) { // cogs on both sides
            k.push().move(i * 1.9, 4.5, 0).turnY(90).turnZ(spin * 0.5 * i);
            for (int j = 0; j < 4; j++) k.push().turnZ(j * 45).box(IRON, -1.5, -0.32, -0.25, 1.5, 0.32, 0.25).pop();
            k.box(COPPER, -0.6, -0.6, -0.4, 0.6, 0.6, 0.4).pop();
        }
        k.push().move(0, 4.5, -2.6).turnZ(spin);
        k.box(IRON, -1.1, -1.1, -0.9, 1.1, 1.1, 0).box(COPPER, -0.8, -0.8, -1.5, 0.8, 0.8, -0.9).box(IRON, -0.35, -0.35, -9, 0.35, 0.35, -1.4);
        for (int i = 0; i < 12; i++) {
            double r = 1.85 - i * 0.09;
            k.push().move(0, 0, -1.9 - i * 0.6).turnZ(i * 30).box(i % 3 == 0 ? TELURITE : IRON, -r, -0.42, -0.18, r, 0.42, 0.18).pop();
        }
        k.push().turnZ(45).box(HEART, -0.45, -0.45, -10.2, 0.45, 0.45, -9).pop();
        head.set(k.where(0, 0, -9));
        k.pop();
    }

    /** A wide brush; its bristles bend with the stroke and carry the colours of the palette. */
    private void brush(Kit k) {
        handle(k, -5, 4.2);
        pommel(k, -5);
        k.box(COPPER, -1.9, 4, -0.95, 1.9, 6, 0.95).box(GREEN_COPPER, -2.05, 4.5, -1.1, 2.05, 5, 1.1).box(ROPE, -2, 5.4, -1.05, 2, 5.75, 1.05);
        k.box(TELURITE, -0.45, 4.35, 0.9, 0.45, 5.15, 1.3);
        var level = Minecraft.getInstance().level;
        for (int i = 0; i < 6; i++)
            for (int j = 0; j < 2; j++) {
                double wide = (i - 2.5) * 0.66, late = Math.sin(Light.time() * 2.2 + i * 0.9 + j) * 1.5, tall = 1 + second.x * (i - 2.5) * 0.2;
                int n = palette.size(), c = paint(level, turn == 2 ? i * n / 6 : i + j * 3), low = turn == 1 ? paint(level, 0) : c, mid = turn == 1 ? paint(level, n / 2) : c;
                if (turn == 1) c = paint(level, n - 1); // one over the other, as they will lie
                k.push().move(wide * 0.86, 5.9, (j - 0.5) * 0.85).turnZ(-wide * 2 - part.x * 0.35 + late);
                if (turn == 1) k.tint(low == 0 ? 0x86B75A : low);
                k.box(turn == 1 ? WHITE : BRISTLE, -0.32, 0, -0.38, 0.32, 1.9, 0.38).tint(0xFFFFFF).move(0, 1.85, 0).turnZ(-part.x * 0.6).turnX((j - 0.5) * -10).scale(1, tall, 1);
                if (turn == 1) k.tint(mid == 0 ? 0x86B75A : mid);
                k.box(turn == 1 ? WHITE : BRISTLE, -0.3, 0, -0.34, 0.3, 1, 0.34).tint(Light.mix(0xFFFFFF, c, turn == 1 ? 1 : 0.55f)).box(turn == 1 ? WHITE : BRISTLE, -0.29, 1, -0.32, 0.29, 1.7, 0.32).tint(c == 0 ? 0x86B75A : c).box(WHITE, -0.25, 1.7, -0.27, 0.25, 2.3 + 0.2 * (i % 2), 0.27).tint(0xFFFFFF).pop();
            }
        if (third.x > 0.03f) { // a plate with a window in it: only what is seen through it gets painted
            k.push().move(-2.4, 5.2, 1.5).turnZ(-100 * (1 - third.x));
            k.box(COPPER, 0, 0, -0.12, 4.8, 1, 0.12).box(COPPER, 0, 3.6, -0.12, 4.8, 4.6, 0.12).box(COPPER, 0, 1, -0.12, 1.2, 3.6, 0.12).box(COPPER, 3.6, 1, -0.12, 4.8, 3.6, 0.12);
            k.box(TELURITE, 1.1, 0.9, -0.16, 3.7, 1.15, 0.16).box(TELURITE, 1.1, 3.45, -0.16, 3.7, 3.7, 0.16).box(TELURITE, 1.1, 1.15, -0.16, 1.35, 3.45, 0.16).box(TELURITE, 3.45, 1.15, -0.16, 3.7, 3.45, 0.16).pop();
        }
        head.set(k.where(0, 8, 0));
    }

    /** The colour of one of the blocks of the mix, and the green of moss while there are none. */
    private int paint(@org.jetbrains.annotations.Nullable net.minecraft.world.level.Level level, int i) {
        return palette.isEmpty() || level == null ? 0x86B75A : palette.get(i % palette.size()).getMapColor(level, BlockPos.ZERO).col;
    }

    /** A dried gourd full of seeds: it rattles as it goes, and what falls out of it already shines. The flower on it opens while it is at work. */
    private void gourd(Kit k, float t) {
        handle(k, -4.6, 4.2);
        pommel(k, -4.6);
        k.push().move(0, 4.1, 0).turnZ(part.x * 0.5).rod(COPPER, 1.5, 0, 0.7).rod(ROPE, 1.72, 0.7, 1.2);
        k.rod(PLANK, 1.9, 1.2, 1.9).rod(PLANK, 2.6, 1.9, 4.2).rod(PLANK, 2.1, 4.2, 5).rod(PLANK, 1.2, 5, 5.7).rod(GREEN_COPPER, 2.72, 2.8, 3.3);
        for (int i = 0; i < 6; i++) k.push().turnY(i * 60 + 30).box(HEART, 2.45, 3.5, -0.24, 2.68, 3.95, 0.24).pop();
        for (int i = 0; i < 3; i++) k.push().turnY(i * 120).box(TELURITE, 2.6, 2.6, -0.4, 2.9, 3.5, 0.4).pop();
        double open = second.x;
        k.rod(LEAF, 0.34, 5.6, 7);
        leaf(k, 5.8, 40 + 30 * open, t, 0);
        leaf(k, 5.8, 220 + 30 * open, t, 1.7);
        k.push().move(0, 7, 0).turnY(t * 30 * open);
        for (int i = 0; i < 6; i++) k.push().turnY(i * 60).turnZ(-14 - 58 * open).box(PETAL, -0.1, 0, -0.42, 0.12, 1.5, 0.42).pop();
        k.rod(HEART, 0.42, 0, 0.55 + 0.25 * open).pop();
        for (int i = 0; i < 7 && open > 0.05; i++) { // seeds, on their way down
            double c = (t * 1.8 + i / 7.0) % 1, g = i * 2.4;
            k.push().move(Math.cos(g) * (2.7 + 1.6 * c), 3.7 + 1.1 * Math.sin(c * 3.1), Math.sin(g) * (2.7 + 1.6 * c)).turnZ(c * 300).lit(HEART, 0.9 * open * (1 - c), -0.12, -0.2, -0.12, 0.12, 0.2, 0.12).pop();
        }
        head.set(k.where(0, 7.5f, 0));
        k.pop();
        sickle(k, Mth.clamp(third.x, 0, 1.15f), t);
    }

    /** Boxes, as the clouds of the game are: where each is, how wide and long, and how high it goes. */
    private static final float[][] PUFFS = {{0, 0, 2.5f, 1.5f, 0.75f}, {0.5f, 0.9f, 1.6f, 1.2f, 0.5f}, {-0.7f, -1, 1.5f, 1.1f, 0.6f}, {-0.6f, 0.1f, 1.35f, 1.05f, 1.45f}, {1.1f, -0.2f, 1.0f, 0.95f, 1.15f}, {-0.35f, 0, 0.75f, 0.7f, 1.95f}, {2.2f, 0.4f, 0.9f, 0.8f, 0.35f}};

    /** A cloud on a forked staff. It rains out of it, more or less as the mode says; for a landslide it is stones that hang there, and grind on each other. */
    private void cloud(Kit k, float t) {
        handle(k, -5, 4.6);
        pommel(k, -5);
        k.rod(COPPER, 1.3, 4.4, 5.3).rod(GREEN_COPPER, 1.5, 4.7, 5);
        for (int i = 0; i < 2; i++) { // the fork, and the light that keeps the cloud there
            k.push().move(0, 5.2, 0).turnY(i * 180).turnZ(-52);
            k.box(COPPER, -0.26, 0, -0.26, 0.26, 2.1, 0.26).move(0, 2, 0).turnZ(38).box(COPPER, -0.23, 0, -0.23, 0.23, 1.6, 0.23).move(0, 1.6, 0).turnZ(34).box(TELURITE, -0.3, 0, -0.3, 0.3, 0.9, 0.3).pop();
        }
        k.lit(HEART, 0.6 + 0.3 * Math.sin(t * 3), -0.3, 5.6 + 0.12 * Math.sin(t * 2), -0.3, 0.3, 6.2 + 0.12 * Math.sin(t * 2), 0.3);
        float stones = Mth.clamp(part.x, 0, 1), dark = Mth.clamp(third.x, 0, 1), on = second.x;
        k.push().move(0.1 * Math.sin(t * 1.3) + swingZ.x * 0.02, 9.1 + 0.22 * Math.sin(t * 1.9), swingX.x * 0.02);
        for (int i = 0; i < PUFFS.length; i++) {
            var p = PUFFS[i];
            double breath = 1 + 0.06 * Math.sin(t * 2.2 + i * 1.7) + 0.10 * on;
            if (stones < 0.98f) {
                double q = (0.8 + 0.25 * dark) * breath * (1 - stones), x = p[0] * q, z = p[1] * q, y = 0.1 * Math.sin(t * 1.7 + i * 2);
                k.box(dark > 0.85f && i % 3 != 2 ? STONE : SNOW, x - p[2] * q, -0.75 * q + y * 0.4, z - p[3] * q, x + p[2] * q, p[4] * q + y, z + p[3] * q);
            }
            if (stones > 0.02f) {
                double g = i * 0.9 + t * (0.5 + 2.6 * on), r = (0.55 + 0.35 * (i % 3)) * stones, far = 1.5 + 0.7 * (i % 2);
                k.push().move(Math.cos(g) * far, Math.sin(g * 1.7 + i) * 0.8 - 0.25 * on * Math.abs(Math.sin(t * 11 + i)), Math.sin(g) * far).turnY(t * 60 + i * 50).turnX(i * 40 + t * 35).box(i % 3 == 0 ? EARTH : STONE, -r, -r, -r, r, r, r).pop();
            }
        }
        int drops = Math.round(4 + 12 * dark);
        for (int i = 0; i < drops; i++) {
            double c = (t * (1.1 + 0.9 * on) + i * 0.618) % 1, g = i * 2.4, r = 0.5 + 1.9 * ((i * 0.37) % 1), l = stones > 0.5f ? 0.14 : 0.5 + 0.35 * on;
            double y = -1.2 - c * (2.2 + 3.4 * on), light = (0.35 + 0.65 * on) * (1 - c * c);
            if (light > 0.03) k.lit(stones > 0.5f ? EARTH : GLASS, light, Math.cos(g) * r - 0.07, y - l, Math.sin(g) * r - 0.07, Math.cos(g) * r + 0.07, y, Math.sin(g) * r + 0.07);
        }
        if (dark > 0.85f && stones < 0.5f && on > 0.4f && t * 1.7 % 1 < 0.09) // lightning, now and then
            for (int i = 0; i < 4; i++) k.lit(HEART, 1, -0.12 + 0.5 * (i % 2), -1.6 - i * 1.1, -0.12, 0.12 + 0.5 * (i % 2), -0.5 - i * 1.1, 0.12);
        head.set(k.where(0, 0, 0));
        k.pop();
    }

    /** A sea small enough for a copper cage: it stands level however it is held, rises with the tide, and runs out in a whirl. A boat lives on it. */
    private void tank(Kit k, float t) {
        handle(k, -5, 4.2);
        pommel(k, -5);
        k.rod(COPPER, 2.6, 4, 4.7).rod(GREEN_COPPER, 3, 4.3, 4.6);
        k.push().turnY(32); // or a corner would stand before the boat
        double r = 2.45, y0 = 5.2, high = 4.8;
        k.box(COPPER, -r, 4.7, -r, r, y0, r).box(COPPER, -r, y0 + high, -r, -r + 0.6, y0 + high + 0.5, r).box(COPPER, r - 0.6, y0 + high, -r, r, y0 + high + 0.5, r).box(COPPER, -r, y0 + high, -r, r, y0 + high + 0.5, -r + 0.6).box(COPPER, -r, y0 + high, r - 0.6, r, y0 + high + 0.5, r);
        for (int i = 0; i < 4; i++) {
            double x = i % 2 == 0 ? -r : r - 0.5, z = i < 2 ? -r : r - 0.5;
            k.box(COPPER, x, y0, z, x + 0.5, y0 + high, z + 0.5).box(TELURITE, x - 0.12, y0 + high * 0.42, z - 0.12, x + 0.62, y0 + high * 0.58, z + 0.62);
        }
        double whirl = Mth.clamp(second.x, 0, 1.2f), full = y0 + high * Mth.clamp(part.x, 0.06f, 0.97f), q = 2 * (r - 0.1) / 6, tx = Math.tan(Mth.clamp(swingZ.x, -40, 40) * 0.011), tz = Math.tan(Mth.clamp(swingX.x, -40, 40) * 0.011), mid = 0;
        for (int i = 0; i < 6; i++)
            for (int j = 0; j < 6; j++) {
                double x = -r + 0.1 + (i + 0.5) * q, z = -r + 0.1 + (j + 0.5) * q, far = Math.hypot(x, z);
                double y = full + x * tx + z * tz + (0.12 + 0.14 * hold) * Math.sin(t * 3.1 + x * 1.3 + z * 0.9) + whirl * (0.55 * far - 1.1 + 0.2 * Math.sin(Math.atan2(z, x) * 2 + t * 11));
                y = Mth.clamp(y, y0 + 0.15, y0 + high + 0.3);
                if (i / 2 == 1 && j / 2 == 1) mid += y / 4;
                k.box(WATER, WATER, x - q / 2, y0, z - q / 2, x + q / 2, y, z + q / 2, 0x3F, 0);
                if ((i * 5 + j * 3) % 7 == 0) k.lit(WATER, 0.35 + 0.3 * Math.sin(t * 2.3 + i + j), x - q / 2, y - 0.1, z - q / 2, x + q / 2, y + 0.02, z + q / 2);
            }
        k.push().move(whirl * 0.9 * Math.cos(t * 5), mid + 0.1, whirl * 0.9 * Math.sin(t * 5)).scale(1.3).turnY(spin * (whirl > 0.1 ? 1 : 0.3) + 20).turnZ(6 * Math.sin(t * 2.3) + swingZ.x * 0.3).turnX(5 * Math.sin(t * 1.9));
        k.box(PLANK, -0.85, 0, -0.36, 0.85, 0.36, 0.36).box(PLANK, -1.15, 0.24, -0.2, 1.15, 0.5, 0.2).box(PALE_WOOD, -0.07, 0.3, -0.07, 0.07, 2, 0.07).box(WHITE, 0.07, 0.75, -0.04, 0.8, 1.8, 0.04).box(CLOTH, -0.42, 1.55, -0.03, -0.07, 1.85, 0.03).pop();
        for (int i = 0; i < 5; i++) { // what runs out of it, or comes up in it
            double c = (t * 1.2 + i * 0.2) % 1, g = i * 2.4;
            if (whirl > 0.1) k.lit(WATER, 0.8 * (1 - c), Math.cos(g) * 1.6 - 0.12, 4.6 - c * c * 7, Math.sin(g) * 1.6 - 0.12, Math.cos(g) * 1.6 + 0.12, 5 - c * c * 7, Math.sin(g) * 1.6 + 0.12);
            else if (hold > 0.2f) k.lit(GLASS, 0.7 * (1 - c), Math.cos(g) * r - 0.1, full + c * 3 - 0.1, Math.sin(g) * r - 0.1, Math.cos(g) * r + 0.1, full + c * 3 + 0.1, Math.sin(g) * r + 0.1);
        }
        head.set(k.where(0, 8, 0));
        k.pop();
    }

    /** Folded it lies along the gourd; the mode lets it out, one piece after another. */
    private void sickle(Kit k, float out, float t) {
        if (out < 0.02f) return;
        k.push().move(0, 9.4, 0).turnY(90).rod(GREEN_COPPER, 0.75, -0.5, 0.5).rod(TELURITE, 0.4, -0.75, 0.75);
        k.turnX(-28 + 118 * (1 - out));
        for (int i = 0; i < 9; i++) {
            double w = 0.95 - 0.09 * i, u = Mth.clamp(out * 1.6 - i * 0.075, 0, 1);
            k.push().box(COPPER, -0.16, -0.1, -w * 0.5, 0.16, 1.45 * u, w * 0.1).box(SNOW, -0.09, -0.1, w * 0.1, 0.09, 1.45 * u, w * 0.62).pop();
            if (hold > 0.05f) k.lit(HEART, 0.8 * hold * (0.5 + 0.5 * Math.sin(t * 9 - i * 0.7)), -0.05, 0, w * 0.6, 0.05, 1.4 * u, w * 0.72);
            k.move(0, 1.36 * u, 0).turnX(23 * u);
        }
        head.set(k.where(0, 0, 0));
        k.pop();
    }

    // ---- the plate and what it remembers

    @Nullable private static runo.core.BlockMap remembered;
    private static int known = -1;
    private static int[] small = new int[0];
    private static final int GRID = 9;

    /** The remembered building, made of a few hundred little cubes at most: its size, then a place and a colour for each. */
    private static void remember() {
        var plan = ClientBook.plan;
        if (remembered == plan && known == plan.cells.size()) return;
        remembered = plan;
        known = plan.cells.size();
        small = new int[0];
        var level = Minecraft.getInstance().level;
        if (plan.isEmpty() || level == null) return;
        var b = plan.bounds();
        float k = Math.min(1, (float) GRID / Math.max(b.getXSpan(), Math.max(b.getYSpan(), b.getZSpan())));
        var found = new java.util.HashMap<Integer, Integer>();
        for (var e : plan.cells.long2ObjectEntrySet()) {
            int c = e.getValue().getMapColor(level, BlockPos.ZERO).col;
            if (c == 0) continue; // air, glass and the like
            var at = BlockPos.of(e.getLongKey());
            found.put((int) ((at.getX() - b.minX()) * k) | (int) ((at.getY() - b.minY()) * k) << 5 | (int) ((at.getZ() - b.minZ()) * k) << 10, c);
        }
        if (found.isEmpty()) return;
        small = new int[found.size() * 2 + 3];
        small[0] = (int) Math.ceil(b.getXSpan() * k);
        small[1] = (int) Math.ceil(b.getYSpan() * k);
        small[2] = (int) Math.ceil(b.getZSpan() * k);
        int i = 3;
        for (var e : found.entrySet()) {
            small[i++] = e.getKey();
            small[i++] = e.getValue();
        }
    }

    private void plate(Kit k, float t) {
        if (this == MINE) remember(); // what is in somebody else's plate is theirs to know
        int[] small = this == MINE ? Tools.small : new int[0];
        float shut = 1 - Mth.clamp(beat(since(Act.HIT), 0, 1, 0.12f, 0, 0.22f, 0, 0.45f, 1), 0, 1);
        k.move(-4.6, 4.2, 0);
        k.box(CARVED, -4.2, -4.2, -0.4, 4.2, 4.2, 0.35).box(WOOD, -4.6, -4.6, -0.75, 4.6, 4.6, -0.4);
        for (int i = 0; i < 4; i++) {
            k.push().turnZ(i * 90);
            k.box(COPPER, -4.4, 4.1, -0.8, 4.4, 5.1, 0.65);
            k.box(GREEN_COPPER, 3.9, 3.9, -0.95, 5.3, 5.3, 0.85).box(TELURITE, 4.3, 4.3, 0.8, 4.9, 4.9, 1.1);
            // Four leaves that close over it to take a building.
            if (shut > 0.02f) k.box(COPPER, -4.1 * shut, 4.1 - 4.1 * shut, 0.4 + i * 0.03, 4.1 * shut, 4.1, 0.62 + i * 0.03);
            k.pop();
        }
        for (int i = 1; i <= 3; i++) { // the same plate over again, of light, one behind the other
            float there = Mth.clamp(third.x - i + 1, 0, 1);
            if (there < 0.03f) continue;
            double x = -2.6 * i * there, z = -1.3 * i * there, r = 4.9 * (1 - 0.08 * i), a = (0.6 - 0.15 * i) * there;
            for (int j = 0; j < 4; j++) k.push().move(x, 0.5 * i * there, z).turnZ(j * 90).lit(HEART, a, -r, r - 0.4, -0.12, r, r, 0.12).pop();
        }
        // A needle that shows which way it will face.
        k.push().turnZ(part.x).box(HEART, -0.3, 4.4, 0.6, 0.3, 5.6, 1).pop();
        float out = second.x, use = since(Act.USE);
        k.push().move(0, 0, 0.4 + (use < 0.6f ? 5 * Motion.ease(use / 0.35f) : 0) * (1 - out));
        if (small.length > 3 && out > 0.03f) {
            k.move(0, 0, 2.1 + Math.sin(t * 1.5) * 0.25).turnX(26).turnY(part.x + Math.sin(t * 0.7) * 14 + 28).scale(0.62 * out).scale(9.0 / Math.max(6, Math.max(small[0], Math.max(small[1], small[2]))));
            if (mirror) k.turnY(180);
            for (int n = 0; n < (turn > 3 ? 4 : 1); n++) { // one, or a few of them here and there
                if (turn > 3) k.push().move((n % 2 - 0.5) * small[0] * 1.15, -small[1] * 0.2 + (n * 7 % 4) * 0.4, (n / 2 + 0.1) * small[2] * 1.15).turnY(n * 90 + 20).scale(0.6 * beat(since(Act.STROKE), 0, 0.5f + 0.12f * n, 0.25f, 1.1f, 0.4f, 1));
                sketch(k, small);
                if (turn > 3) k.pop();
            }
            k.tint(0xFFFFFF);
        } else k.lit(HEART, 0.5 + 0.3 * Math.sin(t * 2), -0.5, -2.2, 0, 0.5, -1, 0.25); // light behind the door of the carved house
        head.set(k.where(0, 0, 1));
        k.pop();
    }

    /** What is remembered, in few and small blocks. */
    private void sketch(Kit k, int[] small) {
        for (int i = 3; i + 1 < small.length; i += 2) {
            double x = (small[i] & 31) - small[0] / 2.0, y = (small[i] >> 5 & 31) - small[1] / 2.0, z = (small[i] >> 10 & 31) - small[2] / 2.0;
            k.tint(small[i + 1]).box(WHITE, WHITE, x, y, z, x + 1, y + 1, z + 1, 0x3E, 0.3f);
        }
    }

    /** Two rings, one through the other. They ring together when a link is made. */
    private void rings(Kit k) {
        double lit = tied ? 1 : 0.35, snap = part.x;
        k.push().move(-3.1, 0, 0);
        ring(k, COPPER, TELURITE, 3.1, 1.15, lit);
        k.push().move(3.1, 0, 0).rod(LEATHER, 1.5, -1.3, 1.3).pop();
        k.move(-1.1 + snap * 0.9, -2.7 + snap * 0.9, 0).turnZ(-24 + swingZ.x * 0.8 + snap * 30).turnX(swingX.x * 0.6).turnY(78 - snap * 34).move(0, -2.6, 0);
        ring(k, GREEN_COPPER, TELURITE, 2.9, 1.05, lit);
        head.set(k.where(0, 2, 0));
        k.push().move(0, -2.9, 0).turnZ(swingZ.x * 0.5).rod(IRON, 0.5, -1.2, 0).move(0, -1.2, 0).turnY(spin).rod(TELURITE, 1, -1.5, 0).rod(HEART, 0.6, -2.1, -1.5).pop();
        k.pop();
    }

    /** Wet on one side, dry on the other; the mode turns it over. */
    private void oar(Kit k, float t) {
        handle(k, -5.5, 5.6);
        pommel(k, -5.5);
        k.rod(COPPER, 1.8, 5.2, 5.9).push().turnY(part.x);
        k.box(PLANK, -1.3, 5.8, -0.35, 1.3, 7, 0.35).box(PLANK, -1.9, 7, -0.35, 1.9, 11.4, 0.35).box(PLANK, -1.4, 11.4, -0.32, 1.4, 12.2, 0.32);
        for (int i = -1; i <= 1; i += 2) k.box(COPPER, i > 0 ? 1.8 : -2.2, 7, -0.45, i > 0 ? 2.2 : -1.8, 11.4, 0.45);
        k.box(COPPER, -1.5, 12.1, -0.42, 1.5, 12.5, 0.42);
        // Water runs down its face for as long as there is water to draw.
        float wet = 1 - Mth.clamp(part.x / 180, 0, 1);
        if (wet > 0.05f) for (int i = 0; i < 5; i++) {
            double c = (t * (0.5 + 0.9 * hold) + i * 0.2) % 1, x = Math.sin(i * 2.4) * 1.05, y = 11.2 - c * 4;
            k.lit(WATER, 0.7 * wet, x - 0.35, y - 0.75, 0.34, x + 0.35, y + 0.45, 0.5);
        }
        for (int i = 0; i < 3; i++) k.box(TELURITE, -0.95 + i * 0.7, 9 + Math.sin(t * 3 + i * 1.4) * 0.4, -0.5, -0.45 + i * 0.7, 9.5 + Math.sin(t * 3 + i * 1.4) * 0.4, -0.3);
        head.set(k.where(0, 10, 0));
        k.pop();
        if (wet > 0.5f) for (int i = 0; i < 3; i++) { // and drips
            double c = (t * 1.3 + i / 3.0) % 1;
            k.push().move(Math.sin(i * 5) * 1.6, 7 - c * c * 7, 0.6).lit(WATER, 0.6, -0.18, -0.3, -0.18, 0.18, 0.3, 0.18).pop();
        }
    }

    /** A river stone that turns in a fork. A blade comes out in front of it to carve, and earth gathers around it to add. */
    private void pebble(Kit k, float t) {
        handle(k, -5, 4.4);
        pommel(k, -5);
        k.rod(COPPER, 2.1, 4.2, 5.4).rod(GREEN_COPPER, 2.35, 4.6, 5);
        for (int i = -1; i <= 1; i += 2) {
            k.push().move(0, 5.2, 0).turnZ(i * -38).box(COPPER, -0.42, 0, -0.55, 0.42, 3.4, 0.55).pop();
            k.box(COPPER, i * 2.45 - 0.42, 7.2, -0.5, i * 2.45 + 0.42, 9.6, 0.5).box(TELURITE, i * 2.45 - 0.55, 8.2, -0.35, i * 2.45 + 0.55, 8.9, 0.35);
        }
        k.push().move(0, 8.6, 0).turnX(spin).turnZ(90);
        for (int i = 0; i < 2; i++) { // round enough, out of boxes: wide in the middle, narrow at the ends
            k.push().turnY(i * 45).rod(STONE, 3.9, -0.7, 0.7).rod(STONE, 3.4, -1.3, 1.3).rod(STONE, 2.4, -1.75, 1.75).pop();
            k.push().turnY(i * 45).rod(HEART, 3.98, -0.16, 0.16).pop(); // the vein in it
        }
        k.pop();
        float carve = Mth.clamp(part.x, 0, 1.2f), grow = Mth.clamp(second.x, 0, 1.2f), chip = Mth.clamp(third.x, 0, 1.2f);
        if (carve > 0.03f) {
            k.push().move(0, 9.2, 0).turnX(Mth.sin(t * 40) * 2 * hold);
            k.box(IRON, -1.5, 0, -0.35, 1.5, 3.6 * carve, 0.35).box(IRON, -1.75, 3.2 * carve, -0.25, 1.75, 4.6 * carve, 0.25).box(TELURITE, -1.75, 4.6 * carve, -0.14, 1.75, 5.2 * carve, 0.14).pop();
        }
        if (grow > 0.03f) for (int i = 0; i < 4; i++) {
            double c = t * (1.4 + 3 * hold) + i * Math.PI / 2, r = 3.4 - 0.9 * hold, s = (0.62 + 0.14 * (i & 1)) * grow;
            k.push().move(Math.cos(c) * 0.9, 8.6 + Math.sin(c) * r, Math.cos(c) * r).turnY(t * 60 + i * 40).turnX(t * 45);
            k.box(EARTH, i % 2 == 0 ? GRASS : EARTH, -s, -s, -s, s, s, s, 0x3F, 0).pop();
        }
        if (chip > 0.03f) { // it breaks into flint: a point before it, and edges all round
            k.push().move(0, 10.6, 0).box(STONE, -1.5, 0, -1, 1.5, 2.1 * chip, 1).box(STONE, -1, 2.1 * chip, -0.7, 1, 3.8 * chip, 0.7).box(TELURITE, -0.5, 3.8 * chip, -0.35, 0.5, 5.1 * chip, 0.35).pop();
            k.push().move(0, 8.6, 0).turnX(spin);
            for (int i = 0; i < 5; i++) k.push().turnX(i * 72).turnZ(i % 2 == 0 ? 12 : -12).box(STONE, -0.75, 3.2, -0.6, 0.75, 3.7 + 1.1 * chip, 0.6).box(IRON, -0.45, 3.7 + 1.1 * chip, -0.35, 0.45, 4.1 + 1.6 * chip, 0.35).pop();
            k.pop();
        }
        head.set(k.where(0, 9 + 4 * carve + 5 * chip, 0));
    }

    /** The wheel road makers measured with: it rolls ahead of whoever walks, and a small bell rings at every post. */
    private void wheel(Kit k, float t) {
        handle(k, -4.6, 4.2);
        pommel(k, -4.6);
        k.rod(COPPER, 1.9, 4, 4.9).box(COPPER, -1.5, 4.9, -0.7, 1.5, 5.9, 0.7);
        for (int i = -1; i <= 1; i += 2) k.box(WOOD, -0.42, 5.4, i * 1.35 - 0.3, 0.42, 11.4, i * 1.35 + 0.3).box(GREEN_COPPER, -0.6, 10.5, i * 1.35 - 0.42, 0.6, 11.7, i * 1.35 + 0.42).box(COPPER, -0.5, 5.1, Math.min(0, i * 1.6), 0.5, 5.7, Math.max(0, i * 1.6));
        k.push().move(0, 11.1, 0).turnZ(-spin);
        k.box(IRON, -0.35, -0.35, -1.9, 0.35, 0.35, 1.9);
        for (int i = 0; i < 4; i++) k.push().turnZ(i * 45).box(i % 2 == 0 ? PALE_WOOD : WOOD, -0.2, -4, -0.2, 0.2, 4, 0.2).pop();
        for (int i = 0; i < 12; i++) k.push().turnZ(i * 30).move(4.1, 0, 0).box(i % 3 == 0 ? COPPER : WOOD, -0.42, -1.16, -0.62, 0.42, 1.16, 0.62).box(IRON, 0.36, -1.2, -0.42, 0.6, 1.2, 0.42).pop();
        if (second.x > 0.02f) for (int i = 0; i < 8; i++) k.push().turnZ(i * 45 + 22).move(4.1 + 0.62 * second.x, 0, 0).box(STONE, -0.3, -0.72, -0.8, 0.35, 0.72, 0.8).pop();
        k.push().move(3.4, 0, 0).box(TELURITE, -0.4, -0.4, -0.85, 0.4, 0.4, 0.85).box(HEART, -0.22, -0.22, -1, 0.22, 0.22, 1).pop();
        k.pop();
        head.set(k.where(0, 15.4f, 0));
        // The bell on its spring.
        float ring = beat(since(Act.USE), 0, 0, 0.05f, 1, 1.1f, 0);
        k.push().move(1.9, 6.4, 0).turnZ(-24 + ring * 26 * Mth.sin(t * 38)).box(COPPER, -0.16, 0, -0.16, 0.16, 1.1, 0.16);
        k.rod(HEART, 0.5, 0.7, 1.2).rod(COPPER, 0.75, 1.1, 2.2).rod(COPPER, 0.5, 2.2, 2.6).pop();
    }

    /** A pair of dividers that opens as wide as what is drawn: a needle that stands, a pen of light that goes round it, and between them the arc that tells how far. */
    private void dividers(Kit k, float t) {
        handle(k, -4.6, 4.2);
        pommel(k, -4.6);
        k.rod(COPPER, 1.9, 4, 4.9).rod(GREEN_COPPER, 2.15, 4.3, 4.6);
        k.push().move(0, 6, 0).turnY(spin);
        for (int i = 0; i < 3; i++) k.push().turnZ(i * 60).box(COPPER, -1.35, -0.75, -0.8, 1.35, 0.75, 0.8).pop(); // the hinge, round enough
        k.push().turnZ(-spin * 0.5).box(IRON, -0.55, -0.55, -1.1, 0.55, 0.55, 1.1).box(HEART, -0.32, -0.32, -1.3, 0.32, 0.32, 1.3).pop();
        float open = part.x;
        for (int i = -1; i <= 1; i += 2) {
            k.push().turnZ(-i * open * 0.62).move(0, 0.6, i * 0.12);
            k.box(COPPER, -0.55, 0, -0.42, 0.55, 3.6, 0.42).box(GREEN_COPPER, -0.7, 3.4, -0.55, 0.7, 4.2, 0.55).box(TELURITE, -0.3, 1.2, 0.36, 0.3, 2.6, 0.52);
            k.move(0, 4, 0).turnZ(i * open * 0.34); // the knees bend inwards
            k.box(IRON, -0.4, 0, -0.32, 0.4, 3, 0.32);
            if (i < 0) k.box(IRON, -0.26, 3, -0.22, 0.26, 4.2, 0.22).box(TELURITE, -0.16, 4.2, -0.14, 0.16, 5.4, 0.14);
            else {
                k.box(PALE_WOOD, -0.5, 2.6, -0.5, 0.5, 4.4, 0.5).box(ROPE, -0.6, 2.9, -0.6, 0.6, 3.3, 0.6).box(HEART, -0.26, 4.4, -0.26, 0.26, 5.3 + 0.2 * Math.sin(t * 5), 0.26);
                head.set(k.where(0, 5, 0));
            }
            k.pop();
        }
        for (int i = 0; i * 9 < open * 1.24f; i++) { // the arc between the knees
            double g = -open * 0.62 + i * 9;
            k.push().turnZ(g).lit(HEART, 0.8, -0.32, 4.7, -0.1, 0.32, 5, 0.1).pop();
        }
        k.pop();
    }

    /** It is blown to raise a mountain, and the bell lights up with it. */
    private void horn(Kit k) {
        var up = k.now();
        // Straight where the hand is, and closed on like the handle of any other: only over it does it begin to bend.
        handle(k, -3.2, 2.8);
        k.rod(HORN, 1.1, -4.1, -3.2).rod(COPPER, 1.5, -4.7, -4.1).rod(IRON, 1.9, -5.1, -4.7);
        // At rest its mouth is towards whoever holds it, to see what it calls; blown, it turns to the land. The handle stays as it is in the hand.
        k.push().turnY(16 - 74 * hold).move(0, 2.9, 0);
        for (int i = 0; i < 9; i++) {
            double w = 1.5 + i * 0.32, l = 1.1, o = w / 2;
            k.rod(HORN, w, i == 0 ? 0 : -0.2, l + 0.1); // each a little into the one before, or the bend would gape
            if (i == 3) k.rod(GREEN_COPPER, w + 0.4, 0.2, 0.8).box(TELURITE, -0.4, 0.15, o + 0.2, 0.4, 0.85, o + 0.45).box(TELURITE, -0.4, 0.15, -o - 0.45, 0.4, 0.85, -o - 0.2);
            if (i == 7) {
                k.rod(COPPER, w + 0.4, 0.2, 0.8);
                // A tassel that swings from under the bell, clear of the hand, and hangs down however the horn leans.
                k.push().move(-o - 0.1, 0.5, 0).like(up).turnX(28 * hold + swingX.x * 0.6).turnZ(swingZ.x * 0.8);
                k.rod(ROPE, 0.3, -1.6, 0).rod(COPPER, 0.8, -2.1, -1.6).rod(CLOTH, 0.95, -3.8, -2.1).rod(TELURITE, 0.5, -4.4, -3.8).pop();
            }
            k.move(0, l, 0).turnZ(6);
        }
        double r = 2.15 + 0.12 * Math.sin(Light.time() * 30) * hold;
        for (int i = 0; i < 4; i++) k.push().turnY(i * 90).box(COPPER, -r - 0.2, 0, r - 0.35, r + 0.2, 0.7, r + 0.25).pop();
        k.lit(TELURITE, 0.45 + 0.55 * hold, -r + 0.3, 0.05, -r + 0.3, r - 0.3, 0.3, r - 0.3).lit(HEART, 0.4 + 0.6 * hold, -r * 0.5, 0.25, -r * 0.5, r * 0.5, 0.45, r * 0.5);
        head.set(k.where(0, 1, 0));
        // What it calls, small, over its mouth.
        float grown = 1.15f + 0.35f * hold + 0.3f * second.x;
        k.push().move(0, 3.6 + 0.25 * Math.sin(Light.time() * 1.7) + 1.4 * hold, 0).like(up).turnY(Light.time() * 22 % 360).move(0, -1.2, 0).scale(grown);
        heap(k, turn);
        k.pop();
        k.pop();
    }

    /** A small one of each kind of mountain. */
    private void heap(Kit k, int way) {
        switch (way) {
            case runo.core.Op.RANGE -> {
                for (int i = 0; i < 3; i++) {
                    double x = (i - 1) * 1.15, h = i == 1 ? 1.7 : i == 0 ? 1.1 : 1.3;
                    k.box(STONE, x - 0.75, 0, -0.6, x + 0.75, h * 0.5, 0.6).box(STONE, x - 0.45, h * 0.5, -0.4, x + 0.45, h, 0.4).box(SNOW, x - 0.22, h, -0.22, x + 0.22, h + 0.35, 0.22);
                }
            }
            case runo.core.Op.MESA -> k.box(EARTH, -1.7, 0, -1.4, 1.7, 0.35, 1.4).box(ROOF, -1.25, 0.35, -1, 1.25, 1.1, 1).box(EARTH, -1.15, 1.1, -0.9, 1.15, 1.35, 0.9).box(ROOF, -1.05, 1.35, -0.8, 1.05, 1.75, 0.8);
            case runo.core.Op.DUNE -> {
                for (int i = 0; i < 5; i++) k.box(HORN, -1.8 + i * 0.62, 0, -1.3 + i * 0.12, -1.18 + i * 0.62, 0.25 + i * 0.27, 1.3 - i * 0.12);
                for (int j = -1; j <= 1; j += 2) k.box(HORN, 1.3, 0, j * 1.05 - 0.25, 1.95, 0.35, j * 1.05 + 0.25);
            }
            case runo.core.Op.CRATER -> {
                for (int i = 0; i < 4; i++) k.push().turnY(i * 90).box(EARTH, -1.7, 0, 0.75, 1.7, 0.5, 1.7).box(STONE, -1.35, 0.5, 0.75, 1.35, 1.1, 1.3).pop();
                k.lit(HEART, 0.6 + 0.4 * hold, -0.7, 0.2, -0.7, 0.7, 0.4, 0.7);
            }
            default -> k.box(GRASS, -1.5, 0, -1.5, 1.5, 0.5, 1.5).box(STONE, -1.05, 0.5, -1.05, 1.05, 1.1, 1.05).box(STONE, -0.65, 1.1, -0.65, 0.65, 1.6, 0.65).box(SNOW, -0.35, 1.6, -0.35, 0.35, 2.05, 0.35);
        }
    }

    private static float rad(float degrees) {
        return degrees * Mth.DEG_TO_RAD;
    }

    /** From the tool to the view, for a pose. */
    static Matrix4f at(float[] a) {
        return new Matrix4f().translate(a[0], a[1], a[2]).rotate(Axis.YP.rotationDegrees(a[4])).rotate(Axis.XP.rotationDegrees(a[3])).rotate(Axis.ZP.rotationDegrees(a[5]));
    }

    float hold() {
        return hold;
    }

    float amount() {
        return amount;
    }
}
