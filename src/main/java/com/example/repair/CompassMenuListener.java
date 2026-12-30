package com.example.repair;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;

final class CompassMenuListener implements Listener {
    private static final int MENU_SIZE = 27;
    private static final int HOTBAR_SLOT = 4;

    private final JavaPlugin plugin;
    private final NamespacedKey compassKey;

    CompassMenuListener(JavaPlugin plugin) {
        this.plugin = plugin;
        this.compassKey = new NamespacedKey(plugin, "spawn_menu_compass");
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        scheduleCompassSetup(event.getPlayer());
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        scheduleCompassSetup(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND
                || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)
                || !isMenuCompass(event.getItem())) {
            return;
        }

        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        event.setCancelled(true);
        event.getPlayer().openInventory(createMenu());
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (isCompassMenu(event.getView().getTopInventory())) {
            event.setCancelled(true);
            if (event.getClickedInventory() == event.getView().getTopInventory()
                    && event.getSlot() == 13 && event.getWhoClicked() instanceof Player player) {
                player.teleportAsync(new Location(player.getWorld(), -108.0, 16.0, 142.0))
                        .thenAccept(success -> {
                            if (!success) {
                                plugin.getLogger().warning("Could not teleport " + player.getName()
                                        + " from the compass menu.");
                            }
                        });
                player.closeInventory();
            }
            return;
        }

        if (isMenuCompass(event.getCurrentItem()) || isMenuCompass(event.getCursor())
                || (event.getClickedInventory() instanceof PlayerInventory
                && event.getSlot() == HOTBAR_SLOT)
                || (event.getAction() == InventoryAction.HOTBAR_SWAP
                && event.getHotbarButton() == HOTBAR_SLOT)) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onInventoryDrag(InventoryDragEvent event) {
        if (isCompassMenu(event.getView().getTopInventory()) || isMenuCompass(event.getOldCursor())) {
            event.setCancelled(true);
            return;
        }

        for (int rawSlot : event.getRawSlots()) {
            if (event.getView().getInventory(rawSlot) instanceof PlayerInventory
                    && event.getView().convertSlot(rawSlot) == HOTBAR_SLOT) {
                event.setCancelled(true);
                return;
            }
        }
    }

    @EventHandler
    public void onPlayerDropItem(PlayerDropItemEvent event) {
        if (isMenuCompass(event.getItemDrop().getItemStack())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerSwapHandItems(PlayerSwapHandItemsEvent event) {
        if (isMenuCompass(event.getMainHandItem()) || isMenuCompass(event.getOffHandItem())) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        event.getDrops().removeIf(this::isMenuCompass);
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (event.getPlayer().getOpenInventory().getTopInventory().getHolder() instanceof CompassMenuHolder) {
            event.getPlayer().closeInventory();
        }
    }

    private void scheduleCompassSetup(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }

            PlayerInventory inventory = player.getInventory();
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                if (slot != HOTBAR_SLOT && isMenuCompass(inventory.getItem(slot))) {
                    inventory.clear(slot);
                }
            }

            ItemStack existing = inventory.getItem(HOTBAR_SLOT);
            if (isMenuCompass(existing)) {
                inventory.setItem(HOTBAR_SLOT, createCompass());
                return;
            }
            if (existing != null && !existing.getType().isAir()) {
                Map<Integer, ItemStack> leftovers = inventory.addItem(existing);
                leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            }

            inventory.setItem(HOTBAR_SLOT, createCompass());
        });
    }

    private ItemStack createCompass() {
        ItemStack compass = new ItemStack(Material.PAPER);
        ItemMeta meta = compass.getItemMeta();
        meta.displayName(Component.text("Меню"));
        meta.setItemModel(NamespacedKey.minecraft("compass"));
        meta.getPersistentDataContainer().set(compassKey, PersistentDataType.BYTE, (byte) 1);
        compass.setItemMeta(meta);
        return compass;
    }

    private Inventory createMenu() {
        CompassMenuHolder holder = new CompassMenuHolder();
        Inventory inventory = Bukkit.createInventory(holder, MENU_SIZE, Component.empty());
        holder.setInventory(inventory);

        for (int slot = 0; slot < 9; slot++) {
            inventory.setItem(slot, createPanel());
        }
        inventory.setItem(9, createPanel());
        inventory.setItem(17, createPanel());
        for (int slot = 18; slot < MENU_SIZE; slot++) {
            inventory.setItem(slot, createPanel());
        }
        inventory.setItem(13, new ItemStack(Material.RED_BED));
        return inventory;
    }

    private ItemStack createPanel() {
        ItemStack panel = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = panel.getItemMeta();
        meta.displayName(Component.empty());
        panel.setItemMeta(meta);
        return panel;
    }

    private boolean isMenuCompass(ItemStack item) {
        if (item == null || !item.hasItemMeta()) {
            return false;
        }
        return item.getItemMeta().getPersistentDataContainer().has(compassKey, PersistentDataType.BYTE);
    }

    private boolean isCompassMenu(Inventory inventory) {
        return inventory.getHolder() instanceof CompassMenuHolder;
    }

    private static final class CompassMenuHolder implements InventoryHolder {
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return inventory;
        }

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }
    }
}
