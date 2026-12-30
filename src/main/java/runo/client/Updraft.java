package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import runo.Config;

import java.util.ArrayList;
import java.util.List;

/**
 * The light a plume moves around whoever has it. On the ground it is only a rune or two that go round them. In the air ribbons wind about the body, before
 * it and behind it, a step of light stays under the feet and the tips of the wings draw lines; and the leap has all of it at once. Whoever draws from up
 * there sees it step back: nothing of it is ever between the eyes and the land.
 */
final class Updraft {
    /** A step of light where somebody sprang up, or where they came down. */
    private record Step(Vec3 at, double since, boolean up, int first) {}

    /** The air that somebody fast flies through. It stands still: it is they who go by. */
    private static final class Thread {
        Vec3 from, to;
        int age;
    }

    /** The marks of the runes on the sheet, without the plumb, the stake, the plate and the link. */
    private static final int[] RUNES = {2, 3, 4, 5, 6, 7, 10, 11, 12, 13, 14, 15, 16, 17};
    private static final int THREAD = 16, SEEN = 64;
    private static final float UP = 1.15f, DOWN = 0.8f;
    private static final List<Step> STEPS = new ArrayList<>();
    private static final List<Thread> THREADS = new ArrayList<>();

    private Updraft() {}

    static void clear() {
        STEPS.clear();
        THREADS.clear();
    }

    /** As much as whoever plays asked for, and never more than all; and less where a shader pack makes light of its own out of it. */
    private static float amount() {
        return Math.min(1, Config.EFFECTS.get() / 100f) * (Light.soft() ? 1 : 0.55f);
    }

    static void step(Player p, boolean up) {
        if (Config.EFFECTS.get() > 0) STEPS.add(new Step(p.position().add(0, up ? -0.04 : 0.06, 0), Light.time(), up, p.level().random.nextInt(RUNES.length)));
    }

    static void tick() {
        double now = Light.time();
        STEPS.removeIf(s -> now - s.since > (s.up ? UP : DOWN) || now < s.since - 1);
        THREADS.removeIf(t -> ++t.age >= THREAD);
    }

    /** Lines of wind ahead of this player, never on the way of the eyes. */
    static void wind(Player p, Vec3 go) {
        double fast = go.length();
        if (fast < 0.4 || THREADS.size() > 40 || !Flight.wanted(0.7f)) return;
        var r = p.level().random;
        var way = go.scale(1 / fast);
        var side = Math.abs(way.y) > 0.9 ? new Vec3(1, 0, 0) : way.cross(new Vec3(0, 1, 0)).normalize();
        var over = side.cross(way);
        double g = r.nextDouble() * Math.PI * 2, far = 1.7 + r.nextDouble() * 2.2;
        var t = new Thread();
        t.from = p.getEyePosition().add(way.scale(7 + r.nextDouble() * 6)).add(side.scale(Math.cos(g) * far)).add(over.scale(Math.sin(g) * far));
        t.to = t.from.add(way.scale(0.7 + fast));
        THREADS.add(t);
    }

    // ---- drawing

    static void shine(float partial) {
        for (var s : STEPS) draw(s);
        for (var t : THREADS) {
            float k = (t.age + partial) / THREAD;
            if (k < 1) Light.line(t.from, t.to, 0.012f, Light.fade(Light.PALE, 0.42f * Mth.sin(k * Mth.PI) * amount() * near(t.from)));
        }
    }

    /** Nothing right before the eyes. */
    static float near(Vec3 at) {
        return Mth.clamp((float) (Light.far(at) - 0.8) / 0.7f, 0, 1);
    }

    /** Two rings that turn against each other, runes between them, and a wall of light that goes up from the rim. */
    private static void draw(Step s) {
        float t = (float) (Light.time() - s.since) / (s.up ? UP : DOWN);
        if (t < 0 || t >= 1) return;
        float grown = 1 - (1 - t) * (1 - t) * (1 - t), r = s.up ? Mth.lerp(grown, 0.45f, 1.25f) : Mth.lerp(grown, 1.35f, 0.5f), k = Math.min(1, t * 9) * (1 - t) * amount(), turn = (s.up ? 1 : -1) * grown * 2.2f;
        if (Light.soft()) Light.flat(s.at, r * 1.6f, 0, Light.DOT, Light.fade(Light.GOLD, 0.2f * k));
        Light.flat(s.at, r * 1.1f, turn, Light.RING, Light.fade(Light.GOLD, 0.7f * k));
        Light.flat(s.at, r * 0.62f, -turn, Light.RING, Light.fade(Light.PALE, 0.45f * k));
        for (int i = 0; i < 8; i++) {
            double g = i * Math.PI / 4 + turn;
            Light.flat(s.at.add(Math.cos(g) * r * 0.78, 0.01, Math.sin(g) * r * 0.78), 0.11f + 0.07f * r, (float) (g + Math.PI / 2), Light.GLYPH + RUNES[(s.first + i * 3) % RUNES.length], Light.fade(Light.PALE, k));
        }
        double high = (s.up ? 0.8 : 0.35) * Math.sin(Math.min(1, t * 1.6) * Math.PI * 0.5) * (1 - t * 0.5);
        int foot = Light.fade(Light.GOLD, 0.35f * k), top = Light.fade(Light.PALE, 0);
        for (int i = 0; i < 20; i++) {
            double a = i * Math.PI / 10, b = (i + 1) * Math.PI / 10;
            var x = s.at.add(Math.cos(a) * r, 0, Math.sin(a) * r);
            var y = s.at.add(Math.cos(b) * r, 0, Math.sin(b) * r);
            Light.quad(Light.SOLID, x.add(0, high, 0), y.add(0, high, 0), y, x, top, foot);
        }
    }

    /**
     * What goes round somebody.
     * @param bent how the body is held, for the ribbons go with it
     * @param worn how much of the plume is there, on the ground too
     * @param out how much it lifts
     * @param own whether these are the eyes that look
     * @param still whether they hang in the air, rather than go
     * @param clear how much of it steps back
     */
    static void around(Player p, Matrix4f bent, Vec3 feet, float leap, float worn, float out, float still, float clear, boolean own) {
        float all = amount() * (1 - clear * (own ? 0.85f : 0.4f));
        if (all <= 0.01f || Light.far(feet) > SEEN) return;
        double t = Light.time() + p.getId() * 1.7;
        // From within only what is under the eyes is wound.
        float high = own ? 0.8f : 1.65f, round = own ? 0.85f : 0.62f, k = out * all * (own ? 0.22f : 0.38f) * (0.4f + 0.6f * still);
        for (int i = 0; i < 2; i++) ribbon(bent, feet, t * 1.7 + i * Math.PI, 0.02f, high, round, round * 0.72f, 1.15f, 0.05f, i == 0 ? Light.GOLD : Light.PALE, k);
        if (leap < 0.95f) {
            float up = Motion.ease(leap / 0.75f), fades = Math.min(1, leap * 9) * (1 - leap / 0.95f);
            for (int i = 0; i < 2; i++)
                ribbon(bent, feet, leap * 9 + i * Math.PI, up * 2.6f - 1.5f, up * 2.6f, (own ? 0.95f : 0.6f) + 0.45f * leap, (own ? 1.2f : 0.85f) + 0.5f * leap, 0.9f, 0.06f, i == 1 ? Light.PALE : Light.GOLD, fades * amount() * (own ? 0.4f : 0.7f));
        }
        // The runes: fewer and fainter while one only stands there with it.
        float there = Math.max(worn * 0.4f, out * 0.75f) * all * (own ? 0.5f : 1);
        int n = 3;
        for (int i = 0; i < n; i++) {
            float mine = i % 2 == 0 ? there : there * out;
            double turn = t / 6 + i * 0.29, part = turn - Math.floor(turn), g = t * (0.55 + 0.5 * out) + i * Math.PI * 2 / n;
            float seen = mine * (float) (Math.min(1, part * 7) * Math.min(1, (1 - part) * 7));
            if (seen <= 0.01f) continue;
            double away = own ? 0.95 : 0.74 + 0.06 * Math.sin(t * 0.9 + i);
            var at = Poise.at(bent, feet, new Vec3(Math.cos(g) * away, (own ? 0.15 + 0.12 * i : 0.3 + 0.4 * i) + 0.08 * Math.sin(t * 1.3 + i * 2), Math.sin(g) * away));
            if (Light.soft()) Light.billboard(at, 0.17f, 0, Light.DOT, Light.fade(Light.GOLD, 0.28f * seen));
            Light.billboard(at, 0.075f, 0, Light.GLYPH + RUNES[Math.floorMod((int) Math.floor(turn) + i * 5 + p.getId(), RUNES.length)], Light.fade(Light.PALE, 0.95f * seen));
        }
        // What they stand on up there.
        float stand = out * all * (0.25f + 0.75f * still) * (own ? 0.45f : 0.6f) * Mth.clamp(leap * 2 - 0.6f, 0, 1);
        if (stand > 0.01f) {
            var at = Poise.at(bent, feet, new Vec3(0, -0.12, 0));
            float r = 0.5f + 0.03f * Light.pulse(1.9, 0);
            if (Light.soft()) Light.flat(at, r * 1.5f, 0, Light.DOT, Light.fade(Light.GOLD, 0.22f * stand));
            Light.flat(at, r, (float) (t * 0.5), Light.RING, Light.fade(Light.GOLD, 0.8f * stand));
            for (int i = 0; i < 6; i++) {
                double g = i * Math.PI / 3 - t * 0.5;
                Light.flat(at.add(Math.cos(g) * r * 0.62, 0, Math.sin(g) * r * 0.62), 0.085f, (float) (g + Math.PI / 2), Light.GLYPH + RUNES[(i * 2 + p.getId()) % RUNES.length], Light.fade(Light.PALE, 0.75f * stand));
            }
        }
    }

    /** A band of light that winds about somebody from one height to another, and thins out at both ends. */
    private static void ribbon(Matrix4f bent, Vec3 feet, double turn, float low, float high, float round, float above, float turns, float width, int rgb, float k) {
        if (k <= 0.01f) return;
        int n = 26;
        Vec3 a = null, wideA = null;
        int colA = 0;
        for (int i = 0; i <= n; i++) {
            float s = (float) i / n, r = Mth.lerp(s, round, above), thin = Mth.sin(s * Mth.PI);
            double g = turn + s * turns * Math.PI * 2;
            var on = new Vec3(Math.cos(g) * r, Mth.lerp(s, low, high), Math.sin(g) * r);
            var b = Poise.at(bent, feet, on);
            var wideB = new Vec3(0, width * (0.3f + 0.7f * thin), 0);
            int colB = Light.fade(rgb, k * thin);
            if (a != null) Light.quad(Light.BEAM, a.add(wideA), b.add(wideB), b.subtract(wideB), a.subtract(wideA), colA, colB, colB, colA);
            a = b;
            wideA = wideB;
            colA = colB;
        }
    }

    /** What the tip of a wing leaves in the air, from where it is now back to where it was: thinner and fainter all the way, and gone before it ends. */
    static void wake(Vec3 now, List<Plumes.Trace> was, float k) {
        int n = was.size();
        var a = now;
        for (int j = 0; j < n; j++) {
            var b = was.get(n - 1 - j);
            for (int half = 0; half < 2; half++) {
                Vec3 x = a.lerp(b.at(), half * 0.5), y = a.lerp(b.at(), half * 0.5 + 0.5);
                float left = 1 - (j + half * 0.5f) / n;
                Light.line(x, y, 0.008f + 0.04f * left, Light.fade(Light.mix(Light.GOLD, Light.PALE, left), 0.8f * k * b.k() * left * left * amount() * Mth.clamp((float) (Light.far(y) - 0.8) / 2.6f, 0, 1)));
            }
            a = b.at();
        }
    }

    /** Whether these are the eyes of the one it is about. */
    static boolean own(Player p) {
        var mc = Minecraft.getInstance();
        return p == mc.player && mc.options.getCameraType().isFirstPerson();
    }
}
