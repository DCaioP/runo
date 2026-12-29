package runo.playtest;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import runo.Config;
import runo.book.BookItem;
import runo.book.BookStore;
import runo.book.FarHand;
import runo.book.Grimoire;
import runo.book.Page;
import runo.net.ToServer;
import runo.registry.ModRegistry;

import java.util.UUID;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** The Telurite Spyglass, played: a block picked from far away, seen where it will be, put there, taken back; and all that it must not do. */
final class FarScene {
    /** A wall of bricks, fifty blocks away from where one stands in the air. */
    private static final int WALL = 24, EYES = -26, Z = -20, Y = Land.GROUND + 18;
    private static final int PICK = com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_MIDDLE;

    private FarScene() {}

    // ---- what the client sees

    private static Object aimed() {
        return game(() -> {
            var f = Class.forName("runo.client.Spyglass").getDeclaredField("aim");
            f.setAccessible(true);
            return f.get(null);
        });
    }

    @SuppressWarnings("unchecked")
    private static <T> T part(Object aim, String name) {
        try {
            var m = aim.getClass().getDeclaredMethod(name);
            m.setAccessible(true);
            return (T) m.invoke(aim);
        } catch (ReflectiveOperationException x) {
            throw new IllegalStateException(x);
        }
    }

    private static void hold(ItemStack s) {
        server(() -> me().getInventory().setItem(me().getInventory().selected, s));
        rest(4);
    }

    private static int count(net.minecraft.world.item.Item i) {
        return server(() -> me().getInventory().countItem(i));
    }

    private static int energy() {
        return server(() -> BookItem.energy(Grimoire.find(me())));
    }

    private static BlockState there(BlockPos p) {
        return server(() -> level().getBlockState(p));
    }

    private static void wall(double y, double z) {
        look(WALL, y, z);
        rest(3);
    }

    /** One click, and the block has to be the one that was shown, turned as it was shown. */
    private static BlockPos put(String what) {
        var a = aimed();
        check(what + ": it is seen before it is put", a != null && part(a, "state") != null, a);
        if (a == null || part(a, "state") == null) return null;
        BlockPos to = part(a, "to");
        BlockState want = part(a, "state");
        click(USE);
        rest(6);
        check(what + ": what is put is what was shown", there(to) == want, there(to) + ", and not " + want);
        return to;
    }

    static void run() {
        fresh(Page.PLAIN, Page.WIND);
        server(() -> {
            data().tools.setStackInSlot(1, new ItemStack(ModRegistry.SPYGLASS.get()));
            data().changed();
            me().getInventory().clearContent();
            me().getInventory().setItem(0, book(1));
            me().getInventory().setItem(20, new ItemStack(Items.BRICKS, 40));
            me().getInventory().selected = 5;
            for (int y = Land.GROUND + 2; y < Y + 12; y++) for (int z = Z - 14; z <= Z + 14; z++) level().setBlock(new BlockPos(WALL, y, z), (Math.abs(z - Z) % 5 == 4 ? Blocks.STONE_BRICKS : Blocks.BRICKS).defaultBlockState(), 2);
            level().setBlock(new BlockPos(WALL - 1, Y - 6, Z - 6), Blocks.CHEST.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), 3);
            level().setBlock(new BlockPos(WALL - 1, Y - 6, Z + 6), Blocks.STONE_BUTTON.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST), 3);
            for (int i = -3; i < 0; i++) level().setBlock(new BlockPos(WALL + i, Y + 8, Z - 8), Blocks.STONE_BRICKS.defaultBlockState(), 3);
        });
        hover(EYES, Y, Z + 0.5, WALL, Y + 2.5, Z + 0.5);
        page(Page.PLAIN);
        rest(20);
        film("far-0-beside-the-book", 3, 14);

        // The block, from the wall to the hand.
        click(PICK);
        rest(8);
        check("the middle button brings the block", server(() -> me().getMainHandItem().is(Items.BRICKS)), server(() -> me().getMainHandItem()));
        wall(Y + 2.5, Z + 0.5);
        var a = aimed();
        check("it is seen on the far wall", a != null && part(a, "state") != null && ((BlockPos) part(a, "to")).equals(new BlockPos(WALL - 1, Y + 2, Z)), a);
        check("the game itself reaches nothing", game(() -> MC.hitResult.getType()) == HitResult.Type.MISS, "something");
        rest(10);
        shot("far-1-preview");

        var heard = java.util.Collections.synchronizedList(new java.util.ArrayList<String>());
        net.minecraft.client.sounds.SoundEventListener ear = (sound, all) -> {
            if (sound.getLocation().getPath().startsWith("grimoire.far")) heard.add(sound.getLocation().getPath());
        };
        game(() -> MC.getSoundManager().addListener(ear));

        // One.
        int full = energy(), had = count(Items.BRICKS);
        button(USE, true);
        rest(1);
        button(USE, false);
        film("far-2-goes", 6, 1);
        rest(4);
        check("it is there", there(new BlockPos(WALL - 1, Y + 2, Z)).is(Blocks.BRICKS), there(new BlockPos(WALL - 1, Y + 2, Z)));
        check("for one block", count(Items.BRICKS) == had - 1, count(Items.BRICKS));
        check("and its price", full - energy() == Config.PLACE.get(), full - energy());

        // Many, with the button down, as the eyes go along the wall.
        button(USE, true);
        for (int i = 1; i <= 8; i++) {
            look(WALL, Y + 2.5, Z + 0.5 + i, 3);
            rest(3);
            if (i == 5) shot("far-3-held-down");
        }
        button(USE, false);
        rest(8);
        int n = 0;
        for (int i = 1; i <= 8; i++) if (there(new BlockPos(WALL - 1, Y + 2, Z + i)).is(Blocks.BRICKS)) n++;
        check("the button that stays down goes on putting", n >= 7, n);
        shot("far-3-row");
        var songs = java.util.List.copyOf(heard);
        boolean twice = false;
        for (int i = 1; i < songs.size(); i++) twice |= songs.get(i).equals(songs.get(i - 1)) || i > 1 && songs.get(i).equals(songs.get(i - 2));
        check("each of them is heard, and never as one of the last two", songs.size() >= n && !twice, songs);
        check("the hand and the wall add up", server(() -> me().getInventory().countItem(Items.BRICKS)) == had - (full - energy()) / Config.PLACE.get(), count(Items.BRICKS));

        // Whichever side it has, it is the side that was shown.
        hold(new ItemStack(Items.OAK_STAIRS, 16));
        wall(Y + 5.8, Z + 0.5);
        shot("far-4-stairs-top");
        var up = put("stairs upside down");
        wall(Y + 7.2, Z + 2.5);
        put("stairs on the floor");
        hold(new ItemStack(Items.OAK_SLAB, 16));
        wall(Y + 5.8, Z + 4.5);
        put("a slab at the top");
        wall(Y + 5.2, Z + 6.5);
        put("a slab at the bottom");
        hold(new ItemStack(Items.OAK_LOG, 16));
        wall(Y + 7.5, Z + 6.5);
        put("a log lying down");
        hold(new ItemStack(Items.TORCH, 16));
        wall(Y + 7.5, Z + 4.5);
        put("a torch on the wall");
        hover(EYES + 4, Y + 15, Z + 0.5, WALL, Y + 2.5, Z + 0.5); // to see the row from above
        hold(new ItemStack(Items.OAK_FENCE, 16));
        look(WALL - 0.5, Y + 3, Z + 3.5);
        rest(3);
        shot("far-4-fence");
        put("a fence on the row");
        hold(new ItemStack(Items.OAK_DOOR, 4));
        look(WALL - 0.5, Y + 3, Z + 5.5);
        rest(3);
        shot("far-4-door");
        var door = put("a door, both halves");
        check("the other half too", door != null && there(door.above()).is(Blocks.OAK_DOOR), "half a door");
        rest(4);
        shot("far-4-all");

        // A mistake.
        hover(EYES, Y, Z + 0.5, WALL, Y + 2.5, Z + 0.5);
        hold(new ItemStack(Items.BRICKS, 10));
        look(WALL - 1, Y + 2.5, Z + 0.5);
        rest(4);
        a = aimed();
        check("one's own block is known", a != null && (boolean) part(a, "mine"), a);
        shot("far-5-own");
        var mine = a == null ? BlockPos.ZERO : ((net.minecraft.world.phys.BlockHitResult) part(a, "hit")).getBlockPos();
        button(HIT, true);
        rest(1);
        button(HIT, false);
        film("far-5-back", 5, 1);
        rest(4);
        check("and that it comes back is heard as well", heard.stream().anyMatch(h -> h.startsWith("grimoire.far_back_wide")), heard);
        game(() -> MC.getSoundManager().removeListener(ear));
        check("it comes back", there(mine).isAir(), there(mine));
        check("to the hand", count(Items.BRICKS) == 11, count(Items.BRICKS));
        rest(6);
        wall(Y - 1.5, Z + 0.5);
        click(HIT);
        rest(8);
        check("the wall is not touched", there(new BlockPos(WALL, Y - 2, Z)).is(Blocks.BRICKS), there(new BlockPos(WALL, Y - 2, Z)));

        // What it does not do.
        look(WALL - 0.6, Y - 5.5, Z - 5.5);
        rest(4);
        shot("far-6-chest");
        click(USE);
        rest(10);
        check("the chest is not opened from there", MC.screen == null && server(() -> me().containerMenu == me().inventoryMenu), MC.screen);
        hold(ItemStack.EMPTY);
        look(WALL - 0.6, Y - 5.5, Z - 5.5);
        click(USE);
        click(HIT);
        rest(10);
        check("nor with an empty hand", MC.screen == null && there(new BlockPos(WALL - 1, Y - 6, Z - 6)).is(Blocks.CHEST), MC.screen);
        shot("far-6-empty-hand");
        look(WALL - 0.05, Y - 5.5, Z + 6.5);
        click(USE);
        rest(4);
        check("nor the button pressed", !there(new BlockPos(WALL - 1, Y - 6, Z + 6)).getValue(BlockStateProperties.POWERED), "pressed");

        // What does not fit is told before.
        hold(new ItemStack(Items.TORCH, 16));
        look(WALL - 1.5, Y + 8, Z - 7.5);
        rest(4);
        a = aimed();
        check("a torch does not hang", a != null && part(a, "state") == null, a);
        shot("far-7-no-fit");
        click(USE);
        rest(4);
        check("and is not put", count(Items.TORCH) == 16, count(Items.TORCH));

        // Without energy.
        hold(new ItemStack(Items.BRICKS, 10));
        int was = energy();
        server(() -> BookItem.setEnergy(Grimoire.find(me()), Config.PLACE.get() - 1));
        wall(Y + 2.5, Z - 3.5);
        rest(20);
        click(USE);
        rest(8);
        check("without energy nothing goes", count(Items.BRICKS) == 10, count(Items.BRICKS));
        shot("far-7-no-energy");
        server(() -> BookItem.setEnergy(Grimoire.find(me()), was));

        // From near everything is as it always was.
        server(() -> { // what was put against the chest
            level().setBlock(new BlockPos(WALL - 2, Y - 6, Z + 6), Blocks.AIR.defaultBlockState(), 3);
            for (var p : BlockPos.betweenClosed(WALL - 6, Y - 7, Z - 8, WALL - 2, Y - 2, Z - 3)) level().setBlock(p, Blocks.AIR.defaultBlockState(), 3);
        });
        hover(WALL - 3.8, Y - 6, Z - 5.5, WALL - 0.6, Y - 5.5, Z - 5.5);
        rest(6);
        check("from near there is nothing of it", aimed() == null, aimed());
        click(USE);
        check("and the chest opens", until(20, () -> MC.screen != null), MC.screen);
        if (MC.screen != null) tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
        rest(6);
        wall(Y - 3.5, Z - 5.5);
        int e = energy();
        click(USE);
        rest(6);
        check("a block from near is the game's, for no energy", there(new BlockPos(WALL - 1, Y - 4, Z - 6)).is(Blocks.BRICKS) && energy() == e, there(new BlockPos(WALL - 1, Y - 4, Z - 6)) + ", " + (e - energy()));

        // From over there somebody else does it.
        hover(EYES, Y, Z + 0.5, WALL, Y + 2.5, Z + 0.5);
        rest(4);
        other();

        // Closed, or with the rune, there is none of it.
        wall(Y + 2.5, Z - 5.5);
        had = count(Items.BRICKS);
        tap(code("key.runo.book"));
        rest(20);
        check("not with the book closed", aimed() == null, aimed());
        click(USE);
        rest(4);
        check("and nothing goes", count(Items.BRICKS) == had, count(Items.BRICKS));
        tap(code("key.runo.book"));
        rest(20);
        check("nor with the rune", aimed() == null, aimed());

        // What is shown gives back the memory it takes.
        click(PICK);
        wall(Y + 6.5, Z - 1.5);
        rest(40);
        long held = LeakScene.held();
        for (int i = 0; i < 24; i++) look(WALL, Y + 6.5 + i % 2, Z - 1.5 - i % 6, 10);
        long more = LeakScene.held() - held;
        check("the block that is only seen takes no memory for itself", more < 250, more + " MB more");
        page(Page.PLAIN);

        // In every language, and with the letters as large as they get.
        click(PICK);
        rest(6);
        wall(Y + 0.5, Z + 1.5);
        click(USE);
        rest(6);
        for (int scale : new int[]{3, 4}) {
            int before = MC.options.guiScale().get();
            game(() -> {
                MC.options.guiScale().set(scale);
                MC.resizeDisplay();
            });
            for (var code : new String[]{"en_us", "pt_br", "de_de", "fr_fr", "ru_ru", "ja_jp", "zh_cn", "ko_kr", "pl_pl", "es_es"}) {
                game(() -> runo.client.Words.choose(code));
                page(Page.WIND);
                page(Page.PLAIN);
                click(PICK);
                look(WALL - 1, Y + 0.5, Z + 1.5);
                rest(14);
                shot("far-8-" + scale + "-" + code);
            }
            game(() -> {
                MC.options.guiScale().set(before);
                MC.resizeDisplay();
            });
        }
        game(() -> runo.client.Words.choose("game"));
    }

    /** Where it goes in the book, what is said about it there, and what the guide tells, in every language. */
    static void inBook() {
        fresh(Page.PLAIN);
        server(() -> {
            data().tools.setStackInSlot(1, ItemStack.EMPTY);
            data().changed();
            me().getInventory().setItem(3, new ItemStack(ModRegistry.SPYGLASS.get()));
            me().getInventory().setItem(2, new ItemStack(ModRegistry.SPYGLASS.get()));
        });
        rest(4);
        pages();
        until(40, () -> MC.screen instanceof runo.client.BookScreen);
        rest(20);
        slot(runo.book.BookMenu.OWN + 27 + 3, true);
        rest(4);
        check("it goes among the tools", server(() -> data().holds(ModRegistry.SPYGLASS.get())), "it did not");
        slot(runo.book.BookMenu.OWN + 27 + 2, true);
        rest(4);
        check("and a second one does not", server(() -> me().getInventory().countItem(ModRegistry.SPYGLASS.get())) == 1, count(ModRegistry.SPYGLASS.get()));
        var s = ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) MC.screen).getMenu().slots.get(runo.book.BookData.PAGES + 1);
        for (int scale : new int[]{3, 4}) {
            game(() -> {
                MC.options.guiScale().set(scale);
                MC.resizeDisplay();
            });
            for (var code : runo.client.Words.all()) {
                game(() -> runo.client.Words.choose(code));
                rest(4);
                var at = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) MC.screen;
                aim(at.getGuiLeft() + s.x + 8, at.getGuiTop() + s.y + 8);
                rest(4);
                shot("book-" + scale + "-" + code);
            }
        }
        pages();
        rest(10);
        game(() -> {
            MC.options.guiScale().set(3);
            MC.resizeDisplay();
        });
        give(new ItemStack(ModRegistry.PRIMER.get()));
        for (var code : runo.client.Words.all())
            for (var id : new String[]{"rune", "covers"}) { // the first steps and what is looked up later: the two places where it is told
                game(() -> runo.client.Words.choose(code));
                game(() -> runo.client.GuideScreen.open());
                rest(4);
                LessonScene.open(id);
                rest(12);
                wheel(-1);
                rest(12);
                point(MC.screen.width / 2.0, MC.screen.height / 2.0);
                click(HIT);
                rest(4);
                shot("guide-" + id + "-" + code);
                wheel(-1);
                rest(12);
                click(HIT);
                rest(4);
                shot("guide-" + id + "-" + code + "-1");
                tap(org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE);
                rest(3);
            }
        game(() -> runo.client.Words.choose("game"));
    }

    /** Somebody who is there only on the server, with a book of their own. */
    private static void other() {
        var them = server(() -> {
            var p = new ServerPlayer(level().getServer(), level(), new GameProfile(UUID.randomUUID(), "Mason"));
            var c = new Connection(PacketFlow.SERVERBOUND);
            new EmbeddedChannel(c);
            level().getServer().getPlayerList().placeNewPlayer(c, p);
            p.setGameMode(GameType.SURVIVAL);
            p.setNoGravity(true);
            p.getAbilities().flying = true;
            p.teleportTo(level(), EYES + 5, Y + 0.4, Z - 2.5, -90, 0);
            p.getInventory().setItem(0, book(1));
            Grimoire.find(p);
            Grimoire.act(p, ToServer.Action.FLOAT, 0);
            var d = BookStore.of(p);
            d.tools.setStackInSlot(0, new ItemStack(ModRegistry.SPYGLASS.get()));
            d.bare = true;
            p.getInventory().selected = 1;
            p.getInventory().setItem(1, new ItemStack(Items.QUARTZ_BLOCK, 9));
            Grimoire.sendAll(p, d);
            return p;
        });
        look(EYES + 12, Y + 1.2, Z - 1.5);
        rest(30);
        shot("far-9-other");
        var at = new BlockPos(WALL, Y + 4, Z - 4);
        server(() -> {
            var eye = them.getEyePosition();
            var d = Vec3.atCenterOf(at).add(-0.5, 0, 0).subtract(eye).normalize();
            FarHand.put(them, new ToServer.Far(false, false, eye, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.asin(d.y)), at, Direction.WEST));
        });
        film("far-9-other-puts", 7, 1);
        check("what somebody else puts is there", until(20, () -> MC.level.getBlockState(at.west()).is(Blocks.QUARTZ_BLOCK)), MC.level.getBlockState(at.west()));
        look(WALL - 1, Y + 4.5, Z - 3.5);
        rest(4);
        var a = aimed();
        check("and is not to be taken by me", a != null && !(boolean) part(a, "mine"), a);
        server(() -> level().getServer().getPlayerList().remove(them));
        rest(4);
    }
}
