package runo.client;

import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.core.Rack;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.List;

/** What goes into the book besides its runes, and what one learns to do later: to break with its tools, to fly, to reach far, to hurry, to queue, to change the blocks, to make a road. */
final class Arts {
    private Arts() {}

    @Nullable
    static Lesson of(String id) {
        return switch (id) {
            case "tools" -> new Hands();
            case "fly" -> new Fly();
            case "far" -> new Far();
            case "faster" -> new Faster();
            case "queue" -> new Queue();
            case "blocks" -> new Change();
            case "molds" -> new Road();
            default -> Crafts.of(id);
        };
    }

    private static final int CUTS = 0xFF4030, TAKES = 0x59D8D0;

    private static net.minecraft.client.Options keys() {
        return Minecraft.getInstance().options;
    }

    /** One press of it: a key that stays down is said to be pressed again and again. */
    private static boolean struck(KeyMapping k, int key, int scan) {
        return k.matches(key, scan) && Lesson.held(k) < 0.05f;
    }

    private static void place(GuiGraphics g, float x, float y) {
        g.pose().pushPose();
        g.pose().translate(x - 9, y - 9, 0);
        g.blit(Paper.TEX, 0, 0, 300, 0, 18, 18, 512, 512);
        g.pose().popPose();
    }

    private static void frame(GuiGraphics g, int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y0 + 1, argb);
        g.fill(x0, y1 - 1, x1, y1, argb);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, argb);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, argb);
    }

    /** Small and pale, so as to be read over anything. */
    private static void label(GuiGraphics g, String s, float x, float y, int rgb) {
        var font = Minecraft.getInstance().font;
        g.pose().pushPose();
        g.pose().translate(x - font.width(s) / 2f, y - 4, 0);
        g.fill(-2, -1, font.width(s) + 1, 9, 0xD0F6E8C4);
        g.drawString(font, s, 0, 0, 0xFF000000 | rgb, false);
        g.pose().popPose();
    }

    private static void flat(GuiGraphics g, int cell, int argb, float x, float y, float z, float half) {
        Pen.face(g, cell, argb, x - half, y, z - half, x + half, y, z - half, x + half, y, z + half, x - half, y, z + half);
    }

    /** Over the land, and over all that stands on it. */
    private static void over(GuiGraphics g, Runnable what) {
        g.flush();
        g.pose().pushPose();
        g.pose().translate(0, 0, 140);
        what.run();
        Pen.flush(g);
        g.pose().popPose();
    }

    // ---- somebody like the one who reads

    /** The reader, small, in their own skin. The game's own model is not asked for: a pack that moves it would move this one too. */
    private static final class Doll {
        @Nullable private static PlayerModel<AbstractClientPlayer> broad, slender;

        /** How far the wings are open, how far the right arm is raised, and how the legs hang. */
        float wings, arm, legs;

        void draw(GuiGraphics g, float x, float y, float z, float size, float yaw, float lean) {
            var me = Minecraft.getInstance().player;
            if (me == null) return;
            boolean slim = me.getModelName().equals("slim");
            if ((slim ? slender : broad) == null) {
                var made = new PlayerModel<AbstractClientPlayer>(LayerDefinition.create(PlayerModel.createMesh(CubeDeformation.NONE, slim), 64, 64).bakeRoot(), slim);
                made.young = false;
                if (slim) slender = made;
                else broad = made;
            }
            var m = slim ? slender : broad;
            float t = (float) (Light.time() % 1000), sway = 0.06f * Mth.sin(t * 2);
            m.head.setRotation(0.1f - lean * 0.5f, 0, 0);
            m.rightArm.setRotation(-arm * 1.5f + sway, 0, 0.08f + 0.35f * wings);
            m.leftArm.setRotation(-sway, 0, -0.08f - 0.35f * wings);
            m.rightLeg.setRotation(legs * 0.35f + sway * legs, 0, 0.03f);
            m.leftLeg.setRotation(legs * 0.15f - sway * legs, 0, -0.03f);
            m.hat.copyFrom(m.head);
            m.rightSleeve.copyFrom(m.rightArm);
            m.leftSleeve.copyFrom(m.leftArm);
            m.rightPants.copyFrom(m.rightLeg);
            m.leftPants.copyFrom(m.leftLeg);
            m.jacket.copyFrom(m.body);
            var ps = g.pose();
            ps.pushPose();
            ps.translate(x, y, z);
            ps.scale(size, size, size);
            ps.mulPose(Axis.YP.rotationDegrees(180 - yaw));
            ps.mulPose(Axis.XP.rotation(-lean));
            ps.pushPose();
            ps.scale(-0.9375f, -0.9375f, 0.9375f);
            ps.translate(0, -1.501f, 0);
            m.renderToBuffer(ps, g.bufferSource().getBuffer(RenderType.entityTranslucent(me.getSkinTextureLocation())), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, 1, 1, 1, 1);
            ps.popPose();
            g.flush();
            if (wings > 0.02f) feathers(g, t);
            ps.popPose();
        }

        /** Five on each side, as those that others see in the world ({@link Plumes}). */
        private void feathers(GuiGraphics g, float t) {
            float out = Motion.ease(wings), beat = Mth.sin(t * (4 + 3 * legs)) * 9 * (0.35f + 0.65f * Math.min(1, Motion.much()));
            for (int s = -1; s <= 1; s += 2)
                for (int i = 0; i < 5; i++) {
                    float a = Mth.DEG_TO_RAD * Mth.lerp(out, 150 - i * 4, 38 + i * 19 + beat * (1 - i * 0.13f)), l = (1.12f - i * i * 0.035f) * (0.35f + 0.65f * out);
                    float dx = s * Mth.sin(a), dy = Mth.cos(a), dz = 0.32f + 0.05f * i, x = s * (0.1f + 0.02f * i), y = 1.24f + 0.04f - 0.07f * i, z = 0.2f;
                    float wx = dy * l * 0.34f, wy = -dx * l * 0.34f;
                    Pen.face(g, Light.FEATHER, Light.fade(Light.mix(Light.GOLD, Pen.EMBER, 0.55f), out), x + dx * l - wx, y + dy * l - wy, z + dz * l, x + dx * l + wx, y + dy * l + wy, z + dz * l, x + wx, y + wy, z, x - wx, y - wy, z);
                }
            Pen.flush(g);
        }
    }

    /** What a gesture leaves in the air, in blocks of its land. */
    private static final class Puffs {
        private final List<float[]> all = new ArrayList<>(); // x y z, and how they go; how old, how long; how turned

        void burst(float x, float y, float z, int many) {
            if (Config.EFFECTS.get() == 0) return;
            for (int i = 0; i < many && all.size() < 40; i++) {
                float a = i * 2.4f + (float) Math.random(), fast = 1 + (float) Math.random();
                all.add(new float[]{x, y, z, Mth.cos(a) * fast, 0.6f * fast, Mth.sin(a) * fast, 0, 0.9f + 0.5f * (float) Math.random(), a});
            }
        }

        void draw(Lesson l, GuiGraphics g, int cell, float size) {
            all.removeIf(p -> (p[6] += l.dt) > p[7]);
            for (var p : all) {
                for (int i = 0; i < 3; i++) p[i] += p[3 + i] * l.dt;
                p[3] *= 1 - l.dt;
                p[5] *= 1 - l.dt;
                p[4] -= 2.2f * l.dt;
                var at = l.where(p[0], p[1], p[2]);
                Pen.mark(g, at.x, at.y, size, p[8] + p[6] * 1.5f, cell, Light.fade(Light.mix(Light.PALE, Pen.EMBER, p[6]), 0.9f * (1 - p[6] / p[7])));
            }
        }
    }

    // ---- to break with the tools of the book

    private static final class Hands extends Lesson {
        private static final int NEEDED = 5, TOP = 11, LOW = 29;
        private static final ItemStack[] TOOLS = {new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_SHOVEL), new ItemStack(Items.IRON_AXE)};
        private final ItemStack[] runes = {rune(0), rune(1), rune(2), rune(3), rune(4)};
        private Plot land;
        private boolean raised;
        private int chosen, broken, aim = -1;
        private float up1, crack, swing;

        Hands() {
            super("tools", 2);
            ring = 0.45f;
            reset();
        }

        private static ItemStack rune(int i) {
            var all = new runo.book.Page[]{runo.book.Page.PLAIN, runo.book.Page.SLOPE, runo.book.Page.TRAIL, runo.book.Page.MOSS, runo.book.Page.MOUNTAIN};
            return new ItemStack(ModRegistry.PAGES.get(all[i]).get());
        }

        @Override
        void reset() {
            land = new Plot((x, z) -> x >= 2 && x <= 6 && z >= 2 && z <= 6 ? 2 + (x * 7 + z * 5) % 3 : 2);
            land.stuff = Blocks.STONE.defaultBlockState();
            for (int x = 0; x < Plot.W; x++) for (int z = 0; z < Plot.W; z++) if (land.high[x][z] > 2) land.rock(x, z, 2);
            land.storeX = 11;
            land.storeY = 6;
            land.storeZ = 9;
            raised = false;
            chosen = broken = 0;
            up1 = crack = 0;
            aim = -1;
        }

        @Override
        void scene(GuiGraphics g) {
            land.tick(dt);
            up1 += ((raised ? 1 : 0) - up1) * (1 - (float) Math.exp(-dt * 12));
            enter(g, 6.4f, Plot.W, Plot.W);
            int c = raised && inside && my > LOW + 9 ? land.at(this) : -1;
            boolean rock = c >= 0 && land.high[c / Plot.W][c % Plot.W] > 2;
            if (c != aim) crack = 0;
            aim = c;
            boolean hits = down && rock;
            swing = hits ? swing + dt : 0;
            crack = hits ? crack + dt / (chosen == 0 ? 0.32f : 1.3f) : 0; // the wrong one works as well, slowly
            if (crack >= 1) {
                crack = 0;
                land.take(c / Plot.W, c % Plot.W, null);
                Paper.play(SoundEvents.STONE_BREAK, 0.9f, 0.5f);
                touched();
                if (++broken == NEEDED && !done) finish();
            }
            land.forget(); // it does not wait for a drawing
            land.draw(g);
            if (rock) {
                int x = c / Plot.W, z = c % Plot.W, h = land.high[x][z];
                if (crack > 0) Pen.box(g, Light.CRACK, Light.fade(0x101010, 0.25f + 0.7f * crack), x - 0.01f, h - 1, z - 0.01f, x + 1.01f, h + 0.01f, z + 1.01f);
                land.brush(g, x, z, 0, Light.PALE);
            }
            leave(g);
            row(g, LOW, runes, 1 - up1, false);
            row(g, TOP, TOOLS, up1, true);
            float at = Mth.lerp(up1, LOW, TOP);
            int px = (int) (23 + 17 * (raised ? chosen : 0)), py = Math.round(at) - 9;
            frame(g, px, py, px + 18, py + 18, 0xFFC8641A);
            if (raised && inside && my > LOW + 9) over(g, () -> {
                float s = swing > 0 ? Mth.sin(swing * 14) * 28 : 0;
                item(g, TOOLS[chosen], mx + 7, my - 5, 1.1f, 12 + s);
            });
        }

        /** One of the two rows; the one that is not in use is left in the shade. */
        private static void row(GuiGraphics g, float y, ItemStack[] what, float lit, boolean five) {
            for (int i = 0; i < 5; i++) {
                place(g, 32 + 17 * i, y);
                if (i < what.length) item(g, what[i], 32 + 17 * i, y, 0.8f, 0);
            }
            g.flush();
            g.pose().pushPose();
            g.pose().translate(0, 0, 160);
            g.fill(23, (int) y - 9, 109, (int) y + 9, Light.fade(0xF0E2BC, 0.62f * (1 - lit)));
            g.pose().popPose();
        }

        @Override
        boolean press(int button) {
            return raised && button == HIT;
        }

        @Override
        boolean wheel(int by) {
            if (!raised || done) return false;
            chosen = Math.floorMod(chosen - by, TOOLS.length);
            Paper.play(Chime.TOUCH, 1, 0.5f);
            return true;
        }

        @Override
        boolean key(int key, int scan) {
            if (Keys.isToTools(key, scan)) {
                raised = !raised;
                Paper.play(Chime.TOUCH, raised ? 1.2f : 1, 0.8f);
                if (step == 0) next();
                return true;
            }
            for (int i = 0; i < TOOLS.length && raised; i++) if (struck(keys().keyHotbarSlots[i], key, scan)) {
                chosen = i;
                Paper.play(Chime.TOUCH, 1, 0.5f);
                return true;
            }
            return false;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            if (!raised) cap(g, Keys.toTools(), WIDE / 2f, 90, t, false);
            else mouse(g, 62, 62, HIT, t > 0.2f && t < 0.85f, 1);
        }
    }

    // ---- to fly

    private static final class Fly extends Lesson {
        private static final float GROUND = 2, HIGH_UP = 6.2f, X = 4.5f, Z = 4.5f, SIZE = 1.95f;
        private final Doll doll = new Doll();
        private final Puffs feathers = new Puffs();
        private Plot land;
        private float y, fast, shed;
        private boolean flies;
        private double jumped;

        Fly() {
            super("fly", 3);
            reset();
        }

        @Override
        void reset() {
            land = Plot.flat(2);
            land.grown[1][2] = Blocks.POPPY.defaultBlockState();
            land.grown[7][1] = Blocks.CORNFLOWER.defaultBlockState();
            land.grown[2][7] = land.grown[7][6] = Blocks.GRASS.defaultBlockState();
            y = GROUND;
            fast = 0;
            flies = false;
            jumped = -10;
        }

        @Override
        void scene(GuiGraphics g) {
            move();
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            land.draw(g);
            float now = (float) (Light.time() % 1000), high = y - GROUND;
            flat(g, Light.DOT, Light.fade(0x20160C, 0.6f - 0.06f * high), X, GROUND + 0.04f, Z, 1.1f + 0.12f * high);
            if (step == 1) {
                flat(g, Light.RING, Light.fade(Pen.EMBER, 0.8f + 0.2f * Light.pulse(4, 0)), X, HIGH_UP, Z, 1.5f + 0.2f * Light.pulse(4, 0));
                flat(g, Light.DOT, Light.fade(Light.GOLD, 0.45f), X, HIGH_UP, Z, 1.8f);
            }
            if (step == 2) flat(g, Light.RING, Light.fade(Pen.EMBER, 0.8f), X, GROUND + 0.06f, Z, 1.6f + 0.2f * Light.pulse(4, 0));
            Pen.flush(g);
            doll.wings += ((flies ? 1 : 0) - doll.wings) * (1 - (float) Math.exp(-dt * 9));
            doll.legs = doll.wings;
            doll.draw(g, X, y + (flies ? 0.08f * Mth.sin(now * 2.4f) : 0), Z, SIZE, -28 + (flies ? 16 * Mth.sin(now * 0.8f) : 0), Mth.clamp(fast * 0.05f, -0.15f, 0.15f) * doll.wings);
            leave(g);
            over(g, () -> feathers.draw(this, g, Light.FEATHER, 3.4f));
        }

        private void move() {
            var o = keys();
            boolean up = held(o.keyJump) >= 0, low = held(o.keyShift) >= 0;
            if (!flies) fast -= 22 * dt;
            else {
                float want = up && step > 0 ? 3.4f : low ? -3.6f : 0;
                fast += (want - fast) * (1 - (float) Math.exp(-dt * 9));
                if (Math.abs(fast) > 1) touched();
                if (fast > 1 && (shed += dt) > 0.3f) {
                    shed = 0;
                    feathers.burst(X, y + SIZE, Z, 1);
                }
            }
            y = Math.min(y + fast * dt, HIGH_UP + 0.2f);
            if (step == 1 && flies && y > HIGH_UP - 0.25f) next();
            if (y > GROUND) return;
            y = GROUND;
            if (flies && fast < 0) {
                flies = false;
                Chime.wings(Minecraft.getInstance().player, false);
                feathers.burst(X, y + 0.3f, Z, 6);
                if (step == 1) step = 0; // down again before the light: once more from the start
                if (step == 2) finish();
            }
            fast = Math.max(0, fast);
        }

        @Override
        boolean key(int key, int scan) {
            var o = keys();
            if (o.keyShift.matches(key, scan)) return true;
            if (!o.keyJump.matches(key, scan)) return false;
            if (!struck(o.keyJump, key, scan)) return true;
            if (!flies && Light.time() - jumped < 0.6) {
                flies = true;
                fast = 2.4f;
                Chime.wings(Minecraft.getInstance().player, true);
                feathers.burst(X, y + 0.6f, Z, 9);
                if (step == 0) next();
            } else if (!flies && y <= GROUND) fast = 6.2f;
            jumped = Light.time();
            return true;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            cap(g, Words.key(step == 2 ? keys().keyShift : keys().keyJump), WIDE / 2f, 92, t, step > 0);
        }
    }

    // ---- to place from afar

    private static final class Far extends Lesson {
        private static final int SHORE = 2;
        private static final BlockState WHAT = Blocks.QUARTZ_BRICKS.defaultBlockState();
        private final Doll doll = new Doll();
        private final Puffs dust = new Puffs();
        private final List<Integer> put = new ArrayList<>();
        private Plot land;
        private int last = -1;
        private double went;
        private boolean coming;

        Far() {
            super("far", 2);
            reset();
        }

        @Override
        void reset() {
            land = new Plot((x, z) -> z >= 6 ? 3 : z > SHORE ? 1 : z == 0 ? 4 + x % 4 / 2 : 3);
            for (int x = 0; x < Plot.W; x++) for (int z = SHORE + 1; z < 6; z++) land.wet[x][z] = land.soak[x][z] = true;
            land.stuff = WHAT;
            land.storeX = 4.6f;
            land.storeY = 4.6f;
            land.storeZ = 6.2f;
            put.clear();
            last = -1;
            went = -10;
            coming = false;
        }

        @Override
        void scene(GuiGraphics g) {
            boolean was = land.busy();
            land.tick(dt);
            if (was && !land.busy() && last >= 0) {
                dust.burst(coming ? land.storeX : last / Plot.W + 0.5f, coming ? land.storeY : land.high[last / Plot.W][last % Plot.W], coming ? land.storeZ : last % Plot.W + 0.5f, 6);
                if (step == 0 && !coming) next();
                else if (step == 1 && coming) finish();
            }
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            int c = inside && !land.busy() ? land.at(this) : -1;
            land.forget(); // it does not wait for a drawing
            land.draw(g);
            boolean there = c >= 0 && c % Plot.W <= SHORE;
            if (there) {
                int x = c / Plot.W, z = c % Plot.W;
                land.brush(g, x, z, 0, put.contains(c) ? CUTS : Light.GOLD);
                if (!put.contains(c)) Pen.box(g, Light.FILL, Light.fade(0x5FB4FF, 0.55f), x + 0.05f, land.high[x][z] + 0.05f, z + 0.05f, x + 0.95f, land.high[x][z] + 0.95f, z + 0.95f);
                Pen.flush(g);
            }
            float since = (float) (Light.time() - went);
            doll.arm = Motion.beat(since, 0, 0, 0.12f, 1, 0.5f, 1, 0.9f, 0) + (there ? 0.35f : 0.15f);
            doll.draw(g, 4.3f, 3, 7.2f, 1.25f, 180, 0);
            // What is in the hand.
            if (since > 0.9f || coming) Plot.block(g.pose(), g.bufferSource(), WHAT, 4.38f, 4, 5.85f, 0.42f);
            leave(g);
            if (since < 1.1f && last >= 0) over(g, () -> thread(g, since));
            over(g, () -> dust.draw(this, g, Light.GEM, 1.8f));
        }

        /** The light it goes along. */
        private void thread(GuiGraphics g, float since) {
            var a = where(land.storeX + 0.5f, land.storeY + 0.4f, land.storeZ + 0.5f);
            var b = where(last / Plot.W + 0.5f, land.high[last / Plot.W][last % Plot.W], last % Plot.W + 0.5f);
            for (int i = 0; i <= 14; i++) {
                float k = i / 14f, lit = Mth.clamp((since * 3 - k) * 4, 0, 1) * Mth.clamp((1.1f - since) * 2.5f, 0, 1);
                Pen.mark(g, Mth.lerp(k, a.x, b.x), Mth.lerp(k, a.y, b.y) - 9 * Mth.sin(k * Mth.PI), 1.3f + 0.8f * Light.pulse(7, -i * 0.6), 0, Light.GEM, Light.fade(Pen.EMBER, 0.85f * lit));
            }
        }

        @Override
        boolean press(int button) {
            if (land.busy() || button != HIT && button != USE) return false;
            int c = land.at(this);
            if (c < 0 || c % Plot.W > SHORE) return false;
            int x = c / Plot.W, z = c % Plot.W;
            if (button == USE && land.high[x][z] < Plot.MOST) {
                land.send(land.storeX, land.storeY, land.storeZ, x, z, false);
                put.add(c);
                coming = false;
            } else if (button == HIT && put.remove((Integer) c)) {
                land.take(x, z, null);
                coming = true;
            } else {
                Paper.play(Chime.REFUSE, 1, 0.6f);
                return false;
            }
            last = c;
            went = Light.time();
            Chime.far(coming, null);
            return false;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            int x = step == 1 && !put.isEmpty() ? put.get(0) / Plot.W : 5, z = step == 1 && !put.isEmpty() ? put.get(0) % Plot.W : 1;
            var p = where(x + 0.5f, land.high[x][z], z + 0.5f);
            mouse(g, p.x + 5, p.y + 8, step == 0 ? USE : HIT, t % 0.5f > 0.25f, 1);
        }
    }

    // ---- the same work, faster

    private static final class Faster extends Lesson {
        private static final int EACH = Rack.GLASSES, X0 = 14;
        private static final BlockState FLOOR = Blocks.STONE_BRICKS.defaultBlockState();
        private final Thing first = glass(16, 88, 3), second = glass(101, 88, 4);
        private Plot land;
        private double rests;
        private boolean clears;
        /** The number, on its way to where it should be. */
        private double told;

        Faster() {
            super("faster", 2);
            ring = 0.6f;
            things.addAll(List.of(first, second));
            reset();
        }

        private static Thing glass(float x, float y, int slot) {
            return new Thing(new ItemStack(ModRegistry.HOURGLASS.get()), x, y, X0 + 9 + 18 * slot, 20);
        }

        @Override
        void reset() {
            for (var t : things) {
                t.there = false;
                t.x = t.homeX;
                t.y = t.homeY;
            }
            land = Plot.flat(2);
            land.stuff = FLOOR;
            land.storeX = 9;
            land.storeY = 7;
            land.storeZ = -1;
            land.quiet = true;
            clears = false;
            told = pace(0);
            lay();
        }

        private void lay() {
            for (int x = 1; x < 8; x++) for (int z = 1; z < 8; z++) land.want[x][z] = 3;
            land.work();
        }

        /** Blocks a second with that many of them, as in the first grimoire. */
        private static double pace(int glasses) {
            return Config.PLACING[0].get() * Config.haste(glasses);
        }

        private int glasses() {
            return (first.there ? EACH : 0) + (second.there ? EACH : 0);
        }

        @Override
        void scene(GuiGraphics g) {
            double now = Light.time(), speed = pace(glasses());
            land.rate = clears ? 400 : (float) (9 * speed / pace(0));
            land.tick(dt);
            if (land.busy()) rests = now;
            else if (now - rests > (clears ? 0.25 : 0.8)) { // it is seen whole for a moment, and then it begins again
                clears = !clears;
                if (clears) {
                    land.quiet = true;
                    land.undo();
                } else lay();
            }
            enter(g, 5.4f, Plot.W, Plot.W);
            land.draw(g);
            leave(g);
            var font = Minecraft.getInstance().font;
            told += (speed - told) * (1 - Math.exp(-dt * 5));
            var said = Math.round(told) + "/s";
            boolean runs = Math.abs(speed - told) > 0.5;
            item(g, first.item, WIDE - 8 - font.width(said), 5, 0.6f, 0);
            g.drawString(font, said, WIDE - 1 - font.width(said), 1, runs ? 0xFF000000 | Pen.AMBER : glasses() > 0 ? Reading.RUST : Reading.FAINT, false);
            for (int i = 0; i < 5; i++) place(g, X0 + 9 + 18 * i, 20);
            var tools = List.of(new ItemStack(Items.IRON_PICKAXE), new ItemStack(Items.IRON_SHOVEL), new ItemStack(Items.IRON_AXE));
            for (int i = 0; i < 3; i++) item(g, tools.get(i), X0 + 9 + 18 * i, 20, 1, 0);
            over(g, () -> {
                drawThings(g, done ? null : first.there ? second : second.there ? first : first);
                g.pose().translate(0, 0, 160);
                for (var t : things) g.drawString(font, String.valueOf(EACH), (int) t.x + 3, (int) t.y + 1, 0xFFFFFFFF, true);
            });
        }

        @Override
        void arrived(Thing t) {
            Paper.play(ModRegistry.SOUND_STAKE.get(), first.there && second.there ? 1.5f : 1.3f, 0.7f);
            land.quiet = false; // this once it can be heard
            if (first.there && second.there) finish();
            else next();
        }

        @Override
        boolean press(int button) {
            return !first.there && take(first) || !second.there && take(second);
        }

        @Override
        void release() {
            put();
        }

        @Override
        void hint(GuiGraphics g, float t) {
            showTaking(g, first.there ? second : first, t);
        }
    }

    // ---- one work after the other

    private static final class Queue extends Lesson {
        private static final int[][] HILLS = {{2, 6}, {6, 2}};
        private Plot land;
        private boolean second;

        Queue() {
            super("queue", 4);
            reset();
        }

        @Override
        void reset() {
            land = new Plot((x, z) -> {
                double d = Math.min(Math.hypot(x - 2, z - 6), Math.hypot(x - 6, z - 2));
                return d < 2.6 ? 2 + (int) Math.round(3.6 * Math.cos(d / 2.6 * Math.PI / 2)) : 2;
            });
            land.storeX = 4;
            land.storeY = 9;
            land.storeZ = 4;
            second = false;
            Plot.around(2, 6, 2.6f, (x, z) -> land.want[x][z] = 2);
        }

        private int left(int hill) {
            int[] n = {0};
            Plot.around(HILLS[hill][0], HILLS[hill][1], 2.6f, (x, z) -> n[0] += Math.max(0, land.high[x][z] - 2));
            return n[0];
        }

        /** Most of it is enough: what is left of the hill comes along. */
        private boolean drawn() {
            int[] n = new int[2];
            Plot.around(HILLS[1][0], HILLS[1][1], 2.6f, (x, z) -> {
                if (land.high[x][z] > 2) n[land.later[x][z] == 2 ? 1 : 0]++;
            });
            if (n[1] < 4 * n[0]) return false;
            Plot.around(HILLS[1][0], HILLS[1][1], 2.6f, (x, z) -> land.later[x][z] = 2);
            return true;
        }

        @Override
        void scene(GuiGraphics g) {
            // The first one does not end before there is something behind it: then there would be no queue.
            int more = left(0);
            land.rate = step == 3 ? 15 : more > 14 ? 5 : more > 5 ? 0.6f : more > 1 ? 0.2f : 0;
            land.tick(dt);
            if (step == 3 && !land.busy()) {
                if (!second) {
                    Paper.play(ModRegistry.SOUND_FINISH.get(), 1, 0.5f);
                    second = true;
                    land.want = land.later;
                    land.later = null;
                    land.work();
                } else {
                    Paper.play(ModRegistry.SOUND_FINISH.get(), 1.12f, 0.6f);
                    finish();
                }
            }
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            int c = step == 1 && inside ? land.at(this) : -1;
            if (c >= 0 && down) sweep(c / Plot.W, c % Plot.W);
            land.draw(g);
            if (c >= 0) land.brush(g, c / Plot.W, c % Plot.W, 1.3f, Light.GOLD);
            var a = where(2.5f, 6.4f, 6.5f);
            var b = where(6.5f, 6.4f, 2.5f);
            var p = where(land.storeX + 0.5f, land.storeY, land.storeZ + 0.5f);
            leave(g);
            float now = (float) (Light.time() % 1000);
            book(g, 0, p.x, 13 + 1.5f * Mth.sin(now * 1.7f), 46 * up, 1, 0.3f + (land.busy() ? 0.5f : 0.1f), land.busy() ? now * 1.3f % 1 : 0);
            over(g, () -> {
                if (step > 0 && !second && !done) label(g, "1", a.x, a.y + 2 * Light.pulse(3, 0), Reading.RUST);
                if (step == 3) label(g, second ? "1" : "2", b.x, b.y + (second ? 2 * Light.pulse(3, 0) : 0), second ? Reading.RUST : Reading.FAINT);
            });
        }

        private void sweep(int cx, int cz) {
            if (land.later == null) land.later = Plot.copy(land.want);
            boolean[] any = {false};
            Plot.around(cx, cz, 1.3f, (x, z) -> {
                if (Math.hypot(x - HILLS[1][0], z - HILLS[1][1]) > 3 || land.later[x][z] == 2) return;
                land.later[x][z] = 2;
                any[0] = true;
            });
            if (any[0]) Chime.stroke(runo.book.Page.PLAIN, true, 0.35f);
            if (drawn()) next();
        }

        @Override
        boolean press(int button) {
            return step == 1 && button == USE;
        }

        @Override
        boolean key(int key, int scan) {
            if (!struck(Keys.EXECUTE, key, scan) || step != 0 && step != 2) return false;
            if (step == 0) land.work();
            Paper.play(ModRegistry.SOUND_START.get(), step == 0 ? 1 : 1.12f, 0.8f);
            next();
            return true;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            if (step == 1) {
                var a = where(5, 4, 1);
                var b = where(7.5f, 4, 4);
                sweep(g, t, USE, a.x, a.y + 6, b.x, b.y + 6);
            } else if (step != 3) cap(g, Words.key(Keys.EXECUTE), WIDE / 2f, 91, t, false);
        }
    }

    // ---- another block in what is already drawn

    private static final class Change extends Lesson {
        private static final Block[] WITH = {Blocks.BRICKS, Blocks.STONE_BRICKS, Blocks.OAK_PLANKS}, STEPS = {Blocks.BRICK_STAIRS, Blocks.STONE_BRICK_STAIRS, Blocks.OAK_STAIRS}, HALVES = {Blocks.BRICK_SLAB, Blocks.STONE_BRICK_SLAB, Blocks.OAK_SLAB};
        private static final int[] HAS = {0, 64, 3};
        private static final int NEEDS = 14, ROW = 80, WALL = 3;
        private Plot land;
        private int now, before;
        private float out;
        private boolean open;
        private double changed;

        Change() {
            super("blocks", 2);
            reset();
        }

        @Override
        void reset() {
            land = Plot.flat(2);
            for (int x = 1; x < 8; x++) land.want[x][WALL] = 4;
            now = before = 0;
            out = 0;
            open = false;
            changed = -10;
        }

        @Override
        void scene(GuiGraphics g) {
            float since = (float) (Light.time() - changed);
            out += ((open ? 1 : 0) - out) * (1 - (float) Math.exp(-dt * 10));
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            // What each piece of light is going to be, seen inside it. The change runs along the wall.
            // Along its top are the other shapes of the same thing, and they go with it.
            for (int x = 1; x < 8; x++) for (int y = 2; y < 5; y++) {
                float k = Mth.clamp((since - x * 0.07f - (y == 4 ? 0.12f : 0)) * 5, 0, 1);
                int is = k < 0.5f ? before : now;
                var s = y < 4 ? WITH[is].defaultBlockState() : x == 1 || x == 7 ? STEPS[is].defaultBlockState().setValue(StairBlock.FACING, x == 1 ? Direction.EAST : Direction.WEST) : HALVES[is].defaultBlockState();
                Plot.block(g.pose(), g.bufferSource(), s, x, y, WALL, (y < 4 ? 0.72f : 0.86f) * Math.max(0.1f, Math.abs(1 - 2 * k)));
            }
            land.draw(g);
            leave(g);
            var font = Minecraft.getInstance().font;
            if (now == 0) { // it is not enough
                var s = HAS[0] + " / " + NEEDS;
                item(g, new ItemStack(WITH[0]), WIDE / 2f - 20, 14, 0.9f, 0);
                g.drawString(font, s, WIDE / 2 - 8, 10, 0xFFB03020, false);
            }
            if (out < 0.02f) return;
            over(g, () -> {
                g.pose().translate(0, 30 * (1 - out), 0);
                g.fill(8, ROW - 14, WIDE - 8, ROW + 18, Light.fade(0xF6E8C4, 0.94f * out));
                frame(g, 8, ROW - 14, WIDE - 8, ROW + 18, Light.fade(0x7D3A22, 0.7f * out));
                for (int i = 0; i < WITH.length; i++) {
                    float x = 26 + 32.5f * i;
                    boolean over = Math.hypot(mx - x, my - ROW) < 14, enough = HAS[i] >= NEEDS;
                    if (i == now) frame(g, (int) x - 10, ROW - 11, (int) x + 10, ROW + 9, 0xFFC8641A);
                    item(g, new ItemStack(WITH[i]), x, ROW - 1, over ? 1.12f : 1, 0);
                    g.pose().pushPose();
                    g.pose().translate(0, 0, 160);
                    var n = String.valueOf(HAS[i]);
                    g.drawString(font, n, (int) x - font.width(n) / 2, ROW + 9, enough ? 0xFF3F7A2A : 0xFFB03020, false);
                    g.pose().popPose();
                }
            });
        }

        @Override
        boolean press(int button) {
            if (!open || button != HIT) return false;
            for (int i = 0; i < WITH.length; i++) if (Math.hypot(mx - 26 - 32.5f * i, my - ROW) < 14 && i != now) {
                if (HAS[i] < NEEDS) {
                    Paper.play(Chime.REFUSE, 1, 0.7f);
                    return false;
                }
                turn(i);
                if (step == 1) finish();
            }
            return false;
        }

        private void turn(int to) {
            before = now;
            now = to;
            changed = Light.time();
            Chime.stroke(runo.book.Page.MOSS, false, 0.7f);
        }

        @Override
        boolean key(int key, int scan) {
            if (struck(Keys.BLOCKS, key, scan)) {
                open = !open;
                Paper.play(ModRegistry.SOUND_PAGE.get(), 1.1f, 0.6f);
                if (step == 0) next();
                return true;
            }
            if (now != 0 && struck(Keys.UNDO, key, scan)) {
                turn(0);
                return true;
            }
            return false;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            if (!open) cap(g, Words.key(Keys.BLOCKS), WIDE / 2f, 90, t, false);
            else mouse(g, 64, ROW + 7, HIT, t % 0.5f > 0.25f, 1);
        }
    }

    // ---- a road with a cut of one's own

    private static final class Road extends Lesson {
        private static final int HALF = 2, TALL = 3, CELL = 10, X0 = 6, Y0 = 2;
        private static final Block[] WITH = {Blocks.STONE_BRICKS, Blocks.SPRUCE_FENCE, Blocks.LANTERN};
        private static final int PX = 72, STEP = 18;

        private record Bit(int x, int up, int z, BlockState what) {}

        /** What is in each place of the cut, from the middle to one side: the other is the same. */
        private final int[][] cut = new int[HALF + 1][TALL];
        private final BlockState[][][] built = new BlockState[Plot.W][TALL][Plot.W];
        private final double[][][] since = new double[Plot.W][TALL][Plot.W];
        private final List<Bit> coming = new ArrayList<>();
        private Plot land;
        private int chosen, brush, start = -1, aim = -1;
        private float clock;
        private boolean made;

        Road() {
            super("molds", 3);
            ring = 0.6f;
            reset();
        }

        @Override
        void reset() {
            for (var c : cut) java.util.Arrays.fill(c, -1);
            chosen = 0;
            clear();
        }

        private void clear() {
            land = Plot.flat(2);
            for (var a : built) for (var b : a) java.util.Arrays.fill(b, null);
            coming.clear();
            start = aim = -1;
            brush = -1;
            made = false;
        }

        // ---- the cut

        private int side() {
            return Mth.floor((mx - X0) / CELL) - HALF;
        }

        private int row() {
            return TALL - 1 - Mth.floor((my - Y0) / CELL);
        }

        private boolean onCut() {
            return Math.abs(side()) <= HALF && row() >= 0 && row() < TALL;
        }

        private boolean wanted(int side, int up) {
            return step == 0 ? up == 0 && cut[Math.abs(side)][0] < 0 : step == 1 && chosen == 1 && up == 1 && Math.abs(side) == HALF;
        }

        private void paint(boolean off) {
            if (!onCut()) return;
            int s = Math.abs(side()), u = row(), to = off ? -1 : chosen;
            if (cut[s][u] == to) return;
            cut[s][u] = to;
            Chime.stroke(runo.book.Page.MOSS, off, 0.35f);
            touched();
            boolean floor = true;
            for (var c : cut) floor &= c[0] >= 0;
            if (step == 0 && floor || step == 1 && cut[HALF][1] >= 0) next();
        }

        private void drawCut(GuiGraphics g) {
            int x1 = X0 + (2 * HALF + 1) * CELL, y1 = Y0 + TALL * CELL, floor = y1 - CELL;
            g.fill(X0 - 1, Y0 - 1, x1 + 1, y1 + 1, 0x90704A2C);
            g.fill(X0, Y0, x1, floor, 0xFFDCE6E4);
            g.fill(X0, floor, x1, y1, 0xFFC8B183);
            for (int i = 1; i < 2 * HALF + 1; i++) g.fill(X0 + i * CELL, Y0, X0 + i * CELL + 1, y1, 0x18402A18);
            for (int j = 1; j < TALL; j++) g.fill(X0, Y0 + j * CELL, x1, Y0 + j * CELL + 1, 0x18402A18);
            for (int s = -HALF; s <= HALF; s++) for (int u = 0; u < TALL; u++) {
                int x = X0 + (s + HALF) * CELL, y = Y0 + (TALL - 1 - u) * CELL, what = cut[Math.abs(s)][u];
                if (what >= 0) item(g, new ItemStack(WITH[what]), x + CELL / 2f, y + CELL / 2f, 0.62f, 0);
                else if (wanted(s, u)) g.fill(x + 1, y + 1, x + CELL, y + CELL, Light.fade(Pen.EMBER, 0.35f + 0.3f * Light.pulse(4, 0)));
            }
            for (int i = 0; i < WITH.length; i++) {
                float x = PX + STEP * i;
                place(g, x, 17);
                item(g, new ItemStack(WITH[i]), x, 17, 0.95f, 0);
            }
            over(g, () -> {
                int x = PX + STEP * chosen;
                g.pose().translate(0, 0, 30);
                frame(g, x - 9, 8, x + 9, 26, 0xFFC8641A);
                if (step == 1 && chosen != 1) Pen.mark(g, PX + STEP, 17, 13 + 2 * Light.pulse(4, 0), 0, Light.RING, Light.fade(Pen.EMBER, 0.95f));
                if (!onCut()) return;
                for (int s : side() == 0 ? new int[]{0} : new int[]{side(), -side()}) {
                    int cx = X0 + (s + HALF) * CELL, cy = Y0 + (TALL - 1 - row()) * CELL;
                    frame(g, cx, cy, cx + CELL + 1, cy + CELL + 1, s == side() ? 0xFFB5661A : 0x90B5661A);
                }
            });
        }

        // ---- the land

        /** Whether that is a way from one end to the other, and which way it goes: along the first of the two, or along the other. */
        private boolean whole() {
            return start >= 0 && aim >= 0 && Math.max(Math.abs(aim / Plot.W - start / Plot.W), Math.abs(aim % Plot.W - start % Plot.W)) >= 5;
        }

        /** Slice after slice, from where it began to where the hand is. */
        private List<Bit> cast() {
            var out = new ArrayList<Bit>();
            int x0 = start / Plot.W, z0 = start % Plot.W, dx = aim / Plot.W - x0, dz = aim % Plot.W - z0;
            boolean along = Math.abs(dx) >= Math.abs(dz);
            int from = along ? x0 : z0, to = along ? x0 + dx : z0 + dz, mid = Mth.clamp(along ? z0 : x0, HALF, Plot.W - 1 - HALF);
            for (int i = from; ; i += Integer.signum(to - from)) {
                for (int u = 0; u < TALL; u++) for (int s = -HALF; s <= HALF; s++) {
                    int what = cut[Math.abs(s)][u];
                    if (what < 0) continue;
                    var b = WITH[what].defaultBlockState();
                    if (what == 1) { // each holds on to the one before it and the one after it
                        boolean less = i != Math.min(from, to), more = i != Math.max(from, to);
                        b = b.setValue(along ? CrossCollisionBlock.WEST : CrossCollisionBlock.NORTH, less).setValue(along ? CrossCollisionBlock.EAST : CrossCollisionBlock.SOUTH, more);
                    }
                    out.add(along ? new Bit(i, u, mid + s, b) : new Bit(mid + s, u, i, b));
                }
                if (i == to) return out;
            }
        }

        private void build() {
            for (clock = Math.min(3, clock + dt * 26); clock >= 1 && !coming.isEmpty(); clock--) {
                var b = coming.remove(0);
                if (b.up == 0) land.skin[b.x][b.z] = b.what;
                else {
                    built[b.x][b.up][b.z] = b.what;
                    since[b.x][b.up][b.z] = Light.time();
                }
                if (coming.size() % 3 == 0) Paper.play(SoundEvents.STONE_PLACE, 0.9f + 0.2f * (float) Math.random(), 0.3f);
                touched();
            }
            if (!coming.isEmpty() || !made) return;
            made = false;
            Paper.play(ModRegistry.SOUND_FINISH.get(), 1, 0.6f);
            finish();
        }

        @Override
        void scene(GuiGraphics g) {
            build();
            if (down && brush >= 0) paint(brush == USE);
            enter(g, 5.8f, Plot.W, Plot.W);
            int c = step >= 2 && inside && my > Y0 + TALL * CELL + 2 ? land.at(this) : -1;
            if (down && brush < 0 && start >= 0 && c >= 0) aim = c;
            land.draw(g);
            double now = Light.time();
            for (int x = 0; x < Plot.W; x++) for (int u = 1; u < TALL; u++) for (int z = 0; z < Plot.W; z++) if (built[x][u][z] != null) {
                float k = Mth.clamp((float) (now - since[x][u][z]) * 6, 0, 1);
                Plot.block(g.pose(), g.bufferSource(), built[x][u][z], x, 1 + u + 1.5f * (1 - k) * (1 - k), z, 0.4f + 0.6f * k);
            }
            g.flush();
            if (start >= 0 && coming.isEmpty() && whole()) {
                for (var b : cast()) if (b.up == 0) flat(g, Light.FILL, Light.fade(Light.GREEN, 0.75f), b.x + 0.5f, 2.05f, b.z + 0.5f, 0.5f);
                else Pen.box(g, Light.FILL, Light.fade(0x5FB4FF, 0.6f), b.x + 0.2f, 1 + b.up + 0.05f, b.z + 0.2f, b.x + 0.8f, 1.9f + b.up, b.z + 0.8f);
                Pen.flush(g);
            } else if (c >= 0) land.brush(g, c / Plot.W, c % Plot.W, 0, Light.GOLD);
            if (step == 2 && start < 0 && coming.isEmpty()) {
                float half = 0.9f + 0.2f * Light.pulse(4, 0);
                flat(g, Light.RING, Light.fade(Pen.EMBER, 0.95f), 4.5f, 2.08f, 7.9f, half);
                flat(g, Light.RING, Light.fade(Pen.EMBER, 0.6f), 4.5f, 2.08f, 1.1f, half);
                Pen.flush(g);
            }
            leave(g);
            drawCut(g);
        }

        @Override
        boolean press(int button) {
            if (button != HIT && button != USE) return false;
            if (onCut()) {
                brush = button;
                paint(button == USE);
                return true;
            }
            for (int i = 0; i < WITH.length; i++) if (Math.abs(mx - PX - STEP * i) < 9 && Math.abs(my - 17) < 10) {
                chosen = i;
                Paper.play(Chime.TOUCH, 1, 0.6f);
                return false;
            }
            int c = step >= 2 && button == USE && coming.isEmpty() ? land.at(this) : -1;
            if (c < 0) return false;
            if (done) clear();
            start = aim = c;
            Paper.play(ModRegistry.SOUND_STAKE.get(), 1.2f, 0.6f);
            return true;
        }

        @Override
        void release() {
            if (brush < 0 && whole()) {
                coming.addAll(cast());
                made = true;
                clock = 0;
                Paper.play(ModRegistry.SOUND_START.get(), 1, 0.7f);
            }
            brush = start = aim = -1;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            float y = Y0 + TALL * CELL - 1;
            if (step == 0) sweep(g, t, HIT, X0 + 28, y + 3, X0 + 48, y + 3);
            else if (step == 1 && chosen != 1) mouse(g, PX + STEP + 5, 26, HIT, t % 0.5f > 0.25f, 1);
            else if (step == 1) mouse(g, X0 + 4.5f * CELL + 5, Y0 + 1.5f * CELL + 9, HIT, t % 0.5f > 0.25f, 1);
            else if (coming.isEmpty()) {
                var a = where(4.5f, 2, 7.9f);
                var b = where(4.5f, 2, 1.1f);
                sweep(g, t, USE, a.x + 4, a.y + 6, b.x + 4, b.y + 6);
            }
        }
    }
}
