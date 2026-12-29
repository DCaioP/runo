package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.book.Wings;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a Telurite Plume shows: the gust under somebody who rises, small wings of light at their back, the feathers that stay behind, and the slow way down
 * when it is over. Whoever flies sees none of it in front of the eyes: only what is at their feet.
 */
final class Plumes {
    /** Somebody a plume holds up, or did until now. */
    private static final class Flyer {
        int told;
        boolean up, soft;
        /** How far the wings are open. */
        float out, outBefore;
        /** Blocks in the last tick, smoothly. */
        float pace;
        int beat;
    }

    private static final class Feather {
        Vec3 at, before, go;
        float roll, turn, size, sway;
        int age, life;
    }

    static final ItemStack ITEM = new ItemStack(ModRegistry.PLUME.get());
    /** How fast somebody is set down, in blocks a tick, and how long it takes to get there. */
    private static final double SLOW = 0.2, EASE = 25;
    private static final int MOST = 160;
    private static final Map<Integer, Flyer> FLYERS = new HashMap<>();
    private static final List<Feather> FEATHERS = new ArrayList<>();
    private static int falling;
    /** It held this player up until now, and the server has not said yet how it goes on. */
    private static boolean held, dropped;

    private Plumes() {}

    static void clear() {
        FLYERS.clear();
        FEATHERS.clear();
        falling = 0;
        held = dropped = false;
    }

    static void receive(ToClient.Holder h) {
        if (h.wings() != 0 || FLYERS.containsKey(h.entity())) FLYERS.computeIfAbsent(h.entity(), k -> new Flyer()).told = h.wings();
    }

    /** Whether the plume of this player's own book could lift them now. */
    static boolean ready() {
        return ClientBook.book != null && (ClientBook.book.wings() & Wings.LENT) != 0;
    }

    /** Whether it is lifting them. What one does oneself is known here before the server says it. */
    static boolean aloft() {
        var p = Minecraft.getInstance().player;
        return ready() && p != null && p.getAbilities().flying && !p.onGround();
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            clear();
            return;
        }
        setDown(mc.player);
        FLYERS.entrySet().removeIf(e -> {
            var f = e.getValue();
            if (!(mc.level.getEntity(e.getKey()) instanceof Player p) || !p.isAlive()) return true;
            boolean mine = p == mc.player, up = mine ? aloft() : (f.told & Wings.ALOFT) != 0, soft = (f.told & Wings.SOFT) != 0 && !p.onGround();
            f.pace += ((float) p.position().distanceTo(new Vec3(p.xo, p.yo, p.zo)) - f.pace) * 0.3f;
            if (up && !f.up) rise(p);
            else if ((f.up || f.soft) && !up && !soft && p.onGround()) alight(p);
            if (up && f.pace > 0.12f && ++f.beat % (p.isSprinting() ? 4 : 7) == 0 && Flight.wanted(1)) shed(p);
            if (soft && ++f.beat % 5 == 0 && Flight.wanted(1)) spiral(p, f.beat * 0.21);
            f.up = up;
            f.soft = soft;
            f.outBefore = f.out;
            f.out = Mth.clamp(f.out + (up || soft ? 0.12f : -0.1f), 0, 1);
            return f.told == 0 && f.out <= 0;
        });
        FEATHERS.removeIf(f -> {
            f.before = f.at;
            f.go = f.go.multiply(0.9, 0.9, 0.9).add(0, -0.0028, 0);
            f.at = f.at.add(f.go).add(Math.sin(f.age * 0.16 + f.sway) * 0.012, 0, Math.cos(f.age * 0.13 + f.sway) * 0.012);
            return ++f.age >= f.life;
        });
        Chime.aloft(aloft() ? FLYERS.containsKey(mc.player.getId()) ? FLYERS.get(mc.player.getId()).pace : 0 : 0);
    }

    /** The feet are given back to the ground slowly, however high they were. Whoever is in a hurry crouches. */
    private static void setDown(LocalPlayer p) {
        boolean free = p.onGround() || p.getAbilities().flying || p.isInWater() || p.isPassenger() || p.onClimbable() || p.isFallFlying();
        // The game tells at once that the flight is over, and the book only some ticks later: nobody falls in between.
        dropped = !free && !p.getAbilities().mayfly && (dropped || held);
        held = aloft();
        if (free || !dropped && (ClientBook.book == null || (ClientBook.book.wings() & Wings.SOFT) == 0)) {
            falling = 0;
            return;
        }
        double most = 0.02 + (SLOW - 0.02) * Math.min(1, falling++ / EASE);
        var v = p.getDeltaMovement();
        if (v.y < -most && !p.isShiftKeyDown()) p.setDeltaMovement(v.x, Math.min(-most, v.y + 0.25), v.z); // whoever was falling already is caught, not stopped
    }

    // ---- what happens

    private static void rise(Player p) {
        Chime.wings(p, true);
        var r = p.level().random;
        var feet = p.position();
        for (int i = 0; i < 14; i++) if (Flight.wanted(1)) {
            double g = i * Math.PI * 2 / 14 + r.nextDouble() * 0.4, fast = 0.09 + r.nextDouble() * 0.09;
            feather(feet.add(Math.cos(g) * 0.35, 0.1, Math.sin(g) * 0.35), new Vec3(Math.cos(g) * fast, 0.05 + r.nextDouble() * 0.05, Math.sin(g) * fast), 26 + r.nextInt(16));
        }
        ring(feet.add(0, 0.05, 0));
    }

    private static void alight(Player p) {
        Chime.wings(p, false);
        var r = p.level().random;
        for (int i = 0; i < 8; i++) if (Flight.wanted(1)) {
            double g = i * Math.PI / 4 + r.nextDouble() * 0.5;
            feather(p.position().add(Math.cos(g) * 0.4, 0.15 + r.nextDouble() * 0.3, Math.sin(g) * 0.4), new Vec3(Math.cos(g) * 0.05, 0.015, Math.sin(g) * 0.05), 22 + r.nextInt(12));
        }
        ring(p.position().add(0, 0.05, 0));
    }

    /** One that comes loose, where they were a moment ago. */
    private static void shed(Player p) {
        var r = p.level().random;
        var go = p.position().subtract(p.xo, p.yo, p.zo);
        var side = Vec3.directionFromRotation(0, p.yBodyRot + 90).scale((r.nextDouble() - 0.5) * 0.9);
        double high = self(p) ? 0.2 : 0.7 + r.nextDouble() * 0.6;
        feather(p.position().subtract(go.scale(1.6)).add(side).add(0, high, 0), go.scale(0.12).add(0, 0.01, 0), 30 + r.nextInt(18));
    }

    private static void spiral(Player p, double g) {
        double high = self(p) ? -0.1 : 0.5;
        feather(p.position().add(Math.cos(g) * 0.7, high, Math.sin(g) * 0.7), new Vec3(-Math.sin(g) * 0.05, -0.05, Math.cos(g) * 0.05), 24);
    }

    private static void feather(Vec3 at, Vec3 go, int life) {
        if (FEATHERS.size() >= MOST) return;
        var r = Minecraft.getInstance().level.random;
        var f = new Feather();
        f.at = f.before = at;
        f.go = go;
        f.life = life;
        f.size = 0.1f + r.nextFloat() * 0.07f;
        f.roll = r.nextFloat() * Mth.TWO_PI;
        f.turn = (r.nextFloat() - 0.5f) * 0.12f;
        f.sway = r.nextFloat() * Mth.TWO_PI;
        FEATHERS.add(f);
    }

    /** Air that is pushed away: a ring on the ground, or where the ground would be. It is a feather without a size. */
    private static void ring(Vec3 at) {
        if (Config.EFFECTS.get() == 0) return;
        var f = new Feather();
        f.at = f.before = at;
        f.go = Vec3.ZERO;
        f.life = 12;
        FEATHERS.add(f);
    }

    private static boolean self(Player p) {
        var mc = Minecraft.getInstance();
        return p == mc.player && mc.options.getCameraType().isFirstPerson();
    }

    // ---- drawing

    static void shine(float partial) {
        for (var f : FEATHERS) {
            float t = (f.age + partial) / f.life;
            if (t >= 1) continue;
            if (f.size == 0) {
                Light.flat(f.at, 0.4f + 1.5f * Motion.ease(t), 0, Light.RING, Light.fade(Light.GOLD, 0.55f * (1 - t)));
                continue;
            }
            var at = f.before.lerp(f.at, partial);
            float k = Math.min(1, t * 6) * Math.min(1, (1 - t) * 2.5f), roll = f.roll + (f.age + partial) * f.turn + 0.5f * Mth.sin((f.age + partial) * 0.16f + f.sway);
            // Nothing in front of the eyes.
            k *= Mth.clamp((float) (Light.far(at) - 0.7) / 0.8f, 0, 1);
            Light.billboard(at, f.size, roll, Light.FEATHER, Light.fade(Light.mix(Light.PALE, Light.GOLD, t), 0.9f * k));
            Light.billboard(at, f.size * 1.3f, 0, Light.DOT, Light.fade(Light.GOLD, 0.16f * k));
        }
        var mc = Minecraft.getInstance();
        for (var e : FLYERS.entrySet()) {
            float out = Mth.lerp(partial, e.getValue().outBefore, e.getValue().out);
            if (out > 0 && mc.level.getEntity(e.getKey()) instanceof Player p && !self(p) && !p.isInvisible()) wings(p, e.getValue(), Motion.ease(out), partial);
        }
    }

    /** Five feathers on each side, folded together when they come and spread when they hold. They beat harder on the way up and stand still, high, on the way down. */
    private static void wings(Player p, Flyer f, float out, float partial) {
        float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), climb = (float) Mth.clamp((p.getY() - p.yo) * 3, -1, 1), much = 0.35f + 0.65f * Math.min(1, Motion.much());
        double t = Light.time();
        var back = Vec3.directionFromRotation(0, yaw).scale(-1);
        var side = Vec3.directionFromRotation(0, yaw + 90);
        var root = p.getPosition(partial).add(0, (p.isCrouching() ? 1.05 : 1.28) * p.getScale(), 0).add(back.scale(0.2));
        float beat = (float) Math.sin(t * (3 + 5 * Math.max(0, climb))) * (7 + 12 * Math.max(0, climb)) * much, lift = f.soft ? -16 : 0;
        for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 5; i++) {
            // From the one that points up and out to the short one that hangs.
            double g = Math.toRadians(Mth.lerp(out, 150 - i * 4, 38 + i * 19 + lift + beat * (1 - i * 0.13)));
            double length = (1.02 - i * i * 0.035) * (0.35 + 0.65 * out);
            var dir = new Vec3(0, Math.cos(g), 0).add(side.scale(s * Math.sin(g))).add(back.scale(0.32 + 0.05 * i)).normalize();
            var foot = root.add(side.scale(s * (0.1 + 0.02 * i))).add(0, 0.04 - 0.07 * i, 0);
            var tip = foot.add(dir.scale(length));
            var wide = dir.cross(back).normalize().scale(length * 0.5 * s);
            float k = out * (0.62f + 0.12f * Light.pulse(1.7, i * 0.7));
            Light.quad(Light.FEATHER, tip.subtract(wide), tip.add(wide), foot.add(wide), foot.subtract(wide), Light.fade(Light.GOLD, k), Light.fade(Light.PALE, k * 0.45f)); // faint where they meet, or the back would be all light
        }
        Light.billboard(root, 0.5f, 0, Light.DOT, Light.fade(Light.GOLD, 0.2f * out));
    }

    /** The plume itself beside the book: it sinks to one side and to the other, as feathers do, and stands up when it has somebody to hold. */
    static void waft(PoseStack ps, double t, boolean aloft) {
        float much = Motion.much(), sway = (float) Math.sin(t * (aloft ? 2.6 : 1.3)) * (aloft ? 9 : 24) * much;
        ps.translate(Math.sin(t * 1.3) * 0.05 * much, Math.abs(Math.cos(t * 1.3)) * 0.05 * much, 0);
        ps.mulPose(Axis.YP.rotationDegrees((float) Math.sin(t * 0.6) * 35 * much));
        ps.mulPose(Axis.ZP.rotationDegrees((aloft ? 0 : 28) + sway));
        ps.scale(0.78f, 1.35f, 1); // slimmer than on paper, where it has a square to fill
        ps.mulPose(Axis.ZP.rotationDegrees(-45));
    }

    /** The one in a book, seen from outside. */
    static boolean in(@Nullable ToClient.Holder h) {
        return h != null && h.tools().stream().anyMatch(s -> s.is(ITEM.getItem()));
    }
}
