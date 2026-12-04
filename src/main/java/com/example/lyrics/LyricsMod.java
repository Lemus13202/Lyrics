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

    @Override
    public void onInitializeClient() {
        Config.load();
        Media.start();

        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        openKey = new KeyMapping("key.lyricsoverlay.open", InputConstants.KEY_K, category);
        KeyMappingHelper.registerKeyMapping(openKey);
        toggleKey = new KeyMapping("key.lyricsoverlay.toggle", InputConstants.KEY_J, category);
        KeyMappingHelper.registerKeyMapping(toggleKey);

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (openKey.consumeClick()) mc.setScreenAndShow(new SettingsScreen(mc.gui.screen()));
            while (toggleKey.consumeClick()) {
                Config.get().enabled = !Config.get().enabled;
                Config.save();
            }
        });

        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath(ID, "lyrics"), LyricsHud::render);
    }
}
