package com.example.repair;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;

final class TimeCommands {
    private static final Map<String, Integer> TIMES = Map.of(
            "day", 1000,
            "noon", 6000,
            "sunset", 12000,
            "night", 13000,
            "midnight", 18000,
            "dawn", 23000,
            "sunrise", 23000);

    private TimeCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        for (Map.Entry<String, Integer> entry : TIMES.entrySet()) {
            dispatcher.register(Commands.literal(entry.getKey())
                    .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .executes(context -> setTime(context.getSource(), entry.getKey(), entry.getValue())));
        }
    }

    private static int setTime(CommandSourceStack source, String name, int time) {
        for (ServerLevel level : source.getServer().getAllLevels()) {
            long currentDay = level.getDayTime() - Math.floorMod(level.getDayTime(), 24000L);
            level.setDayTime(currentDay + time);
        }
        source.getServer().forceTimeSynchronization();
        source.sendSuccess(() -> Component.literal("Время установлено: " + name + "."), true);
        return time;
    }
}
