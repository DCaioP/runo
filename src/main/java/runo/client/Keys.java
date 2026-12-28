package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;
import runo.net.ToServer.Action;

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
    private static final String GROUP = "key.categories.runo";

    static final KeyMapping BOOK = new KeyMapping("key.runo.book", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, GROUP),
            PAGES = new KeyMapping("key.runo.pages", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), GROUP),
            EXECUTE = reading("execute", GLFW.GLFW_KEY_X), UNDO = reading("undo", GLFW.GLFW_KEY_Z), MODE = reading("mode", GLFW.GLFW_KEY_R), CLEAR = reading("clear", GLFW.GLFW_KEY_C);
    static final KeyMapping[] ALL = {BOOK, PAGES, EXECUTE, UNDO, MODE, CLEAR};
    private static final KeyMapping[] OWN = {EXECUTE, UNDO, MODE, CLEAR};

    /** Ticks the book key has been down; holding it opens the pages. */
    private static final int HOLD = 8;
    private static int held;
    private static double seen;
    private static boolean spent;

    private Keys() {}

    private static KeyMapping reading(String name, int key) {
        return new KeyMapping("key.runo." + name, READING, InputConstants.Type.KEYSYM, key, GROUP);
    }

    /** Before anyone looks at the keys: with the book open, 1 to 9 turn pages, and its other keys are its own. */
    static void early() {
        var mc = Minecraft.getInstance();
        if (!ClientBook.open() || mc.screen != null) return;
        // R reloads the shaders for everybody who has Iris or Oculus, and a big modpack has something on every letter.
        for (var other : mc.options.keyMappings)
            for (var mine : OWN) if (other != mine && other.getKeyModifier() == KeyModifier.NONE && other.getKey().equals(mine.getKey()) && !other.isUnbound()) while (other.consumeClick()) { }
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
        // After a hitch several ticks run in a row and nobody could have let go in between: only ticks of different frames count.
        boolean fresh = seen != ClientBook.seconds;
        seen = ClientBook.seconds;
        if (held > 0) {
            if (BOOK.isDown()) {
                if (fresh && ++held > HOLD && !spent) {
                    spent = true;
                    ClientBook.act(Action.SCREEN);
                }
            } else {
                if (!spent) ClientBook.act(mc.player.isShiftKeyDown() ? Action.RECALL : Action.TOGGLE);
                held = 0;
            }
        }
        while (PAGES.consumeClick()) ClientBook.act(Action.SCREEN);
        while (EXECUTE.consumeClick()) {
            ClientBook.act(Action.EXECUTE);
            Motion.did(Motion.Act.EXECUTE);
        }
        while (UNDO.consumeClick()) {
            ClientBook.act(Action.UNDO);
            Motion.did(Motion.Act.UNDO);
        }
        while (CLEAR.consumeClick()) {
            ClientBook.act(Action.CLEAR);
            Motion.did(Motion.Act.CLEAR);
        }
        while (MODE.consumeClick()) {
            Gesture.mode(mc.player.isShiftKeyDown());
            Motion.did(Motion.Act.MODE);
        }
    }
}
