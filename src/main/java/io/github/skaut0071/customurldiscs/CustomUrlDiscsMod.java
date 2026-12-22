package io.github.skaut0071.customurldiscs;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = CustomUrlDiscsMod.MODID, dist = Dist.CLIENT)
public class CustomUrlDiscsMod {
    public static final String MODID = "customurldiscs";

    public static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(MODID, "custom_url_discs"));

    public static final KeyMapping OPEN_MENU_KEY = new KeyMapping(
            "key.customurldiscs.open_menu",
            InputConstants.Type.KEYBOARD,
            InputConstants.KEY_M,
            CATEGORY
    );

    public CustomUrlDiscsMod(IEventBus modEventBus) {
        modEventBus.addListener(this::onRegisterKeyMappings);
        modEventBus.addListener(this::onClientSetup);
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
    }

    private void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            DiscDownloader.ensureResourcePackExists();
            DiscUnlocks.load();
        });
    }

    private void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(OPEN_MENU_KEY);
    }

    private void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        DiscDownloader.autoEnableOnce(mc);
        DiscUnlocks.tick(mc);
        DiscPlayer.tick(mc);

        while (OPEN_MENU_KEY.consumeClick()) {
            mc.setScreenAndShow(new DiscScreen());
        }
    }
}