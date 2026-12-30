package runo.playtest;

import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import org.lwjgl.glfw.GLFW;
import runo.book.BookMenu;
import runo.client.BookScreen;
import runo.client.ClientBook;

import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Map;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/**
 * Two players on a dedicated server, each in its own game: {@code reader} uses the grimoire and {@code watcher}, who has none, looks on.
 * Nothing here may touch the server directly: everything is done with keys, the mouse and commands, as on any server.
 */
final class Together {
    static final String JOIN = System.getProperty("runo.playtest.join", "");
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
                "give @s runo:grimoire_diamond{Energy:500000}", "give @s runo:rune_sprout", "give @s runo:stake", "give @s diamond_pickaxe", "give @s diamond_shovel", "give @s runo:telurite_plume", "give @s dirt 640"}) say(c);
        check("the other player is there", until(1200, Together::both), "alone");
        rest(20);
        tap(code("key.runo.book"));
        check("the key opens the book", until(40, ClientBook::open), "closed");
        rest(4);
        pages();
        check("the key opens the pages", until(40, () -> MC.screen instanceof BookScreen), MC.screen);
        rest(4);
        press(-10, 20); // a book without pages opens on what there is to read
        rest(10);
        for (int i = 0; i < 6; i++) {
            int n = BookMenu.OWN + 27 + i;
            if (i > 0) slot(n, true);
        }
        rest(6);
        shot("reader-0-pages");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
        if (!ClientBook.open()) tap(code("key.runo.book"));
        check("the book is open", until(40, ClientBook::open), "closed");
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
        tap(code("key.runo.execute"));
        rest(4);
        film("reader-3-work", 5, 8);
        check("the ground rises", until(600, Together::raised), MC.level.getBlockState(RAISED));
        rest(50);
        shot("reader-4-done");
        tap(code("key.runo.undo"));
        check("and goes back", until(800, () -> !raised()), "still there");
        rest(20);
        // A block broken with a tool of the book: here the client only guesses, and the server has to find the same.
        var stone = new BlockPos(1, -59, 2);
        say("setblock 1 -59 2 stone");
        look(1.5, -58.5, 2.5, 6);
        tap(code("key.runo.tools"));
        rest(60);
        button(HIT, true);
        check("a tool of the book breaks a block", until(30, () -> MC.level.getBlockState(stone).isAir()), MC.level.getBlockState(stone));
        button(HIT, false);
        rest(30);
        check("and the server says so too", MC.level.getBlockState(stone).isAir(), "it came back");
        var worn = ((runo.net.ToClient.Book) game(() -> LessonScene.field(ClientBook.class, "book"))).tools().stream().mapToInt(net.minecraft.world.item.ItemStack::getDamageValue).sum();
        check("for one use, beside the ones of the work", worn >= 1, worn);
        rest(20);
        tap(code("key.runo.tools"));
        rest(20);
        // A server throws out whoever flies without leave: it has to know that the plume gave it, up there and on the way down.
        int jump = MC.options.keyJump.getKey().getValue();
        tap(jump);
        tap(jump);
        check("the plume lifts them", until(10, () -> MC.player.getAbilities().flying), "no");
        down(jump);
        rest(24);
        up(jump);
        rest(110);
        check("the server lets them be", MC.level != null && MC.player.getAbilities().flying && MC.player.getY() > -54, MC.screen);
        shot("reader-5-aloft");
        tap(code("key.runo.book"));
        boolean[] hurt = {false};
        check("and they reach the ground", until(400, () -> {
            hurt[0] |= MC.player.hurtTime > 0;
            return MC.player.onGround();
        }), MC.screen);
        rest(4);
        check("whole", !hurt[0] && MC.player.hurtTime == 0, MC.player.getHealth());
        rest(60);
    }

    static void watcher() throws Exception {
        say("gamemode survival @s");
        say("tp @s -3.5 -60 6.5");
        check("the other player is there", until(1200, Together::both), "alone");
        look(1.5, -58.8, 1.5);
        var f = Class.forName("runo.client.Floating").getDeclaredField("HOLDERS");
        f.setAccessible(true);
        var holders = (Map<?, ?>) f.get(null);
        check("the other player's book is seen", until(1200, () -> game(() -> holders.keySet().stream().anyMatch(id -> !id.equals(MC.player.getId())))), "not seen");
        rest(16);
        shot("watcher-0-book");
        var reader = MC.level.players().stream().filter(p -> p != MC.player).findFirst().orElseThrow();
        int fov = game(() -> MC.options.fov().get());
        game(() -> MC.options.fov().set(40));
        look(reader.getX(), reader.getEyeY() - 0.4, reader.getZ());
        check("and the tool in their hand", until(600, () -> game(() -> runo.client.Seen.arm(reader, true, 0, 0, 0) != null)), "not seen");
        rest(10);
        shot("watcher-1-holds");
        float[] still = game(() -> runo.client.Seen.arm(reader, true, 0, 0, 0));
        float most = 0;
        boolean rose = false;
        for (int i = 0; i < 160 && !rose; i++) {
            float[] a = game(() -> runo.client.Seen.arm(reader, true, 0, 0, 0));
            for (int j = 0; a != null && still != null && j < 3; j++) most = Math.max(most, Math.abs(a[j] - still[j]) * 57.3f);
            rose = raised();
            if (i % 12 == 0) shot(String.format("watcher-1-uses-%03d", i));
            rest(1);
        }
        check("which moves when they use it", most > 12, most);
        game(() -> MC.options.fov().set(fov));
        look(1.5, -58.8, 1.5);
        check("and the ground rising", rose || until(900, Together::raised), MC.level.getBlockState(RAISED));
        look(5.5, -58.5, 5.5);
        film("watcher-2-work", 4, 8);
        check("and going back", until(1000, () -> !raised()), "still there");
        check("without a book, there is nothing to open", !ClientBook.open(), "open");
        // Then they take a tool out of it.
        var wields = Class.forName("runo.client.Seen").getDeclaredMethod("wields", net.minecraft.world.entity.LivingEntity.class);
        wields.setAccessible(true);
        look(reader.getX(), reader.getEyeY() - 0.4, reader.getZ());
        game(() -> MC.options.fov().set(40));
        check("the tool of the book is seen in the other player's hand", until(400, () -> game(() -> ((net.minecraft.world.item.ItemStack) wields.invoke(null, reader)).is(net.minecraft.world.item.Items.DIAMOND_PICKAXE))), "not seen");
        rest(8);
        film("watcher-3-tool", 6, 10);
        check("and it is gone again", until(400, () -> game(() -> ((net.minecraft.world.item.ItemStack) wields.invoke(null, reader)).isEmpty())), "still there");
        game(() -> MC.options.fov().set(fov));
        // Then they fly.
        var flyers = (Map<?, ?>) LessonScene.field(Class.forName("runo.client.Plumes"), "FLYERS");
        check("the other player is seen on wings", until(600, () -> game(() -> flyers.get(reader.getId()) != null && (boolean) LessonScene.field(flyers.get(reader.getId()), "up"))), flyers);
        for (int i = 0; i < 6; i++) {
            look(reader.getX(), reader.getY() + 1, reader.getZ(), 4);
            shot("watcher-4-flies-" + i);
        }
        check("and being set down", until(600, () -> game(() -> flyers.get(reader.getId()) != null && (boolean) LessonScene.field(flyers.get(reader.getId()), "soft"))), flyers);
        for (int i = 0; i < 6; i++) {
            look(reader.getX(), reader.getY() + 1, reader.getZ(), 4);
            shot("watcher-5-lands-" + i);
        }
        shot("watcher-3-end");
    }
}
