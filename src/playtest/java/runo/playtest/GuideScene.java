package runo.playtest;

import net.minecraft.client.resources.language.I18n;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.lwjgl.glfw.GLFW;
import runo.Config;
import runo.book.Grimoire;
import runo.client.BookScreen;
import runo.client.GuideScreen;
import runo.client.Words;
import runo.registry.ModRegistry;

import static runo.playtest.Hands.*;
import static runo.playtest.Playtest.*;

/** The first minutes of somebody who knows nothing: the apprentice's book, the language it is read in, and every leaf of the guide. */
final class GuideScene {
    private GuideScene() {}

    private static void at(int x, int y) {
        point((MC.screen.width - 288) / 2.0 + x, (MC.screen.height - 226) / 2.0 + y);
        click(HIT);
        rest(1);
    }

    /** Picks the language on that line of the right leaf. */
    private static void tongue(int line) {
        at(-10, 44);
        rest(10);
        at(157 + 30, 14 + 15 * line + 5);
        rest(10);
    }

    static void run() {
        game(() -> {
            Words.choose("");
            MC.options.guiScale().set(4); // the most the window takes: 3 in the usual one, 4 from 1920x1080 up
            MC.resizeDisplay();
        });
        give(new ItemStack(ModRegistry.PRIMER.get()), new ItemStack(Items.AMETHYST_SHARD, 3));
        server(() -> {
            me().getInventory().selected = 0;
            me().connection.send(new net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket(0));
        });
        stand(-10, -14, 0, Land.GROUND + 30, 30);
        rest(10);
        shot("guide-0-hand");
        var stone = I18n.get("block.minecraft.stone");
        click(USE);
        check("using it opens the guide", until(20, () -> MC.screen instanceof GuideScreen), MC.screen);
        rest(8);
        shot("guide-1-languages");
        var all = Words.all();
        check("there are ten languages", all.size() == 10 && all.get(0).equals("en_us") && all.get(1).equals("pt_br"), all);
        at(157 + 30, 14 + 15 + 5);
        rest(10);
        check("the mod speaks it", I18n.get("runo.screen.tab.guide").equals("Guia") && new ItemStack(ModRegistry.PRIMER.get()).getHoverName().getString().equals("Grimório do Aprendiz"), I18n.get("runo.screen.tab.guide"));
        read("pt_br", stone, 40);
        // Follows a line of the contents, and comes back by the word at the foot.
        var shard = game(() -> LessonScene.line("shard"));
        at(shard[0], shard[1]);
        rest(10);
        check("a line of the contents leads to its chapter", page() > 0, page());
        shot("guide-3-followed");
        at(14 + 58, 226 - 14);
        rest(10);
        check("and the foot leads back", page() == 0, page());
        game(() -> Words.choose("pt_br"));
        game(() -> {
            MC.reloadResourcePacks();
        });
        rest(10);
        until(900, () -> MC.getOverlay() == null);
        check("the language outlives a reload", I18n.get("runo.screen.tab.guide").equals("Guia") && I18n.get("block.minecraft.stone").equals(stone), I18n.get("runo.screen.tab.guide"));
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(4);
        // The first shard wakes this very book up.
        server(() -> {
            data().awakened = false;
            Grimoire.awaken(me());
        });
        rest(4);
        check("the shard turns it into a grimoire", server(() -> me().getInventory().getItem(0).is(ModRegistry.GRIMOIRE.get()) && me().getInventory().countItem(ModRegistry.PRIMER.get()) == 0), "no");
        film("guide-4-awake", 3, 10);
        tap(code("key.runo.book"));
        until(30, () -> data().open && runo.client.ClientBook.open());
        rest(6);
        pages();
        until(30, () -> MC.screen instanceof BookScreen);
        rest(6);
        shot("guide-5-empty-book");
        press(-10, 92);
        rest(10);
        shot("guide-6-tab");
        press(-10, 140);
        rest(10);
        shot("guide-7-tab-language");
        press(14 + 30, 14 + 19 + BELOW + 5);
        rest(8);
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(3);
        game(() -> Words.choose("game"));
        check("and it can follow the game again", I18n.get("runo.screen.tab.guide").equals(stone.equals("Stone") ? "Guide" : "Guia"), I18n.get("runo.screen.tab.guide"));
    }

    private static final int BELOW = 60;

    /** The other nine, a few leaves of each, and English to the end. */
    static void tongues() {
        game(() -> Words.choose("pt_br"));
        give(new ItemStack(ModRegistry.PRIMER.get()));
        stand(-10, -14, 0, Land.GROUND + 30, 30);
        var stone = I18n.get("block.minecraft.stone");
        game(() -> GuideScreen.open());
        rest(10);
        var all = Words.all();
        for (int i = all.size() - 1; i >= 0; i--) {
            if (all.get(i).equals("pt_br")) continue;
            tongue(i);
            check(all.get(i) + " is chosen", Config.LANGUAGE.get().equals(all.get(i)), Config.LANGUAGE.get());
            read(all.get(i), stone, i == 0 ? 40 : 4);
        }
        tap(GLFW.GLFW_KEY_ESCAPE);
        rest(2);
        game(() -> Words.choose("game"));
    }

    private static void read(String code, String stone, int leaves) {
        check("the rest of the game stays as it was in " + code, I18n.get("block.minecraft.stone").equals(stone), I18n.get("block.minecraft.stone"));
        var words = game(() -> all(code));
        check("every line of the contents fits in " + code, words.isEmpty(), words);
        var hidden = game(GuideScene::hidden);
        check("the whole contents are on the first two leaves in " + code, hidden.isEmpty(), hidden);
        var alone = game(GuideScene::alone);
        check("nothing is left alone on a leaf in " + code, alone.isEmpty(), alone);
        while (page() > 0) wheel(1); // it opens where it was left
        settle();
        shot("guide-2-" + code + "-00");
        for (int k = 1; k < leaves; k++) {
            int was = page();
            wheel(-1);
            if (page() == was) break;
            settle();
            shot(String.format("guide-2-%s-%02d", code, k));
        }
        while (page() > 0) wheel(1);
        rest(9);
    }

    /** Leaves with only a line or so on them, and small titles at the foot of one with what they are about on the next. */
    private static java.util.List<String> alone() {
        var bad = new java.util.ArrayList<String>();
        var guide = LessonScene.field(MC.screen, "guide");
        var leaves = (java.util.List<?>) LessonScene.field(guide, "leaves");
        for (int i = 0; i < leaves.size(); i++) {
            var rows = (java.util.List<?>) leaves.get(i);
            if (rows.isEmpty()) continue;
            var last = rows.get(rows.size() - 1);
            var said = LessonScene.field(last, "text");
            if (said == null) continue;
            var s = new StringBuilder();
            ((net.minecraft.util.FormattedCharSequence) said).accept((at, style, c) -> s.appendCodePoint(c) != null);
            boolean title = LessonScene.field(last, "color").equals(LessonScene.field(guide, "RUST")) && LessonScene.field(last, "mark") == null && LessonScene.field(last, "go") == null;
            if (rows.size() == 1 || title) bad.add(i + ": " + s);
        }
        return bad;
    }

    /** Lets the leaf fall, and touches the paper so that it does not wait for the pen. */
    private static void settle() {
        rest(9);
        point(MC.screen.width / 2, MC.screen.height / 2);
        click(HIT);
        rest(3);
    }

    /** The two leaves that are open. */
    private static int page() {
        return game(() -> {
            var f = GuideScreen.class.getDeclaredField("guide");
            f.setAccessible(true);
            var r = f.get(MC.screen);
            var s = r.getClass().getDeclaredField("spread");
            s.setAccessible(true);
            return s.getInt(r);
        });
    }

    /** Chapters whose line is not on the first two leaves, or is lower than the paper. */
    private static java.util.List<String> hidden() {
        var bad = new java.util.ArrayList<String>();
        for (var k : net.minecraft.locale.Language.getInstance().getLanguageData().keySet()) {
            if (!k.matches("runo\\.guide\\.[a-z]+")) continue;
            var at = LessonScene.line(k.substring(11));
            if (at == null || at[1] > 226 - 20) bad.add(k + (at == null ? "" : " at " + at[1]));
        }
        return bad;
    }

    /** What does not fit on one line of the contents. */
    private static java.util.List<String> all(String code) {
        var bad = new java.util.ArrayList<String>();
        boolean whole = code.equals("en_us") || code.equals("pt_br"); // the others may be written a little smaller
        for (var e : net.minecraft.locale.Language.getInstance().getLanguageData().entrySet()) {
            var k = e.getKey();
            int w = MC.font.width(e.getValue());
            if (k.matches("runo\\.guide\\.[a-z]+")) { // beside its picture, and with room for the sign that it was done
                if (w > (117 - 13 - 10) * (whole ? 1.17f : 1.35f)) bad.add(w + " " + e.getValue());
            } else if (k.matches("runo\\.diary\\.[a-z_]+") && w > 117 * (whole ? 1.1f : 1.35f)) bad.add(e.getValue());
        }
        return bad;
    }
}
