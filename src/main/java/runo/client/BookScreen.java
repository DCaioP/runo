package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import runo.compat.Networks;
import runo.Config;
import runo.book.BookData;
import runo.book.BookMenu;
import runo.book.Page;
import runo.core.Rack;
import runo.core.Tempo;
import runo.net.ToClient;
import runo.net.ToServer.Action;
import runo.registry.ModRegistry;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The grimoire open on the table: its pages, the two drafts, the remembered buildings, and everything there is to read in it. */
public final class BookScreen extends AbstractContainerScreen<BookMenu> {
    static final ResourceLocation TEX = Paper.TEX;
    static final int SHEET = Paper.SHEET, INK = Reading.INK, FAINT = Reading.FAINT, RUST = Reading.RUST, LEAF = Reading.LEAF;
    private static final int LEFT = Reading.LEFT, RIGHT = Reading.RIGHT, WIDE = Reading.WIDE, TALL = Paper.TALL;

    private enum Tab {
        PAGES("pages"), DRAFTS("draft"), PLANS("plans"), GUIDE("guide"), DIARY("diary"), LANGUAGE("settings");

        final String key;

        Tab(String key) {
            this.key = key;
        }

        @Nullable
        ItemStack icon() {
            return switch (this) {
                case PAGES -> new ItemStack(ModRegistry.PAGES.get(Page.PLAIN).get());
                case DRAFTS -> new ItemStack(ModRegistry.PAGES.get(Page.STAKE).get());
                case PLANS -> new ItemStack(ModRegistry.PAGES.get(Page.PLATE).get());
                case GUIDE -> GuideScreen.ICON;
                case DIARY -> new ItemStack(Items.FEATHER);
                case LANGUAGE -> null;
            };
        }
    }

    /** Something to click that is only words on the paper. */
    private record Shown(int y, int h, ItemStack item) {}

    private record Word(int x, int y, int w, Component text, BooleanSupplier on, Runnable go) {}

    /** The last leaf read, kept while the game is open. */
    @Nullable private static Tab last;
    private static int diaryAt;

    private Tab tab;
    private final Paper paper = new Paper();
    private final Keys.Still still = new Keys.Still();
    private final EnumMap<Tab, Reading> readings = new EnumMap<>(Tab.class);
    private final List<Word> words = new ArrayList<>();
    private final List<Seal> seals = new ArrayList<>();
    private final Pace pace = new Pace();
    /** The leaf somebody was at when they went to read about something on it, which waits for them; what that was; and where the guide was open before. */
    @Nullable private Tab back;
    @Nullable private Seal about;
    private int before;
    /** What was being read until just now, whose letters are still to fly away, and to which side. */
    @Nullable private Reading leaving;
    private int way;
    private int scroll, rows;
    private EditBox name, search;
    /** A block is being changed for another, on the leaf of the drafts. */
    @Nullable private Choosing choosing;
    /** The ways of the trail, under what the drawing takes. */
    private final Shelf shelf = new Shelf();
    /** Which block the moss makes of which, in the place of the bill. */
    private final Pairing pairing = new Pairing();
    /** What else there is to change the blocks of. */
    private final Slips slips = new Slips();
    private List<Slips.Slip> slip = List.of();
    /** Asked for from the world: the book opens there. */
    private enum Wanted { NOTHING, MIX, LIST }

    private static Wanted wanted = Wanted.NOTHING;
    /** It was opened only to look at the list of blocks: whoever is done with that is done with the book. */
    private boolean brief;
    /** A work that stood still while it was looked at, and for how long it no longer does. */
    @Nullable private java.util.UUID stood;
    private int going;
    private boolean begun;
    /** Whether what is written is for creative. */
    private boolean free;
    /** The lines of the bill on the leaf, and how far down each is. */
    private final List<Shown> bill = new ArrayList<>();
    private List<Path> files = List.of();

    public BookScreen(BookMenu menu, Inventory inv, Component title) {
        super(menu, inv, title);
        imageWidth = BookMenu.WIDTH;
        imageHeight = BookMenu.HEIGHT;
    }

    @Override
    protected void init() {
        super.init();
        Lesson.noKeys();
        name = new EditBox(font, leftPos + LEFT + 2, topPos + 186, WIDE - 6, 12, Component.translatable("runo.screen.plans.name"));
        name.setMaxLength(40);
        name.setHint(Component.translatable("runo.screen.plans.name"));
        addRenderableWidget(name);
        var had = search == null ? "" : search.getValue();
        search = new EditBox(font, leftPos + LEFT + 2, topPos + Choosing.SEARCH, WIDE - 6, 12, tr("screen.choose.search"));
        search.setMaxLength(40);
        search.setHint(tr("screen.choose.search"));
        search.setValue(had);
        addRenderableWidget(search);
        write();
        // A book with nothing in it yet belongs to somebody who has to be told what to do with it.
        if (last == null) last = ClientBook.book != null && ClientBook.book.pages().stream().allMatch(ItemStack::isEmpty) ? Words.chosen().equals(Words.UNSET) ? Tab.LANGUAGE : Tab.GUIDE : Tab.PAGES;
        tab = last;
        if (!begun) Agenda.open(wanted != Wanted.NOTHING);
        begun = true;
        var was = wanted == Wanted.MIX ? Choosing.palette(true) : wanted == Wanted.LIST ? asked() : choosing;
        brief |= wanted == Wanted.LIST;
        wanted = Wanted.NOTHING;
        show(tab, false);
        if (tab == Tab.DRAFTS) choosing(was);
    }

    /** Opens the book where the blocks of the moss are chosen. */
    static void choose() {
        last = Tab.DRAFTS;
        wanted = Wanted.MIX;
        ClientBook.act(Action.SCREEN);
    }

    /** Opens the book on the list of blocks of what is at hand, at the first one that is missing. */
    static void blocks() {
        last = Tab.DRAFTS;
        wanted = Wanted.LIST;
        ClientBook.act(Action.SCREEN, 1);
    }

    /** Where another block can be chosen for the first line there is not enough for; or null, when nothing is missing. */
    @Nullable
    private static Choosing lacking() {
        var s = Agenda.sheet();
        if (s != null) for (var a : s.asks()) {
            var c = a.missing() > 0 ? Choosing.of(a.item(), Agenda.at()) : null;
            if (c != null) return c;
        }
        return null;
    }

    /** What there is to change where the leaf opens. A trail with a mold has the blocks of that one, and not those of the mix. */
    @Nullable
    private Choosing asked() {
        if (!Agenda.tool()) return lacking();
        var m = shelf.molds.mold();
        return ClientBook.page() == Page.TRAIL ? m == null || m.isEmpty() ? Choosing.palette(false) : null : Choosing.palette(false);
    }

    /** From one thing to another, whatever was being changed. */
    private void go(Slips.Slip s) {
        switch (s.kind()) {
            case DRAWING -> Agenda.look(null);
            case TOOL -> Agenda.hand();
            case WORK -> Agenda.look(s.task().id());
            case ALL -> Agenda.look(BookData.ALL);
        }
        if (s.kind() == Slips.Kind.TOOL) shelf.here();
        search.setValue(""); // it was for the other one
        choosing(s.kind() == Slips.Kind.ALL ? null : asked());
        pairing.back();
        scroll = 0;
        stood = null;
    }

    /** Which of the slips is of what is on the leaf. */
    private Object lit() {
        if (Agenda.tool() || choosing != null && choosing.palette) return Slips.Kind.TOOL;
        var at = Agenda.at();
        return at == null ? Slips.Kind.DRAWING : BookData.ALL.equals(at) ? Slips.Kind.ALL : at;
    }

    private void choosing(@Nullable Choosing c) {
        choosing = c;
        search.visible = c != null;
        if (c == null) search.setValue("");
        search.setFocused(false);
    }

    void tip(List<Component> lines) {
        setTooltipForNextRenderPass(lines.stream().map(Component::getVisualOrderText).toList());
    }

    private void write() {
        free = ClientBook.free();
        readings.put(Tab.GUIDE, Guide.guide(GuideScreen.at));
        readings.put(Tab.DIARY, Guide.diary(diaryAt));
        readings.put(Tab.LANGUAGE, Guide.languages(() -> {
            show(Tab.GUIDE, true); // first, so that what flies away is still in the language it was in
            write();
            name.setHint(Component.translatable("runo.screen.plans.name"));
            search.setHint(tr("screen.choose.search"));
        }));
        if (back != null) read(back, about);
    }

    private void show(Tab to, boolean animate) {
        if (animate && to != tab) {
            paper.turn(to.ordinal() < tab.ordinal());
            leaving = readings.get(tab);
            way = Integer.compare(to.ordinal(), tab.ordinal());
        }
        tab = last = to;
        if (to != Tab.GUIDE && to != Tab.LANGUAGE) stay();
        scroll = 0;
        menu.slotsShown = to == Tab.PAGES && !ClientBook.free();
        brief &= to == Tab.DRAFTS;
        name.visible = to == Tab.PLANS;
        name.setFocused(false);
        choosing(null);
        if (to == Tab.PLANS) files = Plans.files();
    }

    /** Turns to where the guide explains that. */
    private void explain(Seal s) {
        click();
        before = readings.get(Tab.GUIDE).spread;
        read(tab, s);
        show(Tab.GUIDE, true);
    }

    private void read(Tab from, Seal s) {
        back = from;
        about = s;
        var r = readings.get(Tab.GUIDE);
        r.find(s.place());
        r.from(Component.translatable("runo.screen.tab." + from.key));
    }

    /** Back to what was being done. The guide is left where it was before that. */
    private void goBack() {
        var to = back;
        readings.get(Tab.GUIDE).go(before);
        show(to, true);
    }

    /** Whoever was only looking something up is now reading, or doing something else. */
    private void stay() {
        back = null;
        about = null;
        readings.get(Tab.GUIDE).from(null);
    }

    @Override
    public void onClose() {
        if (back != null) { // it was only a look: the book opens again where the work is
            last = back;
            GuideScreen.at = before;
        }
        super.onClose();
    }

    @Override
    public void removed() {
        shelf.molds.done();
        super.removed();
    }

    @Override
    protected void containerTick() {
        name.tick();
        search.tick();
        menu.slotsShown = tab == Tab.PAGES && !ClientBook.free(); // the mode may change with the book open
        if (free != ClientBook.free()) write();
        if (tab == Tab.DRAFTS) Agenda.keep();
        if (Agenda.tool() && Shelf.there() && choosing != null && choosing.palette && shelf.molds.mold() != null) choosing(null); // one was taken where they are painted
        var t = brief ? ClientBook.task(Agenda.at()) : null;
        if (t != null && t.aside()) stood = t.id();
        var was = stood == null ? null : ClientBook.task(stood);
        going = stood != null && (was == null || !was.aside()) ? going + 1 : 0;
        if (going > 30) onClose(); // the work goes on: that is what there is to see now
        else if (choosing != null && choosing.over()) choosing(null);
    }

    /** Where the bookmarks are, so nothing else is drawn over them. */
    public List<Rect2i> outside() {
        var marks = new Rect2i(leftPos - 24, topPos + 8, 26, Paper.STEP * Tab.values().length);
        return tab != Tab.DRAFTS || slip.isEmpty() ? List.of(marks) : List.of(marks, Slips.room(this, slip));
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
        seals.clear();
        for (var t : Tab.values())
            Paper.mark(g, this, leftPos, topPos, t.ordinal(), t == tab, t.icon(), Component.translatable("runo.screen.tab." + t.key), mx, my);
        if (back != null) {
            float k = Light.pulse(4, 0);
            g.pose().pushPose();
            g.pose().translate(0, 0, 200); // over the picture
            Pen.mark(g, leftPos - 4, topPos + 20 + back.ordinal() * Paper.STEP, 13 + 1.5f * k, 0, Light.RING, Light.fade(Pen.EMBER, 0.6f + 0.4f * k));
            Pen.flush(g);
            g.pose().popPose();
        }
        boolean low = tab == Tab.PAGES && !ClientBook.free();
        if (leaving != null) leaving.loose(g, this, leftPos, topPos, way);
        leaving = null;
        slip = tab == Tab.DRAFTS ? Slips.all(shelf.molds) : List.of();
        if (slip.isEmpty()) slips.away();
        else slips.draw(this, g, slip, lit(), mx, my);
        Paper.book(g, leftPos, topPos, low);
        switch (tab) {
            case PAGES -> {
                if (low) pages(g, mx, my);
                else lent(g, mx, my);
            }
            case DRAFTS -> drafts(g, mx, my);
            case PLANS -> plans(g, mx, my);
            default -> readings.get(tab).draw(g, this, leftPos, topPos, mx, my, tab == Tab.GUIDE);
        }
        for (var w : words) {
            boolean on = w.on.getAsBoolean(), over = on && inside(w, mx, my);
            text(g, over ? w.text.copy().withStyle(Style.EMPTY.withUnderlined(true)) : w.text, w.x, w.y, on ? over ? RUST : 0xFF7D3A22 : 0xFFB8A27A);
        }
        for (var s : seals) s.draw(g, RUST, Pen.AMBER, mx, my);
        GuideScreen.at = readings.get(Tab.GUIDE).spread;
        diaryAt = readings.get(Tab.DIARY).spread;
        paper.sheet(g, leftPos, topPos, low ? Paper.LOW : TALL);
    }

    private boolean inside(Word w, double mx, double my) {
        return mx >= leftPos + w.x - 2 && mx < leftPos + w.x + w.w + 2 && my >= topPos + w.y - 2 && my < topPos + w.y + 10;
    }

    private void text(GuiGraphics g, Component c, int x, int y, int color) {
        g.drawString(font, c, leftPos + x, topPos + y, color, false);
    }

    private void head(GuiGraphics g, Component c, int x, int y) {
        text(g, c, x, y, RUST);
        g.fill(leftPos + x, topPos + y + 10, leftPos + x + WIDE, topPos + y + 11, 0x508E2A22);
    }

    void head(GuiGraphics g, Component c, int x, int y, String place, int mx, int my) {
        head(g, font.width(c) <= WIDE - 14 ? c : Component.literal(font.plainSubstrByWidth(c.getString(), WIDE - 20) + "…"), x, y, place, null, mx, my);
    }

    /** A title that leads to where the guide explains what is under it. */
    private void head(GuiGraphics g, Component c, int x, int y, String place, @Nullable Component tip, int mx, int my) {
        head(g, c, x, y);
        var s = Seal.title(leftPos + x, topPos + y, c, place);
        seals.add(s);
        if (!hovering(x, y - 2, WIDE, 12, mx, my)) return;
        var lines = new ArrayList<net.minecraft.util.FormattedCharSequence>();
        if (tip != null) lines.addAll(font.split(tip, 180));
        if (s.over(mx, my)) lines.add(s.says());
        if (!lines.isEmpty()) setTooltipForNextRenderPass(lines);
    }

    /** The way to the guide, after words that are not a title. */
    private void seal(Component after, int x, int y, String place, int mx, int my) {
        var s = Seal.after(leftPos + x, topPos + y, after, place);
        seals.add(s);
        if (s.over(mx, my)) setTooltipForNextRenderPass(List.of(s.says()));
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
        return Component.translatable("runo." + key, args);
    }

    // ---- in creative: every rune there is, each a click away

    private static final int LENT = 28, ROW = 19;

    /** A leaf for each bar. The places of the book are not shown: nothing in them counts now, and it is all there again in survival. */
    private void lent(GuiGraphics g, int mx, int my) {
        var b = ClientBook.book;
        for (int bar = 0; bar < 2; bar++) {
            int x = bar == 0 ? LEFT : RIGHT;
            head(g, tr("screen.creative.bar", bar == 0 ? "I" : "II"), x, 12, "rune.creative", null, mx, my);
            for (int i = 0; i < BookData.BAR; i++) {
                int page = bar * BookData.BAR + i, y = LENT + i * ROW;
                var s = b.pages().get(page);
                boolean on = page == b.page() && !b.bare(), hot = overLent(page, mx, my);
                if (on || hot) g.fill(leftPos + x - 3, topPos + y - 1, leftPos + x + WIDE + 3, topPos + y + 17, on ? 0x50FFC94A : 0x30B5661A);
                text(g, Component.literal(String.valueOf(i + 1)), x, y + 4, on ? RUST : FAINT);
                g.renderItem(s, leftPos + x + 9, topPos + y);
                Hud.fit(g, font, s.getHoverName(), leftPos + x + 29, topPos + y + 4, WIDE - 29, 1, on || hot ? RUST : INK);
                if (hot) setTooltipForNextRenderPass(font.split(tr("page." + Page.of(s).name().toLowerCase(java.util.Locale.ROOT)), 180));
            }
        }
        note(g, tr("screen.creative"), LEFT);
        if (menu.slots.subList(0, BookMenu.OWN).stream().anyMatch(Slot::hasItem)) note(g, tr("screen.creative.own"), RIGHT);
    }

    /** At the foot of the leaf, in small letters. */
    private void note(GuiGraphics g, Component c, int x) {
        g.pose().pushPose();
        g.pose().translate(leftPos + x, topPos + LENT + BookData.BAR * ROW + 2, 0);
        g.pose().scale(0.7f, 0.7f, 1);
        int y = 0;
        for (var l : font.split(c, (int) (WIDE / 0.7f))) {
            g.drawString(font, l, 0, y, FAINT, false);
            y += 10;
        }
        g.pose().popPose();
    }

    private boolean overLent(int page, double mx, double my) {
        return hovering(page < BookData.BAR ? LEFT : RIGHT, LENT + page % BookData.BAR * ROW - 1, WIDE, ROW, mx, my);
    }

    /** That rune goes to the hand, and the book gets out of the way. */
    private void take(int page) {
        click();
        if (!ClientBook.open()) ClientBook.act(Action.TOGGLE);
        if (ClientBook.open()) ClientBook.turnTo(page);
        else ClientBook.act(Action.PAGE, page);
        onClose();
    }

    // ---- pages and tools

    private void pages(GuiGraphics g, int mx, int my) {
        g.blit(TEX, leftPos + BookMenu.INV_X - 8, topPos + BookMenu.INV_Y - 5, 300, 20, 176, 88, SHEET, SHEET);
        var b = ClientBook.book;
        head(g, tr("screen.bar"), LEFT, 12, "rune.3", null, mx, my);
        head(g, tr("screen.tools"), RIGHT, 12, "tools.0", b != null && b.lock() < 0 ? tr("screen.tools.auto") : null, mx, my);
        for (int i = 0; i < BookMenu.OWN; i++) {
            var s = menu.slots.get(i);
            g.blit(TEX, leftPos + s.x - 1, topPos + s.y - 1, 300, 0, 18, 18, SHEET, SHEET);
            if (i >= BookData.PAGES) continue;
            var n = String.valueOf(i % BookData.BAR + 1);
            text(g, Component.literal(n), s.x + 8 - font.width(n) / 2, s.y - 9, b != null && b.page() == i ? RUST : FAINT);
        }
        for (int i = 0; i < 2; i++) { // the number of each bar, the one in use in red
            var s = menu.slots.get(i * BookData.BAR + 4);
            var n = i == 0 ? "I" : "II";
            g.pose().pushPose();
            g.pose().translate(leftPos + s.x + 9 - font.width(n), topPos + s.y + 28, 0);
            g.pose().scale(2, 2, 1);
            g.drawString(font, n, 0, 0, b != null && ClientBook.bar() == i ? RUST : 0x608A6A45, false);
            g.pose().popPose();
        }
        g.fill(leftPos + LEFT, topPos + 78, leftPos + LEFT + WIDE, topPos + 79, 0x308E2A22);
        if (b == null) return;
        places(g, b, mx, my);
        long have = ClientBook.bills == null ? 0 : ClientBook.bills.power();
        int most = Config.CAPACITY[Mth.clamp(b.cover(), 0, 2)].get();
        text(g, tr("screen.energy"), RIGHT, 65, INK);
        seal(tr("screen.energy"), RIGHT, 65, "energy.2", mx, my);
        var n = Component.literal(Hud.number(have) + " FE");
        text(g, n, RIGHT + WIDE - font.width(n), 65, FAINT);
        Hud.meter(g, leftPos + RIGHT, topPos + 75, WIDE, (float) Math.min(1, (double) have / most), 0xFFFFC94A);
        head(g, tr("screen.link.title"), RIGHT, 88, "stock.1", null, mx, my);
        boolean has = b.pages().stream().anyMatch(x -> Page.of(x) == Page.LINK), near = !has && whereTheLinkGoes(g);
        var reach = ClientBook.bills == null ? Networks.Reach.NONE : ClientBook.bills.link();
        if (b.link() == null) {
            if (has) for (int i = 0; i < BookData.PAGES; i++) if (isLink(menu.slots.get(i).getItem())) glow(g, menu.slots.get(i));
            wrapped(g, Words.fill("runo.screen.link." + (has ? "how" : near ? "none" : "need"), Style.EMPTY.withColor(RUST)), RIGHT, 102, WIDE, has || near ? INK : FAINT);
        }
        else {
            boolean good = has && reach != Networks.Reach.FAR;
            text(g, tr("screen.link.at", b.link().getX(), b.link().getY(), b.link().getZ()), RIGHT, 102, good ? LEAF : INK);
            if (hovering(RIGHT, 102, WIDE, 9, mx, my)) setTooltipForNextRenderPass(tr("screen.link.undo"));
            if (!has) wrapped(g, tr("screen.link.page"), RIGHT, 113, WIDE, RUST);
            else if (reach != Networks.Reach.NONE) wrapped(g, tr("screen.link." + reach.name().toLowerCase(java.util.Locale.ROOT)), RIGHT, 113, WIDE, good ? FAINT : RUST);
        }
    }

    /** What does the work and what hurries it, and how fast it goes with them. */
    private void places(GuiGraphics g, ToClient.Book b, int mx, int my) {
        var all = menu.slots.subList(BookData.PAGES, BookMenu.OWN);
        var held = menu.getCarried();
        for (int i = 0; i < Rack.SLOTS; i++) {
            var s = all.get(i);
            var in = s.getItem();
            if (s.mayPlace(held) && (in.isEmpty() || Rack.isGlass(held) && Rack.isGlass(in) && in.getCount() < Rack.GLASSES)) glow(g, s);
            if (in.isEmpty()) {
                Pace.ghost(g, leftPos + s.x, topPos + s.y, i, 0xCDB688);
                if (hovering(s.x, s.y, 16, 16, mx, my)) setTooltipForNextRenderPass(font.split(Pace.free("glass"), 180));
            } else if (Rack.isGlass(in)) small(g, "+" + in.getCount() * Config.GLASS_HASTE.get() + "%", s.x + 8, s.y + 20);
            else if (Rack.isGift(in)) { // it is on for as long as it is there
                float k = Light.pulse(2.4, i);
                Pen.mark(g, leftPos + s.x + 8, topPos + s.y + 24, 5 + k, 0, Light.GEM, Light.fade(Pen.AMBER, 0.6f + 0.4f * k));
                Pen.flush(g);
            } else {
                boolean on = b.lock() == i;
                g.blit(TEX, leftPos + s.x + 4, topPos + s.y + 19, on ? 372 : 360, 112, 9, 11, SHEET, SHEET);
                if (hovering(s.x + 2, s.y + 18, 13, 13, mx, my)) setTooltipForNextRenderPass(tr(on ? "screen.tools.locked" : "screen.tools.lock"));
            }
        }
        // What is seen here is what counts: the answer of the server would come a little later.
        var rack = new Rack(all.stream().map(Slot::getItem).toList(), b.lock());
        int cover = Mth.clamp(b.cover(), 0, 2), base = Config.PLACING[cover].get();
        var tempo = Tempo.of(Config.CUTTING[cover].get(), base, rack.glasses());
        int w = pace.draw(g, font, leftPos + RIGHT + WIDE, topPos + 8, false, tempo, rack, RUST, Pen.EMBER);
        if (hovering(RIGHT + WIDE - w - 2, 6, w + 4, 17, mx, my)) setTooltipForNextRenderPass(Pace.why(font, Hud.COVERS.get(cover).get().getDescription(), tempo, base, rack, rack));
    }

    /** Words smaller than the others, with their middle there. */
    private void small(GuiGraphics g, String s, int x, int y) {
        g.pose().pushPose();
        g.pose().translate(leftPos + x, topPos + y, 0);
        g.pose().scale(2 / 3f, 2 / 3f, 1); // five of them side by side, with air between
        g.drawString(font, s, -font.width(s) / 2, 1, RUST, false);
        g.pose().popPose();
    }

    private static boolean isLink(ItemStack s) {
        return Page.of(s) == Page.LINK;
    }

    /** Shows the Link, wherever the player has it, and a shadow of it in the place it would go to. False when there is none to put there. */
    private boolean whereTheLinkGoes(GuiGraphics g) {
        boolean some = isLink(menu.getCarried());
        for (int i = BookMenu.OWN; i < menu.slots.size(); i++) {
            var s = menu.slots.get(i);
            if (!isLink(s.getItem())) continue;
            glow(g, s);
            some = true;
        }
        if (!some) return false;
        for (int i = 0; i < BookData.PAGES; i++) {
            var s = menu.slots.get(i);
            if (s.hasItem()) continue;
            glow(g, s);
            int x = leftPos + s.x, y = topPos + s.y;
            g.renderFakeItem(new ItemStack(ModRegistry.PAGES.get(Page.LINK).get()), x, y);
            g.fill(RenderType.guiGhostRecipeOverlay(), x, y, x + 16, y + 16, 0x90E9D9B0);
            break;
        }
        return true;
    }

    /** A frame of light around a place, breathing. */
    private void glow(GuiGraphics g, Slot s) {
        int x = leftPos + s.x - 2, y = topPos + s.y - 2, c = Light.fade(Pen.EMBER, 0.45f + 0.55f * Light.pulse(4, 0));
        g.fill(x, y, x + 20, y + 1, c);
        g.fill(x, y + 19, x + 20, y + 20, c);
        g.fill(x, y + 1, x + 1, y + 19, c);
        g.fill(x + 19, y + 1, x + 20, y + 19, c);
    }

    private boolean hovering(int x, int y, int w, int h, double mx, double my) {
        return mx >= leftPos + x && mx < leftPos + x + w && my >= topPos + y && my < topPos + y + h;
    }

    // ---- drafts and the bill

    /** Whether the leaf on the right is of what the moss does, and not of what is drawn. */
    private boolean pairs() {
        return Pairing.there() && (Agenda.tool() || choosing != null && choosing.palette || Agenda.sheet() == null);
    }

    private void drafts(GuiGraphics g, int mx, int my) {
        boolean pairs = pairs();
        if (!pairs) pairing.back();
        search.visible = pairing.choosing() || choosing != null && !choosing.idle();
        if (pairing.choosing()) {
            pairing.choose(this, g, search, mx, my);
            word(LEFT, 204, tr("screen.choose.back"), () -> true, () -> {
                pairing.back();
                search.setValue("");
            });
            word(LEFT + WIDE - font.width(tr("screen.undo")), 204, tr("screen.undo"), () -> true, () -> ClientBook.act(Action.UNDO));
        } else if (choosing == null || choosing.idle()) {
            if (Agenda.any()) works(g, mx, my);
            else mine(g, mx, my);
        } else {
            choosing.draw(this, g, search, mx, my);
            word(LEFT, 204, tr("screen.choose.back"), () -> true, () -> {
                if (choosing.straight) onClose();
                else choosing(null);
            });
            word(LEFT + WIDE - font.width(tr("screen.undo")), 204, tr("screen.undo"), () -> true, () -> ClientBook.act(Action.UNDO));
        }
        if (pairs) {
            bill.clear();
            pairing.draw(this, g, mx, my);
            return;
        }
        bill(g, mx, my);
        if (!Shelf.there()) return;
        shelf.draw(this, g, mx, my);
        var s = shelf.help(this);
        seals.add(s);
        if (s.over(mx, my)) setTooltipForNextRenderPass(List.of(s.says()));
        word(RIGHT, Shelf.top() + Shelf.DOOR, tr("screen.molds.open"), () -> true, () -> MoldScreen.open(shelf.molds));
    }

    /** All that is to be done, and what can be done with it. */
    private void works(GuiGraphics g, int mx, int my) {
        Agenda.draw(this, g, mx, my);
        var b = ClientBook.bills;
        word(LEFT, 196, tr("screen.queue.cancel"), () -> true, () -> ClientBook.act(Action.CANCEL_ALL));
        var s = Agenda.sheet();
        if (b != null && b.network() && s != null && s.asks().stream().anyMatch(l -> l.missing() > 0 && l.craftable())) {
            word(LEFT, 208, tr("screen.order"), () -> true, () -> ClientBook.act(Action.ORDER));
            return;
        }
        word(LEFT, 208, tr("screen.undo"), () -> true, () -> ClientBook.act(Action.UNDO));
        word(LEFT + WIDE - font.width(tr("screen.redo")), 208, tr("screen.redo"), () -> true, () -> ClientBook.act(Action.REDO));
    }

    /** The two drawings, and what can be done with them. */
    private void mine(GuiGraphics g, int mx, int my) {
        head(g, tr("screen.tab.draft"), LEFT, 12, "draw.1", null, mx, my);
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
                where = !d.here() ? tr("screen.draft.elsewhere") : here ? tr("screen.draft.here") : tr("screen.draft.away", (int) runo.core.Draft.distance(b, mc.player.blockPosition()));
                text(g, tr("screen.plans.size", b.getXSpan(), b.getZSpan(), b.getYSpan(), Hud.number(d.map.built())), LEFT, y + 11, FAINT);
                word(LEFT, y + 22, tr("screen.erase"), () -> true, () -> ClientBook.act(Action.FORGET, slot));
            }
            text(g, where, LEFT + WIDE - font.width(where), y, d.map.isEmpty() ? FAINT : LEAF);
            y += d.map.isEmpty() ? 18 : 42;
        }
        var b = ClientBook.bills;
        boolean any = b != null && b.slot() >= 0;
        int by = 160;
        word(LEFT, by + 4, tr("screen.execute"), () -> any, () -> {
            ClientBook.act(Action.EXECUTE);
            onClose();
        });
        seal(tr("screen.execute"), LEFT, by + 4, "work.2", mx, my);
        int back = ClientBook.free() ? by + 18 : by + 32; // nothing is missing in creative, so there is nothing to order
        seal(tr("screen.undo"), LEFT, back, "work.5", mx, my);
        if (!ClientBook.free()) seal(tr("screen.order"), LEFT, by + 18, "stock.6", mx, my);
        if (!ClientBook.free()) word(LEFT, by + 18, tr("screen.order"), () -> any && b.network() && b.lines().stream().anyMatch(l -> l.missing() > 0 && l.craftable()), () -> ClientBook.act(Action.ORDER));
        word(LEFT, back, tr("screen.undo"), () -> true, () -> ClientBook.act(Action.UNDO));
        word(LEFT + WIDE - font.width(tr("screen.redo")), back, tr("screen.redo"), () -> true, () -> ClientBook.act(Action.REDO));
        if (ClientBook.mixes()) { // what the moss paints with, in reach of the mouse
            word(LEFT, 117, tr(ClientBook.page() == Page.SEED ? "screen.plants" : "screen.palette"), () -> true, () -> choosing(Choosing.palette(false)));
            var pal = runo.core.Mix.kinds(ClientBook.mix());
            for (int i = 0; i < runo.core.Mix.KINDS; i++) {
                int x = leftPos + LEFT + i * 19, at = topPos + 128;
                g.fill(x, at, x + 18, at + 18, 0x40704A2C);
                g.fill(x + 1, at + 1, x + 17, at + 17, 0x30FFF3C4);
                if (i < pal.size()) Choosing.part(g, pal.get(i), x + 1, at + 1);
                if (!hovering(LEFT + i * 19, 128, 18, 18, mx, my)) continue;
                if (i < pal.size()) tip(Choosing.told(pal.get(i), false));
                else setTooltipForNextRenderPass(tr("screen.palette.add"));
            }
        }
    }

    private void bill(GuiGraphics g, int mx, int my) {
        bill.clear();
        var power = ClientBook.bills;
        var b = Agenda.sheet();
        if (b == null) {
            var why = Without.why();
            wrapped(g, why == null ? tr("screen.draft.none") : why, RIGHT, 30, WIDE, why == null ? FAINT : RUST);
            return;
        }
        var cuts = tr("bill.cuts", Hud.number(b.cuts()));
        var fills = tr("bill.fills", Hud.number(b.fills()));
        float room = Math.min(1, (WIDE - 6f) / (font.width(cuts) + font.width(fills))); // side by side in any language
        Hud.fit(g, font, cuts, leftPos + RIGHT, topPos + 12, Mth.ceil(font.width(cuts) * room), 1, RUST);
        Hud.fit(g, font, fills, leftPos + RIGHT + WIDE - Mth.ceil(font.width(fills) * room), topPos + 12, Mth.ceil(font.width(fills) * room), 1, 0xFF2F6FA8);
        int top = 24;
        if (b.moves() > 0) {
            text(g, tr("bill.moves", Hud.number(b.moves())), RIGHT, top, 0xFF6E4A96);
            top += 11;
        }
        if (b.blocked() > 0) {
            text(g, tr("bill.blocked", Hud.number(b.blocked())), RIGHT, top, FAINT);
            top += 11;
        }
        if (!free) {
            text(g, tr("screen.energy"), RIGHT, top, INK);
            if (b.poor()) seal(tr("screen.energy"), RIGHT, top, "energy.2", mx, my);
            var e = Component.literal(Hud.number(b.energy()) + " / " + Hud.number(power.power()));
            text(g, e, RIGHT + WIDE - font.width(e), top, b.poor() ? RUST : LEAF);
        }
        top += free ? 2 : 13;
        if (b.seconds() >= 0) {
            var time = Component.literal(Agenda.clock(b.seconds()));
            Hud.fit(g, font, tr("screen.queue.time"), leftPos + RIGHT, topPos + top - 2, WIDE - font.width(time) - 6, 1, INK);
            text(g, time, RIGHT + WIDE - font.width(time), top - 2, FAINT);
            top += 9;
        }
        g.fill(leftPos + RIGHT, topPos + top, leftPos + RIGHT + WIDE, topPos + top + 1, 0x508E2A22);
        top += 3;
        if (b.undo()) {
            wrapped(g, tr("screen.queue.back"), RIGHT, top + 2, WIDE, FAINT);
            rows = 0;
            return;
        }
        if (!b.asks().isEmpty()) {
            Hud.fit(g, font, tr(choosing != null && !choosing.straight && !free ? "screen.bill.green" : "screen.bill.change"), leftPos + RIGHT, topPos + top - 1, WIDE, 0.75f, FAINT);
            top += 9;
        }
        rows = 0; // as many as end before the paper does, or the ways of the trail begin, once the last one is the last of all
        var asks = b.asks();
        int end = TALL - 14 - (Shelf.there() ? Shelf.HIGH : 0) - Without.tall(b.out());
        Without.out(this, g, b.out(), leftPos + RIGHT, topPos + end + 3, mx, my);
        for (int i = asks.size() - 1, left = end - top; i >= 0 && (left -= tall(asks.get(i))) >= 0; i--) rows++;
        scroll = Mth.clamp(scroll, 0, asks.size() - rows);
        int ry = top, i = scroll;
        for (; i < asks.size() && ry + tall(asks.get(i)) <= end; ry += tall(asks.get(i++))) {
            var l = asks.get(i);
            boolean lacks = l.missing() > 0;
            boolean hot = hovering(RIGHT, ry, WIDE, tall(l) - 1, mx, my) && Choosing.of(l.item(), null) != null, on = choosing != null && choosing.isOf(l.item());
            bill.add(new Shown(ry, tall(l) - 1, l.item()));
            if (hot || on) g.fill(leftPos + RIGHT - 2, topPos + ry - 1, leftPos + RIGHT + WIDE + 2, topPos + ry + tall(l) - 1, on ? 0x50FFC94A : 0x30B5661A);
            Hud.item(g, l.item(), leftPos + RIGHT, topPos + ry);
            Hud.fit(g, font, hot ? Hud.called(l.item()).copy().withStyle(net.minecraft.ChatFormatting.UNDERLINE) : Hud.called(l.item()), leftPos + RIGHT + 21, topPos + ry - 1, WIDE - 21, 0.75f, hot ? RUST : INK);
            text(g, Component.literal(Hud.number(l.need())), RIGHT + 21, ry + 8, FAINT);
            var right = l.missing() > 0 ? tr("bill.missing", Hud.number(l.missing())) : tr("bill.ok");
            if (!free || lacks) text(g, right, RIGHT + WIDE - font.width(right), ry + 8, lacks ? l.craftable() ? 0xFFA86A10 : RUST : LEAF);
            if (lacks) Hud.fit(g, font, parts(power, l), leftPos + RIGHT, topPos + ry + 16, WIDE, 0.6f, FAINT);
            if (!hovering(RIGHT, ry, WIDE, tall(l) - 1, mx, my)) continue;
            var tip = new ArrayList<Component>();
            tip.add(Hud.called(l.item()));
            if (l.item().isEmpty()) tip.addAll(serves());
            tip.add(row("screen.bill.head", l.need()));
            if (l.cut() > 0 && !free) tip.add(row("screen.bill.cut", l.cut()));
            if (!free) tip.add(row("screen.bill.bag", l.bag()));
            if (power.network() && !free) tip.add(row(stored(power), l.base()));
            setTooltipForNextRenderPass(tip.stream().map(Component::getVisualOrderText).toList());
        }
        if (i < asks.size()) text(g, Component.literal("…"), RIGHT + WIDE / 2 - 2, end - 3, FAINT);
    }

    /** What is missing has one more line under it, with where the rest comes from. */
    private static int tall(Agenda.Ask l) {
        return l.missing() > 0 ? 25 : 18;
    }

    private static String stored(ToClient.Bills b) {
        return b.link() == runo.compat.Networks.Reach.CHEST ? "screen.bill.chest" : "screen.bill.network";
    }

    private static Component parts(ToClient.Bills b, Agenda.Ask l) {
        var c = tr("screen.bill.bag").copy().append(" " + Hud.number(l.bag()));
        if (b.network()) c.append("  ").append(tr(stored(b))).append(" " + Hud.number(l.base()));
        if (l.cut() > 0) c.append("  ").append(tr("screen.bill.cut")).append(" " + Hud.number(l.cut()));
        return c;
    }

    /** Which blocks do for what is buried: those that are at hand, or a few of them when there are none. */
    private static List<Component> serves() {
        var out = new ArrayList<Component>(List.of(tr("bill.loose.why").copy().withStyle(net.minecraft.ChatFormatting.GRAY)));
        var s = ClientBook.stores;
        for (var f : Choosing.fillers()) {
            var some = s == null ? null : s.of(f.asItem());
            if (some == null || out.size() > 5) break;
            out.add(f.getName().append(": " + Words.number(some.all())).withStyle(some.spare() > 0 ? net.minecraft.ChatFormatting.GREEN : net.minecraft.ChatFormatting.GRAY)); // grey: the drawing already uses all of it
        }
        return out;
    }

    private static Component row(String key, long n) {
        return tr(key).copy().append(": " + Words.number(n)).withStyle(net.minecraft.ChatFormatting.GRAY);
    }

    private void more(GuiGraphics g, boolean below) {
        if (below) text(g, Component.literal("…"), RIGHT + WIDE / 2 - 2, TALL - 17, FAINT);
    }

    // ---- remembered buildings

    private void plans(GuiGraphics g, int mx, int my) {
        head(g, tr("screen.tab.plans"), LEFT, 12, "copy.1", null, mx, my);
        var p = ClientBook.plan;
        if (p.isEmpty()) wrapped(g, tr("screen.plans.none"), LEFT, 30, WIDE, FAINT);
        else {
            g.fill(leftPos + LEFT, topPos + 28, leftPos + LEFT + WIDE, topPos + 146, 0x30201512);
            Plans.draw(g, leftPos + LEFT + WIDE / 2, topPos + 92, WIDE - 18);
            var s = ClientBook.planSize;
            text(g, tr("screen.plans.size", s.getX(), s.getZ(), s.getY(), Hud.number(p.size())), LEFT, 151, INK);
            if (ClientBook.planMoves) text(g, tr("screen.plans.move"), LEFT, 162, 0xFF6E4A96);
        }
        word(LEFT, 204, tr("screen.plans.save"), () -> !p.isEmpty() && !ClientBook.planMoves, () -> {
            var file = Plans.save(name.getValue());
            if (file != null) {
                ClientBook.say(tr("say.exported", file), runo.net.ToClient.Tone.GOOD);
                name.setValue("");
                files = Plans.files();
            }
        });
        head(g, tr("screen.plans.files"), RIGHT, 12, "copy.10", null, mx, my);
        if (files.isEmpty()) wrapped(g, tr("screen.plans.nofiles"), RIGHT, 30, WIDE, FAINT);
        rows = 15;
        scroll = Mth.clamp(scroll, 0, Math.max(0, files.size() - rows));
        for (int i = scroll; i < Math.min(files.size(), scroll + rows); i++) {
            var f = files.get(i);
            word(RIGHT, 30 + (i - scroll) * 12, Component.literal(font.plainSubstrByWidth(Plans.title(f), WIDE)), () -> ClientBook.has(Page.PLATE), () -> {
                if (!Plans.send(f)) ClientBook.say(tr("say.import_failed"), runo.net.ToClient.Tone.BAD);
            });
        }
        more(g, files.size() > scroll + rows);
    }

    // ---- input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        Lesson.keyDown(InputConstants.Type.MOUSE.getOrCreate(button));
        for (var t : Tab.values()) {
            if (!Paper.over(leftPos, topPos, t.ordinal(), mx, my)) continue;
            if (t == back) goBack();
            else {
                if (t == tab && readings.containsKey(t)) turned(readings.get(t).go(0));
                if (t == tab) stay();
                show(t, true);
            }
            return true;
        }
        for (var s : seals)
            if (s.over(mx, my)) {
                explain(s);
                return true;
            }
        for (var w : words)
            if (w.on.getAsBoolean() && inside(w, mx, my)) {
                click();
                w.go.run();
                return true;
            }
        // The button that opened it closes it, but where it has something else to do: over an item, in a lesson, on the table of keys.
        if ((Keys.PAGES.matchesMouse(button) || brief && Keys.BLOCKS.matchesMouse(button)) && (hoveredSlot == null || !hoveredSlot.hasItem()) && menu.getCarried().isEmpty() && !(readings.containsKey(tab) && readings.get(tab).wants())) {
            onClose();
            return true;
        }
        if (tab == Tab.PAGES && ClientBook.free()) {
            for (int i = 0; i < BookData.PAGES; i++) if (overLent(i, mx, my)) take(i);
            return true;
        }
        if (tab == Tab.PAGES && ClientBook.book != null) {
            for (int i = 0; i < Rack.SLOTS; i++) {
                var s = menu.slots.get(BookData.PAGES + i);
                if (!Rack.isTool(s.getItem()) || !hovering(s.x + 2, s.y + 18, 13, 13, mx, my)) continue;
                click();
                ClientBook.act(Action.LOCK, i);
                return true;
            }
            if (ClientBook.book.link() != null && hovering(RIGHT, 102, WIDE, 9, mx, my)) {
                click();
                ClientBook.act(Action.UNLINK);
                return true;
            }
        }
        if (readings.containsKey(tab)) {
            turned(readings.get(tab).click(leftPos, topPos, mx, my, button, tab == Tab.GUIDE));
            return true;
        }
        if (tab == Tab.DRAFTS) {
            var to = Slips.at(this, slip, mx, my);
            if (to != null) {
                click();
                go(to);
                return true;
            }
            if (Shelf.there() && shelf.click(this, mx, my)) {
                if (Agenda.tool()) choosing(asked());
                return true;
            }
            boolean was = pairing.choosing();
            if (pairs() && pairing.click(this, mx, my, button)) {
                if (was != pairing.choosing()) search.setValue("");
                click();
                return true;
            }
            if (!was && choosing != null && !choosing.idle() && choosing.click(this, mx, my)) {
                click();
                return true;
            }
            if ((choosing == null || choosing.idle()) && Agenda.any() && mx < leftPos + RIGHT - 4 && Agenda.click(this, mx, my)) {
                click();
                scroll = 0;
                stood = null; // whoever is busy with the queue is not sent away
                return true;
            }
            var told = Agenda.sheet();
            if (told != null && !told.undo() && !told.out().isEmpty() && Without.click(told.out(), leftPos + RIGHT, topPos + TALL - 11 - (Shelf.there() ? Shelf.HIGH : 0) - Without.tall(told.out()), mx, my)) {
                click();
                return true;
            }
            for (var s : bill) {
                var whose = hovering(RIGHT, s.y, WIDE, s.h, mx, my) ? Agenda.whose(s.item) : null;
                var c = hovering(RIGHT, s.y, WIDE, s.h, mx, my) ? Choosing.of(s.item, whose) : null;
                if (c == null) continue;
                click();
                if (Agenda.tool() || !java.util.Objects.equals(whose, Agenda.at())) Agenda.look(whose);
                choosing(c);
                return true;
            }
            if (choosing == null && !Agenda.any() && ClientBook.mixes() && hovering(LEFT, 128, WIDE, 18, mx, my)) {
                click();
                choosing(Choosing.palette(false));
                return true;
            }
        }
        if (tab != Tab.PAGES) {
            EditBox in = null;
            for (var box : List.of(name, search)) {
                box.setFocused(box.visible && box.isMouseOver(mx, my));
                if (box.isFocused()) in = box;
            }
            setFocused(in);
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    protected boolean hasClickedOutside(double mx, double my, int left, int top, int button) {
        return super.hasClickedOutside(mx, my, left, top, button) && mx > leftPos - 24;
    }

    private void turned(int by) {
        if (Math.abs(by) == 1) paper.turn(by < 0);
        else if (by == 2) click();
        else if (by == 4) goBack();
    }

    private static void click() {
        Paper.play(Chime.TOUCH, 1, 0.8f);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        Lesson.keyUp(InputConstants.Type.MOUSE.getOrCreate(button));
        if (!readings.containsKey(tab)) return super.mouseReleased(mx, my, button);
        readings.get(tab).let();
        return true;
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        still.up(key, scan);
        Lesson.keyUp(InputConstants.getKey(key, scan));
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        if (readings.containsKey(tab) && readings.get(tab).scroll(leftPos, topPos, mx, my, (int) Math.signum(by))) return true;
        if (readings.containsKey(tab)) turned(readings.get(tab).turn(by > 0 ? -1 : 1));
        else if (tab == Tab.DRAFTS && Shelf.there() && shelf.scroll(this, mx, my, (int) Math.signum(by))) return true;
        else if (tab == Tab.DRAFTS && pairs() && pairing.scroll(this, mx, my, (int) Math.signum(by))) return true;
        else if (choosing != null && choosing.weigh(this, mx, my, (int) Math.signum(by))) return true;
        else if (choosing != null && mx < leftPos + RIGHT - 4) choosing.scroll(-(int) Math.signum(by));
        else if (tab == Tab.DRAFTS && choosing == null && Agenda.any() && mx < leftPos + RIGHT - 4) Agenda.scroll(-(int) Math.signum(by));
        else if (tab == Tab.DRAFTS && choosing == null && !Agenda.any() && ClientBook.mixes() && hovering(LEFT, 128, WIDE, 18, mx, my)) {
            var pal = runo.core.Mix.kinds(ClientBook.mix());
            int i = (int) (mx - leftPos - LEFT) / 19;
            if (i < pal.size()) Choosing.weigh(pal.get(i), (int) Math.signum(by));
        }
        else if (tab != Tab.PAGES) scroll = Math.max(0, scroll - (int) Math.signum(by));
        else return super.mouseScrolled(mx, my, by);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (still.is(key, scan)) return true;
        for (var box : List.of(name, search))
            if (box.visible && box.isFocused() && key != GLFW.GLFW_KEY_ESCAPE) {
                box.keyPressed(key, scan, mods);
                return true;
            }
        if (key == GLFW.GLFW_KEY_ESCAPE && tab == Tab.DRAFTS && pairing.choosing()) {
            pairing.back();
            search.setValue("");
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE && choosing != null && !choosing.straight && !brief) {
            choosing(null);
            return true;
        }
        Lesson.keyDown(InputConstants.getKey(key, scan));
        if (key == GLFW.GLFW_KEY_ESCAPE && back != null) {
            goBack();
            return true;
        }
        if (key != GLFW.GLFW_KEY_ESCAPE && readings.containsKey(tab) && readings.get(tab).typed(key, scan)) return true;
        if (Keys.BOOK.matches(key, scan) || Keys.PAGES.matches(key, scan) || Keys.BLOCKS.matches(key, scan) && (brief || tab == Tab.DRAFTS)) {
            onClose();
            return true;
        }
        if (Keys.BLOCKS.matches(key, scan)) {
            show(Tab.DRAFTS, true);
            Agenda.open(true);
            choosing(asked());
            return true;
        }
        if (readings.containsKey(tab) && (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT)) {
            turned(readings.get(tab).turn(key == GLFW.GLFW_KEY_LEFT ? -1 : 1));
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
