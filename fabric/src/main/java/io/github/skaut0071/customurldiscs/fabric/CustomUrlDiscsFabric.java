package io.github.skaut0071.customurldiscs.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.skaut0071.customurldiscs.CustomUrlDiscsCommon;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

public class CustomUrlDiscsFabric implements ClientModInitializer {
    public static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(
            Identifier.fromNamespaceAndPath(CustomUrlDiscsCommon.MODID, CustomUrlDiscsCommon.CATEGORY_PATH));

    public static final KeyMapping OPEN_MENU_KEY = new KeyMapping(
            CustomUrlDiscsCommon.OPEN_MENU_KEY_NAME,
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_M,
            CATEGORY
    );

    @Override
    public void onInitializeClient() {
        KeyMappingHelper.registerKeyMapping(OPEN_MENU_KEY);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> CustomUrlDiscsCommon.tick(mc, OPEN_MENU_KEY));
    }
}
