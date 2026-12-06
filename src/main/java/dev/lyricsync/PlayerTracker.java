package dev.lyricsync;

import com.google.gson.JsonObject;

import java.util.function.Consumer;

/**
 * Keeps the playback state that the browser extension pushes to us and extrapolates the
 * playback position locally between updates, so lyrics never wait for the next network packet.
 */
public final class PlayerTracker {
    public static final PlayerTracker I = new PlayerTracker();

    public record Track(String title, String artist, String album, long durationMs) {
    }

    private volatile Track track;
    private volatile String src = "";
    private volatile boolean playing;
    private volatile double rate = 1.0;
    private volatile double basePos;          // ms, position at baseWall
    private volatile double baseWall;         // ms, local clock when basePos was valid
    private volatile double lastUpdateWall = -1e12;
    private volatile double trackChangedWall = -1e12;
    private volatile Consumer<Track> listener = t -> {
    };

    private PlayerTracker() {
    }

    private static double now() {
        return System.nanoTime() / 1_000_000.0;
    }

    public void setListener(Consumer<Track> l) {
        this.listener = l;
    }

    public synchronized void update(JsonObject o) {
        String nsrc = str(o, "id");
        String title = str(o, "title");
        if (title.isBlank()) {
            return;
        }
        boolean np = o.has("playing") && !o.get("playing").isJsonNull() && o.get("playing").getAsBoolean();
        double nowMs = now();
        boolean stale = nowMs - lastUpdateWall > 2500;
        boolean sameSrc = nsrc.equals(src);

        // With several tabs open: a playing tab always wins, a paused tab only
        // speaks when nothing else is playing.
        if (!(np || sameSrc || stale || !playing)) {
            return;
        }

        Track nt = new Track(title, str(o, "artist"), str(o, "album"), (long) num(o, "duration", 0));
        Track old = track;
        boolean changed = old == null
                || !old.title().equals(nt.title())
                || !old.artist().equals(nt.artist())
                || Math.abs(old.durationMs() - nt.durationMs()) > 1500;

        double pos = Math.max(0, num(o, "position", 0));
        double r = num(o, "rate", 1.0);
        if (r <= 0) {
            r = 1.0;
        }

        boolean wasLive = playing && !stale;
        if (changed || !sameSrc || !wasLive || !np) {
            basePos = pos; // hard snap
        } else {
            double predicted = basePos + (nowMs - baseWall) * rate;
            double err = pos - predicted;
            // big error = seek -> snap, tiny error = network jitter -> glide
            basePos = Math.abs(err) > 120 ? pos : predicted + err * 0.4;
        }
        baseWall = nowMs;
        playing = np;
        rate = r;
        src = nsrc;
        lastUpdateWall = nowMs;

        if (changed) {
            track = nt;
            trackChangedWall = nowMs;
            listener.accept(nt);
        }
    }

    /** Current playback position in ms (extrapolated). */
    public double positionMs() {
        if (!playing) {
            return basePos;
        }
        double p = basePos + (now() - baseWall) * rate;
        Track t = track;
        if (t != null && t.durationMs() > 0 && p > t.durationMs()) {
            p = t.durationMs();
        }
        return p;
    }

    /** true while the extension keeps talking to us. */
    public boolean active() {
        return track != null && now() - lastUpdateWall < 3000;
    }

    public boolean isPlaying() {
        return playing && active();
    }

    public Track track() {
        return track;
    }

    public double sinceTrackChangeMs() {
        return now() - trackChangedWall;
    }

    private static String str(JsonObject o, String k) {
        return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsString() : "";
    }

    private static double num(JsonObject o, String k, double d) {
        try {
            return o.has(k) && !o.get(k).isJsonNull() ? o.get(k).getAsDouble() : d;
        } catch (Exception e) {
            return d;
        }
    }
}
