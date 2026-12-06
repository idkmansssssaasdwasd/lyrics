package dev.lyricsync;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.text.Text;

import java.util.ArrayList;
import java.util.List;

/** Draws the lyrics (and the karaoke bar) on the HUD. */
public final class LyricsHud implements HudElement {

    private record Item(String text, float scale, boolean current, float cy) {
    }

    private int lastIdx = -2;
    private double lastChange;
    private Lyrics lastLyrics;

    @Override
    public void render(DrawContext ctx, RenderTickCounter tickCounter) {
        MinecraftClient mc = MinecraftClient.getInstance();
        LyricConfig c = LyricConfig.get();
        PlayerTracker pt = PlayerTracker.I;
        if (!c.enabled || mc.player == null || mc.options.hudHidden || !pt.active()) {
            return;
        }
        if (c.hideWhenPaused && !pt.isPlaying()) {
            return;
        }
        PlayerTracker.Track track = pt.track();
        if (track == null) {
            return;
        }

        TextRenderer tr = mc.textRenderer;
        int sw = mc.getWindow().getScaledWidth();
        int sh = mc.getWindow().getScaledHeight();
        double now = System.nanoTime() / 1e6;
        double since = pt.sinceTrackChangeMs();

        if (c.songToast && since < 4500) {
            drawToast(ctx, tr, c, track, sw, since);
        }

        LyricsManager lm = LyricsManager.I;
        Lyrics ly = lm.lyrics();
        float cx = sw * c.xPercent;
        float cy = sh * c.yPercent;

        if (ly == null) {
            LyricsManager.Status st = lm.status();
            if (since < 7000 && st != LyricsManager.Status.IDLE) {
                String msg = switch (st) {
                    case LOADING -> "Searching lyrics...";
                    case NOT_FOUND -> "No synced lyrics found for this song";
                    case ERROR -> "Lyrics lookup failed";
                    default -> "";
                };
                drawLine(ctx, tr, c, msg, cx, cy, 1f, 0.75f * c.opacity, c.dimColor, -1f, c.dimColor);
            }
            return;
        }

        long pos = (long) (pt.positionMs() + c.syncOffsetMs);
        int idx = ly.indexAt(pos);
        if (ly != lastLyrics) {
            lastLyrics = ly;
            lastIdx = -2;
        }
        if (idx != lastIdx) {
            lastIdx = idx;
            lastChange = now;
        }

        // transition progress for the current line
        float e = 1f;
        if (c.transition != LyricConfig.Transition.NONE && c.transitionMs > 0) {
            e = Gfx.ease((float) ((now - lastChange) / c.transitionMs));
        }
        float fade = (c.transition == LyricConfig.Transition.FADE || c.transition == LyricConfig.Transition.FADE_SLIDE) ? e : 1f;
        float slide = (c.transition == LyricConfig.Transition.SLIDE || c.transition == LyricConfig.Transition.FADE_SLIDE)
                ? (1f - e) * 10f * c.scale : 0f;

        // ---- layout ----
        float s = c.scale;
        float os = s * c.otherScale;
        float curH = 9f * s;
        float othH = 9f * os;
        float gap = 4f * s;

        List<Item> items = new ArrayList<>();
        for (int k = c.linesBefore; k >= 1; k--) {
            int i = idx - k;
            if (i < 0 || i >= ly.size()) continue;
            String t = ly.get(i).text();
            if (t.isEmpty()) continue;
            float y = cy - (curH / 2f + gap + othH * (k - 0.5f) + gap * (k - 1));
            items.add(new Item(t, os, false, y));
        }
        String curText = idx < 0 ? "♪" : ly.get(idx).text();
        if (curText.isEmpty()) curText = "♪";
        items.add(new Item(curText, s, true, cy + slide));
        for (int k = 1; k <= c.linesAfter; k++) {
            int i = idx + k;
            if (i < 0 || i >= ly.size()) continue;
            String t = ly.get(i).text();
            if (t.isEmpty()) continue;
            float y = cy + (curH / 2f + gap + othH * (k - 0.5f) + gap * (k - 1));
            items.add(new Item(t, os, false, y));
        }

        float maxW = 0f, top = Float.MAX_VALUE, bottom = -Float.MAX_VALUE;
        for (Item it : items) {
            maxW = Math.max(maxW, tr.getWidth(TextStyler.style(it.text())) * it.scale());
            top = Math.min(top, it.cy() - 4.5f * it.scale());
            bottom = Math.max(bottom, it.cy() + 4.5f * it.scale());
        }

        boolean info = c.karaoke && c.karaokeSongInfo;
        boolean bar = c.karaoke && c.karaokeProgressBar;
        float pad = 6f * Math.max(0.8f, s * 0.7f);
        float topExtra = info ? 11f : 0f;
        float botExtra = bar ? 7f : 0f;
        float left = cx - maxW / 2f - pad;
        float right = cx + maxW / 2f + pad;
        float boxTop = top - pad - topExtra;
        float boxBottom = bottom + pad + botExtra;
        int hl = Gfx.highlight(c);

        if (c.background) {
            ctx.fill((int) left, (int) boxTop, (int) right, (int) boxBottom, Gfx.argb(0x000000, c.backgroundOpacity * c.opacity));
            if (c.karaoke) {
                ctx.fill((int) left, (int) boxTop, (int) right, (int) boxTop + 1, Gfx.argb(hl, 0.9f * c.opacity));
            }
        }

        // ---- text ----
        for (Item it : items) {
            if (it.current()) {
                int base = c.karaoke ? c.textColor : c.textColor;
                if (c.karaoke && c.karaokeWipe && idx >= 0) {
                    drawLine(ctx, tr, c, it.text(), cx, it.cy(), it.scale(), c.opacity * fade, base,
                            ly.progress(idx, pos), hl);
                } else if (c.karaoke) {
                    drawLine(ctx, tr, c, it.text(), cx, it.cy(), it.scale(), c.opacity * fade, hl, -1f, hl);
                } else {
                    drawLine(ctx, tr, c, it.text(), cx, it.cy(), it.scale(), c.opacity * fade, base, -1f, hl);
                }
            } else {
                drawLine(ctx, tr, c, it.text(), cx, it.cy(), it.scale(), c.opacity * 0.7f, c.dimColor, -1f, hl);
            }
        }

        if (info) {
            String line = track.title() + (track.artist().isEmpty() ? "" : "  -  " + track.artist());
            drawLine(ctx, tr, c, line, cx, boxTop + 6f, 0.7f, 0.8f * c.opacity, c.dimColor, -1f, hl);
        }
        if (bar) {
            float bx1 = left + 4f, bx2 = right - 4f;
            int by = (int) (boxBottom - 5f);
            ctx.fill((int) bx1, by, (int) bx2, by + 2, Gfx.argb(0xFFFFFF, 0.2f * c.opacity));
            float lineP = idx < 0 ? 0f : ly.progress(idx, pos);
            ctx.fill((int) bx1, by, (int) (bx1 + (bx2 - bx1) * lineP), by + 2, Gfx.argb(hl, 0.95f * c.opacity));
        }
    }

    private void drawToast(DrawContext ctx, TextRenderer tr, LyricConfig c, PlayerTracker.Track track, int sw, double since) {
        float a = since < 300 ? (float) (since / 300.0) : since > 3900 ? (float) ((4500 - since) / 600.0) : 1f;
        a = Gfx.clamp(a, 0f, 1f) * c.opacity;
        String title = "♪ " + track.title();
        float w = Math.max(tr.getWidth(TextStyler.style(title)), tr.getWidth(TextStyler.style(track.artist()))) + 16;
        int x1 = (int) (sw / 2f - w / 2f), x2 = (int) (sw / 2f + w / 2f);
        ctx.fill(x1, 10, x2, 38, Gfx.argb(0x000000, 0.5f * a));
        ctx.fill(x1, 10, x1 + 2, 38, Gfx.argb(Gfx.highlight(c), 0.95f * a));
        drawLine(ctx, tr, c, title, sw / 2f, 19f, 1f, a, c.textColor, -1f, c.highlightColor);
        if (!track.artist().isEmpty()) {
            drawLine(ctx, tr, c, track.artist(), sw / 2f, 30f, 0.8f, 0.85f * a, c.dimColor, -1f, c.highlightColor);
        }
    }

    /**
     * Draws one centred line. progress &lt; 0: whole line in {@code color}. Otherwise the first part
     * (karaoke wipe) is drawn in {@code hlColor} and the rest in {@code color}.
     */
    private void drawLine(DrawContext ctx, TextRenderer tr, LyricConfig c, String text, float cx, float cy,
                          float scale, float alpha, int color, float progress, int hlColor) {
        if (text.isEmpty() || !Gfx.visible(alpha)) {
            return;
        }
        Text full = TextStyler.style(text);
        int w = tr.getWidth(full);
        var m = ctx.getMatrices();
        m.pushMatrix();
        m.translate(cx, cy);
        m.scale(scale, scale);
        int x = -w / 2;
        int y = -4;
        if (progress < 0f) {
            ctx.drawText(tr, full, x, y, Gfx.argb(color, alpha), c.shadow);
        } else {
            int n = Math.max(0, Math.min(text.length(), Math.round(text.length() * progress)));
            String a = text.substring(0, n);
            String b = text.substring(n);
            int wa = 0;
            if (!a.isEmpty()) {
                Text ta = TextStyler.style(a);
                wa = tr.getWidth(ta);
                ctx.drawText(tr, ta, x, y, Gfx.argb(hlColor, alpha), c.shadow);
            }
            if (!b.isEmpty()) {
                ctx.drawText(tr, TextStyler.style(b), x + wa, y, Gfx.argb(color, alpha), c.shadow);
            }
        }
        m.popMatrix();
    }
}
