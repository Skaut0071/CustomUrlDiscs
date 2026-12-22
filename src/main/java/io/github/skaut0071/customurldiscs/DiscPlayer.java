package io.github.skaut0071.customurldiscs;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public class DiscPlayer {
    private static SoundInstance currentInstance = null;
    private static String currentDiscId = null;

    public static boolean hasPortablePlayer(Minecraft mc) {
        if (mc.player == null) return false;
        if (mc.player.isCreative()) return true;

        Inventory inv = mc.player.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack.is(Items.JUKEBOX) || stack.is(Items.NOTE_BLOCK)) {
                return true;
            }
        }
        return false;
    }

    public static boolean isPlaying() {
        Minecraft mc = Minecraft.getInstance();
        return currentInstance != null && mc.getSoundManager().isActive(currentInstance);
    }

    public static boolean isPlayingDisc(String discId) {
        return isPlaying() && discId != null && discId.equals(currentDiscId);
    }

    public static String getCurrentDiscId() {
        return isPlaying() ? currentDiscId : null;
    }

    public static void play(Minecraft mc, String discId, SoundEvent sound) {
        if (sound == null || mc == null) return;
        stop(mc);

        currentInstance = new SimpleSoundInstance(
                sound.location(),
                SoundSource.RECORDS,
                1.0f,
                1.0f,
                RandomSource.create(),
                false,
                0,
                SoundInstance.Attenuation.NONE,
                0.0,
                0.0,
                0.0,
                true
        );
        currentDiscId = discId;
        mc.getSoundManager().play(currentInstance);
    }

    public static void stop(Minecraft mc) {
        if (currentInstance != null && mc != null) {
            mc.getSoundManager().stop(currentInstance);
        }
        currentInstance = null;
        currentDiscId = null;
    }

    public static void tick(Minecraft mc) {
        if (currentInstance == null) return;

        // Zastavit při odpojení ze světa / serveru
        if (mc.player == null || mc.level == null) {
            stop(mc);
            return;
        }

        // Zastavit, pokud dohrálo
        if (!mc.getSoundManager().isActive(currentInstance)) {
            currentInstance = null;
            currentDiscId = null;
            return;
        }

        // Zastavit, pokud hráč ztratil/odložil Jukebox i Note Block
        if (!hasPortablePlayer(mc)) {
            stop(mc);
        }
    }
}