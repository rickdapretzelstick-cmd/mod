package dev.rick.jjk.core;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Display-name overrides. An optional {@code assets/jjk/display_names.json} in the jar maps a shown name to the one to
 * show instead ({@code {"Twofold Kick": "Double Kick", ...}}); every move, title and description shown passes through
 * {@link #of}. The regular jar ships none (names as written); the clean build ({@code ./gradlew cleanJar}) adds the
 * simplified set from {@code src/clean/resources}.
 */
public final class Names {
    private static volatile Map<String, String> map;

    private Names() {}

    private static Map<String, String> map() {
        Map<String, String> cached = map;
        if (cached != null) return cached;
        Map<String, String> m = new LinkedHashMap<>();
        try (InputStream in = Names.class.getResourceAsStream("/assets/jjk/display_names.json")) {
            if (in != null) {
                JsonObject o = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                // Longest first, so a name that contains another is replaced whole.
                o.entrySet().stream().sorted((a, b) -> b.getKey().length() - a.getKey().length())
                        .forEach(e -> m.put(e.getKey(), e.getValue().getAsString()));
            }
        } catch (Exception ignored) {
        }
        map = m;
        return m;
    }

    /** {@code text} with every overridden name replaced (unchanged when there are no overrides). */
    public static String of(String text) {
        Map<String, String> m = map();
        if (m.isEmpty() || text == null) return text;
        String out = text;
        for (Map.Entry<String, String> e : m.entrySet()) out = out.replace(e.getKey(), e.getValue());
        return out;
    }
}
