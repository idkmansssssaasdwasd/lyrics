package dev.lyricsync;

import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.MappingResolver;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.DisplayEntity;
import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Floating karaoke lyrics inside the world. This spawns a client-side-only text display entity
 * (never sent to any server), so it also works on multiplayer servers.
 * The private setters of the display entity are reached through reflection with Fabric's mapping
 * resolver; if anything goes wrong the feature switches itself off and the HUD keeps working.
 */
public final class WorldLyrics {
    private static final int ENTITY_ID = -1_000_042;

    private static DisplayEntity.TextDisplayEntity entity;
    private static ClientWorld entityWorld;
    private static boolean failed;
    private static boolean reflectionReady;
    private static Method mSetText;
    private static Method mSetBillboard;
    private static Method mSetTransformation;
    private static Constructor<?> ctorAffine;
    private static String lastKey = "";
    private static float lastScale = -1f;
    private static Vec3d pinned;
    public static boolean repin;

    private WorldLyrics() {
    }

    public static boolean hasFailed() {
        return failed;
    }

    public static void requestRepin() {
        repin = true;
    }

    public static void tick(MinecraftClient mc) {
        if (failed) {
            return;
        }
        try {
            LyricConfig c = LyricConfig.get();
            PlayerTracker pt = PlayerTracker.I;
            Lyrics ly = LyricsManager.I.lyrics();
            boolean want = c.enabled && c.karaoke && c.worldLyrics && ly != null
                    && mc.world != null && mc.player != null && pt.active()
                    && (pt.isPlaying() || !c.hideWhenPaused);
            if (!want) {
                remove();
                return;
            }
            if (entity != null && entityWorld != mc.world) {
                entity = null; // world changed; the old entity went away with it
            }
            long pos = (long) (pt.positionMs() + c.syncOffsetMs);
            int idx = ly.indexAt(pos);
            String cur = idx < 0 || ly.get(idx).text().isEmpty() ? "♪" : ly.get(idx).text();
            String next = c.worldNextLine && idx + 1 < ly.size() ? ly.get(idx + 1).text() : "";
            int n = Math.max(0, Math.min(cur.length(), Math.round(cur.length() * (idx < 0 ? 0f : ly.progress(idx, pos)))));
            int hl = Gfx.highlight(c);
            String key = cur + "\u0000" + n + "\u0000" + next + "\u0000" + hl + "\u0000" + LyricConfig.version();

            if (entity == null) {
                spawn(mc);
            }
            if (!key.equals(lastKey)) {
                lastKey = key;
                MutableText t = Text.empty()
                        .append(TextStyler.colored(cur.substring(0, n), hl))
                        .append(TextStyler.colored(cur.substring(n), c.textColor));
                if (!next.isEmpty()) {
                    t.append(Text.literal("\n")).append(TextStyler.colored(next, c.dimColor));
                }
                mSetText.invoke(entity, t);
            }
            if (mSetTransformation != null && Math.abs(c.worldScale - lastScale) > 0.01f) {
                lastScale = c.worldScale;
                Object affine = ctorAffine.newInstance(new Vector3f(), new Quaternionf(),
                        new Vector3f(c.worldScale, c.worldScale, c.worldScale), new Quaternionf());
                mSetTransformation.invoke(entity, affine);
            }
            Vec3d p = target(mc.player, c);
            entity.setPosition(p.x, p.y, p.z);
        } catch (Throwable t) {
            failed = true;
            LyricSyncMod.LOGGER.error("World lyrics disabled because of an error (HUD lyrics keep working)", t);
            try {
                remove();
            } catch (Throwable ignored) {
            }
        }
    }

    private static Vec3d target(ClientPlayerEntity p, LyricConfig c) {
        switch (c.worldMode) {
            case ABOVE_HEAD:
                return p.getLerpedPos(1f).add(0, p.getHeight() + 0.55 + c.worldHeight, 0);
            case PINNED:
                if (pinned == null || repin) {
                    pinned = inFront(p, c);
                    repin = false;
                }
                return pinned;
            default:
                return inFront(p, c);
        }
    }

    private static Vec3d inFront(ClientPlayerEntity p, LyricConfig c) {
        Vec3d dir = Vec3d.fromPolar(0f, p.getYaw());
        return p.getEyePos().add(dir.multiply(c.worldDistance)).add(0, c.worldHeight, 0);
    }

    private static void spawn(MinecraftClient mc) throws Exception {
        ensureReflection();
        DisplayEntity.TextDisplayEntity e = new DisplayEntity.TextDisplayEntity(EntityType.TEXT_DISPLAY, mc.world);
        e.setId(ENTITY_ID); // negative id so it can never clash with a real server entity
        mSetBillboard.invoke(e, DisplayEntity.BillboardMode.CENTER);
        mc.world.addEntity(e);
        entity = e;
        entityWorld = mc.world;
        lastKey = "";
        lastScale = -1f;
    }

    private static void remove() {
        if (entity != null) {
            entity.discard();
            entity = null;
        }
        lastKey = "";
    }

    private static void ensureReflection() throws Exception {
        if (reflectionReady) {
            return;
        }
        MappingResolver r = FabricLoader.getInstance().getMappingResolver();
        String de = "net.minecraft.entity.decoration.DisplayEntity";
        String td = de + "$TextDisplayEntity";
        String bm = de + "$BillboardMode";

        Class<?> tdClass = Class.forName(r.mapClassName("named", td));
        Class<?> deClass = Class.forName(r.mapClassName("named", de));
        Class<?> bmClass = Class.forName(r.mapClassName("named", bm));

        String setText = r.mapMethodName("named", td, "setText", "(Lnet/minecraft/text/Text;)V");
        mSetText = tdClass.getDeclaredMethod(setText, Text.class);
        mSetText.setAccessible(true);

        String setBillboard = r.mapMethodName("named", de, "setBillboardMode",
                "(Lnet/minecraft/entity/decoration/DisplayEntity$BillboardMode;)V");
        mSetBillboard = deClass.getDeclaredMethod(setBillboard, bmClass);
        mSetBillboard.setAccessible(true);

        // optional: text size. If this fails the text simply keeps its default size.
        try {
            String at = "net.minecraft.util.math.AffineTransformation";
            Class<?> atClass = Class.forName(r.mapClassName("named", at));
            String setTrans = r.mapMethodName("named", de, "setTransformation", "(L" + at.replace('.', '/') + ";)V");
            mSetTransformation = deClass.getDeclaredMethod(setTrans, atClass);
            mSetTransformation.setAccessible(true);
            ctorAffine = atClass.getConstructor(Vector3f.class, Quaternionf.class, Vector3f.class, Quaternionf.class);
        } catch (Throwable t) {
            mSetTransformation = null;
            ctorAffine = null;
            LyricSyncMod.LOGGER.warn("World lyric size control unavailable: {}", t.toString());
        }
        reflectionReady = true;
    }
}
