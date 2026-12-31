package com.example.repair;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

final class BadWarsManager implements Listener {
    private static final int MAX_PLAYERS = 2;
    private static final String LOOKING_TAG = "looking";
    private static final int[][] BLUE_IRON_GENERATOR = {{1, 14, 313}};
    private static final int[][] RED_IRON_GENERATOR = {{1, 14, 222}};
    private static final int[][] EMERALD_GENERATORS = {
            {5, 15, 261}, {-3, 15, 261}, {-3, 15, 273}, {5, 15, 273}
    };
    private static final int[][] DIAMOND_GENERATORS = {
            {1, 14, 267}, {13, 14, 250}, {-11, 14, 250}, {-11, 14, 283}, {13, 14, 283}
    };

    private final JavaPlugin plugin;
    private final BadWarsBotService botService;
    private final NamespacedKey generatorResourceKey;
    private final NamespacedKey generatorLocationKey;
    private final List<Participant> players = new ArrayList<>(MAX_PLAYERS);
    private final List<BukkitTask> generatorTasks = new ArrayList<>();
    private final Scoreboard scoreboard;
    private final Team blueTeam;
    private final Team redTeam;
    private final Map<String, String> previousTeams = new HashMap<>();
    private final Set<String> managedEntries = new HashSet<>();

    private Phase phase = Phase.IDLE;
    private World arenaWorld;
    private BukkitTask countdownTask;
    private int secondsUntilStart;
    private int diamondGeneratorCursor;

    BadWarsManager(JavaPlugin plugin, BadWarsBotService botService) {
        this.plugin = plugin;
        this.botService = botService;
        generatorResourceKey = new NamespacedKey(plugin, "badwars_generator_resource");
        generatorLocationKey = new NamespacedKey(plugin, "badwars_generator_location");
        scoreboard = Bukkit.getScoreboardManager().getMainScoreboard();
        blueTeam = getOrCreateTeam("repairbw_blue", ChatColor.BLUE);
        redTeam = getOrCreateTeam("repairbw_red", ChatColor.RED);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        player.removeScoreboardTag(LOOKING_TAG);
        player.removeScoreboardTag("badwars_blue");
        player.removeScoreboardTag("badwars_red");
        removeFromGameTeam(player.getName());
        player.setPlayerListName(player.getName());
        player.displayName(Component.text(player.getName()));
    }

    void queuePlayer(Player player) {
        if (phase == Phase.RUNNING || phase == Phase.COUNTDOWN
                || players.stream().anyMatch(participant -> !participant.isBot()
                && participant.player().getUniqueId().equals(player.getUniqueId()))) {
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

        Location lobby = new Location(arenaWorld, -108.0, 17.0, 142.0);
        if (!player.teleport(lobby)) {
            player.sendMessage(Component.text("Не удалось переместить вас в лобби.", NamedTextColor.RED));
            plugin.getLogger().warning("Could not teleport " + player.getName() + " to the BadWars lobby.");
            return;
        }

        player.addScoreboardTag(LOOKING_TAG);
        players.add(new Participant(player, null));
        phase = Phase.WAITING;

        if (players.size() == 1) {
            Optional<BadWarsBot> testBot = botService.spawn(lobby, player);
            testBot.ifPresent(bot -> {
                Player botPlayer = bot.player();
                botPlayer.addScoreboardTag(LOOKING_TAG);
                players.add(new Participant(botPlayer, bot));
            });
        }

        player.sendMessage(Component.text("Вы добавлены в очередь BadWars (" + players.size() + "/" + MAX_PLAYERS + ").",
                NamedTextColor.GREEN));
        if (players.size() == MAX_PLAYERS && players.get(1).isBot()) {
            player.sendMessage(Component.text("Тестовый бот добавлен в очередь.", NamedTextColor.GRAY));
        }

        if (players.size() == MAX_PLAYERS) {
            startCountdown();
        } else {
            player.sendActionBar(Component.text("Ожидание второго игрока...", NamedTextColor.YELLOW));
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        if (phase != Phase.RUNNING && players.stream().anyMatch(participant ->
                !participant.isBot() && participant.player().getUniqueId().equals(event.getPlayer().getUniqueId()))) {
            resetWaitingQueue();
        }
    }

    void shutdown() {
        cancelCountdown();
        generatorTasks.forEach(BukkitTask::cancel);
        generatorTasks.clear();
        for (Participant participant : List.copyOf(players)) {
            clearParticipant(participant, false);
        }
        players.clear();
        botService.shutdown();
        restoreScoreboardTeams();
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
        for (Participant participant : players) {
            participant.player().showTitle(net.kyori.adventure.title.Title.title(
                    Component.text("Матч начнётся через " + secondsUntilStart, NamedTextColor.YELLOW),
                    Component.empty(),
                    net.kyori.adventure.title.Title.Times.times(
                            Duration.ZERO, Duration.ofSeconds(1), Duration.ZERO)));
            }
    }

    private void startMatch() {
        if (players.size() != MAX_PLAYERS || arenaWorld == null) {
            resetWaitingQueue();
            return;
        }

        Participant first = players.get(0);
        Participant second = players.get(1);
        if (!first.isAvailable() || !second.isAvailable()) {
            resetWaitingQueue();
            return;
        }

        phase = Phase.RUNNING;
        boolean firstIsBlue = ThreadLocalRandom.current().nextBoolean();
        assignTeam(first, firstIsBlue);
        assignTeam(second, !firstIsBlue);

        boolean firstTeleported = teleportToTeamSpawn(first, firstIsBlue);
        boolean secondTeleported = teleportToTeamSpawn(second, !firstIsBlue);
        if (!firstTeleported || !secondTeleported) {
            resetWaitingQueue();
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (phase != Phase.RUNNING) {
                return;
            }
            if (!isAtTeamSpawn(first, firstIsBlue) || !isAtTeamSpawn(second, !firstIsBlue)) {
                plugin.getLogger().warning("BadWars resources were not started because a participant did not reach their team island.");
                resetWaitingQueue();
                return;
            }
            clearGeneratorResources();
            spawnInitialResources();
            startResourceGenerators();
        });
    }

    private void assignTeam(Participant participant, boolean blue) {
        Player player = participant.player();
        player.removeScoreboardTag(LOOKING_TAG);
        String teamTag = blue ? "badwars_blue" : "badwars_red";
        player.addScoreboardTag(teamTag);
        NamedTextColor color = blue ? NamedTextColor.BLUE : NamedTextColor.RED;
        String teamName = blue ? "СИНЯЯ КОМАНДА" : "КРАСНАЯ КОМАНДА";
        addToGameTeam(player.getName(), blue ? blueTeam : redTeam);
        player.setPlayerListName((blue ? ChatColor.BLUE : ChatColor.RED) + player.getName());
        player.displayName(Component.text(player.getName(), color));
        player.sendTitle(teamName, "Матч начинается!", 5, 50, 10);
    }

    private boolean teleportToTeamSpawn(Participant participant, boolean blue) {
        Player player = participant.player();
        Location spawn = teamSpawn(blue);
        if (participant.isBot()) {
            participant.bot().teleport(spawn);
            return true;
        } else if (!player.teleport(spawn)) {
            plugin.getLogger().warning("Could not teleport " + player.getName() + " to the BadWars team spawn.");
            return false;
        }
        return true;
    }

    private Location teamSpawn(boolean blue) {
        return blue
                ? new Location(arenaWorld, 1.0, 14.0, 309.0)
                : new Location(arenaWorld, 1.0, 14.0, 225.0);
    }

    private boolean isAtTeamSpawn(Participant participant, boolean blue) {
        if (!participant.isAvailable()) {
            return false;
        }
        Player player = participant.player();
        Location location = player.getLocation();
        Location spawn = teamSpawn(blue);
        return location.getWorld() == arenaWorld
                && location.getBlockX() == spawn.getBlockX()
                && location.getBlockY() == spawn.getBlockY()
                && location.getBlockZ() == spawn.getBlockZ();
    }

    private void spawnInitialResources() {
        spawnAt(Material.IRON_INGOT, BLUE_IRON_GENERATOR);
        spawnAt(Material.IRON_INGOT, RED_IRON_GENERATOR);
        spawnAt(Material.GOLD_INGOT, BLUE_IRON_GENERATOR);
        spawnAt(Material.GOLD_INGOT, RED_IRON_GENERATOR);
        spawnAt(Material.EMERALD, EMERALD_GENERATORS);
        spawnAt(Material.DIAMOND, DIAMOND_GENERATORS);
    }

    private void clearGeneratorResources() {
        for (Item item : arenaWorld.getEntitiesByClass(Item.class)) {
            if (item.getPersistentDataContainer().has(generatorResourceKey, PersistentDataType.BYTE)) {
                item.remove();
            }
        }
        clearResourcesAt(BLUE_IRON_GENERATOR);
        clearResourcesAt(RED_IRON_GENERATOR);
        clearResourcesAt(EMERALD_GENERATORS);
        clearResourcesAt(DIAMOND_GENERATORS);
    }

    private void clearResourcesAt(int[][] positions) {
        for (int[] position : positions) {
            Location center = new Location(arenaWorld,
                    position[0] + 0.5, position[1] + 0.5, position[2] + 0.5);
            for (var entity : arenaWorld.getNearbyEntities(center, 1.5, 1.5, 1.5)) {
                if (entity instanceof Item item && isGeneratorResource(item.getItemStack().getType())) {
                    item.remove();
                }
            }
        }
    }

    private boolean isGeneratorResource(Material material) {
        return material == Material.IRON_INGOT
                || material == Material.GOLD_INGOT
                || material == Material.EMERALD
                || material == Material.DIAMOND;
    }

    private void startResourceGenerators() {
        scheduleGenerator(Material.IRON_INGOT, 20L, BLUE_IRON_GENERATOR);
        scheduleGenerator(Material.IRON_INGOT, 20L, RED_IRON_GENERATOR);
        scheduleGenerator(Material.GOLD_INGOT, 360L, BLUE_IRON_GENERATOR);
        scheduleGenerator(Material.GOLD_INGOT, 360L, RED_IRON_GENERATOR);
        scheduleGenerator(Material.EMERALD, 80L * 20L, EMERALD_GENERATORS);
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
        int startIndex = material == Material.DIAMOND ? diamondGeneratorCursor : 0;

        for (int offset = 0; offset < positions.length; offset++) {
            int positionIndex = (startIndex + offset) % positions.length;
            int[] position = positions[positionIndex];
            String positionKey = generatorLocation(position);
            String countScope = isTeamResource(material) ? positionKey : null;
            if (countGeneratedResources(material, countScope) >= resourceLimit(material)
                    || (!isTeamResource(material) && countGeneratedResources(material, positionKey) > 0)) {
                continue;
            }
            Location location = new Location(arenaWorld,
                    position[0] + 0.5, position[1] + 0.5, position[2] + 0.5);
            Item item = arenaWorld.dropItem(location, new ItemStack(material));
            item.getPersistentDataContainer().set(generatorResourceKey, PersistentDataType.BYTE, (byte) 1);
            item.getPersistentDataContainer().set(generatorLocationKey, PersistentDataType.STRING, positionKey);
            item.setVelocity(new Vector(0.0, 0.0, 0.0));
            item.setPickupDelay(0);
            if (material == Material.DIAMOND) {
                diamondGeneratorCursor = (positionIndex + 1) % positions.length;
            }
        }
    }

    private int countGeneratedResources(Material material, String generatorLocation) {
        int count = 0;
        for (Item item : arenaWorld.getEntitiesByClass(Item.class)) {
            if (item.getItemStack().getType() != material
                    || !item.getPersistentDataContainer().has(generatorResourceKey, PersistentDataType.BYTE)) {
                continue;
            }
            if (generatorLocation != null && !generatorLocation.equals(
                    item.getPersistentDataContainer().get(generatorLocationKey, PersistentDataType.STRING))) {
                continue;
            }
            count += item.getItemStack().getAmount();
        }
        return count;
    }

    private boolean isTeamResource(Material material) {
        return material == Material.IRON_INGOT || material == Material.GOLD_INGOT;
    }

    private String generatorLocation(int[] position) {
        return position[0] + ":" + position[1] + ":" + position[2];
    }

    private int resourceLimit(Material material) {
        return switch (material) {
            case IRON_INGOT -> 40;
            case GOLD_INGOT -> 8;
            case EMERALD, DIAMOND -> 4;
            default -> throw new IllegalArgumentException("Unsupported BadWars generator resource: " + material);
        };
    }

    private void resetWaitingQueue() {
        cancelCountdown();
        for (Participant participant : List.copyOf(players)) {
            Player player = participant.player();
            clearParticipant(participant, true);
            if (!participant.isBot() && player.isOnline()) {
                player.sendMessage(Component.text("Поиск игры отменён.", NamedTextColor.RED));
            }
        }
        players.clear();
        phase = Phase.IDLE;
        arenaWorld = null;
    }

    private Team getOrCreateTeam(String name, ChatColor color) {
        Team team = scoreboard.getTeam(name);
        if (team == null) {
            team = scoreboard.registerNewTeam(name);
        }
        team.setColor(color);
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
        return team;
    }

    private void addToGameTeam(String entry, Team team) {
        Team previous = scoreboard.getEntryTeam(entry);
        if (previous != null && previous != team) {
            previousTeams.putIfAbsent(entry, previous.getName());
            previous.removeEntry(entry);
        }
        team.addEntry(entry);
        managedEntries.add(entry);
    }

    private void removeFromGameTeam(String entry) {
        Team team = scoreboard.getEntryTeam(entry);
        if (team == blueTeam || team == redTeam) {
            team.removeEntry(entry);
            managedEntries.remove(entry);
            String previousName = previousTeams.remove(entry);
            Team previous = previousName == null ? null : scoreboard.getTeam(previousName);
            if (previous != null) {
                previous.addEntry(entry);
            }
        }
    }

    private void clearParticipant(Participant participant, boolean removeTeam) {
        Player player = participant.player();
        player.removeScoreboardTag(LOOKING_TAG);
        player.removeScoreboardTag("badwars_blue");
        player.removeScoreboardTag("badwars_red");
        if (removeTeam) {
            removeFromGameTeam(player.getName());
        }
        if (participant.isBot()) {
            botService.remove(participant.bot());
        } else if (player.isOnline()) {
            player.setPlayerListName(player.getName());
            player.displayName(Component.text(player.getName()));
        }
    }

    private void restoreScoreboardTeams() {
        for (String entry : Set.copyOf(managedEntries)) {
            removeFromGameTeam(entry);
        }
        for (Team team : List.of(blueTeam, redTeam)) {
            if (scoreboard.getTeam(team.getName()) == team) {
                team.unregister();
            }
        }
        managedEntries.clear();
        previousTeams.clear();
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

    private record Participant(Player player, BadWarsBot bot) {
        private boolean isBot() {
            return bot != null;
        }

        private boolean isAvailable() {
            return isBot() ? bot.isValid() : player.isOnline();
        }
    }
}
