package io.github.skaut0071.customurldiscs;

import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

public class DiscUnlocks {
    private static final Properties UNLOCKS = new Properties();
    private static boolean loaded = false;
    private static int tickCounter = 0;

    private static Path getFile() {
        return DiscDownloader.getPackRoot().resolve("unlocked_discs.properties");
    }

    public static synchronized void load() {
        if (loaded) return;
        UNLOCKS.clear();
        Path file = getFile();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                UNLOCKS.load(in);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        loaded = true;
    }

    public static synchronized void save() {
        try {
            Path file = getFile();
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                UNLOCKS.store(out, "CustomUrlDiscs - unlocked discs per world/server");
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static String getWorldKey(Minecraft mc) {
        if (mc.getCurrentServer() != null && mc.getCurrentServer().ip != null) {
            return "mp_" + sanitizeKey(mc.getCurrentServer().ip);
        }
        if (mc.getSingleplayerServer() != null) {
            return "sp_" + sanitizeKey(mc.getSingleplayerServer().getWorldData().getLevelName());
        }
        return "default";
    }

    private static String sanitizeKey(String raw) {
        return raw.replaceAll("[^a-zA-Z0-9._-]", "_");
    }

    private static Set<String> getUnlockedSet(String worldKey) {
        load();
        String raw = UNLOCKS.getProperty(worldKey, "");
        Set<String> set = new HashSet<>();
        if (!raw.isBlank()) {
            for (String part : raw.split(",")) {
                if (!part.isBlank()) {
                    set.add(part.trim());
                }
            }
        }
        return set;
    }

    public static synchronized boolean isUnlocked(Minecraft mc, String discId) {
        if (mc.player == null) return false;
        if (mc.player.isCreative()) return true;
        return getUnlockedSet(getWorldKey(mc)).contains(discId);
    }

    public static synchronized void unlock(Minecraft mc, String discId) {
        load();
        String key = getWorldKey(mc);
        Set<String> set = getUnlockedSet(key);
        if (set.add(discId)) {
            UNLOCKS.setProperty(key, String.join(",", set));
            save();
        }
    }

    public static void tick(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            tickCounter = 0;
            return;
        }

        // Kontrolovat inventář 1x za sekundu (20 ticků)
        if (++tickCounter < 20) return;
        tickCounter = 0;

        Inventory inv = mc.player.getInventory();
        String key = getWorldKey(mc);
        Set<String> unlocked = getUnlockedSet(key);
        boolean changed = false;

        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.isEmpty()) continue;
            if (!stack.getItem().components().has(DataComponents.JUKEBOX_PLAYABLE)) continue;

            Identifier itemId = BuiltInRegistries.ITEM.getKey(stack.getItem());
            if (!"minecraft".equals(itemId.getNamespace())) continue;

            String path = itemId.getPath();
            String discId = path.startsWith("music_disc_")
                    ? path.substring("music_disc_".length())
                    : path;

            if (unlocked.add(discId)) {
                changed = true;
            }
        }

        if (changed) {
            synchronized (DiscUnlocks.class) {
                UNLOCKS.setProperty(key, String.join(",", unlocked));
                save();
            }
        }
    }
}