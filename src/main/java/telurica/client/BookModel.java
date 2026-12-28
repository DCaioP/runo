package telurica.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import telurica.Telurica;

/**
 * The grimoire in the round. It lies with its spine along z, pages up, right page towards +x, the reader at +z.
 * One pixel of its texture is 1/50 of a block.
 */
final class BookModel {
    static final ResourceLocation[] TEXTURE = {Telurica.id("textures/entity/grimoire.png"), Telurica.id("textures/entity/grimoire_diamond.png"), Telurica.id("textures/entity/grimoire_netherite.png")};
    private static final float PX = 0.02f, TW = 128, TH = 64, SPINE = 4 * PX, THICK = 0.055f, LEATHER = 0.018f;
    private static final int BENDS = 7;

    private BookModel() {}

    static RenderType type(int cover) {
        return RenderType.entityCutoutNoCull(TEXTURE[Mth.clamp(cover, 0, 2)]);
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
            float nx = -Mth.sin(g), ny = Mth.cos(g), u0 = 80 + 18f * i / BENDS, u1 = 80 + 18f * (i + 1) / BENDS;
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
        vc.vertex(m, x, y, z).color(255, 255, 255, 255).uv(u / TW, v / TH).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light).normal(n, nx, ny, nz).endVertex();
    }

    /** A rune lit on a page, or over it: {@code lift} blocks above the paper. */
    static void rune(PoseStack ps, VertexConsumer vc, int cell, int argb, float size, float lift, float turn) {
        ps.pushPose();
        ps.translate(SPINE / 2 + 9 * PX, 0.075f + lift, 0);
        ps.mulPose(com.mojang.math.Axis.YP.rotation(turn));
        var m = ps.last().pose();
        var n = ps.last().normal();
        float u0 = Light.u(cell) + 0.002f, v0 = Light.v(cell) + 0.002f, u1 = u0 + 0.121f, v1 = v0 + 0.121f;
        int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255, a = argb >>> 24;
        float[][] c = {{-size, -size, u0, v0}, {size, -size, u1, v0}, {size, size, u1, v1}, {-size, size, u0, v1}};
        for (var q : c) vc.vertex(m, q[0], 0, q[1]).color(r, g, b, a).uv(q[2], q[3]).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0).normal(n, 0, 1, 0).endVertex();
        ps.popPose();
    }
}
