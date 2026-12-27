package com.example.repair;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.util.List;
import java.util.UUID;

final class HomeMenuHolder implements InventoryHolder {
    private final UUID ownerId;
    private final List<String> homeNames;
    private final int page;
    private Inventory inventory;

    HomeMenuHolder(UUID ownerId, List<String> homeNames, int page) {
        this.ownerId = ownerId;
        this.homeNames = List.copyOf(homeNames);
        this.page = page;
    }

    UUID ownerId() {
        return ownerId;
    }

    List<String> homeNames() {
        return homeNames;
    }

    int page() {
        return page;
    }

    void setInventory(Inventory inventory) {
        this.inventory = inventory;
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
