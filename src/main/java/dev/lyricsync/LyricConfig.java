package dev.lyricsync;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** All user settings. Saved as config/lyricsync.json. */
public final class LyricConfig {

    public enum FontStyle {
        DEFAULT("minecraft:default", "Default"),
        UNIFORM("minecraft:uniform", "Clean (Uniform)"),
        ENCHANTING("minecraft:alt", "Enchanting Table"),
        ILLAGER("minecraft:illageralt", "Illager Runes");

        public final String id;
        public final String label;

        FontStyle(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    public enum HighlightStyle {
        SOLID("Solid"), RAINBOW("Rainbow"), PULSE("Pulse");

        public final String label;

        HighlightStyle(String label) {
            this.label = label;
        }
    }

    public enum WorldMode {
        ABOVE_HEAD("Above your head"), IN_FRONT("In front of you"), PINNED("Pinned in the world");

        public final String label;

        WorldMode(String label) {
            this.label = label;
        }
    }

    public enum Transition {
        NONE("None"), FADE("Fade"), SLIDE("Slide"), FADE_SLIDE("Fade + Slide");

        public final String label;

        Transition(String label) {
            this.label = label;
        }
    }

    // ---- general ----
    public boolean enabled = true;
    public int port = 41327;
    public boolean hideWhenPaused = true;
    public boolean songToast = true;

    // ---- HUD layout ----
    public float scale = 1.5f;
    public float otherScale = 0.8f;
    public float xPercent = 0.5f;
    public float yPercent = 0.80f;
    public float opacity = 1.0f;
    public int linesBefore = 1;
    public int linesAfter = 1;
    public boolean background = true;
    public float backgroundOpacity = 0.45f;

    // ---- style ----
    public FontStyle fontStyle = FontStyle.DEFAULT;
    public boolean bold = false;
    public boolean italic = false;
    public boolean underline = false;
    public boolean shadow = true;
    public int textColor = 0xFFFFFF;
    public int highlightColor = 0x55FFAA;
    public int dimColor = 0x9A9AAA;
    public HighlightStyle highlightStyle = HighlightStyle.SOLID;

    // ---- animation ----
    public Transition transition = Transition.FADE_SLIDE;
    public int transitionMs = 250;

    // ---- karaoke ----
    public boolean karaoke = true;
    public boolean karaokeWipe = true;
    public boolean karaokeProgressBar = true;
    public boolean karaokeSongInfo = true;

    // ---- world lyrics (shown only while karaoke is on) ----
    public boolean worldLyrics = true;
    public WorldMode worldMode = WorldMode.ABOVE_HEAD;
    public float worldDistance = 3.5f;
    public float worldHeight = 0.6f;
    public float worldScale = 1.5f;
    public boolean worldNextLine = true;

    // ---- sync ----
    /** Positive = lyrics appear earlier. Use it to compensate for Bluetooth / audio latency. */
    public int syncOffsetMs = 0;

    // ------------------------------------------------------------------

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static LyricConfig instance = new LyricConfig();
    private static int version = 0;
    private static boolean dirty = false;

    private static Path file() {
        return FabricLoader.getInstance().getConfigDir().resolve("lyricsync.json");
    }

    public static LyricConfig get() {
        return instance;
    }

    /** Changes every time a setting changes; used to invalidate caches. */
    public static int version() {
        return version;
    }

    public static void touch() {
        version++;
        dirty = true;
    }

    public static void reset() {
        int port = instance.port;
        instance = new LyricConfig();
        instance.port = port;
        touch();
    }

    public static void load() {
        try {
            Path f = file();
            if (Files.exists(f)) {
                LyricConfig loaded = GSON.fromJson(Files.readString(f, StandardCharsets.UTF_8), LyricConfig.class);
                if (loaded != null) {
                    instance = loaded;
                    sanitize(instance);
                }
            } else {
                save();
            }
        } catch (Exception e) {
            LyricSyncMod.LOGGER.warn("Could not read lyricsync.json, using defaults", e);
        }
        version++;
    }

    public static void save() {
        try {
            Files.writeString(file(), GSON.toJson(instance), StandardCharsets.UTF_8);
            dirty = false;
        } catch (Exception e) {
            LyricSyncMod.LOGGER.warn("Could not save lyricsync.json", e);
        }
    }

    public static void saveIfDirty() {
        if (dirty) {
            save();
        }
    }

    private static void sanitize(LyricConfig c) {
        if (c.fontStyle == null) c.fontStyle = FontStyle.DEFAULT;
        if (c.highlightStyle == null) c.highlightStyle = HighlightStyle.SOLID;
        if (c.worldMode == null) c.worldMode = WorldMode.ABOVE_HEAD;
        if (c.transition == null) c.transition = Transition.FADE_SLIDE;
        if (c.port < 1024 || c.port > 65535) c.port = 41327;
        c.scale = Gfx.clamp(c.scale, 0.5f, 3f);
        c.linesBefore = Math.max(0, Math.min(3, c.linesBefore));
        c.linesAfter = Math.max(0, Math.min(3, c.linesAfter));
    }
}
