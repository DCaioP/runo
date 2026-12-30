package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.core.Blend;
import runo.core.Curve;
import runo.core.Line;
import runo.core.Loft;
import runo.registry.ModRegistry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** What a line can do once it is drawn, to be taken by its points, blocks that change little by little from one to the next, and what is stretched from one line to another. */
final class Crafts {
    private Crafts() {}

    @Nullable
    static Lesson of(String id) {
        return switch (id) {
            case "line" -> new Points();
            case "gradient" -> new Fade();
            case "loft" -> new Sheet();
            default -> null;
        };
    }

    /** A point of a line on a leaf: a small post, with a ring round its foot when it is the one that is meant. */
    private static void post(GuiGraphics g, float x, float y, float z, int rgb, boolean lit) {
        Pen.box(g, Light.FILL, Light.fade(rgb, 0.95f), x - 0.14f, y, z - 0.14f, x + 0.14f, y + 1.1f, z + 0.14f);
        float half = lit ? 0.75f + 0.12f * Light.pulse(4, 0) : 0.4f;
        Pen.face(g, lit ? Light.RING : Light.FACE, Light.fade(rgb, lit ? 1 : 0.7f), x - half, y + 0.06f, z - half, x + half, y + 0.06f, z - half, x + half, y + 0.06f, z + half, x - half, y + 0.06f, z + half);
    }

    // ---- the points of a trail

    /** A trail that is being marked: one of its points is pulled aside, raised, then there is one more, and a click on the last one ends it. */
    private static final class Points extends Lesson {
        private static final int LAND = 2, TOP = 4;
        private static final BlockState PATH = Blocks.DIRT_PATH.defaultBlockState();

        /** Where each one is, and how high over the land. */
        private final List<int[]> points = new ArrayList<>();
        private final ArrayDeque<List<int[]>> before = new ArrayDeque<>();
        private List<double[]> line = List.of();
        private int[] at = {};
        private Plot land;
        private int grabbed = -1;
        /** The one that was just raised, and when: it is not under the pointer any more, and is still the one that is meant. */
        private int wheeled = -1;
        private double wheeledAt = -10;
        private boolean made;

        Points() {
            super("line", 4);
            ring = 0.8f;
            reset();
        }

        @Override
        void reset() {
            land = Plot.flat(LAND);
            points.clear();
            before.clear();
            points.add(new int[]{0, 6, 0});
            points.add(new int[]{4, 6, 0});
            points.add(new int[]{8, 5, 0});
            grabbed = -1;
            made = false;
            draw();
        }

        /** The same way through the points as in the world, and the columns under it. */
        private void draw() {
            var run = Curve.run(points.stream().map(p -> new double[]{p[0] + 0.5, p[2], p[1] + 0.5}).toList(), false, false);
            line = run.line();
            at = run.at();
            land.forget();
            for (int x = 0; x < Plot.W; x++) for (int z = 0; z < Plot.W; z++) {
                double near = 9, high = 0;
                for (var q : line) {
                    double d = Math.hypot(q[0] - x - 0.5, q[2] - z - 0.5);
                    if (d >= near) continue;
                    near = d;
                    high = q[1];
                }
                if (near > 1) continue;
                land.want[x][z] = LAND + (int) Math.round(high);
                land.paint[x][z] = PATH;
            }
        }

        private void remember() {
            before.push(points.stream().map(int[]::clone).toList());
        }

        // ---- what is under the pointer

        private int point() {
            int best = -1;
            float near = 9;
            for (int i = 0; i < points.size(); i++) {
                var p = points.get(i);
                for (float up = 0; up < 1.2f; up += 0.5f) {
                    var w = where(p[0] + 0.5f, LAND + p[2] + up, p[1] + 0.5f);
                    float d = (float) Math.hypot(w.x - mx, w.y - my);
                    if (d >= near) continue;
                    near = d;
                    best = i;
                }
            }
            return best;
        }

        /** Between which points the pointer is on the line: the number of the one after it, or -1. */
        private int between() {
            int best = -1;
            float near = 6;
            for (int i = 0; i < line.size(); i++) {
                var q = line.get(i);
                var w = where((float) q[0], LAND + (float) q[1], (float) q[2]);
                float d = (float) Math.hypot(w.x - mx, w.y - my);
                if (d >= near) continue;
                near = d;
                best = 1;
                while (best < at.length - 1 && at[best] < i) best++;
            }
            return best;
        }

        // ---- the buttons

        @Override
        boolean press(int button) {
            if (button != USE || made) return false;
            int p = point();
            wheeled = -1;
            wheeledAt = -10;
            if (p >= 0) {
                if (step < 3) touched();
                remember();
                grabbed = p;
                Paper.play(ModRegistry.SOUND_STAKE.get(), 1.2f, 0.6f);
                return true;
            }
            int i = between(), c = land.at(this);
            if (i < 0 || c < 0 || points.size() > 7) return false;
            remember();
            var a = points.get(i - 1);
            var b = points.get(i);
            points.add(i, new int[]{c / Plot.W, c % Plot.W, (a[2] + b[2] + 1) / 2});
            draw();
            Paper.play(ModRegistry.SOUND_STAKE.get(), 1.4f, 0.6f);
            if (step == 2) next();
            return false;
        }

        @Override
        void release() {
            if (grabbed < 0) return;
            var was = before.peek().get(grabbed);
            boolean moved = was[0] != points.get(grabbed)[0] || was[1] != points.get(grabbed)[1];
            if (!moved) before.pop();
            boolean last = grabbed == points.size() - 1;
            grabbed = -1;
            if (!moved && last && step == 3) finish();
            if (!moved) return;
            Paper.play(ModRegistry.SOUND_LET_DOWN.get(), 1.1f, 0.6f);
            if (step == 0) next();
        }

        @Override
        boolean wheel(int by) {
            int p = grabbed >= 0 ? grabbed : made ? -1 : Light.time() - wheeledAt < 0.8 ? wheeled : point();
            if (p < 0) return down;
            int to = Mth.clamp(points.get(p)[2] + by, 0, TOP);
            if (to == points.get(p)[2]) return true;
            if (grabbed < 0 && (p != wheeled || Light.time() - wheeledAt > 0.8)) remember();
            points.get(p)[2] = to;
            draw();
            wheeled = p;
            wheeledAt = Light.time();
            Chime.note(1 + to, 0.5f);
            touched();
            if (step == 1 && to > 1) next();
            return true;
        }

        @Override
        boolean key(int key, int scan) {
            if (Lessons.is(Keys.UNDO, key, scan)) {
                if (before.isEmpty() || made) return true;
                points.clear();
                points.addAll(before.pop());
                wheeledAt = -10;
                draw();
                Paper.play(ModRegistry.SOUND_START.get(), 1.4f, 0.6f);
                return true;
            }
            if (!done || made || !Lessons.is(Keys.EXECUTE, key, scan)) return false;
            made = true;
            land.work();
            Paper.play(ModRegistry.SOUND_START.get(), 1, 0.7f);
            return true;
        }

        // ---- what it looks like

        @Override
        void scene(GuiGraphics g) {
            land.tick(dt);
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            int c = inside && up > 0.95f ? land.at(this) : -1;
            if (grabbed >= 0 && c >= 0) {
                var p = points.get(grabbed);
                if (p[0] != c / Plot.W || p[1] != c % Plot.W) {
                    boolean free = true;
                    for (int i = 0; i < points.size(); i++) free &= i == grabbed || points.get(i)[0] != c / Plot.W || points.get(i)[1] != c % Plot.W;
                    if (free) {
                        p[0] = c / Plot.W;
                        p[1] = c % Plot.W;
                        draw();
                        Chime.stroke(Page.TRAIL, false, 0.3f);
                        touched();
                    }
                }
            }
            land.draw(g);
            int on = grabbed >= 0 ? grabbed : c >= 0 && !down ? point() : -1, gap = on < 0 && c >= 0 && !down ? between() : -1, wanted = step < 2 ? 1 : step == 3 ? points.size() - 1 : -1;
            if (!made) {
                for (int i = 0; i + 1 < line.size(); i++) {
                    var q = line.get(i);
                    float x = (float) q[0], y = LAND + (float) q[1] + 0.12f, z = (float) q[2];
                    Pen.box(g, Light.FACE, Light.fade(gap >= 0 && i >= at[gap - 1] && i < at[gap] ? Light.GOLD : Light.PALE, 0.95f), x - 0.09f, y, z - 0.09f, x + 0.09f, y + 0.12f, z + 0.09f);
                }
                for (int i = 0; i < points.size(); i++) {
                    var p = points.get(i);
                    boolean lit = i == on || on < 0 && i == wanted;
                    post(g, p[0] + 0.5f, LAND + p[2], p[1] + 0.5f, lit ? Light.GOLD : 0x5FB4FF, lit);
                }
                Pen.flush(g);
            }
            leave(g);
            if (!land.busy() && !made) bill(g, land, 0);
        }

        @Override
        void hint(GuiGraphics g, float t) {
            var p = points.get(1);
            var a = where(p[0] + 0.5f, LAND + p[2], p[1] + 0.5f);
            if (step == 0) {
                var b = where(p[0] + 0.5f, LAND, 1.5f);
                sweep(g, t, USE, a.x + 4, a.y + 4, b.x + 4, b.y + 4);
            } else if (step == 1) mouse(g, a.x + 4, a.y + 4, WHEEL, t % 0.5f > 0.25f, 1);
            else if (step == 3) {
                var z = points.get(points.size() - 1);
                var b = where(z[0] + 0.5f, LAND + z[2], z[1] + 0.5f);
                mouse(g, b.x + 4, b.y + 4, USE, t % 0.5f > 0.25f, 1);
            } else {
                var q = line.get((at[1] + at[2]) / 2);
                var b = where((float) q[0], LAND + (float) q[1], (float) q[2]);
                mouse(g, b.x + 4, b.y + 4, USE, t % 0.5f > 0.25f, 1);
            }
        }
    }

    // ---- from one block to another

    /** Three kinds, picked already, from one place to the other; and while the button is down, how much they run together. */
    private static final class Fade extends Lesson {
        private static final int LAND = 2, ROW = 4, FAR = Plot.W - 2;
        private static final List<BlockState> MIX = List.of(Blocks.SNOW_BLOCK.defaultBlockState(), Blocks.STONE.defaultBlockState(), Blocks.DEEPSLATE.defaultBlockState());

        private Plot land;
        private int much = Blend.PLAIN;
        /** The column the button went down on, and the one it was drawn to; or -1. */
        private int from = -1, to = -1;
        private boolean made;

        Fade() {
            super("gradient", 3);
            ring = 0.8f;
            reset();
        }

        @Override
        void reset() {
            land = Plot.flat(LAND);
            land.telling = true;
            much = Blend.PLAIN;
            from = to = -1;
            made = false;
        }

        private void draw() {
            land.forget();
            if (from < 0 || to < 0 || from == to) return;
            float x0 = from / Plot.W, z0 = from % Plot.W, dx = to / Plot.W - x0, dz = to % Plot.W - z0, all = dx * dx + dz * dz;
            for (int x = 0; x < Plot.W; x++) for (int z = 0; z < Plot.W; z++) {
                float t = ((x - x0) * dx + (z - z0) * dz) / all, near = Mth.clamp(t, 0, 1);
                if (Math.hypot(x - x0 - near * dx, z - z0 - near * dz) < 2.6) land.paint[x][z] = Blend.pick(MIX, t, much, x, 0, z);
            }
        }

        @Override
        boolean press(int button) {
            int c = land.at(this);
            if (button != USE || made || done || c < 0) return false;
            touched();
            from = c;
            to = -1;
            Paper.play(ModRegistry.SOUND_STAKE.get(), 1.2f, 0.6f);
            return true;
        }

        @Override
        void release() {
            if (from < 0 || done) return;
            if (step == 2) {
                Paper.play(ModRegistry.SOUND_LET_DOWN.get(), 1.1f, 0.6f);
                finish();
                return;
            }
            from = to = -1; // too soon: from the start again
            step = 0;
            draw();
        }

        @Override
        boolean wheel(int by) {
            if (from < 0 || to < 0 || !down) return down;
            int was = much;
            much = Mth.clamp(much + by, 1, Blend.MOST);
            touched();
            if (was == much) return true;
            draw();
            Chime.note(much, 0.5f);
            if (step == 1 && Math.abs(much - Blend.PLAIN) > 1) next();
            return true;
        }

        @Override
        boolean key(int key, int scan) {
            if (!done || made || !Lessons.is(Keys.EXECUTE, key, scan)) return false;
            made = true;
            land.work();
            Paper.play(ModRegistry.SOUND_START.get(), 1, 0.7f);
            return true;
        }

        @Override
        void scene(GuiGraphics g) {
            land.tick(dt);
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            int c = inside && up > 0.95f ? land.at(this) : -1;
            if (from >= 0 && down && !done && c >= 0 && c != to) {
                to = c;
                draw();
                Chime.stroke(Page.MOSS, false, 0.3f);
                touched();
                if (step == 0 && Math.abs(to / Plot.W - from / Plot.W) + Math.abs(to % Plot.W - from % Plot.W) >= FAR - 2) next();
            }
            land.draw(g);
            if (!made) {
                spot(g, from >= 0 ? from : Plot.W + ROW, from < 0);
                spot(g, to >= 0 ? to : FAR * Plot.W + ROW, from >= 0 && step == 0);
                Pen.flush(g);
            }
            leave(g);
            for (int i = 0; i < MIX.size(); i++) { // the order they were picked in
                item(g, new ItemStack(MIX.get(i).getBlock()), 12 + i * 17, 12, 0.9f, 0);
                if (i > 0) g.drawString(Minecraft.getInstance().font, ">", 1 + i * 17, 8, Reading.INK, false);
            }
            if (!land.busy() && !made) bill(g, land, 0);
        }

        private static void spot(GuiGraphics g, int c, boolean lit) {
            post(g, c / Plot.W + 0.5f, LAND, c % Plot.W + 0.5f, lit ? Light.GOLD : 0x9BE07A, lit);
        }

        @Override
        void hint(GuiGraphics g, float t) {
            var a = where(1.5f, LAND, ROW + 0.5f);
            var b = where(FAR + 0.5f, LAND, ROW + 0.5f);
            sweep(g, t, USE, a.x + 4, a.y + 4, b.x + 4, b.y + 4);
        }
    }

    // ---- from one line to another

    /** A roof over two walls: a line along the low one, one along the high one, and what is stretched from the one to the other. */
    private static final class Sheet extends Lesson {
        private static final int LAND = 2, FRONT = 7, BACK = 1, LEFT = 1, RIGHT = 7, MOST = 2;
        private static final BlockState ROOF = Blocks.DARK_OAK_PLANKS.defaultBlockState();

        /** The columns where the points of each line are. */
        private final List<Integer> first = new ArrayList<>(), second = new ArrayList<>();
        private final List<int[]> blocks = new ArrayList<>();
        private Plot land;
        private int belly, hover = -1;
        private boolean made;
        /** How many of its blocks have come, and how many were heard. */
        private float come;
        private int heard;

        Sheet() {
            super("loft", 4);
            ring = 0.8f;
            reset();
        }

        @Override
        void reset() {
            land = new Plot((x, z) -> x < LEFT || x > RIGHT ? LAND : z == FRONT ? LAND + 1 : z == BACK ? LAND + 4 : LAND);
            land.stuff = Blocks.STONE_BRICKS.defaultBlockState();
            for (int x = LEFT; x <= RIGHT; x++) {
                land.rock(x, FRONT, LAND);
                land.rock(x, BACK, LAND);
            }
            first.clear();
            second.clear();
            belly = 0;
            hover = -1;
            made = false;
            come = heard = 0;
            stretch();
        }

        private List<Integer> now() {
            return step < 2 ? first : second;
        }

        /** Whether one more point of the line that is being made can be put there: on the top of its wall. */
        private boolean takes(int c) {
            return c >= 0 && (step == 0 || step == 2) && c % Plot.W == (step == 0 ? FRONT : BACK) && c / Plot.W >= LEFT && c / Plot.W <= RIGHT && !now().contains(c);
        }

        /** Where the next click belongs, or -1. */
        private int wanted() {
            if (done) return -1;
            var l = now();
            if (step == 1 || step == 3) return l.get(l.size() - 1);
            return (l.isEmpty() || l.get(0) / Plot.W > (LEFT + RIGHT) / 2 ? LEFT : RIGHT) * Plot.W + (step == 0 ? FRONT : BACK);
        }

        private List<double[]> points(List<Integer> of) {
            var l = new ArrayList<>(of);
            if (of == now() && takes(hover)) l.add(hover);
            return l.stream().map(c -> new double[]{c / Plot.W, c % Plot.W, land.high[c / Plot.W][c % Plot.W]}).toList();
        }

        /** The same sheet as in the world; and before there are two lines, the first. */
        private void stretch() {
            blocks.clear();
            var a = points(first);
            var b = points(second);
            if (a.isEmpty()) return;
            Loft.each(a, b.isEmpty() ? a : b, b.isEmpty() ? 0 : belly, 1, Line.PLAIN, (x, y, z, part) -> blocks.add(new int[]{x, y, z}));
        }

        @Override
        boolean press(int button) {
            int c = land.at(this);
            if (made || done || c < 0) return false;
            if (button == HIT) {
                back();
                return false;
            }
            if (button != USE) return false;
            touched();
            if ((step == 1 || step == 3) && c == wanted()) {
                Paper.play(ModRegistry.SOUND_LET_DOWN.get(), 1.1f, 0.6f);
                if (step == 1) next();
                else finish();
            } else if (takes(c)) {
                now().add(c);
                Paper.play(ModRegistry.SOUND_STAKE.get(), 1.2f, 0.6f);
                if (now().size() == 2) next();
            }
            hover = -1;
            stretch();
            return false;
        }

        /** The last point is taken away again. */
        private void back() {
            if (step == 1 || step == 3) step--;
            else if (step == 2 && second.isEmpty()) step = 0;
            if (now().isEmpty()) return;
            now().remove(now().size() - 1);
            Paper.play(ModRegistry.SOUND_START.get(), 1.4f, 0.6f);
            touched();
            stretch();
        }

        @Override
        boolean wheel(int by) {
            if (made || second.size() < 2) return false;
            int was = belly;
            belly = Mth.clamp(belly + by, -1, MOST);
            touched();
            if (was == belly) return true;
            stretch();
            Chime.note(3 + belly, 0.5f);
            return true;
        }

        @Override
        boolean key(int key, int scan) {
            if (Lessons.is(Keys.UNDO, key, scan)) {
                if (!done) back();
                return true;
            }
            if (!done || made || !Lessons.is(Keys.EXECUTE, key, scan)) return false;
            made = true;
            Paper.play(ModRegistry.SOUND_START.get(), 1, 0.7f);
            return true;
        }

        @Override
        void scene(GuiGraphics g) {
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            int c = inside && up > 0.95f ? land.at(this) : -1;
            if (c != hover && !done) {
                hover = c;
                stretch();
            }
            if (made && come < blocks.size() + 5) { // the last ones have to come down as well
                come = Math.min(blocks.size() + 5, come + dt * 34);
                if (come <= blocks.size() && (int) come / 3 > heard) {
                    heard = (int) come / 3;
                    Paper.play(SoundEvents.WOOD_PLACE, 0.9f + 0.3f * (float) Math.random(), 0.35f);
                }
            }
            land.draw(g);
            int here = Math.min(blocks.size(), (int) Math.ceil(come));
            for (int i = 0; i < here; i++) {
                var b = blocks.get(i);
                float t = Math.min(1, (come - i) / 5);
                Plot.block(g.pose(), g.bufferSource(), ROOF, b[0], b[1] + 1.6f * (1 - t) * (1 - t), b[2], 0.4f + 0.6f * t);
            }
            g.flush();
            float k = 0.75f + 0.25f * Light.pulse(3, 0);
            for (int i = here; i < blocks.size(); i++) {
                var b = blocks.get(i);
                Pen.box(g, Light.FILL, Light.fade(0x5FB4FF, 0.8f * k), b[0] + 0.03f, b[1] + 0.03f, b[2] + 0.03f, b[0] + 0.97f, b[1] + 0.97f, b[2] + 0.97f);
            }
            if (!made) {
                int wanted = wanted();
                for (int i : first) spot(g, i, i == wanted);
                for (int i : second) spot(g, i, i == wanted);
                if (wanted >= 0 && !now().contains(wanted)) spot(g, wanted, true);
            }
            Pen.flush(g);
            leave(g);
            if (!made && !blocks.isEmpty()) bill(g, 0, blocks.size(), 0);
        }

        private void spot(GuiGraphics g, int c, boolean lit) {
            post(g, c / Plot.W + 0.5f, land.high[c / Plot.W][c % Plot.W], c % Plot.W + 0.5f, lit ? Light.GOLD : 0x5FB4FF, lit);
        }

        @Override
        void hint(GuiGraphics g, float t) {
            int c = wanted();
            if (c < 0) return;
            var a = where(c / Plot.W + 0.5f, land.high[c / Plot.W][c % Plot.W], c % Plot.W + 0.5f);
            mouse(g, a.x + 4, a.y + 4, USE, t % 0.5f > 0.25f, 1);
        }
    }
}
