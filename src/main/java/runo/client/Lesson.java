package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.math.Axis;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import runo.Config;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * A scene that stands up from a leaf, as in a book for children, where the reader does with their own hands what the leaf beside it tells. It
 * says one thing at a time, waits until it is done, shows the gesture to whoever stops, and goes on.
 */
abstract class Lesson {
    static final int WIDE = Reading.WIDE, HIGH = 100, HEAD = 13, ROOM = 72;
    /** Where the middle of the ground is, from the top of the scene. */
    static final float MID = 68;
    static final int NONE = -1, HIT = 0, USE = 1, WHEEL = 2, PAGES = 3;
    private static final Style KEY = Style.EMPTY.withColor(0xA0440F);
    private static final Quaternionf CLOSED = new Quaternionf().setFromNormalized(new Matrix3f(0, 0, -1, 1, 0, 0, 0, -1, 0)), OPEN = new Quaternionf().rotationX(62 * Mth.DEG_TO_RAD);

    final String id;
    /** How many things there are to do, and which one it is at. */
    final int steps;
    int step;
    boolean done;
    /** What comes after it. */
    @Nullable Component next;
    @Nullable Runnable go;

    private final Pen pen = new Pen();
    private String said = "";
    @Nullable private String aside;
    private double asideAt, last = Light.time(), idle = Light.time(), won = -100, opened = Light.time();
    private int left, top, nextY = -1, nextHigh;
    /** Seconds since the last picture, how far it has risen from the paper, and the pointer inside it. */
    float dt, up, mx, my;
    boolean inside, down;
    /** How strong the ring of runes is: less where there are words over it. */
    float ring = 1;
    /** From blocks to pixels of the scene, as it was entered last. */
    Matrix4f view = new Matrix4f();

    Lesson(String id, int steps) {
        this.id = id;
        this.steps = steps;
    }

    // ---- what each one is

    abstract void scene(GuiGraphics g);

    /** Shows the gesture that is asked for; {@code t} goes from 0 to 1, over and over. */
    abstract void hint(GuiGraphics g, float t);

    /** Puts everything where it begins. */
    abstract void reset();

    /** Whether the button is now holding something. */
    boolean press(int button) {
        return false;
    }

    void release() {}

    boolean wheel(int by) {
        return false;
    }

    boolean key(int key, int scan) {
        return false;
    }

    /** The key of what it says now. */
    String words() {
        return "runo.lesson." + id + "." + step;
    }

    /** Or, where there is nothing to be asked for, what the buttons do there, as it is shown beside the view. */
    List<Hints.Row> rows() {
        return List.of();
    }

    Component head() {
        return Component.translatable(done ? "runo.lesson.done" : "runo.lesson.yours");
    }

    // ---- going on

    void next() {
        step++;
        aside = null; // what was said about the way there is over
        touched();
        Chime.letter(step - 1);
    }

    /** The last thing was done. */
    void finish() {
        if (done) return;
        step++;
        aside = null; // what was said about the way there is over
        done = true;
        won = Light.time();
        Paper.play(Chime.LEARNT, 1, 0.9f);
        Guide.practised(id);
    }

    final void touched() {
        idle = Light.time();
    }

    /** Something said in passing, before the sentence it was at comes back. */
    final void aside(String key) {
        aside = key;
        asideAt = Light.time();
    }

    private void again() {
        step = 0;
        done = false;
        won = -100;
        opened(0);
        reset();
    }

    /** Its leaf was opened: it stands up after that many seconds. */
    void opened(float wait) {
        opened = Light.time() + wait;
        idle = opened;
        said = "";
    }

    // ---- on the leaf

    void draw(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        double now = Light.time();
        dt = (float) Mth.clamp(now - last, 0, 0.1);
        last = now;
        left = x;
        top = y + HEAD;
        if (now < opened) return;
        up = Motion.beat((float) (now - opened), 0, 0, 0.32f, 1.12f, 0.5f, 0.97f, 0.62f, 1);
        point(mouseX, mouseY);
        header(g, x, y);
        float win = Mth.clamp((float) (now - won) / 1.1f, 0, 1);
        g.pose().pushPose();
        g.pose().translate(x, top, 0);
        circle(g, win);
        scene(g);
        g.flush();
        if (win < 1) burst(g, win);
        if (!done && !down && now - idle > 2.4) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 170);
            hint(g, (float) ((now - idle - 2.4) / 2.4 % 1));
            g.flush();
            g.pose().popPose();
        }
        g.pose().popPose();
        talk(g, x, top + HIGH + 3, mouseX, mouseY);
    }

    private void point(double x, double y) {
        mx = (float) x - left;
        my = (float) y - top;
        inside = mx >= -4 && mx < WIDE + 4 && my >= 0 && my < HIGH;
    }

    /** What it is, how much of it is done, and the way to do it once more. */
    private void header(GuiGraphics g, int x, int y) {
        var font = Minecraft.getInstance().font;
        g.drawString(font, head(), x, y, Reading.RUST, false);
        g.fill(x, y + 10, x + (int) (WIDE * Math.min(1, up)), y + 11, 0x508E2A22);
        if (done) {
            var c = Component.translatable("runo.lesson.again");
            int w = font.width(c);
            g.drawString(font, c, x + WIDE - w, y, mx >= WIDE - w - 2 && mx < WIDE + 2 && my >= -HEAD - 1 && my < -2 ? Reading.RUST : Reading.FAINT, false);
            return;
        }
        for (int i = 0; i < steps; i++) {
            float at = x + WIDE - 5 - (steps - 1 - i) * 11;
            boolean now = i == step;
            Pen.mark(g, at, y + 4, i < step ? 6 : now ? 5 + 1.5f * Light.pulse(5, 0) : 4, 0, Light.GEM, Light.fade(i < step || now ? Pen.AMBER : Reading.FAINT, i < step || now ? 1 : 0.55f));
        }
        Pen.flush(g);
    }

    /** The ring of runes it stands on, which wakes up when the lesson is over. */
    private void circle(GuiGraphics g, float win) {
        float t = (float) (Light.time() % 1000), cx = WIDE / 2f, lit = done ? 1 : 0.35f + 0.1f * Light.pulse(2, 0);
        int ink = Light.mix(Reading.FAINT, Pen.AMBER, done ? 1 : 0.3f);
        for (int i = 0; i < 12; i++) {
            float a = i * Mth.TWO_PI / 12 + t * (done ? 0.5f : 0.14f);
            Pen.mark(g, cx + Mth.cos(a) * 57 * up, MID + 2 + Mth.sin(a) * 28 * up, 6.5f, 4.6f, 0, Light.GLYPH + i, Light.fade(ink, lit * ring * Math.min(1, up)));
        }
        if (win < 1) Pen.mark(g, cx, MID, 30 + 60 * win, 15 + 30 * win, 0, Light.RING, Light.fade(Pen.EMBER, 1 - win));
        Pen.flush(g);
    }

    private void burst(GuiGraphics g, float win) {
        if (Config.EFFECTS.get() == 0) return;
        g.pose().pushPose();
        g.pose().translate(0, 0, 165);
        for (int i = 0; i < 34; i++) {
            float a = i * 2.4f, r = (24 + i % 7 * 7) * (1 - (1 - win) * (1 - win));
            Pen.mark(g, WIDE / 2f + Mth.cos(a) * r, 56 + Mth.sin(a) * r * 0.75f - 26 * win + 34 * win * win, (i % 4 == 0 ? 7 : 3) * (1 - win), a + win * 3, i % 4 == 0 ? Light.GLYPH + i % 12 : Light.GEM, Light.fade(i % 3 == 0 ? Pen.AMBER : Pen.EMBER, 1 - win));
        }
        Pen.flush(g);
        g.pose().popPose();
    }

    /** What it says, written anew every time it changes. */
    private void talk(GuiGraphics g, int x, int y, int mouseX, int mouseY) {
        var font = Minecraft.getInstance().font;
        if (aside != null && Light.time() - asideAt > 2.6) aside = null;
        var key = aside != null ? aside : words();
        if (!key.equals(said)) {
            said = key;
            pen.start(false, 0);
        }
        var rows = aside == null ? rows() : List.<Hints.Row>of();
        if (!rows.isEmpty()) {
            rows(g, rows, x, y);
            nextY = -1;
            return;
        }
        // What takes more room than there is, in the languages with the longest words, is written smaller.
        var text = Component.literal("").append(Words.fill(key, KEY));
        float k = size(text);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        pen.begin(g);
        int at = 0;
        for (var line : font.split(text, (int) (WIDE / k))) {
            pen.text(line, 0, at, aside != null ? Reading.RUST : Reading.INK);
            at += 10;
        }
        g.flush();
        pen.end();
        g.pose().popPose();
        y += (int) (at * k);
        nextY = -1;
        if (!done || next == null || !pen.finished()) return;
        y += 4;
        var lines = font.split(next, WIDE - 12);
        nextY = y;
        nextHigh = 10 * lines.size();
        boolean over = onNext(mouseX, mouseY);
        k = Light.pulse(4, 0);
        g.blit(Paper.TEX, x + WIDE - 12 + (int) (2 * k), y - 1, 403, 112, 12, 10, 512, 512);
        for (var line : lines) {
            g.drawString(font, line, x, y, 0xFF000000 | Light.mix(Reading.RUST, Pen.AMBER, over ? 1 : 0.8f * k), false);
            if (over) g.fill(x, y + 9, x + font.width(line), y + 10, Reading.RUST);
            y += 10;
        }
    }

    /** What the drawing on that land cuts and what it places, over it. */
    static void bill(GuiGraphics g, Plot land, int y) {
        var bill = land.bill();
        if (bill[0] + bill[1] > 0) bill(g, bill[0], bill[1], y);
    }

    static void bill(GuiGraphics g, int cut, int placed, int y) {
        var font = Minecraft.getInstance().font;
        var out = Component.translatable("runo.bill.cuts", cut);
        var in = Component.translatable("runo.bill.fills", placed);
        float k = Math.min(1, WIDE / (font.width(out) + font.width(in) + 8f));
        g.pose().pushPose();
        g.pose().translate(0, y, 0);
        g.pose().scale(k, k, 1);
        g.drawString(font, out, 0, 0, Reading.RUST, false);
        g.drawString(font, in, (int) (WIDE / k) - font.width(in), 0, 0xFF2F6FA8, false);
        g.pose().popPose();
    }

    /** How large that can be written and still have room. */
    private static float size(Component text) {
        float k = 1;
        while (k > 0.65f && Minecraft.getInstance().font.split(text, (int) (WIDE / k)).size() * 10 * k > ROOM) k -= 0.05f;
        return k;
    }

    // ---- a gesture and what it does, on each line

    /** How large the words can be written beside the pictures and still have room. */
    private static float size(List<Hints.Row> rows) {
        float k = 1;
        while (k > 0.65f && (tight(rows, k) && k > 0.8f || high(rows, k) > ROOM)) k -= 0.05f;
        return k;
    }

    private static boolean tight(List<Hints.Row> rows, float k) {
        return rows.stream().anyMatch(r -> Minecraft.getInstance().font.width(r.says()) * k > WIDE - keys(rows, r));
    }

    /** Where the words of that line begin: the same place for all, but further on for those with a key to hold besides, or the leaf would be too narrow for the others. */
    private static int keys(List<Hints.Row> rows, Hints.Row one) {
        return rows.stream().filter(r -> r.cue().sneak() == one.cue().sneak()).mapToInt(r -> r.cue().wide(Minecraft.getInstance().font)).max().orElse(0) + Cue.SIGN + 4;
    }

    private static int high(List<Hints.Row> rows, float k) {
        return rows.stream().mapToInt(r -> high(r, WIDE - keys(rows, r), k)).sum();
    }

    private static int high(Hints.Row r, int room, float k) {
        return Math.max(14, Math.round(Minecraft.getInstance().font.split(r.says(), (int) (room / k)).size() * 9 * k) + 4);
    }

    private void rows(GuiGraphics g, List<Hints.Row> rows, int x, int y) {
        var font = Minecraft.getInstance().font;
        int at = 0;
        float k = size(rows);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1);
        pen.begin(g);
        for (var r : rows) {
            int keys = keys(rows, r), high = high(r, WIDE - keys, k);
            var lines = font.split(r.says(), (int) ((WIDE - keys) / k));
            float in = pen.thing(3);
            g.pose().pushPose();
            g.pose().scale(1 / k, 1 / k, 1);
            r.cue().draw(g, font, keys - 4 - Cue.SIGN - r.cue().wide(font), at + (high - Cue.HIGH) / 2, false, 9, 0, in, Cue.Ink.PAPER);
            if (at > 0) g.fill(0, at, WIDE, at + 1, Light.fade(Reading.FAINT, 0.22f * in));
            g.pose().popPose();
            for (int i = 0; i < lines.size(); i++) pen.text(lines.get(i), keys / k, (at + (high - lines.size() * 9 * k) / 2 + i * 9 * k + 1) / k, Reading.INK);
            at += high;
        }
        g.flush();
        pen.end();
        g.pose().popPose();
    }

    private boolean onNext(double x, double y) {
        return nextY >= 0 && x >= left - 2 && x < left + WIDE + 2 && y >= nextY - 1 && y < nextY + nextHigh;
    }

    // ---- the pointer, in the coordinates of the screen

    /** Whether the click was for it. */
    boolean click(double x, double y, int button) {
        if (Light.time() < opened) return false;
        if (onNext(x, y) && go != null) {
            go.run();
            return true;
        }
        point(x, y);
        if (done && mx >= WIDE - Minecraft.getInstance().font.width(Component.translatable("runo.lesson.again")) - 2 && mx < WIDE + 2 && my >= -HEAD - 1 && my < -2) {
            again();
            return true;
        }
        if (!inside) {
            pen.finish();
            return false;
        }
        touched();
        var o = Minecraft.getInstance().options;
        down = press(Keys.PAGES.matchesMouse(button) ? PAGES : o.keyAttack.matchesMouse(button) || !o.keyUse.matchesMouse(button) && button == 0 ? HIT : USE);
        return true;
    }

    void let() {
        if (!down) return;
        down = false;
        touched();
        release();
    }

    boolean scroll(int by) {
        if (!inside || Light.time() < opened || !wheel(by)) return false;
        touched();
        return true;
    }

    boolean typed(int key, int scan) {
        if (Light.time() < opened || !key(key, scan)) return false;
        touched();
        return true;
    }

    // ---- the keys that are down, which the game does not follow while a screen is open

    private static final Map<InputConstants.Key, Double> DOWN = new HashMap<>();
    private static double wheeled = -10;

    static void keyDown(InputConstants.Key k) {
        DOWN.putIfAbsent(k, Light.time());
    }

    static void keyUp(InputConstants.Key k) {
        DOWN.remove(k);
    }

    static void noKeys() {
        DOWN.clear();
    }

    static void wheeled() {
        wheeled = Light.time();
    }

    /** How long it has been down, in seconds, or -1. */
    static float held(KeyMapping k) {
        var since = DOWN.get(k.getKey());
        return since == null ? -1 : (float) (Light.time() - since);
    }

    /** How brightly a line of the table of keys has to shine. */
    static float pressed(String name) {
        var o = Minecraft.getInstance().options;
        float wheel = Mth.clamp(1 - (float) (Light.time() - wheeled) / 0.7f, 0, 1), book = held(Keys.BOOK);
        boolean sneak = held(o.keyShift) >= 0;
        return switch (name) {
            case "use" -> held(o.keyUse) >= 0 ? 1 : 0;
            case "hit" -> held(o.keyAttack) >= 0 ? 1 : 0;
            case "sneakwheel" -> sneak ? Math.max(0.4f, wheel) : 0;
            case "numbers" -> {
                for (var k : o.keyHotbarSlots) if (held(k) >= 0) yield 1;
                yield sneak || held(o.keySprint) >= 0 ? 0 : wheel;
            }
            case "book" -> book >= 0 && !sneak ? 1 : 0;
            case "bar" -> held(Keys.BAR) >= 0 ? 1 : held(o.keySprint) >= 0 && !sneak ? Math.max(0.4f, wheel) : 0;
            case "tools" -> held(Keys.TOOLS) >= 0 ? 1 : 0;
            case "pages" -> held(Keys.PAGES) >= 0 ? 1 : 0;
            case "blocks" -> held(Keys.BLOCKS) >= 0 ? 1 : 0;
            case "pick" -> held(o.keyPickItem) >= 0 ? 1 : 0;
            case "sneakbook" -> book >= 0 && sneak ? 1 : 0;
            case "execute" -> held(Keys.EXECUTE) >= 0 ? 1 : 0;
            case "undo" -> held(Keys.UNDO) >= 0 && !net.minecraft.client.gui.screens.Screen.hasControlDown() ? 1 : 0;
            case "redo" -> held(Keys.REDO) >= 0 || held(Keys.UNDO) >= 0 && net.minecraft.client.gui.screens.Screen.hasControlDown() && net.minecraft.client.gui.screens.Screen.hasShiftDown() ? 1 : 0;
            case "clear" -> held(Keys.CLEAR) >= 0 ? 1 : 0;
            case "mode" -> held(Keys.MODE) >= 0 ? 1 : 0;
            default -> 0;
        };
    }

    // ---- drawing in the round

    /** From here on one unit is a block, seen from above and a little from the side, with the middle of a piece of land in the middle. */
    final void enter(GuiGraphics g, float size, float wide, float deep) {
        g.flush();
        var ps = g.pose();
        ps.pushPose();
        ps.translate(WIDE / 2f, MID, 62);
        ps.scale(size, -size, size);
        ps.mulPose(Axis.XP.rotationDegrees(36));
        ps.mulPose(Axis.YP.rotationDegrees(-32));
        ps.scale(1, Math.max(0.02f, up), 1);
        ps.translate(-wide / 2, 0, -deep / 2);
        view = new Matrix4f().translate(WIDE / 2f, MID, 62).scale(size, -size, size).rotateX(36 * Mth.DEG_TO_RAD).rotateY(-32 * Mth.DEG_TO_RAD).scale(1, Math.max(0.02f, up), 1).translate(-wide / 2, 0, -deep / 2);
        lights();
    }

    static void leave(GuiGraphics g) {
        g.flush();
        g.pose().popPose();
        Lighting.setupFor3DItems();
    }

    /** From above, from the left, and a little from the front. */
    static void lights() {
        RenderSystem.setShaderLights(new Vector3f(-0.41f, -0.5f, 0.76f).normalize(), new Vector3f(0.8f, -0.6f, 0.6f).normalize());
    }

    final Vector3f where(float x, float y, float z) {
        return view.transformPosition(new Vector3f(x, y, z));
    }

    static void kit(GuiGraphics g, float glow, Consumer<Kit> what) {
        Kit.draw(g.pose(), new Matrix4f(), g.bufferSource(), LightTexture.FULL_BRIGHT, glow, what);
        g.flush();
    }

    /** The grimoire, seen from the front: closed, or open towards the reader. */
    static void book(GuiGraphics g, int cover, float x, float y, float size, float open, float glow, float... flips) {
        g.flush();
        lights();
        var ps = g.pose();
        ps.pushPose();
        ps.translate(x, y, 62);
        ps.scale(size, -size, size);
        ps.mulPose(new Quaternionf(CLOSED).slerp(OPEN, Motion.ease(open)));
        ps.translate(0, -0.21f * (1 - open), 0);
        float lies = BookModel.breathe(open, 0);
        var pages = BookModel.pages(flips, open, 0);
        BookModel.draw(ps, g.bufferSource().getBuffer(BookModel.type(cover)), LightTexture.FULL_BRIGHT, lies, pages);
        BookModel.shine(ps, g.bufferSource(), cover, lies, pages, glow);
        g.flush();
        ps.popPose();
        Lighting.setupFor3DItems();
    }

    static void item(GuiGraphics g, ItemStack s, float x, float y, float size, float turn) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(turn));
        g.pose().scale(size, size, 1);
        g.renderItem(s, -8, -8);
        g.pose().popPose();
    }

    // ---- things that can be taken from one place to another

    static final class Thing {
        final ItemStack item;
        final float homeX, homeY, toX, toY;
        float x, y;
        boolean there;

        Thing(ItemStack item, float homeX, float homeY, float toX, float toY) {
            this.item = item;
            this.homeX = x = homeX;
            this.homeY = y = homeY;
            this.toX = toX;
            this.toY = toY;
        }
    }

    final List<Thing> things = new ArrayList<>();
    @Nullable private Thing carried;
    private float fromX, fromY;

    /** Dragging it works, and so does touching it and then the place it goes to. */
    final boolean take(Thing t) {
        if (carried != null) {
            drop();
            return false;
        }
        if (t.there || Math.hypot(mx - t.x, my - t.y) > 13) return false;
        carried = t;
        fromX = mx;
        fromY = my;
        Paper.play(Chime.TOUCH, 1, 0.7f);
        return true;
    }

    final void put() {
        if (carried != null && Math.hypot(mx - fromX, my - fromY) > 6) drop();
    }

    private void drop() {
        var t = carried;
        carried = null;
        if (Math.hypot(mx - t.toX, my - t.toY) < 22) {
            t.there = true;
            arrived(t);
        }
    }

    void arrived(Thing t) {}

    final void drawThings(GuiGraphics g, @Nullable Thing wanted) {
        float k = 1 - (float) Math.exp(-dt * 16), t = (float) (Light.time() % 1000);
        for (var a : things) {
            boolean mine = a == carried;
            float tx = mine ? mx : a.there ? a.toX : a.homeX, ty = mine ? my : a.there ? a.toY : a.homeY;
            a.x += (tx - a.x) * (mine ? Math.min(1, k * 2.5f) : k);
            a.y += (ty - a.y) * (mine ? Math.min(1, k * 2.5f) : k);
            boolean asked = a == wanted && !a.there;
            if (asked) {
                Pen.mark(g, a.x, a.y, 13 + 2 * Light.pulse(4, 0), t * 0.6f, Light.RING, Light.fade(Pen.AMBER, mine ? 0.9f : 0.55f));
                if (mine) Pen.mark(g, a.toX, a.toY, 13 + 3 * Light.pulse(6, 0), 0, Light.RING, Light.fade(Pen.EMBER, 0.9f));
                Pen.flush(g);
            }
            item(g, a.item, a.x, a.y + (asked && !mine ? 1.5f * Mth.sin(t * 3) : 0), mine ? 1.25f : 1, mine ? 8 * Mth.sin(t * 5) : 0);
        }
    }

    final void showTaking(GuiGraphics g, Thing a, float t) {
        sweep(g, t, HIT, a.homeX + 5, a.homeY + 8, a.toX + 5, a.toY + 8);
        float k = Motion.beat(t, 0.2f, 0, 0.75f, 1);
        if (t > 0.16f && t < 0.85f) {
            g.pose().pushPose();
            g.pose().translate(0, 0, -5);
            item(g, a.item, Mth.lerp(k, a.homeX, a.toX), Mth.lerp(k, a.homeY, a.toY), 0.8f, 0);
            g.pose().popPose();
        }
    }

    // ---- showing how

    /** A mouse of paper and light, with the button that has to be pressed. */
    static void mouse(GuiGraphics g, float x, float y, int button, boolean pressed, float alpha) {
        if (alpha < 0.05f) return;
        int line = Light.fade(0x3A2417, alpha), body = Light.fade(0xF6E8C4, 0.95f * alpha), lit = Light.fade(pressed ? 0xFF8A1E : 0xE9B45A, alpha);
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        if (pressed) Pen.mark(g, button == HIT ? -3 : button == USE ? 3.5f : 0.5f, -3, 10, 0, Light.RING, Light.fade(Pen.AMBER, 0.9f * alpha));
        Pen.flush(g);
        g.fill(-5, -7, 6, 9, line);
        g.fill(-6, -5, 7, 7, line);
        g.fill(-4, -6, 5, 8, body);
        g.fill(-5, -4, 6, 6, body);
        if (button == HIT) g.fill(-5, -5, 0, 0, lit);
        if (button == USE) g.fill(1, -5, 6, 0, lit);
        g.fill(-5, 0, 6, 1, line);
        g.fill(0, -6, 1, 0, line);
        if (button == WHEEL) g.fill(-1, -4, 2, -1, lit);
        g.flush();
        g.pose().popPose();
    }

    /** Whatever a key is on: a button of the mouse, or a cap. */
    static void pressing(GuiGraphics g, KeyMapping k, float x, float y, float t) {
        int b = k.matchesMouse(0) ? HIT : k.matchesMouse(1) ? USE : k.matchesMouse(2) ? WHEEL : NONE;
        if (b == NONE) cap(g, Words.key(k), x, y, t, false);
        else mouse(g, x, y, b, t % 0.5f > 0.25f, 1);
    }

    /** A gesture with it: comes in, presses, goes from one place to the other, lets go. */
    static void sweep(GuiGraphics g, float t, int button, float x0, float y0, float x1, float y1) {
        float k = Motion.beat(t, 0.2f, 0, 0.75f, 1), alpha = Math.min(1, Math.min(t * 8, (1 - t) * 6));
        mouse(g, Mth.lerp(k, x0, x1), Mth.lerp(k, y0, y1), button, button != NONE && t > 0.16f && t < 0.8f, alpha);
    }

    /** The cap of a key, going down and up; held down, it only goes down once. */
    static void cap(GuiGraphics g, Component name, float x, float y, float t, boolean hold) {
        var font = Minecraft.getInstance().font;
        boolean pressed = hold ? t > 0.25f && t < 0.9f : t % 0.5f > 0.25f;
        int w = Math.max(15, font.width(name) + 9), d = pressed ? 2 : 0;
        g.pose().pushPose();
        g.pose().translate(x - w / 2f, y - 9, 0);
        if (pressed) Pen.mark(g, w / 2f, 9, w * 0.95f, 14, 0, Light.RING, Light.fade(Pen.AMBER, 0.8f));
        Pen.flush(g);
        g.fill(0, 2, w, 18, 0xFF3A2417);
        g.fill(1, 1 + d, w - 1, 15 + d, 0xFFB98F55);
        g.fill(2, d + 1, w - 2, 13 + d, pressed ? 0xFFFFC46A : 0xFFF6E8C4);
        g.drawString(font, name, (w - font.width(name)) / 2 + 1, 3 + d, Reading.INK, false);
        g.flush();
        g.pose().popPose();
    }
}
