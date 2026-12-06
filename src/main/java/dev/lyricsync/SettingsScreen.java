package dev.lyricsync;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import java.util.function.Supplier;

/** The settings menu (opens with Right Shift). */
public final class SettingsScreen extends Screen {
    private static final String[] TABS = {"Display", "Style", "Karaoke", "World", "Sync"};
    private static final int ROW = 23;

    private static int tab = 0;
    private static int colorTarget = 0;

    private final long opened = System.nanoTime();
    private int px, py, pw, ph, colW, contentY;

    public SettingsScreen() {
        super(Text.literal("LyricSync"));
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        LyricConfig c = LyricConfig.get();
        pw = Math.min(width - 12, 410);
        colW = (pw - 40) / 2;
        ph = 238;
        py = Math.max(4, (height - ph) / 2);
        px = (width - pw) / 2;
        contentY = py + 92;

        int tw = (pw - 20) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            final int idx = i;
            Text label = i == tab
                    ? Text.literal(TABS[i]).formatted(Formatting.BOLD, Formatting.GOLD)
                    : Text.literal(TABS[i]);
            addDrawableChild(ButtonWidget.builder(label, b -> {
                tab = idx;
                clearAndInit();
            }).dimensions(px + 10 + i * tw, py + 22, tw - 2, 18).build());
        }

        switch (tab) {
            case 0 -> buildDisplay(c);
            case 1 -> buildStyle(c);
            case 2 -> buildKaraoke(c);
            case 3 -> buildWorld(c);
            default -> buildSync(c);
        }

        addDrawableChild(ButtonWidget.builder(Text.literal("Done"), b -> close())
                .dimensions(px + pw / 2 - 50, py + ph - 28, 100, 20).build());
    }

    private void buildDisplay(LyricConfig c) {
        toggle(0, 0, "Lyrics", () -> c.enabled, v -> c.enabled = v);
        slider(0, 1, "Size", 0.5, 3.0, 0.05, c.scale, v -> c.scale = (float) v, v -> String.format("%.2fx", v));
        slider(0, 2, "Position X", 0, 100, 1, c.xPercent * 100, v -> c.xPercent = (float) v / 100f, v -> (int) v + "%");
        slider(0, 3, "Position Y", 0, 100, 1, c.yPercent * 100, v -> c.yPercent = (float) v / 100f, v -> (int) v + "%");
        slider(0, 4, "Opacity", 10, 100, 1, c.opacity * 100, v -> c.opacity = (float) v / 100f, v -> (int) v + "%");

        slider(1, 0, "Lines before", 0, 3, 1, c.linesBefore, v -> c.linesBefore = (int) v, v -> String.valueOf((int) v));
        slider(1, 1, "Lines after", 0, 3, 1, c.linesAfter, v -> c.linesAfter = (int) v, v -> String.valueOf((int) v));
        toggle(1, 2, "Background", () -> c.background, v -> c.background = v);
        slider(1, 3, "Background dim", 0, 100, 1, c.backgroundOpacity * 100, v -> c.backgroundOpacity = (float) v / 100f, v -> (int) v + "%");
        toggle(1, 4, "Song popup", () -> c.songToast, v -> c.songToast = v);
    }

    private void buildStyle(LyricConfig c) {
        cycle(0, 0, "Font", LyricConfig.FontStyle.values(), () -> c.fontStyle, v -> c.fontStyle = v, v -> v.label);
        toggle(0, 1, "Bold", () -> c.bold, v -> c.bold = v);
        toggle(0, 2, "Italic", () -> c.italic, v -> c.italic = v);
        toggle(0, 3, "Underline", () -> c.underline, v -> c.underline = v);
        toggle(0, 4, "Text shadow", () -> c.shadow, v -> c.shadow = v);

        String[] names = {"Text colour", "Highlight colour", "Other lines colour"};
        addDrawableChild(ButtonWidget.builder(Text.literal("Editing: " + names[colorTarget]), b -> {
            colorTarget = (colorTarget + 1) % 3;
            clearAndInit();
        }).dimensions(cx(1), ry(0), colW, 20).build());
        channel(1, 1, "Red", 16);
        channel(1, 2, "Green", 8);
        channel(1, 3, "Blue", 0);
        cycle(1, 4, "Highlight", LyricConfig.HighlightStyle.values(), () -> c.highlightStyle, v -> c.highlightStyle = v, v -> v.label);
    }

    private void buildKaraoke(LyricConfig c) {
        toggle(0, 0, "Karaoke bar", () -> c.karaoke, v -> c.karaoke = v);
        toggle(0, 1, "Sing-along wipe", () -> c.karaokeWipe, v -> c.karaokeWipe = v);
        toggle(0, 2, "Progress bar", () -> c.karaokeProgressBar, v -> c.karaokeProgressBar = v);
        toggle(0, 3, "Song info", () -> c.karaokeSongInfo, v -> c.karaokeSongInfo = v);
        slider(0, 4, "Other lines size", 40, 100, 1, c.otherScale * 100, v -> c.otherScale = (float) v / 100f, v -> (int) v + "%");

        cycle(1, 0, "Line change", LyricConfig.Transition.values(), () -> c.transition, v -> c.transition = v, v -> v.label);
        slider(1, 1, "Change speed", 0, 800, 10, c.transitionMs, v -> c.transitionMs = (int) v, v -> (int) v + " ms");
    }

    private void buildWorld(LyricConfig c) {
        toggle(0, 0, "Lyrics in world", () -> c.worldLyrics, v -> c.worldLyrics = v);
        cycle(0, 1, "Placement", LyricConfig.WorldMode.values(), () -> c.worldMode, v -> c.worldMode = v, v -> v.label);
        slider(0, 2, "Distance", 1.5, 8, 0.1, c.worldDistance, v -> c.worldDistance = (float) v, v -> String.format("%.1f blocks", v));
        slider(0, 3, "Height", -1, 2.5, 0.05, c.worldHeight, v -> c.worldHeight = (float) v, v -> String.format("%+.2f", v));
        slider(0, 4, "Text size", 0.5, 4, 0.1, c.worldScale, v -> c.worldScale = (float) v, v -> String.format("%.1fx", v));

        addDrawableChild(ButtonWidget.builder(Text.literal("Pin here (Pinned mode)"), b -> WorldLyrics.requestRepin())
                .dimensions(cx(1), ry(0), colW, 20).build());
        toggle(1, 1, "Next line in world", () -> c.worldNextLine, v -> c.worldNextLine = v);
    }

    private void buildSync(LyricConfig c) {
        slider(0, 0, "Lyric offset", -2000, 2000, 10, c.syncOffsetMs, v -> c.syncOffsetMs = (int) v, v -> String.format("%+d ms", (int) v));
        int half = (colW - 4) / 2;
        addDrawableChild(ButtonWidget.builder(Text.literal("-50 ms"), b -> {
            c.syncOffsetMs = Math.max(-2000, c.syncOffsetMs - 50);
            LyricConfig.touch();
            clearAndInit();
        }).dimensions(cx(0), ry(1), half, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("+50 ms"), b -> {
            c.syncOffsetMs = Math.min(2000, c.syncOffsetMs + 50);
            LyricConfig.touch();
            clearAndInit();
        }).dimensions(cx(0) + half + 4, ry(1), half, 20).build());
        toggle(0, 2, "Hide when paused", () -> c.hideWhenPaused, v -> c.hideWhenPaused = v);

        addDrawableChild(ButtonWidget.builder(Text.literal("Search lyrics again"), b -> LyricsManager.I.reload())
                .dimensions(cx(1), ry(0), colW, 20).build());
        addDrawableChild(ButtonWidget.builder(Text.literal("Reset all settings"), b -> {
            LyricConfig.reset();
            clearAndInit();
        }).dimensions(cx(1), ry(1), colW, 20).build());
    }

    // ------------------------------------------------------------------ widget helpers

    private int cx(int col) {
        return px + 14 + col * (colW + 12);
    }

    private int ry(int row) {
        return contentY + row * ROW;
    }

    private static Text toggleText(String label, boolean on) {
        return Text.literal(label + ": ")
                .append(Text.literal(on ? "ON" : "OFF").formatted(on ? Formatting.GREEN : Formatting.RED));
    }

    private void toggle(int col, int row, String label, BooleanSupplier get, Consumer<Boolean> set) {
        addDrawableChild(ButtonWidget.builder(toggleText(label, get.getAsBoolean()), b -> {
            boolean v = !get.getAsBoolean();
            set.accept(v);
            LyricConfig.touch();
            b.setMessage(toggleText(label, v));
        }).dimensions(cx(col), ry(row), colW, 20).build());
    }

    private <E extends Enum<E>> void cycle(int col, int row, String label, E[] values, Supplier<E> get,
                                           Consumer<E> set, Function<E, String> name) {
        addDrawableChild(ButtonWidget.builder(Text.literal(label + ": " + name.apply(get.get())), b -> {
            E next = values[(get.get().ordinal() + 1) % values.length];
            set.accept(next);
            LyricConfig.touch();
            b.setMessage(Text.literal(label + ": " + name.apply(next)));
        }).dimensions(cx(col), ry(row), colW, 20).build());
    }

    private void slider(int col, int row, String label, double min, double max, double step, double cur,
                        DoubleConsumer set, DoubleFunction<String> fmt) {
        addDrawableChild(new LSlider(cx(col), ry(row), colW, 20, label, min, max, step, cur, set, fmt));
    }

    private int getColor() {
        LyricConfig c = LyricConfig.get();
        return colorTarget == 0 ? c.textColor : colorTarget == 1 ? c.highlightColor : c.dimColor;
    }

    private void setColor(int v) {
        LyricConfig c = LyricConfig.get();
        v &= 0xFFFFFF;
        if (colorTarget == 0) c.textColor = v;
        else if (colorTarget == 1) c.highlightColor = v;
        else c.dimColor = v;
    }

    private void channel(int col, int row, String label, int shift) {
        slider(col, row, label, 0, 255, 1, (getColor() >> shift) & 255,
                v -> setColor((getColor() & ~(255 << shift)) | ((int) v << shift)),
                v -> String.valueOf((int) v));
    }

    @Override
    public boolean shouldPause() {
        return false;
    }

    @Override
    public void removed() {
        LyricConfig.save();
    }

    // ------------------------------------------------------------------ drawing

    private float openAnim() {
        return Gfx.ease((float) ((System.nanoTime() - opened) / 280e6));
    }

    /** Replaces the vanilla blurred background with our own panel. */
    @Override
    public void renderBackground(DrawContext ctx, int mx, int my, float delta) {
        float t = openAnim();
        LyricConfig c = LyricConfig.get();
        int accent = c.highlightColor & 0xFFFFFF;
        ctx.fillGradient(0, 0, width, height, Gfx.argb(0x0B0616, 0.70f * t), Gfx.argb(0x000000, 0.85f * t));
        ctx.fill(px, py, px + pw, py + ph, Gfx.argb(0x120D1C, 0.94f * t));
        int edge = Gfx.argb(accent, 0.85f * t);
        ctx.fill(px, py, px + pw, py + 1, edge);
        ctx.fill(px, py + ph - 1, px + pw, py + ph, edge);
        ctx.fill(px, py, px + 1, py + ph, edge);
        ctx.fill(px + pw - 1, py, px + pw, py + ph, edge);
        // accent bar that sweeps in when the menu opens
        ctx.fill(px + 1, py + 1, px + 1 + (int) ((pw - 2) * t), py + 3, Gfx.argb(Gfx.highlight(c), 0.95f));
    }

    @Override
    public void render(DrawContext ctx, int mx, int my, float delta) {
        super.render(ctx, mx, my, delta); // background (ours) + widgets

        LyricConfig c = LyricConfig.get();
        PlayerTracker pt = PlayerTracker.I;
        int accent = Gfx.highlight(c);
        float t = openAnim();

        // title
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(px + 14, py + 7);
        m.scale(1.0f, 1.0f);
        ctx.drawText(textRenderer, "♪ LyricSync", 0, 0, Gfx.argb(accent, t), true);
        m.popMatrix();

        boolean on = pt.active();
        String st = on ? "● Browser connected" : "● Waiting for browser";
        ctx.drawText(textRenderer, st, px + pw - 14 - textRenderer.getWidth(st), py + 7,
                on ? 0xFF55FF77 : 0xFFFF6666, true);

        // now playing card
        int cx1 = px + 10, cy1 = py + 44, cx2 = px + pw - 10, cy2 = py + 86;
        ctx.fill(cx1, cy1, cx2, cy2, Gfx.argb(0x000000, 0.35f * t));
        ctx.fill(cx1, cy1, cx1 + 2, cy2, Gfx.argb(accent, 0.9f * t));
        int innerW = cx2 - cx1 - 16;

        PlayerTracker.Track tr = pt.track();
        if (tr == null) {
            ctx.drawText(textRenderer, "Nothing playing yet", cx1 + 8, cy1 + 8, 0xFFFFFFFF, true);
            ctx.drawText(textRenderer, textRenderer.trimToWidth("Install the LyricSync Bridge extension, then play a song.", innerW),
                    cx1 + 8, cy1 + 22, 0xFF9A9AAA, false);
            return;
        }

        String head = tr.title() + (tr.artist().isEmpty() ? "" : "  -  " + tr.artist());
        ctx.drawText(textRenderer, textRenderer.trimToWidth(head, innerW), cx1 + 8, cy1 + 5, 0xFFFFFFFF, true);

        // current lyric preview
        Lyrics ly = LyricsManager.I.lyrics();
        String line;
        if (ly != null) {
            int idx = ly.indexAt((long) (pt.positionMs() + c.syncOffsetMs));
            line = idx < 0 ? "♪" : ly.get(idx).text();
            if (line.isEmpty()) line = "♪";
        } else {
            line = switch (LyricsManager.I.status()) {
                case LOADING -> "Searching lyrics...";
                case NOT_FOUND -> "No synced lyrics found";
                case ERROR -> "Lyrics lookup failed";
                default -> "";
            };
        }
        ctx.drawText(textRenderer, textRenderer.trimToWidth(line, innerW - 70), cx1 + 8, cy1 + 17,
                Gfx.argb(accent, 1f), true);

        // progress bar
        long dur = Math.max(1, tr.durationMs());
        long pos = (long) pt.positionMs();
        int bx1 = cx1 + 8, bx2 = cx2 - 8, by = cy2 - 9;
        ctx.fill(bx1, by, bx2, by + 3, Gfx.argb(0xFFFFFF, 0.18f));
        int fillTo = bx1 + (int) ((bx2 - bx1) * Gfx.clamp(pos / (float) dur, 0f, 1f));
        ctx.fill(bx1, by, fillTo, by + 3, Gfx.argb(accent, 1f));
        ctx.fill(fillTo - 1, by - 1, fillTo + 2, by + 4, 0xFFFFFFFF);
        String time = Gfx.formatTime(pos) + " / " + Gfx.formatTime(dur);
        ctx.drawText(textRenderer, time, bx2 - textRenderer.getWidth(time), cy1 + 17, 0xFF9A9AAA, false);

        // colour swatch while editing colours
        if (tab == 1) {
            int sx = cx(1) + colW - 14;
            ctx.fill(sx - 1, ry(0) + 3, sx + 13, ry(0) + 17, 0xFFFFFFFF);
            ctx.fill(sx, ry(0) + 4, sx + 12, ry(0) + 16, 0xFF000000 | getColor());
        }
    }

    // ------------------------------------------------------------------ slider widget

    private static final class LSlider extends SliderWidget {
        private final String label;
        private final double min, max, step;
        private final DoubleConsumer setter;
        private final DoubleFunction<String> fmt;

        LSlider(int x, int y, int w, int h, String label, double min, double max, double step, double cur,
                DoubleConsumer setter, DoubleFunction<String> fmt) {
            super(x, y, w, h, Text.empty(), (clampTo(cur, min, max) - min) / (max - min));
            this.label = label;
            this.min = min;
            this.max = max;
            this.step = step;
            this.setter = setter;
            this.fmt = fmt;
            updateMessage();
        }

        private static double clampTo(double v, double lo, double hi) {
            return Math.max(lo, Math.min(hi, v));
        }

        private double current() {
            double v = min + value * (max - min);
            if (step > 0) {
                v = Math.round(v / step) * step;
            }
            return clampTo(v, min, max);
        }

        @Override
        protected void updateMessage() {
            if (label == null) {
                return;
            }
            setMessage(Text.literal(label + ": " + fmt.apply(current())));
        }

        @Override
        protected void applyValue() {
            setter.accept(current());
            value = (current() - min) / (max - min);
            LyricConfig.touch();
        }
    }
}
