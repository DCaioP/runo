package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraftforge.client.settings.IKeyConflictContext;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;
import runo.book.BookData;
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
            // Not "pages" nor "screen", its names when it had no key and when it had the middle button: what was saved then would win over this.
            PAGES = reading("leaves", GLFW.GLFW_KEY_B), BLOCKS = reading("blocks", GLFW.GLFW_KEY_N), TOOLS = reading("tools", GLFW.GLFW_KEY_H),
            EXECUTE = reading("execute", GLFW.GLFW_KEY_X), CANCEL = new Own("cancel", KeyModifier.SHIFT, GLFW.GLFW_KEY_X), UNDO = reading("undo", GLFW.GLFW_KEY_Z), REDO = reading("redo", InputConstants.UNKNOWN.getValue()), MODE = reading("mode", GLFW.GLFW_KEY_R), CLEAR = reading("clear", GLFW.GLFW_KEY_C), BAR = reading("bar", GLFW.GLFW_KEY_V);
    static final KeyMapping[] ALL = {BOOK, PAGES, BLOCKS, BAR, TOOLS, EXECUTE, CANCEL, UNDO, REDO, MODE, CLEAR};
    private static final KeyMapping[] OWN = {PAGES, BLOCKS, BAR, TOOLS, EXECUTE, CANCEL, UNDO, REDO, MODE, CLEAR};

    /** The key of the book has not been let go since it was used. */
    private static boolean held;
    /** Steps asked for as in any editor, with Ctrl held: back, and forward again when Shift is held too. */
    private static final java.util.ArrayDeque<Boolean> STEPS = new java.util.ArrayDeque<>();
    /** What was asked of the works: to do what is drawn, or, false, to give up the one that is going on. */
    private static final java.util.ArrayDeque<Boolean> ORDERS = new java.util.ArrayDeque<>();
    /** The mode key went down since the last tick; and whether one was sneaking then, or began to before it was over. */
    private static boolean mode, sneaks;

    private Keys() {}

    private static KeyMapping reading(String name, int key) {
        return new Own(name, KeyModifier.NONE, key);
    }

    /**
     * A key of the open book. One without Shift, Ctrl or Alt works while those are held as well: whoever flies fast has the key to sprint down, and whoever sinks or sneaks the other
     * one. The game would let it go by, as it does with everything that is not a key of its own.
     */
    private static final class Own extends KeyMapping {
        Own(String name, KeyModifier with, int key) {
            super("key.runo." + name, READING, with, InputConstants.Type.KEYSYM, key, GROUP);
        }

        @Override
        public boolean isConflictContextAndModifierActive() {
            return getKeyModifier() == KeyModifier.NONE ? getKeyConflictContext().isActive() : super.isConflictContextAndModifierActive();
        }

        @Override
        public boolean isActiveAndMatches(InputConstants.Key key) {
            return key != InputConstants.UNKNOWN && key.equals(getKey()) && isConflictContextAndModifierActive();
        }
    }

    /** The keys that are down as a screen comes up. Each goes on saying so, as when writing, and until it is let go that is no wish to close what it has just opened. */
    static final class Still {
        private final java.util.List<KeyMapping> down = new java.util.ArrayList<>(java.util.Arrays.stream(ALL).filter(KeyMapping::isDown).toList());

        boolean is(int key, int scan) {
            return down.stream().anyMatch(k -> k.matches(key, scan));
        }

        void up(int key, int scan) {
            down.removeIf(k -> k.matches(key, scan));
        }
    }

    /**
     * How one goes from the runes to the tools of the book, and back. The guide says it, as {tools}, and its lesson answers to it, both through here and
     * nowhere else.
     */
    static Component toTools() {
        return Words.key(TOOLS);
    }

    /** Whether that was it, once, on a screen, where the game does not follow what is held. */
    static boolean isToTools(int key, int scan) {
        return TOOLS.matches(key, scan) && Lesson.held(TOOLS) < 0.05f;
    }

    /** Before anyone looks at the keys: with the book open, 1 to 9 turn the pages of the bar in use, and its other keys are its own. */
    static void early() {
        var mc = Minecraft.getInstance();
        if (!ClientBook.open() || mc.screen != null) return;
        alone();
        while (mc.options.keyPickItem.consumeClick()) Gesture.pick();
        for (int i = 0; i < 9; i++) while (mc.options.keyHotbarSlots[i].consumeClick()) {
            if (Modes.isOpen()) Modes.pick(i);
            else if (ClientBook.wields()) ClientBook.wieldAt(i);
            else ClientBook.turnTo(ClientBook.bar() * BookData.BAR + i);
        }
    }

    /**
     * With the book open its keys are its own: R reloads the shaders for everybody who has Iris or Oculus, and a big modpack has something on every letter.
     * Some look at them once a tick, and some, Oculus among them, as soon as the key goes down.
     */
    static void alone() {
        var mc = Minecraft.getInstance();
        if (!ClientBook.open() || mc.screen != null) return;
        for (var other : mc.options.keyMappings)
            for (var mine : OWN) if (other != mine && !java.util.List.of(ALL).contains(other) && other.getKeyModifier() == KeyModifier.NONE && other.getKey().equals(mine.getKey()) && !other.isUnbound()) while (other.consumeClick()) { }
    }

    /** A key went down, with what was held at that very moment: by the next tick it could be up again. */
    static void pressed(int key, int scan, int mods) {
        if (!ClientBook.open() || Minecraft.getInstance().screen != null) return;
        // The two are often the same key, and only what is held with it tells them apart. The game would let the one without anything go by while something is held.
        boolean cancel = CANCEL.matches(key, scan) && holds(CANCEL.getKeyModifier(), mods);
        if (cancel || EXECUTE.matches(key, scan)) {
            while (CANCEL.consumeClick()) { }
            while (EXECUTE.consumeClick()) { }
            ORDERS.add(!cancel);
            return;
        }
        if (MODE.matches(key, scan)) {
            boolean mine = sneaking();
            sneaks |= mine;
            while (MODE.consumeClick()) mine = true; // with something else held it may be the key of another
            mode |= mine;
            return;
        }
        if (Minecraft.getInstance().options.keyShift.matches(key, scan) && (mode || Modes.waits())) sneaks = true; // the two went down together, this one last
        if (steps(key, scan, mods)) STEPS.add((mods & GLFW.GLFW_MOD_SHIFT) == 0);
    }

    /** As in any editor: then it is no press of the undo key alone. */
    private static boolean steps(int key, int scan, int mods) {
        if (!UNDO.matches(key, scan) || (mods & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) == 0) return false;
        while (UNDO.consumeClick()) { }
        return true;
    }

    /** A key that is still down says so again. Held with Ctrl it was one step, and with Shift as well one forward. */
    static void repeated(int key, int scan, int mods) {
        if (ClientBook.open() && Minecraft.getInstance().screen == null) steps(key, scan, mods);
    }

    /** A key was let go. Where another mod has something on the two together, the game tells only that one. */
    static void released(int key, int scan) {
        if (MODE.matches(key, scan)) MODE.setDown(false);
    }

    /** Whether one sneaks, or is about to: the finger is there before the body bends, and the body is still bent when the finger has just left. */
    private static boolean sneaking() {
        var mc = Minecraft.getInstance();
        return mc.options.keyShift.isDown() || finger(mc.options.keyShift) || mc.player != null && mc.player.isShiftKeyDown();
    }

    private static boolean holds(KeyModifier what, int mods) {
        return switch (what) {
            case SHIFT -> (mods & GLFW.GLFW_MOD_SHIFT) != 0;
            case CONTROL -> (mods & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
            case ALT -> (mods & GLFW.GLFW_MOD_ALT) != 0;
            case NONE -> true;
        };
    }

    private static void order(boolean go) {
        if (go && Gesture.pave()) return; // first it is drawn, and seen
        ClientBook.act(go ? Action.EXECUTE : Action.CANCEL);
        Motion.did(go ? Motion.Act.EXECUTE : Motion.Act.CLEAR);
    }

    /** Whether the finger is on the key to sprint. Where one press is enough to go on sprinting, the game says yes long after it was let go. */
    static boolean sprint() {
        var o = Minecraft.getInstance().options;
        return o.toggleSprint().get() ? finger(o.keySprint) : o.keySprint.isDown();
    }

    /** What the window itself says of that key. */
    private static boolean finger(KeyMapping k) {
        var key = k.getKey();
        long w = Minecraft.getInstance().getWindow().getWindow();
        return switch (key.getType()) {
            case MOUSE -> GLFW.glfwGetMouseButton(w, key.getValue()) == GLFW.GLFW_PRESS;
            case KEYSYM -> key.getValue() != InputConstants.UNKNOWN.getValue() && InputConstants.isKeyDown(w, key.getValue());
            case SCANCODE -> false;
        };
    }

    private static void step(boolean back) {
        if (back && Gesture.unmark()) return; // what is still being marked goes first
        ClientBook.act(back ? Action.UNDO : Action.REDO);
        Motion.did(back ? Motion.Act.UNDO : Motion.Act.REDO);
    }

    static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null) {
            held = true; // a key that closed a screen is still down
            STEPS.clear();
            ORDERS.clear();
            mode = sneaks = false;
            Modes.forget();
            for (var k : ALL) while (k.consumeClick()) { }
            return;
        }
        // A key that stays down is pressed again and again, as when writing: one press is one time.
        boolean press = false;
        while (BOOK.consumeClick()) press = true;
        if (press && !held) ClientBook.act(mc.player.isShiftKeyDown() ? Action.RECALL : Action.TOGGLE);
        held = BOOK.isDown();
        while (PAGES.consumeClick()) ClientBook.act(Action.SCREEN);
        while (BLOCKS.consumeClick()) BookScreen.blocks();
        while (BAR.consumeClick()) ClientBook.swapBar();
        while (TOOLS.consumeClick()) ClientBook.climb(!ClientBook.wields());
        while (!ORDERS.isEmpty()) order(ORDERS.poll());
        // From here only what is on a button of the mouse. A key that stays down is pressed again and again, and would give up one work after the other.
        while (CANCEL.consumeClick()) if (CANCEL.getKey().getType() == InputConstants.Type.MOUSE) order(false);
        while (EXECUTE.consumeClick()) if (EXECUTE.getKey().getType() == InputConstants.Type.MOUSE) order(true);
        while (!STEPS.isEmpty()) step(STEPS.poll());
        while (UNDO.consumeClick()) step(true);
        while (REDO.consumeClick()) step(false);
        while (CLEAR.consumeClick()) {
            if (Gesture.path.isEmpty()) ClientBook.act(Action.CLEAR);
            else Lines.drop();
            Gesture.settle();
            Motion.did(Motion.Act.CLEAR);
        }
        while (MODE.consumeClick()) mode |= MODE.getKey().getType() == InputConstants.Type.MOUSE; // the keyboard was heard already, and now only says that the key is still down
        Modes.tick(mode, MODE.isDown(), sneaks || (mode || Modes.waits()) && sneaking());
        mode = sneaks = false;
    }
}
