package runo.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.jetbrains.annotations.Nullable;
import runo.book.Wings;
import runo.net.ToClient;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What a Telurite Plume shows: the leap somebody rises with, wings of light at their back, folded for as long as they stand, the feathers that stay
 * behind, and the slow way down when it is over. What goes round them is {@link Updraft}, and how the body is held {@link Poise}. Whoever flies sees
 * none of it in front of the eyes: only what is at their feet and what goes by.
 */
final class Plumes {
    /** Somebody a plume holds up, or did until now. */
    static final class Flyer {
        int told;
        boolean up, soft;
        /** How far the wings are open, and how much of the plume there is while the feet are on the ground. */
        private float out, outBefore, worn, wornBefore;
        /** Blocks in the last tick, smoothly; and which way. */
        private float pace;
        private Vec3 drift = Vec3.ZERO, driftBefore = Vec3.ZERO;
        /** How much of the light steps back for what they are drawing. */
        private float busy, busyBefore;
        private int beat, high;
        /** When they last sprang up and came down. */
        private double leapt = -99, landed = -99;
        /** Where the tips of the wings were, the oldest first. */
        private final List<Trace> left = new ArrayList<>(), right = new ArrayList<>();

        /** Seconds since the leap. */
        float leap() {
            return since(leapt);
        }

        float land() {
            return since(landed);
        }

        float open(float partial) {
            return Motion.ease(Mth.lerp(partial, outBefore, out));
        }

        Vec3 drift(float partial) {
            return driftBefore.lerp(drift, partial);
        }

        /** 1 for whoever hangs in the air, 0 for whoever is on the way. */
        float still(float partial) {
            return 1 - Mth.clamp((float) drift(partial).length() * 3.5f, 0, 1);
        }

        private static float since(double when) {
            double s = Light.time() - when;
            return s < 0 || s > 99 ? 99 : (float) s;
        }
    }

    /** A place in the air, and how fast it was gone through. */
    record Trace(Vec3 at, float k) {}

    private static final class Feather {
        Vec3 at, before, go;
        float roll, turn, size, sway;
        int age, life;
        /** Only a grain of light. */
        boolean grain;
    }

    static final ItemStack ITEM = new ItemStack(ModRegistry.PLUME.get());
    /** How fast somebody is set down, in blocks a tick, and how long it takes to get there. */
    private static final double SLOW = 0.2, EASE = 25;
    private static final int AMBER = 0xB8651B;
    private static final int MOST = 200;
    /** How many ticks the line behind a wing is long, how long after the ground a flight still begins with a leap, and how hard that is. */
    static final int WAKE = 14;
    private static final int GROUND = 14;
    private static final double SPRING = 0.42;
    private static final Map<Integer, Flyer> FLYERS = new HashMap<>();
    private static final List<Feather> FEATHERS = new ArrayList<>();
    private static int falling;
    /** It held this player up until now, and the server has not said yet how it goes on. */
    private static boolean held, dropped;
    /** Ticks until the knees that were bent push. */
    private static int spring;

    private Plumes() {}

    static void clear() {
        FLYERS.clear();
        FEATHERS.clear();
        Updraft.clear();
        falling = spring = 0;
        held = dropped = false;
    }

    static void receive(ToClient.Holder h) {
        if (h.wings() != 0 || FLYERS.containsKey(h.entity())) FLYERS.computeIfAbsent(h.entity(), k -> {
            var f = new Flyer();
            f.up = (h.wings() & Wings.ALOFT) != 0; // whoever comes into sight in the air did not leap just now
            return f;
        }).told = h.wings();
    }

    @Nullable
    static Flyer of(Player p) {
        return FLYERS.get(p.getId());
    }

    /** Whoever goes this fast leaves a spark of the book behind at once, right before the camera that follows them. */
    static boolean fast(net.minecraft.world.entity.Entity e) {
        var f = FLYERS.get(e.getId());
        return f != null && f.pace > 0.22f;
    }

    /** Whether the body is held by the plume, or comes from it. */
    static boolean holds(Player p) {
        var f = of(p);
        return f != null && (f.outBefore > 0 || f.out > 0);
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
            var go = p.position().subtract(p.xo, p.yo, p.zo);
            f.pace += ((float) go.length() - f.pace) * 0.3f;
            f.driftBefore = f.drift;
            f.drift = f.drift.lerp(go, 0.22);
            f.beat++;
            if (up && !f.up) rise(p, f);
            else if ((f.up || f.soft) && !up && !soft && p.onGround()) alight(p, f);
            if (up && f.pace > 0.12f && f.beat % (p.isSprinting() ? 4 : 7) == 0 && Flight.wanted(1)) shed(p);
            if (soft && f.beat % 5 == 0 && Flight.wanted(1)) spiral(p, f.beat * 0.21);
            f.high = p.onGround() ? 0 : f.high + 1;
            f.up = up;
            f.soft = soft;
            f.outBefore = f.out;
            f.out = Mth.clamp(f.out + (up || soft ? 0.16f : -0.1f), 0, 1);
            boolean worn = mine ? ready() : (f.told & Wings.LENT) != 0;
            f.wornBefore = f.worn;
            f.worn = Mth.clamp(f.worn + (worn ? 0.06f : -0.08f), 0, 1);
            f.busyBefore = f.busy;
            f.busy = Mth.clamp(f.busy + (mine && Gesture.busy() ? 0.2f : -0.1f), 0, 1);
            if (f.worn > 0.5f) grain(p, f);
            trail(p, f);
            if (mine && up && f.busy == 0) Updraft.wind(p, go);
            return f.told == 0 && f.out <= 0 && f.worn <= 0;
        });
        push(mc.player);
        Updraft.tick();
        FEATHERS.removeIf(f -> {
            f.before = f.at;
            f.go = f.grain ? f.go.scale(0.97) : f.go.multiply(0.9, 0.9, 0.9).add(0, -0.0028, 0);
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

    /** The knees are bent already: now they push. The rest of the way up is the game's own, which soon stops it. */
    private static void push(LocalPlayer p) {
        if (spring == 0 || --spring > 0 || !p.getAbilities().flying || p.isShiftKeyDown()) return;
        var v = p.getDeltaMovement();
        p.setDeltaMovement(v.x, Math.max(v.y, 0) + SPRING, v.z);
    }

    // ---- what happens

    private static void rise(Player p, Flyer f) {
        Chime.wings(p, true);
        f.leapt = Light.time();
        if (p == Minecraft.getInstance().player && f.high <= GROUND) spring = 2;
        Updraft.step(p, true);
        var r = p.level().random;
        var feet = p.position();
        for (int i = 0; i < 9; i++) if (Flight.wanted(1)) {
            double g = i * Math.PI * 2 / 9 + r.nextDouble() * 0.4, fast = 0.09 + r.nextDouble() * 0.09;
            feather(feet.add(Math.cos(g) * 0.35, 0.1, Math.sin(g) * 0.35), new Vec3(Math.cos(g) * fast, 0.05 + r.nextDouble() * 0.05, Math.sin(g) * fast), 26 + r.nextInt(16));
            grain(feet.add(Math.cos(g) * 0.7, r.nextDouble() * 0.3, Math.sin(g) * 0.7), new Vec3(-Math.sin(g) * 0.05, 0.07 + r.nextDouble() * 0.1, Math.cos(g) * 0.05), 14 + r.nextInt(12));
        }
    }

    private static void alight(Player p, Flyer f) {
        Chime.wings(p, false);
        f.landed = Light.time();
        Updraft.step(p, false);
        var r = p.level().random;
        for (int i = 0; i < 8; i++) if (Flight.wanted(1)) {
            double g = i * Math.PI / 4 + r.nextDouble() * 0.5;
            feather(p.position().add(Math.cos(g) * 0.4, 0.15 + r.nextDouble() * 0.3, Math.sin(g) * 0.4), new Vec3(Math.cos(g) * 0.05, 0.015, Math.sin(g) * 0.05), 22 + r.nextInt(12));
        }
    }

    /** Grains of light: they come up around whoever stands on the ground, and trickle from the feet of whoever hangs in the air. */
    private static void grain(Player p, Flyer f) {
        boolean air = f.out > 0.5f;
        if (f.beat % (air ? 6 : 10) != 0 || !Flight.wanted(air ? 0.8f : 1)) return;
        var r = p.level().random;
        double g = r.nextDouble() * Math.PI * 2, away = air ? r.nextDouble() * 0.4 : 0.4 + r.nextDouble() * 0.35;
        grain(p.position().add(Math.cos(g) * away, air ? -0.1 : 0.05, Math.sin(g) * away), new Vec3(-Math.sin(g) * 0.012, air ? -0.035 : 0.028, Math.cos(g) * 0.012), 24 + r.nextInt(14));
    }

    /** The lines behind the wings grow while they go fast, and are eaten from the end when they do not. */
    private static void trail(Player p, Flyer f) {
        float k = f.up ? Mth.clamp((f.pace - 0.22f) * 2.6f, 0, 1) : 0;
        for (int s = -1; s <= 1; s += 2) {
            var all = s < 0 ? f.left : f.right;
            if (k > 0) all.add(new Trace(tip(p, f, s, 1), k));
            for (int over = k == 0 ? 2 : all.size() - WAKE; over > 0 && !all.isEmpty(); over--) all.remove(0);
        }
    }

    /** One that comes loose, where they were a moment ago. */
    private static void shed(Player p) {
        var r = p.level().random;
        var go = p.position().subtract(p.xo, p.yo, p.zo);
        var side = Vec3.directionFromRotation(0, p.yBodyRot + 90).scale((r.nextDouble() - 0.5) * 0.9);
        double high = Updraft.own(p) ? 0.2 : 0.7 + r.nextDouble() * 0.6;
        feather(p.position().subtract(go.scale(1.6)).add(side).add(0, high, 0), go.scale(0.12).add(0, 0.01, 0), 30 + r.nextInt(18));
    }

    private static void spiral(Player p, double g) {
        double high = Updraft.own(p) ? -0.1 : 0.5;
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

    private static void grain(Vec3 at, Vec3 go, int life) {
        int had = FEATHERS.size();
        feather(at, go, life);
        if (FEATHERS.size() == had) return;
        var f = FEATHERS.get(had);
        f.grain = true;
        f.size *= 0.22f;
    }

    // ---- drawing

    static void shine(float partial) {
        for (var f : FEATHERS) {
            float t = (f.age + partial) / f.life;
            if (t >= 1) continue;
            var at = f.before.lerp(f.at, partial);
            float k = Math.min(1, t * 6) * Math.min(1, (1 - t) * 2.5f), roll = f.roll + (f.age + partial) * f.turn + 0.5f * Mth.sin((f.age + partial) * 0.16f + f.sway);
            // Nothing in front of the eyes.
            k *= Mth.clamp((float) (Light.far(at) - 0.7) / 0.8f, 0, 1);
            if (f.grain) {
                Light.billboard(at, f.size, 0, Light.DOT, Light.fade(Light.PALE, k));
                if (Light.soft()) Light.billboard(at, f.size * 3.5f, 0, Light.DOT, Light.fade(Light.GOLD, 0.4f * k));
                continue;
            }
            Light.billboard(at, f.size, roll, Light.FEATHER, Light.fade(Light.mix(Light.PALE, Light.GOLD, t), 0.9f * k));
            if (Light.soft()) Light.billboard(at, f.size * 1.3f, 0, Light.DOT, Light.fade(Light.GOLD, 0.16f * k));
        }
        var mc = Minecraft.getInstance();
        for (var e : FLYERS.entrySet()) {
            var f = e.getValue();
            float out = f.open(partial), worn = Motion.ease(Mth.lerp(partial, f.wornBefore, f.worn));
            if (out <= 0 && worn <= 0 || !(mc.level.getEntity(e.getKey()) instanceof Player p) || p.isInvisible()) continue;
            boolean own = Updraft.own(p);
            var bent = bent(p, f, partial);
            var feet = p.getPosition(partial);
            Updraft.around(p, bent, feet, f.leap(), worn, out, f.still(partial), Mth.lerp(partial, f.busyBefore, f.busy), own);
            for (int s = -1; s <= 1; s += 2) Updraft.wake(tip(p, f, s, partial), s < 0 ? f.left : f.right, own ? 0.7f : 1);
            if (!own) wings(p, f, bent, feet, out, worn, partial);
        }
        Updraft.shine(partial);
    }

    private static Matrix4f bent(Player p, Flyer f, float partial) {
        var ps = new PoseStack();
        Poise.bend(f, p.getId(), ps, partial);
        return ps.last().pose();
    }

    /** One feather of a wing, from the feet of who has it: where it is held, where it ends, and half of how wide it is there. */
    private record Vane(Vec3 foot, Vec3 tip, Vec3 wide) {}

    /**
     * Five on each side, folded together while they stand and spread when they hold. They are thrown up and beaten down in the leap, beat harder on the
     * way up, lie back when it goes fast, and stand still, high, on the way down.
     */
    private static Vane vane(Player p, Flyer f, int s, int i, float out, float partial) {
        float yaw = Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot), climb = (float) Mth.clamp(f.drift(partial).y * 3, -1, 1), much = 0.35f + 0.65f * Math.min(1, Motion.much());
        double t = Light.time();
        var back = Vec3.directionFromRotation(0, yaw).scale(-1);
        var side = Vec3.directionFromRotation(0, yaw + 90);
        float fast = 1 - f.still(partial);
        float beat = (float) Math.sin(t * (3 + 5 * Math.max(0, climb))) * (7 + 12 * Math.max(0, climb)) * much, lift = f.soft ? -16 : 0;
        float thrown = Motion.beat(f.leap(), 0, 0, 0.1f, -34, 0.27f, 44, 0.5f, -10, 0.75f, 0);
        // From the one that points up and out to the short one that hangs.
        double g = Math.toRadians(Mth.lerp(out, 150 - i * 4 + 2 * (float) Math.sin(t * 1.4), 38 + i * 19 + lift + (beat + thrown) * (1 - i * 0.13)));
        double length = (1.18 - i * i * 0.04) * (0.42 + 0.58 * out);
        var dir = new Vec3(0, Math.cos(g), 0).add(side.scale(s * Math.sin(g))).add(back.scale(0.32 + 0.05 * i + 0.45 * fast * out)).normalize();
        var foot = new Vec3(0, (p.isCrouching() ? 1.05 : 1.28) + 0.04 - 0.07 * i, 0).add(back.scale(0.2)).add(side.scale(s * (0.1 + 0.02 * i)));
        return new Vane(foot, foot.add(dir.scale(length)), dir.cross(back).normalize().scale(length * 0.5 * s));
    }

    /** Where the longest feather of a wing ends. */
    private static Vec3 tip(Player p, Flyer f, int s, float partial) {
        return Poise.at(bent(p, f, partial), p.getPosition(partial), vane(p, f, s, 1, f.open(partial), partial).tip);
    }

    private static void wings(Player p, Flyer f, Matrix4f bent, Vec3 feet, float out, float worn, float partial) {
        float there = Math.max(out, worn * 0.55f), flash = Motion.beat(f.leap(), 0, 0, 0.12f, 1, 0.8f, 0);
        // First a darker one under each, or they would be lost before a bright sky.
        for (int pass = 0; pass < 2; pass++) for (int s = -1; s <= 1; s += 2) for (int i = 0; i < 5; i++) {
            var v = vane(p, f, s, i, out, partial);
            float k = there * (0.55f + 0.1f * Light.pulse(1.7, i * 0.7) + 0.2f * flash), wide = pass == 0 ? 1.22f : 1;
            Vec3 a = Poise.at(bent, feet, v.tip.subtract(v.wide.scale(wide))), b = Poise.at(bent, feet, v.tip.add(v.wide.scale(wide)));
            Vec3 c = Poise.at(bent, feet, v.foot.add(v.wide.scale(wide))), d = Poise.at(bent, feet, v.foot.subtract(v.wide.scale(wide)));
            if (pass == 0) Light.quad(Light.FEATHER, a, b, c, d, Light.fade(AMBER, k * 0.8f), Light.fade(AMBER, k * 0.35f));
            else Light.quad(Light.FEATHER, a, b, c, d, Light.fade(Light.mix(Light.GOLD, Light.PALE, 0.7f * flash), k), Light.fade(Light.PALE, k * 0.5f)); // faint where they meet, or the back would be one patch
        }
        var root = Poise.at(bent, feet, new Vec3(0, 1.28, 0).add(Vec3.directionFromRotation(0, Mth.rotLerp(partial, p.yBodyRotO, p.yBodyRot)).scale(-0.2)));
        if (Light.soft()) Light.billboard(root, 0.45f + 0.3f * flash, 0, Light.DOT, Light.fade(Light.GOLD, (0.16f + 0.2f * flash) * there));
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
