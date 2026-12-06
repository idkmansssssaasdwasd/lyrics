package dev.lyricsync;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class LyricSyncMod implements ClientModInitializer {
    public static final String MOD_ID = "lyricsync";
    public static final Logger LOGGER = LoggerFactory.getLogger("LyricSync");

    public static KeyBinding openKey;

    @Override
    public void onInitializeClient() {
        LyricConfig.load();

        PlayerTracker.I.setListener(LyricsManager.I::onTrack);
        MusicServer.start(LyricConfig.get().port);

        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
                Identifier.of(MOD_ID, "lyrics"), new LyricsHud());

        // Right Shift by default (so it does not collide with sneaking on Left Shift).
        // You can rebind it under Options > Controls > Key Binds > LyricSync.
        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of(MOD_ID, "main"));
        openKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.lyricsync.open", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (openKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(new SettingsScreen());
                }
            }
            WorldLyrics.tick(client);
        });

        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            LyricConfig.save();
            MusicServer.stop();
        });
    }
}
