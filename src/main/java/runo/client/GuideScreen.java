package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** The apprentice's grimoire, open: the guide, and the language it is read in. The very first time, the language comes first. */
public final class GuideScreen extends Screen {
    static final ItemStack ICON = new ItemStack(Items.KNOWLEDGE_BOOK);
    /** Where the guide was left, in either book. */
    static int at;
    private static boolean languages;
    /** What somebody came to read from another screen, that screen's name, and where the guide was open before. */
    @Nullable private String wanted;
    @Nullable private Component from;
    private int before;

    private final Paper paper = new Paper();
    private Reading guide, tongues;
    /** What was being read until just now, whose letters are still to fly away. */
    @Nullable private Reading leaving;
    private int left, top;

    private GuideScreen() {
        super(Component.translatable("item.runo.apprentice_grimoire"));
    }

    public static void open() {
        languages = Words.chosen().equals(Words.UNSET);
        Minecraft.getInstance().setScreen(new GuideScreen());
    }

    /** Opens the guide where that is explained, over the screen that is open: closing it goes back there. */
    static void over(String place, Component from) {
        languages = false;
        var s = new GuideScreen();
        s.wanted = place;
        s.from = from;
        s.before = at;
        Minecraft.getInstance().pushGuiLayer(s);
    }

    @Override
    protected void init() {
        Lesson.noKeys();
        left = (width - Paper.WIDTH) / 2;
        top = (height - Paper.TALL) / 2;
        write();
        if (wanted != null) paper.turn(false);
    }

    private void write() {
        guide = Guide.guide(at);
        if (wanted != null) {
            guide.find(wanted);
            guide.from(from);
        }
        tongues = Guide.languages(() -> {
            show(false); // first, so that what flies away is still in the language it was in
            write();
        });
    }

    private Reading reading() {
        return languages ? tongues : guide;
    }

    private void show(boolean tongue) {
        if (languages == tongue) return;
        paper.turn(!tongue);
        leaving = reading();
        languages = tongue;
    }

    @Override
    public void onClose() {
        if (wanted != null) {
            at = before;
            Paper.play(runo.registry.ModRegistry.SOUND_PAGE.get(), 0.9f, 0.5f);
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        Paper.mark(g, this, left, top, 0, !languages, ICON, Component.translatable("runo.screen.tab.guide"), mx, my);
        Paper.mark(g, this, left, top, 1, languages, null, Component.translatable("runo.screen.tab.settings"), mx, my);
        Paper.book(g, left, top, false);
        if (leaving != null) leaving.loose(g, this, left, top, languages ? 1 : -1);
        leaving = null;
        reading().draw(g, this, left, top, mx, my, !languages);
        at = guide.spread;
        paper.sheet(g, left, top, Paper.TALL);
        super.render(g, mx, my, partial);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        Lesson.keyDown(InputConstants.Type.MOUSE.getOrCreate(button));
        for (int i = 0; i < 2; i++)
            if (Paper.over(left, top, i, mx, my)) {
                if (i == 0 && !languages) {
                    wanted = null; // here to read, then
                    guide.from(null);
                    if (guide.go(0) != 0) paper.turn(true);
                }
                show(i == 1);
                return true;
            }
        return turned(reading().click(left, top, mx, my, button, !languages));
    }

    private boolean turned(int by) {
        if (Math.abs(by) == 1) paper.turn(by < 0);
        else if (by == 4) onClose();
        return by != 0;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        Lesson.keyUp(InputConstants.Type.MOUSE.getOrCreate(button));
        reading().let();
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean keyReleased(int key, int scan, int mods) {
        Lesson.keyUp(InputConstants.getKey(key, scan));
        return super.keyReleased(key, scan, mods);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        if (reading().scroll(left, top, mx, my, (int) Math.signum(by))) return true;
        return turned(reading().turn(by > 0 ? -1 : 1));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        Lesson.keyDown(InputConstants.getKey(key, scan));
        if (key != GLFW.GLFW_KEY_ESCAPE && reading().typed(key, scan)) return true;
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) return turned(reading().turn(key == GLFW.GLFW_KEY_LEFT ? -1 : 1));
        if (Minecraft.getInstance().options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
