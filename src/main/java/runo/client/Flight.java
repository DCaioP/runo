package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.core.Job;
import runo.core.Rack;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Blocks on their way: out of the ground, over the land, into the book, down to where they are needed. */
final class Flight {
    private static final int MOST = 480, SEEN = 96;
    /** Most blocks that take off in one tick, and most that raise dust. A book with ten hourglasses did about as many when it was four times slower: the work is what goes faster, and not the noise it makes. */
    private static final int STREAM = 16, DUSTY = 16;

    private static final class Flying {
        BlockState state;
        Vec3 from, to;
        int entity, start, time;
        boolean landing, home;
        float arc, spin;
    }

    /** Where each tool is working, and how close it is to being there. */
    private static final class Hand {
        @Nullable Vec3 at, goal;
        float reach, before;
        int last;
    }

    private static final List<Flying> FLYING = new ArrayList<>();
    private static final Map<Long, Integer> SOON = new HashMap<>();
    private static final Map<Integer, Hand[]> HANDS = new HashMap<>();
    private static int cutSound, landSound;

    private Flight() {}

    static void clear() {
        FLYING.clear();
        SOON.clear();
        HANDS.clear();
    }

    /** Rolls the dice for an effect that would be drawn {@code share} of the time at the default setting. */
    static boolean wanted(float share) {
        return Minecraft.getInstance().level != null && Minecraft.getInstance().level.random.nextFloat() < share * Config.EFFECTS.get() / 100f;
    }

    static void receive(ToClient.Work w) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Finale.worked(w);
        var eye = mc.player.position();
        var home = Vec3.atCenterOf(w.home());
        int cuts = w.cutAt().length, fills = w.fillAt().length, pairs = Math.min(cuts, fills);
        var r = mc.level.random;
        float share = (float) STREAM / Math.max(STREAM, cuts + fills - pairs), dusty = (float) DUSTY / Math.max(DUSTY, cuts);
        var o = Floating.HOLDERS.get(w.entity());
        var rack = o == null ? null : new Rack(o.h.tools(), w.entity() == mc.player.getId() && ClientBook.book != null ? ClientBook.book.lock() : -1);
        for (int i = 0; i < Math.min(cuts, w.cutState().size()); i++) {
            var p = BlockPos.of(w.cutAt()[i]);
            var s = w.cutState().get(i);
            var c = Vec3.atCenterOf(p);
            if (c.distanceToSqr(eye) > SEEN * SEEN) continue;
            SOON.remove(w.cutAt()[i]);
            if (dusty >= 1 || r.nextFloat() < dusty) dust(p, s, 5);
            if (rack != null) hand(w.entity(), rack.best(s), c);
            if (share < 1 && !wanted(share)) continue;
            boolean pair = i < pairs;
            fly(s, c, pair ? Vec3.atCenterOf(BlockPos.of(w.fillAt()[i])) : home, w.entity(), pair ? Job.FLIGHT : 16 + r.nextInt(6), false, !pair);
        }
        for (int i = pairs; i < Math.min(fills, w.fillState().size()); i++) {
            var c = Vec3.atCenterOf(BlockPos.of(w.fillAt()[i]));
            if (c.distanceToSqr(eye) <= SEEN * SEEN && (share >= 1 || wanted(share))) fly(w.fillState().get(i), Floating.homeOf(w.entity(), home), c, w.entity(), Job.FLIGHT, true, false);
        }
        for (int i = 0; i < pairs && i < Math.min(8, w.fillState().size()); i++) land(w.fillState().get(i), BlockPos.of(w.fillAt()[i]));
        for (long s : w.soon()) SOON.putIfAbsent(s, (int) ClientBook.ticks);
        if (cuts > 0 && ClientBook.ticks - cutSound > 3) {
            cutSound = (int) ClientBook.ticks;
            var c = Vec3.atCenterOf(BlockPos.of(w.cutAt()[0]));
            mc.level.playLocalSound(c.x, c.y, c.z, ModRegistry.SOUND_CUT.get(), SoundSource.BLOCKS, 0.6f, 0.85f + r.nextFloat() * 0.3f, false);
            if (!w.cutState().isEmpty() && r.nextInt(3) == 0) own(w.cutState().get(0), c, true); // stone does not break as leaves do
        }
    }

    /** Dust for blocks that came straight from a cut: they are drawn as the cut block and settle as the new one. */
    private static void land(BlockState s, BlockPos p) {
        var f = new Flying();
        f.state = s;
        f.from = f.to = Vec3.atCenterOf(p);
        f.start = (int) ClientBook.ticks;
        f.time = Job.FLIGHT;
        f.landing = true;
        f.arc = -1;
        FLYING.add(f);
    }

    private static void fly(BlockState s, Vec3 from, Vec3 to, int entity, int time, boolean landing, boolean home) {
        if (FLYING.size() > MOST * Config.EFFECTS.get() / 100 || s.isAir()) return;
        var r = Minecraft.getInstance().level.random;
        var f = new Flying();
        f.state = s;
        f.from = from;
        f.to = to;
        f.entity = entity;
        f.start = (int) ClientBook.ticks;
        f.time = time;
        f.landing = landing;
        f.home = home;
        f.arc = 1.2f + (float) Math.min(6, from.distanceTo(to) * 0.22) + r.nextFloat() * 0.8f;
        f.spin = (r.nextFloat() - 0.5f) * 8;
        FLYING.add(f);
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null) {
            clear();
            return;
        }
        FLYING.removeIf(f -> {
            if (ClientBook.ticks - f.start < f.time) return false;
            if (f.landing) {
                dust(BlockPos.containing(f.to), f.state, 4);
                if (ClientBook.ticks - landSound > 3) {
                    landSound = (int) ClientBook.ticks;
                    mc.level.playLocalSound(f.to.x, f.to.y, f.to.z, ModRegistry.SOUND_LAND.get(), SoundSource.BLOCKS, 0.5f, 0.85f + mc.level.random.nextFloat() * 0.3f, false);
                    if (mc.level.random.nextInt(3) == 0) own(f.state, f.to, false);
                    Chime.settle(f.to);
                }
            }
            return true;
        });
        SOON.values().removeIf(t -> ClientBook.ticks - t > 30);
        HANDS.values().forEach(hs -> {
            for (var h : hs) {
                h.before = h.reach;
                boolean busy = ClientBook.ticks - h.last < 12;
                h.reach = Mth.clamp(h.reach + (busy ? 0.12f : -0.08f), 0, 1);
                if (h.goal != null) h.at = h.at == null ? h.goal : h.at.lerp(h.goal, 0.35);
            }
        });
    }

    /** The sound that the block itself has in the game, low. */
    private static void own(BlockState s, Vec3 at, boolean off) {
        var level = Minecraft.getInstance().level;
        if (level == null || !Config.SOUNDS.get()) return;
        var type = s.getSoundType();
        level.playLocalSound(at.x, at.y, at.z, off ? type.getBreakSound() : type.getPlaceSound(), SoundSource.BLOCKS, type.getVolume() * 0.45f * Loud.sounds(), type.getPitch() * (0.75f + level.random.nextFloat() * 0.3f), false);
    }

    private static void dust(BlockPos p, BlockState s, int n) {
        var level = Minecraft.getInstance().level;
        if (s.isAir() || s.getBlock() instanceof LiquidBlock) return;
        for (int i = 0; i < n; i++) if (wanted(0.6f)) level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, s).setPos(p), p.getX() + level.random.nextDouble(), p.getY() + level.random.nextDouble(), p.getZ() + level.random.nextDouble(), 0, 0.12, 0);
        if (wanted(0.25f)) level.addParticle(ModRegistry.SPARK.get(), p.getX() + level.random.nextDouble(), p.getY() + 0.9, p.getZ() + level.random.nextDouble(), 0, 0.03, 0);
    }

    // ---- tools at work

    /** The tool in that place goes to what it has just cut. */
    private static void hand(int entity, int i, Vec3 at) {
        if (i < 0) return;
        var hs = HANDS.computeIfAbsent(entity, k -> java.util.stream.Stream.generate(Hand::new).limit(Rack.SLOTS).toArray(Hand[]::new));
        if (ClientBook.ticks - hs[i].last < 4) return;
        hs[i].goal = at.add(0, 0.9, 0);
        hs[i].last = (int) ClientBook.ticks;
    }

    @Nullable
    static Vec3 toolAt(int entity, int i) {
        var hs = HANDS.get(entity);
        return hs == null ? null : hs[i].at;
    }

    static float reach(int entity, int i, boolean any, float partial) {
        var hs = HANDS.get(entity);
        if (hs == null || !any) return 0;
        float k = Mth.lerp(partial, hs[i].before, hs[i].reach);
        return k * k * (3 - 2 * k);
    }

    // ---- drawing

    private static Vec3 at(Flying f, float t) {
        var to = f.home ? Floating.homeOf(f.entity, f.to) : f.to;
        float k = f.home ? t * t : t * t * (3 - 2 * t);
        return f.from.lerp(to, k).add(0, Mth.sin(Mth.PI * k) * f.arc, 0);
    }

    static void draw(float partial, Vec3 cam, PoseStack ps, MultiBufferSource buffers) {
        var mc = Minecraft.getInstance();
        var renderer = mc.getBlockRenderer();
        for (var f : FLYING) {
            if (f.arc < 0 || f.state.getRenderShape() != RenderShape.MODEL) continue;
            float t = Mth.clamp((ClientBook.ticks - f.start + partial) / f.time, 0, 1);
            var at = at(f, t);
            // Into the book it shrinks, out of it it grows; between two holes it only gets a little smaller.
            float size = f.home ? 1 - t * 0.88f : f.landing ? 0.12f + 0.88f * t : 1 - 0.35f * Mth.sin(Mth.PI * t);
            size *= Mth.clamp((float) (at.distanceTo(cam) - 0.9) / 2.6f, 0, 1); // never a wall in front of the eyes
            if (size < 0.02f) continue;
            float turn = f.landing ? 1 - t : f.home ? t : Mth.sin(Mth.PI * t);
            ps.pushPose();
            ps.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            ps.mulPose(Axis.YP.rotation(turn * f.spin));
            ps.mulPose(Axis.XP.rotation(turn * f.spin * 0.6f));
            ps.scale(size * 0.98f, size * 0.98f, size * 0.98f);
            ps.translate(-0.5, -0.5, -0.5);
            renderer.renderSingleBlock(f.state, ps, buffers, LevelRenderer.getLightColor(mc.level, BlockPos.containing(at)), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
            ps.popPose();
        }
    }

    /** Cracks of light on what is about to be cut, and a trail behind what flies. */
    static void shine(float partial) {
        for (var e : SOON.entrySet()) {
            float t = Math.min(1, (ClientBook.ticks - e.getValue() + partial) / 9f);
            var p = BlockPos.of(e.getKey());
            var box = new AABB(p).inflate(0.008);
            int cell = Light.CRACK + Math.min(3, (int) (t * 4)), argb = Light.fade(Light.mix(Light.GOLD, Light.PALE, t), 0.35f + 0.65f * t);
            for (var d : Direction.values()) if (!Minecraft.getInstance().level.getBlockState(p.relative(d)).canOcclude()) Light.side(box, d, cell, argb);
        }
        for (var f : FLYING) {
            if (f.arc < 0) continue;
            float t = Mth.clamp((ClientBook.ticks - f.start + partial) / f.time, 0, 1);
            var a = at(f, t);
            var b = at(f, Math.max(0, t - 0.14f));
            if (a.distanceToSqr(b) < 0.01) continue;
            float k = Mth.sin(Mth.PI * t);
            Light.line(a, b, 0.09f, Light.fade(Light.GOLD, 0.55f * k));
            Light.billboard(a, 0.75f, 0, Light.DOT, Light.fade(Light.GOLD, 0.22f * k));
        }
    }
}
