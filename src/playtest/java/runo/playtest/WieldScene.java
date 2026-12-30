package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import org.lwjgl.glfw.GLFW;
import runo.Runo;
import runo.book.BookItem;
import runo.book.Grimoire;
import runo.book.Page;
import runo.core.Rack;
import runo.registry.ModRegistry;

import java.util.function.Consumer;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** Up to the tools of the book, one of them in the hand, and blocks broken with it: as long as with the same one really in the hand. */
final class WieldScene {
    private static final int X = -10, Z = -12;

    private WieldScene() {}

    /** The place of a wall that is looked at, one step away. */
    private static BlockPos at() {
        return new BlockPos(X, Land.height(X, -14) + 2, Z);
    }

    private static void put(Block b) {
        server(() -> level().setBlock(at(), b.defaultBlockState(), 3));
        rest(3);
    }

    private static boolean gone() {
        return server(() -> level().getBlockState(at()).isAir());
    }

    private static int wield() {
        return data().wield;
    }

    private static int wear(int i) {
        return server(() -> data().tools.getStackInSlot(i).getDamageValue());
    }

    /** How many {@link #breaks} broke so far: each one wears the tool by one. */
    private static int broken;

    /** Holds the button until it breaks, and says in how many ticks of the server that was, from the first blow. */
    private static long breaks(Block b) {
        put(b);
        long[] when = {-1, -1};
        Consumer<PlayerInteractEvent.LeftClickBlock> from = e -> {
            if (!e.getLevel().isClientSide && e.getAction() == PlayerInteractEvent.LeftClickBlock.Action.START && when[0] < 0) when[0] = level().getGameTime();
        };
        Consumer<BlockEvent.BreakEvent> to = e -> when[1] = level().getGameTime();
        game(() -> {
            MinecraftForge.EVENT_BUS.addListener(from);
            MinecraftForge.EVENT_BUS.addListener(to);
        });
        button(HIT, true);
        until(400, WieldScene::gone);
        button(HIT, false);
        game(() -> {
            MinecraftForge.EVENT_BUS.unregister(from);
            MinecraftForge.EVENT_BUS.unregister(to);
        });
        rest(8);
        if (gone()) broken++;
        return gone() ? when[1] - when[0] : 9999;
    }

    /**
     * The same, until two readings in a row agree. The game counts its own ticks and the server its own, so that on a busy machine one reading may be a tick
     * too short or too long; what is really slower is slower every time.
     */
    private static long steady(Block b) {
        long last = breaks(b);
        for (int i = 0; i < 4; i++) {
            long now = breaks(b);
            if (now == last) return now;
            last = now;
        }
        return last;
    }

    private static void open(boolean open) {
        if (data().open != open) tap(code("key.runo.book"));
        until(20, () -> data().open == open && runo.client.ClientBook.open() == open);
        rest(6);
    }

    private static void hand(ItemStack s) {
        server(() -> me().getInventory().setItem(me().getInventory().selected, s));
        rest(6);
    }

    private static boolean grounded() {
        return game(() -> MC.player.onGround() && !MC.player.getAbilities().flying);
    }

    /** Breaking from the air: by the plume as on the ground, by any other flight five times slower, as the game has it. */
    static void aloft() {
        fresh(Page.PLUMB, Page.STAKE, Page.PLAIN, Page.WIND);
        server(() -> {
            var p = at();
            for (int x = -5; x <= 5; x++) for (int y = -2; y <= 8; y++) for (int z = -3; z <= 4; z++) // a level spot
                level().setBlock(p.offset(x, y, z), (y == -2 ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
            me().getInventory().clearContent();
            me().getInventory().setItem(20, book(1));
            me().getAbilities().mayfly = me().getAbilities().flying = false;
            me().onUpdateAbilities();
            data().tools.setStackInSlot(0, new ItemStack(Items.IRON_PICKAXE));
            data().tools.setStackInSlot(3, new ItemStack(ModRegistry.PLUME.get()));
            data().changed();
        });
        stand(X + 0.5, -14.2, X + 0.5, at().getY() + 0.5, Z + 0.5);
        check("the plume lets them fly, and they stand", until(60, () -> grounded() && game(() -> MC.player.getAbilities().mayfly)), "no");
        int jump = MC.options.keyJump.getKey().getValue(), sneak = MC.options.keyShift.getKey().getValue(), key = code("key.runo.tools");
        long[][] ticks = new long[2][3]; // by a pick of one's own and by the one of the book; on the ground, by the plume, by another flight
        for (int how = 0; how < 3; how++) {
            if (how == 1) {
                rest(10);
                int tries = 0; // the game wants the two within seven ticks of its own, and with a heavy shader one tap may last longer than that
                do {
                    tap(jump);
                    tap(jump);
                } while (!until(10, () -> game(() -> MC.player.getAbilities().flying)) && ++tries < 4);
                Runo.LOG.info("[playtest] aloft after {} tries that failed; may fly: {}, on the ground: {}", tries, game(() -> MC.player.getAbilities().mayfly), game(() -> MC.player.onGround()));
                check("up they go", game(() -> MC.player.getAbilities().flying), "no");
                rest(30);
            }
            if (how == 2) {
                down(sneak);
                until(100, WieldScene::grounded);
                up(sneak);
                server(() -> {
                    data().tools.setStackInSlot(3, ItemStack.EMPTY);
                    data().changed();
                });
                rest(10);
                hover(X + 0.5, at().getY() + 0.2, -14.2, X + 0.5, at().getY() + 0.5, Z + 0.5);
            }
            look(X + 0.5, at().getY() + 0.5, Z + 0.5);
            rest(4);
            for (int i = 0; i < 2; i++) {
                hand(i == 0 ? new ItemStack(Items.IRON_PICKAXE) : ItemStack.EMPTY);
                if (i == 1) {
                    tap(key);
                    tap(GLFW.GLFW_KEY_2);
                    rest(8);
                    check("the pick of the book is up", wield() == 0, wield());
                }
                breaks(Blocks.DIRT); // the first one after another block waits a little less
                ticks[i][how] = steady(Blocks.STONE);
                if (how == 1) {
                    check("and still in the air", game(() -> MC.player.getAbilities().flying && !MC.player.onGround()), "on the ground");
                    put(Blocks.OBSIDIAN);
                    button(HIT, true);
                    film("aloft-" + (i == 0 ? "hand" : "book"), 3, 3);
                    button(HIT, false);
                    rest(4);
                }
                if (i == 1) tap(key);
                rest(4);
            }
        }
        for (int i = 0; i < 2; i++) { // the few ticks before the first blow and after the last are the same everywhere, so it is not five times on the clock
            String what = i == 0 ? "a pick in the hand" : "the pick of the book";
            Runo.LOG.info("[playtest] {}: {} ticks on the ground, {} by the plume, {} by another flight", what, ticks[i][0], ticks[i][1], ticks[i][2]);
            check(what + ": by the plume it takes as long as on the ground", Math.abs(ticks[i][1] - ticks[i][0]) <= 1, ticks[i][1] + " for " + ticks[i][0]);
            check(what + ": by another flight it is as slow as ever", ticks[i][2] > ticks[i][0] * 3, ticks[i][2] + " for " + ticks[i][0]);
        }
    }

    static void run() {
        fresh(Page.PLUMB, Page.STAKE, Page.PLAIN, Page.WIND);
        server(() -> {
            var p = at();
            for (int x = -5; x <= 5; x++) for (int y = -2; y <= 6; y++) for (int z = -3; z <= 4; z++) // a level spot
                level().setBlock(p.offset(x, y, z), (y == -2 ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), 2);
            me().getInventory().clearContent();
            me().getInventory().setItem(20, book(1));
            data().tools.setStackInSlot(3, new ItemStack(ModRegistry.HOURGLASS.get(), 5));
            data().changed();
        });
        stand(X + 0.5, -14.2, X + 0.5, at().getY() + 0.5, Z + 0.5);
        page(Page.PLAIN);
        rest(20);
        shot("wield-0-rune");
        int key = code("key.runo.tools"), sprint = MC.options.keySprint.getKey().getValue();

        // ---- up, along and down
        tap(key);
        check("the key goes up to the tools", until(10, () -> wield() == Rack.ANY), wield());
        put(Blocks.STONE);
        rest(20);
        shot("wield-1-best");
        check("the best one for stone is the pickaxe", game(WieldScene::shown).is(Items.DIAMOND_PICKAXE), game(WieldScene::shown));
        // With all the places taken by tools the row is at its widest.
        server(() -> {
            data().tools.setStackInSlot(3, new ItemStack(Items.SHEARS));
            data().tools.setStackInSlot(4, new ItemStack(Items.NETHERITE_HOE));
            data().changed();
        });
        rest(6);
        shot("wield-1-five");
        tap(GLFW.GLFW_KEY_5);
        rest(16);
        shot("wield-1-five-shears");
        int scale = game(() -> MC.options.guiScale().get());
        game(() -> {
            MC.options.guiScale().set(4);
            MC.resizeDisplay();
        });
        for (var code : new String[]{"de_de", "ru_ru", "ja_jp", "pt_br"}) {
            game(() -> runo.client.Words.choose(code));
            rest(4);
            shot("wield-1-five-4-" + code);
        }
        game(() -> {
            runo.client.Words.choose("game");
            MC.options.guiScale().set(scale);
            MC.resizeDisplay();
        });
        tap(GLFW.GLFW_KEY_1);
        server(() -> {
            data().tools.setStackInSlot(3, new ItemStack(ModRegistry.HOURGLASS.get(), 5));
            data().tools.setStackInSlot(4, ItemStack.EMPTY);
            data().changed();
        });
        rest(4);
        put(Blocks.DIRT);
        rest(20);
        check("for dirt, the shovel", game(WieldScene::shown).is(Items.DIAMOND_SHOVEL), game(WieldScene::shown));
        shot("wield-2-best-shovel");
        put(Blocks.OAK_LOG);
        rest(20);
        check("for a log, the axe", game(WieldScene::shown).is(Items.DIAMOND_AXE), game(WieldScene::shown));
        shot("wield-3-best-axe");
        wheel(-1);
        check("the wheel goes on to the first tool", until(10, () -> wield() == 0), wield());
        rest(16);
        shot("wield-4-pickaxe");
        wheel(-1);
        wheel(-1);
        check("to the third", until(10, () -> wield() == 2), wield());
        wheel(-1);
        check("and around, past the hourglasses", until(10, () -> wield() == Rack.ANY), wield());
        tap(GLFW.GLFW_KEY_3);
        check("the numbers are of the tools", until(10, () -> wield() == 1), wield());
        tap(GLFW.GLFW_KEY_9);
        rest(4);
        check("a number with no tool does nothing", wield() == 1 && data().page == 2, wield() + ", page " + data().page);
        tap(key);
        check("the key goes down", until(10, () -> wield() == Rack.HAND) && data().current() == Page.PLAIN, data().current());
        rest(16);
        shot("wield-5-down");
        down(sprint);
        rest(2);
        wheel(1);
        check("sprinting, the wheel goes up, to the one of the last time", until(10, () -> wield() == 1), wield());
        wheel(-1);
        check("and down", until(10, () -> wield() == Rack.HAND), wield());
        up(sprint);
        rest(4);

        // ---- as long as with the same one in the hand
        String[] names = {"stone", "dirt", "log"};
        Block[] blocks = {Blocks.STONE, Blocks.DIRT, Blocks.OAK_LOG};
        for (int round = 0; round < 2; round++) {
            long[] book = new long[3], any = new long[3], hand = new long[3];
            int[] used = new int[3];
            boolean better = round == 1;
            ItemStack[] tools = {new ItemStack(Items.DIAMOND_PICKAXE), new ItemStack(Items.IRON_SHOVEL), new ItemStack(Items.STONE_AXE)};
            if (better) for (var s : tools) s.enchant(Enchantments.BLOCK_EFFICIENCY, 2);
            server(() -> {
                for (int i = 0; i < 3; i++) data().tools.setStackInSlot(i, tools[i].copy());
                data().changed();
            });
            rest(4);
            open(true);
            breaks(Blocks.DIRT); // after a block that was broken the game waits a little before the next: so that each of these has had one before it
            for (int i = 0; i < 3; i++) {
                tap(key);
                tap(GLFW.GLFW_KEY_2 + i);
                rest(8);
                used[i] = -broken;
                book[i] = steady(blocks[i]);
                tap(GLFW.GLFW_KEY_1);
                rest(8);
                any[i] = steady(blocks[i]);
                used[i] += broken;
                tap(key);
                rest(4);
            }
            open(false);
            for (int i = 0; i < 3; i++) {
                hand(tools[i].copy());
                hand[i] = steady(blocks[i]);
            }
            hand(ItemStack.EMPTY);
            long bare = breaks(Blocks.STONE);
            open(true);
            for (int i = 0; i < 3; i++) {
                Runo.LOG.info("[playtest] {}{}: {} ticks from the book, {} with the best one, {} with the same in the hand", names[i], better ? ", Efficiency 2" : "", book[i], any[i], hand[i]);
                check("as long as in the hand: " + names[i], Math.abs(book[i] - hand[i]) <= 1 && Math.abs(any[i] - hand[i]) <= 1, book[i] + " and " + any[i] + " for " + hand[i]);
                check("and it wears: " + names[i], wear(i) == used[i], wear(i) + " for " + used[i]);
            }
            check("by hand it is another thing", bare > hand[0] * 3, bare + " for " + hand[0]);
        }

        // ---- what the hand looks like, and what must not get in the way
        server(() -> {
            for (int i = 0; i < 3; i++) data().tools.setStackInSlot(i, new ItemStack(new net.minecraft.world.item.Item[]{Items.DIAMOND_PICKAXE, Items.DIAMOND_SHOVEL, Items.DIAMOND_AXE}[i]));
            data().changed();
        });
        tap(key);
        tap(GLFW.GLFW_KEY_2);
        put(Blocks.OBSIDIAN);
        rest(10);
        button(HIT, true);
        film("wield-6-blow", 8, 2);
        // The book gives and takes energy all the time, and it is what is really in the hand.
        server(() -> me().getInventory().selected = 20 % 9);
        button(HIT, false);
        rest(6);
        server(() -> {
            me().getInventory().setItem(me().getInventory().selected, book(1));
            me().getInventory().setItem(20, ItemStack.EMPTY);
            me().connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(me().getInventory().selected));
        });
        rest(16);
        if (wield() != 0) {
            open(true);
            tap(key);
            tap(GLFW.GLFW_KEY_2);
            rest(12);
        }
        put(Blocks.STONE);
        button(HIT, true);
        for (int i = 0; i < 30 && !gone(); i++) {
            server(() -> BookItem.setEnergy(Grimoire.find(me()), BookItem.energy(Grimoire.find(me())) - 10));
            rest(1);
        }
        button(HIT, false);
        check("with the book in the hand and its energy going down, it still breaks", gone(), "it did not");
        rest(8);
        for (var c : new CameraType[]{CameraType.THIRD_PERSON_FRONT, CameraType.THIRD_PERSON_BACK}) {
            put(Blocks.OBSIDIAN);
            game(() -> MC.options.setCameraType(c));
            rest(6);
            shot("wield-7-" + (c == CameraType.THIRD_PERSON_FRONT ? "front" : "back"));
            button(HIT, true);
            film("wield-7-" + (c == CameraType.THIRD_PERSON_FRONT ? "front" : "back") + "-blow", 3, 2);
            button(HIT, false);
            game(() -> MC.options.setCameraType(CameraType.FIRST_PERSON));
            rest(4);
        }

        // A drawing stays as it is while the tool works, and the left button is of the rune again once it is put down.
        put(Blocks.AIR);
        tap(key);
        page(Page.PLAIN);
        server(() -> level().setBlock(new BlockPos(X, at().getY() - 1, Z + 1), Blocks.DIRT.defaultBlockState(), 3));
        look(X - 2.5, at().getY() - 1, Z + 1.5);
        rest(4);
        button(USE, true);
        look(X + 2.5, at().getY() - 1, Z + 1.5, 14);
        button(USE, false);
        rest(10);
        int drawn = drawn();
        check("something is drawn", drawn > 0, drawn);
        look(X + 0.5, at().getY() - 0.4, Z + 1.5);
        tap(key);
        rest(10);
        shot("wield-8-over-a-drawing");
        button(HIT, true);
        until(80, () -> server(() -> level().getBlockState(new BlockPos(X, at().getY() - 1, Z + 1)).isAir()));
        button(HIT, false);
        rest(6);
        check("the blows of the tool take nothing from the drawing", drawn() >= drawn - 1, drawn() + " of " + drawn);
        check("and they break", server(() -> level().getBlockState(new BlockPos(X, at().getY() - 1, Z + 1)).isAir()), "still there");
        server(() -> Grimoire.act(me(), runo.net.ToServer.Action.CLEAR, 0));

        // The middle button puts the tool down for a block.
        server(() -> me().getInventory().setItem(3, new ItemStack(Items.DIRT, 9)));
        look(X + 0.5, at().getY() - 2, Z + 1.5);
        rest(4);
        click(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE);
        rest(10);
        check("the middle button puts it down", wield() == Rack.HAND, wield());

        // About to break: nothing happens but a word about it, once.
        server(() -> {
            data().tools.getStackInSlot(0).setDamageValue(data().tools.getStackInSlot(0).getMaxDamage() - 1);
            data().changed();
        });
        look(X + 0.5, at().getY() + 0.5, Z + 0.5);
        put(Blocks.STONE);
        tap(key);
        tap(GLFW.GLFW_KEY_2);
        rest(8);
        button(HIT, true);
        rest(20);
        shot("wield-9-worn");
        button(HIT, false);
        check("the last use is not spent", !gone() && server(() -> data().tools.getStackInSlot(0).is(Items.DIAMOND_PICKAXE)), "it was");
        rest(4);
        server(() -> {
            for (int i = 0; i < 3; i++) data().tools.setStackInSlot(i, ItemStack.EMPTY);
            data().changed();
        });
        check("with no tools left it is the rune again", until(20, () -> wield() == Rack.HAND), wield());
        rest(6);
        tap(key);
        rest(6);
        check("and there is nothing to go up to", wield() == Rack.HAND, wield());
        shot("wield-10-no-tools");
        rest(20);
    }

    private static ItemStack shown() {
        try {
            var m = Class.forName("runo.client.Wielded").getDeclaredMethod("shown");
            m.setAccessible(true);
            return (ItemStack) m.invoke(null);
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }
}
