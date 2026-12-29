package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.state.BlockState;
import runo.book.Page;
import runo.core.BlockMap;
import runo.core.Flip;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** The Plumb as a mirror, with the mouse: it is stood up, what is drawn is on both sides, then in all four corners, it is built, and it goes away again. */
final class MirrorScene {
    private static final Page[] BAR = {Page.PLUMB, Page.MOUNTAIN, Page.SPROUT, Page.COMPASS, Page.PLAIN};

    private MirrorScene() {}

    private static Flip flip() {
        return server(() -> data().flip);
    }

    private static Map<Long, BlockState> all() {
        return server(() -> {
            var m = new HashMap<Long, BlockState>();
            for (var d : data().drafts) if (d != null) m.putAll(d.map.cells);
            return m;
        });
    }

    /** How many blocks of it have no other half. */
    private static long odd(Map<Long, BlockState> m, Flip f) {
        return m.keySet().stream().filter(k -> f.images().stream().anyMatch(i -> !m.containsKey(i.at(BlockPos.of(k)).asLong()))).count();
    }

    private static int seen() {
        return kept("Gesture", "ghost") instanceof BlockMap m ? m.size() : 0;
    }

    static void run() {
        fresh(BAR);
        server(() -> {
            me().getInventory().setItem(0, book(2)); // the fast one
            for (int i = 0; i < 14; i++) me().getInventory().add(new ItemStack(Items.COBBLESTONE, 64));
        });
        int g = Land.height(0, 0), mode = code("key.runo.mode");
        hover(0, g + 11, -17, 0, g, 2);
        page(Page.PLUMB);
        rest(20);
        shot("mirror-0-plumb");
        tap(mode);
        rest(16);
        check("a tap of the mode key makes it a mirror", (int) kept("Gesture", "fold") == 1, kept("Gesture", "fold"));
        shot("mirror-1-in-hand");
        check("nothing stands yet", flip() == null, flip());
        click(USE);
        check("a click stands it there", until(20, () -> flip() != null) && flip().x() && !flip().z(), flip());
        rest(10);
        look(6, Land.height(6, 4), 4, 6);
        rest(4);
        shot("mirror-2-stands");

        // A mountain on the left has a twin on the right.
        page(Page.MOUNTAIN);
        rest(8);
        look(9, Land.height(9, 4), 4, 6);
        rest(6);
        shot("mirror-3-both-pointers");
        button(USE, true);
        rest(3);
        wheel(7);
        rest(8);
        int before = seen();
        shot("mirror-4-pulled");
        button(USE, false);
        rest(14);
        var f = flip();
        var m = all();
        check("seen on both sides before it is let go", before > 0 && Math.abs(before - m.size()) <= m.size() / 10, before + " and then " + m.size());
        check("it is on both sides", m.size() > 100 && m.keySet().stream().anyMatch(k -> 2 * BlockPos.getX(k) < f.x2()) && m.keySet().stream().anyMatch(k -> 2 * BlockPos.getX(k) > f.x2()), m.size());
        shot("mirror-5-drawn");
        // Undone in one go, and back.
        tap(code("key.runo.undo"));
        rest(12);
        check("one undo takes both", drawn() == 0, drawn());
        tap(code("key.runo.undo"), org.lwjgl.glfw.GLFW.GLFW_MOD_CONTROL | org.lwjgl.glfw.GLFW.GLFW_MOD_SHIFT);
        rest(12);
        if (drawn() == 0) { // the key alone, then
            button(USE, true);
            rest(3);
            wheel(7);
            rest(8);
            button(USE, false);
            rest(14);
        }
        check("and it can be drawn again", drawn() == m.size(), drawn() + " of " + m.size());
        // Wiped on one side, it is wiped on the other.
        button(HIT, true);
        rest(8);
        button(HIT, false);
        rest(10);
        check("the other button takes both back", drawn() < m.size() / 3, drawn());
        tap(code("key.runo.clear"));
        rest(8);

        // Four corners: a tower in each, seen from above.
        page(Page.PLUMB);
        rest(6);
        tap(mode);
        look(0, g, 2, 6);
        rest(8);
        shot("mirror-6-quarters");
        click(USE);
        check("two of them", until(20, () -> flip() != null && flip().x() && flip().z()), flip());
        page(Page.COMPASS);
        rest(6);
        hover(0, g + 20, -20, 0, g, 2);
        look(7, Land.height(7, 9), 9, 6);
        rest(6);
        button(USE, true);
        rest(3);
        look(9, Land.height(9, 11), 11, 6);
        rest(3);
        wheel(3);
        rest(6);
        shot("mirror-7-four");
        button(USE, false);
        rest(14);
        m = all();
        var four = flip();
        long x = m.keySet().stream().filter(k -> 2 * BlockPos.getX(k) > four.x2()).count(), z = m.keySet().stream().filter(k -> 2 * BlockPos.getZ(k) > four.z2()).count();
        check("one in each corner", m.size() > 30 && x > m.size() / 3 && x < m.size() * 2 / 3 && z > m.size() / 3 && z < m.size() * 2 / 3, x + ", " + z + " of " + m.size());
        shot("mirror-8-drawn");
        tap(code("key.runo.execute"));
        check("it is built", finish(2400), "still working");
        rest(20);
        check("all of it", drawn() == 0, drawn());
        shot("mirror-9-built");
        game(() -> MC.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
        page(Page.PLUMB);
        rest(16);
        shot("mirror-10-seen");
        game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
        rest(4);
        // A click on the mirror that stands takes it away; and so does the other button, wherever it points.
        look(four.x2() / 2.0 + 0.5, Land.height(0, 2) + 1, four.z2() / 2.0 + 0.5, 6);
        rest(6);
        shot("mirror-11-off");
        click(USE);
        check("a click on it takes it away", until(20, () -> flip() == null), flip());
        rest(6);
        click(USE);
        check("it stands again", until(20, () -> flip() != null), flip());
        look(12, Land.height(12, 6), 6, 6);
        rest(4);
        click(HIT);
        check("the other button takes it away from anywhere", until(20, () -> flip() == null), flip());
        // Back to being a plumb: the zero is still there to be set.
        tap(mode);
        rest(10);
        check("and round again it is a plumb", (int) kept("Gesture", "fold") == 0, kept("Gesture", "fold"));
        click(USE);
        rest(4);
        shot("mirror-12-plumb");
    }
}
