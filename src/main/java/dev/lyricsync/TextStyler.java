package dev.lyricsync;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.text.Text;
import net.minecraft.text.TextCodecs;

import java.util.HashMap;
import java.util.Map;

/**
 * Builds Text in the chosen font / bold / italic / underline. It goes through the same JSON format
 * as /tellraw, which keeps this independent of internal Style API details.
 */
public final class TextStyler {
    private static final Map<String, Text> CACHE = new HashMap<>();
    private static int cacheVersion = -1;

    private TextStyler() {
    }

    /** Styled text without a colour (the colour is supplied when drawing). */
    public static Text style(String s) {
        LyricConfig c = LyricConfig.get();
        if (cacheVersion != LyricConfig.version() || CACHE.size() > 300) {
            CACHE.clear();
            cacheVersion = LyricConfig.version();
        }
        Text cached = CACHE.get(s);
        if (cached == null) {
            cached = build(s, c, -1);
            CACHE.put(s, cached);
        }
        return cached;
    }

    /** Styled text with an explicit RGB colour (used by the in-world lyrics). */
    public static Text colored(String s, int rgb) {
        return build(s, LyricConfig.get(), rgb & 0xFFFFFF);
    }

    private static Text build(String s, LyricConfig c, int rgb) {
        JsonObject o = new JsonObject();
        o.addProperty("text", s);
        if (c.fontStyle != LyricConfig.FontStyle.DEFAULT) {
            o.addProperty("font", c.fontStyle.id);
        }
        if (c.bold) o.addProperty("bold", true);
        if (c.italic) o.addProperty("italic", true);
        if (c.underline) o.addProperty("underlined", true);
        if (rgb >= 0) o.addProperty("color", String.format("#%06X", rgb));
        try {
            return TextCodecs.CODEC.parse(JsonOps.INSTANCE, o).result().orElseGet(() -> Text.literal(s));
        } catch (Exception e) {
            return Text.literal(s);
        }
    }
}
