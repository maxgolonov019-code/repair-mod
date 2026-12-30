package com.example.repair;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

final class BadWarsManager implements Listener {
    private static final int MAX_PLAYERS = 2;
    private static final String LOOKING_TAG = "looking";
    private static final int[][] BLUE_IRON_GENERATOR = {{1, 13, 313}};
    private static final int[][] RED_IRON_GENERATOR = {{1, 13, 221}};
    private static final int[][] EMERALD_GENERATORS = {
            {5, 14, 261}, {-3, 14, 261}, {-3, 14, 273}, {5, 14, 273}
    };
    private static final int[][] DIAMOND_GENERATORS = {
            {13, 13, 250}, {-11, 13, 250}, {-11, 13, 283}, {13, 13, 283}, {1, 13, 267}
    };

    private final JavaPlugin plugin;
    private final List<UUID> players = new ArrayList<>(MAX_PLAYERS);
    private final List<BukkitTask> generatorTasks = new ArrayList<>();

    private Phase phase = Phase.IDLE;
    private World arenaWorld;
    private BukkitTask countdownTask;
    private int secondsUntilStart;

    BadWarsManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        player.removeScoreboardTag(LOOKING_TAG);
        player.removeScoreboardTag("badwars_blue");
        player.removeScoreboardTag("badwars_red");
        player.setPlayerListName(player.getName());
        player.displayName(Component.text(player.getName()));
    }

    void queuePlayer(Player player) {
        if (phase == Phase.RUNNING || phase == Phase.COUNTDOWN || players.contains(player.getUniqueId())) {
            player.sendMessage(Component.text("Сейчас нельзя присоединиться к поиску игры.", NamedTextColor.RED));
            return;
        }

        if (phase == Phase.IDLE) {
            arenaWorld = player.getWorld();
        }
        if (players.size() >= MAX_PLAYERS) {
            player.sendMessage(Component.text("Лобби уже заполнено.", NamedTextColor.RED));
            return;
        }

        Location lobby = new Location(arenaWorld, -108.0, 16.0, 142.0);
        if (!player.teleport(lobby)) {
            player.sendMessage(Component.text("Не удалось переместить вас в лобби.", NamedTextColor.RED));
            plugin.getLogger().warning("Could not teleport " + player.getName() + " to the BadWars lobby.");
            return;
        }

        player.addScoreboardTag(LOOKING_TAG);
        players.add(player.getUniqueId());
        phase = Phase.WAITING;
        player.sendMessage(Component.text("Вы добавлены в очередь BadWars (" + players.size() + "/" + MAX_PLAYERS + ").",
                NamedTextColor.GREEN));

        if (players.size() == MAX_PLAYERS) {
            startCountdown();
        } else {
            player.sendActionBar(Component.text("Ожидание второго игрока...", NamedTextColor.YELLOW));
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (phase == Phase.RUNNING || !players.remove(event.getPlayer().getUniqueId())) {
            return;
        }

        event.getPlayer().removeScoreboardTag(LOOKING_TAG);
        cancelCountdown();
        if (players.isEmpty()) {
            phase = Phase.IDLE;
            arenaWorld = null;
            return;
        }

        phase = Phase.WAITING;
        Player remainingPlayer = Bukkit.getPlayer(players.getFirst());
        if (remainingPlayer != null) {
            remainingPlayer.sendMessage(Component.text("Игрок покинул очередь. Ожидаем второго игрока.",
                    NamedTextColor.YELLOW));
            remainingPlayer.sendActionBar(Component.text("Ожидание второго игрока...", NamedTextColor.YELLOW));
        }
    }

    void shutdown() {
        cancelCountdown();
        generatorTasks.forEach(BukkitTask::cancel);
        generatorTasks.clear();
        for (UUID playerId : players) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                player.removeScoreboardTag(LOOKING_TAG);
                player.removeScoreboardTag("badwars_blue");
                player.removeScoreboardTag("badwars_red");
                player.setPlayerListName(player.getName());
                player.displayName(Component.text(player.getName()));
            }
        }
        players.clear();
        phase = Phase.IDLE;
        arenaWorld = null;
    }

    private void startCountdown() {
        phase = Phase.COUNTDOWN;
        secondsUntilStart = 5;
        showCountdown();
        countdownTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            secondsUntilStart--;
            if (secondsUntilStart <= 0) {
                cancelCountdown();
                startMatch();
            } else {
                showCountdown();
            }
        }, 20L, 20L);
    }

    private void showCountdown() {
        for (UUID playerId : players) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                player.showTitle(net.kyori.adventure.title.Title.title(
                        Component.text("Матч начнётся через " + secondsUntilStart, NamedTextColor.YELLOW),
                        Component.empty(),
                        net.kyori.adventure.title.Title.Times.times(
                                Duration.ZERO, Duration.ofSeconds(1), Duration.ZERO)));
            }
        }
    }

    private void startMatch() {
        if (players.size() != MAX_PLAYERS || arenaWorld == null) {
            resetWaitingQueue();
            return;
        }

        Player first = Bukkit.getPlayer(players.get(0));
        Player second = Bukkit.getPlayer(players.get(1));
        if (first == null || second == null) {
            resetWaitingQueue();
            return;
        }

        phase = Phase.RUNNING;
        boolean firstIsBlue = ThreadLocalRandom.current().nextBoolean();
        assignTeam(first, firstIsBlue);
        assignTeam(second, !firstIsBlue);

        teleportToTeamSpawn(first, firstIsBlue);
        teleportToTeamSpawn(second, !firstIsBlue);
        spawnInitialResources();
        startResourceGenerators();
    }

    private void assignTeam(Player player, boolean blue) {
        player.removeScoreboardTag(LOOKING_TAG);
        String teamTag = blue ? "badwars_blue" : "badwars_red";
        player.addScoreboardTag(teamTag);
        NamedTextColor color = blue ? NamedTextColor.BLUE : NamedTextColor.RED;
        String teamName = blue ? "СИНЯЯ КОМАНДА" : "КРАСНАЯ КОМАНДА";
        player.setPlayerListName((blue ? ChatColor.BLUE : ChatColor.RED) + player.getName());
        player.displayName(Component.text(player.getName(), color));
        player.sendTitle(teamName, "Матч начинается!", 5, 50, 10);
    }

    private void teleportToTeamSpawn(Player player, boolean blue) {
        Location spawn = blue
                ? new Location(arenaWorld, 1.0, 13.0, 309.0)
                : new Location(arenaWorld, 1.0, 13.0, 225.0);
        if (!player.teleport(spawn)) {
            plugin.getLogger().warning("Could not teleport " + player.getName() + " to the BadWars team spawn.");
        }
    }

    private void spawnInitialResources() {
        spawnAt(Material.IRON_INGOT, BLUE_IRON_GENERATOR);
        spawnAt(Material.IRON_INGOT, RED_IRON_GENERATOR);
        spawnAt(Material.GOLD_INGOT, BLUE_IRON_GENERATOR);
        spawnAt(Material.GOLD_INGOT, RED_IRON_GENERATOR);
        spawnAt(Material.EMERALD, EMERALD_GENERATORS);
        spawnAt(Material.DIAMOND, DIAMOND_GENERATORS);
    }

    private void startResourceGenerators() {
        scheduleGenerator(Material.IRON_INGOT, 20L, BLUE_IRON_GENERATOR);
        scheduleGenerator(Material.IRON_INGOT, 20L, RED_IRON_GENERATOR);
        scheduleGenerator(Material.GOLD_INGOT, 360L, BLUE_IRON_GENERATOR);
        scheduleGenerator(Material.GOLD_INGOT, 360L, RED_IRON_GENERATOR);
        scheduleGenerator(Material.EMERALD, 900L, EMERALD_GENERATORS);
        scheduleGenerator(Material.DIAMOND, 600L, DIAMOND_GENERATORS);
    }

    private void scheduleGenerator(Material material, long intervalTicks, int[][] positions) {
        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (phase == Phase.RUNNING && arenaWorld != null) {
                spawnAt(material, positions);
            }
        }, intervalTicks, intervalTicks);
        generatorTasks.add(task);
    }

    private void spawnAt(Material material, int[][] positions) {
        for (int[] position : positions) {
            Location location = new Location(arenaWorld, position[0], position[1], position[2]);
            Item item = arenaWorld.dropItem(location, new ItemStack(material));
            item.setVelocity(new Vector(0.0, 0.0, 0.0));
            item.setPickupDelay(0);
        }
    }

    private void resetWaitingQueue() {
        cancelCountdown();
        for (UUID playerId : players) {
            Player player = Bukkit.getPlayer(playerId);
            if (player != null) {
                player.removeScoreboardTag(LOOKING_TAG);
                player.sendMessage(Component.text("Поиск игры отменён.", NamedTextColor.RED));
            }
        }
        players.clear();
        phase = Phase.IDLE;
        arenaWorld = null;
    }

    private void cancelCountdown() {
        if (countdownTask != null) {
            countdownTask.cancel();
            countdownTask = null;
        }
    }

    private enum Phase {
        IDLE,
        WAITING,
        COUNTDOWN,
        RUNNING
    }
}
