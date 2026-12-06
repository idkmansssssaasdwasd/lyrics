package dev.lyricsync;

/** Tiny maths / colour helpers. */
public final class Gfx {
    private Gfx() {
    }

    public static float clamp(float v, float lo, float hi) {
        return v < lo ? lo : Math.min(v, hi);
    }

    public static float ease(float t) {
        t = clamp(t, 0f, 1f);
        float inv = 1f - t;
        return 1f - inv * inv * inv;
    }

    /** rgb + alpha (0..1) -> 0xAARRGGBB */
    public static int argb(int rgb, float alpha) {
        int a = Math.round(clamp(alpha, 0f, 1f) * 255f);
        return (a << 24) | (rgb & 0xFFFFFF);
    }

    public static boolean visible(float alpha) {
        return alpha * 255f >= 4f;
    }

    public static int lerpColor(int a, int b, float t) {
        t = clamp(t, 0f, 1f);
        int r = Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    /** hue 0..1, full saturation, full value */
    public static int hue(float h) {
        h = h - (float) Math.floor(h);
        float x = h * 6f;
        int i = (int) x;
        float f = x - i;
        float q = 1f - f;
        float r, g, b;
        switch (i % 6) {
            case 0 -> { r = 1; g = f; b = 0; }
            case 1 -> { r = q; g = 1; b = 0; }
            case 2 -> { r = 0; g = 1; b = f; }
            case 3 -> { r = 0; g = q; b = 1; }
            case 4 -> { r = f; g = 0; b = 1; }
            default -> { r = 1; g = 0; b = q; }
        }
        // soften a little so rainbow text stays readable
        r = 0.25f + 0.75f * r;
        g = 0.25f + 0.75f * g;
        b = 0.25f + 0.75f * b;
        return (Math.round(r * 255) << 16) | (Math.round(g * 255) << 8) | Math.round(b * 255);
    }

    /** Current highlight colour including the animated styles. */
    public static int highlight(LyricConfig c) {
        double ms = System.nanoTime() / 1e6;
        switch (c.highlightStyle) {
            case RAINBOW:
                return hue((float) ((ms % 4000.0) / 4000.0));
            case PULSE:
                float k = (float) (0.5 + 0.5 * Math.sin(ms / 230.0));
                return lerpColor(c.highlightColor, 0xFFFFFF, 0.55f * k);
            default:
                return c.highlightColor & 0xFFFFFF;
        }
    }

    public static String formatTime(long ms) {
        long s = Math.max(0, ms) / 1000;
        return (s / 60) + ":" + String.format("%02d", s % 60);
    }
}
