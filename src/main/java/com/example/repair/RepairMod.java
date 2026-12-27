package com.example.repair;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;

/**
 * /repair <targets>           — чинит предмет в руке у целей
 * /repair <targets> all       — чинит все предметы в инвентаре у целей
 *
 * Цели: @s, @a, @p, @r, @e[...] или ник игрока.
 */
public class RepairMod implements ModInitializer {

    public static final String MOD_ID = "repair-mod";

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(HomeStorage::load);
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> HomeStorage.save());
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            HomeCommands.register(dispatcher);
            TimeCommands.register(dispatcher);
            dispatcher.register(Commands.literal("repair")
                    .executes(ctx -> repairSelf(ctx, false))
                    .then(Commands.literal("@s")
                            .executes(ctx -> repairSelf(ctx, false))
                            .then(Commands.literal("all")
                                    .executes(ctx -> repairSelf(ctx, true)))
                    )
                    // /repair <targets>  — только предмет в руке
                    .then(Commands.argument("targets", EntityArgument.players())
                            .executes(ctx -> repair(ctx, false))

                            // /repair <targets> all  — весь инвентарь
                            .then(Commands.literal("all")
                                    .executes(ctx -> repair(ctx, true)))
                    )
            );
        });
    }

    private static int repairSelf(CommandContext<CommandSourceStack> ctx, boolean allItems) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return repair(ctx, List.of(ctx.getSource().getPlayerOrException()), allItems);
    }

    private static int repair(CommandContext<CommandSourceStack> ctx, boolean allItems) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return repair(ctx, EntityArgument.getPlayers(ctx, "targets"), allItems);
    }

    private static int repair(CommandContext<CommandSourceStack> ctx, Collection<ServerPlayer> players, boolean allItems) {
        CommandSourceStack source = ctx.getSource();
        if (!Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(source)
                && (!(source.getEntity() instanceof ServerPlayer self)
                || players.size() != 1
                || !players.contains(self))) {
            source.sendFailure(Component.literal("Only operators can repair other players."));
            return 0;
        }

        int totalRepaired = 0;

        for (ServerPlayer player : players) {
            if (allItems) {
                // Инвентарь: основной, броня, левая рука
                for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
                    totalRepaired += repairStack(player.getInventory().getItem(i));
                }
            } else {
                totalRepaired += repairStack(player.getMainHandItem());
            }
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
        }

        final int count = totalRepaired;
        final String scope = allItems ? "все предметы в инвентаре" : "предмет в руке";
        source.sendSuccess(() -> Component.literal(
                "Починено " + scope + ": " + count + " шт. у игроков: " + players.size()), true);

        return players.size();
    }

    /** Возвращает 1, если предмет был починен, иначе 0. */
    private static int repairStack(ItemStack stack) {
        if (stack.isEmpty() || !stack.isDamageableItem() || stack.getDamageValue() == 0) {
            return 0;
        }
        stack.setDamageValue(0);
        return 1;
    }
}
