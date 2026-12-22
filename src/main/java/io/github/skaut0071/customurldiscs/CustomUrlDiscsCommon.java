package io.github.skaut0071.customurldiscs;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;

/** Loader-independent logic shared by the NeoForge and Fabric builds. */
public final class CustomUrlDiscsCommon {
    public static final String MODID = "customurldiscs";
    public static final String CATEGORY_PATH = "custom_url_discs";
    public static final String OPEN_MENU_KEY_NAME = "key.customurldiscs.open_menu";

    private CustomUrlDiscsCommon() {}

    /** Called once on client startup. */
    public static void setup() {
        DiscDownloader.ensureResourcePackExists();
        DiscUnlocks.load();
    }

    /** Called every client tick (end of tick). */
    public static void tick(Minecraft mc, KeyMapping openMenuKey) {
        DiscDownloader.autoEnableOnce(mc);
        DiscUnlocks.tick(mc);
        DiscPlayer.tick(mc);

        while (openMenuKey.consumeClick()) {
            mc.setScreenAndShow(new DiscScreen());
        }
    }
}
