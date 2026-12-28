package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import runo.Runo;

/**
 * The grimoire in the round. It lies with its spine along z, pages up, right page towards +x, the reader at +z.
 * One pixel of its texture is 1/50 of a block.
 */
final class BookModel {
    static final ResourceLocation[] TEXTURE = {Runo.id("textures/entity/grimoire.png"), Runo.id("textures/entity/grimoire_diamond.png"), Runo.id("textures/entity/grimoire_netherite.png"), Runo.id("textures/entity/apprentice_grimoire.png")};
    /** The apprentice's, which comes before all of them and is not one of them. */
    static final int PRIMER = 3;
    private static final ResourceLocation GLOW = Runo.id("textures/entity/grimoire_glow.png"), PRIMER_GLOW = Runo.id("textures/entity/apprentice_grimoire_glow.png");
    private static final float PX = 0.02f, TW = 128, TH = 64, SPINE = 4 * PX, THICK = 0.055f, LEATHER = 0.018f;
    private static final int BENDS = 7;

    /** Zero while the book itself is drawn; while its light is, how strong it is on the covers and where the wave over the ink has got to. */
    private static float glow, wave;

    private BookModel() {}

    static RenderType type(int cover) {
        return RenderType.entityCutoutNoCull(TEXTURE[Mth.clamp(cover, 0, PRIMER)]);
    }

    /** The emblem and the ink, lit: a slow pulse on the covers and a wave of light that runs through the writing. */
    static void shine(PoseStack ps, net.minecraft.client.renderer.MultiBufferSource buffers, int cover, float open, float[] flips, float strength) {
        glow = strength;
        wave = (float) (Light.time() * 0.42 % 1.6) - 0.3f;
        draw(ps, Late.light(buffers, cover == PRIMER ? PRIMER_GLOW : GLOW), 0xF000F0, open, flips);
        glow = 0;
    }

    /** It is never quite still: the covers rise and fall like wings, and a page stirs on each side. */
    static float breathe(float open, float phase) {
        double t = Light.time() + phase;
        float much = Motion.much();
        return Mth.clamp(open * (1 - (0.05f + 0.035f * (float) Math.sin(t * 1.35)) * much) + (1 - open) * much * 0.055f * (float) Math.max(0, Math.sin(t * 1.1)), 0, 1);
    }

    /** The pages that are turning, and two more that only stir. */
    static float[] pages(float[] flips, float open, float phase) {
        double t = Light.time() + phase;
        var all = java.util.Arrays.copyOf(flips, flips.length + 2);
        float k = open * open * Motion.much();
        all[flips.length] = k * (0.05f + 0.045f * (float) (Math.sin(t * 1.7) + 0.6 * Math.sin(t * 4.1)));
        float left = k * (0.05f + 0.045f * (float) (Math.sin(t * 1.45 + 2) + 0.6 * Math.sin(t * 3.7 + 1)));
        all[flips.length + 1] = left > 0 ? 1 - left : 0;
        return all;
    }

    /**
     * @param open  0 closed, 1 lying open
     * @param flips pages in the air, each from 0 (still on the right) to 1 (settled on the left)
     */
    static void draw(PoseStack ps, VertexConsumer vc, int light, float open, float[] flips) {
        var m = ps.last().pose();
        var n = ps.last().normal();
        float a = (1 - open) * Mth.HALF_PI;
        spine(m, n, vc, light, open);
        for (int side = -1; side <= 1; side += 2) half(m, n, vc, light, a, side, open);
        for (float f : flips) if (f > 0 && f < 1) page(m, n, vc, light, a, f);
    }

    private static void spine(Matrix4f m, Matrix3f n, VertexConsumer vc, int light, float open) {
        float h = SPINE / 2, z = 13 * PX;
        quad(m, n, vc, light, 20, 0, 4, 26, -h, -LEATHER, -z, h, -LEATHER, -z, h, -LEATHER, z, -h, -LEATHER, z, 0, -1, 0);
        quad(m, n, vc, light, 20, 0, 4, 26, -h, 0, -z, h, 0, -z, h, 0, z, -h, 0, z, 0, 1, 0);
    }

    /** One cover with its block of pages. */
    private static void half(Matrix4f m, Matrix3f n, VertexConsumer vc, int light, float a, int side, float open) {
        float dx = Mth.cos(a) * side, dy = Mth.sin(a), nx = -Mth.sin(a) * side, ny = Mth.cos(a); // along the cover, and towards the pages
        float px = SPINE / 2 * side, w = 20 * PX, z = 13 * PX, l = LEATHER;
        int u = side > 0 ? 24 : 0;
        float ox = px - nx * l, oy = -ny * l; // outside of the leather
        // u grows away from the spine on the front (right) cover and towards it on the back one
        float s = side > 0 ? 0 : w, e = side > 0 ? w : 0;
        quad(m, n, vc, light, u, 0, 20, 26, ox + dx * s, oy + dy * s, -z, ox + dx * e, oy + dy * e, -z, ox + dx * e, oy + dy * e, z, ox + dx * s, oy + dy * s, z, -nx, -ny, 0);
        quad(m, n, vc, light, 1, 1, 2, 24, px + dx * s, dy * s, -z, px + dx * e, dy * e, -z, px + dx * e, dy * e, z, px + dx * s, dy * s, z, nx, ny, 0);
        quad(m, n, vc, light, u, 0, 1, 26, ox + dx * w, oy + dy * w, -z, px + dx * w, dy * w, -z, px + dx * w, dy * w, z, ox + dx * w, oy + dy * w, z, dx, dy, 0);
        for (int k = -1; k <= 1; k += 2) quad(m, n, vc, light, u, 0, 20, 1, ox, oy, z * k, ox + dx * w, oy + dy * w, z * k, px + dx * w, dy * w, z * k, px, 0, z * k, 0, 0, k);
        // the pages: a gentle hill that falls towards the outer edge
        float pw = 18 * PX, pz = 12 * PX;
        float lx = 0, ly = 0;
        for (int i = 0; i <= BENDS; i++) {
            float t = (float) i / BENDS, h = height(t, open), x = px + dx * pw * t + nx * h, y = dy * pw * t + ny * h;
            if (i > 0) {
                float t0 = (float) (i - 1) / BENDS;
                float u0 = side > 0 ? 62 + 18 * t0 : 62 - 18 * t0, u1 = side > 0 ? 62 + 18 * t : 62 - 18 * t;
                float ex = x - lx, ey = y - ly, len = Mth.sqrt(ex * ex + ey * ey);
                float qx = -ey / len * side, qy = ex / len * side;
                put(m, n, vc, light, lx, ly, -pz, u0, 0, qx, qy, 0);
                put(m, n, vc, light, x, y, -pz, u1, 0, qx, qy, 0);
                put(m, n, vc, light, x, y, pz, u1, 24, qx, qy, 0);
                put(m, n, vc, light, lx, ly, pz, u0, 24, qx, qy, 0);
                for (int k = -1; k <= 1; k += 2) { // the cut edge, top and bottom
                    float bx = px + dx * pw * t, by = dy * pw * t, bx0 = px + dx * pw * t0, by0 = dy * pw * t0;
                    put(m, n, vc, light, lx, ly, pz * k, 98, 18 * t0, 0, 0, k);
                    put(m, n, vc, light, x, y, pz * k, 98, 18 * t, 0, 0, k);
                    put(m, n, vc, light, bx, by, pz * k, 102, 18 * t, 0, 0, k);
                    put(m, n, vc, light, bx0, by0, pz * k, 102, 18 * t0, 0, 0, k);
                }
            }
            lx = x;
            ly = y;
        }
        float bx = px + dx * pw, by = dy * pw;
        put(m, n, vc, light, lx, ly, -pz, 98, 0, dx, dy, 0);
        put(m, n, vc, light, lx, ly, pz, 98, 24, dx, dy, 0);
        put(m, n, vc, light, bx, by, pz, 102, 24, dx, dy, 0);
        put(m, n, vc, light, bx, by, -pz, 102, 0, dx, dy, 0);
    }

    private static float height(float t, float open) {
        float flat = Math.min(THICK, SPINE / 2 - 0.001f);
        float hill = THICK * (0.55f + 0.75f * Mth.sin(Mth.PI * Math.min(1, 0.12f + t * 0.8f)));
        return Mth.lerp(open, flat, hill);
    }

    /** A page on its way over, bending as it goes. */
    private static void page(Matrix4f m, Matrix3f n, VertexConsumer vc, int light, float a, float f) {
        float k = f * f * (3 - 2 * f), from = a, to = Mth.PI - a, base = Mth.lerp(k, from, to), curl = Mth.sin(Mth.PI * f) * 1.5f;
        float x = Mth.lerp(k, SPINE / 4, -SPINE / 4), y = THICK * 0.7f, step = 18 * PX / BENDS, z = 12 * PX;
        for (int i = 0; i < BENDS; i++) {
            float g = base + curl * (0.35f - (float) i / BENDS), x1 = x + Mth.cos(g) * step, y1 = y + Mth.sin(g) * step;
            float up = Mth.cos(g) < 0 ? -1 : 1, nx = -Mth.sin(g) * up, ny = Mth.cos(g) * up, u0 = 80 + 18f * i / BENDS, u1 = 80 + 18f * (i + 1) / BENDS;
            put(m, n, vc, light, x, y, -z, u0, 0, nx, ny, 0);
            put(m, n, vc, light, x1, y1, -z, u1, 0, nx, ny, 0);
            put(m, n, vc, light, x1, y1, z, u1, 24, nx, ny, 0);
            put(m, n, vc, light, x, y, z, u0, 24, nx, ny, 0);
            x = x1;
            y = y1;
        }
    }

    private static void quad(Matrix4f m, Matrix3f n, VertexConsumer vc, int light, float u, float v, float w, float h, float x0, float y0, float z0, float x1, float y1, float z1, float x2, float y2, float z2, float x3, float y3, float z3, float nx, float ny, float nz) {
        put(m, n, vc, light, x0, y0, z0, u, v, nx, ny, nz);
        put(m, n, vc, light, x1, y1, z1, u + w, v, nx, ny, nz);
        put(m, n, vc, light, x2, y2, z2, u + w, v + h, nx, ny, nz);
        put(m, n, vc, light, x3, y3, z3, u, v + h, nx, ny, nz);
    }

    private static void put(Matrix4f m, Matrix3f n, VertexConsumer vc, int light, float x, float y, float z, float u, float v, float nx, float ny, float nz) {
        int c = 255;
        if (glow > 0) {
            // Ink on the pages, whose columns start at 44: brightest where the wave is.
            float k = u < 44 ? 1 : 0.12f + 1.5f * Math.max(0, 1 - 5 * Math.abs((u - 44) % 18 / 18 - wave));
            c = (int) (255 * Mth.clamp(glow * k, 0, 1));
        }
        vc.vertex(m, x, y, z).color(c, c, c, 255).uv(u / TW, v / TH).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }
}
