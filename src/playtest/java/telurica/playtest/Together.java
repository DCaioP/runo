package telurica.playtest;

import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;
import telurica.book.BookMenu;
import telurica.client.BookScreen;
import telurica.client.ClientBook;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Map;

import static telurica.playtest.Hands.*;
import static telurica.playtest.Playtest.*;

/**
 * Two players on a dedicated server, each in its own game: {@code reader} uses the grimoire and {@code watcher}, who has none, looks on.
 * Nothing here may touch the server directly: everything is done with keys, the mouse and commands, as on any server.
 */
final class Together {
    static final String JOIN = System.getProperty("telurica.playtest.join", "");
    private static final BlockPos RAISED = new BlockPos(6, -60, 6);

    private Together() {}

    static void join() {
        int port = Integer.parseInt(JOIN.substring(JOIN.indexOf(':') + 1));
        for (int i = 0; i < 100; i++) {
            try (var s = new Socket()) {
                s.connect(new InetSocketAddress(JOIN.substring(0, JOIN.indexOf(':')), port), 500);
                break;
            } catch (java.io.IOException x) {
                rest(20);
            }
        }
        game(() -> {
            MC.setWindowActive(true);
            ConnectScreen.startConnecting(MC.screen, MC, ServerAddress.parseString(JOIN), new ServerData("playtest", JOIN, false), false);
        });
        if (!until(1200, () -> MC.level != null && MC.player != null && MC.screen == null)) throw new IllegalStateException("did not get in: " + MC.screen);
        rest(40);
    }

    private static void say(String command) {
        game(() -> {
            MC.player.connection.sendCommand(command);
        });
        rest(2);
    }

    private static boolean raised() {
        return MC.level.getBlockState(RAISED).is(Blocks.DIRT) || MC.level.getBlockState(RAISED).is(Blocks.GRASS_BLOCK);
    }

    private static boolean both() {
        return MC.level.players().size() > 1;
    }

    static void reader() {
        for (var c : new String[]{"gamerule sendCommandFeedback false", "gamerule doMobSpawning false", "gamerule randomTickSpeed 0", "gamerule doDaylightCycle false", "time set 4000", "fill 0 -60 0 16 -50 16 air", "fill 0 -61 0 16 -61 16 grass_block",
                "gamemode survival @s", "clear @s", "tp @s 0.5 -60 0.5",
                "give @s telurica:grimoire_diamond{Energy:500000}", "give @s telurica:rune_sprout", "give @s telurica:stake", "give @s diamond_pickaxe", "give @s diamond_shovel", "give @s dirt 640"}) say(c);
        check("the other player is there", until(1200, Together::both), "alone");
        rest(20);
        int k = code("key.telurica.book");
        down(k);
        check("holding the key opens the pages", until(40, () -> MC.screen instanceof BookScreen), MC.screen);
        up(k);
        rest(4);
        for (int i = 0; i < 5; i++) {
            int n = BookMenu.OWN + 27 + i;
            if (i > 0) slot(n, true);
        }
        rest(6);
        shot("reader-0-pages");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
        if (!ClientBook.open()) tap(k);
        check("the key opens the book", until(40, ClientBook::open), "closed");
        rest(20);
        tap(GLFW.GLFW_KEY_1);
        look(6.5, -60.01, 6.5, 8);
        rest(3);
        button(USE, true);
        rest(3);
        look(6.5, -56.8, 6.5, 12);
        rest(3);
        shot("reader-1-pull");
        button(USE, false);
        rest(14);
        shot("reader-2-bill");
        tap(code("key.telurica.execute"));
        rest(4);
        film("reader-3-work", 5, 8);
        check("the ground rises", until(600, Together::raised), MC.level.getBlockState(RAISED));
        rest(50);
        shot("reader-4-done");
        tap(code("key.telurica.undo"));
        check("and goes back", until(800, () -> !raised()), "still there");
        rest(60);
    }

    static void watcher() throws Exception {
        say("gamemode survival @s");
        say("tp @s -3.5 -60 6.5");
        check("the other player is there", until(1200, Together::both), "alone");
        look(1.5, -58.8, 1.5);
        var f = Class.forName("telurica.client.Floating").getDeclaredField("HOLDERS");
        f.setAccessible(true);
        var holders = (Map<?, ?>) f.get(null);
        check("the other player's book is seen", until(1200, () -> game(() -> holders.keySet().stream().anyMatch(id -> !id.equals(MC.player.getId())))), "not seen");
        rest(16);
        shot("watcher-0-book");
        film("watcher-1-draws", 3, 20);
        check("and the ground rising", until(900, Together::raised), MC.level.getBlockState(RAISED));
        look(5.5, -58.5, 5.5);
        film("watcher-2-work", 4, 8);
        check("and going back", until(1000, () -> !raised()), "still there");
        check("without a book, there is nothing to open", !ClientBook.open(), "open");
        shot("watcher-3-end");
    }
}
