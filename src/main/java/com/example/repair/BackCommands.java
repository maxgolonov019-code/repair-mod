package com.example.repair;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

import java.util.Set;

final class BackCommands {
    private BackCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("back")
                .executes(BackCommands::teleportBack));
    }

    private static int teleportBack(CommandContext<CommandSourceStack> context) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        HomeStorage.HomeData location = BackStorage.getBack(player.getUUID());
        if (location == null) {
            context.getSource().sendFailure(Component.literal("Место вашей смерти не найдено."));
            return 0;
        }

        Identifier dimensionLocation = Identifier.parse(location.dimension);
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimensionLocation);
        MinecraftServer server = player.level().getServer();
        ServerLevel targetLevel = server.getLevel(dimension);
        if (targetLevel == null) {
            context.getSource().sendFailure(Component.literal("Измерение места смерти недоступно."));
            return 0;
        }

        player.teleportTo(targetLevel, location.x, location.y, location.z, Set.of(), location.yaw, location.pitch, true);
        context.getSource().sendSuccess(() -> Component.literal("Вы телепортированы в место смерти."), false);
        return 1;
    }
}
