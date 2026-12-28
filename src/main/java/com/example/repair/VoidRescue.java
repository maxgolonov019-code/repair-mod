package com.example.repair;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;

final class VoidRescue {
    private static final double MIN_X = -35.0;
    private static final double MAX_X = 26.0;
    private static final double MIN_Z = -20.0;
    private static final double MAX_Z = 59.0;
    private static final double FALL_LIMIT_Y = -4.0;

    private VoidRescue() {}

    static void register() {
        ServerTickEvents.END_WORLD_TICK.register(world -> {
            for (ServerPlayer player : world.players()) {
                if (player.getY() < FALL_LIMIT_Y
                        && player.getX() >= MIN_X && player.getX() <= MAX_X
                        && player.getZ() >= MIN_Z && player.getZ() <= MAX_Z) {
                    player.teleportTo(world, 0.0, 1.0, 0.0, Set.of(), player.getYRot(), player.getXRot(), true);
                    player.setDeltaMovement(0.0, 0.0, 0.0);
                    player.sendSystemMessage(Component.literal("Вы были возвращены из бездны."));
                }
            }
        });
    }
}
