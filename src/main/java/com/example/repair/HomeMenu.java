package com.example.repair;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.function.IntConsumer;

final class HomeMenu extends ChestMenu {
    private final int homeCount;
    private final IntConsumer onHomeSelected;

    HomeMenu(int containerId, Inventory inventory, List<HomeCommands.HomeEntry> entries, IntConsumer onHomeSelected) {
        super(menuType(entries.size()), containerId, inventory, createContainer(entries), rows(entries.size()));
        this.homeCount = entries.size();
        this.onHomeSelected = onHomeSelected;
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (slotId >= 0 && slotId < homeCount && clickType == ClickType.PICKUP && button == 0) {
            onHomeSelected.accept(slotId);
            if (player instanceof ServerPlayer serverPlayer) {
                serverPlayer.closeContainer();
            }
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    private static Container createContainer(List<HomeCommands.HomeEntry> entries) {
        Container container = new SimpleContainer(rows(entries.size()) * 9);
        for (int i = 0; i < entries.size(); i++) {
            container.setItem(i, entries.get(i).icon());
        }
        return container;
    }

    private static int rows(int homeCount) {
        return Math.max(1, (homeCount + 8) / 9);
    }

    private static MenuType<?> menuType(int homeCount) {
        return switch (rows(homeCount)) {
            case 1 -> MenuType.GENERIC_9x1;
            case 2 -> MenuType.GENERIC_9x2;
            case 3 -> MenuType.GENERIC_9x3;
            case 4 -> MenuType.GENERIC_9x4;
            case 5 -> MenuType.GENERIC_9x5;
            default -> MenuType.GENERIC_9x6;
        };
    }
}
