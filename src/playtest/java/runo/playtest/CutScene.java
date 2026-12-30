package runo.playtest;

import net.minecraft.core.BlockPos;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import runo.book.BookData;
import runo.book.Page;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** What a cut looks like before it is made: how deep it goes, on land and at the bottom of the sea, by day and by night. */
final class CutScene {
    private static final Page[] BAR = {Page.WELL, Page.SPROUT, Page.PLAIN, Page.COMPASS, Page.WIND, Page.STAKE, Page.PEBBLE, Page.SLOPE, Page.TIDE};
    /** The sea: how high it stands, and its bottom. */
    private static final int TOP = Land.GROUND + 24, BED = Land.GROUND + 14, WIDE = 26;

    private CutScene() {}

    private static void time(int t) {
        server(() -> level().setDayTime(t));
        rest(25);
    }

    private static void wipe() {
        server(() -> {
            for (int i = 0; i < BookData.DRAFTS; i++) if (data().drafts[i] != null) runo.book.Grimoire.act(me(), runo.net.ToServer.Action.FORGET, i);
        });
        rest(8);
    }

    /** The wheel with the key that sneaks: the size of the brush. */
    private static void wider(int by) {
        down(sneak());
        rest(2);
        wheel(by);
        up(sneak());
        rest(2);
    }

    static void land() {
        fresh(BAR);
        int g = Land.height(-6, -4);
        double x = -5.5, z = -3.5;
        hover(x, g + 8, z - 11, x, g + 1, z);
        page(Page.WELL);
        wider(2);
        look(x, g + 1, z);
        rest(3);
        button(USE, true);
        rest(2);
        wheel(7);
        rest(6);
        shot("cut-0-held");
        button(USE, false);
        rest(12);
        check("the well is drawn", drawn() > 300, drawn());
        shot("cut-1-drawn");
        // The first block that stays is what is pointed at, at the bottom of what is drawn.
        look(x, g - 7, z);
        rest(3);
        check("how deep it is, where one points", (int) WaysScene.kept("Gesture", "deep") == 8 || (int) WaysScene.kept("Gesture", "deep") == 7, WaysScene.kept("Gesture", "deep"));
        shot("cut-1b-pointed");
        said();
        hover(x + 2, g + 15, z - 3, x, g - 4, z);
        shot("cut-2-above");
        hover(x - 9, g + 2.2, z - 9, x, g - 1, z);
        shot("cut-3-side");
        time(18000);
        hover(x, g + 8, z - 11, x, g - 3, z);
        shot("cut-4-night");
        time(4000);
        // A second one from the bottom of the first.
        look(x, g - 6, z, 5);
        button(USE, true);
        rest(2);
        wheel(5);
        rest(6);
        shot("cut-5-deeper");
        button(USE, false);
        rest(8);
        wipe();
        // A hill brought down to the height of its foot.
        hover(8, Land.height(8, -30) + 12, -44, 14, Land.height(14, -26), -26);
        page(Page.PLAIN);
        wider(5);
        var low = lowest(14, -26, 9);
        look(low.getX() + 0.5, low.getY() + 1, low.getZ() + 0.5);
        rest(4);
        button(USE, true);
        rest(3);
        look(14, low.getY() + 3, -24, 10);
        shot("cut-6-hill-held");
        button(USE, false);
        rest(10);
        shot("cut-7-hill");
        wipe();
        // One layer, as the pebble takes it.
        page(Page.PEBBLE);
        rest(6);
        shot("cut-8-pebble");
    }

    /** The number beside the crosshair, in every language and with the letters as large as they get. */
    private static void said() {
        int before = MC.options.guiScale().get();
        scale(4);
        for (var code : new String[]{"en_us", "pt_br", "de_de", "fr_fr", "ru_ru", "ja_jp", "zh_cn", "ko_kr", "pl_pl", "es_es"}) {
            game(() -> runo.client.Words.choose(code));
            rest(5);
            shot("cut-9-" + code);
        }
        game(() -> runo.client.Words.choose("game"));
        scale(before);
    }

    private static void scale(int to) {
        game(() -> {
            MC.options.guiScale().set(to);
            MC.resizeDisplay();
        });
        rest(4);
    }

    private static BlockPos lowest(int x0, int z0, int r) {
        var best = new BlockPos(x0, Land.height(x0, z0), z0);
        for (int x = x0 - r; x <= x0 + r; x++) for (int z = z0 - r; z <= z0 + r; z++) if (Land.height(x, z) < best.getY()) best = new BlockPos(x, Land.height(x, z), z);
        return best;
    }

    /** A sea with a bottom that goes up and down a little. */
    private static void sea() {
        server(() -> {
            me().addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING, 1_000_000, 0, false, false));
            for (int x = -WIDE; x <= WIDE; x++)
                for (int z = -WIDE; z <= WIDE; z++) {
                    boolean rim = Math.max(Math.abs(x), Math.abs(z)) == WIDE;
                    int bed = BED + (int) Math.round(1.6 * Math.sin(x * 0.23) * Math.cos(z * 0.19));
                    for (int y = Land.GROUND; y <= TOP + 4; y++) {
                        var s = y <= (rim ? TOP : bed) ? (y > bed - 3 && !rim ? Blocks.SAND : Blocks.STONE) : y <= TOP ? Blocks.WATER : Blocks.AIR;
                        level().setBlock(new BlockPos(x, y, z), s.defaultBlockState(), 2 | 16);
                    }
                }
        });
        rest(30);
    }

    static void water() {
        fresh(BAR);
        sea();
        hover(0.5, TOP + 6, -12.5, 0.5, BED, 0.5);
        page(Page.WELL);
        wider(2);
        look(0.5, BED, 0.5);
        rest(3);
        var plain = middle(90);
        button(USE, true);
        rest(2);
        wheel(8);
        rest(6);
        shot("sea-0-held");
        button(USE, false);
        rest(12);
        check("a cut at the bottom of the sea", drawn() > 300, drawn());
        double seen = apart(plain, middle(90));
        check("the water does not hide it", seen > 12, seen);
        shot("sea-1-drawn");
        hover(-7.5, BED + 5.5, -6.5, 0.5, BED - 2, 0.5);
        shot("sea-2-dived");
        hover(0.5, TOP + 6, -12.5, 0.5, BED, 0.5);
        time(18000);
        shot("sea-3-night");
        time(4000);
        wipe();
        // Something built down there.
        page(Page.SPROUT);
        look(0.5, BED, 0.5);
        rest(3);
        button(USE, true);
        rest(2);
        wheel(5);
        rest(6);
        shot("sea-4-built-held");
        button(USE, false);
        rest(12);
        check("something built at the bottom of the sea", drawn() > 60, drawn());
        shot("sea-5-built");
        hover(-7.5, BED + 5.5, -6.5, 0.5, BED + 2, 0.5);
        shot("sea-6-built-dived");
        wipe();
        // And the water itself, taken away.
        server(() -> {
            data().selection = new BoundingBox(-8, BED - 3, -8, 8, TOP, 8);
            data().selectionDim = level().dimension().location().toString();
            data().changed();
        });
        hover(0.5, TOP + 7, -16.5, 0.5, BED, 0.5);
        page(Page.TIDE);
        rest(12);
        shot("sea-7-tide");
    }

    /** Close to a quarter of a million blocks to take away: how many frames it costs. */
    static void big() {
        fresh(BAR);
        int r = 50, high = Land.GROUND + 23;
        server(() -> {
            me().getInventory().setItem(0, book(2));
            for (int x = -r; x <= r; x++)
                for (int z = -r; z <= r; z++) {
                    int top = high + (int) Math.round(1.5 * Math.sin(x * 0.2) * Math.cos(z * 0.17));
                    for (int y = Land.GROUND; y <= high + 3; y++) level().setBlock(new BlockPos(x, y, z), (y > top ? Blocks.AIR : y == top ? Blocks.GRASS_BLOCK : y > top - 4 ? Blocks.DIRT : Blocks.STONE).defaultBlockState(), 2 | 16);
                }
            data().selection = new BoundingBox(-r, Land.GROUND, -r, r, high + 2, r);
            data().selectionDim = level().dimension().location().toString();
            data().changed();
        });
        game(() -> {
            MC.options.enableVsync().set(false);
            MC.options.framerateLimit().set(260);
            MC.getWindow().setFramerateLimit(100_000);
        });
        hover(0.5, high + 24, -r + 8, 0.5, high, -8);
        page(Page.WELL);
        rest(160);
        int without = frames();
        button(USE, true);
        rest(2);
        wheel(23);
        rest(40);
        int held = frames();
        shot("big-0-held");
        button(USE, false);
        rest(100);
        check("a quarter of a million blocks", drawn() > 200_000, drawn());
        int drawn = frames();
        shot("big-1-drawn");
        System.out.println("[playtest] [frames] " + without + " a second without it, " + held + " while it is held, " + drawn + " once it is drawn");
        check("it does not halve the frames", drawn > without * 0.5, without + ", " + held + ", " + drawn);
    }

    private static int frames() {
        int sum = 0;
        for (int i = 0; i < 4; i++) {
            rest(22);
            sum += game(MC::getFps);
        }
        return sum / 4;
    }
}
