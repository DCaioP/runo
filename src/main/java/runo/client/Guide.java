package runo.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import runo.Config;
import runo.Runo;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** What there is to read in a grimoire: how everything is done, step by step; the diary, as far as it is written; and the languages of both. */
final class Guide {
    private static final Style KEY = Style.EMPTY.withColor(0xA0440F);
    private static final int BLANK = 0xFFB8A27A;

    private Guide() {}

    private static Component tr(String key, Object... args) {
        return Component.translatable("runo." + key, args);
    }

    private static JsonArray file(String name) {
        try (var in = Minecraft.getInstance().getResourceManager().open(Runo.id(name)); var r = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(r).getAsJsonArray();
        } catch (Exception x) {
            Runo.LOG.error("{} could not be read", name, x);
            return new JsonArray();
        }
    }

    private static ItemStack stack(String id) {
        return new ItemStack(BuiltInRegistries.ITEM.get(new ResourceLocation(id)));
    }

    private static List<ItemStack> stacks(JsonArray ids) {
        var all = new ArrayList<ItemStack>();
        for (var id : ids) all.add(stack(id.getAsString()));
        return all;
    }

    /** Whether the player already did what an advancement asks for. */
    private static boolean done(@Nullable String advancement) {
        var c = Minecraft.getInstance().getConnection();
        if (c == null || advancement == null) return false;
        var a = c.getAdvancements().getAdvancements().get(new ResourceLocation(advancement));
        var p = a == null ? null : c.getAdvancements().progress.get(a);
        return p != null && p.isDone();
    }

    // ---- the guide

    static Reading guide(int spread) {
        var r = new Reading(spread);
        var all = new ArrayList<JsonObject>();
        for (var e : file("guide.json")) all.add(e.getAsJsonObject());
        int[] first = new int[all.size()];
        for (boolean steps : new boolean[]{true, false}) {
            r.leaf().title(tr(steps ? "screen.guide.first" : "screen.guide.more"));
            for (int i = 0; i < all.size(); i++) {
                var o = all.get(i);
                if (o.get("first").getAsBoolean() != steps) continue;
                int to = i;
                r.link(stack(o.get("icon").getAsString()), tr("guide." + o.get("id").getAsString()), Reading.INK, steps ? 20 : 12, done(o.has("done") ? o.get("done").getAsString() : null), () -> r.go(first[to]));
            }
        }
        for (int i = 0; i < all.size(); i++) {
            var o = all.get(i);
            int to = i + 1;
            boolean more = o.get("first").getAsBoolean() && to < all.size() && all.get(to).get("first").getAsBoolean();
            r.chapter(() -> {
                first[to - 1] = r.at() / 2;
                chapter(r, o);
                if (more) r.next(tr("screen.guide.next", tr("guide." + all.get(to).get("id").getAsString())), () -> r.go(first[to]));
            });
        }
        return r;
    }

    private static void chapter(Reading r, JsonObject o) {
        var name = "guide." + o.get("id").getAsString();
        r.title(tr(name));
        int step = 1;
        for (var e : o.getAsJsonArray("body")) {
            var row = e.getAsJsonObject();
            var kind = row.keySet().iterator().next();
            var what = row.get(kind);
            switch (kind) {
                case "t" -> r.text(Words.fill(what.getAsString(), KEY), Reading.INK, 6);
                case "s" -> r.step(step++, Words.fill(what.getAsString(), KEY));
                case "h" -> {
                    r.head(Words.fill(what.getAsString(), KEY));
                    step = 1;
                }
                case "r" -> r.recipe(Runo.id(what.getAsString()));
                case "i" -> r.items(stacks(ids(what.getAsJsonArray())));
                case "k" -> {
                    for (var k : what.getAsJsonArray()) r.key(button(k.getAsString()), tr(name + "." + k.getAsString()));
                }
                default -> Runo.LOG.warn("The guide does not know what \"{}\" is", kind);
            }
        }
    }

    private static JsonArray ids(JsonArray names) {
        var all = new JsonArray();
        for (var n : names) all.add(n.getAsString().indexOf(':') < 0 ? Runo.ID + ":" + n.getAsString() : n.getAsString());
        return all;
    }

    /** What to press for each line of the table of keys. */
    private static Component button(String name) {
        KeyMapping sneak = Minecraft.getInstance().options.keyShift;
        var c = switch (name) {
            case "sneakwheel" -> Words.key(sneak).copy().append(" + ").append(tr("button.wheel"));
            case "numbers" -> Component.literal("1-9, ").append(tr("button.wheel"));
            case "holdbook" -> tr("button.hold", Words.key(Keys.BOOK));
            case "sneakbook" -> Words.key(sneak).copy().append(" + ").append(Words.key(Keys.BOOK));
            default -> Words.named(name);
        };
        var s = c.getString();
        return s.isEmpty() ? c : Component.literal(s.substring(0, 1).toUpperCase(java.util.Locale.ROOT) + s.substring(1));
    }

    // ---- the diary

    static Reading diary(int spread) {
        var r = new Reading(spread);
        int known = ClientBook.book == null ? 0 : ClientBook.book.chapters(), i = 0;
        var all = file("diary.json");
        int[] first = new int[all.size()];
        r.leaf().title(tr("screen.tab.diary"));
        for (var e : all) {
            int to = i++;
            boolean open = (known >> to & 1) == 1;
            r.link(null, open ? tr("diary." + e.getAsJsonObject().get("id").getAsString()) : tr("screen.locked"), open ? Reading.INK : BLANK, 14, false, open ? () -> r.go(first[to]) : null);
        }
        if (known != (1 << i) - 1) r.gap(6).text(tr("screen.locked.hint"), Reading.FAINT, 0);
        i = 0;
        for (var e : all) {
            int n = i++;
            if ((known >> n & 1) == 0) continue;
            var o = e.getAsJsonObject();
            var id = "diary." + o.get("id").getAsString();
            r.leaf();
            first[n] = r.at() / 2;
            r.title(tr(id)).text(tr(id + ".quote").copy().withStyle(ChatFormatting.ITALIC), 0xFF7D3A22, 7);
            for (int k = 0; k < o.get("story").getAsInt(); k++) r.text(tr(id + ".story." + k), Reading.INK, 6);
            r.leaf().items(stacks(o.getAsJsonArray("items")));
            for (int k = 0; k < o.get("how").getAsInt(); k++) r.text(tr(id + ".how." + k, Words.number(Config.DEBT.get())), Reading.INK, 6);
        }
        return r;
    }

    // ---- the languages

    static Reading languages(Runnable chosen) {
        var r = new Reading(0);
        var now = Words.chosen();
        r.leaf().title(tr("screen.tab.language")).text(tr("screen.language.note"), Reading.INK, 10);
        r.link(null, tr("screen.language.game"), Reading.INK, 15, now.equals(Words.GAME), choose(Words.GAME, chosen));
        r.leaf();
        for (var code : Words.all()) r.link(null, Component.literal(Words.name(code)), Reading.INK, 15, code.equals(now), choose(code, chosen));
        return r;
    }

    private static Runnable choose(String code, Runnable chosen) {
        return () -> {
            Words.choose(code);
            chosen.run();
        };
    }
}
