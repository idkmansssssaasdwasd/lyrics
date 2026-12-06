package dev.lyricsync;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds and parses time-synced lyrics (LRC) for the current track using the free LRCLIB service. */
public final class LyricsManager {
    public static final LyricsManager I = new LyricsManager();

    public enum Status {IDLE, LOADING, READY, NOT_FOUND, ERROR}

    private volatile Status status = Status.IDLE;
    private volatile Lyrics lyrics;
    private final AtomicInteger req = new AtomicInteger();
    private final Map<String, Lyrics> cache = new ConcurrentHashMap<>();
    private final ExecutorService exec = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LyricSync-Lyrics");
        t.setDaemon(true);
        return t;
    });
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(6))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private LyricsManager() {
    }

    public Status status() {
        return status;
    }

    public Lyrics lyrics() {
        return lyrics;
    }

    public void onTrack(PlayerTracker.Track t) {
        load(t, false);
    }

    /** Throw away the cached result and look the current track up again. */
    public void reload() {
        PlayerTracker.Track t = PlayerTracker.I.track();
        if (t != null) {
            load(t, true);
        }
    }

    private void load(PlayerTracker.Track t, boolean force) {
        int id = req.incrementAndGet();
        lyrics = null;
        status = Status.LOADING;
        String key = key(t);
        if (!force) {
            Lyrics cached = cache.get(key);
            if (cached != null) {
                lyrics = cached;
                status = Status.READY;
                return;
            }
        }
        exec.submit(() -> {
            try {
                Lyrics l = fetch(t, id);
                if (id != req.get()) {
                    return;
                }
                if (l == null) {
                    lyrics = null;
                    status = Status.NOT_FOUND;
                } else {
                    cache.put(key, l);
                    lyrics = l;
                    status = Status.READY;
                }
            } catch (Exception e) {
                if (id == req.get()) {
                    status = Status.ERROR;
                    LyricSyncMod.LOGGER.warn("Lyrics lookup failed for {}", t, e);
                }
            }
        });
    }

    private static String key(PlayerTracker.Track t) {
        return (t.artist() + "|" + t.title() + "|" + t.durationMs() / 1000).toLowerCase(Locale.ROOT);
    }

    // ------------------------------------------------------------------ fetching

    private Lyrics fetch(PlayerTracker.Track t, int id) throws Exception {
        String title = cleanTitle(t.title());
        String artist = cleanArtist(t.artist());
        long secs = t.durationMs() / 1000;

        List<String[]> variants = new ArrayList<>();
        variants.add(new String[]{artist, title});
        int dash = title.indexOf(" - ");
        if (dash > 0) { // YouTube style "Artist - Song"
            variants.add(new String[]{title.substring(0, dash).trim(), title.substring(dash + 3).trim()});
        }

        // 1) exact match (fastest)
        for (String[] v : variants) {
            if (id != req.get()) return null;
            String url = "https://lrclib.net/api/get?track_name=" + enc(v[1]) + "&artist_name=" + enc(v[0])
                    + (secs > 0 ? "&duration=" + secs : "");
            JsonElement e = getJson(url);
            if (e != null && e.isJsonObject()) {
                Lyrics l = fromObject(e.getAsJsonObject());
                if (l != null) return l;
            }
        }
        // 2) fielded search
        for (String[] v : variants) {
            if (id != req.get()) return null;
            String url = "https://lrclib.net/api/search?track_name=" + enc(v[1]) + "&artist_name=" + enc(v[0]);
            Lyrics l = best(getJson(url), secs);
            if (l != null) return l;
        }
        // 3) loose search
        if (id != req.get()) return null;
        return best(getJson("https://lrclib.net/api/search?q=" + enc((artist + " " + title).trim())), secs);
    }

    private JsonElement getJson(String url) throws Exception {
        HttpRequest r = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(8))
                .header("User-Agent", "LyricSync/1.0 (Minecraft Fabric mod)")
                .GET().build();
        HttpResponse<String> resp = http.send(r, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (resp.statusCode() == 404) {
            return null;
        }
        if (resp.statusCode() / 100 != 2) {
            throw new IOException("HTTP " + resp.statusCode());
        }
        return JsonParser.parseString(resp.body());
    }

    private static Lyrics best(JsonElement e, long secs) {
        if (e == null || !e.isJsonArray()) return null;
        JsonArray arr = e.getAsJsonArray();
        Lyrics bestL = null;
        double bestDiff = Double.MAX_VALUE;
        for (JsonElement el : arr) {
            if (!el.isJsonObject()) continue;
            JsonObject o = el.getAsJsonObject();
            if (!hasSynced(o)) continue;
            double dur = o.has("duration") && !o.get("duration").isJsonNull() ? o.get("duration").getAsDouble() : 0;
            double diff = secs > 0 && dur > 0 ? Math.abs(dur - secs) : 3;
            if (secs > 0 && dur > 0 && diff > 6) continue;
            Lyrics l = fromObject(o);
            if (l != null && diff < bestDiff) {
                bestDiff = diff;
                bestL = l;
            }
        }
        return bestL;
    }

    private static boolean hasSynced(JsonObject o) {
        return o.has("syncedLyrics") && !o.get("syncedLyrics").isJsonNull()
                && !o.get("syncedLyrics").getAsString().isBlank();
    }

    private static Lyrics fromObject(JsonObject o) {
        if (!hasSynced(o)) return null;
        Lyrics l = parseLrc(o.get("syncedLyrics").getAsString());
        return l.size() > 0 ? l : null;
    }

    // ------------------------------------------------------------------ parsing

    private static final Pattern TAG = Pattern.compile("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]");
    private static final Pattern WORD_TAG = Pattern.compile("<\\d+:\\d+(?:[.:]\\d+)?>");

    static Lyrics parseLrc(String lrc) {
        List<Lyrics.Line> out = new ArrayList<>();
        for (String raw : lrc.split("\\r?\\n")) {
            Matcher m = TAG.matcher(raw);
            List<Long> times = new ArrayList<>();
            int end = 0;
            while (m.find() && m.start() == end) {
                long min = Long.parseLong(m.group(1));
                long sec = Long.parseLong(m.group(2));
                long ms = 0;
                String f = m.group(3);
                if (f != null) {
                    long fv = Long.parseLong(f);
                    ms = f.length() == 1 ? fv * 100 : f.length() == 2 ? fv * 10 : fv;
                }
                times.add(min * 60_000 + sec * 1000 + ms);
                end = m.end();
            }
            if (times.isEmpty()) continue;
            String text = WORD_TAG.matcher(raw.substring(end)).replaceAll("").trim();
            for (long t : times) {
                out.add(new Lyrics.Line(t, text));
            }
        }
        return new Lyrics(out);
    }

    // ------------------------------------------------------------------ cleaning

    static String cleanTitle(String s) {
        s = s.replaceAll("(?i)\\s*[\\(\\[][^\\)\\]]*(official|video|audio|lyrics?|visuali[sz]er|remaster(ed)?|\\bhd\\b|\\bhq\\b|4k|\\bm/?v\\b)[^\\)\\]]*[\\)\\]]", "");
        s = s.replaceAll("(?i)\\s*[\\(\\[]\\s*(feat\\.?|ft\\.?|featuring)[^\\)\\]]*[\\)\\]]", "");
        s = s.replaceAll("(?i)\\s+(feat\\.?|ft\\.?|featuring)\\s.*$", "");
        return s.trim();
    }

    static String cleanArtist(String s) {
        s = s.replaceAll("(?i)\\s*-\\s*topic$", "");
        s = s.replaceAll("(?i)\\s*vevo$", "");
        s = s.replaceAll("(?i)\\s*official$", "");
        return s.trim();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }
}
