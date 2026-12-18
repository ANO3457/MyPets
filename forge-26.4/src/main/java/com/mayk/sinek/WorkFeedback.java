package com.mayk.sinek;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;

public final class WorkFeedback {
    private WorkFeedback() { }

    public static void success(ServerPlayer player, String message) {
        success(player, PetText.text(message));
    }

    public static void success(ServerPlayer player, Component message) {
        PetCompat.overlay(player,message.copy().withStyle(ChatFormatting.GREEN), true);
        PetCompat.playNotifySound(player,SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.65F, 1.25F);
    }

    public static void error(ServerPlayer player, String message) {
        error(player, PetText.text(message));
    }

    public static void error(ServerPlayer player, Component message) {
        PetCompat.overlay(player,message.copy().withStyle(ChatFormatting.RED), true);
        PetCompat.playNotifySound(player,SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.55F, 1.05F);
    }

    public static void pending(ServerPlayer player, String message) {
        pending(player, PetText.text(message));
    }

    public static void pending(ServerPlayer player, Component message) {
        PetCompat.overlay(player,message.copy().withStyle(ChatFormatting.YELLOW), true);
        PetCompat.playNotifySound(player,SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.35F, 0.8F);
    }
}
