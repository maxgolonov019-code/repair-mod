package com.example.repair;

import com.mojang.brigadier.context.CommandContext;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * /repair <targets>           — чинит предмет в руке у целей
 * /repair <targets> all       — чинит все предметы в инвентаре у целей
 *
 * Цели: @s, @a, @p, @r, @e[...] или ник игрока.
 */
public class RepairMod implements ModInitializer {

    public static final String MOD_ID = "repair-mod";
    private static final long REPAIR_COOLDOWN_MS = 30_000L;
    private static final Map<UUID, Long> REPAIR_COOLDOWNS = new ConcurrentHashMap<>();

    @Override
    public void onInitialize() {
        VoidRescue.register();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            HomeStorage.load(server);
            BackStorage.load(server);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> {
            HomeStorage.save();
            BackStorage.save();
        });
        ServerLivingEntityEvents.AFTER_DEATH.register((entity, damageSource) -> {
            if (entity instanceof ServerPlayer player) {
                BackStorage.setBack(player.getUUID(), new HomeStorage.HomeData(
                        player.level().dimension().identifier().toString(),
                        player.getX(), player.getY(), player.getZ(),
                        player.getYRot(), player.getXRot()));
            }
        });
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            HomeCommands.register(dispatcher);
            TimeCommands.register(dispatcher);
            TpaCommands.register(dispatcher);
            BackCommands.register(dispatcher);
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
        if (source.getEntity() instanceof ServerPlayer caller) {
            long now = System.currentTimeMillis();
            Long readyAt = REPAIR_COOLDOWNS.get(caller.getUUID());
            if (readyAt != null) {
                if (now < readyAt) {
                    long seconds = (readyAt - now + 999L) / 1000L;
                    source.sendFailure(Component.literal("Подождите " + seconds + " сек. до следующей починки."));
                    return 0;
                }
                REPAIR_COOLDOWNS.remove(caller.getUUID());
            }
        }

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
        if (count > 0 && source.getEntity() instanceof ServerPlayer caller) {
            REPAIR_COOLDOWNS.put(caller.getUUID(), System.currentTimeMillis() + REPAIR_COOLDOWN_MS);
        }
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
