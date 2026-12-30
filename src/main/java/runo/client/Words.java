package runo.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.ClientLanguage;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import runo.Config;
import runo.Runo;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * The language of the mod, which may be another than the game's: the words of Runo in the language that was chosen are laid over the ones the
 * game is using, and nothing else changes. Whatever is shown anywhere, by whoever, follows.
 */
public final class Words {
    /** What the setting says when nobody chose yet, and when it was chosen to follow the game. */
    static final String UNSET = "", GAME = "game";
    private static final List<String> FIRST = List.of("en_us", "pt_br");
    private static final Pattern NAMED = Pattern.compile("\\{(\\w+)}");
    @Nullable private static Language game, ours;
    private static String laid = GAME;

    private Words() {}

    // ---- which language

    static String chosen() {
        if (!Config.CLIENT_SPEC.isLoaded()) return UNSET;
        var code = Config.LANGUAGE.get();
        return code == null ? laid : code; // when the file changes it is read again on a thread of its own, and for a moment there is nothing in it
    }

    public static void choose(String code) {
        Config.LANGUAGE.set(code);
        Config.LANGUAGE.save();
        lay(code);
    }

    /** Every language there are words in, resource packs included: the two it was written in, then the others by name. */
    public static List<String> all() {
        var found = new ArrayList<String>();
        for (var at : Minecraft.getInstance().getResourceManager().listResources("lang", p -> p.getNamespace().equals(Runo.ID) && p.getPath().endsWith(".json")).keySet())
            found.add(at.getPath().substring(5, at.getPath().length() - 5));
        found.sort(Comparator.comparingInt((String c) -> FIRST.contains(c) ? FIRST.indexOf(c) : FIRST.size()).thenComparing(Words::name));
        return found;
    }

    /** The language in its own words. */
    static String name(String code) {
        var l = Minecraft.getInstance().getLanguageManager().getLanguage(code);
        return l == null ? code : code.equals("pt_br") ? l.name() + " (" + l.region() + ")" : l.name();
    }

    /** Lays the chosen words over the game's. Called whenever either of the two may have changed. */
    static void lay() {
        lay(chosen());
    }

    private static void lay(String code) {
        var now = Language.getInstance();
        boolean fresh = now != ours; // the game has just read its own again
        if (fresh) game = now;
        if (code.isEmpty()) code = GAME;
        if (!fresh && code.equals(laid)) return;
        laid = code;
        var words = code.equals(GAME) ? Map.<String, String>of() : read(code);
        if (words.isEmpty()) {
            ours = null;
            if (!fresh) put(game);
            return;
        }
        var all = new HashMap<>(game.getLanguageData());
        all.putAll(read("en_us"));
        all.putAll(words);
        ours = new ClientLanguage(all, game.isDefaultRightToLeft());
        put(ours);
    }

    private static void put(Language l) {
        Language.inject(l);
        I18n.setLanguage(l);
    }

    private static Map<String, String> read(String code) {
        var words = new HashMap<String, String>();
        for (var r : Minecraft.getInstance().getResourceManager().getResourceStack(Runo.id("lang/" + code + ".json"))) {
            try (var in = r.open()) {
                Language.loadFromJson(in, words::put);
            } catch (Exception x) {
                Runo.LOG.warn("The words in {} could not be read", code, x);
            }
        }
        return words;
    }

    // ---- words with keys and settings in them

    /** The text of a key with every {name} in it filled in. */
    public static MutableComponent fill(String key, Style names) {
        return put(Language.getInstance().getOrDefault(key), names);
    }

    /** What the server says about a key, which only this side knows. */
    static Component filled(Component c) {
        var text = c.getString();
        return text.indexOf('{') < 0 ? c : put(text, Style.EMPTY);
    }

    private static MutableComponent put(String text, Style names) {
        var out = Component.empty();
        var m = NAMED.matcher(text);
        int from = 0;
        while (m.find()) {
            if (m.start() > from) out.append(text.substring(from, m.start()));
            out.append(named(m.group(1)).copy().withStyle(names));
            from = m.end();
        }
        return from < text.length() ? out.append(text.substring(from)) : out;
    }

    /** What the buttons do with a page in the hand, in words: for where no picture can be drawn. */
    public static List<String> hints(runo.book.Page p) {
        return Hints.told(Hints.of(p));
    }

    /** And with a block in the hand and the spyglass in the book. */
    public static List<String> farHints() {
        return Hints.told(Hints.of("far"));
    }

    static Component named(String name) {
        var o = Minecraft.getInstance().options;
        return switch (name) {
            case "use" -> key(o.keyUse);
            case "hit" -> key(o.keyAttack);
            case "sneak" -> key(o.keyShift);
            case "swap" -> key(o.keySwapOffhand);
            case "book" -> key(Keys.BOOK);
            case "pages" -> key(Keys.PAGES);
            case "blocks" -> key(Keys.BLOCKS);
            case "bar" -> key(Keys.BAR);
            case "tools" -> key(Keys.TOOLS);
            case "pick" -> key(o.keyPickItem);
            case "sprint" -> key(o.keySprint);
            case "jump" -> key(o.keyJump);
            case "execute" -> key(Keys.EXECUTE);
            case "cancel" -> key(Keys.CANCEL);
            case "undo" -> key(Keys.UNDO);
            case "redo" -> redo();
            case "clear" -> key(Keys.CLEAR);
            case "mode" -> key(Keys.MODE);
            case "one" -> key(o.keyHotbarSlots[0]);
            default -> Component.literal(Config.SERVER_SPEC.isLoaded() ? number(setting(name)) : "?");
        };
    }

    /** A number the way it is written in the language of the mod. */
    public static String number(long n) {
        var code = chosen().isEmpty() || chosen().equals(GAME) ? Minecraft.getInstance().options.languageCode : chosen();
        return NumberFormat.getIntegerInstance(Locale.forLanguageTag(code.replace('_', '-'))).format(n).replace('\u202f', ' ').replace('\u00a0', ' ');
    }

    private static long setting(String name) {
        return switch (name) {
            case "cut" -> Config.CUT.get();
            case "place" -> Config.PLACE.get();
            case "paint" -> Config.PAINT.get();
            case "move" -> Config.MOVE.get();
            case "shard" -> Config.SHARD_ENERGY.get();
            case "flight" -> Config.FLIGHT.get();
            case "chance" -> Math.round(1 / Math.max(0.001, Config.SHARD_CHANCE.get()));
            case "near" -> Config.DRAFT_DISTANCE.get();
            case "range" -> Config.MONOLITH_RANGE.get();
            case "heartrange" -> Config.HEART_RANGE.get();
            case "queue" -> Config.MONOLITH_QUEUE.get();
            case "handreach" -> Config.HAND_REACH.get();
            case "works" -> Config.BOOK_QUEUE.get();
            case "hourglass" -> Config.GLASS_HASTE.get();
            case "hourglasses" -> runo.core.Rack.GLASSES;
            case "places" -> runo.core.Rack.SLOTS;
            case "monolithside" -> Config.MONOLITH_SIDE.get();
            case "heartside" -> Config.HEART_SIDE.get();
            default -> {
                int cover = name.charAt(name.length() - 1) - '0';
                if (cover < 0 || cover > 2) throw new IllegalArgumentException("Nothing is called {" + name + "}");
                yield switch (name.substring(0, name.length() - 1)) {
                    case "side" -> Config.SIDE[cover].get();
                    case "cuts" -> Config.CUTTING[cover].get();
                    case "places" -> Config.PLACING[cover].get();
                    case "capacity" -> Config.CAPACITY[cover].get();
                    default -> throw new IllegalArgumentException("Nothing is called {" + name + "}");
                };
            }
        };
    }

    /** The usual way of every editor, unless it was given a key of its own. */
    static Component redo() {
        return Keys.REDO.isUnbound() ? Component.literal("Ctrl+Shift+").append(key(Keys.UNDO)) : key(Keys.REDO);
    }

    /** What is written on it, short, and in the language of the mod when it is a button of the mouse. */
    static Component key(KeyMapping k) {
        if (k.isUnbound()) return Component.literal("[").append(Component.translatable(k.getName())).append("]");
        var held = with(k);
        return held.isEmpty() ? alone(k) : Component.literal(held + " + ").append(alone(k));
    }

    /** What has to be held with it, or nothing. */
    static String with(KeyMapping k) {
        return switch (k.getKeyModifier()) {
            case SHIFT -> "Shift";
            case ALT -> "Alt";
            case CONTROL -> "Ctrl";
            case NONE -> "";
        };
    }

    static Component alone(KeyMapping k) {
        var i = k.getKey();
        if (i.getType() == InputConstants.Type.MOUSE && i.getValue() < 3) return Component.translatable("runo.button." + (i.getValue() == 0 ? "left" : i.getValue() == 1 ? "right" : "middle"));
        if (i.getType() == InputConstants.Type.KEYSYM) switch (i.getValue()) {
            case GLFW.GLFW_KEY_LEFT_SHIFT, GLFW.GLFW_KEY_RIGHT_SHIFT -> {
                return Component.literal("Shift");
            }
            case GLFW.GLFW_KEY_LEFT_CONTROL, GLFW.GLFW_KEY_RIGHT_CONTROL -> {
                return Component.literal("Ctrl");
            }
            case GLFW.GLFW_KEY_LEFT_ALT, GLFW.GLFW_KEY_RIGHT_ALT -> {
                return Component.literal("Alt");
            }
        }
        return Component.literal(i.getDisplayName().getString().toUpperCase(Locale.ROOT));
    }
}
