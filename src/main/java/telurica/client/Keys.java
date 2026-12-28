package telurica.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;
import telurica.net.ToServer.Action;

final class Keys {
    /** Keys that only exist while the grimoire is open, so they never fight with the rest of a big modpack. */
    private static final IKeyConflictContext READING = new IKeyConflictContext() {
        @Override
        public boolean isActive() {
            return ClientBook.open() && KeyConflictContext.IN_GAME.isActive();
        }

        @Override
        public boolean conflicts(IKeyConflictContext other) {
            return other == this;
        }
    };
    private static final String GROUP = "key.categories.telurica";

    static final KeyMapping BOOK = new KeyMapping("key.telurica.book", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, GROUP),
            PAGES = new KeyMapping("key.telurica.pages", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), GROUP),
            EXECUTE = reading("execute", GLFW.GLFW_KEY_X), UNDO = reading("undo", GLFW.GLFW_KEY_Z), MODE = reading("mode", GLFW.GLFW_KEY_R), CLEAR = reading("clear", GLFW.GLFW_KEY_C);
    static final KeyMapping[] ALL = {BOOK, PAGES, EXECUTE, UNDO, MODE, CLEAR};

    /** Ticks the book key has been down; holding it opens the pages. */
    private static final int HOLD = 8;
    private static int held;
    private static boolean spent;

    private Keys() {}

    private static KeyMapping reading(String name, int key) {
        return new KeyMapping("key.telurica." + name, READING, InputConstants.Type.KEYSYM, key, GROUP);
    }

    /** Before the game looks at its own keys: with the book open, 1 to 9 turn pages. */
    static void early() {
        var mc = Minecraft.getInstance();
        if (!ClientBook.open() || mc.screen != null) return;
        for (int i = 0; i < 9; i++) while (mc.options.keyHotbarSlots[i].consumeClick()) ClientBook.turnTo(i);
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            held = 0;
            for (var k : ALL) while (k.consumeClick()) { }
            return;
        }
        while (BOOK.consumeClick()) if (held == 0) {
            held = 1;
            spent = false;
        }
        if (held > 0) {
            if (BOOK.isDown()) {
                if (++held > HOLD && !spent) {
                    spent = true;
                    ClientBook.act(Action.SCREEN);
                }
            } else {
                if (!spent) ClientBook.act(mc.player.isShiftKeyDown() ? Action.RECALL : Action.TOGGLE);
                held = 0;
            }
        }
        while (PAGES.consumeClick()) ClientBook.act(Action.SCREEN);
        while (EXECUTE.consumeClick()) ClientBook.act(Action.EXECUTE);
        while (UNDO.consumeClick()) ClientBook.act(Action.UNDO);
        while (CLEAR.consumeClick()) ClientBook.act(Action.CLEAR);
        while (MODE.consumeClick()) Gesture.mode(mc.player.isShiftKeyDown());
    }
}
