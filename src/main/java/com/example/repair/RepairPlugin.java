package com.example.repair;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;

public final class RepairPlugin extends JavaPlugin {
    private HomeStorage homeStorage;
    private BackStorage backStorage;
    private CommandHandler commandHandler;
    private BadWarsBotService badWarsBotService;
    private BadWarsManager badWarsManager;

    @Override
    public void onEnable() {
        homeStorage = new HomeStorage(this);
        backStorage = new BackStorage(this);
        homeStorage.load();
        backStorage.load();

        commandHandler = new CommandHandler(this, homeStorage, backStorage);
        badWarsBotService = new BadWarsBotService(this);
        badWarsManager = new BadWarsManager(this, badWarsBotService);
        Bukkit.getPluginManager().registerEvents(commandHandler, this);
        Bukkit.getPluginManager().registerEvents(new VoidRescueListener(this), this);
        Bukkit.getPluginManager().registerEvents(badWarsBotService, this);
        Bukkit.getPluginManager().registerEvents(badWarsManager, this);
        Bukkit.getPluginManager().registerEvents(new CompassMenuListener(this, badWarsManager), this);

        for (String command : new String[]{
                "repair", "sethome", "home", "back", "tpa", "tpaccept", "tpdecline",
                "day", "noon", "sunset", "night", "midnight", "dawn", "sunrise"
        }) {
            if (getCommand(command) == null) {
                getLogger().severe("Missing command declaration in plugin.yml: " + command);
                Bukkit.getPluginManager().disablePlugin(this);
                return;
            }
            getCommand(command).setExecutor(commandHandler);
            getCommand(command).setTabCompleter(commandHandler);
        }

        getLogger().info("Repair Plugin enabled.");
    }

    @Override
    public void onDisable() {
        if (badWarsManager != null) {
            badWarsManager.shutdown();
        }
        if (badWarsBotService != null) {
            badWarsBotService.shutdown();
        }
        if (homeStorage != null) {
            homeStorage.save();
        }
        if (backStorage != null) {
            backStorage.save();
        }
    }
}
