package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.core.Op;
import runo.core.Terrain;
import runo.core.View;

/** What the open grimoire shows over the land: drafts, the selection, the brush, contour lines. */
final class WorldView {
    private static final long BUDGET = 3_000_000; // of a frame, for making drawings again

    private WorldView() {}

    /** Before the water is drawn: what is under it has to be known by then. */
    static void before() {
        if (something()) Veil.take();
    }

    /** Whether any drawing is to be seen. */
    private static boolean something() {
        if (Spyglass.shows()) return true;
        if (ClientBook.shown <= 0.01f && ClientBook.shownBefore <= 0.01f) return false;
        if (!Gesture.ghost.isEmpty() || ClientBook.page() == Page.PLATE && !ClientBook.plan.isEmpty()) return true;
        for (var d : ClientBook.pending.values()) if (d.here()) return true;
        for (var d : ClientBook.drafts) if (d.here()) return true;
        return false;
    }

    static void draw(RenderLevelStageEvent e) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        var cam = e.getCamera().getPosition();
        var pose = e.getPoseStack().last().pose();
        float shown = Mth.lerp(e.getPartialTick(), ClientBook.shownBefore, ClientBook.shown);
        Spyglass.look(e.getPartialTick());
        if (something()) Veil.begin();
        if (shown > 0.01f) {
            Gesture.look(e.getPartialTick());
            var p = ClientBook.page();
            float glow = 0.68f + 0.08f * Light.pulse(1.8, 0);
            // What was handed over is still to come: fainter than what is being drawn, and breathing slower.
            long until = System.nanoTime() + BUDGET;
            float dim = (0.44f + 0.06f * Light.pulse(0.9, 1)) * shown;
            for (var d : ClientBook.pending.values()) {
                if (!d.here()) continue;
                d.mesh.build(mc.level, d.map, new View(mc.level, null, ClientBook.before(d)), Math.max(200_000, until - System.nanoTime()));
                d.mesh.draw(pose, e.getProjectionMatrix(), cam, e.getFrustum(), null, 1, 0.94f, 0.8f, dim);
            }
            for (var d : ClientBook.drafts) {
                if (!d.here()) continue;
                d.mesh.build(mc.level, d.map, new View(mc.level, null, ClientBook.ahead()), BUDGET);
                d.mesh.draw(pose, e.getProjectionMatrix(), cam, e.getFrustum(), null, 1, 1, 1, glow * shown);
                frame(d.bounds(), shown);
            }
            if (!Gesture.ghost.isEmpty() || Gesture.op == null) {
                // Over what is drawn already: a hole that goes deeper opens the bottom of the first one.
                Gesture.ghostMesh.build(mc.level, Gesture.ghost, Gesture.op == null ? new View(mc.level, null, ClientBook.ahead()) : view(Gesture.op.a()), BUDGET * 2);
                boolean firm = Gesture.dragging();
                Gesture.ghostMesh.draw(pose, e.getProjectionMatrix(), cam, e.getFrustum(), null, 1, 1, firm ? 1 : 0.85f, (firm ? 0.85f : 0.5f) * shown);
            }
            Runnable tool = () -> {
                selection(p, shown, e.getPartialTick());
                mirror(p, shown);
                if (p != null) page(p, shown, pose, e, cam);
            };
            if (sunk(e)) Light.through(tool);
            else tool.run();
        }
        Spyglass.draw(e, shown);
        Veil.end(pose, e.getProjectionMatrix());
        // The light that comes now is hidden by what is drawn, as by the land.
        if (shown > 0.01f) {
            for (var d : ClientBook.drafts) if (d.here()) d.mesh.stand(pose, e.getProjectionMatrix(), cam, e.getFrustum());
            Gesture.ghostMesh.stand(pose, e.getProjectionMatrix(), cam, e.getFrustum());
        }
        Scenes.draw(e.getPartialTick());
        Floating.shine(e.getPartialTick(), cam);
        Flight.shine(e.getPartialTick());
        Plumes.shine(e.getPartialTick());
        Light.flush(pose);
    }

    /** The tool is at the bottom of the water, and whoever holds it is over it: its light has to be seen through that. */
    private static boolean sunk(RenderLevelStageEvent e) {
        var at = Gesture.dragging() && Gesture.start() != null ? Gesture.start() : Gesture.aim == null ? null : Gesture.aim.getBlockPos();
        return at != null && e.getCamera().getFluidInCamera() == net.minecraft.world.level.material.FogType.NONE && !Minecraft.getInstance().level.getFluidState(at.above()).isEmpty();
    }

    /** A faint outline of the area a draft takes, so it can be found from afar. */
    private static void frame(@Nullable BoundingBox b, float shown) {
        if (b == null) return;
        double y = b.maxY() + 1.02;
        var a = new Vec3(b.minX(), y, b.minZ());
        var c = new Vec3(b.maxX() + 1, y, b.maxZ() + 1);
        int col = Light.fade(Light.GOLD, 0.22f * shown);
        Light.line(a, new Vec3(c.x, y, a.z), 0.03f, col);
        Light.line(new Vec3(c.x, y, a.z), c, 0.03f, col);
        Light.line(c, new Vec3(a.x, y, c.z), 0.03f, col);
        Light.line(new Vec3(a.x, y, c.z), a, 0.03f, col);
    }

    private static View view(BlockPos at) {
        return ClientBook.view(at);
    }

    // ---- selection: four stakes of light and the thread between them

    private static void selection(@Nullable Page p, float shown, float partial) {
        var b = Gesture.box != null ? Gesture.box : ClientBook.selection();
        if (b == null) return;
        boolean live = p == Page.STAKE || p == Page.PLATE;
        float a = (live ? 1 : 0.45f) * shown;
        var box = new AABB(b.minX(), b.minY(), b.minZ(), b.maxX() + 1, b.maxY() + 1, b.maxZ() + 1);
        Light.box(box.inflate(0.012), live ? 0.045f : 0.03f, Light.fade(Light.GOLD, 0.75f * a));
        double t = Light.time();
        double[] x = {box.minX, box.maxX, box.maxX, box.minX}, z = {box.minZ, box.minZ, box.maxZ, box.maxZ};
        for (int i = 0; i < 4; i++) {
            var foot = new Vec3(x[i], box.minY, z[i]);
            double high = box.getYsize() + 0.9;
            Light.upright(foot, 0.09f, (float) high, Light.SOLID, Light.fade(Light.GOLD, 0.35f * a));
            Light.upright(foot, 0.035f, (float) high, Light.SOLID, Light.fade(Light.PALE, 0.9f * a));
            Light.billboard(foot.add(0, high + 0.12, 0), 0.24f + 0.05f * Light.pulse(2.2, i), (float) t * 0.6f, Light.GEM, Light.fade(Light.PALE, a));
            Light.billboard(foot.add(0, high + 0.12, 0), 0.5f, 0, Light.DOT, Light.fade(Light.GOLD, 0.6f * a));
            // Sparks run along the thread from stake to stake.
            int j = (i + 1) % 4;
            for (int k = 0; k < 2; k++) {
                double f = (t * 0.35 + k * 0.5) % 1;
                Light.billboard(new Vec3(Mth.lerp(f, x[i], x[j]), box.maxY + 0.02, Mth.lerp(f, z[i], z[j])), 0.16f, 0, Light.DOT, Light.fade(Light.PALE, 0.9f * a));
            }
        }
        for (var d : Direction.values()) Light.side(box.inflate(0.01), d, Light.SOLID, Light.fade(Light.GOLD, 0.045f * a));
        if (p != Page.STAKE || Gesture.dragging()) return;
        var d = Gesture.boxFace != null ? Gesture.boxFace : Gesture.facing(b, partial);
        if (d == null) return;
        var at = Gesture.touch(b, d, partial);
        Light.through(() -> face(box.inflate(0.02), d, at, Gesture.boxFace != null, shown));
    }

    /** The side that would move, in a colour of its own, ruled block by block and framed, with arrows for the way it goes. The frame says which one it is; the colour stays thin, for what is behind it to be seen. */
    private static void face(AABB b, Direction d, Vec3 at, boolean held, float shown) {
        int rgb = Light.VIOLET;
        double t = Light.time(), far = Light.far(at);
        Light.side(b, d, Light.SOLID, Light.fade(rgb, (held ? 0.2f : 0.13f + 0.04f * Light.pulse(3, 0)) * shown));
        boolean x = d.getAxis() == Direction.Axis.X, y = d.getAxis() == Direction.Axis.Y;
        int wide = (int) Math.round(x ? b.getZsize() : b.getXsize()), high = (int) Math.round(y ? b.getZsize() : b.getYsize());
        for (int i = step(wide); i < wide; i += step(wide)) Light.line(on(b, d, (double) i / wide, 0), on(b, d, (double) i / wide, 1), 0.02f, Light.fade(Light.PALE, 0.22f * shown));
        for (int i = step(high); i < high; i += step(high)) Light.line(on(b, d, 0, (double) i / high), on(b, d, 1, (double) i / high), 0.02f, Light.fade(Light.PALE, 0.22f * shown));
        // A light goes over it, from one end to the other.
        double go = t * 0.6 % 1;
        Light.line(on(b, d, go, 0), on(b, d, go, 1), 0.08f, Light.fade(Light.PALE, (float) Math.sin(go * Math.PI) * 0.45f * shown));
        Vec3[] corner = {on(b, d, 0, 0), on(b, d, 1, 0), on(b, d, 1, 1), on(b, d, 0, 1)};
        float thick = (float) Mth.clamp(far * 0.006, 0.06, 0.4);
        for (int i = 0; i < 4; i++) {
            Light.line(corner[i], corner[(i + 1) % 4], thick * 2.4f, Light.fade(Light.AMETHYST, 0.4f * shown));
            Light.line(corner[i], corner[(i + 1) % 4], thick, Light.fade(Light.PALE, shown));
            Light.billboard(corner[i], thick * 4, (float) t, Light.GEM, Light.fade(Light.PALE, shown));
        }
        var out = Vec3.atLowerCornerOf(d.getNormal());
        double size = Mth.clamp(far * 0.1, 0.7, 5), slide = size * (held ? 0.1 : 0.12 + 0.2 * Light.pulse(4, 0));
        Light.billboard(at, (float) size * 0.4f, 0, Light.DOT, Light.fade(Light.PALE, 0.9f * shown));
        Light.arrow(at.add(out.scale(slide)), out, size, size, Light.fade(held ? Light.GOLD : Light.PALE, shown));
        Light.arrow(at.subtract(out.scale(slide)), out.reverse(), size * 0.8, size * 0.8, Light.fade(held ? Light.GOLD : Light.PALE, 0.75f * shown));
    }

    /** Lines of a face: one for each block, or fewer when they would run into each other. */
    private static int step(int blocks) {
        int s = 1;
        while (blocks / s > 24) s *= 2;
        return s;
    }

    /** A point of a side of a box, from 0 to 1 each way. */
    private static Vec3 on(AABB b, Direction d, double u, double w) {
        double x = Mth.lerp(u, b.minX, b.maxX), y = Mth.lerp(w, b.minY, b.maxY), z = Mth.lerp(d.getAxis() == Direction.Axis.X ? u : w, b.minZ, b.maxZ);
        return switch (d) {
            case UP -> new Vec3(x, b.maxY, z);
            case DOWN -> new Vec3(x, b.minY, z);
            case NORTH -> new Vec3(x, y, b.minZ);
            case SOUTH -> new Vec3(x, y, b.maxZ);
            case WEST -> new Vec3(b.minX, y, z);
            case EAST -> new Vec3(b.maxX, y, z);
        };
    }

    // ---- what each page draws around the pointer

    private static void page(Page p, float shown, Matrix4f pose, RenderLevelStageEvent e, Vec3 cam) {
        if (p == Page.PLUMB && Gesture.fold == 0) contours(shown);
        if (Gesture.rub() != null) {
            rub(Gesture.rub(), Gesture.rubber(p), p, shown);
            return;
        }
        var aim = Gesture.aim;
        if (aim == null && !Gesture.dragging() && (p != Page.TRAIL || Gesture.path.isEmpty())) return;
        switch (p) {
            case PLUMB -> {
                if (Gesture.fold == 0) plumb(aim.getBlockPos(), shown);
            }
            case STAKE -> {
                if (!Gesture.dragging() && aim != null) Light.box(new AABB(aim.getBlockPos()).inflate(0.01), 0.03f, Light.fade(Light.PALE, 0.7f * shown));
            }
            case LINK -> link(aim, shown);
            case PLATE -> plate(shown, pose, e, cam);
            case SPROUT, WELL, MOUNTAIN -> pull(p, shown);
            case TIDE -> tide(shown);
            case SLOPE, RIVER -> along(p, shown);
            case COMPASS -> compass(shown);
            case TRAIL -> trail(shown);
            case PEBBLE -> {
                if (aim != null) ball(aim.getBlockPos(), aim.getDirection(), Gesture.size(p), shown);
            }
            default -> {
                if (aim != null) brush(aim.getBlockPos(), Gesture.size(p), p, shown);
            }
        }
    }

    private static int color(Page p) {
        return switch (p) {
            case WIND -> 0xD8F0FF;
            case SPROUT -> 0xB8F08C;
            case WELL -> 0xFF9A5C;
            case MOSS -> 0x9BE07A;
            case RIVER -> 0x6FC3FF;
            case MOUNTAIN -> 0xD9C7A2;
            case COMPASS -> 0x9BE0D0;
            case TRAIL -> 0xF0C27A;
            case SEED -> 0xC4EE7C;
            case RAIN -> 0x8FC8F4;
            case TIDE -> Gesture.turned() ? 0xFFB07A : 0x5CC8E8;
            case PEBBLE -> Gesture.sculpt == Op.CARVE ? 0xFF8A5C : Gesture.sculpt == Op.GROW ? 0x6FC3FF : Gesture.sculpt == Op.CHIP ? 0xFFD35C : 0xF2E6CC; // red leaves, blue comes in
            default -> Light.GOLD;
        };
    }

    /** A ring that follows the ground. */
    private static void brush(BlockPos c, int radius, Page p, float shown) {
        var s = ClientBook.selection();
        if (s != null && c.getX() >= s.minX() && c.getX() <= s.maxX() && c.getZ() >= s.minZ() && c.getZ() <= s.maxZ()) return; // the selection is the brush
        ring(c, radius + 0.5, color(p), 0.85f * shown);
        Light.flat(new Vec3(c.getX() + 0.5, c.getY() + 1.03, c.getZ() + 0.5), 0.6f, (float) Light.time() * 0.7f, Light.GLYPH + p.ordinal(), Light.fade(Light.PALE, 0.8f * shown));
    }

    /** The brush of the pebble: a dome of light over whatever face is looked at, for it works on walls and ceilings as on the ground. */
    private static void ball(BlockPos c, Direction f, int radius, float shown) {
        int rgb = color(Page.PEBBLE);
        var out = Vec3.atLowerCornerOf(f.getNormal());
        var u = f.getAxis() == Direction.Axis.X ? new Vec3(0, 0, 1) : new Vec3(1, 0, 0);
        var w = out.cross(u);
        var at = Vec3.atCenterOf(c).add(out.scale(0.53));
        double r = radius + 0.5, t = Light.time();
        int n = Mth.clamp((int) (r * 8), 16, 96) & ~1;
        double teeth = Gesture.sculpt == Op.CHIP ? 0.09 + 0.012 * r : 0;
        Vec3 last = null;
        for (int i = 0; i <= n; i++) {
            double g = i * Math.PI * 2 / n, r1 = r + (i % 2 == 0 ? teeth : -teeth);
            var p = at.add(u.scale(Math.cos(g) * r1)).add(w.scale(Math.sin(g) * r1));
            float wave = (float) Math.pow(Math.max(0, Math.cos((g - t * 0.5) * 1.5)), 6);
            if (last != null) Light.line(last, p, 0.05f, Light.fade(Light.mix(rgb, Light.PALE, wave), (0.6f + 0.4f * wave) * shown));
            last = p;
        }
        for (int k = 0; k < 2 && radius > 0; k++) { // two hoops that go round over it
            double turn = t * 0.35 + k * Math.PI / 2;
            var side = u.scale(Math.cos(turn)).add(w.scale(Math.sin(turn)));
            last = null;
            for (int i = 0; i <= n / 2; i++) {
                double g = i * Math.PI / (n / 2);
                var p = at.add(side.scale(Math.cos(g) * r)).add(out.scale(Math.sin(g) * r));
                if (last != null) Light.line(last, p, 0.03f, Light.fade(rgb, 0.38f * shown));
                last = p;
            }
        }
        double small = Math.min(0.42, 0.16 + 0.05 * r);
        Light.quad(Light.GLYPH + Page.PEBBLE.ordinal(), at.subtract(u.scale(small)).subtract(w.scale(small)), at.add(u.scale(small)).subtract(w.scale(small)), at.add(u.scale(small)).add(w.scale(small)), at.subtract(u.scale(small)).add(w.scale(small)), Light.fade(Light.PALE, 0.8f * shown));
    }

    /** The eraser: the same brush in red, on the ground or on the wall it goes along. */
    private static void rub(BlockPos c, int radius, Page p, float shown) {
        var f = Gesture.rubFace();
        if (f == Direction.UP) {
            ring(c, radius + 0.5, Light.RED, 0.95f * shown);
            Light.flat(new Vec3(c.getX() + 0.5, c.getY() + 1.03, c.getZ() + 0.5), 0.6f, (float) Light.time() * -1.4f, Light.GLYPH + p.ordinal(), Light.fade(Light.RED, 0.9f * shown));
            return;
        }
        boolean x = f.getAxis() == Direction.Axis.X;
        var box = new AABB(c).inflate(x ? 0.02 : radius + 0.02, radius + 0.02, x ? radius + 0.02 : 0.02);
        Light.box(box, 0.04f, Light.fade(Light.RED, 0.9f * shown));
        Light.side(box, f, Light.FACE, Light.fade(Light.RED, 0.35f * shown));
    }

    private static void ring(BlockPos c, double radius, int rgb, float alpha) {
        var view = view(c);
        int n = Mth.clamp((int) (radius * 6), 16, 160);
        Vec3 last = null;
        double turn = Light.time() * 0.4;
        for (int i = 0; i <= n; i++) {
            double g = i * Math.PI * 2 / n;
            double x = c.getX() + 0.5 + Math.cos(g) * radius, z = c.getZ() + 0.5 + Math.sin(g) * radius;
            int y = Terrain.surface(view, Mth.floor(x), Mth.floor(z), c.getY());
            var at = y == Terrain.NONE ? null : new Vec3(x, y + 1.05, z);
            if (at != null && last != null) {
                float wave = (float) Math.pow(Math.max(0, Math.cos((g - turn) * 1.5)), 6);
                int col = Light.fade(Light.mix(rgb, Light.PALE, wave), alpha * (0.55f + 0.45f * wave));
                if (Math.abs(at.y - last.y) > 0.6) { // a step of the ground: up the wall, then on
                    var mid = new Vec3(at.x, last.y, at.z);
                    Light.line(last, mid, 0.05f, col);
                    Light.line(mid, at, 0.05f, col);
                } else Light.line(last, at, 0.05f, col);
            }
            last = at;
        }
    }

    /** Where the crest of what is to rise will be, on the ground: a range and a dune have a front and a back. */
    private static void plan(BlockPos at, float shown) {
        var s = ClientBook.selection();
        boolean in = s != null && at.getX() >= s.minX() && at.getX() <= s.maxX() && at.getZ() >= s.minZ() && at.getZ() <= s.maxZ();
        double r = in ? Math.min(s.getXSpan(), s.getZSpan()) / 2.0 : Gesture.size(Page.MOUNTAIN) + 0.5;
        var to = Gesture.ahead(BlockPos.ZERO);
        double l = Math.max(1, Math.hypot(to.getX(), to.getZ())), ax = to.getX() / l, az = to.getZ() / l;
        int rgb = color(Page.MOUNTAIN), n = Mth.clamp((int) (r * 4), 16, 120);
        if (Gesture.heap == Op.MESA || Gesture.heap == Op.CRATER) {
            ring(at, r * (Gesture.heap == Op.MESA ? 0.66 : 0.56), rgb, 0.6f * shown);
            return;
        }
        var view = view(at);
        Vec3 last = null;
        for (int i = 0; i <= n; i++) {
            double w = (i * 2.0 / n - 1) * 0.9, u = Gesture.heap == Op.DUNE ? 0.62 * w * w * r : 0;
            double x = at.getX() + 0.5 + ax * u - az * w * r, z = at.getZ() + 0.5 + az * u + ax * w * r;
            int y = Terrain.surface(view, Mth.floor(x), Mth.floor(z), at.getY());
            var here = y == Terrain.NONE ? null : new Vec3(x, y + 1.06, z);
            float wave = (float) Math.pow(Math.max(0, Math.cos((i * 1.0 / n - Light.time() * 0.4) * Math.PI * 2)), 6);
            if (here != null && last != null) Light.line(last, here, 0.09f, Light.fade(Light.mix(rgb, Light.PALE, wave), (0.65f + 0.35f * wave) * shown));
            last = here;
        }
    }

    private static void pull(Page p, float shown) {
        boolean on = Gesture.dragging() && Gesture.start() != null;
        var aim = Gesture.aim;
        var at = on ? Gesture.start() : aim == null ? null : aim.getBlockPos();
        if (at == null) return;
        var face = on ? Gesture.face() : p == Page.MOUNTAIN ? Direction.UP : aim.getDirection();
        int rgb = color(p);
        var state = view(at).get(at);
        if (Gesture.side != null && p != Page.MOUNTAIN) Gesture.side.draw(!on ? 0 : p == Page.WELL ? -Gesture.amount() : Gesture.amount(), on, shown);
        else if (face == Direction.UP && state.is(Terrain.NATURAL) || p == Page.MOUNTAIN) brush(at, Gesture.size(p), p, shown);
        else {
            var one = new AABB(at).inflate(0.012);
            Light.box(one, 0.03f, Light.fade(rgb, 0.8f * shown));
            Light.side(one, face, Light.FACE, Light.fade(rgb, 0.6f * shown));
        }
        if (p == Page.MOUNTAIN && Gesture.heap != Op.PEAK) plan(at, shown);
        if (!on) return;
        int n = Gesture.amount();
        var from = Vec3.atCenterOf(at).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.52));
        if (p == Page.WELL) Light.through(() -> ruler(from, Vec3.atLowerCornerOf(face.getOpposite().getNormal()), n, rgb, shown)); // it goes down into what is still ground
        else ruler(from, Vec3.atLowerCornerOf(face.getNormal()), n, rgb, shown);
    }

    /** One point for each block it was pulled, and a larger one for every fifth. */
    private static void ruler(Vec3 from, Vec3 dir, int n, int rgb, float shown) {
        var to = from.add(dir.scale(n));
        Light.line(from, to, 0.09f, Light.fade(rgb, 0.9f * shown));
        for (int i = 1; i <= n; i++) Light.billboard(from.add(dir.scale(i)), i % 5 == 0 ? 0.2f : 0.1f, 0, Light.DOT, Light.fade(Light.PALE, 0.9f * shown));
        Light.billboard(to, 0.42f, (float) Light.time(), Light.GEM, Light.fade(Light.PALE, shown));
        Light.billboard(to, 0.9f, 0, Light.DOT, Light.fade(rgb, 0.5f * shown));
    }

    @Nullable private static runo.core.Tide shoreOf;
    private static java.util.List<Vec3> shore = java.util.List.of();

    /** Where the water would meet the land, and the place where it would run out if it rose more. */
    private static void tide(float shown) {
        boolean on = Gesture.dragging() && Gesture.start() != null;
        var at = on ? Gesture.start() : Gesture.aim == null ? null : Gesture.aim.getBlockPos();
        if (at == null) return;
        var t = Gesture.tide;
        int rgb = color(Page.TIDE);
        double now = Light.time();
        Light.flat(new Vec3(at.getX() + 0.5, at.getY() + 1.04, at.getZ() + 0.5), 0.6f, (float) now * 0.7f, Light.GLYPH + Page.TIDE.ordinal(), Light.fade(Light.PALE, 0.8f * shown));
        if (on) ruler(Vec3.atCenterOf(at).add(0, 0.52, 0), new Vec3(0, 1, 0), Gesture.amount(), rgb, shown);
        if (t == null) return;
        if (t != shoreOf) {
            shoreOf = t;
            shore = shore(t);
        }
        var eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        for (int i = 0; i + 1 < shore.size(); i += 2) {
            var a = shore.get(i);
            float wave = (float) Math.pow(0.5 + 0.5 * Math.cos((a.x + a.z) * 0.22 - now * 1.6), 4);
            float wide = Mth.clamp((float) a.distanceTo(eye) * 0.0035f, 0.05f, 0.22f); // a thin line would be lost on the far side
            Light.line(a, shore.get(i + 1), wide * (1 + 0.6f * wave), Light.fade(Light.mix(rgb, Light.PALE, wave), (0.6f + 0.4f * wave) * shown));
        }
        if (t.gate == null) return;
        var gate = Vec3.atCenterOf(t.gate);
        float beat = Light.pulse(4, 0);
        Light.billboard(gate, 0.5f + 0.1f * beat, (float) now, Light.GEM, Light.fade(Light.GOLD, shown));
        Light.billboard(gate, 1.3f, 0, Light.DOT, Light.fade(Light.GOLD, (0.35f + 0.2f * beat) * shown));
        for (int i = 0; i < 4; i++) { // and drops that do run out
            double c = (now * 0.8 + i / 4.0) % 1;
            Light.billboard(gate.add(0.35 * Math.cos(i * 2.4) * c, 0.3 - 1.5 * c * c, 0.35 * Math.sin(i * 2.4) * c), 0.14f, 0, Light.DOT, Light.fade(rgb, (float) (1 - c) * shown));
        }
    }

    /** The edges of the water at its height, each run of them cut into pieces short enough for the light to go along it. */
    private static java.util.List<Vec3> shore(runo.core.Tide t) {
        var all = new java.util.ArrayList<Vec3>();
        double y = t.falls ? t.level + 1.04 : t.level + 0.93;
        for (long k : t.surface)
            for (var d : Direction.Plane.HORIZONTAL) {
                if (t.surface.contains(BlockPos.offset(k, d))) continue;
                var along = d.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
                int at = along == Direction.EAST ? BlockPos.getX(k) : BlockPos.getZ(k);
                long before = BlockPos.offset(k, along.getOpposite());
                if (Math.floorMod(at, 4) != 0 && t.surface.contains(before) && !t.surface.contains(BlockPos.offset(before, d))) continue; // another one has it
                int n = 1;
                for (long q = BlockPos.offset(k, along); Math.floorMod(at + n, 4) != 0 && t.surface.contains(q) && !t.surface.contains(BlockPos.offset(q, d)); q = BlockPos.offset(q, along)) n++;
                double x = BlockPos.getX(k) + (d == Direction.EAST ? 1 : 0), z = BlockPos.getZ(k) + (d == Direction.SOUTH ? 1 : 0);
                all.add(new Vec3(x, y, z));
                all.add(new Vec3(x + (along == Direction.EAST ? n : 0), y, z + (along == Direction.SOUTH ? n : 0)));
                if (all.size() >= 3000) return all;
            }
        return all;
    }

    private static void along(Page p, float shown) {
        var aim = Gesture.aim;
        int rgb = color(p);
        if (!Gesture.dragging() || Gesture.start() == null) {
            if (aim != null) brush(aim.getBlockPos(), Gesture.size(p), p, shown);
            return;
        }
        var a = Vec3.atCenterOf(Gesture.start()).add(0, 0.62, 0);
        post(a, rgb, shown);
        if (aim == null) return;
        var b = Vec3.atCenterOf(aim.getBlockPos()).add(0, 0.62, 0);
        post(b, rgb, shown);
        if (p == Page.SLOPE) {
            var side = b.subtract(a).multiply(1, 0, 1).normalize().yRot((float) Math.PI / 2).scale(Gesture.size(p) + 0.5);
            Light.line(a, b, 0.06f, Light.fade(Light.PALE, 0.9f * shown));
            Light.line(a.add(side), b.add(side), 0.045f, Light.fade(rgb, 0.8f * shown));
            Light.line(a.subtract(side), b.subtract(side), 0.045f, Light.fade(rgb, 0.8f * shown));
            return;
        }
        for (var bend : Gesture.BENDS) post(Vec3.atCenterOf(bend).add(0, 0.62, 0), rgb, shown);
        // The same way the river will go.
        if (Gesture.op == null || Gesture.op.type() != runo.core.Op.Type.RIVER) return;
        var course = Gesture.op.course();
        Vec3 last = null;
        for (int i = 0; i < course.size(); i++) {
            var at = new Vec3(course.get(i)[0] + 0.5, Mth.lerp((double) i / Math.max(1, course.size() - 1), a.y, b.y), course.get(i)[1] + 0.5);
            if (last != null) Light.line(last, at, 0.08f, Light.fade(rgb, 0.85f * shown));
            last = at;
        }
    }

    /** One leg stands and the other goes round it, and beside them how tall it will be. */
    private static void compass(float shown) {
        int rgb = color(Page.COMPASS);
        var from = Gesture.start();
        double t = Light.time();
        if (!Gesture.dragging() || from == null) {
            var aim = Gesture.aim;
            if (aim == null) return;
            var at = new AABB(aim.getBlockPos().relative(aim.getDirection()));
            Light.box(at.inflate(-0.02), 0.03f, Light.fade(rgb, 0.8f * shown));
            Light.side(at, aim.getDirection().getOpposite(), Light.FACE, Light.fade(rgb, 0.5f * shown));
            Light.billboard(at.getCenter(), 0.42f, 0, Light.GLYPH + Page.COMPASS.ordinal(), Light.fade(Light.PALE, 0.8f * shown));
            return;
        }
        var to = Gesture.end() == null ? from : Gesture.end();
        var k = Gesture.shape();
        int high = Math.max(1, Gesture.tall());
        var a = Vec3.atBottomCenterOf(from).add(0, 0.06, 0);
        var b = Vec3.atBottomCenterOf(to).add(0, 0.06, 0);
        post(a, rgb, shown);
        if (k.round()) {
            double r = Gesture.across() + 0.5, turn = t * 1.6;
            for (double y : k == runo.core.Shape.Kind.DISC || k == runo.core.Shape.Kind.TOWER ? new double[]{0, high} : new double[]{0}) hoop(a.add(0, y, 0), r, turn, rgb, shown);
            var tip = a.add(Math.cos(turn) * r, 0, Math.sin(turn) * r);
            var top = a.add(0, Math.max(1.2, high * 0.5), 0);
            Light.line(a, b, 0.05f, Light.fade(Light.PALE, 0.7f * shown));
            Light.line(top, tip, 0.06f, Light.fade(Light.PALE, 0.85f * shown));
            Light.line(top, a, 0.06f, Light.fade(Light.PALE, 0.85f * shown));
            Light.billboard(tip, 0.5f, 0, Light.DOT, Light.fade(rgb, 0.9f * shown));
        } else {
            post(b, rgb, shown);
            if (k == runo.core.Shape.Kind.LINE || k == runo.core.Shape.Kind.WALL) Light.line(a, b, 0.06f, Light.fade(Light.PALE, 0.7f * shown));
            else Light.box(new AABB(Math.min(from.getX(), to.getX()), from.getY(), Math.min(from.getZ(), to.getZ()), Math.max(from.getX(), to.getX()) + 1, from.getY() + high, Math.max(from.getZ(), to.getZ()) + 1).inflate(0.03), 0.05f, Light.fade(rgb, 0.85f * shown));
        }
        if (k == runo.core.Shape.Kind.LINE || high < 2) return;
        // A ruler as tall as it will be, beside the point that is being moved.
        var foot = k.round() ? a : b;
        Light.line(foot, foot.add(0, high, 0), 0.07f, Light.fade(rgb, 0.8f * shown));
        for (int i = 1; i <= high; i++) Light.billboard(foot.add(0, i, 0), i % 5 == 0 ? 0.24f : 0.12f, 0, Light.DOT, Light.fade(Light.PALE, 0.9f * shown));
        Light.billboard(foot.add(0, high, 0), 0.4f, (float) t, Light.GEM, Light.fade(Light.PALE, shown));
    }

    /** A thread over the middle of it, from post to post, with lights that walk along; and what the next click would do. */
    private static void trail(float shown) {
        var aim = Gesture.aim;
        var path = Gesture.path;
        double t = Light.time();
        int rgb = color(Page.TRAIL);
        boolean closes = Gesture.closes();
        if (aim != null && !closes) brush(aim.getBlockPos(), Gesture.size(Page.TRAIL), Page.TRAIL, shown);
        var mid = Gesture.middle;
        if (Gesture.way == Op.TUNNEL) Light.through(() -> { // it is inside the hill, and has to be seen from outside
            for (int i = 1; i < mid.size(); i++) Light.line(mid.get(i - 1), mid.get(i), 0.09f, Light.fade(rgb, 0.5f * shown));
        });
        for (int i = 1; i < mid.size(); i++) {
            float walk = (float) Math.pow(Math.max(0, Math.cos((i * 0.5 - t * 7) * 0.42)), 18);
            Light.line(mid.get(i - 1), mid.get(i), 0.05f + 0.05f * walk, Light.fade(Light.mix(rgb, Light.PALE, walk), (0.55f + 0.45f * walk) * shown));
        }
        for (int i = 0; i < path.size(); i++) {
            var at = Vec3.atBottomCenterOf(path.get(i)).add(0, 1.06, 0);
            post(at, rgb, shown);
            Light.billboard(at.add(0, 1.25, 0), i == path.size() - 1 ? 0.45f : 0.3f, (float) t, Light.GEM, Light.fade(i == path.size() - 1 ? Light.PALE : rgb, shown));
        }
        if (path.size() < 2) return;
        // The place that ends it asks to be touched.
        var last = Vec3.atBottomCenterOf(path.get(path.size() - 1)).add(0, 1.08, 0);
        hoop(last, closes ? 1.1 : 0.75 + 0.2 * Light.pulse(3, 0), t * 2.4, closes ? Light.GOLD : rgb, closes ? shown : 0.6f * shown);
    }

    /** A flat circle of light with a brighter spot that goes round it. */
    private static void hoop(Vec3 c, double r, double turn, int rgb, float shown) {
        int n = Mth.clamp((int) (r * 6), 20, 160);
        Vec3 last = null;
        for (int i = 0; i <= n; i++) {
            double g = i * Math.PI * 2 / n;
            var at = c.add(Math.cos(g) * r, 0, Math.sin(g) * r);
            float near = (float) Math.pow(Math.max(0, Math.cos((g - turn) * 0.5)), 24);
            if (last != null) Light.line(last, at, 0.05f, Light.fade(Light.mix(rgb, Light.PALE, near), (0.6f + 0.4f * near) * shown));
            last = at;
        }
    }

    private static void post(Vec3 at, int rgb, float shown) {
        Light.upright(at, 0.05f, 1.6f, Light.SOLID, Light.fade(Light.PALE, 0.9f * shown));
        Light.billboard(at.add(0, 1.7, 0), 0.26f, (float) Light.time(), Light.GEM, Light.fade(Light.PALE, shown));
        Light.billboard(at.add(0, 1.7, 0), 0.55f, 0, Light.DOT, Light.fade(rgb, 0.6f * shown));
    }

    private static void link(net.minecraft.world.phys.BlockHitResult aim, float shown) {
        var level = Minecraft.getInstance().level;
        boolean ok = aim != null && level.getBlockEntity(aim.getBlockPos()) != null;
        if (aim != null) Light.box(new AABB(aim.getBlockPos()).inflate(0.02), 0.04f, Light.fade(ok ? Light.GREEN : Light.RED, (ok ? 0.95f : 0.5f) * shown));
        var b = ClientBook.book;
        if (b == null || b.link() == null || !level.dimension().location().toString().equals(b.linkDim())) return;
        var at = Vec3.atCenterOf(b.link());
        Light.box(new AABB(b.link()).inflate(0.03 + 0.03 * Light.pulse(2.5, 0)), 0.04f, Light.fade(Light.GOLD, 0.9f * shown));
        Light.billboard(at.add(0, 1.1, 0), 0.4f, 0, Light.GLYPH + Page.LINK.ordinal(), Light.fade(Light.PALE, shown));
    }

    /** Buildings that are shown at once. */
    private static final int MANY = 160;

    /** The remembered building, standing where it would go. */
    private static void plate(float shown, Matrix4f pose, RenderLevelStageEvent e, Vec3 cam) {
        if (ClientBook.plan.isEmpty() || Gesture.aim == null) return;
        ClientBook.planMesh.build(Minecraft.getInstance().level, ClientBook.plan, BUDGET * 2);
        var size = ClientBook.planSize;
        var all = Gesture.rows();
        boolean wood = Gesture.sowing();
        if (wood) ring(Gesture.aim.getBlockPos(), Gesture.size(Page.PLATE) + 0.5, Light.GOLD, 0.85f * shown);
        if (all.size() > MANY) all = all.subList(0, MANY); // enough to see what it will be
        int i = 0, across = wood ? 1 : Gesture.rowCount()[0];
        Vec3 last = null;
        for (var s : all) {
            var at = s.at();
            var m = new Matrix4f().translate((float) (at.getX() + 0.5 - cam.x), (float) (at.getY() - cam.y), (float) (at.getZ() + 0.5 - cam.z)).rotateY(-s.turn() * Mth.HALF_PI);
            if (s.mirror()) m.scale(-1, 1, 1);
            m.translate(-(size.getX() / 2) - 0.5f, 0, -(size.getZ() / 2) - 0.5f);
            ClientBook.planMesh.draw(pose, e.getProjectionMatrix(), cam, null, m, 1, 1, 1, (0.6f + 0.15f * Light.pulse(2, -0.5f * i)) * shown); // light goes along the row
            boolean side = (s.turn() & 1) == 1;
            double w = (side ? size.getZ() : size.getX()) / 2.0 + 0.6, d = (side ? size.getX() : size.getZ()) / 2.0 + 0.6;
            var c = new Vec3(at.getX() + 0.5, at.getY() + 0.04, at.getZ() + 0.5);
            if (!wood) Light.quad(Light.RING, c.add(-w, 0, -d), c.add(w, 0, -d), c.add(w, 0, d), c.add(-w, 0, d), Light.fade(Light.GOLD, 0.5f * shown));
            if (last != null && i % Math.max(1, across) != 0) Light.line(last.add(0, 0.05, 0), c.add(0, 0.05, 0), 0.05f, Light.fade(Light.GOLD, 0.8f * shown));
            last = c;
            i++;
        }
    }

    // ---- the Plumb as a mirror

    /** The mirror that stands, bright while it is being placed and faint while something is drawn beside it; the one a click would stand; and the pointer on the other side. */
    private static void mirror(@Nullable Page p, float shown) {
        var mc = Minecraft.getInstance();
        var f = ClientBook.flip();
        boolean placing = p == Page.PLUMB && Gesture.fold > 0;
        var next = placing ? Gesture.folded() : null;
        boolean off = Gesture.unfolds(next);
        var from = Gesture.aim != null ? Gesture.aim.getBlockPos() : mc.player.blockPosition();
        if (f != null && f.near(mc.player.blockPosition(), ClientBook.side() * 2)) pane(f, from, off ? Light.RED : MIRROR, (placing ? 1 : f.near(from, ClientBook.side()) ? 0.7f : 0.25f) * shown);
        if (next != null && !off) pane(next, from, Light.GOLD, 0.75f * shown);
        if (p == null || placing || Gesture.aim == null || p.op == null && p != Page.PLATE || Gesture.mirror(from) == null) return;
        int rgb = p == Page.PLATE ? Light.GOLD : Gesture.rub() != null ? Light.RED : color(p);
        for (var i : f.images()) {
            var at = i.at(Gesture.rub() != null ? Gesture.rub() : from);
            int y = Terrain.surface(view(at), at.getX(), at.getZ(), at.getY());
            var c = new Vec3(at.getX() + 0.5, (y == Terrain.NONE ? at.getY() : y) + 1.05, at.getZ() + 0.5);
            Light.flat(c, 0.6f, (float) Light.time() * -0.7f, Light.GLYPH + p.ordinal(), Light.fade(Light.PALE, 0.6f * shown));
            if (p != Page.PLATE && p != Page.COMPASS) ring(at, Gesture.size(p) + 0.5, rgb, 0.5f * shown);
        }
    }

    /** A wall of light along the ground, strongest near what is looked at, with a glint that goes along it. */
    private static void pane(runo.core.Flip f, BlockPos at, int rgb, float alpha) {
        if (f.x()) pane(at, (f.x2() + 1) / 2.0, true, rgb, alpha);
        if (f.z()) pane(at, (f.z2() + 1) / 2.0, false, rgb, alpha);
    }

    private static final int PANE = 26, MIRROR = 0x9FF0C4;

    private static void pane(BlockPos at, double plane, boolean x, int rgb, float alpha) {
        var view = view(at);
        int mid = x ? at.getZ() : at.getX(), n = PANE * 2 + 1;
        double t = Light.time(), glint = (t * 9) % (n + 14) - PANE - 7;
        var foot = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double px = x ? plane : mid + i - PANE + 0.5, pz = x ? mid + i - PANE + 0.5 : plane;
            // Its foot is on the higher of the two sides, or the land would hide it from one of them.
            int y = Math.max(Terrain.surface(view, Mth.floor(px), Mth.floor(pz), at.getY()), Terrain.surface(view, Mth.floor(px - (x ? 0.6 : 0)), Mth.floor(pz - (x ? 0 : 0.6)), at.getY()));
            foot[i] = y == Terrain.NONE ? i == 0 ? at.getY() + 1.04 : foot[i - 1] : y + 1.04;
        }
        var top = new double[n + 1];
        for (int i = 0; i <= n; i++) { // the land goes up and down in steps, the upper edge does not
            double sum = 0;
            int of = 0;
            for (int k = Math.max(0, i - 4); k <= Math.min(n, i + 4); k++, of++) sum += foot[k];
            top[i] = Math.max(foot[i] + 1.5, sum / of + 4.5 + 0.2 * Math.sin(t * 1.3 + i * 0.35));
        }
        for (int i = 0; i < n; i++) {
            double c = i - PANE + 0.5, from = mid + i - PANE, near = 1 - c * c / (PANE * PANE);
            if (near <= 0) continue;
            float shine = (float) Math.exp(-(c - glint) * (c - glint) / 9), k = (float) near * alpha;
            Vec3 a = x ? new Vec3(plane, 0, from) : new Vec3(from, 0, plane), b = x ? a.add(0, 0, 1) : a.add(1, 0, 0);
            Vec3 a0 = a.add(0, foot[i], 0), b0 = b.add(0, foot[i], 0), a1 = a.add(0, top[i], 0), b1 = b.add(0, top[i + 1], 0);
            int lit = Light.mix(rgb, Light.PALE, shine);
            Light.quad(Light.SOLID, a1, b1, b0, a0, Light.fade(lit, (0.1f + 0.2f * shine) * k), Light.fade(lit, (0.34f + 0.3f * shine) * k));
            Light.line(a0, b0, 0.11f, Light.fade(lit, k));
            var out = x ? new Vec3(0.3, 0, 0) : new Vec3(0, 0, 0.3); // seen from above there is nothing of a wall but this
            Light.quad(Light.SOLID, a0.subtract(out), b0.subtract(out), b0.add(out), a0.add(out), Light.fade(lit, 0.45f * k));
            Light.line(a1, b1, 0.06f, Light.fade(lit, 0.8f * k));
            if (i > 0 && Math.abs(foot[i] - foot[i - 1]) > 0.5) Light.line(a0, new Vec3(a0.x, foot[i - 1], a0.z), 0.11f, Light.fade(lit, k));
        }
    }

    // ---- the Plumb: every change of height drawn as a line of light

    private static final int REACH = 22;
    private static BlockPos madeAt = BlockPos.ZERO;
    private static long madeWhen;
    private static int madeZero;
    /** x, z, height above zero, and whether the line runs along x. */
    private static int[] lines = new int[0];

    private static void contours(float shown) {
        var mc = Minecraft.getInstance();
        var at = Gesture.aim != null && Gesture.aim.getBlockPos().distManhattan(mc.player.blockPosition()) < 80 ? Gesture.aim.getBlockPos() : mc.player.blockPosition();
        if (at.distManhattan(madeAt) > 1 || ClientBook.ticks - madeWhen > 20 || madeZero != Gesture.zero) {
            madeAt = at;
            madeWhen = ClientBook.ticks;
            madeZero = Gesture.zero;
            trace(at);
        }
        for (int i = 0; i < lines.length; i += 4) {
            int x = lines[i], z = lines[i + 1], h = lines[i + 2];
            double far = Math.hypot(x - at.getX(), z - at.getZ()) / REACH;
            if (far >= 1) continue;
            int up = h - Gesture.zero;
            int rgb = up == 0 ? Light.PALE : up > 0 ? Light.mix(Light.GOLD, 0xFF5A3C, Math.min(1, up / 24f)) : Light.mix(0x9BE0D0, 0x3C78FF, Math.min(1, -up / 24f));
            float wave = 0.65f + 0.35f * Light.pulse(2.4, -h * 0.55);
            boolean main = Math.floorMod(up, 5) == 0;
            double y = h + 1.03;
            var a = new Vec3(x, y, z);
            Light.line(a, lines[i + 3] == 1 ? a.add(1, 0, 0) : a.add(0, 0, 1), main ? 0.1f : 0.055f, Light.fade(rgb, (float) (1 - far * far * far) * wave * shown * (main ? 1 : 0.85f)));
        }
    }

    private static void trace(BlockPos at) {
        var view = view(at);
        int n = REACH * 2 + 2, x0 = at.getX() - REACH, z0 = at.getZ() - REACH;
        int[] h = new int[n * n];
        for (int i = 0; i < h.length; i++) h[i] = Terrain.surface(view, x0 + i % n, z0 + i / n, at.getY());
        var out = new it.unimi.dsi.fastutil.ints.IntArrayList();
        for (int z = 0; z < n; z++)
            for (int x = 0; x < n; x++) {
                int here = h[z * n + x];
                if (here == Terrain.NONE) continue;
                if (x > 0) step(out, h[z * n + x - 1], here, x0 + x, z0 + z, 0);
                if (z > 0) step(out, h[(z - 1) * n + x], here, x0 + x, z0 + z, 1);
            }
        lines = out.toIntArray();
    }

    private static void step(it.unimi.dsi.fastutil.ints.IntArrayList out, int a, int b, int x, int z, int alongX) {
        if (a == Terrain.NONE || a == b) return;
        // A cliff gets a line for every block, up to a few, from the top.
        for (int y = Math.max(a, b), k = 0; y > Math.min(a, b) && k < 6; y--, k++) {
            out.add(x);
            out.add(z);
            out.add(y);
            out.add(alongX);
        }
    }

    private static void plumb(BlockPos at, float shown) {
        var c = new Vec3(at.getX() + 0.5, at.getY() + 1.04, at.getZ() + 0.5);
        Light.flat(c, 0.7f, (float) Light.time() * 0.5f, Light.RING, Light.fade(Light.PALE, 0.9f * shown));
        double y0 = Gesture.zero + 1.04;
        if (Gesture.mark != null) far(new Vec3(Gesture.mark.getX() + 0.5, y0, Gesture.mark.getZ() + 0.5), new Vec3(c.x, y0, c.z), shown);
        if (Math.abs(y0 - c.y) < 0.5 || Math.abs(y0 - c.y) > 96) return;
        // The string of the plumb, from here to the zero height.
        var z = new Vec3(c.x, y0, c.z);
        Light.line(c, z, 0.05f, Light.fade(Light.GOLD, 0.9f * shown));
        Light.flat(z, 0.9f, 0, Light.RING, Light.fade(Light.GOLD, 0.8f * shown));
        double dir = Math.signum(c.y - y0);
        for (double y = y0 + dir; dir > 0 ? y < c.y : y > c.y; y += dir) Light.billboard(new Vec3(c.x, y, c.z), 0.1f, 0, Light.DOT, Light.fade(Light.PALE, 0.9f * shown));
    }

    /** The string along the ground, from the mark to under what is looked at: a knot at every tenth block, and a ring in the middle. */
    private static void far(Vec3 from, Vec3 to, float shown) {
        double l = from.distanceTo(to);
        float beat = 0.75f + 0.25f * Light.pulse(2.4f, 0);
        Light.flat(from, 0.55f, (float) Light.time() * -0.6f, Light.RING, Light.fade(Light.GOLD, beat * shown));
        if (l < 1 || l > 384) return;
        Light.line(from, to, 0.045f, Light.fade(Light.GOLD, 0.7f * shown));
        for (int i = 10; i < l; i += 10) Light.billboard(from.lerp(to, i / l), 0.2f, 0, Light.DOT, Light.fade(Light.GOLD, 0.95f * shown));
        if (l >= 4) Light.flat(from.lerp(to, 0.5), 0.4f, 0, Light.RING, Light.fade(Light.PALE, 0.9f * shown));
    }
}
