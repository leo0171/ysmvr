package com.elfmcys.ysmvr.lab;

import com.google.gson.JsonParser;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Function;

/** Shared strings. The client resolves its current resource pack on every lookup.
 * Desktop and headless checks read the same UTF-8 resources without game classes. */
public final class Texts {
    private Texts() {}
    public static final List<String> LANGUAGES = List.of("zh_cn","zh_tw","en_us","ja_jp","ko_kr",
            "ru_ru","de_de","fr_fr","es_es","lzh","lol_us","en_pt");
    private static volatile Function<String,String> lookup;
    public static void install(Function<String,String> source) {
        lookup = Objects.requireNonNull(source);
    }
    private static final class Bundled {
        static final Map<String,String> DEFAULT = load("zh_cn");
        static final Map<String,String> ENGLISH = load("en_us");
    }
    public static Map<String,String> load(String code) {
        if (!LANGUAGES.contains(code)) throw new IllegalArgumentException("Unsupported locale " + code);
        String path = "/assets/ysmvr/lang/" + code + ".json";
        try (var input = Texts.class.getResourceAsStream(path)) {
            if (input == null) throw new IllegalStateException("Missing resource " + path);
            var entries = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
            Map<String,String> words = new HashMap<>();
            entries.entrySet().forEach(e -> words.put(e.getKey(),e.getValue().getAsString()));
            return Map.copyOf(words);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
    public static void select(String code) {
        var words = load(code);
        install(words::get);
    }
    public static String tr(String key) {
        var source = lookup;
        String value = source == null ? Bundled.DEFAULT.get(key) : source.apply(key);
        if (value == null || value.equals(key)) value = Bundled.ENGLISH.getOrDefault(key,key);
        // Minecraft normalizes numeric printf conversions to %s when loading language files.
        // Keep precision tokens intact until the caller formats the localized value.
        if (value.contains("{.")) return value.replace("{.1f}", "%.1f")
                .replace("{.2f}", "%.2f").replace("{.3f}", "%.3f");
        return value;
    }
}
