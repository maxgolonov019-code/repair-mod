package com.example.repair;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class CommandHandler implements CommandExecutor, TabCompleter, Listener {
    private static final long REPAIR_COOLDOWN_MILLIS = 30_000L;
    private static final long TPA_REQUEST_MILLIS = 60_000L;
    private static final int HOME_PAGE_SIZE = 45;
    private static final Map<String, Long> TIMES = Map.of(
            "day", 1000L,
            "noon", 6000L,
            "sunset", 12000L,
            "night", 13000L,
            "midnight", 18000L,
            "dawn", 23000L,
            "sunrise", 23000L);

    private final JavaPlugin plugin;
    private final HomeStorage homes;
    private final BackStorage backs;
    private final Map<UUID, Long> repairCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, TpaRequest> tpaRequests = new ConcurrentHashMap<>();

    CommandHandler(JavaPlugin plugin, HomeStorage homes, BackStorage backs) {
        this.plugin = plugin;
        this.homes = homes;
        this.backs = backs;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        return switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "repair" -> repair(sender, args);
            case "sethome" -> setHome(sender, args);
            case "home" -> home(sender, args);
            case "back" -> back(sender, args);
            case "tpa" -> sendTpa(sender, args);
            case "tpaccept" -> answerTpa(sender, true);
            case "tpdecline" -> answerTpa(sender, false);
            default -> setTime(sender, command.getName().toLowerCase(Locale.ROOT), args);
        };
    }

    private boolean repair(CommandSender sender, String[] args) {
        Player caller = sender instanceof Player player ? player : null;
        boolean allItems = false;
        List<Player> targets;

        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("all"))) {
            if (caller == null) {
                sender.sendMessage(ChatColor.RED + "Эту форму команды может использовать только игрок.");
                return true;
            }
            targets = List.of(caller);
            allItems = args.length == 1;
        } else if (args.length == 1 || (args.length == 2 && args[1].equalsIgnoreCase("all"))) {
            allItems = args.length == 2;
            targets = resolvePlayers(sender, args[0]);
            if (targets.isEmpty()) {
                sender.sendMessage(ChatColor.RED + "Игрок не найден.");
                return true;
            }
            boolean selfOnly = caller != null && targets.size() == 1 && targets.contains(caller);
            if (!selfOnly && !sender.hasPermission("repairmod.repair.others")) {
                sender.sendMessage(ChatColor.RED + "У вас нет прав чинить предметы других игроков.");
                return true;
            }
        } else {
            sender.sendMessage(ChatColor.RED + "Использование: /repair [игрок] [all]");
            return true;
        }

        if (caller != null) {
            long now = System.currentTimeMillis();
            long readyAt = repairCooldowns.getOrDefault(caller.getUniqueId(), 0L);
            if (now < readyAt) {
                long seconds = (readyAt - now + 999L) / 1000L;
                sender.sendMessage(ChatColor.RED + "Подождите " + seconds + " сек. до следующей починки.");
                return true;
            }
        }

        int repaired = 0;
        for (Player target : targets) {
            if (allItems) {
                for (ItemStack stack : target.getInventory().getStorageContents()) {
                    repaired += repairStack(stack);
                }
                for (ItemStack stack : target.getInventory().getArmorContents()) {
                    repaired += repairStack(stack);
                }
                repaired += repairStack(target.getInventory().getItemInOffHand());
            } else {
                repaired += repairStack(target.getInventory().getItemInMainHand());
            }
            target.updateInventory();
        }

        if (repaired > 0 && caller != null) {
            repairCooldowns.put(caller.getUniqueId(), System.currentTimeMillis() + REPAIR_COOLDOWN_MILLIS);
        }
        String scope = allItems ? "все предметы в инвентаре" : "предмет в руке";
        sender.sendMessage(ChatColor.GREEN + "Починено " + scope + ": " + repaired
                + " шт. у игроков: " + targets.size() + ".");
        return true;
    }

    private int repairStack(ItemStack stack) {
        if (stack == null || stack.getType().isAir() || stack.getType().getMaxDurability() <= 0) {
            return 0;
        }
        ItemMeta meta = stack.getItemMeta();
        if (!(meta instanceof Damageable damageable) || damageable.getDamage() == 0) {
            return 0;
        }
        damageable.setDamage(0);
        stack.setItemMeta(meta);
        return 1;
    }

    private boolean setHome(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Команда доступна только игроку.");
            return true;
        }
        String name = normalizeHomeName(args);
        if (name.isEmpty() || name.length() > 32) {
            sender.sendMessage(ChatColor.RED + "Название дома должно содержать от 1 до 32 символов.");
            return true;
        }
        try {
            homes.setHome(player, name);
            sender.sendMessage(ChatColor.GREEN + "Дом '" + name + "' сохранён.");
        } catch (IOException exception) {
            plugin.getLogger().severe("Could not save home for " + player.getName() + ": " + exception.getMessage());
            sender.sendMessage(ChatColor.RED + "Не удалось сохранить дом. Проверьте журнал сервера.");
        }
        return true;
    }

    private boolean home(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Команда доступна только игроку.");
            return true;
        }
        Map<String, SavedLocation> playerHomes = homes.getHomes(player.getUniqueId());
        if (playerHomes.isEmpty()) {
            sender.sendMessage(ChatColor.RED + "У вас нет домов. Сначала используйте /sethome [имя].");
            return true;
        }
        if (args.length > 0) {
            if (!teleportHome(player, normalizeHomeName(args))) {
                sender.sendMessage(ChatColor.RED + "Дом с таким названием не найден или его мир недоступен.");
            }
        } else if (playerHomes.size() == 1 && playerHomes.containsKey("home")) {
            teleportHome(player, "home");
        } else {
            openHomeMenu(player, playerHomes, 0);
        }
        return true;
    }

    private boolean teleportHome(Player player, String name) {
        SavedLocation saved = homes.getHomes(player.getUniqueId()).get(name);
        if (saved == null) {
            return false;
        }
        org.bukkit.Location location = saved.toLocation();
        if (location == null) {
            return false;
        }
        player.teleportAsync(location).thenAccept(success -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (success) {
                player.sendMessage(ChatColor.GREEN + "Вы телепортированы домой: '" + name + "'.");
            } else {
                player.sendMessage(ChatColor.RED + "Не удалось телепортироваться домой.");
            }
        }));
        return true;
    }

    private void openHomeMenu(Player player, Map<String, SavedLocation> playerHomes, int page) {
        List<String> names = new ArrayList<>(playerHomes.keySet());
        int pages = Math.max(1, (names.size() + HOME_PAGE_SIZE - 1) / HOME_PAGE_SIZE);
        if (page < 0 || page >= pages) {
            return;
        }
        int rows = names.size() > HOME_PAGE_SIZE ? 6 : Math.max(1, (names.size() + 8) / 9);
        HomeMenuHolder holder = new HomeMenuHolder(player.getUniqueId(), names, page);
        Inventory inventory = Bukkit.createInventory(holder, rows * 9, Component.empty());
        holder.setInventory(inventory);

        int from = page * HOME_PAGE_SIZE;
        int to = Math.min(from + (rows == 6 ? HOME_PAGE_SIZE : rows * 9), names.size());
        for (int index = from; index < to; index++) {
            ItemStack icon = new ItemStack(Material.CHEST);
            ItemMeta meta = icon.getItemMeta();
            meta.displayName(Component.text(names.get(index), NamedTextColor.YELLOW));
            icon.setItemMeta(meta);
            inventory.setItem(index - from, icon);
        }
        if (names.size() > HOME_PAGE_SIZE) {
            if (page > 0) {
                inventory.setItem(45, menuItem(Material.ARROW, "Предыдущая страница"));
            }
            if (to < names.size()) {
                inventory.setItem(53, menuItem(Material.ARROW, "Следующая страница"));
            }
        }
        player.openInventory(inventory);
    }

    @EventHandler
    public void onHomeMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof HomeMenuHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)
                || !holder.ownerId().equals(player.getUniqueId())
                || event.getClickedInventory() != event.getView().getTopInventory()) {
            return;
        }

        int slot = event.getRawSlot();
        if (holder.homeNames().size() > HOME_PAGE_SIZE && slot == 45 && holder.page() > 0) {
            openHomeMenu(player, homes.getHomes(player.getUniqueId()), holder.page() - 1);
        } else if (holder.homeNames().size() > HOME_PAGE_SIZE && slot == 53
                && (holder.page() + 1) * HOME_PAGE_SIZE < holder.homeNames().size()) {
            openHomeMenu(player, homes.getHomes(player.getUniqueId()), holder.page() + 1);
        } else {
            int index = holder.page() * HOME_PAGE_SIZE + slot;
            int selectableSlots = holder.homeNames().size() > HOME_PAGE_SIZE
                    ? HOME_PAGE_SIZE
                    : event.getView().getTopInventory().getSize();
            if (slot >= 0 && slot < selectableSlots
                    && index < holder.homeNames().size()) {
                player.closeInventory();
                teleportHome(player, holder.homeNames().get(index));
            }
        }
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent event) {
        backs.setBack(event.getEntity());
    }

    private boolean back(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "Команда доступна только игроку.");
            return true;
        }
        if (args.length != 0) {
            sender.sendMessage(ChatColor.RED + "Использование: /back");
            return true;
        }
        SavedLocation saved = backs.getBack(player);
        org.bukkit.Location location = saved == null ? null : saved.toLocation();
        if (location == null) {
            sender.sendMessage(ChatColor.RED + "Место вашей смерти не найдено или его мир недоступен.");
            return true;
        }
        player.teleportAsync(location).thenAccept(success -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (success) {
                player.sendMessage(ChatColor.GREEN + "Вы телепортированы в место смерти.");
            } else {
                player.sendMessage(ChatColor.RED + "Не удалось телепортироваться в место смерти.");
            }
        }));
        return true;
    }

    private boolean sendTpa(CommandSender sender, String[] args) {
        if (!(sender instanceof Player requester)) {
            sender.sendMessage(ChatColor.RED + "Команда доступна только игроку.");
            return true;
        }
        if (args.length != 1) {
            sender.sendMessage(ChatColor.RED + "Использование: /tpa <игрок>");
            return true;
        }
        Player target = Bukkit.getPlayerExact(args[0]);
        if (target == null) {
            sender.sendMessage(ChatColor.RED + "Игрок не найден или не в сети.");
            return true;
        }
        if (target.equals(requester)) {
            sender.sendMessage(ChatColor.RED + "Нельзя отправить запрос телепортации самому себе.");
            return true;
        }
        TpaRequest previous = tpaRequests.put(target.getUniqueId(), new TpaRequest(requester.getUniqueId(),
                System.currentTimeMillis() + TPA_REQUEST_MILLIS));
        if (previous != null) {
            Player previousRequester = Bukkit.getPlayer(previous.requesterId());
            if (previousRequester != null) {
                previousRequester.sendMessage(ChatColor.YELLOW + "Ваш запрос заменён новым запросом телепортации.");
            }
        }
        requester.sendMessage(ChatColor.GREEN + "Запрос телепортации отправлен игроку " + target.getName() + ".");

        Component accept = Component.text("[Принять]", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/tpaccept"))
                .hoverEvent(HoverEvent.showText(Component.text("Принять телепорт")));
        Component decline = Component.text("[Отклонить]", NamedTextColor.RED)
                .clickEvent(ClickEvent.runCommand("/tpdecline"))
                .hoverEvent(HoverEvent.showText(Component.text("Отклонить телепорт")));
        target.sendMessage(Component.text(requester.getName() + " хочет телепортироваться к вам. ")
                .append(accept)
                .append(Component.text(" "))
                .append(decline));
        return true;
    }

    private boolean answerTpa(CommandSender sender, boolean accept) {
        if (!(sender instanceof Player target)) {
            sender.sendMessage(ChatColor.RED + "Команда доступна только игроку.");
            return true;
        }
        TpaRequest request = tpaRequests.remove(target.getUniqueId());
        if (request == null) {
            sender.sendMessage(ChatColor.RED + "У вас нет активного запроса телепортации.");
            return true;
        }
        if (request.expiresAt() < System.currentTimeMillis()) {
            sender.sendMessage(ChatColor.RED + "Запрос телепортации истёк.");
            return true;
        }
        Player requester = Bukkit.getPlayer(request.requesterId());
        if (!accept) {
            sender.sendMessage(ChatColor.YELLOW + "Вы отклонили запрос телепортации.");
            if (requester != null) {
                requester.sendMessage(ChatColor.RED + "Запрос телепортации отклонён игроком " + target.getName() + ".");
            }
            return true;
        }
        if (requester == null) {
            sender.sendMessage(ChatColor.RED + "Игрок, отправивший запрос, вышел из игры.");
            return true;
        }

        requester.teleportAsync(target.getLocation()).thenAccept(success -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (success) {
                requester.sendMessage(ChatColor.GREEN + "Запрос телепортации принят.");
                target.sendMessage(ChatColor.GREEN + "Вы приняли телепорт игрока " + requester.getName() + ".");
            } else {
                requester.sendMessage(ChatColor.RED + "Не удалось выполнить телепортацию.");
                target.sendMessage(ChatColor.RED + "Не удалось телепортировать игрока.");
            }
        }));
        return true;
    }

    private boolean setTime(CommandSender sender, String name, String[] args) {
        Long time = TIMES.get(name);
        if (time == null) {
            return false;
        }
        if (!sender.hasPermission("repairmod.time")) {
            sender.sendMessage(ChatColor.RED + "У вас нет прав на изменение времени.");
            return true;
        }
        if (args.length != 0) {
            sender.sendMessage(ChatColor.RED + "Использование: /" + name);
            return true;
        }
        for (World world : Bukkit.getWorlds()) {
            long dayStart = world.getFullTime() - Math.floorMod(world.getFullTime(), 24_000L);
            world.setFullTime(dayStart + time);
        }
        sender.sendMessage(ChatColor.GREEN + "Время установлено: " + name + ".");
        return true;
    }

    private List<Player> resolvePlayers(CommandSender sender, String selector) {
        if (selector.equalsIgnoreCase("@s") && sender instanceof Player player) {
            return List.of(player);
        }
        try {
            List<Player> players = new ArrayList<>();
            for (Entity entity : Bukkit.selectEntities(sender, selector)) {
                if (entity instanceof Player player) {
                    players.add(player);
                }
            }
            return players;
        } catch (IllegalArgumentException exception) {
            Player player = Bukkit.getPlayerExact(selector);
            return player == null ? List.of() : List.of(player);
        }
    }

    private String normalizeHomeName(String[] args) {
        return String.join(" ", args).trim().toLowerCase(Locale.ROOT);
    }

    private ItemStack menuItem(Material material, String name) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text(name, NamedTextColor.YELLOW));
        item.setItemMeta(meta);
        return item;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("home") && args.length == 1 && sender instanceof Player player) {
            return homes.getHomes(player.getUniqueId()).keySet().stream()
                    .filter(home -> home.startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .toList();
        }
        if ((name.equals("tpa") || name.equals("repair")) && args.length == 1) {
            return Bukkit.getOnlinePlayers().stream()
                    .map(Player::getName)
                    .filter(playerName -> playerName.toLowerCase(Locale.ROOT)
                            .startsWith(args[0].toLowerCase(Locale.ROOT)))
                    .sorted(Comparator.naturalOrder())
                    .toList();
        }
        return List.of();
    }

    private record TpaRequest(UUID requesterId, long expiresAt) {}
}
