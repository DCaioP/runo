package telurica.client;

import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import telurica.Config;
import telurica.Telurica;
import telurica.book.BookData;
import telurica.book.BookMenu;
import telurica.book.Page;
import telurica.core.Rack;
import telurica.net.ToServer.Action;
import telurica.registry.ModRegistry;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The grimoire open on the table: its pages, the two drafts, the remembered buildings and the diary. */
public final class BookScreen extends AbstractContainerScreen<BookMenu> {
    static final ResourceLocation TEX = Telurica.id("textures/gui/grimoire.png");
    static final int SHEET = 512, INK = 0xFF3A2417, FAINT = 0xFF8A6A45, RUST = 0xFF8E2A22, LEAF = 0xFF3F6B2A;
    private static final int LEFT = 14, RIGHT = 157, WIDE = 117, TALL = 226, TURN = 8;

    private enum Tab {
        PAGES("pages"), DRAFTS("draft"), PLANS("plans"), DIARY("diary");

        final String key;

        Tab(String key) {
            this.key = key;
        }

        ItemStack icon() {
            return new ItemStack(switch (this) {
                case PAGES -> ModRegistry.PAGES.get(Page.PLAIN).get();
                case DRAFTS -> ModRegistry.PAGES.get(Page.STAKE).get();
                case PLANS -> ModRegistry.PAGES.get(Page.PLATE).get();
                case DIARY -> Items.FEATHER;
            });
        }
    }

    /** Something to click that is only words on the paper. */
    private record Word(int x, int y, int w, Component text, BooleanSupplier on, Runnable go) {}

    /** The last leaf read, kept while the game is open. */
    private static Tab tab = Tab.PAGES;
    private static int spread;

    private final List<Word> words = new ArrayList<>();
    private int turned = TURN;
    private boolean back;
    private int scroll, rows;
    private EditBox name;
    private List<Path> files = List.of();

    public BookScreen(BookMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = BookMenu.WIDTH;
        imageHeight = BookMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        name = new EditBox(font, leftPos + LEFT + 2, topPos + 186, WIDE - 6, 12, Component.translatable("telurica.screen.plans.name"));
        name.setMaxLength(40);
        name.setHint(Component.translatable("telurica.screen.plans.name"));
        addRenderableWidget(name);
        write();
        show(tab, false);
    }

    private void show(Tab to, boolean animate) {
        if (animate && to != tab) turn(to.ordinal() < tab.ordinal());
        tab = to;
        scroll = 0;
        menu.slotsShown = to == Tab.PAGES;
        name.visible = to == Tab.PLANS;
        name.setFocused(false);
        if (to == Tab.PLANS) files = Plans.files();
    }

    private void turn(boolean backwards) {
        turned = 0;
        back = backwards;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModRegistry.SOUND_PAGE.get(), 0.95f + (float) Math.random() * 0.15f, 0.6f));
    }

    @Override
    protected void containerTick() {
        turned++;
        name.tick();
    }

    /** Where the bookmarks are, so nothing else is drawn over them. */
    public List<Rect2i> outside() {
        return List.of(new Rect2i(leftPos - 24, topPos + 8, 26, 24 * Tab.values().length));
    }

    // ---- drawing

    @Override
    public void render(@NotNull GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        super.render(g, mx, my, partial);
        renderTooltip(g, mx, my);
    }

    @Override
    protected void renderLabels(@NotNull GuiGraphics g, int mx, int my) {}

    @Override
    protected void renderBg(@NotNull GuiGraphics g, float partial, int mx, int my) {
        words.clear();
        for (var t : Tab.values()) {
            int x = leftPos - (t == tab ? 21 : 17), y = topPos + 10 + t.ordinal() * 24;
            g.blit(TEX, x, y, t == tab ? 328 : 300, 112, 24, 20, SHEET, SHEET);
            g.renderItem(t.icon(), x + 5, y + 2);
            if (mx >= x && mx < leftPos && my >= y && my < y + 20) setTooltipForNextRenderPass(Component.translatable("telurica.screen.tab." + t.key));
        }
        boolean low = tab == Tab.PAGES;
        g.blit(TEX, leftPos, topPos, 0, low ? 0 : 150, BookMenu.WIDTH, low ? 148 : TALL, SHEET, SHEET);
        switch (tab) {
            case PAGES -> pages(g, mx, my);
            case DRAFTS -> drafts(g, mx, my);
            case PLANS -> plans(g, mx, my, partial);
            case DIARY -> diary(g, mx, my);
        }
        for (var w : words) {
            boolean on = w.on.getAsBoolean(), over = on && inside(w, mx, my);
            text(g, over ? w.text.copy().withStyle(Style.EMPTY.withUnderlined(true)) : w.text, w.x, w.y, on ? over ? RUST : 0xFF7D3A22 : 0xFFB8A27A);
        }
        sheet(g, partial, low ? 148 : TALL);
    }

    private boolean inside(Word w, double mx, double my) {
        return mx >= leftPos + w.x - 2 && mx < leftPos + w.x + w.w + 2 && my >= topPos + w.y - 2 && my < topPos + w.y + 10;
    }

    /** A leaf on its way from one side to the other. */
    private void sheet(GuiGraphics g, float partial, int high) {
        float t = (turned + partial) / TURN;
        if (t >= 1) return;
        t = t * t * (3 - 2 * t);
        if (back) t = 1 - t;
        float k = Mth.cos(t * Mth.PI); // 1 on the right, -1 on the left
        int mid = leftPos + BookMenu.WIDTH / 2, v = high == TALL ? 150 : 0;
        g.pose().pushPose();
        g.pose().translate(mid, topPos + 6 - Mth.sin(t * Mth.PI) * 5, 200);
        g.pose().scale(Math.max(0.01f, Math.abs(k)), 1, 1);
        float shade = 0.75f + 0.25f * Math.abs(k);
        g.setColor(shade, shade, shade, 1);
        if (k > 0) g.blit(TEX, 0, 0, BookMenu.WIDTH / 2f, v + 6, 138, high - 12, SHEET, SHEET);
        else g.blit(TEX, -138, 0, 6, v + 6, 138, high - 12, SHEET, SHEET);
        g.setColor(1, 1, 1, 1);
        g.pose().popPose();
    }

    private void text(GuiGraphics g, Component c, int x, int y, int color) {
        g.drawString(font, c, leftPos + x, topPos + y, color, false);
    }

    private void head(GuiGraphics g, Component c, int x, int y) {
        text(g, c, x, y, RUST);
        g.fill(leftPos + x, topPos + y + 10, leftPos + x + WIDE, topPos + y + 11, 0x508E2A22);
    }

    private int wrapped(GuiGraphics g, Component c, int x, int y, int w, int color) {
        for (var l : font.split(c, w)) {
            g.drawString(font, l, leftPos + x, topPos + y, color, false);
            y += 10;
        }
        return y;
    }

    private void word(int x, int y, Component c, BooleanSupplier on, Runnable go) {
        words.add(new Word(x, y, font.width(c), c, on, go));
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("telurica." + key, args);
    }

    // ---- pages and tools

    private void pages(GuiGraphics g, int mx, int my) {
        g.blit(TEX, leftPos + BookMenu.INV_X - 8, topPos + BookMenu.INV_Y - 5, 300, 20, 176, 88, SHEET, SHEET);
        head(g, tr("screen.bar"), LEFT, 12);
        head(g, tr("screen.margin"), RIGHT, 12);
        head(g, tr("screen.tools"), RIGHT, 56);
        for (int i = 0; i < BookMenu.OWN; i++) {
            var s = menu.slots.get(i);
            g.blit(TEX, leftPos + s.x - 1, topPos + s.y - 1, 300, 0, 18, 18, SHEET, SHEET);
            if (i < BookData.BAR) text(g, Component.literal(String.valueOf(i + 1)), s.x - 9, s.y + 5, ClientBook.book != null && ClientBook.book.page() == i ? RUST : FAINT);
        }
        if (hovering(RIGHT, 12, WIDE, 9, mx, my)) setTooltipForNextRenderPass(font.split(tr("screen.margin.tip"), 180));
        var b = ClientBook.book;
        if (b == null) return;
        for (int i = 0; i < Rack.SLOTS; i++) {
            var s = menu.slots.get(BookData.PAGES + i);
            boolean on = b.lock() == i;
            g.blit(TEX, leftPos + s.x + 4, topPos + s.y + 19, on ? 372 : 360, 112, 9, 11, SHEET, SHEET);
            if (hovering(s.x + 2, s.y + 18, 13, 13, mx, my)) setTooltipForNextRenderPass(tr(on ? "screen.tools.locked" : "screen.tools.lock"));
        }
        if (b.lock() < 0 && hovering(RIGHT, 56, WIDE, 9, mx, my)) setTooltipForNextRenderPass(tr("screen.tools.auto"));
        long have = ClientBook.bills == null ? 0 : ClientBook.bills.power();
        int most = Config.CAPACITY[Mth.clamp(b.cover(), 0, 2)].get();
        text(g, tr("screen.energy"), RIGHT, 109, INK);
        var n = Component.literal(Hud.number(have) + " FE");
        text(g, n, RIGHT + WIDE - font.width(n), 109, FAINT);
        Hud.meter(g, leftPos + RIGHT, topPos + 119, WIDE, (float) Math.min(1, (double) have / most), 0xFFFFC94A);
        if (b.link() == null) text(g, tr("screen.link.none"), RIGHT, 127, FAINT);
        else {
            text(g, tr("screen.link.at", b.link().getX(), b.link().getY(), b.link().getZ()), RIGHT, 125, LEAF);
            if (hovering(RIGHT, 125, WIDE, 9, mx, my)) setTooltipForNextRenderPass(tr("screen.link.undo"));
        }
    }

    private boolean hovering(int x, int y, int w, int h, double mx, double my) {
        return mx >= leftPos + x && mx < leftPos + x + w && my >= topPos + y && my < topPos + y + h;
    }

    // ---- drafts and the bill

    private void drafts(GuiGraphics g, int mx, int my) {
        head(g, tr("screen.tab.draft"), LEFT, 12);
        var mc = Minecraft.getInstance();
        int y = 30;
        for (int i = 0; i < BookData.DRAFTS; i++) {
            var d = ClientBook.drafts[i];
            int slot = i;
            text(g, tr("screen.draft.slot", i + 1), LEFT, y, INK);
            Component where = tr("screen.draft.empty");
            if (!d.map.isEmpty()) {
                var b = d.map.bounds();
                boolean here = ClientBook.bills != null && ClientBook.bills.slot() == i;
                where = !d.here() ? tr("screen.draft.elsewhere") : here ? tr("screen.draft.here") : tr("screen.draft.away", (int) telurica.core.Draft.distance(b, mc.player.blockPosition()));
                text(g, tr("screen.plans.size", b.getXSpan(), b.getZSpan(), b.getYSpan(), Hud.number(d.map.size())), LEFT, y + 11, FAINT);
                word(LEFT, y + 22, tr("screen.erase"), () -> !ClientBook.working(), () -> ClientBook.act(Action.FORGET, slot));
            }
            text(g, where, LEFT + WIDE - font.width(where), y, d.map.isEmpty() ? FAINT : LEAF);
            y += d.map.isEmpty() ? 18 : 42;
        }
        var b = ClientBook.bills;
        boolean busy = b != null && b.jobTotal() > 0, any = b != null && b.slot() >= 0;
        int by = 160;
        if (busy) {
            float k = (float) b.jobDone() / b.jobTotal();
            text(g, tr("hud.working", (int) (k * 100)), LEFT, by - 16, INK);
            Hud.meter(g, leftPos + LEFT, topPos + by - 6, WIDE, k, 0xFFFFC94A);
        }
        word(LEFT, by + 4, tr(busy ? "screen.stop" : "screen.execute"), () -> busy || any, () -> {
            ClientBook.act(Action.EXECUTE);
            if (!busy) onClose();
        });
        word(LEFT, by + 18, tr("screen.order"), () -> any && b.network() && b.lines().stream().anyMatch(l -> l.missing() > 0 && l.craftable()), () -> ClientBook.act(Action.ORDER));
        word(LEFT, by + 32, tr("screen.undo"), () -> !busy, () -> ClientBook.act(Action.UNDO));

        if (!any) {
            wrapped(g, tr("screen.draft.none"), RIGHT, 30, WIDE, FAINT);
            return;
        }
        text(g, tr("bill.cuts", Hud.number(b.cuts())), RIGHT, 12, RUST);
        var fills = tr("bill.fills", Hud.number(b.fills()));
        text(g, fills, RIGHT + WIDE - font.width(fills), 12, 0xFF2F6FA8);
        int top = 24;
        if (b.moves() > 0) {
            text(g, tr("bill.moves", Hud.number(b.moves())), RIGHT, top, 0xFF6E4A96);
            top += 11;
        }
        if (b.blocked() > 0) {
            text(g, tr("bill.blocked", Hud.number(b.blocked())), RIGHT, top, FAINT);
            top += 11;
        }
        boolean poor = b.power() < b.energy();
        text(g, tr("screen.energy"), RIGHT, top, INK);
        var e = Component.literal(Hud.number(b.energy()) + " / " + Hud.number(b.power()));
        text(g, e, RIGHT + WIDE - font.width(e), top, poor ? RUST : LEAF);
        top += 13;
        g.fill(leftPos + RIGHT, topPos + top, leftPos + RIGHT + WIDE, topPos + top + 1, 0x508E2A22);
        top += 4;
        rows = Math.max(1, (TALL - 14 - top) / 18);
        scroll = Mth.clamp(scroll, 0, Math.max(0, b.lines().size() - rows));
        for (int i = scroll; i < Math.min(b.lines().size(), scroll + rows); i++) {
            var l = b.lines().get(i);
            int ry = top + (i - scroll) * 18;
            Hud.item(g, l.item(), leftPos + RIGHT, topPos + ry);
            text(g, Component.literal(Hud.number(l.need())), RIGHT + 21, ry + 4, INK);
            var right = l.missing() > 0 ? tr("bill.missing", Hud.number(l.missing())) : tr("bill.ok");
            text(g, right, RIGHT + WIDE - font.width(right), ry + 4, l.missing() > 0 ? l.craftable() ? 0xFFA86A10 : RUST : LEAF);
            if (!hovering(RIGHT, ry, WIDE, 17, mx, my)) continue;
            var tip = new ArrayList<Component>();
            tip.add(l.item().isEmpty() ? tr("bill.loose") : l.item().getHoverName());
            tip.add(row("screen.bill.head", l.need()));
            if (l.fromCut() > 0) tip.add(row("screen.bill.cut", l.fromCut()));
            tip.add(row("screen.bill.bag", l.inBag()));
            if (b.network()) tip.add(row("screen.bill.network", l.inNetwork()));
            setTooltipForNextRenderPass(tip.stream().map(Component::getVisualOrderText).toList());
        }
        more(g, b.lines().size() > scroll + rows);
    }

    private static Component row(String key, long n) {
        return tr(key).copy().append(": " + String.format("%,d", n)).withStyle(net.minecraft.ChatFormatting.GRAY);
    }

    private void more(GuiGraphics g, boolean below) {
        if (below) text(g, Component.literal("…"), RIGHT + WIDE / 2 - 2, TALL - 17, FAINT);
    }

    // ---- remembered buildings

    private void plans(GuiGraphics g, int mx, int my, float partial) {
        head(g, tr("screen.tab.plans"), LEFT, 12);
        var p = ClientBook.plan;
        if (p.isEmpty()) wrapped(g, tr("screen.plans.none"), LEFT, 30, WIDE, FAINT);
        else {
            g.fill(leftPos + LEFT, topPos + 28, leftPos + LEFT + WIDE, topPos + 146, 0x30201512);
            Plans.draw(g, leftPos + LEFT + WIDE / 2, topPos + 92, WIDE - 18, partial);
            var s = ClientBook.planSize;
            text(g, tr("screen.plans.size", s.getX(), s.getZ(), s.getY(), Hud.number(p.size())), LEFT, 151, INK);
            if (ClientBook.planMoves) text(g, tr("screen.plans.move"), LEFT, 162, 0xFF6E4A96);
        }
        word(LEFT, 204, tr("screen.plans.save"), () -> !p.isEmpty() && !ClientBook.planMoves, () -> {
            var file = Plans.save(name.getValue());
            if (file != null) {
                ClientBook.say(tr("say.exported", file), telurica.net.ToClient.Tone.GOOD);
                name.setValue("");
                files = Plans.files();
            }
        });
        head(g, tr("screen.plans.files"), RIGHT, 12);
        if (files.isEmpty()) wrapped(g, tr("screen.plans.nofiles"), RIGHT, 30, WIDE, FAINT);
        rows = 15;
        scroll = Mth.clamp(scroll, 0, Math.max(0, files.size() - rows));
        for (int i = scroll; i < Math.min(files.size(), scroll + rows); i++) {
            var f = files.get(i);
            word(RIGHT, 30 + (i - scroll) * 12, Component.literal(font.plainSubstrByWidth(Plans.title(f), WIDE)), () -> ClientBook.has(Page.PLATE), () -> {
                if (!Plans.send(f)) ClientBook.say(tr("say.import_failed"), telurica.net.ToClient.Tone.BAD);
            });
        }
        more(g, files.size() > scroll + rows);
    }

    // ---- the diary

    private record Row(@Nullable FormattedCharSequence text, int color, int high, List<ItemStack> items, int chapter) {}

    private final List<List<Row>> leaves = new ArrayList<>();
    private final int[] first = new int[8];

    /** Lays the whole diary out in leaves, the way it is known so far. */
    private void write() {
        leaves.clear();
        var mc = Minecraft.getInstance();
        int known = ClientBook.book == null ? 0 : ClientBook.book.chapters(), i = 0;
        var index = new ArrayList<Row>();
        leaves.add(index);
        index.add(new Row(tr("screen.tab.diary").getVisualOrderText(), RUST, 18, List.of(), -1));
        try (var in = mc.getResourceManager().open(Telurica.id("diary.json")); var r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            for (var e : JsonParser.parseReader(r).getAsJsonArray()) {
                var o = e.getAsJsonObject();
                String id = o.get("id").getAsString();
                boolean open = (known >> i & 1) == 1;
                index.add(new Row((open ? tr("diary." + id) : tr("screen.locked")).getVisualOrderText(), open ? INK : 0xFFB8A27A, 14, List.of(), open ? i : -1));
                first[i] = leaves.size();
                if (open) {
                    var page = new Leaf();
                    page.add(tr("diary." + id), RUST, 6);
                    page.add(tr("diary." + id + ".quote").copy().withStyle(net.minecraft.ChatFormatting.ITALIC), 0xFF7D3A22, 7);
                    for (int k = 0; k < o.get("story").getAsInt(); k++) page.add(tr("diary." + id + ".story." + k), INK, 6);
                    page.next();
                    var items = new ArrayList<ItemStack>();
                    for (var it : o.getAsJsonArray("items")) items.add(new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(it.getAsString()))));
                    page.items(items);
                    for (int k = 0; k < o.get("how").getAsInt(); k++) page.add(tr("diary." + id + ".how." + k, String.format("%,d", Config.DEBT.get())), INK, 6);
                }
                i++;
            }
        } catch (Exception x) {
            Telurica.LOG.error("The diary could not be read", x);
        }
        if (known != (1 << i) - 1) index.add(new Row(tr("screen.locked.hint").getVisualOrderText(), FAINT, 0, List.of(), -2));
        spread = Mth.clamp(spread, 0, Math.max(0, (leaves.size() - 1) / 2));
    }

    private final class Leaf {
        private List<Row> rows = new ArrayList<>();
        private int used;

        Leaf() {
            leaves.add(rows);
        }

        void next() {
            if (rows.isEmpty()) return;
            leaves.add(rows = new ArrayList<>());
            used = 0;
        }

        void add(Component c, int color, int gap) {
            var lines = font.split(c, WIDE);
            for (int k = 0; k < lines.size(); k++) {
                if (used + 10 > TALL - 42) next();
                int high = k == lines.size() - 1 ? 10 + gap : 10;
                rows.add(new Row(lines.get(k), color, high, List.of(), -1));
                used += high;
            }
        }

        void items(List<ItemStack> l) {
            for (int k = 0; k < l.size(); k += 6) {
                rows.add(new Row(null, 0, 20, l.subList(k, Math.min(l.size(), k + 6)), -1));
                used += 20;
            }
        }
    }

    private void diary(GuiGraphics g, int mx, int my) {
        for (int side = 0; side < 2; side++) {
            int n = spread * 2 + side;
            if (n >= leaves.size()) break;
            int x = side == 0 ? LEFT : RIGHT, y = 14;
            for (var r : leaves.get(n)) {
                if (r.chapter == -2) wrapped(g, tr("screen.locked.hint"), x, y + 6, WIDE, FAINT);
                else if (r.text != null) {
                    boolean over = r.chapter >= 0 && hovering(x, y - 1, WIDE, 11, mx, my);
                    g.drawString(font, r.text, leftPos + x, topPos + y, over ? RUST : r.color, false);
                } else for (int k = 0; k < r.items.size(); k++) {
                    g.renderItem(r.items.get(k), leftPos + x + k * 19, topPos + y);
                    if (hovering(x + k * 19, y, 16, 16, mx, my)) setTooltipForNextRenderPass(r.items.get(k).getHoverName());
                }
                y += r.high;
            }
            var no = Component.literal(String.valueOf(n + 1));
            text(g, no, x + WIDE / 2 - font.width(no) / 2, TALL - 18, FAINT);
        }
        if (spread > 0) g.blit(TEX, leftPos + LEFT, topPos + TALL - 19, 390, 112, 12, 10, SHEET, SHEET);
        if (spread * 2 + 2 < leaves.size()) g.blit(TEX, leftPos + RIGHT + WIDE - 12, topPos + TALL - 19, 403, 112, 12, 10, SHEET, SHEET);
    }

    private void leaf(int by) {
        int to = Mth.clamp(spread + by, 0, (leaves.size() - 1) / 2);
        if (to == spread) return;
        turn(to < spread);
        spread = to;
    }

    // ---- input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (var t : Tab.values()) {
            int y = topPos + 10 + t.ordinal() * 24;
            if (mx >= leftPos - 21 && mx < leftPos && my >= y && my < y + 20) {
                show(t, true);
                return true;
            }
        }
        for (var w : words)
            if (w.on.getAsBoolean() && inside(w, mx, my)) {
                click();
                w.go.run();
                return true;
            }
        if (tab == Tab.PAGES && ClientBook.book != null) {
            for (int i = 0; i < Rack.SLOTS; i++) {
                var s = menu.slots.get(BookData.PAGES + i);
                if (!hovering(s.x + 2, s.y + 18, 13, 13, mx, my)) continue;
                click();
                ClientBook.act(Action.LOCK, i);
                return true;
            }
            if (ClientBook.book.link() != null && hovering(RIGHT, 125, WIDE, 9, mx, my)) {
                click();
                ClientBook.act(Action.UNLINK);
                return true;
            }
        }
        if (tab == Tab.DIARY) {
            if (hovering(LEFT - 4, TALL - 23, 24, 18, mx, my)) leaf(-1);
            else if (hovering(RIGHT + WIDE - 20, TALL - 23, 24, 18, mx, my)) leaf(1);
            else if (spread == 0) {
                int y = 14;
                for (var r : leaves.get(0)) {
                    if (r.chapter >= 0 && hovering(LEFT, y - 1, WIDE, 11, mx, my)) {
                        leaf(first[r.chapter] / 2);
                        break;
                    }
                    y += r.high;
                }
            }
            return true;
        }
        if (tab != Tab.PAGES) {
            boolean had = name.isFocused();
            name.setFocused(name.visible && name.isMouseOver(mx, my));
            if (name.isFocused()) setFocused(name);
            else if (had) setFocused(null);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my, int left, int top, int button) {
        return super.hasClickedOutside(mx, my, left, top, button) && mx > leftPos - 24;
    }

    private static void click() {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(ModRegistry.SOUND_STAKE.get(), 1.4f, 0.4f));
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        if (tab == Tab.DIARY) leaf(by > 0 ? -1 : 1);
        else if (tab != Tab.PAGES) scroll = Math.max(0, scroll - (int) Math.signum(by));
        else return super.mouseScrolled(mx, my, by);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (name.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
            name.keyPressed(key, scan, mods);
            return true;
        }
        if (Keys.BOOK.matches(key, scan) || Keys.PAGES.matches(key, scan)) {
            onClose();
            return true;
        }
        if (tab == Tab.DIARY && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            leaf(key == GLFW.GLFW_KEY_LEFT ? -1 : 1);
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
