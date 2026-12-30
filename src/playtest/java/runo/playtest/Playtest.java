package runo.playtest;

import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;
import runo.book.BookData;
import runo.book.BookItem;
import runo.book.BookStore;
import runo.book.Page;
import runo.book.Works;
import runo.registry.ModRegistry;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;

import static runo.playtest.Hands.*;

/** Plays the mod from the title screen on, one scene after the other, and says what did not go as it should. */
@Mod.EventBusSubscriber(modid = "runo_playtest", value = Dist.CLIENT)
public final class Playtest {
    private static final String WHAT = System.getProperty("runo.playtest", "");
    private static final List<String> REPORT = new ArrayList<>();
    private static boolean started;
    private static int bad;
    private static String scene = "";

    private Playtest() {}

    @SubscribeEvent
    public static void tick(TickEvent.ClientTickEvent e) {
        if (WHAT.isEmpty() || started || !(MC.screen instanceof TitleScreen) || MC.getOverlay() != null) return;
        started = true;
        var t = new Thread(Playtest::run, "playtest");
        t.setDaemon(true);
        t.start();
    }

    @SubscribeEvent
    public static void drew(net.minecraftforge.client.event.RenderPlayerEvent.Post e) {
        if (!WHAT.isEmpty()) SeenScene.drew(e);
    }

    /** Who closed a screen, when a scene did not expect it. */
    @SubscribeEvent
    public static void closed(net.minecraftforge.client.event.ScreenEvent.Closing e) {
        if (!WHAT.isEmpty() && System.getProperty("runo.playtest.trace") != null) new Throwable("closed " + e.getScreen()).printStackTrace();
    }

    @SubscribeEvent
    public static void closed(net.minecraftforge.event.entity.player.PlayerContainerEvent.Close e) {
        if (!WHAT.isEmpty() && System.getProperty("runo.playtest.trace") != null) new Throwable("server closed " + e.getContainer()).printStackTrace();
    }

    static void check(String what, boolean ok, Object found) {
        if (!ok) bad++;
        var line = (ok ? "ok   " : "BAD  ") + scene + ": " + what + (ok ? "" : " (" + found + ")");
        REPORT.add(line);
        System.out.println("[playtest] " + line);
    }

    static boolean until(int ticks, BooleanSupplier c) {
        for (int i = 0; i < ticks; i++) {
            if (c.getAsBoolean()) return true;
            rest(1);
        }
        return c.getAsBoolean();
    }

    private static void run() {
        try {
            Files.createDirectories(OUT);
            if (Together.JOIN.isEmpty()) world();
            else Together.join();
            var all = scenes();
            var want = WHAT.equals("all") ? new ArrayList<>(all.keySet()) : Arrays.asList(WHAT.split(","));
            for (var n : want) {
                scene = n;
                if (!all.containsKey(n)) {
                    check("exists", false, all.keySet());
                    continue;
                }
                long t = System.currentTimeMillis();
                try {
                    all.get(n).run();
                } catch (Throwable x) {
                    x.printStackTrace();
                    check("ran to the end", false, x);
                    shot(n + "-error");
                }
                System.out.println("[playtest] " + n + " took " + (System.currentTimeMillis() - t) / 1000 + " s");
            }
        } catch (Throwable x) {
            x.printStackTrace();
            check("ran", false, x);
        }
        REPORT.add(bad == 0 ? "ALL GOOD" : bad + " BAD");
        try {
            Files.write(OUT.resolve("report.txt"), REPORT);
        } catch (Exception x) {
            x.printStackTrace();
        }
        System.out.println("[playtest] " + REPORT.get(REPORT.size() - 1));
        MC.execute(MC::stop);
    }

    private static void world() throws java.io.IOException {
        boolean wild = WHAT.equals("wild"), real = wild || WHAT.equals("tide_ocean");
        var luck = net.minecraftforge.fml.loading.FMLPaths.GAMEDIR.get().resolve("defaultconfigs/runo-server.toml");
        if (wild) {
            Files.createDirectories(luck.getParent());
            Files.writeString(luck, "[story]\nnestChance = " + NestScene.GOLDEN + "\n");
        }
        game(() -> {
            MC.setWindowActive(true);
            var rules = new GameRules();
            for (var r : List.of(GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_DAYLIGHT, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_RANDOMTICKING)) if (rules.getRule(r) instanceof GameRules.BooleanValue b) b.set(false, null);
            MC.createWorldOpenFlows().createFreshLevel("playtest " + System.currentTimeMillis(), new LevelSettings("playtest", GameType.SURVIVAL, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT), new WorldOptions(7, false, false),
                    a -> a.registryOrThrow(net.minecraft.core.registries.Registries.WORLD_PRESET).getHolderOrThrow(real ? WorldPresets.NORMAL : WorldPresets.FLAT).value().createWorldDimensions());
        });
        if (!until(real ? 2400 : 1200, () -> MC.level != null && MC.player != null && MC.screen == null)) throw new IllegalStateException("no world: " + MC.screen);
        server(() -> {
            level().setDayTime(4000);
            if (!real) Land.build(level());
            me().addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.SATURATION, 1_000_000, 0, false, false));
        });
        if (wild) Files.delete(luck);
        rest(40);
        // A big modpack stutters for a while after opening a world: play once it runs smoothly.
        for (int smooth = 0, i = 0; smooth < 30 && i < 900; i++) {
            long t = System.nanoTime();
            rest(1);
            smooth = System.nanoTime() - t < 90_000_000L ? smooth + 1 : 0;
        }
    }

    static ServerLevel level() {
        return me().serverLevel();
    }

    static BookData data() {
        return BookStore.of(me());
    }

    /** What is in the screen that is open. Asked of the game's own class: by the name of one of ours, the method is not found where the names of the game are the real ones. */
    static net.minecraft.world.inventory.AbstractContainerMenu menu() {
        return ((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) MC.screen).getMenu();
    }

    /** Stands on the ground there and looks at a point. */
    static void stand(double x, double z, double lx, double ly, double lz) {
        server(() -> me().teleportTo(level(), x, Land.height((int) Math.floor(x), (int) Math.floor(z)) + 1, z, 0, 0));
        rest(6);
        look(lx, ly, lz);
        rest(2);
    }

    /** The same from up in the air, as one looks at land that is being shaped: nothing of it hides what is behind. */
    static void hover(double x, double y, double z, double lx, double ly, double lz) {
        server(() -> {
            me().getAbilities().mayfly = true;
            me().teleportTo(level(), x, y + 1, z, 0, 0);
        });
        rest(3);
        server(() -> { // only once it is off the ground, or the game takes it for a landing
            me().getAbilities().flying = true;
            me().onUpdateAbilities();
            me().teleportTo(level(), x, y, z, 0, 0);
        });
        rest(6);
        look(lx, ly, lz);
        rest(2);
    }

    static void give(ItemStack... all) {
        server(() -> {
            me().getInventory().clearContent();
            for (var s : all) me().getInventory().add(s);
        });
        rest(3);
    }

    static ItemStack book(int cover) {
        var s = new ItemStack((cover == 0 ? ModRegistry.GRIMOIRE : cover == 1 ? ModRegistry.GRIMOIRE_DIAMOND : ModRegistry.GRIMOIRE_NETHERITE).get());
        BookItem.setEnergy(s, BookItem.capacity(s));
        return s;
    }

    static final Page[] BAR = {Page.PLUMB, Page.STAKE, Page.PLAIN, Page.WIND, Page.SLOPE, Page.SPROUT, Page.WELL, Page.MOSS, Page.PLATE};

    /** A new hand: fresh land, a full diamond book with everything in it, tools, some dirt. */
    static void fresh(Page... bar) {
        game(() -> { // a scene that ended badly may have left something open, and the next would only click on it
            if (MC.screen != null) MC.setScreen(null);
            try { // and a brush that was made wider would be as wide in the next, and the book would open where it was closed
                var sizes = Class.forName("runo.client.Gesture").getDeclaredField("SIZE");
                sizes.setAccessible(true);
                ((Map<?, ?>) sizes.get(null)).clear();
                var hollow = Class.forName("runo.client.Gesture").getDeclaredField("HOLLOW");
                hollow.setAccessible(true);
                ((java.util.Set<?>) hollow.get(null)).clear();
                var leaf = Class.forName("runo.client.BookScreen").getDeclaredField("last");
                leaf.setAccessible(true);
                leaf.set(null, null);
                var along = Class.forName("runo.client.Kin").getDeclaredField("along");
                along.setAccessible(true);
                along.set(null, true);
                var way = Class.forName("runo.client.Lines").getDeclaredField("style");
                way.setAccessible(true);
                way.setInt(null, 0);
                var fades = Class.forName("runo.client.Lines").getDeclaredField("fades");
                fades.setAccessible(true);
                fades.setBoolean(null, false);
                var where = Class.forName("runo.client.Masks").getDeclaredField("where");
                where.setAccessible(true);
                where.setInt(null, 0);
                var drop = Class.forName("runo.client.Lines").getDeclaredMethod("drop"); // nor a line that was only half marked
                drop.setAccessible(true);
                drop.invoke(null);
            } catch (ReflectiveOperationException e) {
                throw new IllegalStateException(e);
            }
        });
        server(() -> {
            Works.of(level().getServer()).stopAll(level().getServer(), me().getUUID());
            Land.build(level());
            me().teleportTo(level(), -10, Land.height(-10, -14) + 1, -14, 0, 0);
            me().setHealth(20);
            var d = data();
            for (int i = 0; i < BookData.DRAFTS; i++) if (d.drafts[i] != null) runo.book.Grimoire.act(me(), runo.net.ToServer.Action.FORGET, i);
            d.undo.clear();
            d.selection = null;
            d.flip = null;
            d.palette.clear();
            d.plants.clear();
            d.pairs = runo.core.Pairs.NONE;
            runo.net.Net.to(me(), new runo.net.ToClient.Paired(d.pairs));
            d.molds.clear(); // what the scene before made of them is not what this one begins with
            d.molds.addAll(runo.core.Mold.ready());
            d.mold = -1;
            runo.net.Net.to(me(), new runo.net.ToClient.Molds(List.copyOf(d.molds), d.mold));
            d.link = null;
        });
        var bag = new ItemStack[17];
        bag[0] = book(1);
        for (int i = 1; i < bag.length; i++) bag[i] = new ItemStack(i % 4 == 0 ? Items.COBBLESTONE : Items.DIRT, 64);
        give(bag);
        server(() -> {
            var d = data();
            for (int i = 0; i < BookData.PAGES; i++) d.pages.setStackInSlot(i, i < bar.length ? new ItemStack(ModRegistry.PAGES.get(bar[i]).get()) : ItemStack.EMPTY);
            d.tools.setStackInSlot(0, new ItemStack(Items.DIAMOND_PICKAXE));
            d.tools.setStackInSlot(1, new ItemStack(Items.DIAMOND_SHOVEL));
            d.tools.setStackInSlot(2, new ItemStack(Items.DIAMOND_AXE));
            for (int i = 3; i < d.tools.getSlots(); i++) d.tools.setStackInSlot(i, ItemStack.EMPTY);
            d.changed();
            me().getInventory().selected = 4;
            me().connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(4));
        });
        rest(4);
        if (!data().open) tap(code("key.runo.book"));
        until(40, () -> data().open && runo.client.ClientBook.open());
        server(() -> { // what a scene without the book at hand could not erase
            for (int i = 0; i < BookData.DRAFTS; i++) if (data().drafts[i] != null) runo.book.Grimoire.act(me(), runo.net.ToServer.Action.FORGET, i);
            data().undo.clear();
        });
        rest(16);
    }

    /** So many blocks a second with that book, broken with iron or placed; -1 for what it is by itself. */
    static void speed(int cover, int blocks) {
        for (var v : List.of(runo.Config.CUTTING[cover], runo.Config.PLACING[cover])) v.set(blocks < 0 ? v.getDefault() : blocks);
    }

    /** Whatever key this player sneaks with. */
    static int sneak() {
        return MC.options.keyShift.getKey().getValue();
    }

    static void page(Page p) {
        for (int i = 0; i < BookData.PAGES; i++) if (Page.of(data().pages.getStackInSlot(i)) == p) {
            if (data().page / BookData.BAR != i / BookData.BAR) {
                tap(code("key.runo.bar"));
                rest(3);
            }
            tap(GLFW.GLFW_KEY_1 + i % BookData.BAR);
        }
        rest(3);
    }

    /** The ground under the crosshair, by the game's own reckoning. Grass in front does not count, as for the book. */
    static BlockPos aim() {
        var from = MC.player.getEyePosition();
        return MC.level.clip(new net.minecraft.world.level.ClipContext(from, from.add(MC.player.getViewVector(1).scale(64)), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, MC.player)).getBlockPos();
    }

    static int drawn() {
        return server(() -> {
            int n = 0;
            for (var d : data().drafts) if (d != null) n += d.map.size();
            return n;
        });
    }

    /** Until nothing is left to be done, not even what waits. */
    static boolean finish(int ticks) {
        return until(ticks, () -> server(() -> Works.of(level().getServer()).byBook(me().getUUID()) == null));
    }

    /** Until the book is at nothing: all is done, or only waits for something. */
    static boolean quiet(int ticks) {
        return until(ticks, () -> server(() -> !Works.busy(me())));
    }

    static List<runo.core.Job> queue() {
        return server(() -> Works.of(level().getServer()).queue(me().getUUID()));
    }

    private static Map<String, Runnable> scenes() {
        var m = new LinkedHashMap<String, Runnable>();
        m.put("wake", Playtest::wake);
        m.put("screen", Playtest::screen);
        m.put("plumb", Playtest::plumb);
        m.put("stake", Playtest::stake);
        m.put("plain", Playtest::plain);
        m.put("wind", Playtest::wind);
        m.put("slope", Playtest::slope);
        m.put("sprout", Playtest::sprout);
        m.put("stuck", Playtest::stuck);
        m.put("well", Playtest::well);
        m.put("cut", CutScene::land);
        m.put("cut_sea", CutScene::water);
        m.put("cut_big", CutScene::big);
        m.put("moss", Playtest::moss);
        m.put("names", Playtest::names);
        m.put("sculpt", ShapeScene::sculpt);
        m.put("chip", ShapeScene::chip);
        m.put("choose", ShapeScene::choose);
        m.put("blocks", BlocksScene::run);
        m.put("blocks_words", BlocksScene::words);
        m.put("family", FamilyScene::run);
        m.put("family_mods", FamilyScene::mods);
        m.put("family_words", FamilyScene::words);
        m.put("leave", LeaveScene::run);
        m.put("leave_words", LeaveScene::words);
        m.put("pace", PaceScene::run);
        m.put("haste", HasteScene::run);
        m.put("queue", QueueScene::run);
        m.put("queue_words", QueueScene::words);
        m.put("glass", ShapeScene::glass);
        m.put("strip", ShapeScene::strip);
        m.put("gale", ShapeScene::gale);
        m.put("grab", ShapeScene::grab);
        m.put("far", FarScene::run);
        m.put("far_book", FarScene::inBook);
        m.put("fan", WaysScene::fan);
        m.put("compass", CompassScene::run);
        m.put("trail", TrailScene::run);
        m.put("span", TrailScene::spans);
        m.put("lines", LinesScene::run);
        m.put("lines_walls", LinesScene::others);
        m.put("lines_lake", LinesScene::lake);
        m.put("gradient", GradientScene::run);
        m.put("mask", MaskScene::run);
        m.put("mask_button", MaskScene::beside);
        m.put("mask_words", MaskScene::words);
        m.put("loft", LoftScene::run);
        m.put("mold", MoldScene::run);
        m.put("chord", ChordScene::run);
        m.put("shelf", ShelfScene::run);
        m.put("shelf_words", ShelfScene::words);
        m.put("slips", SlipScene::run);
        m.put("slips_words", SlipScene::words);
        m.put("molds", PathScene::molds);
        m.put("paths", PathScene::ground);
        m.put("paths_over", PathScene::over);
        m.put("lake", PathScene::lake);
        m.put("street", PathScene::street);
        m.put("seed", SeedScene::run);
        m.put("reap", SeedScene::reap);
        m.put("rain", RainScene::run);
        m.put("tide", TideScene::run);
        m.put("tide_sea", TideScene::sea);
        m.put("tide_words", TideScene::words);
        m.put("mirror", MirrorScene::run);
        m.put("bands", BandScene::run);
        m.put("terrace", TerraceScene::run);
        m.put("heaps", HeapScene::run);
        m.put("hollow", HollowScene::run);
        m.put("hollow_more", HollowScene::others);
        m.put("hollow_words", HollowScene::words);
        m.put("row", RowScene::run);
        m.put("grove", GroveScene::run);
        m.put("steps", StepScene::run);
        m.put("river", Playtest::river);
        m.put("mountain", Playtest::mountain);
        m.put("plate", Playtest::plate);
        m.put("move", Playtest::move);
        m.put("finale", FinaleScene::run);
        m.put("link", Playtest::link);
        if (net.minecraftforge.fml.ModList.get().isLoaded("jei")) m.put("jei", () -> JeiScene.run());
        if (!Together.JOIN.isEmpty()) return new LinkedHashMap<>(Map.of("reader", Together::reader, "watcher", () -> {
            try {
                Together.watcher();
            } catch (Exception x) {
                throw new IllegalStateException(x);
            }
        }));
        if (net.minecraftforge.fml.ModList.get().isLoaded("ae2")) m.put("applied", () -> AppliedScene.run());
        m.put("monolith", Playtest::monolith);
        m.put("offhand", Playtest::offhand);
        m.put("others", Playtest::others);
        m.put("book", HandsScene::book);
        m.put("hands", HandsScene::run);
        m.put("both", HandsScene::both);
        m.put("empty", BareScene::run);
        m.put("wield", WieldScene::run);
        m.put("aloft", WieldScene::aloft);
        m.put("creative", CreativeScene::run);
        m.put("creative_words", CreativeScene::words);
        m.put("seen", SeenScene::run);
        m.put("model", ModelScene::run);
        m.put("bars", SeenScene::bars);
        m.put("face", ModelScene::face);
        m.put("doll", SeenScene::doll);
        m.put("way", SeenScene::way);
        m.put("tilt", Playtest::tilt);
        m.put("guide", GuideScene::run);
        m.put("tongues", GuideScene::tongues);
        m.put("lessons_a", LessonScene::lessonsA);
        m.put("lessons_b", LessonScene::lessonsB);
        m.put("arts_a", LessonScene::artsA);
        m.put("arts_b", LessonScene::artsB);
        m.put("crafts", LessonScene::crafts);
        m.put("lean", LessonScene::grimoire);
        m.put("words", LessonScene::words);
        m.put("help", HelpScene::run);
        m.put("keys", KeysScene::run);
        m.put("keys_words", KeysScene::words);
        m.put("fields_a", LessonScene::fieldsA);
        m.put("fields_b", LessonScene::fieldsB);
        m.put("sounds", SoundScene::run);
        m.put("music", SoundScene::music);
        m.put("volume", SoundScene::volume);
        m.put("volume_words", SoundScene::volumeWords);
        m.put("concert", SoundScene::concert);
        m.put("nest", NestScene::run);
        m.put("plume", WingScene::run);
        m.put("soar", WingScene::soar);
        m.put("leak", LeakScene::run);
        if (WHAT.equals("wild")) m.put("wild", NestScene::wild); // alone: it asks for a world with hills and caves of its own
        if (WHAT.equals("tide_ocean")) m.put("tide_ocean", TideScene::ocean); // alone too: it asks for a sea that nobody made
        if (WHAT.contains("studio")) m.put("studio", StudioScene::run); // pictures for the README, not a test
        if (WHAT.contains("show")) m.put("show", ShowScene::run); // for whoever films the screen: every page at work
        return m;
    }

    // ---- scenes

    /** The very first minutes: a blank book in the hand, a blow in the air. */
    private static void wake() {
        give(book(0));
        server(() -> me().getInventory().selected = 0);
        stand(0, -20, 0, Land.GROUND + 40, 30);
        shot("wake-0-hand");
        game(() -> MC.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        rest(2);
        shot("wake-1-hand-front");
        game(() -> MC.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        look(0, Land.GROUND + 14, 30);
        look(0, Land.GROUND + 60, 60);
        click(HIT);
        check("a blow in the air lets the book go", until(20, () -> data().floating && data().open), data().floating + " " + data().open);
        film("wake-2-float", 6, 4);
        look(0, Land.height(0, 0) + 1, 0);
        rest(10);
        shot("wake-3-empty-bar");
        tap(code("key.runo.book"));
        check("the key closes it", until(20, () -> !data().open), "open");
        rest(14);
        shot("wake-4-closed");
        down(sneak());
        rest(2);
        tap(code("key.runo.book"));
        up(sneak());
        check("sneaking and the key puts it away", until(20, () -> !data().floating), "floating");
        rest(16);
        shot("wake-5-away");
    }

    private static void screen() {
        fresh();
        var items = new ArrayList<ItemStack>(List.of(book(1)));
        for (var p : Page.values()) items.add(new ItemStack(ModRegistry.PAGES.get(p).get()));
        items.add(new ItemStack(Items.NETHERITE_PICKAXE));
        server(() -> {
            for (int i = 0; i < 3; i++) data().tools.setStackInSlot(i, ItemStack.EMPTY);
        });
        give(items.toArray(ItemStack[]::new));
        pages();
        check("the key opens the pages", until(30, () -> MC.screen instanceof runo.client.BookScreen), MC.screen);
        rest(4);
        press(-10, 20);
        rest(10);
        shot("screen-0-empty");
        slot(runo.book.BookMenu.OWN + 27, false);
        rest(6);
        check("the book may be picked up with the pointer", MC.screen instanceof runo.client.BookScreen, MC.screen);
        slot(runo.book.BookMenu.OWN + 27, false);
        // Shift-click everything that fits.
        for (int i = runo.book.BookMenu.OWN; i < runo.book.BookMenu.OWN + 36; i++) {
            int n = i;
            if (!game(() -> menu().slots.get(n).getItem().isEmpty())) slot(i, true);
        }
        rest(4);
        int in = server(() -> {
            int n = 0;
            for (int i = 0; i < BookData.PAGES; i++) if (!data().pages.getStackInSlot(i).isEmpty()) n++;
            return n;
        });
        check("shift-click puts every page in the book", in == Page.values().length, in);
        check("the pickaxe goes to the tools", server(() -> data().tools.getStackInSlot(0).is(Items.NETHERITE_PICKAXE)), "no");
        shot("screen-1-pages");
        press(160 + 8, 28 + 24);
        check("the padlock keeps a tool", until(10, () -> data().lock == 0), data().lock);
        point(5, 5);
        shot("screen-2-locked");
        press(160 + 8, 28 + 24);
        press(-10, 44);
        rest(3);
        shot("screen-3-turning");
        rest(8);
        shot("screen-4-drafts");
        press(-10, 68);
        rest(12);
        shot("screen-5-plans");
        press(-10, 116);
        rest(12);
        shot("screen-6-diary");
        server(() -> {
            for (var n : runo.book.Grimoire.CHAPTERS) {
                var a = me().server.getAdvancements().getAdvancement(runo.Runo.id(n));
                for (var c : a.getCriteria().keySet()) me().getAdvancements().award(a, c);
            }
        });
        rest(6);
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
        pages();
        until(30, () -> MC.screen instanceof runo.client.BookScreen);
        rest(6);
        for (int i = 0; i < 9; i++) {
            press(144, 100); // the paper, so that it does not wait for the pen
            rest(2);
            shot("screen-7-diary-" + i);
            press(157 + 117 - 6, 226 - 14);
            rest(10);
        }
        press(-10, 20);
        rest(10);
        tap(code("key.runo.book"));
        check("the key closes the screen", until(10, () -> MC.screen == null), MC.screen);
    }

    private static void plumb() {
        fresh(BAR);
        stand(-8, -14, 2, Land.height(2, 4), 4);
        page(Page.PLUMB);
        rest(8);
        shot("plumb-0");
        click(USE);
        var from = WaysScene.kept("Gesture", "mark");
        check("a click marks where to measure from", from instanceof BlockPos m && m.getY() == (int) WaysScene.kept("Gesture", "zero"), from);
        look(12, Land.height(12, -2), -2);
        rest(6);
        shot("plumb-1-zero");
        look(24, Land.height(24, 4) + 1, 4);
        rest(6);
        shot("plumb-2-far");
        look(2, Land.height(2, 4), 4);
        rest(4);
        click(USE);
        check("and one more there takes it away", WaysScene.kept("Gesture", "mark") == null, WaysScene.kept("Gesture", "mark"));
    }

    private static void stake() {
        fresh(BAR);
        stand(-8, -14, -4, Land.height(-4, -6), -6);
        page(Page.STAKE);
        var from = aim().immutable();
        button(USE, true);
        rest(3); // a press is read on the next tick, and the head must not have moved by then
        look(6.5, Land.height(6, 4) + 1, 4.5, 12);
        var to = aim().immutable();
        shot("stake-0-drag");
        button(USE, false);
        check("dragging marks an area", until(20, () -> data().selection != null), "none");
        rest(6);
        shot("stake-1-set");
        var s = data().selection;
        check("the area is the one drawn", s != null && s.minX() == from.getX() && s.minZ() == from.getZ() && s.maxX() == to.getX() && s.maxZ() == to.getZ(), s + " aimed " + from + " " + to);
        // Raise the top by pulling its face.
        look(1, s.maxY() + 1, -1, 5);
        rest(2);
        shot("stake-2-face");
        // A side that is half in the ground, and one seen from far away.
        look(s.minX(), s.minY() + 0.5, (s.minZ() + s.maxZ()) / 2.0, 5);
        rest(2);
        shot("stake-2-side");
        stand(-34, -40, 1, s.maxY() + 1, -1);
        rest(2);
        shot("stake-2-far");
        stand(-8, -14, 1, s.maxY() + 1, -1);
        rest(2);
        button(HIT, true);
        rest(1);
        look(1, s.maxY() + 7, -1, 10);
        shot("stake-3-stretch");
        button(HIT, false);
        rest(6);
        var n = data().selection;
        check("hitting and dragging a face moves it", n != null && !n.equals(s), n);
        down(sneak());
        rest(2);
        click(HIT);
        up(sneak());
        check("sneaking and hitting removes it", until(10, () -> data().selection == null), data().selection);
        // The house, with one click on its wall; and with one more, only that block.
        stand(8, 6, 20.5, Land.height(20, 18) + 3.5, 15.5);
        rest(4);
        shot("stake-4-whole");
        click(USE);
        check("a click marks the whole house", until(20, () -> data().selection != null && data().selection.getXSpan() >= 6 && data().selection.getZSpan() >= 6 && data().selection.getXSpan() < 14 && data().selection.minY() >= Land.height(20, 18) - 1), data().selection);
        rest(8);
        shot("stake-5-house");
        rest(12);
        click(USE);
        check("and one more, only that block", until(20, () -> data().selection != null && data().selection.getXSpan() == 1 && data().selection.getYSpan() == 1), data().selection);
    }

    private static void plain() {
        fresh(BAR);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.PLAIN);
        rest(6);
        shot("plain-0-hover");
        down(sneak());
        rest(1);
        wheel(1);
        up(sneak());
        rest(3);
        shot("plain-1-bigger");
        button(USE, true);
        rest(3);
        look(8.5, Land.height(8, 3) + 1, 3.5, 12);
        button(USE, false);
        rest(10);
        int n = drawn();
        check("leveling draws", n > 40, n);
        check("one gesture is one step of undo", data().undo.size() == 1, data().undo.size());
        shot("plain-2-drawn");
        tap(code("key.runo.undo"));
        rest(4);
        check("undo takes the stroke back", drawn() == 0, drawn());
        var goal = aim();
        button(USE, true);
        rest(3);
        button(USE, false);
        rest(10);
        int cells = drawn();
        server(() -> me().getInventory().setItem(0, book(2))); // the fast book: this scene is about the work, not about waiting
        rest(4);
        long dirt = server(() -> me().getInventory().countItem(Items.DIRT) + (long) me().getInventory().countItem(Items.COBBLESTONE));
        shot("plain-3-again");
        tap(code("key.runo.execute"));
        rest(4);
        film("plain-4-work", 8, 4);
        check("the work ends", finish(600), "still working");
        rest(20);
        shot("plain-5-done");
        check("nothing is left of the draft", drawn() == 0, drawn() + " of " + cells);
        check("the ground is level", server(() -> {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                var at = goal.offset(x, 0, z);
                if (level().isEmptyBlock(at) || level().getBlockState(at.above()).canOcclude()) return false;
            }
            return true;
        }), "not at " + goal);
        long after = server(() -> me().getInventory().countItem(Items.DIRT) + (long) me().getInventory().countItem(Items.COBBLESTONE));
        check("the bag paid for it", after < dirt, dirt + " to " + after);
        tap(code("key.runo.undo"));
        check("the work can be undone", finish(600), "still undoing");
        rest(10);
        shot("plain-6-undone");
        check("the hill is back", server(() -> {
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) if (level().getBlockState(new BlockPos(x, Land.height(x, z), z)).isAir()) return false;
            return true;
        }), "no");
    }

    private static void wind() {
        fresh(BAR);
        server(() -> {
            for (int i = 0; i < 9; i++) for (int k = 1; k < 4; k++) level().setBlock(new BlockPos(-9 + i * 5 % 9, Land.height(-9 + i * 5 % 9, -8 + i % 5) + k, -8 + i % 5), Blocks.DIRT.defaultBlockState(), 3);
        });
        stand(-10, -14, -5.5, Land.height(-6, -7) + 2, -6.5);
        page(Page.WIND);
        rest(4);
        shot("wind-0-hover");
        button(USE, true);
        rest(24);
        look(6.5, Land.height(6, 2) + 1, 2.5, 10);
        rest(8);
        button(USE, false);
        rest(8);
        check("smoothing draws", drawn() > 5, drawn());
        shot("wind-1-drawn");
    }

    private static void slope() {
        fresh(BAR);
        stand(-10, -14, -6.5, Land.height(-7, -6) + 1, -5.5);
        page(Page.SLOPE);
        button(USE, true);
        look(10.5, Land.height(10, 6) + 1, 6.5, 14);
        rest(3);
        shot("slope-0-drag");
        button(USE, false);
        rest(10);
        check("the ramp is drawn", drawn() > 20, drawn());
        shot("slope-1-drawn");
    }

    /** A work that runs out of blocks, and one with nowhere to put what it digs up: what the panel and the message say of it. */
    private static void stuck() {
        fresh(BAR);
        server(() -> {
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, new ItemStack(i < 3 ? Items.DIRT : Items.AIR, 64));
        });
        stand(-10, -14, -7.5, Land.height(-8, -9) + 1, -8.5);
        page(Page.SPROUT);
        button(USE, true);
        rest(2);
        look(-7.5, Land.height(-8, -9) + 12, -8.5, 12);
        button(USE, false);
        rest(12);
        halted("blocks", runo.core.Job.Status.NO_MATERIAL);
        fresh(BAR);
        server(() -> {
            for (int i = 1; i < 36; i++) me().getInventory().setItem(i, new ItemStack(Items.OAK_PLANKS, 64));
        });
        stand(-10, -14, -7.5, Land.height(-8, -9) + 1, -8.5);
        page(Page.WELL);
        button(USE, true);
        rest(2);
        look(-7.5, Land.height(-8, -9) - 6, -8.5, 12);
        button(USE, false);
        rest(12);
        halted("room", runo.core.Job.Status.NO_ROOM);
        game(() -> runo.client.Words.choose("pt_br"));
    }

    private static void halted(String name, runo.core.Job.Status why) {
        var asked = server(() -> java.util.Set.copyOf(data().bill.need.keySet()));
        tap(code("key.runo.execute"));
        var last = new net.minecraft.world.item.Item[1];
        check("it stops: " + name, until(400, () -> server(() -> {
            var j = Works.of(level().getServer()).byBook(me().getUUID());
            if (j != null) last[0] = j.missing;
            return j != null && j.status == why;
        })), "it did not");
        rest(8); // for the panel to hear of it
        for (var tongue : List.of("pt_br", "en_us", "fr_fr")) {
            game(() -> runo.client.Words.choose(tongue));
            rest(1);
            shot("stuck-" + name + "-" + tongue);
        }
        if (why == runo.core.Job.Status.NO_MATERIAL) check("the message names what the bill asks for", asked.contains(last[0]), last[0] + " is not in " + asked);
    }

    private static void sprout() {
        fresh(BAR);
        stand(-10, -14, -7.5, Land.height(-8, -9) + 1, -8.5);
        page(Page.SPROUT);
        rest(3);
        shot("sprout-0-hover");
        button(USE, true);
        rest(2);
        look(-7.5, Land.height(-8, -9) + 6, -8.5, 12);
        shot("sprout-1-pull");
        wheel(2);
        rest(3);
        shot("sprout-2-wheel");
        button(USE, false);
        rest(10);
        check("pulling up draws", drawn() > 20, drawn());
        shot("sprout-3-drawn");
        // On the ground beside it, a click is enough for the same again.
        int one = drawn();
        look(-13.5, Land.height(-14, -10) + 1, -9.5, 8);
        rest(3);
        shot("sprout-4-again");
        click(USE);
        rest(10);
        check("a click does the last measure again", drawn() >= one * 3 / 2, one + " -> " + drawn());
        shot("sprout-5-twice");
    }

    private static void well() {
        fresh(BAR);
        stand(-10, -14, -7.5, Land.height(-8, -9) + 1, -8.5);
        page(Page.WELL);
        button(USE, true);
        rest(2);
        look(-7.5, Land.height(-8, -9) - 4, -8.5, 12);
        shot("well-0-push");
        button(USE, false);
        rest(10);
        check("pushing down draws", drawn() > 20, drawn());
        shot("well-1-drawn");
        // A wall of the house, pulled inwards from the outside.
        stand(20.5, 6, 18.5, Land.height(20, 18) + 1.5, 15);
        shot("well-2-house");
    }

    /** Blocks that look the same in small, some of them with very long names: the bill has to tell which is which. */
    private static void names() {
        fresh(BAR);
        server(() -> {
            data().palette.clear();
            for (var b : List.of(Blocks.COBBLED_DEEPSLATE, Blocks.TUFF, Blocks.ANDESITE, Blocks.POLISHED_BLACKSTONE_BRICKS, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS, Blocks.LIGHT_GRAY_GLAZED_TERRACOTTA)) data().palette.add(b.defaultBlockState());
            data().changed();
        });
        stand(-10, -14, 2.5, Land.height(2, 0) + 1, 0.5);
        page(Page.MOSS);
        button(USE, true);
        look(6.5, Land.height(6, 4) + 1, 4.5, 8);
        button(USE, false);
        rest(10);
        check("the bill asks for blocks", drawn() > 10, drawn());
        game(() -> MC.getToasts().clear()); // they cover the bill
        rest(2);
        shot("names-0-bill");
        int scale = game(() -> MC.options.guiScale().get());
        for (int s : new int[]{2, 4}) {
            game(() -> {
                MC.options.guiScale().set(s);
                MC.resizeDisplay();
            });
            rest(6);
            shot("names-1-scale-" + s);
        }
        game(() -> {
            MC.options.guiScale().set(scale);
            MC.resizeDisplay();
        });
        for (var code : new String[]{"pt_br", "de_de", "ja_jp"}) {
            game(() -> runo.client.Words.choose(code));
            pages();
            until(30, () -> MC.screen instanceof runo.client.BookScreen);
            rest(4);
            press(-10, 44);
            rest(12);
            point(4, 4);
            rest(2);
            shot("names-2-" + code);
            tap(GLFW.GLFW_KEY_ESCAPE);
            until(60, () -> MC.screen == null);
        }
        game(() -> runo.client.Words.choose("game"));
        pages();
        until(30, () -> MC.screen instanceof runo.client.BookScreen);
        press(-10, 20); // the next scene finds the book where it expects it
        rest(6);
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
    }

    private static void moss() {
        fresh(BAR);
        server(() -> {
            level().setBlock(new BlockPos(-4, Land.height(-4, -8) + 1, -8), Blocks.MOSS_BLOCK.defaultBlockState(), 3);
            level().setBlock(new BlockPos(-8, Land.height(-8, -5) + 1, -5), Blocks.MOSSY_COBBLESTONE.defaultBlockState(), 3);
            me().getInventory().add(new ItemStack(Items.MOSS_BLOCK, 64));
            me().getInventory().add(new ItemStack(Items.MOSSY_COBBLESTONE, 64));
        });
        stand(-10, -14, -3.5, Land.height(-4, -8) + 1.5, -7.5);
        page(Page.MOSS);
        click(HIT);
        rest(3);
        look(-7.5, Land.height(-8, -5) + 1.5, -4.5);
        click(HIT);
        rest(4);
        check("hitting picks blocks", data().palette.size() == 2, data().palette);
        look(2.5, Land.height(2, 0) + 1, 0.5);
        rest(4);
        shot("moss-0-hover");
        button(USE, true);
        look(6.5, Land.height(6, 4) + 1, 4.5, 8);
        button(USE, false);
        rest(8);
        check("painting draws", drawn() > 10, drawn());
        shot("moss-1-drawn");
        tap(code("key.runo.execute"));
        check("it gets painted", finish(400), "working");
        rest(16);
        shot("moss-2-done");
    }

    private static void river() {
        fresh(Page.RIVER, Page.MOUNTAIN);
        server(() -> {
            me().getInventory().setItem(0, book(2));
            for (int i = 1; i < 12; i++) me().getInventory().setItem(i, ItemStack.EMPTY); // room for what is dug
            me().getInventory().add(new ItemStack(Items.WATER_BUCKET));
        });
        rest(25);
        stand(-16, -20, -12.5, Land.height(-13, -10) + 1, -9.5);
        page(Page.RIVER);
        rest(3);
        shot("river-0-hover");
        button(USE, true);
        look(-4.5, Land.height(-5, -3) + 1, -2.5, 14);
        rest(4);
        shot("river-1-drag");
        button(USE, false);
        rest(10);
        check("the river is drawn", drawn() > 100, drawn());
        shot("river-2-drawn");
        tap(code("key.runo.execute"));
        rest(30);
        shot("river-3-work");
        check("the river ends", finish(900), "still working");
        check("nothing is left of the river", drawn() == 0, drawn());
        rest(10);
        shot("river-4-done");
        // One that bends where it is told, over open ground.
        hover(8, Land.height(8, 0) + 22, -26, 8, Land.height(8, -4), -6);
        rest(8);
        look(-6, Land.height(-6, -12) + 1, -12, 6);
        button(USE, true);
        rest(3);
        look(4, Land.height(4, 0) + 1, 0, 10);
        click(HIT);
        look(14, Land.height(14, -14) + 1, -14, 10);
        click(HIT);
        check("two bends", ((List<?>) WaysScene.kept("Gesture", "BENDS")).size() == 2, WaysScene.kept("Gesture", "BENDS"));
        look(22, Land.height(22, -2) + 1, -2, 10);
        rest(6);
        shot("river-5-bends");
        button(USE, false);
        rest(12);
        check("it goes through them", server(() -> {
            for (int[] at : new int[][]{{4, 0}, {14, -14}}) {
                boolean cut = false;
                for (int y = -2; y <= 2; y++) {
                    var s = data().drafts[0] == null ? null : data().drafts[0].map.get(new BlockPos(at[0], Land.height(at[0], at[1]) + y, at[1]).asLong());
                    cut |= s != null && (s.isAir() || s.is(Blocks.WATER));
                }
                if (!cut) return false;
            }
            return true;
        }), drawn());
        shot("river-6-drawn");
        check("and forgets them", ((List<?>) WaysScene.kept("Gesture", "BENDS")).isEmpty(), WaysScene.kept("Gesture", "BENDS"));
    }

    private static void mountain() {
        fresh(Page.RIVER, Page.MOUNTAIN);
        stand(-26, -30, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.MOUNTAIN);
        rest(4);
        shot("mountain-0-hover");
        button(USE, true);
        rest(2);
        look(0.5, Land.height(0, 0) + 16, 0.5, 14);
        rest(4);
        shot("mountain-1-pull");
        button(USE, false);
        rest(12);
        check("the mountain is drawn", drawn() > 300, drawn());
        shot("mountain-2-drawn");
    }

    private static void plate() {
        fresh(BAR);
        stand(8, 6, 20, Land.height(20, 18) + 3, 18);
        runo.net.Net.toServer(new runo.net.ToServer.Select(new net.minecraft.world.level.levelgen.structure.BoundingBox(16, Land.height(20, 18), 14, 24, Land.height(20, 18) + 8, 21)));
        page(Page.PLATE);
        rest(4);
        click(HIT);
        film("plate-0-copy", 5, 5);
        check("hitting copies the area", until(20, () -> data().plan != null && data().plan.blocks.size() > 60), data().plan);
        look(0.5, Land.height(0, 12) + 1, 12.5, 8);
        rest(6);
        shot("plate-1-aim");
        tap(code("key.runo.mode"));
        rest(4);
        shot("plate-2-turned");
        click(USE);
        rest(8);
        check("using draws the copy", drawn() > 60, drawn());
        shot("plate-3-drawn");
        // The plans leaf: save to a file, read it again.
        pages();
        until(30, () -> MC.screen instanceof runo.client.BookScreen);
        press(-10, 68);
        rest(12);
        press(60, 192);
        type("casa de teste");
        rest(2);
        shot("plate-4-plans");
        press(30, 208);
        rest(4);
        check("saving writes a file", Files.exists(MC.gameDirectory.toPath().resolve("schematics/casa de teste.nbt")), "no file");
        shot("plate-5-saved");
        server(() -> {
            data().plan = null;
            data().changed();
        });
        press(170, 34);
        check("clicking a file reads it", until(30, () -> data().plan != null && data().plan.blocks.size() > 60), data().plan);
        rest(4);
        press(-10, 44);
        rest(12);
        shot("plate-6-bill");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
    }

    private static void move() {
        fresh(BAR);
        stand(8, 4, 20, Land.height(20, 18) + 3, 18);
        runo.net.Net.toServer(new runo.net.ToServer.Select(new net.minecraft.world.level.levelgen.structure.BoundingBox(16, Land.height(20, 18) + 1, 14, 24, Land.height(20, 18) + 8, 21)));
        page(Page.PLATE);
        down(sneak());
        rest(2);
        click(HIT);
        up(sneak());
        check("sneaking and hitting takes the house", until(20, () -> data().plan != null && data().plan.move), data().plan);
        rest(20);
        look(-6.5, Land.height(-7, 14) + 1, 14.5, 8);
        rest(4);
        click(USE);
        rest(8);
        check("the move is drawn", server(() -> data().drafts[0] != null && !data().drafts[0].moves.isEmpty()), "no");
        shot("move-0-drawn");
        tap(code("key.runo.execute"));
        look(6, Land.height(6, 16) + 8, 16, 6);
        film("move-1-flying", 10, 7);
        check("the move ends", finish(900), "still moving");
        rest(20);
        shot("move-2-there");
    }

    /** The recipe viewer, opened on our things the way a player does: pointing at them and pressing its keys. */
    /** With a mod that leans the screens back, the bookmarks have to answer where they are seen. */
    private static void tilt() {
        fresh(BAR);
        look(0, Land.GROUND + 30, 30);
        pages();
        until(40, () -> MC.screen instanceof runo.client.BookScreen);
        rest(20);
        for (var want : new String[]{"GUIDE", "DIARY", "LANGUAGE", "PAGES"}) {
            String now = "";
            search:
            for (int x = MC.screen.width / 2 - 190; x < MC.screen.width / 2 - 90; x += 6) for (int y = 20; y < MC.screen.height * 2 / 3; y += 8) {
                point(x, y);
                click(HIT);
                now = game(() -> {
                    var f = runo.client.BookScreen.class.getDeclaredField("tab");
                    f.setAccessible(true);
                    return f.get(MC.screen).toString();
                });
                if (now.equals(want)) break search;
            }
            check("the bookmark " + want + " answers", now.equals(want), now);
            rest(12);
            shot("tilt-" + want.toLowerCase());
        }
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
    }

    private static void link() {
        fresh(Page.PLAIN);
        var c = new BlockPos(-6, Land.height(-6, -8) + 1, -8);
        server(() -> {
            level().setBlock(c, Blocks.CHEST.defaultBlockState(), 3);
            if (level().getBlockEntity(c) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity b) for (int i = 0; i < 27; i++) b.setItem(i, new ItemStack(Items.DIRT, 64));
        });
        // The book has to tell what to do with the Link: first that one is needed, then where it goes, then how it is used.
        leaf("link-0-need");
        int bag = 20, at = runo.book.BookMenu.OWN + bag - 9;
        server(() -> me().getInventory().setItem(bag, new ItemStack(ModRegistry.PAGES.get(Page.LINK).get())));
        for (var code : new String[]{"pt_br", "de_de", "fr_fr", "ru_ru", "ja_jp"}) {
            game(() -> runo.client.Words.choose(code));
            leaf("link-0-where-" + code);
        }
        game(() -> runo.client.Words.choose("pt_br"));
        pages();
        until(30, () -> MC.screen instanceof runo.client.BookScreen);
        rest(8);
        var open = (net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) MC.screen;
        Hands.aim(open.getGuiLeft() + runo.book.BookMenu.INV_X + (bag - 9) % 9 * 18 + 8, open.getGuiTop() + runo.book.BookMenu.INV_Y + (bag - 9) / 9 * 18 + 8);
        rest(4);
        shot("link-0-what");
        slot(at, true);
        check("the Link goes to the place that was lit", until(20, () -> Page.of(data().pages.getStackInSlot(1)) == Page.LINK), data().pages.getStackInSlot(1));
        point(4, 4);
        rest(4);
        shot("link-0-how");
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
        game(() -> runo.client.Words.choose("game"));
        stand(-10, -14, -5.5, c.getY() + 0.5, -7.5);
        page(Page.LINK);
        rest(4);
        shot("link-0-aim");
        click(USE);
        check("using a chest links it", until(10, () -> data().link != null && c.equals(data().link.pos())), data().link);
        rest(8);
        shot("link-1-linked");
        leaf("link-2-leaf");
        server(() -> {
            me().getInventory().setItem(bag, data().pages.getStackInSlot(1).copy());
            data().pages.setStackInSlot(1, ItemStack.EMPTY);
            data().changed();
        });
        rest(6);
        leaf("link-3-back");
    }

    /** A picture of the pages of the book, opened and closed for it. */
    private static void leaf(String name) {
        pages();
        until(30, () -> MC.screen instanceof runo.client.BookScreen);
        rest(8);
        point(4, 4);
        rest(2);
        shot(name);
        tap(GLFW.GLFW_KEY_ESCAPE);
        until(60, () -> MC.screen == null);
    }

    private static void monolith() {
        fresh(BAR);
        var c = new BlockPos(-4, Land.height(-4, -6) + 1, -6);
        server(() -> {
            for (int i = 0; i < 3; i++) level().setBlock(c.above(i), ModRegistry.MONOLITH.get().defaultBlockState().setValue(runo.block.MonolithBlock.PART, i), 3);
            level().setBlock(c.east(), Blocks.CHEST.defaultBlockState(), 3);
            if (level().getBlockEntity(c.east()) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity b) for (int i = 0; i < 14; i++) b.setItem(i, new ItemStack(i % 2 == 0 ? Items.DIRT : Items.COBBLESTONE, 64));
            level().getBlockEntity(c).getCapability(net.minecraftforge.common.capabilities.ForgeCapabilities.ENERGY).ifPresent(e -> {
                for (int i = 0; i < 400; i++) e.receiveEnergy(1_000_000, false);
            });
        });
        stand(-9, -12, -3.5, c.getY() + 2, -5.5);
        shot("monolith-0-idle");
        tap(code("key.runo.book")); // closed: it opens like any machine
        rest(6);
        stand(-6.5, -8, -3.5, c.getY() + 1.4, -5.5);
        click(USE);
        check("it opens", until(20, () -> MC.screen instanceof runo.client.MonolithScreen), MC.screen);
        rest(4);
        shot("monolith-1-screen");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(3);
        tap(code("key.runo.book"));
        rest(10);
        stand(-9, -12, 4.5, Land.height(4, -9) + 1, -8.5);
        page(Page.PLAIN);
        button(USE, true);
        rest(3);
        look(7.5, Land.height(7, -8) + 1, -7.5, 10);
        button(USE, false);
        rest(8);
        int n = drawn();
        check("there is a draft", n > 30, n);
        stand(-6.5, -8, -3.5, c.getY() + 1.4, -5.5);
        click(USE);
        check("touching it with the open book hands the draft over", until(20, () -> server(() -> Works.of(level().getServer()).byMonolith(level(), c) != null)), "no work");
        stand(-9, -12, -3.5, c.getY() + 2.4, -5.5);
        film("monolith-2-work", 5, 6);
        var stuck = new int[1]; // a work that waits for something says so at once, instead of after a minute
        until(900, () -> server(() -> {
            var j = Works.of(level().getServer()).byMonolith(level(), c);
            stuck[0] = j == null || j.status == runo.core.Job.Status.WORKING ? 0 : stuck[0] + 1;
            return j == null || stuck[0] > 40;
        }));
        String left = server(() -> {
            var j = Works.of(level().getServer()).byMonolith(level(), c);
            return j == null ? "" : j.status + ", missing " + j.missing + ", " + j.todo.map.size() + " of " + n + " left";
        });
        check("it finishes alone", left.isEmpty(), left);
        rest(10);
        shot("monolith-3-done");

        // Two more, one behind the other, and what it is tied to, on its screen.
        server(() -> ((runo.block.MonolithBlockEntity) level().getBlockEntity(c)).setEnergy(0)); // so that the first is still there when the second comes
        for (int i = 0; i < 2; i++) {
            int far = 10 - 6 * i;
            server(() -> me().teleportTo(level(), -12, level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, -12, -16), -16, 0, 0)); // the first work left a hill where one stood
            rest(6);
            look(far + 0.5, Land.height(far, 6) + 1, 6.5);
            rest(2);
            page(Page.WELL);
            rest(4);
            button(USE, true);
            rest(2);
            wheel(1);
            wheel(1);
            rest(2);
            shot("monolith-3b-draft-" + i);
            button(USE, false);
            rest(8);
            check("another draft", drawn() > 0, drawn() + ", page " + data().page);
            server(() -> me().teleportTo(level(), -6.5, level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, -7, -8), -8, 0, 0));
            rest(6);
            look(-3.5, c.getY() + 1.4, -5.5);
            rest(2);
            click(USE);
            rest(6);
        }
        int two = server(() -> Works.of(level().getServer()).waiting(level(), c));
        check("the second waits for the first", two == 2, two);
        tap(code("key.runo.book"));
        rest(6);
        click(USE);
        until(20, () -> MC.screen instanceof runo.client.MonolithScreen);
        rest(12);
        shot("monolith-4-queue");
        point(MC.screen.width / 2.0 - 88 + 108, MC.screen.height / 2.0 - 93 + 44);
        rest(3);
        shot("monolith-5-supply");
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(3);
        server(() -> ((runo.block.MonolithBlockEntity) level().getBlockEntity(c)).setEnergy(4_000_000));
        check("and both are done", until(900, () -> server(() -> Works.of(level().getServer()).waiting(level(), c) == 0)), "no");
        tap(code("key.runo.book"));
        rest(6);
        server(() -> level().destroyBlock(c, false));
    }

    private static void offhand() {
        fresh(BAR);
        down(sneak());
        rest(2);
        tap(code("key.runo.book"));
        up(sneak());
        rest(16);
        server(() -> {
            var s = me().getInventory().getItem(0).copy();
            me().getInventory().setItem(0, ItemStack.EMPTY);
            me().setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, s);
        });
        rest(6);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        check("in the other hand it opens there", until(20, () -> data().open && data().inHand && !data().floating), data().open + " " + data().inHand + " " + data().floating);
        rest(14);
        page(Page.PLAIN);
        film("offhand-1-open", 3, 4);
        game(() -> MC.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        rest(4);
        shot("offhand-2-seen");
        game(() -> MC.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        rest(4);
        shot("offhand-3-behind");
        game(() -> MC.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        tap(code("key.runo.book"));
        rest(14);
        check("the key closes it there too", !data().open && data().inHand, data().open);
        shot("offhand-0-closed");
    }

    /** How it looks to the others. */
    private static void others() {
        fresh(BAR);
        stand(-10, -14, 0.5, Land.height(0, 0) + 1, 0.5);
        page(Page.PLAIN);
        game(() -> MC.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK));
        rest(20);
        shot("others-0-back");
        game(() -> MC.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT));
        rest(20);
        film("others-1-front", 3, 8);
        game(() -> MC.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON));
        rest(4);
    }
}
