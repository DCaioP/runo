package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;

/** Things that happen once: the book waking up, a building being remembered, a work ending, a debt being paid. */
final class Scenes {
    private static final class Playing {
        final ToClient.Moment m;
        final long start = ClientBook.ticks;
        final int time;

        Playing(ToClient.Moment m, int time) {
            this.m = m;
            this.time = time;
        }

        float t(float partial) {
            return Mth.clamp((ClientBook.ticks - start + partial) / time, 0, 1);
        }
    }

    private static final List<Playing> PLAYING = new ArrayList<>();

    private Scenes() {}

    static void clear() {
        PLAYING.clear();
    }

    static void receive(ToClient.Moment m) {
        var me = Minecraft.getInstance().player;
        if (me != null && m.entity() == me.getId() && m.scene() == ToClient.Scene.FINISH) {
            Motion.did(Motion.Act.DONE);
            Chime.finished();
        }
        PLAYING.add(new Playing(m, switch (m.scene()) {
            case AWAKEN -> 110;
            case COPY -> 34;
            case FINISH -> 40;
            case DEBT_SETTLED -> 200;
            case NO_RESOURCE, CLEARED -> 18;
        }));
    }

    static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            clear();
            return;
        }
        PLAYING.removeIf(p -> ClientBook.ticks - p.start > p.time);
        var r = level.random;
        for (var p : PLAYING) {
            float t = p.t(0);
            switch (p.m.scene()) {
                case AWAKEN -> {
                    var at = front(p, 0);
                    for (int i = 0; i < 3; i++) if (Flight.wanted(0.7f)) {
                        double g = r.nextDouble() * Math.PI * 2, away = 1.6 * (1 - t) + 0.4;
                        level.addParticle(ModRegistry.GLYPH.get(), at.x + Math.cos(g) * away, at.y + (r.nextDouble() - 0.5), at.z + Math.sin(g) * away, -Math.cos(g) * 0.05, 0.01, -Math.sin(g) * 0.05);
                    }
                }
                case COPY -> {
                    var to = Floating.homeOf(p.m.entity(), Vec3.atCenterOf(p.m.to()));
                    var b = box(p.m);
                    for (int i = 0; i < 6; i++) if (Flight.wanted(0.8f)) {
                        var a = new Vec3(Mth.lerp(r.nextDouble(), b.minX, b.maxX), Mth.lerp(r.nextDouble(), b.minY, b.maxY), Mth.lerp(r.nextDouble(), b.minZ, b.maxZ));
                        var v = to.subtract(a).scale(1 / 18.0);
                        level.addParticle(ModRegistry.GLYPH.get(), a.x, a.y, a.z, v.x, v.y, v.z);
                    }
                }
                case DEBT_SETTLED -> {
                    var c = Vec3.atCenterOf(p.m.from());
                    for (int i = 0; i < 8; i++) if (Flight.wanted(1)) {
                        double g = r.nextDouble() * Math.PI * 2, away = r.nextDouble() * 14;
                        level.addParticle(r.nextBoolean() ? ModRegistry.GLYPH.get() : ModRegistry.SPARK.get(), c.x + Math.cos(g) * away, c.y + 10 + r.nextDouble() * 6, c.z + Math.sin(g) * away, 0, -0.08, 0);
                    }
                }
                default -> { }
            }
        }
    }

    private static AABB box(ToClient.Moment m) {
        return new AABB(m.from()).minmax(new AABB(m.to()));
    }

    /** In front of whoever woke it up, rising. */
    private static Vec3 front(Playing p, float partial) {
        var e = Minecraft.getInstance().level.getEntity(p.m.entity());
        var base = e == null ? Vec3.atCenterOf(p.m.from()) : e.getEyePosition(partial).add(Vec3.directionFromRotation(0, e.getViewYRot(partial)).scale(1.7));
        float t = p.t(partial);
        return base.add(0, -0.9 + 0.75 * Math.min(1, t * 2.2), 0);
    }

    static void drawSolid(float partial, Vec3 cam, PoseStack ps, MultiBufferSource buffers) {
        for (var p : PLAYING) {
            if (p.m.scene() != ToClient.Scene.AWAKEN) continue;
            float t = p.t(partial), in = Math.min(1, t * 3), out = Mth.clamp((t - 0.88f) / 0.12f, 0, 1), open = Mth.clamp((t - 0.4f) / 0.18f, 0, 1);
            var at = front(p, partial);
            var e = Minecraft.getInstance().level.getEntity(p.m.entity());
            float yaw = e == null ? 0 : e.getViewYRot(partial), s = in * (1 - out) * 1.3f;
            open = open * open * (3 - 2 * open);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ps.mulPose(Axis.YP.rotationDegrees(180 - yaw + (1 - in * in) * 720));
            ps.mulPose(Axis.XP.rotationDegrees(Mth.lerp(open, 80, 48)));
            ps.scale(s, s, s);
            float[] f = new float[5];
            for (int i = 0; i < 5; i++) f[i] = Mth.clamp((t - 0.46f - i * 0.05f) / 0.2f, 0, 1);
            BookModel.draw(ps, buffers.getBuffer(BookModel.type(0)), LightTexture.FULL_BRIGHT, open, f);
            ps.popPose();
        }
    }

    static void draw(float partial) {
        for (var p : PLAYING) {
            float t = p.t(partial);
            switch (p.m.scene()) {
                case AWAKEN -> {
                    var at = front(p, partial);
                    float k = Mth.sin(Mth.PI * t), burst = Mth.clamp((t - 0.38f) / 0.2f, 0, 1);
                    Light.billboard(at, 1.3f + 0.2f * Light.pulse(3, 0), 0, Light.DOT, Light.fade(Light.GOLD, 0.75f * k));
                    if (burst > 0 && burst < 1) {
                        Light.billboard(at, 0.4f + 2.6f * burst, 0, Light.RING, Light.fade(Light.PALE, 1 - burst));
                        Light.billboard(at, 2.6f, 0, Light.DOT, Light.fade(Light.PALE, (1 - burst) * 0.8f));
                    }
                    for (int i = 0; i < 10; i++) { // rays
                        double g = i * Math.PI / 5 + Light.time() * 0.35;
                        var d = new Vec3(Math.cos(g), Math.sin(g * 1.3) * 0.5, Math.sin(g));
                        Light.line(at.add(d.scale(0.35)), at.add(d.scale(0.9 + 0.8 * k)), 0.05f, Light.fade(Light.GOLD, 0.5f * k * burst));
                    }
                }
                case COPY -> {
                    // A sheet of light reads the building from the ground to the roof.
                    var b = box(p.m).inflate(0.05);
                    double y = Mth.lerp(t * t * (3 - 2 * t), b.minY, b.maxY);
                    var sheet = new AABB(b.minX, y, b.minZ, b.maxX, y + 0.02, b.maxZ);
                    float k = Mth.sin(Mth.PI * Math.min(1, t * 1.05f));
                    Light.side(sheet, net.minecraft.core.Direction.UP, Light.SOLID, Light.fade(Light.GOLD, 0.28f * k));
                    Light.box(sheet, 0.09f, Light.fade(Light.PALE, k));
                    Light.box(b, 0.05f, Light.fade(Light.GOLD, 0.6f * (1 - t)));
                }
                case FINISH -> {
                    var b = box(p.m);
                    var c = new Vec3((b.minX + b.maxX) / 2, b.maxY + 0.3, (b.minZ + b.maxZ) / 2);
                    float r = (float) Math.max(b.getXsize(), b.getZsize()) * 0.75f + 1;
                    for (int i = 0; i < 3; i++) {
                        float q = Mth.clamp(t * 1.5f - i * 0.22f, 0, 1);
                        if (q > 0 && q < 1) Light.flat(c, r * q, q, Light.RING, Light.fade(i == 1 ? Light.PALE : Light.GOLD, (1 - q) * 0.95f));
                    }
                    Light.flat(c, r, 0, Light.DOT, Light.fade(Light.GOLD, (1 - t) * 0.45f));
                }
                case DEBT_SETTLED -> {
                    var c = Vec3.atBottomCenterOf(p.m.from());
                    float k = Math.min(1, t * 6) * (1 - Mth.clamp((t - 0.75f) / 0.25f, 0, 1));
                    Light.upright(c, 2.4f, 60, Light.CURTAIN, Light.fade(Light.GOLD, 0.8f * k));
                    Light.upright(c, 0.9f, 60, Light.CURTAIN, Light.fade(Light.PALE, k));
                    for (int i = 0; i < 5; i++) {
                        float q = (t * 5 + i * 0.2f) % 1;
                        Light.flat(c.add(0, 0.1 + i * 1.6, 0), 1 + 12 * q, i, Light.RING, Light.fade(i % 2 == 0 ? Light.GOLD : Light.PALE, (1 - q) * k));
                    }
                    for (int i = 0; i < 8; i++) {
                        double g = i * Math.PI / 4 + Light.time() * 0.5;
                        Light.billboard(c.add(Math.cos(g) * 3, 1.8 + Math.sin(Light.time() + i) * 0.4, Math.sin(g) * 3), 0.45f, 0, Light.GLYPH + 2 + i, Light.fade(Light.PALE, k));
                    }
                }
                case NO_RESOURCE -> {
                    var at = Floating.homeOf(p.m.entity(), Vec3.atCenterOf(p.m.from()).add(0, 1, 0));
                    Light.billboard(at, 0.25f + 0.6f * t, 0, Light.RING, Light.fade(Light.RED, 1 - t));
                    Light.billboard(at, 0.8f, 0, Light.DOT, Light.fade(Light.RED, (1 - t) * 0.7f));
                }
                case CLEARED -> { }
            }
        }
    }
}
