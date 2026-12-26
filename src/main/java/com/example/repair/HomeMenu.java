package com.example.repair;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.function.IntConsumer;

final class HomeMenu extends ChestMenu {
    private static final int PAGE_SIZE = 45;
    private static final int PREVIOUS_SLOT = 45;
    private static final int NEXT_SLOT = 53;

    private final List<HomeCommands.HomeEntry> entries;
    private final int page;
    private final IntConsumer onHomeSelected;
    private final IntConsumer onPageChanged;

    HomeMenu(
            int containerId,
            Inventory inventory,
            List<HomeCommands.HomeEntry> entries,
            int page,
            IntConsumer onHomeSelected,
            IntConsumer onPageChanged) {
        super(menuType(entries.size()), containerId, inventory, createContainer(entries, page), rows(entries.size()));
        this.entries = entries;
        this.page = page;
        this.onHomeSelected = onHomeSelected;
        this.onPageChanged = onPageChanged;
    }

    @Override
    public void clicked(int slotId, int button, ClickType clickType, Player player) {
        if (clickType != ClickType.PICKUP || button != 0 || !(player instanceof ServerPlayer serverPlayer)) {
            return;
        }

        if (hasPagination() && slotId == PREVIOUS_SLOT && page > 0) {
            serverPlayer.closeContainer();
            onPageChanged.accept(page - 1);
        } else if (hasPagination() && slotId == NEXT_SLOT && (page + 1) * PAGE_SIZE < entries.size()) {
            serverPlayer.closeContainer();
            onPageChanged.accept(page + 1);
        } else {
            int homeIndex = page * PAGE_SIZE + slotId;
            if (slotId >= 0 && slotId < pageSize() && homeIndex < entries.size()) {
                serverPlayer.closeContainer();
                onHomeSelected.accept(homeIndex);
            }
        }
    }

    private boolean hasPagination() {
        return entries.size() > PAGE_SIZE;
    }

    private int pageSize() {
        return hasPagination() ? PAGE_SIZE : rows(entries.size()) * 9;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) {
        return ItemStack.EMPTY;
    }

    private static Container createContainer(List<HomeCommands.HomeEntry> entries, int page) {
        int rows = rows(entries.size());
        Container container = new SimpleContainer(rows * 9);
        int start = page * PAGE_SIZE;
        int end = Math.min(start + (rows == 6 ? PAGE_SIZE : rows * 9), entries.size());
        for (int i = start; i < end; i++) {
            container.setItem(i - start, entries.get(i).icon());
        }
        if (entries.size() > PAGE_SIZE) {
            if (page > 0) {
                container.setItem(PREVIOUS_SLOT, namedArrow("Предыдущая страница"));
            }
            if (end < entries.size()) {
                container.setItem(NEXT_SLOT, namedArrow("Следующая страница"));
            }
        }
        return container;
    }

    private static ItemStack namedArrow(String name) {
        ItemStack arrow = new ItemStack(Items.ARROW);
        arrow.set(DataComponents.CUSTOM_NAME, Component.literal(name));
        return arrow;
    }

    private static int rows(int homeCount) {
        return homeCount > PAGE_SIZE ? 6 : Math.max(1, (homeCount + 8) / 9);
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
