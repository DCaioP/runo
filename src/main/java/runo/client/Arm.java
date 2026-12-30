package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The player's own arm in first person, with a hand that closes: a palm, four fingers of two joints and a thumb, all cut from the skin.
 * <p>
 * The hand has its palm at the origin, facing +z, with the fingers along +y and, on the right one, the thumb towards +x. One unit is a
 * pixel of the skin. The left hand is the same one seen in a mirror.
 */
final class Arm {
    /** Size of a skin pixel, in blocks. */
    static final float PX = 0.041f;
    private static final float THICK = 2.3f;
    private static final float[] LONG = {2.25f, 2.45f, 2.35f, 1.9f}, TIP = {1.95f, 2.15f, 2, 1.6f};

    /**
     * How a hand is held, in degrees. For each finger, from the index to the little one, how far it leans towards the palm and how much it
     * bends in the middle; then how far they are spread, and for the thumb how far it stands out, how far it leans over the palm and how much it
     * comes back towards the fingers.
     */
    static final class Grip {
        static final Grip FLAT = new Grip(6, 6, 6, 6, 8, 8, 8, 8, 3, 38, 6, 0);
        /** Under the book: open, a little hollow, the tips up. */
        static final Grip OFFER = new Grip(14, 8, 12, 22, 26, 24, 28, 34, 9, 52, 26, -14);
        /** With nothing in it, ready for anything: the fingers a little bent, the thumb along the index. */
        static final Grip READY = new Grip(16, 21, 28, 35, 25, 29, 35, 40, 4, 24, 31, 15);
        static final Grip LOOSE = new Grip(32, 38, 44, 50, 34, 38, 42, 46, 2, 30, 34, 12);
        /** Around a handle. */
        static final Grip FIST = new Grip(78, 82, 84, 86, 96, 98, 98, 96, 0, 8, 82, 84);
        /** Around something thicker. */
        static final Grip HOLD = new Grip(60, 64, 68, 72, 72, 76, 78, 78, 1, 14, 78, 66);
        /** A plate: fingers behind it, thumb in front. */
        static final Grip PLATE = new Grip(1, 1, 1, 1, 3, 3, 3, 3, 6, -22, 90, 84);

        final float[] a;

        Grip(float... a) {
            this.a = a;
        }

        Grip to(Grip o, float k) {
            var r = new float[a.length];
            for (int i = 0; i < r.length; i++) r[i] = Mth.lerp(k, a[i], o.a[i]);
            return new Grip(r);
        }

        /** The same with one finger moved. */
        Grip lift(int finger, float lean, float bend) {
            var r = a.clone();
            r[finger] += lean;
            r[finger + 4] += bend;
            return new Grip(r);
        }

        /** Fingers that are never quite still: each a little after the one before. */
        Grip alive(double t, float much) {
            var r = a.clone();
            for (int i = 0; i < 4; i++) {
                r[i] += (float) Math.sin(t * 1.3 - i * 0.55) * 4 * much;
                r[i + 4] += (float) Math.sin(t * 1.3 - i * 0.55 - 0.5) * 5 * much;
            }
            r[10] += (float) Math.sin(t * 1.1 + 1) * 3 * much;
            return new Grip(r);
        }
    }

    private Matrix4f m;
    private final VertexConsumer vc;
    private final int light;
    private final boolean right, over;
    /** How deep the arm is: 4 pixels, or 3 for the slim one. */
    private final int w;
    private final Vector3f v = new Vector3f(), n = new Vector3f();

    private Arm(VertexConsumer vc, int light, boolean right, int w, boolean over) {
        this.vc = vc;
        this.light = light;
        this.right = right;
        this.w = w;
        this.over = over;
    }

    /**
     * @param hand  from the hand, in blocks, to the space the pose is in
     * @param elbow where the elbow is in that space: the forearm goes there, whatever the hand does
     */
    static void draw(PoseStack ps, MultiBufferSource buffers, int light, boolean right, Matrix4f hand, Vector3f elbow, Grip g) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || p.isInvisible()) return;
        var vc = buffers.getBuffer(RenderType.entityCutoutNoCull(p.getSkinTextureLocation()));
        int w = p.getModelName().equals("slim") ? 3 : 4;
        var h = new Matrix4f(hand).scale(PX);
        var wrist = h.transformPosition(new Vector3f(0, -1.7f, -THICK / 2));
        var along = new Vector3f(wrist).sub(elbow).normalize();
        var x = h.transformDirection(new Vector3f(1, 0, 0)).normalize();
        x.sub(new Vector3f(along).mul(x.dot(along))).normalize();
        var z = new Vector3f(x).cross(along);
        var fore = new Matrix4f(x.x, x.y, x.z, 0, along.x, along.y, along.z, 0, z.x, z.y, z.z, 0, wrist.x, wrist.y, wrist.z, 1).scale(PX);
        boolean sleeve = p.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
        for (int layer = 0; layer < (sleeve ? 2 : 1); layer++) {
            var a = new Arm(vc, light, right, w, layer == 1);
            float e = layer == 1 ? 0.25f : 0, f = layer == 1 ? 0.12f : 0;
            a.m = new Matrix4f(ps.last().pose()).mul(fore);
            a.box(-2, 2, -7.6f, 0.4f, -w / 2f, w / 2f, 20, 28, e, 1);
            a.box(-2, 2, -26, -7.6f, -w / 2f, w / 2f, 20.1f, 20.9f, e, 1); // the top row, drawn out until it leaves the view
            a.m = new Matrix4f(ps.last().pose()).mul(h);
            a.hand(g, f);
        }
    }

    private void hand(Grip g, float e) {
        float[] a = g.a;
        box(-1.95f, 1.95f, -2.1f, 1.5f, -THICK, 0, 27.6f, 30.2f, e, 1);
        box(0.5f, 2.15f, -1.7f, 0.7f, -1.5f, 0.35f, 28, 30, e, 0.98f); // the root of the thumb
        for (int i = 0; i < 4; i++) {
            float x = 1.47f - i * 0.98f, k = 1 - 0.035f * (i & 1);
            var back = new Matrix4f(m);
            m.translate(side(x), i == 3 ? 1.25f : i == 1 ? 1.5f : 1.4f, -0.85f).rotateZ(side(rad(-(1.5f - i) * a[8]))).rotateX(rad(a[i]));
            digit(x, 0.47f, 0.6f, -0.4f, LONG[i], 30, 31, e, k);
            m.translate(0, LONG[i] - 0.15f, 0).rotateX(rad(a[4 + i]));
            digit(x, 0.45f, 0.56f, -0.1f, TIP[i], 31, 32, e, k);
            m = back;
        }
        var back = new Matrix4f(m);
        m.translate(side(1.7f), -1, -0.7f).rotateX(rad(a[10])).rotateZ(side(rad(-a[9])));
        digit(1.45f, 0.56f, 0.62f, -0.2f, 2.1f, 29, 30.6f, e, 1);
        m.translate(0, 1.95f, 0).rotateX(rad(-a[11]));
        digit(1.45f, 0.52f, 0.56f, -0.1f, 1.45f, 30.6f, 32, e, 1);
        m = back;
    }

    private float side(float x) {
        return right ? x : -x;
    }

    private static float rad(float degrees) {
        return degrees * Mth.DEG_TO_RAD;
    }

    /** A finger joint around its own axis; {@code at} says which column of the skin it is cut from. */
    private void digit(float at, float half, float deep, float y0, float y1, float r0, float r1, float e, float shade) {
        cube(-half - e, half + e, y0 - e, y1 + e, -deep - e, deep + e, at - half, at + half, r0, r1, shade);
    }

    private void box(float x0, float x1, float y0, float y1, float z0, float z1, float r0, float r1, float e, float shade) {
        cube(x0 - e, x1 + e, y0 - (e > 0 ? 0.02f : 0), y1 + e, z0 - e, z1 + e, Math.max(-2, x0), Math.min(2, x1), r0, r1, shade);
    }

    /**
     * @param c0 skin columns, from -2 at the little finger to 2 at the thumb
     * @param r0 skin rows, from 20 at the shoulder to 32 at the tips
     */
    private void cube(float x0, float x1, float y0, float y1, float z0, float z1, float c0, float c1, float r0, float r1, float shade) {
        float back0, back1, palm0, palm1, in0, in1, out0, out1, top;
        if (right) {
            back0 = 42 + c0;
            back1 = 42 + c1;
            palm0 = 46 + w - c0;
            palm1 = 46 + w - c1;
            in0 = 44;
            in1 = 44 + w;
            out0 = 48 + 2 * w;
            out1 = 48 + w;
            top = over ? 16 : 0;
        } else {
            float u = over ? 16 : 0;
            back0 = u + 38 + w - c0;
            back1 = u + 38 + w - c1;
            palm0 = u + 34 + c0;
            palm1 = u + 34 + c1;
            in0 = u + 36 + w;
            in1 = u + 36;
            out0 = u + 40 + w;
            out1 = u + 40 + 2 * w;
            top = 32;
        }
        float t0 = top + r0, t1 = top + r1;
        face(x0, y0, z0, x1, y0, z0, x1, y1, z0, x0, y1, z0, back0, back1, t0, t1, 0, 0, -1, shade);
        face(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, palm0, palm1, t0, t1, 0, 0, 1, shade * 0.97f);
        face(x1, y0, z0, x1, y0, z1, x1, y1, z1, x1, y1, z0, in0, in1, t0, t1, 1, 0, 0, shade * 0.93f);
        face(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, out0, out1, t0, t1, -1, 0, 0, shade * 0.93f);
        face(x0, y1, z0, x1, y1, z0, x1, y1, z1, x0, y1, z1, back0, back1, t1 - 0.9f, t1 - 0.1f, 0, 1, 0, shade * 0.95f);
        face(x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1, back0, back1, t0 + 0.1f, t0 + 0.9f, 0, -1, 0, shade * 0.95f);
    }

    /** Corners from the first row to the last and back. */
    private void face(float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz, float u0, float u1, float t0, float t1, float nx, float ny, float nz, float shade) {
        m.transformDirection(n.set(side(nx), ny, nz)).normalize();
        float in = 0.02f, du = Math.signum(u1 - u0) * in;
        int k = (int) (255 * shade);
        put(ax, ay, az, u0 + du, t0 + in, k);
        put(bx, by, bz, u1 - du, t0 + in, k);
        put(cx, cy, cz, u1 - du, t1 - in, k);
        put(dx, dy, dz, u0 + du, t1 - in, k);
    }

    private void put(float x, float y, float z, float u, float t, int k) {
        m.transformPosition(v.set(side(x), y, z));
        vc.vertex(v.x, v.y, v.z).color(k, k, k, 255).uv(u / 64, t / 64).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n.x, n.y, n.z).endVertex();
    }
}
