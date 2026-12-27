package com.example.repair;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class TpaCommands {
    private static final long REQUEST_LIFETIME_MS = 60_000L;
    private static final Map<UUID, TpaRequest> REQUESTS = new ConcurrentHashMap<>();

    private TpaCommands() {}

    static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("tpa")
                .then(Commands.argument("player", EntityArgument.player())
                        .executes(TpaCommands::sendRequest)));

        dispatcher.register(Commands.literal("tpaccept")
                .executes(TpaCommands::acceptRequest));

        dispatcher.register(Commands.literal("tpdecline")
                .executes(TpaCommands::declineRequest));
    }

    private static int sendRequest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer requester = context.getSource().getPlayerOrException();
        ServerPlayer target = EntityArgument.getPlayer(context, "player");
        if (requester == target) {
            context.getSource().sendFailure(Component.literal("Нельзя отправить запрос телепортации самому себе."));
            return 0;
        }

        TpaRequest previous = REQUESTS.put(target.getUUID(), new TpaRequest(
                requester.getUUID(),
                System.currentTimeMillis() + REQUEST_LIFETIME_MS));

        requester.sendSystemMessage(Component.literal("Запрос телепортации отправлен игроку " + target.getGameProfile().name() + "."));

        MutableComponent accept = Component.literal("[Принять]")
                .withStyle(style -> style
                        .withColor(ChatFormatting.GREEN)
                        .withBold(true)
                        .withClickEvent(new ClickEvent.RunCommand("/tpaccept"))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Принять телепорт"))));
        MutableComponent decline = Component.literal("[Отклонить]")
                .withStyle(style -> style
                        .withColor(ChatFormatting.RED)
                        .withBold(true)
                        .withClickEvent(new ClickEvent.RunCommand("/tpdecline"))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Отклонить телепорт"))));

        target.sendSystemMessage(Component.literal("Игрок " + requester.getGameProfile().name()
                        + " хочет телепортироваться к вам. ")
                .append(accept)
                .append(Component.literal(" "))
                .append(decline));
        if (previous != null) {
            requester.sendSystemMessage(Component.literal("Предыдущий запрос для этого игрока заменён."));
        }
        return 1;
    }

    private static int acceptRequest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = context.getSource().getPlayerOrException();
        TpaRequest request = REQUESTS.remove(target.getUUID());
        if (request == null) {
            context.getSource().sendFailure(Component.literal("У вас нет активного запроса телепортации."));
            return 0;
        }
        if (request.expiresAt <= System.currentTimeMillis()) {
            context.getSource().sendFailure(Component.literal("Запрос телепортации истёк."));
            return 0;
        }

        ServerPlayer requester = context.getSource().getServer().getPlayerList().getPlayer(request.requesterId());
        if (requester == null) {
            context.getSource().sendFailure(Component.literal("Игрок, отправивший запрос, вышел из игры."));
            return 0;
        }

        requester.teleportTo(
                (ServerLevel) target.level(),
                target.getX(),
                target.getY(),
                target.getZ(),
                java.util.Set.of(),
                target.getYRot(),
                target.getXRot(),
                true);
        requester.sendSystemMessage(Component.literal("Запрос телепортации принят."));
        target.sendSystemMessage(Component.literal("Вы приняли телепорт игрока " + requester.getGameProfile().name() + "."));
        return 1;
    }

    private static int declineRequest(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        ServerPlayer target = context.getSource().getPlayerOrException();
        TpaRequest request = REQUESTS.remove(target.getUUID());
        if (request == null) {
            context.getSource().sendFailure(Component.literal("У вас нет активного запроса телепортации."));
            return 0;
        }

        ServerPlayer requester = context.getSource().getServer().getPlayerList().getPlayer(request.requesterId());
        if (requester != null) {
            requester.sendSystemMessage(Component.literal("Запрос телепортации отклонён игроком " + target.getGameProfile().name() + "."));
        }
        context.getSource().sendSuccess(() -> Component.literal("Вы отклонили запрос телепортации."), false);
        return 1;
    }

    private record TpaRequest(UUID requesterId, long expiresAt) {}
}
