package runo;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Every text the code asks for exists, in every language, with the same blanks to fill. */
class TextsTest {
    private static final Path LANG = Path.of("src/main/resources/assets/runo/lang");
    private static final Pattern WHOLE = Pattern.compile("\"((?:runo|key|item|block|advancement)\\.(?:runo\\.)?[a-z0-9_.]*[a-z0-9_])\""), BLANK = Pattern.compile("%(?:\\d\\$)?s"), NAMED = Pattern.compile("\\{\\w+}");

    private static JsonObject read(String lang) throws Exception {
        return JsonParser.parseString(Files.readString(LANG.resolve(lang + ".json"))).getAsJsonObject();
    }

    @Test
    void nothingIsMissing() throws Exception {
        var en = read("en_us");
        var missing = new TreeSet<String>();
        try (var files = Files.walk(Path.of("src/main/java"))) {
            for (var f : files.filter(x -> x.toString().endsWith(".java")).toList()) {
                var text = Files.readString(f);
                var whole = WHOLE.matcher(text);
                while (whole.find()) if (text.startsWith("Component.translatable(", Math.max(0, whole.start() - 23)) && !en.has(whole.group(1))) missing.add(f.getFileName() + ": " + whole.group(1));
                for (var short_ : new String[][]{{"[^a-zA-Z]tr\\(\"([a-z0-9_.]+[a-z0-9_])\"", "runo."}, {"[^a-zA-Z]say\\([a-z.]+, (?:runo\\.net\\.ToClient\\.)?Tone\\.[A-Z]+, \"([a-z_]+)\"", "runo.say."}}) {
                    var m = Pattern.compile(short_[0]).matcher(text);
                    while (m.find()) if (!en.has(short_[1] + m.group(1))) missing.add(f.getFileName() + ": " + short_[1] + m.group(1));
                }
            }
        }
        assertEquals("[]", missing.toString());
    }

    private static TreeSet<String> names(String text) {
        var all = new TreeSet<String>();
        NAMED.matcher(text).results().forEach(m -> all.add(m.group()));
        return all;
    }

    @Test
    void theLanguagesMatch() throws Exception {
        var en = read("en_us");
        try (var files = Files.list(LANG)) {
            for (var f : files.toList()) {
                var name = f.getFileName().toString().replace(".json", "");
                var other = read(name);
                assertEquals(en.keySet(), other.keySet(), name);
                for (var k : en.keySet()) {
                    String a = en.get(k).getAsString(), b = other.get(k).getAsString();
                    assertEquals(BLANK.matcher(a).results().count(), BLANK.matcher(b).results().count(), name + " " + k);
                    assertEquals(names(a), names(b), name + " " + k);
                }
            }
        }
    }
}
