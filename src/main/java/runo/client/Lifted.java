package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import runo.core.BlockMap;
import runo.core.Job;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;

/** A whole building in the air, on its way to another place. */
final class Lifted {
    private record Side(int x, int y, int z, BakedQuad quad, int rgb) {}

    private static final class House {
        final BlockMap blocks = new BlockMap();
        final List<Side> sides = new ArrayList<>();
        ToClient.Lift how;
        long start = -1;
        /** Middle of the base, before and after. */
        Vec3 from = Vec3.ZERO, to = Vec3.ZERO;
        double w, h, d;
        boolean landed;
    }

    /** How much of the time it takes to rise and to come down; the rest is the trip. */
    private static final float UP = 20f / Job.LIFT, DOWN = 16f / Job.LIFT;
    private static final List<House> HOUSES = new ArrayList<>();
    @Nullable private static House coming;

    private Lifted() {}

    static void clear() {
        HOUSES.clear();
        coming = null;
    }

    static void receive(ToClient.Lift l) {
        if (l.first()) coming = new House();
        if (coming == null) return;
        coming.blocks.cells.putAll(l.part().cells);
        coming.how = l;
        if (!l.last()) return;
        var o = coming;
        coming = null;
        prepare(o);
        HOUSES.add(o);
        var level = Minecraft.getInstance().level;
        if (level != null) level.playLocalSound(o.from.x, o.from.y, o.from.z, ModRegistry.SOUND_LIFT.get(), SoundSource.BLOCKS, 3, 1, false);
    }

    private static void prepare(House o) {
        var mc = Minecraft.getInstance();
        var b = o.blocks.bounds();
        if (b == null || mc.level == null) return;
        o.from = new Vec3((b.minX() + b.maxX() + 1) / 2.0, b.minY(), (b.minZ() + b.maxZ() + 1) / 2.0);
        o.w = b.getXSpan();
        o.h = b.getYSpan();
        o.d = b.getZSpan();
        // One block is known in both places; its offset from the middle, turned, says where the middle goes.
        var src = Vec3.atCenterOf(o.how.src()).subtract(o.from);
        o.to = Vec3.atCenterOf(o.how.dst()).subtract(turned(src, o.how, 1));
        var r = RandomSource.create();
        for (var e : o.blocks.cells.long2ObjectEntrySet()) {
            var s = e.getValue();
            var p = BlockPos.of(e.getLongKey());
            Finale.moved(BlockPos.containing(turned(Vec3.atCenterOf(p).subtract(o.from), o.how, 1).add(o.to)));
            if (s.getRenderShape() != RenderShape.MODEL) continue;
            var model = mc.getBlockRenderer().getBlockModel(s);
            for (int i = 0; i < 7; i++) {
                var d = i == 6 ? null : Direction.values()[i];
                if (d != null && o.blocks.get(p.relative(d).asLong()) != null && o.blocks.get(p.relative(d).asLong()).canOcclude()) continue;
                r.setSeed(s.getSeed(p));
                for (var q : model.getQuads(s, d, r, ModelData.EMPTY, null)) o.sides.add(new Side(p.getX() - b.minX(), p.getY() - b.minY(), p.getZ() - b.minZ(), q, q.isTinted() ? mc.getBlockColors().getColor(s, mc.level, p, q.getTintIndex()) : 0xFFFFFF));
            }
        }
    }

    private static Vec3 turned(Vec3 v, ToClient.Lift how, double k) {
        double x = how.mirror() == Mirror.FRONT_BACK ? -v.x : v.x, z = how.mirror() == Mirror.LEFT_RIGHT ? -v.z : v.z;
        double g = how.rot().ordinal() * Math.PI / 2 * k, s = Math.sin(g), c = Math.cos(g);
        return new Vec3(x * c - z * s, v.y, x * s + z * c);
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static float up(House o, float t) {
        float all = o.how.ticks();
        return Math.min(ease(t / (UP * all)), ease((all - t) / (DOWN * all)));
    }

    private static Vec3 at(House o, float t) {
        float all = o.how.ticks(), go = ease((t / all - UP * 0.6f) / (1 - UP * 0.6f - DOWN * 0.8f));
        double high = 3 + Math.min(12, o.from.distanceTo(o.to) * 0.12);
        return o.from.lerp(o.to, go).add(0, high * up(o, t), 0);
    }

    static void tick() {
        var level = Minecraft.getInstance().level;
        if (level == null) {
            clear();
            return;
        }
        HOUSES.removeIf(o -> {
            if (o.start < 0) o.start = ClientBook.ticks;
            float t = ClientBook.ticks - o.start;
            var r = level.random;
            // Earth falls from under it while it rises.
            if (t < UP * o.how.ticks() + 14) for (int i = 0; i < 10; i++)
                if (Flight.wanted(0.8f)) {
                    var a = at(o, t);
                    level.addParticle(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState()), a.x + (r.nextDouble() - 0.5) * o.w, a.y, a.z + (r.nextDouble() - 0.5) * o.d, 0, -0.1, 0);
                }
            if (t < o.how.ticks()) return false;
            if (!o.landed) {
                o.landed = true;
                level.playLocalSound(o.to.x, o.to.y, o.to.z, ModRegistry.SOUND_LET_DOWN.get(), SoundSource.BLOCKS, 3, 1, false);
                for (int i = 0; i < 60; i++) {
                    if (!Flight.wanted(0.9f)) continue;
                    double g = r.nextDouble() * Math.PI * 2;
                    level.addParticle(net.minecraft.core.particles.ParticleTypes.CLOUD, o.to.x + Math.cos(g) * o.w * 0.55, o.to.y + 0.1, o.to.z + Math.sin(g) * o.d * 0.55, Math.cos(g) * 0.12, 0.01, Math.sin(g) * 0.12);
                }
            }
            return t > o.how.ticks() + 4; // stay until the real blocks are surely there
        });
    }

    static void draw(float partial, Vec3 cam, PoseStack ps, MultiBufferSource buffers) {
        var mc = Minecraft.getInstance();
        for (var o : HOUSES) {
            if (o.start < 0) continue;
            float t = Math.min(ClientBook.ticks - o.start + partial, o.how.ticks());
            var at = at(o, t);
            float turn = ease((t / o.how.ticks() - UP) / (1 - UP - DOWN)), sway = up(o, t) * 1.6f;
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ps.mulPose(Axis.ZP.rotationDegrees(Mth.sin(t * 0.13f) * sway));
            ps.mulPose(Axis.XP.rotationDegrees(Mth.cos(t * 0.11f) * sway));
            ps.mulPose(Axis.YP.rotation(-turn * o.how.rot().ordinal() * Mth.HALF_PI));
            if (o.how.mirror() == Mirror.FRONT_BACK) ps.scale(Mth.lerp(turn, 1, -1), 1, 1);
            else if (o.how.mirror() == Mirror.LEFT_RIGHT) ps.scale(1, 1, Mth.lerp(turn, 1, -1));
            ps.translate(-o.w / 2, 0, -o.d / 2);
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.add(0, o.h + 1, 0)));
            light = LightTexture.pack(Math.max(6, LightTexture.block(light)), LightTexture.sky(light));
            var vc = buffers.getBuffer(Sheets.cutoutBlockSheet());
            for (var s : o.sides) {
                ps.pushPose();
                ps.translate(s.x, s.y, s.z);
                vc.putBulkData(ps.last(), s.quad, (s.rgb >> 16 & 255) / 255f, (s.rgb >> 8 & 255) / 255f, (s.rgb & 255) / 255f, light, OverlayTexture.NO_OVERLAY);
                ps.popPose();
            }
            ps.popPose();
            // The light that carries it.
            float k = up(o, t);
            var foot = at.add(0, -0.15, 0);
            float r = (float) Math.max(o.w, o.d) * 0.75f;
            Light.flat(foot, r, t * 0.03f, Light.RING, Light.fade(Light.GOLD, 0.9f * k));
            Light.flat(foot, r * 1.25f, -t * 0.02f, Light.RING, Light.fade(Light.PALE, 0.5f * k));
            Light.flat(foot, r * 1.4f, 0, Light.DOT, Light.fade(Light.GOLD, 0.5f * k));
        }
    }
}
