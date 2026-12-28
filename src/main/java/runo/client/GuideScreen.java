package runo.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.NotNull;
import org.lwjgl.glfw.GLFW;

/** The apprentice's grimoire, open: the guide, and the language it is read in. The very first time, the language comes first. */
public final class GuideScreen extends Screen {
    static final ItemStack ICON = new ItemStack(Items.KNOWLEDGE_BOOK);
    /** Where the guide was left, in either book. */
    static int at;
    private static boolean languages;

    private final Paper paper = new Paper();
    private Reading guide, tongues;
    private int left, top;

    private GuideScreen() {
        super(Component.translatable("item.runo.apprentice_grimoire"));
    }

    public static void open() {
        languages = Words.chosen().equals(Words.UNSET);
        Minecraft.getInstance().setScreen(new GuideScreen());
    }

    @Override
    protected void init() {
        left = (width - Paper.WIDTH) / 2;
        top = (height - Paper.TALL) / 2;
        write();
    }

    private void write() {
        guide = Guide.guide(at);
        tongues = Guide.languages(() -> {
            write();
            show(false);
        });
    }

    private Reading reading() {
        return languages ? tongues : guide;
    }

    private void show(boolean tongue) {
        if (languages == tongue) return;
        paper.turn(!tongue);
        languages = tongue;
    }

    @Override
    public void tick() {
        paper.tick();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(@NotNull GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g);
        Paper.mark(g, this, left, top, 0, !languages, ICON, Component.translatable("runo.screen.tab.guide"), mx, my);
        Paper.mark(g, this, left, top, 1, languages, null, Component.translatable("runo.screen.tab.language"), mx, my);
        Paper.book(g, left, top, false);
        reading().draw(g, this, left, top, mx, my, !languages);
        at = guide.spread;
        paper.sheet(g, left, top, partial, Paper.TALL);
        super.render(g, mx, my, partial);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        for (int i = 0; i < 2; i++)
            if (Paper.over(left, top, i, mx, my)) {
                if (i == 0 && !languages && guide.go(0) != 0) paper.turn(true);
                show(i == 1);
                return true;
            }
        return turned(reading().click(left, top, mx, my, !languages));
    }

    private boolean turned(int by) {
        if (Math.abs(by) == 1) paper.turn(by < 0);
        return by != 0;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        return turned(reading().turn(by > 0 ? -1 : 1));
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) return turned(reading().turn(key == GLFW.GLFW_KEY_LEFT ? -1 : 1));
        if (Minecraft.getInstance().options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }
}
