package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import runo.book.Page;
import runo.core.Op;
import runo.registry.ModRegistry;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

/**
 * A piece of land to try the runes of a chapter on, with the same buttons as in the world. Nothing is asked of whoever is there: each stroke is
 * drawn, seen for a moment, and done.
 */
final class Field extends Lesson {
    private static final float SEEN = 0.45f;

    private final List<Page> pages;
    private final EnumSet<Page> used = EnumSet.noneOf(Page.class);
    private int at;
    private Plot land;
    /** Where the stroke began and where it is now, as {@code x * W + z}. */
    private int start = -1, aim = -1, level, by;
    private float size, fromY;
    private double let = -10, smoothed;
    private boolean pending, hitting;
    /** Which of its {@link Modes} the rune is in, and whether the key for them was found. */
    private int way;
    private boolean turned;
    private double turnedAt = -10;
    /** The Plumb's zero; the Stake's box; what the Moss paints with; the building of the Plate, its copy and the blocks of that; the Link. */
    private int zero;
    @Nullable private int[] box;
    /** What the moss touched first. */
    @Nullable private BlockState touched;
    private final List<BlockState> palette = new ArrayList<>();
    /** The columns the trail passed so far. */
    private final List<Integer> route = new ArrayList<>();
    private final List<float[]> houses = new ArrayList<>();
    /** The row that is being pulled out, and how many it had. */
    private final List<int[]> row = new ArrayList<>();
    /** How many there were before each time. */
    private final ArrayDeque<Integer> before = new ArrayDeque<>();
    /** Where they come up when they are sown, for each way of it. */
    private static final int[][][] WOOD = {{{3, 1}, {6, 0}, {0, 3}, {3, 4}, {6, 3}, {0, 6}, {6, 6}}, {{5, 0}, {1, 4}, {6, 5}}, {{5, 1}, {3, 6}}};
    private int many;
    private boolean copied, moving;
    /** Whether the lake went up already, 1, and down, 2. */
    private int tides;
    private double tied, flash;

    @Nullable
    static Lesson of(String id) {
        return switch (id) {
            case "measure" -> new Field(id, Page.PLUMB, Page.STAKE);
            case "level" -> new Field(id, Page.PLAIN, Page.WIND);
            case "path" -> new Field(id, Page.SLOPE, Page.TRAIL, Page.RIVER, Page.TIDE);
            case "pull" -> new Field(id, Page.SPROUT, Page.WELL);
            case "sculpt" -> new Field(id, Page.PEBBLE);
            case "shape" -> new Field(id, Page.COMPASS);
            case "paint" -> new Field(id, Page.MOSS, Page.SEED);
            case "mountain" -> new Field(id, Page.MOUNTAIN, Page.RAIN);
            case "copy" -> new Field(id, Page.PLATE);
            case "stock" -> new Field(id, Page.LINK);
            case "farm" -> new Farm();
            case "covers" -> new Covers();
            default -> Arts.of(id);
        };
    }

    private Field(String id, Page... pages) {
        super(id, 0);
        this.pages = List.of(pages);
        begin();
    }

    /** The runes that have more than one way to work here; the rest of them have theirs told in words. */
    private boolean ways() {
        return page() == Page.PLUMB || page() == Page.PLAIN || page() == Page.MOUNTAIN || page() == Page.MOSS || page() == Page.PEBBLE || page() == Page.WIND || page() == Page.COMPASS || page() == Page.SEED || page() == Page.RAIN || page() == Page.PLATE || page() == Page.SLOPE;
    }

    private Page page() {
        return pages.get(at);
    }

    /** Another rune: it starts in the way it has in a new book. */
    private void begin() {
        way = page() == Page.WIND ? 2 : page() == Page.SEED ? Op.EVEN : page() == Page.RAIN ? Op.SHOWER : page() == Page.COMPASS ? runo.core.Shape.Kind.TOWER.ordinal() : 0;
        reset();
    }

    @Override
    void reset() {
        var p = page();
        land = switch (p) {
            case SLOPE -> new Plot((x, z) -> x + (z > 6 ? 1 : 0) < 3 ? 6 : 1 + (x * 5 + z * 3) % 7 / 6);
            case RIVER -> new Plot((x, z) -> 3 + (x * 5 + z * 7) % 11 / 9);
            case SEED -> new Plot((x, z) -> x < 3 && z < 3 ? 2 : 2 + (x * 5 + z * 7) % 11 / 8); // low, for a tree stands on it
            case SPROUT -> Plot.flat(2);
            case WELL -> Plot.flat(5);
            case MOUNTAIN, PLATE, LINK, COMPASS -> Plot.flat(2);
            case PEBBLE -> Plot.block();
            case PLAIN, RAIN -> Plot.hill();
            case TIDE -> Plot.bowl();
            default -> Plot.rough();
        };
        land.rate = 40;
        if (p == Page.SEED) { // something to cut from the start
            land.tree = true;
            land.treeX = land.treeZ = 1;
            for (int i = 0; i < Plot.W; i++) land.grown[i][(i * 5 + 3) % Plot.W] = (i % 3 == 0 ? Blocks.FERN : Blocks.GRASS).defaultBlockState();
            land.grown[1][1] = null;
        }
        if (p == Page.COMPASS) land.stuff = Blocks.STONE_BRICKS.defaultBlockState();
        size = switch (p) {
            case SLOPE, RIVER, WELL, SPROUT, TRAIL -> 1;
            case TIDE -> 0;
            case MOUNTAIN, RAIN -> 3;
            default -> 1.4f;
        };
        start = aim = -1;
        pending = false;
        box = null;
        copied = moving = false;
        tides = 0;
        tied = flash = -10;
        palette.clear();
        houses.clear();
        row.clear();
        before.clear();
        zero = 2;
        if (p == Page.PLATE) houses.add(new float[]{0, 0, 1, 0});
        if (p == Page.MOSS) {
            var sample = new BlockState[]{Blocks.MOSS_BLOCK.defaultBlockState(), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), Blocks.PODZOL.defaultBlockState(), Blocks.GRAVEL.defaultBlockState()};
            for (int i = 0; i < 4; i++) land.skin[1 + i * 2][8] = sample[i];
            land.hut(5, 1); // the brush goes around it
        }
    }

    @Override
    String words() {
        return page().name().toLowerCase(Locale.ROOT) + other();
    }

    /** The other side of the tool, where the buttons do something else. */
    private String other() {
        return cuts() ? "reap" : page() == Page.PLUMB && way > 0 ? "mirrored" : page() == Page.PLATE && sows() ? "grove" : page() == Page.SLOPE && way == Op.STEPS ? "steps" : "";
    }

    @Override
    List<Hints.Row> rows() {
        return other().isEmpty() ? Hints.of(page()) : Hints.of(other());
    }

    private boolean cuts() {
        return page() == Page.SEED && way >= Op.MOW;
    }

    @Override
    Component head() {
        return new ItemStack(ModRegistry.PAGES.get(page()).get()).getHoverName();
    }

    // ---- the buttons

    @Override
    boolean press(int button) {
        for (int i = 0; i < pages.size() && pages.size() > 1; i++)
            if (Math.hypot(mx - tab(i), my - (HIGH - 9)) < 11) {
                at = i;
                begin();
                Paper.play(ModRegistry.SOUND_PAGE.get(), 1.2f, 0.6f);
                return false;
            }
        int c = land.at(this);
        if (c < 0 || pending || land.busy()) return false;
        int x = c / Plot.W, z = c % Plot.W;
        boolean sneak = held(Minecraft.getInstance().options.keyShift) >= 0;
        hitting = button == HIT;
        fromY = my;
        by = 0;
        if (hitting) return switch (page()) {
            case STAKE -> {
                if (sneak) box = null;
                else if (box != null) by = box[4];
                yield box != null;
            }
            case MOSS -> {
                var s = land.skin[x][z];
                if (sneak) palette.clear();
                else if (!palette.remove(s) && palette.size() < 5) palette.add(s);
                chime();
                yield false;
            }
            case PLATE -> {
                if (!copied) {
                    copied = true;
                    moving = sneak && houses.size() == 1;
                    flash = Light.time();
                    Paper.play(ModRegistry.SOUND_COPY.get(), 1, 0.8f);
                }
                yield false;
            }
            default -> false;
        };
        start = aim = c;
        route.clear();
        level = land.high[x][z];
        switch (page()) {
            case PLUMB -> {
                if (way > 0) { // beside a mirror something can be drawn, to see what it does
                    Chime.stroke(Page.MOUNTAIN, false, 0.6f);
                    return true;
                }
                zero = level;
                chime();
                did();
                return false;
            }
            case MOSS -> {
                touched = land.skin[x][z];
                if (!palette.isEmpty()) return true;
                aside("runo.say.no_palette");
                return false;
            }
            case PLATE -> {
                many = 0;
                return copied && (sows() || fits(place(c)));
            }
            case LINK -> {
                if (x >= 1 && x <= 3 && z >= 3 && z <= 6 && Light.time() - tied > 3) {
                    tied = Light.time();
                    Paper.play(ModRegistry.SOUND_LINK.get(), 1, 0.8f);
                    did();
                }
                return false;
            }
            default -> {
                Chime.stroke(page(), cuts() || page() == Page.PEBBLE && way == Op.CHIP, 0.6f);
                return true;
            }
        }
    }

    private static void chime() {
        Paper.play(ModRegistry.SOUND_STAKE.get(), 1.3f, 0.6f);
    }

    private void did() {
        used.add(page());
    }

    @Override
    void release() {
        start = -1;
        if (page() == Page.STAKE) {
            chime();
            did();
            return;
        }
        if (page() == Page.PLATE) {
            if (row.isEmpty()) return;
            before.push(moving ? 0 : houses.size());
            if (moving) houses.clear();
            for (int i = 0; i < row.size(); i++) houses.add(new float[]{row.get(i)[0], row.get(i)[1], -0.35f * i, row.get(i)[2]}); // one after the other
            copied = !moving;
            row.clear();
            Paper.play(ModRegistry.SOUND_LET_DOWN.get(), 1, 0.7f);
            did();
            return;
        }
        if (!land.drawn()) return;
        pending = true;
        let = Light.time();
    }

    @Override
    boolean wheel(int by) {
        if (held(Minecraft.getInstance().options.keyShift) < 0) return down;
        size = Mth.clamp(size + by, page() == Page.MOUNTAIN ? 1 : 0, 4);
        Chime.note(2 + (int) size, 0.5f);
        return true;
    }

    @Override
    boolean key(int key, int scan) {
        if (ways() && Lessons.is(Keys.MODE, key, scan)) {
            int many = page() == Page.COMPASS ? runo.core.Shape.Kind.SHEET.ordinal() : Modes.of(page()).size(); // what goes from line to line has a scene of its own
            way = Math.floorMod(way + (held(Minecraft.getInstance().options.keyShift) >= 0 ? -1 : 1), many);
            turned = true;
            turnedAt = Light.time();
            Chime.note(1 + way, 0.5f);
            return true;
        }
        if (!Lessons.is(Keys.UNDO, key, scan)) return false;
        boolean back = page() == Page.PLATE && !before.isEmpty() && before.peek() > 0;
        if (back) houses.subList(before.pop(), houses.size()).clear();
        if (back || land.undo()) Paper.play(ModRegistry.SOUND_START.get(), 1.4f, 0.6f);
        return true;
    }

    // ---- what it looks like

    private float tab(int i) {
        return 9 + i * (WIDE - 18) / Math.max(1, pages.size() - 1f);
    }

    @Override
    void scene(GuiGraphics g) {
        land.tick(dt);
        if (pending && Light.time() - let > SEEN) {
            pending = false;
            if (page() == Page.TIDE) tides |= land.sinks() ? 2 : 1;
            boolean all = page() != Page.TIDE || tides == 3; // up once, and down once
            land.work();
            if (all) did();
        }
        enter(g, Plot.SIZE, Plot.W, Plot.W);
        int c = inside && up > 0.95f ? land.at(this) : -1;
        if (down) stroke(c);
        land.draw(g);
        int x = c / Plot.W, z = c % Plot.W;
        switch (page()) {
            case PLUMB -> {
                if (way > 0) {
                    pane(g);
                    break;
                }
                int same = c < 0 ? (int) (Light.time() * 1.5 % Plot.MOST) + 1 : land.high[x][z];
                Plot.around(4, 4, 9, (i, k) -> {
                    if (land.high[i][k] == same || land.high[i][k] == zero) Pen.face(g, Light.FACE, Light.fade(land.high[i][k] == same ? Light.GOLD : Light.BLUE, 0.9f), i, land.high[i][k] + 0.05f, k, i + 1, land.high[i][k] + 0.05f, k, i + 1, land.high[i][k] + 0.05f, k + 1, i, land.high[i][k] + 0.05f, k + 1);
                });
                Pen.flush(g);
            }
            case STAKE -> stakes(g);
            case PLATE -> {
                for (var h : houses) {
                    h[2] = Math.min(1, h[2] + dt * 1.1f);
                    Plot.house(g, h[0], 2, h[1], h[2], (int) h[3]);
                }
                float lit = 1 - (float) (Light.time() - flash) / 0.8f;
                if (lit > 0) Plot.ghost(g, houses.get(0)[0], 2, houses.get(0)[1], 0xFFE7A8, 0.8f * lit);
                if (down && start >= 0) for (var to : row) Plot.ghost(g, to[0], 2, to[1], moving ? Light.VIOLET : 0x5FB4FF, 0.6f);
                else if (copied && c >= 0 && sows()) wood(c, to -> Plot.ghost(g, to[0], 2, to[1], 0x5FB4FF, 0.6f));
                else if (copied && c >= 0) {
                    var to = place(c);
                    Plot.ghost(g, to[0], 2, to[1], fits(to) ? moving ? Light.VIOLET : 0x5FB4FF : 0xFF4030, 0.6f);
                }
            }
            case LINK -> Plot.block(g.pose(), g.bufferSource(), Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, Direction.SOUTH), 2, 2, 5, 1);
            default -> { }
        }
        if (c >= 0 && page() == Page.PLATE && sows()) land.brush(g, x, z, size + 1, Light.GOLD);
        if (page() == Page.TIDE) {
            int held = start >= 0 ? start : c;
            if (held >= 0) land.lake(g, held / Plot.W, held % Plot.W, Light.GOLD);
        } else if (c >= 0 && page().op != null) land.brush(g, x, z, page() == Page.SLOPE || page() == Page.RIVER || page() == Page.COMPASS || page() == Page.TRAIL ? 0 : size, page() != Page.PEBBLE || way == Op.POLISH ? Light.GOLD : way == Op.CARVE ? 0xFF6A4A : way == Op.CHIP ? 0xFFD35C : 0x5FB4FF);
        var chest = where(2.5f, 2.6f, 5.5f);
        leave(g);
        if (page() == Page.LINK) link(g, chest.x, chest.y);
        over(g, c);
    }

    private void stroke(int c) {
        if (c >= 0) aim = c;
        touched();
        if (start < 0 && !hitting) return;
        int x0 = start / Plot.W, z0 = start % Plot.W, x1 = aim / Plot.W, z1 = aim % Plot.W;
        var p = page();
        if (p == Page.STAKE) {
            if (hitting) box[4] = Mth.clamp(by + Math.round((fromY - my) / 6), 1, 7);
            else box = new int[]{Math.min(x0, x1), Math.min(z0, z1), Math.max(x0, x1), Math.max(z0, z1), 2};
            return;
        }
        if (hitting) return;
        if (p == Page.PLATE && sows()) {
            wood(aim, row::add);
            if (row.size() != many) Chime.note(many = row.size(), 0.5f);
            return;
        }
        if (p == Page.PLATE) {
            row();
            return;
        }
        if (p.pulls() || p.dragsAlong() || p == Page.TRAIL) land.forget();
        switch (p) {
            case PLAIN -> {
                if (way < 3) land.level(x1, z1, size, level, way);
                else land.terrace(x1, z1, size, level, Gesture.step(way));
            }
            case WIND -> {
                if (Light.time() - smoothed > (way == 0 ? 0.4 : 0.13)) {
                    smoothed = Light.time();
                    for (int i = 0; i < Math.max(1, 2 * way - 1); i++) land.smooth(x1, z1, size);
                }
            }
            case PEBBLE -> {
                if (Light.time() - smoothed > (way == Op.POLISH || way == Op.CHIP ? 0.13 : 0.35)) {
                    smoothed = Light.time();
                    if (way == Op.POLISH) land.smooth(x1, z1, size);
                    else if (way == Op.CHIP) land.chip(x1, z1, size);
                    else land.layer(x1, z1, size, way == Op.GROW ? 1 : -1);
                }
            }
            case RAIN -> {
                if (Light.time() - smoothed > 0.4) {
                    smoothed = Light.time();
                    land.rain(x1, z1, size, way);
                }
            }
            case SLOPE -> {
                if (way == Op.STEPS) land.steps(x0, z0, x1, z1, size);
                else land.ramp(x0, z0, x1, z1, size);
            }
            case TRAIL -> {
                if (route.isEmpty() || route.get(route.size() - 1) != aim) route.add(aim);
                if (route.size() > 1) land.trail(route, size);
            }
            case COMPASS -> {
                if (aim != start) land.shape(runo.core.Shape.Kind.of(way), x0, z0, x1, z1);
            }
            case RIVER -> land.river(x0, z0, x1, z1, size);
            case TIDE -> land.tide(x0, z0, Math.round((fromY - my) / 6));
            case SEED -> {
                if (cuts()) land.reap(x1, z1, size, way == Op.FELL);
                else land.sow(x1, z1, size, way);
            }
            case SPROUT -> land.pull(x0, z0, size, Math.max(0, Math.round((fromY - my) / 6)));
            case WELL -> land.pull(x0, z0, size, -Math.max(0, Math.round((my - fromY) / 6)));
            case MOUNTAIN -> land.mountain(x0, z0, size, way, Math.max(0, Math.round((fromY - my) / 6)));
            case PLUMB -> {
                land.forget();
                land.level(x1, z1, 1, land.high[x0][z0] + 2);
                land.mirror(way == 2);
            }
            case MOSS -> Plot.around(x1, z1, size, (x, z) -> {
                if (land.paint[x][z] == null && z < 8 && land.ground(x, z) == land.high[x][z] && (way != Op.ONLY || land.skin[x][z] == touched)) land.paint[x][z] = palette.get(belongs(x, z));
            });
            default -> { }
        }
    }

    /** The mirror over the middle of the land, or two of them. */
    private void pane(GuiGraphics g) {
        float m = Plot.W / 2f, top = 6.2f + 0.2f * Mth.sin((float) (Light.time() % 1000) * 1.3f);
        int c = Light.fade(0x4FB08E, 0.5f + 0.1f * Light.pulse(2, 0)); // darker than in the world: this one stands before paper
        Pen.face(g, Light.FACE, c, m, top, 0, m, top, Plot.W, m, 1, Plot.W, m, 1, 0);
        if (way == 2) Pen.face(g, Light.FACE, c, 0, top, m, Plot.W, top, m, Plot.W, 1, m, 0, 1, m);
        Pen.flush(g);
    }

    /** Which of the mix goes there. */
    private int belongs(int x, int z) {
        int n = palette.size(), h = land.high[x][z], low = Plot.MOST, top = 0, step = 0;
        if (way == Op.BY_HEIGHT) {
            for (int i = 0; i < Plot.W; i++) for (int k = 0; k < Plot.W; k++) {
                low = Math.min(low, land.ground(i, k));
                top = Math.max(top, land.ground(i, k));
            }
            return Math.min(n - 1, (h - low) * n / Math.max(1, top - low + 1));
        }
        if (way != Op.BY_SLOPE) return (x * 31 + z * 17 + x * z) % n;
        for (var d : Direction.Plane.HORIZONTAL) if (Plot.in(x + d.getStepX(), z + d.getStepZ())) step = Math.max(step, Math.abs(land.high[x + d.getStepX()][z + d.getStepZ()] - h));
        return Math.min(n - 1, step);
    }

    private void stakes(GuiGraphics g) {
        if (box == null) return;
        int low = 9;
        for (int x = box[0]; x <= box[2]; x++) for (int z = box[1]; z <= box[3]; z++) low = Math.min(low, land.high[x][z]);
        float y0 = low, y1 = low + box[4];
        int x1 = box[2] + 1, z1 = box[3] + 1;
        kit(g, 0.8f, k -> {
            k.fine(16);
            for (float x : new float[]{box[0], x1}) for (float z : new float[]{box[1], z1}) k.box(Kit.PALE_WOOD, x - 0.1, y0, z - 0.1, x + 0.1, y1 + 0.3, z + 0.1).box(Kit.HEART, x - 0.14, y1 + 0.3, z - 0.14, x + 0.14, y1 + 0.6, z + 0.14);
        });
        Pen.box(g, Light.FACE, Light.fade(Light.PALE, 0.55f), box[0], y0, box[1], x1, y1, z1);
        Pen.flush(g);
    }

    private static int[] place(int c) {
        return new int[]{Mth.clamp(c / Plot.W - 1, 0, Plot.W - 3), Mth.clamp(c % Plot.W - 1, 0, Plot.W - 3)};
    }

    private boolean sows() {
        return way > 3;
    }

    /** The places under the brush where a house comes up, each turned another way. */
    private void wood(int c, java.util.function.Consumer<int[]> each) {
        var all = WOOD[way - 4];
        for (int i = 0; i < all.length; i++) {
            var to = new int[]{all[i][0], all[i][1], (i * 3 + 1) % 4};
            if (Math.hypot(to[0] + 1 - c / Plot.W, to[1] + 1 - c % Plot.W) < size + 1.6 && fits(to) && row.stream().noneMatch(o -> o[0] == to[0] && o[1] == to[1])) each.accept(to);
        }
    }

    /** The houses from where the button went down to where the pointer is, as many as there is room for. */
    private void row() {
        row.clear();
        int[] a = place(start);
        int dx = aim / Plot.W - start / Plot.W, dz = aim % Plot.W - start % Plot.W, n = moving ? 0 : (Math.max(Math.abs(dx), Math.abs(dz)) + 1) / 3;
        for (int i = 0; i <= n; i++) {
            var to = Math.abs(dx) >= Math.abs(dz) ? new int[]{a[0] + 3 * i * Integer.signum(dx), a[1], way} : new int[]{a[0], a[1] + 3 * i * Integer.signum(dz), way};
            if (to[0] < 0 || to[1] < 0 || to[0] > Plot.W - 3 || to[1] > Plot.W - 3 || !fits(to)) break;
            row.add(to);
        }
        if (row.size() != many && many > 0) Chime.note(row.size(), 0.5f);
        many = row.size();
    }

    private boolean fits(int[] to) {
        for (var h : houses) if (Math.abs(h[0] - to[0]) < 3 && Math.abs(h[1] - to[1]) < 3) return false;
        return true;
    }

    /** The thread between the book and the chest, and what travels on it. */
    private void link(GuiGraphics g, float cx, float cy) {
        float now = (float) (Light.time() % 1000), since = (float) (Light.time() - tied), k = Mth.clamp(since / 0.7f, 0, 1), bx = 84, by = 24 + 1.5f * Mth.sin(now * 1.7f);
        book(g, 0, bx, by, 62 * up, 1, 0.35f + 0.4f * k);
        g.pose().pushPose();
        g.pose().translate(0, 0, 130);
        if (tied > 0) {
            for (int i = 0; i <= 26 * k; i++) {
                float t = i / 26f, x = Mth.lerp(t, cx, bx), y = Mth.lerp(t, cy, by) - 16 * Mth.sin(t * Mth.PI);
                Pen.mark(g, x, y, i % 2 == 0 ? 2.6f : 1.8f, now + i, Light.GEM, Light.fade(i % 2 == 0 ? Pen.AMBER : Pen.EMBER, 1));
            }
            Pen.flush(g);
            var load = List.of(new ItemStack(Blocks.DIRT), new ItemStack(Blocks.STONE), new ItemStack(Blocks.GRASS_BLOCK));
            if (k >= 1) for (int i = 0; i < 3; i++) {
                float t = (now * 0.4f + i / 3f) % 1;
                item(g, load.get(i), Mth.lerp(t, cx, bx), Mth.lerp(t, cy, by) - 16 * Mth.sin(t * Mth.PI), 0.6f * Math.min(1, 6 * Math.min(t, 1 - t)), 0);
            }
        } else {
            Pen.mark(g, cx, cy, 10 + 2 * Light.pulse(4, 0), 0, Light.RING, Light.fade(Light.GOLD, 0.9f));
            Pen.flush(g);
        }
        g.pose().popPose();
    }

    /** What lies over the land: the runes to choose from, the bill, the height, the mix. */
    private void over(GuiGraphics g, int c) {
        var font = Minecraft.getInstance().font;
        // What a rune is set to is told where the bill goes: until there is one, and for a moment when it changes.
        boolean set = ways() && (land.busy() || !land.drawn() || Light.time() - turnedAt < 1.5);
        boolean told = set && Light.time() - turnedAt < 1.5; // the height has the same place
        if (page() == Page.PLUMB && way == 0) set = told || c < 0;
        if (!land.busy() && !set) bill(g, land, 0);
        if (page() == Page.PLUMB && way == 0 && c >= 0 && !told) {
            var h = Component.translatable("runo.hud.height", land.high[c / Plot.W][c % Plot.W] - zero);
            g.drawString(font, h, WIDE / 2 - font.width(h) / 2, 1, Reading.RUST, false);
        }
        if (set) {
            var h = Modes.of(page()).get(way).name();
            g.pose().pushPose();
            g.pose().translate(0, 0, 130); // over the land, which may reach up to it
            g.drawString(font, h, page() == Page.SLOPE ? WIDE - font.width(h) : WIDE / 2 - font.width(h) / 2, 1, Reading.RUST, false);
            g.pose().popPose();
        }
        if (page() == Page.STAKE && box != null) {
            var h = Component.translatable("runo.hud.area", box[2] - box[0] + 1, box[4], box[3] - box[1] + 1);
            g.drawString(font, h, WIDE / 2 - font.width(h) / 2, 1, Reading.RUST, false);
        }
        g.pose().pushPose();
        g.pose().translate(0, 0, 130);
        for (int i = 0; i < palette.size(); i++) item(g, new ItemStack(palette.get(i).getBlock()), 26 + i * 13, HIGH - 8, 0.75f, 0);
        for (int i = 0; i < pages.size() && pages.size() > 1; i++) {
            boolean on = i == at, fresh = !used.contains(pages.get(i));
            Pen.mark(g, tab(i), HIGH - 9, on ? 12 : 10 + (fresh ? 2 * Light.pulse(4, 0) : 0), 0, Light.RING, Light.fade(on ? Pen.AMBER : Reading.FAINT, on ? 1 : fresh ? 0.8f : 0.4f));
            Pen.flush(g);
            item(g, new ItemStack(ModRegistry.PAGES.get(pages.get(i)).get()), tab(i), HIGH - 9, on ? 1 : 0.8f, 0);
        }
        g.pose().popPose();
    }

    @Override
    void hint(GuiGraphics g, float t) {
        if (ways() && used.contains(page()) && !turned) {
            pressing(g, Keys.MODE, WIDE - 16, 20, t);
            return;
        }
        if (used.contains(page())) {
            // Shown once, it is known; what may not have been seen is that there is another rune.
            for (int i = 0; i < pages.size(); i++) if (!used.contains(pages.get(i))) mouse(g, tab(i) - 2, HIGH - 14 + 3 * Mth.sin(t * Mth.TWO_PI), HIT, t % 0.5f > 0.25f, 0.95f);
            return;
        }
        switch (page()) {
            case PLUMB -> mouse(g, way > 0 ? 38 : 60, way > 0 ? 60 : 52, USE, t % 0.5f > 0.25f, 1);
            case STAKE -> sweep(g, t, USE, 40, 62, 74, 66);
            case SLOPE -> sweep(g, t, USE, 90, 70, 40, 34);
            case COMPASS -> sweep(g, t, USE, 60, 60, 88, 66);
            case RIVER -> sweep(g, t, USE, 18, 62, 96, 64);
            case TRAIL -> sweep(g, t, USE, 24, 62, 92, 50 + 14 * Mth.sin(t * Mth.TWO_PI));
            case SPROUT, MOUNTAIN -> sweep(g, t, USE, 60, 66, 60, 34);
            case WELL -> sweep(g, t, USE, 60, 44, 60, 76);
            case TIDE -> {
                if (land.pool[4][4] == 0) mouse(g, 74, 18, USE, t % 0.5f > 0.25f, 1);
                else sweep(g, t, USE, 58, tides == 1 ? 40 : 58, 58, tides == 1 ? 66 : 32);
            }
            case MOSS -> {
                if (palette.isEmpty()) mouse(g, 48, 88, HIT, t % 0.5f > 0.25f, 1);
                else sweep(g, t, USE, 36, 56, 84, 52);
            }
            case PLATE -> {
                if (!copied) mouse(g, 44, 44, HIT, t % 0.5f > 0.25f, 1);
                else sweep(g, t, USE, 48, 84, 92, 64);
            }
            case LINK -> mouse(g, 50, 74, USE, t % 0.5f > 0.25f, 1);
            default -> sweep(g, t, USE, 30, 62, 86, 56);
        }
    }

    // ---- the nest

    private static final class Farm extends Lesson {
        private static final Direction[] SIDES = {Direction.UP, Direction.SOUTH, Direction.EAST};
        private final float[] grown = new float[3];
        private final double[] broken = new double[3];
        private int got;

        Farm() {
            super("farm", 1);
            reset();
        }

        @Override
        void reset() {
            for (int i = 0; i < 3; i++) {
                grown[i] = i;
                broken[i] = -10;
            }
            got = 0;
        }

        private org.joml.Vector3f tip(int i) {
            return where(1.5f + (i == 2 ? 0.85f : 0), 1.5f + (i == 0 ? 0.85f : 0), 1.5f + (i == 1 ? 0.85f : 0));
        }

        @Override
        void scene(GuiGraphics g) {
            double now = Light.time();
            enter(g, 25, 3, 3);
            g.pose().pushPose();
            g.pose().translate(0, -0.5f, 0);
            Plot.block(g.pose(), g.bufferSource(), ModRegistry.NEST.get().defaultBlockState(), 1, 1, 1, 1);
            for (int i = 0; i < 3; i++) {
                grown[i] = Math.min(3.2f, grown[i] + dt * 0.55f);
                float gone = (float) (now - broken[i]);
                if (gone < 0.8f) continue;
                Plot.block(g.pose(), g.bufferSource(), ModRegistry.BUDS[(int) Math.min(3, grown[i])].get().defaultBlockState().setValue(AmethystClusterBlock.FACING, SIDES[i]), 1 + SIDES[i].getStepX(), 1 + SIDES[i].getStepY(), 1 + SIDES[i].getStepZ(), 1);
            }
            g.pose().popPose();
            view.translate(0, -0.5f, 0);
            leave(g);
            g.pose().pushPose();
            g.pose().translate(0, 0, 130);
            for (int i = 0; i < 3; i++) {
                var p = tip(i);
                if (grown[i] >= 3) Pen.mark(g, p.x, p.y, 12 + 2 * Light.pulse(4, i), 0, Light.RING, Light.fade(Pen.AMBER, 0.8f));
                float t = (float) (now - broken[i]) / 0.7f;
                if (t < 0 || t > 1) continue;
                for (int k = 0; k < 9; k++) Pen.mark(g, p.x + Mth.cos(k * 2.4f) * 20 * t, p.y + Mth.sin(k * 2.4f) * 14 * t, 3 * (1 - t), k + t * 6, Light.GEM, Light.fade(Pen.EMBER, 1 - t));
                Pen.flush(g);
                float e = Motion.ease(t);
                item(g, Lessons.shard(), Mth.lerp(e, p.x, 10), Mth.lerp(e, p.y, 90) - 22 * Mth.sin(e * Mth.PI), 1.2f - 0.3f * e, 200 * e);
            }
            Pen.flush(g);
            if (got > 0) {
                item(g, Lessons.shard(), 10, 90, 0.9f, 0);
                g.drawString(Minecraft.getInstance().font, "× " + got, 21, 87, Reading.INK, false);
            }
            g.pose().popPose();
        }

        @Override
        boolean press(int button) {
            for (int i = 0; i < 3; i++) {
                var p = tip(i);
                if (Math.hypot(p.x - mx, p.y - my) > 14 || Light.time() - broken[i] < 0.9) continue;
                boolean ripe = grown[i] >= 3;
                Paper.play(ripe ? SoundEvents.AMETHYST_CLUSTER_BREAK : SoundEvents.SMALL_AMETHYST_BUD_BREAK, 1, 0.9f);
                if (ripe) {
                    broken[i] = Light.time();
                    got++;
                    if (got == 3) finish();
                } else aside("runo.lesson.shard.small");
                grown[i] = 0;
                return false;
            }
            return false;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            for (int i = 0; i < 3; i++)
                if (grown[i] >= 3) {
                    var p = tip(i);
                    mouse(g, p.x + 4, p.y + 8, HIT, t % 0.5f > 0.25f, 1);
                    return;
                }
        }
    }

    // ---- the covers

    private static final class Covers extends Lesson {
        private int cover;
        private double changed;

        Covers() {
            super("covers", 2);
            reset();
        }

        @Override
        void reset() {
            cover = 0;
            changed = -10;
        }

        @Override
        void scene(GuiGraphics g) {
            float now = (float) (Light.time() % 1000), since = (float) (Light.time() - changed), flash = Mth.clamp(1 - since / 0.8f, 0, 1), y = 50 + 2 * Mth.sin(now * 1.7f);
            for (int i = 0; i < 10 && flash > 0; i++) Pen.mark(g, WIDE / 2f, y, 20 + 60 * (1 - flash), 2.6f, i * Mth.PI / 10 + now, Light.BEAM, Light.fade(cover == 1 ? 0x59D8D0 : Pen.EMBER, flash));
            Pen.flush(g);
            // Closed while the cover changes, so that it can be seen, and open again after that.
            float open = Motion.beat(since, 1.4f, 0, 2.1f, 1);
            book(g, cover, WIDE / 2f, y, (112 + 16 * flash) * Math.max(0.05f, up), changed < 0 ? 0 : open, 0.4f + flash);
            if (flash > 0) {
                g.pose().pushPose();
                g.pose().translate(0, 0, 130);
                Pen.mark(g, WIDE / 2f, y, 24 + 60 * (1 - flash), 0, Light.RING, Light.fade(Pen.AMBER, flash));
                Pen.flush(g);
                g.pose().popPose();
            }
        }

        @Override
        boolean press(int button) {
            if (done || Light.time() - changed < 0.8) return false;
            cover++;
            changed = Light.time();
            Paper.play(ModRegistry.SOUND_AWAKEN.get(), 1 + 0.15f * cover, 0.7f);
            if (cover == 2) finish();
            else next();
            return false;
        }

        @Override
        void hint(GuiGraphics g, float t) {
            mouse(g, 90, 80, HIT, t % 0.5f > 0.25f, 1);
        }
    }
}
