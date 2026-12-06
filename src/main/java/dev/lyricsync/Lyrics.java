package dev.lyricsync;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** One song's time-synced lyrics. */
public final class Lyrics {
    public record Line(long timeMs, String text) {
    }

    private final List<Line> lines;

    public Lyrics(List<Line> lines) {
        List<Line> copy = new ArrayList<>(lines);
        copy.sort(Comparator.comparingLong(Line::timeMs));
        this.lines = copy;
    }

    public int size() {
        return lines.size();
    }

    public Line get(int i) {
        return lines.get(i);
    }

    /** Index of the line that is current at posMs, or -1 before the first line. */
    public int indexAt(long posMs) {
        int lo = 0, hi = lines.size() - 1, ans = -1;
        while (lo <= hi) {
            int mid = (lo + hi) >>> 1;
            if (lines.get(mid).timeMs() <= posMs) {
                ans = mid;
                lo = mid + 1;
            } else {
                hi = mid - 1;
            }
        }
        return ans;
    }

    /** 0..1 progress through the given line, used for the karaoke wipe. */
    public float progress(int idx, long posMs) {
        if (idx < 0 || idx >= lines.size()) {
            return 0f;
        }
        Line l = lines.get(idx);
        long next = idx + 1 < lines.size() ? lines.get(idx + 1).timeMs() : l.timeMs() + 6000;
        long span = Math.min(next - l.timeMs(), 120L * Math.max(1, l.text().length()) + 1200);
        span = Math.max(span, 300);
        return Gfx.clamp((posMs - l.timeMs()) / (float) span, 0f, 1f);
    }
}
