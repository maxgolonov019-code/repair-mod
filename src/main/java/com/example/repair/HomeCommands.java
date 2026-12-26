package com.example.repair;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class HomeCommands {
    private static final Logger LOGGER = LoggerFactory.getLogger(HomeCommands.class);
    private static final int MAX_HOMES = 54;
    private static final int MAX_NAME_LENGTH = 32;

    private HomeCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("sethome")
                .executes(ctx -> setHome(ctx, "home"))
                .then(Commands.argument("name", StringArgumentType.string())
                        .executes(ctx -> setHome(ctx, StringArgumentType.getString(ctx, "name")))));

        dispatcher.register(Commands.literal("home")
                .executes(HomeCommands::openDefaultOrMenu)
                .then(Commands.argument("name", StringArgumentType.string())
                        .executes(ctx -> teleportNamedHome(ctx, StringArgumentType.getString(ctx, "name")))));
    }

    private static int setHome(CommandContext<CommandSourceStack> context, String inputName) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String name = normalizeName(inputName);
        if (name.isEmpty() || name.length() > MAX_NAME_LENGTH) {
            context.getSource().sendFailure(Component.literal("Название дома должно содержать от 1 до 32 символов."));
            return 0;
        }

        Map<String, HomeStorage.HomeData> homes = HomeStorage.getHomes(player.getUUID());
        if (!homes.containsKey(name) && homes.size() >= MAX_HOMES) {
            context.getSource().sendFailure(Component.literal("Можно сохранить не больше 54 домов."));
            return 0;
        }

        HomeStorage.HomeData home = new HomeStorage.HomeData(
                player.level().dimension().identifier().toString(),
                player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot());
        try {
            HomeStorage.setHome(player.getUUID(), name, home);
        } catch (IllegalStateException exception) {
            LOGGER.error("Could not save home '{}' for player {}", name, player.getGameProfile().name(), exception);
            context.getSource().sendFailure(Component.literal("Не удалось сохранить дом. Проверьте журнал игры."));
            return 0;
        }

        context.getSource().sendSuccess(() -> Component.literal("Дом '" + name + "' сохранён."), false);
        return 1;
    }

    private static int openDefaultOrMenu(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        Map<String, HomeStorage.HomeData> homes = HomeStorage.getHomes(player.getUUID());
        if (homes.isEmpty()) {
            context.getSource().sendFailure(Component.literal("У вас нет домов. Сначала используйте /sethome [имя]."));
            return 0;
        }
        if (homes.size() == 1 && homes.containsKey("home")) {
            return teleport(player, "home", homes.get("home"));
        }

        List<HomeEntry> entries = homeEntries(homes);
        player.openMenu(new SimpleMenuProvider(
                (containerId, inventory, ignoredPlayer) -> new HomeMenu(
                        containerId,
                        inventory,
                        entries,
                        index -> teleport(player, entries.get(index).name(), entries.get(index).home())),
                Component.empty()));
        return 1;
    }

    private static int teleportNamedHome(CommandContext<CommandSourceStack> context, String inputName) throws CommandSyntaxException {
        ServerPlayer player = context.getSource().getPlayerOrException();
        String name = normalizeName(inputName);
        HomeStorage.HomeData home = HomeStorage.getHomes(player.getUUID()).get(name);
        if (home == null) {
            context.getSource().sendFailure(Component.literal("Дом с названием '" + name + "' не найден."));
            return 0;
        }
        return teleport(player, name, home);
    }

    private static List<HomeEntry> homeEntries(Map<String, HomeStorage.HomeData> homes) {
        List<HomeEntry> entries = new ArrayList<>(homes.size());
        homes.forEach((name, home) -> {
            ItemStack icon = new ItemStack(Items.CHEST);
            icon.set(DataComponents.CUSTOM_NAME, Component.literal(name));
            entries.add(new HomeEntry(name, home, icon));
        });
        return entries;
    }

    private static int teleport(ServerPlayer player, String name, HomeStorage.HomeData home) {
        Identifier dimensionLocation = Identifier.parse(home.dimension);
        ResourceKey<Level> dimension = ResourceKey.create(Registries.DIMENSION, dimensionLocation);
        MinecraftServer server = player.serverLevel().getServer();
        ServerLevel targetLevel = server.getLevel(dimension);
        if (targetLevel == null) {
            player.sendSystemMessage(Component.literal("Мир для дома '" + name + "' недоступен."));
            return 0;
        }

        player.teleportTo(targetLevel, home.x, home.y, home.z, Set.of(), home.yaw, home.pitch, true);
        player.sendSystemMessage(Component.literal("Вы телепортированы домой: '" + name + "'."));
        return 1;
    }

    private static String normalizeName(String input) {
        return input.trim().toLowerCase(Locale.ROOT);
    }

    record HomeEntry(String name, HomeStorage.HomeData home, ItemStack icon) {}
}
