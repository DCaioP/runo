package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.Lighting;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.client.model.data.ModelData;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import runo.core.BlockMap;
import runo.core.Joints;
import runo.core.Mold;
import runo.core.Op;
import runo.core.View;
import runo.net.ToClient;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;

/**
 * Where the ways of the trail are designed. On the left a way is seen from behind, cut across, and painted block by block, all along it or in one slice only;
 * on the right it stands as it will be, over the molds there are in the book.
 */
final class MoldScreen extends Screen {
    private static final int LEFT = Reading.LEFT, RIGHT = Reading.RIGHT, WIDE = Reading.WIDE, INK = Reading.INK, FAINT = Reading.FAINT, RUST = Reading.RUST, LEAF = Reading.LEAF;
    /** The places of the mold, on the left leaf: how large each is, and where the first one begins. */
    static final int CELL = 10, GRID_X = LEFT + (WIDE - Mold.WIDE * CELL) / 2, GRID_Y = 42, FEET_Y = GRID_Y + Mold.HIGH * CELL + 2;
    static final int SLICES_Y = 156, PAINTS_Y = 171, PAINT = 19, PAINTS = 5;
    private static final int SHOWN_Y = 26, SHOWN_H = 80, LIST_Y = 110, LINE = 11, LINES = 7;
    private static final int COLS = 6, ROWS = 8, FOUND_Y = 42;
    private static final int PAINTING = InputConstants.MOUSE_BUTTON_LEFT, RUBBING = InputConstants.MOUSE_BUTTON_RIGHT, TAKING = InputConstants.MOUSE_BUTTON_MIDDLE;
    private static final int STEPS = 60;

    private record Word(int x, int y, int room, boolean right, Component text, BooleanSupplier on, int color, Runnable go) {
        int wide(net.minecraft.client.gui.Font f) {
            return Math.min(room, f.width(text));
        }
    }

    // ---- kept while the game is open
    /** What is painted with: the block chosen last is the one in use. */
    @Nullable private static BlockState paint;
    private static final List<BlockState> TAKEN = new ArrayList<>();
    private static boolean mirrored = true;

    private final Paper paper = new Paper();
    private final List<Word> words = new ArrayList<>();
    private final ArrayDeque<Mold> back = new ArrayDeque<>(), ahead = new ArrayDeque<>();
    private EditBox name, search;
    private int left, top, slice = Mold.ALL, scroll, from;
    /** The button that is down over the places, and the last place it went over. */
    private int button = -1, lastSide = 99, lastUp = 99;
    private boolean picking, naming;
    /** What it was before the stroke that goes on. */
    @Nullable private Mold before;
    /** Which mold still has to be told to the server, and since when; and which is about to be thrown away. */
    private int untold = -1, sure = -1;
    private long toldAt, sureAt;
    @Nullable private Component note;
    private double noteAt;
    // The model, for as long as nothing changes.
    @Nullable private Mold built;
    private int builtWay = -1;
    private BlockMap model = new BlockMap();
    private BlockPos size = BlockPos.ZERO;
    private float turn;
    private boolean turning;
    // The blocks there are to choose from.
    private final List<Block> all = Mold.all();
    private final Map<Item, Integer> bag = new HashMap<>();
    private List<Block> found = List.of();
    @Nullable private String asked;

    private MoldScreen() {
        super(tr("screen.molds"));
    }

    static void open() {
        var mc = Minecraft.getInstance();
        if (ClientBook.book == null) return;
        if (mc.screen == null) mc.setScreen(new MoldScreen());
        else mc.pushGuiLayer(new MoldScreen()); // over the book, which is there again afterwards
    }

    private static Component tr(String key, Object... with) {
        return Component.translatable("runo." + key, with);
    }

    static Component called(Mold m) {
        return m.name.startsWith(Mold.READY) ? Component.translatable(m.name) : Component.literal(m.name);
    }

    @Nullable
    private static Mold mold() {
        int i = ClientBook.molded;
        return i < 0 || i >= ClientBook.molds.size() ? null : ClientBook.molds.get(i);
    }

    @Override
    protected void init() {
        left = (width - Paper.WIDTH) / 2;
        top = (height - Paper.TALL) / 2;
        name = new EditBox(font, left + LEFT, top + 26, WIDE, 12, tr("screen.molds.name"));
        name.setMaxLength(Mold.NAME);
        name.setResponder(s -> {
            var m = mold();
            if (!naming && m != null && !s.isBlank() && !s.equals(called(m).getString())) change(m.named(s.trim()));
        });
        addRenderableWidget(name);
        var had = search == null ? "" : search.getValue();
        search = new EditBox(font, left + RIGHT, top + 26, WIDE, 12, tr("screen.choose.search"));
        search.setMaxLength(40);
        search.setHint(tr("screen.choose.search"));
        search.setValue(had);
        addRenderableWidget(search);
        show();
        pick(picking);
    }

    /** Another mold is on the leaf, or none. */
    private void show() {
        var m = mold();
        naming = true; // these letters come from the mold, and are not a new name for it
        name.setValue(m == null ? "" : called(m).getString());
        name.moveCursorToStart();
        naming = false;
        name.visible = m != null;
        slice = Mold.ALL;
        from = 0;
        back.clear();
        ahead.clear();
        if (m == null) pick(false);
        else if (paint == null || !paints().contains(paint)) paint = paints().stream().findFirst().orElse(Blocks.STONE_BRICKS.defaultBlockState());
    }

    private void pick(boolean on) {
        picking = on;
        search.visible = on;
        search.setFocused(on);
        if (on) setFocused(search);
        if (!on) search.setValue("");
        asked = null;
        scroll = 0;
    }

    private void say(String key, Object... with) {
        note = tr(key, with);
        noteAt = Light.time();
    }

    // ---- changing it

    private void change(Mold to) {
        int i = ClientBook.molded;
        if (to == mold() || i < 0) return;
        if (untold >= 0 && untold != i) tell();
        ClientBook.molds.set(i, to);
        untold = i;
        toldAt = ClientBook.ticks;
    }

    /** One step, that can be taken back. */
    private void step(Mold to) {
        var was = mold();
        if (was == null || to == was) return;
        remember(was);
        change(to);
    }

    private void remember(Mold was) {
        back.push(was);
        while (back.size() > STEPS) back.removeLast();
        ahead.clear();
    }

    private void undo(ArrayDeque<Mold> some, ArrayDeque<Mold> other) {
        var was = mold();
        if (was == null || some.isEmpty()) return;
        other.push(was);
        change(some.pop());
        slice = Math.min(slice, mold().length - 1);
        naming = true;
        name.setValue(called(mold()).getString());
        naming = false;
        Chime.note(some.size() % 8, 0.4f);
    }

    private void tell() {
        if (untold >= 0 && untold < ClientBook.molds.size()) ClientBook.keep(untold, ClientBook.molds.get(untold));
        untold = -1;
    }

    private void use(int i) {
        tell();
        ClientBook.mold(i);
        pick(false);
        show();
    }

    private void add(Mold m) {
        if (ClientBook.molds.size() >= Mold.MOST) {
            say("screen.molds.full", Mold.MOST);
            return;
        }
        tell();
        ClientBook.keep(ClientBook.molds.size(), m);
        use(ClientBook.molds.size() - 1);
        from = Math.max(0, ClientBook.molds.size() + 1 - LINES);
    }

    /** What the Stake marked in the world, seen by whoever stands before it. */
    private void fromWorld() {
        var box = ClientBook.selection();
        var mc = Minecraft.getInstance();
        if (box == null || mc.level == null) {
            say("screen.molds.no_area");
            return;
        }
        var m = Mold.of(new View(mc.level, null), box, mc.player.getDirection(), tr("screen.molds.new", ClientBook.molds.size() + 1).getString());
        if (m == null) say("screen.molds.too_large", Mold.WIDE, Mold.HIGH, Mold.LONG);
        else add(m);
    }

    private void drop() {
        if (sure != ClientBook.molded || ClientBook.ticks - sureAt > 60) {
            sure = ClientBook.molded;
            sureAt = ClientBook.ticks;
            return;
        }
        sure = untold = -1;
        ClientBook.keep(ClientBook.molded, null);
        show();
    }

    @Override
    public void tick() {
        name.tick();
        search.tick();
        if (untold >= 0 && ClientBook.ticks - toldAt > 10 && button < 0) tell();
        if (!ClientBook.open()) onClose();
    }

    @Override
    public void removed() {
        tell();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ---- what it looks like

    @Override
    public void render(@NotNull GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        words.clear();
        Paper.book(g, left, top, false);
        var m = mold();
        head(g, tr("screen.molds"), LEFT, mx, my);
        if (m == null) {
            int y = 34;
            for (var l : font.split(tr("screen.molds.none"), WIDE)) {
                g.drawString(font, l, left + LEFT, top + y, FAINT, false);
                y += 10;
            }
        } else {
            places(g, m, mx, my);
            slices(g, m, mx, my);
            paints(g, mx, my);
            word(LEFT, 193, 62, false, tr(mirrored ? "screen.molds.mirror" : "screen.molds.no_mirror"), () -> true, mirrored ? LEAF : FAINT, () -> mirrored = !mirrored);
            word(LEFT + WIDE - 52, 193, 52, true, tr("screen.undo"), () -> !back.isEmpty(), 0, () -> undo(back, ahead));
            var says = note != null && Light.time() - noteAt < 4 ? note : tr("screen.molds.how");
            int y = 204;
            for (var l : font.split(says, WIDE * 4 / 3).stream().limit(2).toList()) {
                small(g, l, LEFT, y, says == note ? RUST : FAINT);
                y += 7;
            }
        }
        if (picking) picker(g, mx, my);
        else shelf(g, m, mx, my);
        for (var w : words) {
            boolean on = w.on.getAsBoolean(), over = on && over(w, mx, my);
            int x = w.right ? w.x + w.room - w.wide(font) : w.x;
            Hud.fit(g, font, over ? w.text.copy().withStyle(ChatFormatting.UNDERLINE) : w.text, left + x, top + w.y, w.room, 1, !on ? 0xFFB8A27A : over ? RUST : w.color != 0 ? w.color : 0xFF7D3A22);
        }
        paper.sheet(g, left, top, Paper.TALL);
        super.render(g, mx, my, partial);
    }

    private void head(GuiGraphics g, Component c, int x, int mx, int my) {
        Hud.fit(g, font, c, left + x, top + 12, WIDE - Seal.ROOM, 1, RUST);
        g.fill(left + x, top + 22, left + x + WIDE, top + 23, 0x508E2A22);
        if (x != LEFT) return;
        var s = help(c);
        s.draw(g, RUST, Pen.AMBER, mx, my);
        if (s.over(mx, my)) setTooltipForNextRenderPass(List.of(s.says()));
    }

    private Seal help(Component c) {
        return new Seal(left + LEFT, top + 12, Math.min(WIDE, font.width(c) + Seal.ROOM), "runo.guide.molds.2");
    }

    private void small(GuiGraphics g, net.minecraft.util.FormattedCharSequence l, int x, int y, int rgb) {
        g.pose().pushPose();
        g.pose().translate(left + x, top + y, 0);
        g.pose().scale(0.75f, 0.75f, 1);
        g.drawString(font, l, 0, 0, rgb, false);
        g.pose().popPose();
    }

    private void word(int x, int y, int room, boolean right, Component c, BooleanSupplier on, int color, Runnable go) {
        words.add(new Word(x, y, room, right, c, on, color, go));
    }

    private boolean over(Word w, double mx, double my) {
        int x = w.right ? w.x + w.room - w.wide(font) : w.x;
        return mx >= left + x - 2 && mx < left + x + w.wide(font) + 2 && my >= top + w.y - 2 && my < top + w.y + 9;
    }

    private boolean over(int x, int y, int w, int h, double mx, double my) {
        return mx >= left + x && mx < left + x + w && my >= top + y && my < top + y + h;
    }

    /** What is there in the slice that is chosen; with all of them chosen, what is there in most of them, or else in any. */
    @Nullable
    private BlockState at(Mold m, int side, int up) {
        if (slice != Mold.ALL) return m.at(side, up, slice);
        var n = new HashMap<BlockState, Integer>();
        for (int j = 0; j < m.length; j++) if (m.at(side, up, j) != null) n.merge(m.at(side, up, j), 1, Integer::sum);
        return n.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }

    /** Whether it is so all along. */
    private static boolean even(Mold m, int side, int up) {
        for (int j = 1; j < m.length; j++) if (m.at(side, up, j) != m.at(side, up, 0)) return false;
        return true;
    }

    private void places(GuiGraphics g, Mold m, int mx, int my) {
        int x0 = left + GRID_X, y0 = top + GRID_Y, floor = y0 + Mold.UP * CELL, x1 = x0 + Mold.WIDE * CELL, y1 = y0 + Mold.HIGH * CELL;
        g.fill(x0 - 1, y0 - 1, x1 + 1, y1 + 1, 0x90704A2C);
        g.fill(x0, y0, x1, floor, 0xFFDCE6E4);
        g.fill(x0, floor, x1, floor + CELL, 0xFFC8B183);
        g.fill(x0, floor + CELL, x1, y1, 0xFFB49A6C);
        for (int i = 1; i < Mold.WIDE; i++) g.fill(x0 + i * CELL, y0, x0 + i * CELL + 1, y1, 0x18402A18);
        for (int j = 1; j < Mold.HIGH; j++) g.fill(x0, y0 + j * CELL, x1, y0 + j * CELL + 1, 0x18402A18);
        g.fill(x0 + Mold.HALF * CELL, y0, x0 + (Mold.HALF + 1) * CELL + 1, y1, 0x14A0440F); // the middle
        int hs = side(mx), hu = up(my);
        boolean hot = over(GRID_X, GRID_Y, Mold.WIDE * CELL, Mold.HIGH * CELL, mx, my);
        Lighting.setupForFlatItems();
        for (int side = -Mold.HALF; side <= Mold.HALF; side++)
            for (int up = -Mold.DOWN; up <= Mold.UP; up++) {
                var s = at(m, side, up);
                if (s != null) block(g, s, x0 + (side + Mold.HALF) * CELL, y0 + (Mold.UP - up) * CELL, CELL);
            }
        g.flush();
        Lighting.setupFor3DItems();
        g.pose().pushPose();
        g.pose().translate(0, 0, 160);
        for (int side = -Mold.HALF; side <= Mold.HALF; side++)
            for (int up = -Mold.DOWN; up <= Mold.UP; up++) {
                int x = x0 + (side + Mold.HALF) * CELL, y = y0 + (Mold.UP - up) * CELL;
                if (slice == Mold.ALL && !even(m, side, up)) g.fill(x + CELL - 3, y + 1, x + CELL, y + 4, 0xFFE8902A); // not in every slice
                if (hot && up == hu && (side == hs || mirrored && side == -hs)) frame(g, x, y, CELL + 1, CELL + 1, side == hs ? 0xFFB5661A : 0x90B5661A);
            }
        for (int side = -Mold.HALF; side <= Mold.HALF; side++) { // what goes on down to the ground
            int x = x0 + (side + Mold.HALF) * CELL, y = top + FEET_Y;
            boolean on = foot(m, side), over = over(GRID_X, FEET_Y - 1, Mold.WIDE * CELL, 9, mx, my) && (side == hs || mirrored && side == -hs);
            for (int i = 0; i < 4; i++) g.fill(x + 2 + i, y + i + 1, x + CELL - 1 - i, y + i + 2, on ? RUST : over ? 0xFFB5661A : 0x40704A2C);
        }
        g.pose().popPose();
        if (over(GRID_X, FEET_Y - 1, Mold.WIDE * CELL, 9, mx, my)) setTooltipForNextRenderPass(font.split(tr("screen.molds.foot"), 180));
        if (!hot || button >= 0) return;
        var s = at(m, hs, hu);
        if (s == null) return;
        var tip = new ArrayList<Component>(List.of(s.getBlock().getName()));
        if (slice == Mold.ALL && !even(m, hs, hu)) tip.add(tr("screen.molds.some").copy().withStyle(ChatFormatting.GOLD));
        if (Mold.turns(s).size() > 1) tip.add(tr("screen.molds.turn").copy().withStyle(ChatFormatting.GRAY));
        setTooltipForNextRenderPass(tip.stream().map(Component::getVisualOrderText).toList());
    }

    private boolean foot(Mold m, int side) {
        if (slice != Mold.ALL) return m.foot(side, slice);
        for (int j = 0; j < m.length; j++) if (m.foot(side, j)) return true;
        return false;
    }

    private static void frame(GuiGraphics g, int x, int y, int w, int h, int argb) {
        g.fill(x, y, x + w, y + 1, argb);
        g.fill(x, y + h - 1, x + w, y + h, argb);
        g.fill(x, y + 1, x + 1, y + h - 1, argb);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }

    /** A block as it is seen from behind, so that it shows how it lies. */
    private static void block(GuiGraphics g, BlockState s, int x, int y, int size) {
        var ps = g.pose();
        ps.pushPose();
        ps.translate(x, y + size, 100);
        ps.scale(size, -size, size);
        Minecraft.getInstance().getBlockRenderer().renderSingleBlock(s, ps, g.bufferSource(), LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
        ps.popPose();
    }

    private static float cut(Mold m) {
        return Math.min(11, (float) WIDE / m.length);
    }

    private void slices(GuiGraphics g, Mold m, int mx, int my) {
        word(LEFT, 145, 70, false, tr("screen.molds.all"), () -> true, slice == Mold.ALL ? LEAF : 0, () -> slice = Mold.ALL);
        var n = Component.literal(String.valueOf(m.length));
        word(LEFT + WIDE - 32, 145, 8, true, Component.literal("−"), () -> m.length > 1, 0, () -> longer(-1));
        g.drawString(font, n, left + LEFT + WIDE - 15 - font.width(n) / 2, top + 145, INK, false);
        word(LEFT + WIDE - 6, 145, 8, false, Component.literal("+"), () -> m.length < Mold.LONG, 0, () -> longer(1));
        if (over(LEFT + WIDE - 32, 143, 34, 11, mx, my)) setTooltipForNextRenderPass(font.split(tr("screen.molds.length"), 180));
        float w = cut(m);
        for (int j = 0; j < m.length; j++) {
            int x = left + LEFT + (int) (j * w), x1 = left + LEFT + (int) ((j + 1) * w) - 1;
            boolean on = slice == j || slice == Mold.ALL, own = false;
            for (int side = -Mold.HALF; side <= Mold.HALF && !own; side++) own = alone(m, side, j);
            g.fill(x, top + SLICES_Y, x1, top + SLICES_Y + 9, slice == j ? 0xFFB5661A : on ? 0xFF8FA05A : 0x50704A2C);
            if (own) g.fill(x + 1, top + SLICES_Y + 3, x1 - 1, top + SLICES_Y + 6, 0xFFE8902A); // something of its own is in it
            if (over(LEFT, SLICES_Y - 1, WIDE, 11, mx, my) && mx >= x && mx <= x1) setTooltipForNextRenderPass(tr("screen.molds.slice", j + 1, m.length));
        }
    }

    private static boolean alone(Mold m, int side, int along) {
        int like = 0;
        for (int j = 0; j < m.length; j++) {
            boolean same = m.foot(side, j) == m.foot(side, along);
            for (int up = -Mold.DOWN; up <= Mold.UP && same; up++) same = m.at(side, up, j) == m.at(side, up, along);
            if (same) like++;
        }
        return like * 2 < m.length;
    }

    private void longer(int by) {
        var m = mold();
        if (m == null) return;
        step(m.length(m.length + by));
        if (slice >= mold().length) slice = Mold.ALL;
        Chime.note(mold().length % 9, 0.4f);
    }

    /** What the mold is made of, and what was taken besides. */
    private List<BlockState> paints() {
        var l = new ArrayList<BlockState>();
        var m = mold();
        if (paint != null && TAKEN.contains(paint)) l.add(paint);
        if (m != null) for (var b : m.kinds()) if (l.stream().noneMatch(s -> s.is(b))) l.add(paint != null && paint.is(b) ? paint : b.defaultBlockState());
        for (var s : TAKEN) if (l.stream().noneMatch(t -> t.is(s.getBlock()))) l.add(s);
        return l;
    }

    private int paintsFrom;

    private void paints(GuiGraphics g, int mx, int my) {
        var l = paints();
        paintsFrom = Mth.clamp(paintsFrom, 0, Math.max(0, l.size() - PAINTS));
        for (int i = 0; i <= PAINTS; i++) {
            int x = left + LEFT + 1 + i * PAINT, y = top + PAINTS_Y;
            boolean over = over(LEFT + i * PAINT, PAINTS_Y - 1, 18, 18, mx, my);
            if (i == PAINTS) {
                Choosing.place(g, x, y, over || picking);
                g.drawCenteredString(font, "+", x + 8, y + 4, picking ? 0xFFB5661A : 0xFFFFE6A0);
                if (over) setTooltipForNextRenderPass(tr("screen.molds.pick"));
                continue;
            }
            var s = i + paintsFrom < l.size() ? l.get(i + paintsFrom) : null;
            Choosing.place(g, x, y, s != null && paint != null && s.is(paint.getBlock()));
            if (s == null) continue;
            g.renderItem(new ItemStack(s.getBlock()), x, y);
            if (over) setTooltipForNextRenderPass(s.getBlock().getName());
        }
        if (paintsFrom + PAINTS < l.size()) g.drawString(font, "…", left + LEFT + PAINTS * PAINT - 6, top + PAINTS_Y + 13, FAINT, false);
    }

    // ---- the right leaf

    private void shelf(GuiGraphics g, @Nullable Mold m, int mx, int my) {
        head(g, tr("screen.molds.mine"), RIGHT, mx, my);
        g.fill(left + RIGHT, top + SHOWN_Y, left + RIGHT + WIDE, top + SHOWN_Y + SHOWN_H, 0x30201512);
        if (m != null && !m.isEmpty()) {
            build(m);
            float k = 0.5f + 0.5f * Mth.sin((float) (Light.time() % 1000) * 4);
            int lit = OverlayTexture.pack(OverlayTexture.u(0.12f + 0.3f * k), OverlayTexture.v(false));
            g.enableScissor(left + RIGHT, top + SHOWN_Y, left + RIGHT + WIDE, top + SHOWN_Y + SHOWN_H);
            Plans.draw(g, left + RIGHT + WIDE / 2, top + SHOWN_Y + SHOWN_H / 2, 104, model, size, turn - 38 + 9 * Mth.sin((float) (Light.time() % 1000) * 0.45f), p -> slice != Mold.ALL && (size.getZ() - 1 - BlockPos.getZ(p)) % m.length == slice ? lit : OverlayTexture.NO_OVERLAY);
            g.disableScissor();
        }
        int n = ClientBook.molds.size() + 1;
        from = Mth.clamp(from, 0, Math.max(0, n - LINES));
        for (int i = from; i < Math.min(n, from + LINES); i++) {
            int y = LIST_Y + (i - from) * LINE, to = i - 1;
            boolean on = to == ClientBook.molded, over = over(RIGHT, y - 1, WIDE, LINE, mx, my);
            if (on || over) g.fill(left + RIGHT - 2, top + y - 2, left + RIGHT + WIDE + 2, top + y + LINE - 2, on ? 0x60FFC94A : 0x30B5661A);
            var c = to < 0 ? tr("screen.molds.without") : called(ClientBook.molds.get(to));
            Hud.fit(g, font, c, left + RIGHT + 8, top + y, WIDE - 10, 1, on ? RUST : INK);
            if (on) Pen.mark(g, left + RIGHT + 3, top + y + 3.5f, 5, 0, Light.GEM, Light.fade(Pen.AMBER, 0.7f + 0.3f * Light.pulse(3, 0)));
        }
        Pen.flush(g);
        if (from + LINES < n) g.drawString(font, "…", left + RIGHT + WIDE - 6, top + LIST_Y + LINES * LINE - 5, FAINT, false);
        int half = WIDE / 2 - 3;
        word(RIGHT, 192, half, false, tr("screen.molds.add"), () -> true, 0, () -> add(blank()));
        word(RIGHT + WIDE - half, 192, half, true, tr("screen.molds.copy"), () -> m != null, 0, () -> add(mold().named(shorter(called(mold()).getString()) + " +")));
        boolean asked = m != null && sure == ClientBook.molded && ClientBook.ticks - sureAt <= 60;
        word(RIGHT, 203, 48, false, tr(asked ? "screen.molds.sure" : "screen.erase"), () -> m != null, asked ? RUST : 0, this::drop);
        word(RIGHT + 52, 203, WIDE - 52, true, tr("screen.molds.world"), () -> ClientBook.selection() != null, 0, this::fromWorld);
        if (over(words.get(words.size() - 1), mx, my)) setTooltipForNextRenderPass(font.split(tr("screen.molds.world.tip"), 180));
        if (m == null && note != null && Light.time() - noteAt < 4) {
            int y = 180;
            for (var l : font.split(note, WIDE * 4 / 3).stream().limit(2).toList()) {
                small(g, l, LEFT, y, RUST);
                y += 7;
            }
        }
    }

    private static String shorter(String s) {
        return s.substring(0, Math.min(s.length(), Mold.NAME - 2));
    }

    /** A floor three blocks wide: something to begin with. */
    private static Mold blank() {
        var m = Mold.empty(shorter(tr("screen.molds.new", ClientBook.molds.size() + 1).getString()));
        for (int i = -1; i <= 1; i++) m = m.put(i, 0, Mold.ALL, Blocks.STONE_BRICKS.defaultBlockState());
        return m;
    }

    /** The way as it will be, with a bit of the land it goes over, or of the piles it stands on. */
    private void build(Mold m) {
        if (m == built && builtWay == Gesture.way) return;
        built = m;
        builtWay = Gesture.way;
        int span = Op.span(Gesture.way), half = Math.max(1, m.half()) + (span == Op.GROUND ? 1 : 0), l = Math.min(20, Math.max(2 * m.length, 9)), deep = span == Op.BRIDGE ? 3 : 0, low = Mold.DOWN + deep;
        model = new BlockMap();
        int top = 0;
        for (int side = -half; side <= half; side++)
            for (int j = 0; j < l; j++) {
                int along = j % m.length, z = l - 1 - j;
                for (int up = -Mold.DOWN; up <= Mold.UP; up++) {
                    var s = m.at(side, up, along);
                    if (s == null && span == Op.GROUND && up == 0) s = Blocks.GRASS_BLOCK.defaultBlockState();
                    if (s == null) continue;
                    model.put(side + half, up + low, z, s, false);
                    top = Math.max(top, up);
                }
                int from = m.bottom(side, along);
                if (span == Op.BRIDGE && from <= 0 && m.foot(side, along)) for (int y = 0; y < from + low; y++) model.put(side + half, y, z, m.at(side, from, along), false);
            }
        size = new BlockPos(2 * half + 1, low + top + 1, l);
        var level = Minecraft.getInstance().level;
        var all = new ArrayList<>(model.cells.keySet());
        if (level != null) Joints.fit(level, p -> {
            var s = model.get(p.asLong());
            return s == null ? BlockMap.AIR : s;
        }, model, all);
    }

    private void picker(GuiGraphics g, int mx, int my) {
        head(g, tr("screen.molds.pick"), RIGHT, mx, my);
        var text = search.getValue().trim().toLowerCase(Locale.ROOT);
        if (!text.equals(asked)) {
            asked = text;
            scroll = 0;
            found = Choosing.search(all, b -> true, text, paint == null ? Blocks.AIR : paint.getBlock(), bag);
        }
        int rows = (found.size() + COLS - 1) / COLS;
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows - ROWS));
        for (int i = scroll * COLS; i < Math.min(found.size(), (scroll + ROWS) * COLS); i++) {
            var b = found.get(i);
            int x = RIGHT + 1 + i % COLS * PAINT, y = FOUND_Y + (i / COLS - scroll) * PAINT;
            boolean over = over(x - 1, y - 1, 18, 18, mx, my);
            if (over || paint != null && paint.is(b)) Choosing.place(g, left + x, top + y, true);
            g.renderItem(new ItemStack(b), left + x, top + y);
            int own = bag.getOrDefault(b.asItem(), 0);
            if (own > 0) Choosing.tiny(g, Hud.number(own), left + x + 17, top + y + 13);
            if (over) setTooltipForNextRenderPass(b.getName());
        }
        if (found.isEmpty()) g.drawString(font, tr("screen.choose.none"), left + RIGHT, top + FOUND_Y + 4, FAINT, false);
        if (rows > ROWS) {
            int high = ROWS * PAINT - 3, bar = Math.max(8, high * ROWS / rows), at = (high - bar) * scroll / (rows - ROWS), x = left + RIGHT + COLS * PAINT;
            g.fill(x, top + FOUND_Y, x + 2, top + FOUND_Y + high, 0x308E2A22);
            g.fill(x, top + FOUND_Y + at, x + 2, top + FOUND_Y + at + bar, 0xFF8E2A22);
        }
        word(RIGHT, 203, WIDE, false, tr("screen.choose.back"), () -> true, 0, () -> pick(false));
    }

    // ---- the mouse

    private int side(double mx) {
        return Mth.floor((mx - left - GRID_X) / CELL) - Mold.HALF;
    }

    private int up(double my) {
        return Mold.UP - Mth.floor((my - top - GRID_Y) / CELL);
    }

    /** The button goes over a place: it is painted, or emptied, or the block there is the one to paint with. */
    private void touch(double mx, double my) {
        var m = mold();
        int side = side(mx), up = up(my);
        if (m == null || !Mold.fits(side, up) || side == lastSide && up == lastUp) return;
        lastSide = side;
        lastUp = up;
        if (button == TAKING) {
            var s = at(m, side, up);
            if (s != null) take(s);
            return;
        }
        var s = button == PAINTING ? paint : null;
        var to = m.put(side, up, slice, s);
        if (mirrored && side != 0) to = to.put(-side, up, slice, s == null ? null : Mold.across(s));
        if (to == m) return;
        change(to);
        Chime.note(Math.min(8, up + Mold.DOWN), 0.25f);
    }

    private void take(BlockState s) {
        paint = s;
        TAKEN.removeIf(t -> t.is(s.getBlock()));
        TAKEN.add(0, s);
        while (TAKEN.size() > 12) TAKEN.remove(TAKEN.size() - 1);
        paintsFrom = 0;
        Paper.play(Chime.TOUCH, 1.2f, 0.7f);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int b) {
        var m = mold();
        var s = help(tr("screen.molds"));
        if (s.over(mx, my)) {
            GuideScreen.over(s.place(), tr("screen.molds"));
            return true;
        }
        for (var w : List.copyOf(words))
            if (w.on.getAsBoolean() && over(w, mx, my)) {
                Paper.play(Chime.TOUCH, 1, 0.8f);
                w.go.run();
                return true;
            }
        if (m != null && over(GRID_X, GRID_Y, Mold.WIDE * CELL, Mold.HIGH * CELL, mx, my)) {
            letters(null);
            button = b;
            before = m;
            lastSide = lastUp = 99;
            touch(mx, my);
            return true;
        }
        if (m != null && over(GRID_X, FEET_Y - 1, Mold.WIDE * CELL, 9, mx, my)) {
            int side = side(mx);
            boolean on = !foot(m, side);
            var to = m.foot(side, slice, on);
            step(mirrored ? to.foot(-side, slice, on) : to);
            Chime.note(on ? 1 : 0, 0.5f);
            return true;
        }
        if (m != null && over(LEFT, SLICES_Y - 1, WIDE, 11, mx, my)) {
            int j = (int) ((mx - left - LEFT) / cut(m));
            if (j < m.length) slice = slice == j ? Mold.ALL : j;
            Chime.note(Math.max(0, slice) % 9, 0.4f);
            return true;
        }
        if (m != null && over(LEFT, PAINTS_Y - 1, (PAINTS + 1) * PAINT, 18, mx, my)) {
            int i = (int) ((mx - left - LEFT) / PAINT);
            var l = paints();
            if (i == PAINTS) pick(!picking);
            else if (i + paintsFrom < l.size()) paint = l.get(i + paintsFrom);
            Paper.play(Chime.TOUCH, 1, 0.8f);
            return true;
        }
        if (picking) {
            int c = Mth.floor((mx - left - RIGHT) / PAINT), r = Mth.floor((my - top - FOUND_Y + 1) / PAINT), i = (scroll + r) * COLS + c;
            if (c >= 0 && c < COLS && r >= 0 && r < ROWS && i < found.size()) {
                var to = Mold.clean(found.get(i).defaultBlockState());
                if (to != null) take(to);
                pick(false);
                return true;
            }
        } else {
            int i = from + Mth.floor((my - top - LIST_Y + 1) / LINE);
            if (over(RIGHT, LIST_Y - 1, WIDE, LINES * LINE, mx, my) && i <= ClientBook.molds.size()) {
                if (i - 1 != ClientBook.molded) use(i - 1);
                Chime.note(i % 9, 0.5f);
                return true;
            }
            if (over(RIGHT, SHOWN_Y, WIDE, SHOWN_H, mx, my)) return turning = true;
        }
        letters(name.visible && name.isMouseOver(mx, my) ? name : search.visible && search.isMouseOver(mx, my) ? search : null);
        return true;
    }

    /** Which of the two lines is written on. */
    private void letters(@Nullable EditBox in) {
        if (in != null && !in.isFocused()) { // what is written first takes the place of what was there
            in.moveCursorToEnd();
            in.setHighlightPos(0);
        }
        name.setFocused(in == name);
        search.setFocused(in == search);
        setFocused(in);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int b, double dx, double dy) {
        if (button >= 0) touch(mx, my);
        else if (turning) turn += (float) dx * 1.5f;
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int b) {
        if (button >= 0 && before != null && before != mold()) remember(before);
        button = -1;
        before = null;
        turning = false;
        return true;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        int d = (int) Math.signum(by);
        var m = mold();
        if (m != null && over(GRID_X, GRID_Y, Mold.WIDE * CELL, Mold.HIGH * CELL, mx, my)) {
            int side = side(mx), up = up(my);
            var s = at(m, side, up);
            if (s == null || Mold.turns(s).size() < 2) return true;
            var to = Mold.turned(s, d);
            // Only what is there turns: a place that is empty in some slices stays empty in them.
            var now = m;
            for (int j = slice == Mold.ALL ? 0 : slice; j <= (slice == Mold.ALL ? m.length - 1 : slice); j++) {
                if (m.at(side, up, j) != null && m.at(side, up, j).is(s.getBlock())) now = now.put(side, up, j, to);
                if (mirrored && side != 0 && m.at(-side, up, j) != null && m.at(-side, up, j).is(s.getBlock())) now = now.put(-side, up, j, Mold.across(to));
            }
            step(now);
            if (paint != null && paint.is(s.getBlock())) paint = to;
            Chime.note(Mold.turns(to).indexOf(to) % 9, 0.35f);
        } else if (m != null && over(LEFT, 143, WIDE, 24, mx, my)) longer(d);
        else if (m != null && over(LEFT, PAINTS_Y - 1, WIDE, 18, mx, my)) paintsFrom -= d;
        else if (mx >= left + RIGHT && picking) scroll -= d;
        else if (mx >= left + RIGHT) from -= d;
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        for (var box : List.of(name, search))
            if (box.visible && box.isFocused() && key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_ENTER) {
                box.keyPressed(key, scan, mods);
                return true;
            }
        if (key == GLFW.GLFW_KEY_ENTER) {
            letters(null);
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && picking) {
            pick(false);
            return true;
        }
        if (Keys.UNDO.matches(key, scan)) {
            if ((mods & GLFW.GLFW_MOD_SHIFT) != 0) undo(ahead, back);
            else undo(back, ahead);
            return true;
        }
        if (Keys.REDO.matches(key, scan)) {
            undo(ahead, back);
            return true;
        }
        if (Keys.MODE.matches(key, scan) || Minecraft.getInstance().options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
