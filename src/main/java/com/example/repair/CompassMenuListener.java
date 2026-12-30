package com.example.repair;

import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Map;

final class CompassMenuListener implements Listener {
    private static final int MENU_SIZE = 27;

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

    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        updateCompass(event.getPlayer(), event.getPlayer().getLocation());
    }

    @EventHandler
    public void onPlayerMove(PlayerMoveEvent event) {
        Location destination = event.getTo();
        if (destination != null) {
            updateCompass(event.getPlayer(), destination);
        }
    }

    @EventHandler
    public void onPlayerInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND
                || (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK)
                || !isMenuCompass(event.getItem())) {
            return;
        }

        event.setCancelled(true);
        event.getPlayer().openInventory(createMenu());
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (isCompassMenu(event.getView().getTopInventory())) {
            event.setCancelled(true);
            return;
        }

        if (isMenuCompass(event.getCurrentItem()) || isMenuCompass(event.getCursor())
                || (event.getClickedInventory() instanceof PlayerInventory
                && event.getSlot() == 0)
                || event.getHotbarButton() == 0) {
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
            if (event.getView().convertSlot(rawSlot) == 0
                    && event.getView().getInventory(rawSlot) instanceof PlayerInventory) {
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

            ItemStack existing = player.getInventory().getItem(0);
            if (isMenuCompass(existing)) {
                updateCompass(player, player.getLocation());
                return;
            }

            if (existing != null && !existing.getType().isAir()) {
                Map<Integer, ItemStack> leftovers = player.getInventory().addItem(existing);
                leftovers.values().forEach(item -> player.getWorld().dropItemNaturally(player.getLocation(), item));
            }

            player.getInventory().setItem(0, createCompass(player.getLocation()));
        });
    }

    private void updateCompass(Player player, Location playerLocation) {
        ItemStack compass = player.getInventory().getItem(0);
        if (!isMenuCompass(compass)) {
            return;
        }

        ItemMeta itemMeta = compass.getItemMeta();
        if (itemMeta instanceof CompassMeta compassMeta) {
            Location target = getForwardTarget(playerLocation);
            Location currentTarget = compassMeta.getLodestone();
            if (currentTarget != null && currentTarget.getWorld().equals(target.getWorld())
                    && currentTarget.getBlockX() == target.getBlockX()
                    && currentTarget.getBlockY() == target.getBlockY()
                    && currentTarget.getBlockZ() == target.getBlockZ()) {
                return;
            }
            compassMeta.setLodestone(target);
            compassMeta.setLodestoneTracked(false);
            compass.setItemMeta(compassMeta);
        }
    }

    private Location getForwardTarget(Location playerLocation) {
        double yawRadians = Math.toRadians(playerLocation.getYaw());
        double targetX = playerLocation.getX() - Math.sin(yawRadians) * 128.0;
        double targetZ = playerLocation.getZ() + Math.cos(yawRadians) * 128.0;
        return new Location(playerLocation.getWorld(), targetX, playerLocation.getY(), targetZ);
    }

    private ItemStack createCompass(Location playerLocation) {
        ItemStack compass = new ItemStack(Material.COMPASS);
        CompassMeta meta = (CompassMeta) compass.getItemMeta();
        meta.displayName(Component.text("Компас"));
        meta.setLodestone(getForwardTarget(playerLocation));
        meta.setLodestoneTracked(false);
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
        if (item == null || item.getType() != Material.COMPASS || !item.hasItemMeta()) {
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
