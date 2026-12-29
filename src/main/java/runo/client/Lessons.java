package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.book.Page;
import runo.registry.ModRegistry;

import java.util.List;

/** The seven first steps, each to be done on its leaf before it is done in the world. */
final class Lessons {
    private Lessons() {}

    @Nullable
    static Lesson of(String id) {
        return switch (id) {
            case "start" -> new Start();
            case "shard" -> new Shard();
            case "book" -> new Wake();
            case "rune" -> new Runes();
            case "energy" -> new Energy();
            case "draw" -> new Draw();
            case "work" -> new Work();
            default -> Field.of(id);
        };
    }

    static boolean is(net.minecraft.client.KeyMapping k, int key, int scan) {
        return k.matches(key, scan);
    }

    static ItemStack shard() {
        return new ItemStack(ModRegistry.SHARD.get());
    }

    // ---- 1: a hill that goes away when it is touched

    private static final class Start extends Lesson {
        private Plot land;
        private float built;
        private double moved;

        Start() {
            super("start", 1);
            reset();
        }

        @Override
        void reset() {
            land = Plot.hill();
            built = 0;
        }

        @Override
        void scene(GuiGraphics g) {
            land.tick(dt);
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            int c = done || !inside || up < 0.95f ? -1 : land.at(this);
            if (c >= 0) sweep(c / Plot.W, c % Plot.W);
            land.forget(); // it does not wait for a drawing
            land.draw(g);
            if (c >= 0) land.brush(g, c / Plot.W, c % Plot.W, 1.3f, Light.GOLD);
            if (!done && !land.busy() && level()) finish();
            if (done) {
                built = Math.min(1, built + dt * 0.75f);
                Plot.house(g, 3, 2, 3, built, 0);
                if (built > 0.6f) land.grown[1][6] = Blocks.POPPY.defaultBlockState();
                if (built > 0.75f) land.grown[7][7] = Blocks.CORNFLOWER.defaultBlockState();
                if (built > 0.9f) land.grown[7][1] = Blocks.OAK_SAPLING.defaultBlockState();
            }
            leave(g);
        }

        private boolean level() {
            for (var row : land.high) for (int h : row) if (h != 2) return false;
            return true;
        }

        /** What stands out goes to where it is missing, or flies away. */
        private void sweep(int cx, int cz) {
            var flat = Plot.flat(2).high;
            if (Light.time() - moved < 0.035) return;
            int[] best = {-1, -1, 2};
            Plot.around(cx, cz, 1.6f, (x, z) -> {
                if (land.high[x][z] > best[2]) {
                    best[0] = x;
                    best[1] = z;
                    best[2] = land.high[x][z];
                }
            });
            if (best[0] < 0) return;
            moved = Light.time();
            touched();
            land.take(best[0], best[1], land.missing(flat));
        }

        @Override
        void hint(GuiGraphics g, float t) {
            sweep(g, t, NONE, 34, 44, 86, 50);
        }
    }

    // ---- 2: a geode, cut open

    private static final class Shard extends Lesson {
        private static final float SIZE = 10.6f;
        private static final int WX = 7, WZ = 6, DIM = LightTexture.pack(9, 2);
        private static final BlockState[] STAGE = {Blocks.SMALL_AMETHYST_BUD.defaultBlockState(), Blocks.MEDIUM_AMETHYST_BUD.defaultBlockState(), Blocks.LARGE_AMETHYST_BUD.defaultBlockState(), Blocks.AMETHYST_CLUSTER.defaultBlockState()};
        /** Where each crystal is, and how grown at first. */
        private static final int[][] CRYSTALS = {{2, 2, 0}, {4, 2, 3}, {6, 2, 1}, {2, 4, 3}, {4, 4, 2}, {6, 4, 3}, {3, 3, 1}, {5, 5, 3}};
        private final float[] grown = new float[CRYSTALS.length];
        private final double[] broken = new double[CRYSTALS.length];
        private int full;
        private double found, kept;
        private float x, y;

        Shard() {
            super("shard", 2);
            reset();
        }

        @Override
        void reset() {
            for (int i = 0; i < grown.length; i++) {
                grown[i] = CRYSTALS[i][2];
                broken[i] = -10;
            }
            full = 0;
            found = kept = -10;
        }

        /** How thick the shell of the geode is there: dark outside, white, and then the crystal. */
        private static void rock(GuiGraphics g, int x, int z) {
            int d = Math.min(x, z), h = d == 0 ? 4 : d == 1 ? 3 : 1;
            boolean crystal = false;
            for (var c : CRYSTALS) crystal |= c[0] == x && c[1] == z;
            var s = (d == 0 ? Blocks.SMOOTH_BASALT : d == 1 ? Blocks.CALCITE : crystal ? Blocks.BUDDING_AMETHYST : Blocks.AMETHYST_BLOCK).defaultBlockState();
            for (int y = 0; y < h; y++) Plot.block(g.pose(), g.bufferSource(), s, x, y, z, 1, d > 1 ? DIM : LightTexture.FULL_BRIGHT);
        }

        @Override
        void scene(GuiGraphics g) {
            double now = Light.time();
            enter(g, SIZE, WX, WZ);
            for (int x = 0; x < WX; x++) for (int z = 0; z < WZ; z++) rock(g, x, z);
            int over = step == 0 && inside ? crystal() : -1;
            // They have a light of their own, and the floor does not.
            g.flush();
            com.mojang.blaze3d.systems.RenderSystem.setShaderLights(new org.joml.Vector3f(-0.6f, -0.1f, 0.8f), new org.joml.Vector3f(0.6f, -0.1f, 0.8f));
            for (int i = 0; i < CRYSTALS.length; i++) {
                float gone = (float) (now - broken[i]);
                if (gone < 1.4f) continue;
                // They grow again, a little at a time, because the block under them was left alone.
                if (broken[i] > 0 && grown[i] < 3) grown[i] = Math.min(3, grown[i] + dt * 0.45f);
                float shake = over == i ? 0.05f * Mth.sin((float) now * 40) : 0;
                // Turned so that both of its blades can be seen, and a little larger than it is.
                float size = (0.8f + 0.6f * Math.min(1, (gone - 1.4f) * 3)) * (grown[i] >= 3 ? 1.12f : 1);
                g.pose().pushPose();
                g.pose().translate(CRYSTALS[i][0] + 0.5f + shake, 1, CRYSTALS[i][1] + 0.5f);
                g.pose().mulPose(com.mojang.math.Axis.YP.rotationDegrees(32));
                g.pose().scale(size, size, size);
                Plot.block(g.pose(), g.bufferSource(), STAGE[(int) grown[i]], -0.5f, 0, -0.5f, 1);
                g.pose().popPose();
            }
            leave(g);
            g.pose().pushPose();
            g.pose().translate(0, 0, 130);
            if (over >= 0) {
                var p = where(CRYSTALS[over][0] + 0.5f, 1.4f, CRYSTALS[over][1] + 0.5f);
                Pen.mark(g, p.x, p.y, 8, 0, Light.RING, Light.fade(grown[over] >= 3 ? Light.GOLD : 0xD9B8FF, 0.95f));
            }
            for (int i = 0; i < CRYSTALS.length; i++) {
                float t = (float) (now - broken[i]) / 0.55f;
                if (t < 0 || t > 1) continue;
                var p = where(CRYSTALS[i][0] + 0.5f, 1.3f, CRYSTALS[i][1] + 0.5f);
                for (int k = 0; k < 9; k++) {
                    float a = k * 2.4f;
                    Pen.mark(g, p.x + Mth.cos(a) * 17 * t, p.y + Mth.sin(a) * 9 * t - 14 * t + 22 * t * t, 3 * (1 - t), a + t * 6, Light.GEM, Light.fade(0xB47BEA, 1 - t));
                }
            }
            if (step > 0) lump(g, (float) (now - found), (float) (now - kept));
            Pen.flush(g);
            g.pose().popPose();
        }

        /** The shard: out of the crystal, in the air, and then in the pocket. */
        private void lump(GuiGraphics g, float since, float after) {
            float k = Motion.ease(since / 0.9f), px = Mth.lerp(k, x, WIDE / 2f), py = Mth.lerp(k, y, 42) - 16 * Mth.sin(k * Mth.PI) + 2 * Mth.sin(since * 2.4f), size = 1 + 1.3f * k, a = 1;
            if (done) {
                float d = Motion.ease(after / 0.7f);
                px = Mth.lerp(d, px, WIDE / 2f);
                py = Mth.lerp(d, py, 84);
                size *= 1 - 0.45f * d;
            }
            for (int i = 0; i < 8; i++) Pen.mark(g, px, py, 26 * k + 3 * Mth.sin(since * 3 + i), 1.6f, since * 0.5f + i * Mth.PI / 8, Light.BEAM, Light.fade(Pen.EMBER, 0.35f * a));
            Pen.mark(g, px, py, 20 * k, 0, Light.DOT, Light.fade(0xFFE7A8, 0.8f));
            Pen.flush(g);
            item(g, shard(), px, py, size, 8 * Mth.sin(since * 1.7f));
        }

        private int crystal() {
            int best = -1;
            double near = 11;
            for (int i = 0; i < CRYSTALS.length; i++) {
                if (Light.time() - broken[i] < 1.6) continue;
                var p = where(CRYSTALS[i][0] + 0.5f, 1.35f, CRYSTALS[i][1] + 0.5f);
                double d = Math.hypot(p.x - mx, p.y - my);
                if (d < near) {
                    near = d;
                    best = i;
                }
            }
            return best;
        }

        @Override
        boolean press(int button) {
            if (step == 1 && Light.time() - found > 0.6) {
                kept = Light.time();
                Paper.play(SoundEvents.ITEM_PICKUP, 1.2f, 0.6f);
                finish();
                return false;
            }
            int i = step == 0 ? crystal() : -1;
            if (i < 0) return false;
            boolean ripe = grown[i] >= 3;
            broken[i] = Light.time();
            grown[i] = 0;
            Paper.play(ripe ? SoundEvents.AMETHYST_CLUSTER_BREAK : SoundEvents.SMALL_AMETHYST_BUD_BREAK, 1, 0.9f);
            if (!ripe) aside("runo.lesson.shard.small");
            else if (++full < 2) aside("runo.lesson.shard.none");
            else {
                var p = where(CRYSTALS[i][0] + 0.5f, 1.4f, CRYSTALS[i][1] + 0.5f);
                x = p.x;
                y = p.y;
                found = Light.time();
                Paper.play(ModRegistry.SOUND_GEODE.get(), 1, 0.9f);
                next();
            }
            return false;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            if (step == 1) {
                sweep(g, t, HIT, WIDE / 2f + 26, 66, WIDE / 2f + 4, 48);
                return;
            }
            for (int i = 0; i < CRYSTALS.length; i++)
                if (grown[i] >= 3 && Light.time() - broken[i] > 2) {
                    var p = where(CRYSTALS[i][0] + 0.5f, 1.2f, CRYSTALS[i][1] + 0.5f);
                    sweep(g, t, HIT, p.x + 14 * (1 - Motion.beat(t, 0, 0, 0.16f, 1)), p.y + 8, p.x, p.y + 8);
                    return;
                }
        }
    }

    // ---- 3: the shard and the book

    private static final class Wake extends Lesson {
        private final Thing shard = new Thing(shard(), 96, 74, 50, 50);
        private float open, float_;
        private double woke, turned;
        private boolean wantOpen;

        Wake() {
            super("book", 4);
            things.add(shard);
            reset();
        }

        @Override
        void reset() {
            shard.there = false;
            shard.x = shard.homeX;
            shard.y = shard.homeY;
            open = float_ = 0;
            woke = turned = -10;
            wantOpen = false;
        }

        @Override
        void scene(GuiGraphics g) {
            double now = Light.time();
            float since = (float) (now - woke), flash = Mth.clamp(1 - since / 0.8f, 0, 1);
            open += ((wantOpen ? 1 : 0) - open) * (1 - (float) Math.exp(-dt * 7));
            float_ += ((step >= 2 ? 1 : 0) - float_) * (1 - (float) Math.exp(-dt * 5));
            var flips = new float[5];
            float page = (float) (now - turned);
            if (page < 1.3f) for (int i = 0; i < 5; i++) flips[i] = Mth.clamp((page - 0.18f - i * 0.1f) / 0.55f, 0, 1);
            float x = 50 + 8 * open, y = 52 - 3 * float_ + 2.2f * float_ * Mth.sin((float) now * 1.7f), size = (104 + 6 * open + 14 * flash) * Math.max(0.05f, up);
            if (flash > 0) for (int i = 0; i < 10; i++) Pen.mark(g, x, y, 20 + 60 * (1 - flash), 2.6f, i * Mth.PI / 10 + (float) now, Light.BEAM, Light.fade(Pen.EMBER, flash));
            if (float_ > 0.1f) Pen.mark(g, x, 90, 30 - 3 * Mth.sin((float) now * 1.7f), 6, 0, Light.DOT, Light.fade(0x2A170C, 0.35f * float_));
            Pen.flush(g);
            book(g, step == 0 ? BookModel.PRIMER : 0, x, y, size, open, 0.35f + 0.2f * Light.pulse(2, 0) + flash, flips);
            g.pose().pushPose();
            g.pose().translate(0, 0, 130);
            if (step == 0) drawThings(g, shard);
            if (flash > 0) {
                Pen.mark(g, x, y, 24 + 56 * (1 - flash), 0, Light.RING, Light.fade(Pen.AMBER, flash));
                Pen.mark(g, x, y, 50 * flash, 0, Light.DOT, Light.fade(0xFFF3D0, flash));
                Pen.flush(g);
            }
            g.pose().popPose();
        }

        @Override
        void arrived(Thing t) {
            woke = Light.time();
            Paper.play(ModRegistry.SOUND_AWAKEN.get(), 1, 0.9f);
            next();
        }

        @Override
        boolean press(int button) {
            if (step == 0) return take(shard);
            if (step == 1 && button == HIT) {
                flip(true);
                Paper.play(ModRegistry.SOUND_FLOAT.get(), 1, 0.7f);
                next();
            }
            return false;
        }

        @Override
        void release() {
            put();
        }

        private void flip(boolean to) {
            wantOpen = to;
            if (to) turned = Light.time();
            Paper.play((to ? ModRegistry.SOUND_OPEN : ModRegistry.SOUND_CLOSE).get(), 1, 0.8f);
        }

        @Override
        boolean key(int key, int scan) {
            if (step < 2 || !is(Keys.BOOK, key, scan) || held(Keys.BOOK) > 0.05f) return is(Keys.BOOK, key, scan);
            flip(!wantOpen);
            if (step == 2) next();
            else if (step == 3) finish();
            return true;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            if (step == 0) showTaking(g, shard, t);
            else if (step == 1) mouse(g, 92, 80, HIT, t % 0.5f > 0.25f, 1);
            else cap(g, Words.key(Keys.BOOK), WIDE / 2f, 88, t, false);
        }
    }

    // ---- 4: runes and tools go into the book, and a tool comes out

    private static final class Runes extends Lesson {
        private final Thing rune = new Thing(new ItemStack(ModRegistry.PAGES.get(Page.PLAIN).get()), 34, 88, 17, 22), pick = new Thing(new ItemStack(Items.IRON_PICKAXE), 82, 88, 17, 57);
        private final Tools tool = new Tools();
        private float spread, out, clock;

        Runes() {
            super("rune", 4);
            ring = 0.45f;
            things.addAll(List.of(rune, pick));
            reset();
        }

        @Override
        void reset() {
            for (var t : things) {
                t.there = false;
                t.x = t.homeX;
                t.y = t.homeY;
            }
            spread = out = 0;
            tool.clear();
        }

        @Override
        void scene(GuiGraphics g) {
            float now = (float) (Light.time() % 1000);
            float k = 1 - (float) Math.exp(-dt * 8);
            spread += ((step > 0 && !done ? 1 : 0) - spread) * k;
            out += ((done ? 1 : 0) - out) * k * 0.7f;
            if (spread < 0.98f && out < 0.02f) {
                book(g, 0, 58, 50, 92 * Math.max(0, 1 - spread * 1.8f) * up + 0.01f, spread, 0.4f + 0.5f * Math.min(1, spread * 3));
            }
            if (spread > 0.4f) slots(g, (spread - 0.4f) / 0.6f);
            if (out > 0.02f) {
                clock += dt;
                while (clock > 0.05f) {
                    clock -= 0.05f;
                    tool.tick(Page.PLAIN);
                }
                tool.frame(dt, 25 * Mth.cos(now), 0);
                g.flush();
                lights();
                var ps = g.pose();
                ps.pushPose();
                ps.translate(WIDE / 2f, 52 + 2 * Mth.sin(now * 1.6f), 62);
                float size = 4.6f * out * tool.whole(clock / 0.05f);
                ps.scale(size, -size, size);
                ps.mulPose(com.mojang.math.Axis.XP.rotationDegrees(36));
                ps.mulPose(com.mojang.math.Axis.YP.rotationDegrees(now * 38 % 360));
                ps.mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-12));
                ps.translate(0, -2, 0);
                kit(g, 0.6f + 0.3f * Light.pulse(2, 0), kit -> tool.build(Page.PLAIN, kit));
                ps.popPose();
                com.mojang.blaze3d.platform.Lighting.setupFor3DItems();
            }
        }

        private void slots(GuiGraphics g, float k) {
            var font = Minecraft.getInstance().font;
            int slide = (int) (14 * (1 - k) * (1 - k));
            g.pose().pushPose();
            g.pose().translate(0, slide, 0);
            g.drawString(font, Component.translatable("runo.screen.bar"), 8, 2, Reading.RUST, false);
            g.drawString(font, Component.translatable("runo.screen.tools"), 8, 37, Reading.RUST, false);
            for (int i = 0; i < 5; i++) {
                g.blit(Paper.TEX, 8 + i * 20, 13, 300, 0, 18, 18, 512, 512);
                if (i > 0) g.drawString(font, String.valueOf(i + 1), 8 + i * 20 + 6, 18, 0x808A6A45, false);
                if (i < 3) g.blit(Paper.TEX, 8 + i * 20, 48, 300, 0, 18, 18, 512, 512);
            }
            g.fill(4, 75, WIDE - 4, 76, 0x308E2A22);
            g.flush();
            g.pose().translate(0, 0, 100);
            drawThings(g, step == 1 ? rune : step == 2 ? pick : null);
            if (step == 3) {
                g.pose().translate(0, 0, 30);
                Pen.mark(g, 17, 22, 13 + 3 * Light.pulse(5, 0), 0, Light.RING, Light.fade(Pen.EMBER, 1));
                Pen.flush(g);
            }
            g.pose().popPose();
        }

        @Override
        void arrived(Thing t) {
            Paper.play(ModRegistry.SOUND_STAKE.get(), 1.3f, 0.7f);
            next();
        }

        @Override
        boolean press(int button) {
            if (step == 0 && button == PAGES) unfold();
            if (step == 1) return take(rune);
            if (step == 2) return take(pick);
            return false;
        }

        @Override
        void release() {
            put();
        }

        private void unfold() {
            Paper.play(ModRegistry.SOUND_PAGE.get(), 1.1f, 0.8f);
            next();
        }

        @Override
        boolean key(int key, int scan) {
            if (step == 0 && is(Keys.PAGES, key, scan)) {
                unfold();
                return true;
            }
            if (step == 3 && is(Minecraft.getInstance().options.keyHotbarSlots[0], key, scan)) {
                Chime.stroke(Page.PLAIN, false, 0.8f);
                finish();
                return true;
            }
            return !done && (is(Keys.BOOK, key, scan) || is(Keys.PAGES, key, scan));
        }

        @Override
        void hint(GuiGraphics g, float t) {
            if (step == 0) pressing(g, Keys.PAGES, WIDE / 2f, 88, t);
            else if (step == 3) cap(g, Words.key(Minecraft.getInstance().options.keyHotbarSlots[0]), 60, 62, t, false);
            else showTaking(g, step == 1 ? rune : pick, t);
        }
    }

    // ---- 5: shards are food for the book, and the work eats it

    private static final class Energy extends Lesson {
        private static final int ASKED = 3;
        private Plot land;
        private int given;
        private double thrown;
        private float shown;

        Energy() {
            super("energy", 2);
            ring = 0.45f;
            reset();
        }

        @Override
        void reset() {
            land = Plot.hill();
            land.storeX = 13;
            land.storeY = 5;
            land.storeZ = -6;
            land.rate = 16;
            given = 0;
            shown = 0;
            thrown = -10;
        }

        @Override
        void scene(GuiGraphics g) {
            double now = Light.time();
            boolean landed = now - thrown > 0.5;
            land.tick(dt);
            g.pose().pushPose();
            g.pose().translate(-16, -3, 0);
            enter(g, 5.6f, Plot.W, Plot.W);
            land.draw(g);
            leave(g);
            g.pose().popPose();
            float flash = landed ? Mth.clamp(1 - (float) (now - thrown - 0.5) / 0.6f, 0, 1) : 0;
            book(g, 0, 91, 30 + 1.5f * Mth.sin((float) now * 1.7f), 66 * up, 1, 0.35f + 0.2f * Light.pulse(2, 0) + flash);
            // What it has: as much as was given, less what the work has spent so far.
            int each = Config.SHARD_ENERGY.get(), room = Math.max(1, Config.CAPACITY[0].get());
            float spent = done ? (float) Math.min(1, land.moved / 40.0) * 2.4f : 0, have = Math.max(0, given - (landed ? 0 : 1) - spent), full = 5;
            shown += (have - shown) * (1 - (float) Math.exp(-dt * 6));
            var font = Minecraft.getInstance().font;
            int y = 93;
            g.pose().pushPose();
            g.pose().translate(0, 0, 125);
            Hud.meter(g, 4, y, WIDE - 8, shown / full, Pen.EMBER | 0xFF000000);
            int mark = 5 + (int) ((WIDE - 10) * 2.4f / full);
            g.fill(mark, y - 4, mark + 1, y + 6, Reading.RUST);
            g.fill(mark - 1, y - 5, mark + 2, y - 3, Reading.RUST);
            var n = Hud.number(Math.min(room, (long) (shown * each))) + " FE";
            g.drawString(font, n, WIDE - 4 - font.width(n), y - 10, Reading.INK, false);
            g.flush();
            g.pose().popPose();
            g.pose().pushPose();
            g.pose().translate(0, 0, 130);
            if (!landed) {
                float t = Motion.ease((float) (now - thrown) / 0.5f);
                item(g, shard(), Mth.lerp(t, 91, 91), Mth.lerp(t, 74, 30) - 10 * Mth.sin(t * Mth.PI), 1.2f - 0.7f * t, 260 * t);
            } else if (!done) item(g, shard(), 91, 70 + 1.5f * Mth.sin((float) now * 3), 1.1f, 6 * Mth.sin((float) now * 2));
            if (flash > 0) {
                Pen.mark(g, 91, 30, 12 + 30 * (1 - flash), 0, Light.RING, Light.fade(Pen.AMBER, flash));
                for (int i = 0; i < 8; i++) Pen.mark(g, 91 + Mth.cos(i * 0.8f) * 34 * (1 - flash), 30 + Mth.sin(i * 0.8f) * 26 * (1 - flash), 3.4f * flash, i, Light.GEM, Light.fade(Pen.EMBER, flash));
                Pen.flush(g);
            }
            g.pose().popPose();
            if (landed && step == 0 && given > 0) next();
            if (landed && step == 1 && given >= ASKED) {
                finish();
                Plot.around(4, 4, 9, (x, z) -> land.want[x][z] = 2);
                land.work();
                Paper.play(ModRegistry.SOUND_START.get(), 1, 0.7f);
            }
        }

        @Override
        boolean press(int button) {
            if (done || Light.time() - thrown < 0.55) return false;
            if (button != USE) return false;
            given++;
            thrown = Light.time();
            Paper.play(ModRegistry.SOUND_CHARGE.get(), 0.9f + 0.1f * given, 0.8f);
            return false;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            mouse(g, 66, 74, USE, t % 0.5f > 0.25f, 1);
        }
    }

    // ---- 6: the drawing

    private static final class Draw extends Lesson {
        private Plot land;
        private float size = 1;
        private int level;
        private boolean drawn, rubs;

        Draw() {
            super("draw", 4);
            reset();
        }

        @Override
        void reset() {
            land = Plot.hill();
            size = 1;
            drawn = false;
        }

        @Override
        void scene(GuiGraphics g) {
            land.tick(dt);
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            int c = inside && !done && up > 0.95f ? land.at(this) : -1;
            if (c >= 0 && down) {
                if (rubs) land.rub(c / Plot.W, c % Plot.W, size);
                else land.level(c / Plot.W, c % Plot.W, size, level);
                touched();
            }
            land.draw(g);
            if (c >= 0) land.brush(g, c / Plot.W, c % Plot.W, size, down && rubs ? Light.RED : Light.GOLD);
            leave(g);
            bill(g, land, 1);
        }

        @Override
        boolean press(int button) {
            int c = land.at(this);
            if (c < 0 || button != USE && (button != HIT || step < 2) || done) return false;
            rubs = button == HIT;
            // The height of the block that was pointed at: from a hill, the way to go down is to begin at its foot.
            level = land.high[c / Plot.W][c % Plot.W];
            Chime.stroke(Page.PLAIN, false, 0.6f);
            return true;
        }

        @Override
        void release() {
            var b = land.bill();
            drawn = b[0] + b[1] > 0;
            if (step == 2 && rubs) next();
            if (step == 0 && b[0] + b[1] >= 12) next();
        }

        @Override
        boolean wheel(int by) {
            if (step == 0) return false;
            if (held(Minecraft.getInstance().options.keyShift) < 0) return step == 1;
            size = Mth.clamp(size + by, 0, 4);
            Chime.note(2 + (int) size, 0.5f);
            if (step == 1) {
                if (!drawn) land.level(4, 4, 2, 2);
                next();
            }
            return true;
        }

        @Override
        boolean key(int key, int scan) {
            if (step != 3 || !is(Keys.UNDO, key, scan)) return false;
            land.forget();
            Paper.play(ModRegistry.SOUND_PAGE.get(), 0.8f, 0.7f);
            finish();
            return true;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            if (step == 0) sweep(g, t, USE, 22, 74, 74, 46);
            else if (step == 1) {
                cap(g, Words.key(Minecraft.getInstance().options.keyShift), 40, 90, 0.5f, true);
                mouse(g, 78, 88, WHEEL, t % 0.5f > 0.25f, 1);
            } else if (step == 2) sweep(g, t, HIT, 74, 74, 46, 60);
            else cap(g, Words.key(Keys.UNDO), WIDE / 2f, 90, t, false);
        }
    }

    // ---- 7: the work

    private static final class Work extends Lesson {
        private Plot land;
        private boolean ran, back;

        Work() {
            super("work", 3);
            reset();
        }

        @Override
        void reset() {
            land = Plot.hill();
            land.rate = 17;
            land.storeX = -1;
            land.storeY = 7;
            Plot.around(4, 4, 9, (x, z) -> land.want[x][z] = 2);
            ran = back = false;
        }

        @Override
        void scene(GuiGraphics g) {
            land.tick(dt);
            if (step == 1 && ran && !land.busy()) {
                Paper.play(ModRegistry.SOUND_FINISH.get(), 1, 0.7f);
                next();
            }
            if (step == 2 && back && !land.busy()) finish();
            enter(g, Plot.SIZE, Plot.W, Plot.W);
            land.draw(g);
            var p = where(land.storeX, land.storeY, land.storeZ);
            leave(g);
            float now = (float) (Light.time() % 1000);
            book(g, 0, Math.max(20, p.x), Math.max(14, p.y) + 1.5f * Mth.sin(now * 1.7f), 50 * up, 1, 0.3f + (land.busy() ? 0.5f : 0.1f), land.busy() ? now * 1.3f % 1 : 0);
            var bill = land.bill();
            if (bill[0] + bill[1] > 0 && !back) {
                var font = Minecraft.getInstance().font;
                var out = Component.translatable("runo.bill.cuts", bill[0]);
                var in = Component.translatable("runo.bill.fills", bill[1]);
                g.drawString(font, out, WIDE - font.width(out), 1, Reading.RUST, false);
                g.drawString(font, in, WIDE - font.width(in), 11, 0xFF2F6FA8, false);
            }
        }

        @Override
        boolean key(int key, int scan) {
            if (step == 0 && is(Keys.EXECUTE, key, scan)) {
                land.work();
                ran = true;
                Paper.play(ModRegistry.SOUND_START.get(), 1, 0.8f);
                next();
                return true;
            }
            if (step == 2 && !back && is(Keys.UNDO, key, scan)) {
                back = land.undo();
                Paper.play(ModRegistry.SOUND_START.get(), 1.4f, 0.8f);
                return true;
            }
            return false;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            if (step == 1 || back) return;
            cap(g, Words.key(step == 0 ? Keys.EXECUTE : Keys.UNDO), WIDE / 2f, 90, t, false);
        }
    }
}
