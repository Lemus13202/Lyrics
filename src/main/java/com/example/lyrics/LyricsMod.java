package com.example.lyrics;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class LyricsMod implements ClientModInitializer {
    public static final String ID = "lyricsoverlay";
    public static KeyMapping openKey;
    public static KeyMapping toggleKey;
    public static KeyMapping earlierKey;
    public static KeyMapping laterKey;
    public static KeyMapping worldKey;

    private static void nudge(int delta) {
        Media.Track t = Media.track();
        if (t == null) return;
        int v = Config.nudgeSong(t, delta);
        LyricsHud.toast("Lyrics timing: " + (v == 0 ? "0 ms" : v > 0 ? v + " ms earlier" : (-v) + " ms later"));
    }

    @Override
    public void onInitializeClient() {
        Config.load();
        Media.start();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        openKey = new KeyMapping("key.lyricsoverlay.open", InputConstants.KEY_K, category);
        KeyMappingHelper.registerKeyMapping(openKey);
        toggleKey = new KeyMapping("key.lyricsoverlay.toggle", InputConstants.KEY_J, category);
        KeyMappingHelper.registerKeyMapping(toggleKey);
        earlierKey = new KeyMapping("key.lyricsoverlay.earlier", InputConstants.KEY_LBRACKET, category);
        KeyMappingHelper.registerKeyMapping(earlierKey);
        laterKey = new KeyMapping("key.lyricsoverlay.later", InputConstants.KEY_RBRACKET, category);
        KeyMappingHelper.registerKeyMapping(laterKey);
        worldKey = new KeyMapping("key.lyricsoverlay.world", InputConstants.KEY_BACKSLASH, category);
        KeyMappingHelper.registerKeyMapping(worldKey);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openKey.consumeClick()) mc.setScreenAndShow(new SettingsScreen(mc.gui.screen()));
            while (toggleKey.consumeClick()) {
                Config.get().enabled = !Config.get().enabled;
                Config.save();
                LyricsHud.toast("Lyrics " + (Config.get().enabled ? "on" : "off"));
            }
            while (earlierKey.consumeClick()) nudge(100);
            while (laterKey.consumeClick()) nudge(-100);
            while (worldKey.consumeClick()) {
                Config c = Config.get();
                c.placement = c.placement == 0 ? 1 : 0;
                Config.save();
                LyricsHud.toast(c.placement == 0 ? "Lyrics: Normal" : "Lyrics: World");
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "lyrics"), LyricsHud::render);
    }
}
