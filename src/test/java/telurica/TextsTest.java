package telurica;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.TreeSet;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Every text the code asks for exists, in both languages, with the same blanks to fill. */
class TextsTest {
    private static final Path LANG = Path.of("src/main/resources/assets/telurica/lang");
    private static final Pattern WHOLE = Pattern.compile("\"((?:telurica|key|item|block|advancement)\\.(?:telurica\\.)?[a-z0-9_.]*[a-z0-9_])\""), BLANK = Pattern.compile("%(?:\\d\\$)?s");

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
                for (var short_ : new String[][]{{"[^a-zA-Z]tr\\(\"([a-z0-9_.]+[a-z0-9_])\"", "telurica."}, {"[^a-zA-Z]say\\([a-z.]+, (?:telurica\\.net\\.ToClient\\.)?Tone\\.[A-Z]+, \"([a-z_]+)\"", "telurica.say."}}) {
                    var m = Pattern.compile(short_[0]).matcher(text);
                    while (m.find()) if (!en.has(short_[1] + m.group(1))) missing.add(f.getFileName() + ": " + short_[1] + m.group(1));
                }
            }
        }
        assertEquals("[]", missing.toString());
    }

    @Test
    void theLanguagesMatch() throws Exception {
        var en = read("en_us");
        var pt = read("pt_br");
        assertEquals(en.keySet(), pt.keySet());
        for (var k : en.keySet()) assertEquals(BLANK.matcher(en.get(k).getAsString()).results().count(), BLANK.matcher(pt.get(k).getAsString()).results().count(), k);
    }
}
