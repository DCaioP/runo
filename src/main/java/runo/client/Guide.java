package runo.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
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
import java.util.function.Consumer;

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

    // ---- the lessons that were done in the book

    private static boolean tried(String lesson) {
        return Config.CLIENT_SPEC.isLoaded() && List.of(Config.LESSONS.get().split(",")).contains(lesson);
    }

    static void practised(String lesson) {
        if (tried(lesson)) return;
        var was = Config.LESSONS.get();
        Config.LESSONS.set(was.isEmpty() ? lesson : was + "," + lesson);
        Config.LESSONS.save();
    }

    /** The first steps, as a path of runes along the foot of the leaf: those already walked are lit, and each leads to its own. */
    private record Path(Reading r, List<JsonObject> steps, int[] first, int here) implements Reading.Foot {
        private static final int APART = 12;

        private boolean walked(int i) {
            var o = steps.get(i);
            return tried(o.get("id").getAsString()) || done(o.has("done") ? o.get("done").getAsString() : null);
        }

        private int at(int x, double mx, double my, int y) {
            int i = (int) Math.floor((mx - x + steps.size() * APART / 2.0) / APART);
            return i >= 0 && i < steps.size() && my >= y - 3 && my < y + 11 ? i : -1;
        }

        @Override
        public void draw(GuiGraphics g, int x, int y, int mx, int my) {
            int over = at(x, mx, my, y);
            for (int i = 0; i < steps.size(); i++) {
                float cx = x + (i - (steps.size() - 1) / 2f) * APART, cy = y + 4;
                boolean lit = walked(i);
                if (i > 0) Pen.mark(g, cx - APART / 2f, cy, 2.5f, 1.2f, 0, Light.BEAM, Light.fade(lit ? Pen.AMBER : Reading.FAINT, lit ? 0.9f : 0.4f));
                if (i == here) Pen.mark(g, cx, cy, 7.6f + 0.6f * Light.pulse(4, 0), 0, Light.RING, Light.fade(Pen.AMBER, 0.95f));
                Pen.mark(g, cx, cy, i == over ? 6.5f : 5, 0, Light.GLYPH + 2 + i, Light.fade(lit ? Pen.AMBER : i == here ? Reading.RUST : Reading.FAINT, lit || i == here || i == over ? 1 : 0.55f));
            }
            Pen.flush(g);
            if (over >= 0 && Minecraft.getInstance().screen != null) Minecraft.getInstance().screen.setTooltipForNextRenderPass(List.of(tr("guide." + steps.get(over).get("id").getAsString()).getVisualOrderText()));
        }

        @Override
        public boolean click(int x, int y, double mx, double my) {
            int i = at(x, mx, my, y);
            if (i < 0) return false;
            r.go(first[i]);
            return true;
        }
    }

    // ---- the guide

    private static final String FIRST = "first";

    private static String group(JsonObject chapter) {
        return chapter.get("group").getAsString();
    }

    /** All there is, on the two leaves the guide opens at: what has to be looked for on another one is not found. Two groups to a leaf, in the order they come. */
    private static void contents(Reading r, List<JsonObject> all, int[] first) {
        String group = null;
        int groups = 0;
        boolean found = false;
        for (int i = 0; i < all.size(); i++) {
            var o = all.get(i);
            boolean step = group(o).equals(FIRST);
            if (!group(o).equals(group)) {
                if (groups % 2 == 0) r.leaf();
                r.group(tr("screen.guide." + (group = group(o))), groups++ % 2 == 0 ? 0 : 4);
            }
            int to = i;
            var id = o.get("id").getAsString();
            boolean done = done(o.has("done") ? o.get("done").getAsString() : null), tried = tried(id), now = step && !done && !tried && !found;
            found |= now;
            r.entry("runo.guide." + id, stack(o.get("icon").getAsString()), tr("guide." + id), 10, done, done ? null : now ? Reading.NOW : tried ? Reading.TRIED : null, () -> r.go(first[to]));
        }
    }

    /** One line inside a chapter that leads to another one. */
    private static void line(Reading r, List<JsonObject> all, String id, int[] first) {
        for (int i = 0; i < all.size(); i++) {
            int to = i;
            if (all.get(i).get("id").getAsString().equals(id)) r.lead(stack(all.get(i).get("icon").getAsString()), tr("guide." + id), () -> r.go(first[to]));
        }
    }

    static Reading guide(int spread) {
        var r = new Reading(spread);
        var all = new ArrayList<JsonObject>();
        for (var e : file("guide.json")) all.add(e.getAsJsonObject());
        int[] first = new int[all.size()];
        var steps = all.stream().filter(o -> group(o).equals(FIRST)).toList();
        contents(r, all, first);
        for (int i = 0; i < all.size(); i++) {
            var o = all.get(i);
            int to = i + 1;
            boolean step = group(o).equals(FIRST), more = step && to < steps.size();
            var lesson = Lessons.of(o.get("id").getAsString());
            var after = more ? tr("screen.guide.next", tr("guide." + all.get(to).get("id").getAsString())) : null;
            int[] from = new int[1];
            r.chapter(lesson != null, () -> {
                from[0] = r.at();
                first[to - 1] = r.at() / 2;
                chapter(r, o, id -> line(r, all, id, first));
                if (more) r.next(after, () -> r.go(first[to]));
            });
            if (lesson != null) {
                r.lesson(from[0], lesson);
                if (step) {
                    // First whatever else the chapter has to say, and then the next one.
                    boolean rest = r.leaves() > from[0] + 2;
                    lesson.next = rest ? tr("lesson.more") : more ? after : tr("screen.guide.index");
                    lesson.go = rest ? () -> r.turn(1) : more ? () -> r.go(first[to]) : () -> r.go(0);
                }
            }
            if (step) for (int leaf = from[0] + 1; leaf <= r.leaves(); leaf += 2) r.foot(leaf, new Path(r, steps, first, i));
        }
        return r;
    }

    private static void chapter(Reading r, JsonObject o, Consumer<String> lead) {
        var name = "guide." + o.get("id").getAsString();
        r.place("runo." + name).title(tr(name));
        int step = 1;
        for (var e : o.getAsJsonArray("body")) {
            var row = e.getAsJsonObject();
            var kind = row.keySet().iterator().next();
            var what = row.get(kind);
            r.place(what.isJsonPrimitive() ? what.getAsString() : null);
            switch (kind) {
                case "t" -> r.text(Words.fill(what.getAsString(), KEY), Reading.INK, 6);
                case "c" -> { // what is different in creative, and only there
                    if (ClientBook.free()) r.text(Words.fill(what.getAsString(), KEY), Reading.LEAF, 8);
                }
                case "s" -> r.step(step++, Words.fill(what.getAsString(), KEY));
                case "h" -> {
                    r.head(Words.fill(what.getAsString(), KEY));
                    step = 1;
                }
                case "l" -> {
                    r.above(Words.fill(what.getAsString(), KEY));
                    for (var to : row.getAsJsonArray("to")) lead.accept(to.getAsString());
                    r.gap(5);
                }
                case "r" -> r.recipe(Runo.id(what.getAsString()));
                case "i" -> r.items(stacks(ids(what.getAsJsonArray())));
                case "o" -> r.section();
                case "k" -> {
                    var keys = what.getAsJsonArray();
                    for (int i = 0; i < keys.size(); i++) {
                        String k = keys.get(i).getAsString();
                        r.key(k, button(k), tr(name + "." + k), i == keys.size() - 1);
                    }
                }
                default -> Runo.LOG.warn("The guide does not know what \"{}\" is", kind);
            }
        }
        r.place(null);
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
            case "bar" -> Words.key(Keys.BAR).copy().append(", ").append(Words.key(Minecraft.getInstance().options.keySprint)).append(" + ").append(tr("button.wheel"));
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
            r.link(open ? tr("diary." + e.getAsJsonObject().get("id").getAsString()) : tr("screen.locked"), open ? Reading.INK : BLANK, 14, false, open ? () -> r.go(first[to]) : null);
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
        r.link(tr("screen.language.game"), Reading.INK, 15, now.equals(Words.GAME), choose(Words.GAME, chosen));
        r.leaf();
        for (var code : Words.all()) r.link(Component.literal(Words.name(code)), Reading.INK, 15, code.equals(now), choose(code, chosen));
        Loud.write(r);
        return r;
    }

    private static Runnable choose(String code, Runnable chosen) {
        return () -> {
            Words.choose(code);
            chosen.run();
        };
    }
}
