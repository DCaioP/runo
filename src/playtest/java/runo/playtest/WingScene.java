package runo.playtest;

import net.minecraft.client.CameraType;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
import runo.Config;
import runo.book.BookData;
import runo.book.BookItem;
import runo.book.BookMenu;
import runo.book.Grimoire;
import runo.book.Page;
import runo.book.Wings;
import runo.client.BookScreen;
import runo.registry.ModRegistry;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;
import static runo.playtest.WaysScene.kept;

/** Flies with a Telurite Plume as anybody would, in survival: nothing here lifts the player but the plume. */
final class WingScene {
    private static final List<String> HEARD = Collections.synchronizedList(new ArrayList<>());
    private static final SoundEventListener EAR = (s, all) -> HEARD.add(s.getLocation().getPath());
    private static double volume;
    /** What hurt them, for health comes back too soon to be looked at. */
    private static final List<String> HURT = Collections.synchronizedList(new ArrayList<>());

    private WingScene() {}

    private static int jump() {
        return MC.options.keyJump.getKey().getValue();
    }

    private static boolean flying() {
        return game(() -> MC.player.getAbilities().flying);
    }

    private static double high() {
        return game(() -> MC.player.getY());
    }

    private static int energy() {
        return server(() -> BookItem.energy(Grimoire.find(me())));
    }

    private static void energy(int fe) {
        server(() -> BookItem.setEnergy(Grimoire.find(me()), fe));
    }

    private static void camera(CameraType c) {
        game(() -> MC.options.setCameraType(c));
        rest(2);
    }

    /** Twice, and then held for a while. */
    private static void leap(int ticks) {
        tap(jump());
        tap(jump());
        down(jump());
        rest(ticks);
        up(jump());
        rest(2);
    }

    /** Waits for the ground, and tells how fast they came down at most, in blocks a tick, and how much it hurt. */
    private static float[] landing(int ticks, String film) {
        float[] most = {0, 0};
        HURT.clear();
        int[] n = {0};
        BooleanSupplier down = () -> game(() -> {
            most[0] = Math.max(most[0], (float) (MC.player.yo - MC.player.getY()));
            most[1] = Math.max(most[1], HURT.size());
            return MC.player.onGround();
        });
        until(ticks, () -> {
            if (film != null && n[0]++ % 8 == 4 && n[0] < 48) shot(film + "-" + n[0] / 8);
            return down.getAsBoolean();
        });
        check("the ground is reached", down.getAsBoolean(), high());
        if (!HURT.isEmpty()) System.out.println("[playtest] hurt by " + HURT);
        if (film != null) film(film + "-ground", 3, 2);
        rest(3);
        down.getAsBoolean();
        if (!HURT.isEmpty()) System.out.println("[playtest] hurt by " + HURT);
        return most;
    }

    private static int find(net.minecraft.world.item.Item item) {
        return game(() -> {
            var all = menu().slots;
            for (int i = BookMenu.OWN; i < all.size(); i++) if (all.get(i).getItem().is(item)) return i;
            return -1;
        });
    }

    /** The question mark of the tools leads to where they are explained, and the plume comes right after them: on the leaves that open or on the next ones. */
    private static void explained(String code) {
        var m = HelpScene.marks().stream().filter(x -> x.place().equals("runo.guide.tools.0")).findFirst().orElseThrow();
        aim(m.x() + m.w() - 6, m.y() + 4);
        rest(1);
        click(HIT);
        boolean told = false;
        for (int i = 0; i < 4 && !told; i++) {
            rest(12);
            aim(MC.screen.width / 2.0, MC.screen.height / 2.0);
            click(HIT);
            rest(6);
            shot("plume-1-guide-" + code + "-" + i);
            told |= game(() -> {
                var g = ((java.util.Map<?, ?>) LessonScene.field(MC.screen, "readings")).entrySet().stream().filter(e -> e.getKey().toString().equals("GUIDE")).findFirst().orElseThrow().getValue();
                var leaf = (Integer) ((java.util.Map<?, ?>) LessonScene.field(g, "places")).get("runo.guide.fly.1");
                return leaf != null && leaf / 2 == (int) LessonScene.field(g, "spread");
            });
            wheel(-1);
        }
        check("the question mark of the tools leads to the plume in " + code, told, "elsewhere");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
        if (!(MC.screen instanceof BookScreen)) pages();
        until(40, () -> MC.screen instanceof BookScreen);
        rest(6);
    }

    static void run() {
        game(() -> {
            var v = MC.options.getSoundSourceOptionInstance(SoundSource.PLAYERS);
            volume = v.get();
            v.set(1.0);
            MC.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(1.0);
            MC.getSoundManager().addListener(EAR);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.entity.living.LivingAttackEvent e) -> {
                if (e.getEntity() instanceof net.minecraft.server.level.ServerPlayer p) HURT.add(e.getSource().getMsgId() + " " + e.getAmount() + " after " + p.fallDistance + ", " + data().wings.shown());
            });
        });
        fresh(BAR);
        var plume = ModRegistry.PLUME.get();
        server(() -> { // whoever hovered in the scene before this one may still fly
            me().getAbilities().mayfly = me().getAbilities().flying = false;
            me().onUpdateAbilities();
            me().fallDistance = 0;
        });
        until(60, () -> game(() -> MC.player.onGround()));
        server(() -> {
            data().tools.setStackInSlot(2, ItemStack.EMPTY);
            for (int i = 0; i < 2; i++) me().getInventory().add(new ItemStack(plume));
        });
        rest(4);
        tap(jump());
        tap(jump());
        rest(2);
        check("without the plume nobody flies", !flying() && !server(() -> me().getAbilities().mayfly), "flying");
        until(40, () -> game(() -> MC.player.onGround()));

        // Into the book, with the pointer, in the place of a tool.
        pages();
        until(40, () -> MC.screen instanceof BookScreen);
        rest(12);
        shot("plume-0-bag");
        int from = find(plume);
        slot(from, false);
        slot(BookData.PAGES + 2, false);
        rest(4);
        check("the pointer puts it among the tools", server(() -> data().holds(plume)), "it is not there");
        int second = find(plume);
        slot(second, true);
        rest(3);
        check("one for each book", find(plume) == second && server(() -> data().tools.getStackInSlot(2).getCount()) == 1, "two");
        rest(8);
        slot(BookData.PAGES + 2, false);
        rest(8); // two clicks within a quarter of a second are a double click for the game, and that gathers instead of putting back
        slot(BookData.PAGES + 2, false); // taken out, and put back
        rest(2);
        check("it may be taken out and put back", server(() -> data().holds(plume)), "lost");
        shot("plume-1-place");
        for (int scale : new int[]{4, 3}) {
            game(() -> {
                MC.options.guiScale().set(scale);
                MC.resizeDisplay();
            });
            rest(4);
            for (var code : List.of("en_us", "pt_br", "de_de", "es_es", "fr_fr", "pl_pl", "ru_ru", "ja_jp", "zh_cn", "ko_kr")) {
                game(() -> runo.client.Words.choose(code));
                rest(2);
                var at = game(() -> menu().slots.get(BookData.PAGES + 2));
                aim(((BookScreen) MC.screen).getGuiLeft() + at.x + 8, ((BookScreen) MC.screen).getGuiTop() + at.y + 8);
                rest(1);
                shot("plume-1-tip" + scale + "-" + code);
            }
            if (scale == 4) for (var code : List.of("en_us", "pt_br", "de_de", "es_es", "fr_fr", "pl_pl", "ru_ru", "ja_jp", "zh_cn", "ko_kr")) {
                tap(GLFW.GLFW_KEY_ESCAPE);
                game(() -> runo.client.Words.choose(code));
                pages();
                until(40, () -> MC.screen instanceof BookScreen);
                rest(8);
                explained(code);
            }
            game(() -> runo.client.Words.choose("game"));
        }
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
        check("now they may fly", until(20, () -> game(() -> MC.player.getAbilities().mayfly)), "no");
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        rest(20);
        shot("plume-2-ground");
        int had = energy();
        rest(40);
        check("standing on the ground is free", energy() == had, had - energy());

        // Up.
        HEARD.clear();
        double y = high();
        tap(jump());
        tap(jump());
        check("jumping twice lifts them", until(6, WingScene::flying), "no");
        film("plume-3-rise", 4, 2);
        down(jump());
        rest(26);
        up(jump());
        check("up, as in creative", high() > y + 6, high() - y);
        check("it is heard", HEARD.stream().anyMatch(s -> s.startsWith("grimoire.rise_wide.")), HEARD);
        look(0.5, Land.height(0, 0) + 1, 0.5);
        rest(20);
        shot("plume-4-above");
        double held = high();
        had = energy();
        long t = level().getGameTime();
        rest(100);
        double sec = (level().getGameTime() - t) / 20.0;
        int spent = had - energy();
        check("in the air it costs by the second", Math.abs(spent - sec * Config.FLIGHT.get()) <= Config.FLIGHT.get(), spent + " in " + sec + " s");
        check("and they stay where they are", Math.abs(high() - held) < 0.2, high() - held);

        // The hands are free: a stroke from the air.
        page(Page.PLAIN);
        look(-3.5, Land.height(-4, -6) + 1, -5.5);
        button(USE, true);
        rest(3);
        look(3.5, Land.height(3, 0) + 1, 0.5, 14);
        shot("plume-5-drawing");
        button(USE, false);
        rest(6);
        check("drawing while flying", drawn() > 10, drawn());
        check("and still up there", flying() && high() > y + 6, high());
        shot("plume-6-drawn");
        tap(code("key.runo.undo"));
        rest(4);

        // About, seen by others.
        HEARD.clear();
        look(-10, high() + 1, 40);
        camera(CameraType.THIRD_PERSON_BACK);
        rest(6);
        film("plume-7-still", 3, 7);
        int go = MC.options.keyUp.getKey().getValue(), run = MC.options.keySprint.getKey().getValue();
        double z = game(() -> MC.player.getZ());
        down(run);
        down(go);
        rest(12);
        film("plume-8-going", 4, 4);
        up(go);
        up(run);
        double went = game(() -> MC.player.getZ()) - z;
        check("they go where they look", went > 8, went);
        check("the air is heard going by", HEARD.contains("grimoire.aloft"), HEARD);
        camera(CameraType.THIRD_PERSON_FRONT);
        look(-10, high() + 1, -40);
        rest(16);
        film("plume-9-front", 3, 7);
        camera(CameraType.FIRST_PERSON);
        rest(4);
        down(go);
        rest(14);
        shot("plume-10-own-eyes");
        up(go);
        rest(20);

        // Down as in creative too: crouching, until the feet touch.
        HEARD.clear();
        down(sneak());
        var f = landing(200, null);
        up(sneak());
        check("crouching comes down, and the ground ends the flight", !flying() && f[1] == 0, f[1]);
        check("landing is heard", until(20, () -> HEARD.stream().anyMatch(s -> s.startsWith("grimoire.alight_wide."))), HEARD);

        // The book closes far up.
        camera(CameraType.THIRD_PERSON_BACK);
        look(0.5, Land.height(0, 0) - 1, 0.5);
        rest(20);
        tap(jump());
        tap(jump());
        film("plume-10-leap", 5, 2);
        camera(CameraType.FIRST_PERSON);
        down(jump());
        rest(40);
        up(jump());
        rest(2);
        check("up again", flying() && high() > y + 8, high() - y);
        look(0.5, Land.height(0, 0) + 1, 0.5);
        camera(CameraType.THIRD_PERSON_BACK);
        tap(code("key.runo.book"));
        check("the book closes", until(20, () -> !data().open), "open");
        check("and the flight ends", until(20, () -> !flying()), "flying");
        check("on a soft way down", (server(() -> data().wings.shown()) & Wings.SOFT) != 0, "no");
        f = landing(400, "plume-11-down");
        check("slowly", f[0] < 0.3, f[0]);
        check("and whole", f[1] == 0, f[1]);
        shot("plume-12-landed");
        camera(CameraType.FIRST_PERSON);
        rest(10);
        check("the next fall is their own", server(() -> data().wings.shown()) == 0, server(() -> data().wings.shown()));
        tap(jump());
        tap(jump());
        rest(2);
        check("with the book closed nobody flies", !flying(), "flying");
        tap(code("key.runo.book"));
        until(20, () -> data().open);
        rest(16);

        // The energy ends far up, and it is said before.
        energy(Config.FLIGHT.get() * 17);
        rest(12);
        leap(36);
        check("up with what is left", flying(), "no");
        check("it is said before it ends", until(160, () -> said("plume_low")), "silence");
        rest(4);
        shot("plume-13-low");
        check("and then it ends", until(500, () -> !flying()), energy());
        rest(6);
        shot("plume-14-out");
        check("which is said too", said("plume_out"), "silence");
        f = landing(400, null);
        check("slowly without energy", f[0] < 0.3, f[0]);
        check("and whole without energy", f[1] == 0, f[1]);
        check("nothing is owed", energy() >= 0 && energy() < Config.FLIGHT.get(), energy());
        rest(10);
        tap(jump());
        tap(jump());
        rest(2);
        check("without energy nobody flies", !flying(), "flying");
        shot("plume-15-dark");

        // Who only wants to let go is let go, and vanilla does not hurt who may fly.
        energy(400_000);
        rest(20);
        until(40, () -> game(() -> MC.player.onGround()));
        leap(14);
        check("up once more", flying(), "no");
        tap(jump());
        tap(jump());
        check("twice again lets go", until(6, () -> !flying()), "flying");
        rest(4);
        check("and it does not take them back", !flying(), "flying");
        landing(200, null);

        // In another world the game forgets what it had told the client.
        server(() -> me().teleportTo(me().server.getLevel(net.minecraft.world.level.Level.END), 100.5, 50, 0.5, 0, 0));
        until(600, () -> game(() -> MC.screen == null && MC.level != null && MC.level.dimension() == net.minecraft.world.level.Level.END));
        rest(40);
        check("the plume lifts in other worlds", game(() -> MC.player.getAbilities().mayfly), "no");
        leap(20);
        check("and they fly there", flying(), "no");
        server(() -> me().teleportTo(MC.getSingleplayerServer().overworld(), -10, Land.height(-10, -14) + 12, -14, 0, 0));
        until(600, () -> game(() -> MC.screen == null && MC.level != null && MC.level.dimension() == net.minecraft.world.level.Level.OVERWORLD));
        rest(30);
        check("whoever comes back flying goes on flying", flying(), "no");
        tap(code("key.runo.book"));
        f = landing(400, null);
        check("or comes down whole", f[0] < 0.3 && f[1] == 0, f[0] + " " + f[1]);
        game(() -> {
            MC.getSoundManager().removeListener(EAR);
            MC.options.getSoundSourceOptionInstance(SoundSource.PLAYERS).set(volume);
        });
    }

    /** What is seen of it: the leap, what goes round them, and that none of it is in the way of whoever draws. */
    static void soar() {
        fresh(BAR);
        server(() -> {
            me().getAbilities().mayfly = me().getAbilities().flying = false;
            me().onUpdateAbilities();
            data().tools.setStackInSlot(2, new ItemStack(ModRegistry.PLUME.get()));
            data().changed();
        });
        until(60, () -> game(() -> MC.player.onGround() && MC.player.getAbilities().mayfly));
        stand(-10, -14, 0.5, Land.height(0, 0) + 3, 0.5);
        camera(CameraType.THIRD_PERSON_BACK);
        rest(30);
        film("soar-0-stands", 2, 12);
        camera(CameraType.THIRD_PERSON_FRONT);
        rest(6);
        shot("soar-0-front");

        // One leap, with the finger off the key: it is the plume that goes up.
        System.out.println("[soar] begins " + System.currentTimeMillis());
        camera(CameraType.THIRD_PERSON_BACK);
        rest(4);
        double y = high();
        rest(30);
        // Once with no picture taken, for they hold the game up: this one is for who films the screen.
        for (var c : new CameraType[]{CameraType.THIRD_PERSON_BACK, CameraType.THIRD_PERSON_FRONT, CameraType.FIRST_PERSON}) {
            camera(c);
            rest(16);
            System.out.println("[soar] " + c + " " + System.currentTimeMillis());
            tap(jump());
            tap(jump());
            rest(30);
            down(sneak());
            until(100, () -> game(() -> MC.player.onGround() && !MC.player.getAbilities().flying));
            up(sneak());
        }
        camera(CameraType.THIRD_PERSON_BACK);
        rest(30);
        tap(jump());
        tap(jump());
        check("the leap begins", until(6, WingScene::flying), "no");
        check("on a step of light", until(3, () -> !((List<?>) kept("Updraft", "STEPS")).isEmpty()), "none");
        film("soar-1-leap", 9, 2);
        rest(10);
        double up = high() - y;
        check("it carries them up by itself", up > 1.1 && up < 3.2, up);
        System.out.println("[soar] up " + up);
        rest(20);
        check("and there they stay", Math.abs(high() - y - up) < 0.1, high() - y);
        film("soar-2-hangs", 4, 9);
        camera(CameraType.THIRD_PERSON_FRONT);
        rest(6);
        film("soar-3-front", 3, 9);

        // The figure of the inventory only stands there.
        game(() -> MC.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(MC.player)));
        rest(6);
        shot("soar-4-figure");
        game(() -> MC.setScreen(null));

        // Down, and up again seen from the front.
        down(sneak());
        until(100, () -> game(() -> MC.player.onGround() && !MC.player.getAbilities().flying));
        film("soar-5-lands", 4, 2);
        up(sneak());
        rest(20);
        tap(jump());
        tap(jump());
        film("soar-6-leap-front", 8, 2);
        down(jump());
        rest(24);
        up(jump());

        // Fast.
        camera(CameraType.THIRD_PERSON_BACK);
        look(-10, high() - 1, 60);
        int go = MC.options.keyUp.getKey().getValue(), run = MC.options.keySprint.getKey().getValue();
        down(run);
        down(go);
        rest(14);
        film("soar-7-fast", 4, 4);
        check("the wings leave a line behind them", game(() -> !((List<?>) LessonScene.field(((java.util.Map<?, ?>) LessonScene.field(Class.forName("runo.client.Plumes"), "FLYERS")).values().iterator().next(), "left")).isEmpty()), "none");
        camera(CameraType.FIRST_PERSON);
        rest(6);
        film("soar-8-own-fast", 3, 3);
        up(go);
        up(run);
        rest(30);
        check("which ends when they stop", game(() -> ((List<?>) LessonScene.field(((java.util.Map<?, ?>) LessonScene.field(Class.forName("runo.client.Plumes"), "FLYERS")).values().iterator().next(), "left")).isEmpty()), "still there");

        // From their own eyes.
        server(() -> me().teleportTo(level(), -10, Land.height(-10, -14) + 1, -14, 0, 0));
        down(sneak());
        until(100, () -> game(() -> MC.player.onGround() && !MC.player.getAbilities().flying));
        up(sneak());
        look(0.5, Land.height(0, 0) + 1, 0.5);
        rest(20);
        shot("soar-9-own-stands");
        rest(12);
        tap(jump());
        tap(jump());
        film("soar-9-own-leap", 8, 2);
        check("they are up with their own eyes too", flying(), "no");
        down(jump());
        rest(20);
        up(jump());
        rest(14);
        look(-8, Land.height(-8, -11), -11);
        rest(8);
        shot("soar-10-own-below");
        page(Page.PLAIN);
        look(-3.5, Land.height(-4, -6) + 1, -5.5);
        button(USE, true);
        rest(3);
        look(3.5, Land.height(3, 0) + 1, 0.5, 14);
        shot("soar-11-draws");
        button(USE, false);
        rest(4);
        check("drawing goes on as ever", drawn() > 10, drawn());
        tap(code("key.runo.undo"));
        rest(4);

        // Whoever wants none of it keeps the wings, and flies all the same.
        int was = game(() -> Config.EFFECTS.get());
        game(() -> Config.EFFECTS.set(0));
        down(sneak());
        until(100, () -> game(() -> MC.player.onGround() && !MC.player.getAbilities().flying));
        up(sneak());
        rest(30);
        camera(CameraType.THIRD_PERSON_BACK);
        tap(jump());
        tap(jump());
        check("without effects they still fly", until(6, WingScene::flying), "no");
        rest(4);
        check("and there is no step", ((List<?>) kept("Updraft", "STEPS")).isEmpty(), "one");
        shot("soar-12-plain");
        game(() -> Config.EFFECTS.set(was));
        camera(CameraType.FIRST_PERSON);
        down(sneak());
        until(100, () -> game(() -> MC.player.onGround() && !MC.player.getAbilities().flying));
        up(sneak());
    }

    private static boolean said(String what) {
        return game(() -> {
            var all = (List<?>) LessonScene.field(runo.client.ClientBook.class, "said");
            return all.stream().map(x -> (net.minecraft.network.chat.Component) LessonScene.field(x, "text")).anyMatch(t -> t.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents c && c.getKey().equals("runo.say." + what));
        });
    }
}
