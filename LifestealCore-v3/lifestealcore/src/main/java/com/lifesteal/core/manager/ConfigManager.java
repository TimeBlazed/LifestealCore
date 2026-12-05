package com.lifesteal.core.manager;

import com.lifesteal.core.LifestealCore;
import org.bukkit.configuration.file.FileConfiguration;

public class ConfigManager {
    private final LifestealCore plugin;

    public int defaultMaxHearts = 15;
    public int absoluteMaxHearts = 30;
    public int prestigeBaseCost = 15;
    public int prestigeCostMultiplier = 10;
    public boolean pvpHeartSteal = true;
    public long killCooldownSeconds = 300;
    public boolean prestigeAnimation = true;
    public int deathbanHours = 24;
    public int reviveHearts = 0; // 0 = come back with full max hearts

    public int combatTimerSeconds = 25;
    public boolean punishOnLogout = true;
    public boolean heartPenaltyOnLog = true;
    public boolean itemsDropOnLogout = true;
    public boolean blockCommands = true;
    public boolean blockFlight = true;
    public String combatSubtitleMsg = "<red><bold>COMBAT TAGGED: <yellow>{time}s";
    public boolean blockSpawnEntry = true;
    public String spawnRegionName = "spawnzone";
    public String spawnBlockedMsg = "<red><bold>✖ <gray>You can't enter spawn while in combat!";

    public ConfigManager(LifestealCore plugin) {
        this.plugin = plugin;
        loadConfigValues();
    }

    public void loadConfigValues() {
        plugin.reloadConfig();
        FileConfiguration c = plugin.getConfig();

        c.addDefault("lifesteal.default-max-hearts", 15);
        c.addDefault("lifesteal.absolute-max-hearts", 30);
        c.addDefault("lifesteal.prestige-base-cost", 15);
        c.addDefault("lifesteal.prestige-cost-multiplier", 10);
        c.addDefault("lifesteal.pvp-heart-steal", true);
        c.addDefault("lifesteal.kill-cooldown-seconds", 300);
        c.addDefault("lifesteal.prestige-animation", true);
        c.addDefault("lifesteal.deathban-hours", 24);
        c.addDefault("lifesteal.revive-hearts", 0);

        c.addDefault("combatlog.timer-seconds", 25);
        c.addDefault("combatlog.punish-on-logout", true);
        c.addDefault("combatlog.heart-penalty", true);
        c.addDefault("combatlog.items-drop-on-logout", true);
        c.addDefault("combatlog.block-commands", true);
        c.addDefault("combatlog.block-flight", true);
        c.addDefault("combatlog.subtitle-message", "<red><bold>COMBAT TAGGED: <yellow>{time}s");
        c.addDefault("combatlog.block-spawn-entry", true);
        c.addDefault("combatlog.spawn-region", "spawnzone");
        c.addDefault("combatlog.spawn-blocked-message", "<red><bold>✖ <gray>You can't enter spawn while in combat!");

        c.options().copyDefaults(true);
        plugin.saveConfig();

        defaultMaxHearts = c.getInt("lifesteal.default-max-hearts", 15);
        absoluteMaxHearts = c.getInt("lifesteal.absolute-max-hearts", 30);
        prestigeBaseCost = c.getInt("lifesteal.prestige-base-cost", 15);
        prestigeCostMultiplier = c.getInt("lifesteal.prestige-cost-multiplier", 10);
        pvpHeartSteal = c.getBoolean("lifesteal.pvp-heart-steal", true);
        killCooldownSeconds = c.getLong("lifesteal.kill-cooldown-seconds", 300);
        prestigeAnimation = c.getBoolean("lifesteal.prestige-animation", true);
        deathbanHours = c.getInt("lifesteal.deathban-hours", 24);
        reviveHearts = c.getInt("lifesteal.revive-hearts", 0);

        combatTimerSeconds = c.getInt("combatlog.timer-seconds", 25);
        punishOnLogout = c.getBoolean("combatlog.punish-on-logout", true);
        heartPenaltyOnLog = c.getBoolean("combatlog.heart-penalty", true);
        itemsDropOnLogout = c.getBoolean("combatlog.items-drop-on-logout", true);
        blockCommands = c.getBoolean("combatlog.block-commands", true);
        blockFlight = c.getBoolean("combatlog.block-flight", true);
        combatSubtitleMsg = c.getString("combatlog.subtitle-message", "<red><bold>COMBAT TAGGED: <yellow>{time}s");
        blockSpawnEntry = c.getBoolean("combatlog.block-spawn-entry", true);
        spawnRegionName = c.getString("combatlog.spawn-region", "spawnzone");
        spawnBlockedMsg = c.getString("combatlog.spawn-blocked-message", "<red><bold>✖ <gray>You can't enter spawn while in combat!");
    }

    public void saveConfigValues() {
        FileConfiguration c = plugin.getConfig();
        c.set("lifesteal.default-max-hearts", defaultMaxHearts);
        c.set("lifesteal.absolute-max-hearts", absoluteMaxHearts);
        c.set("lifesteal.prestige-base-cost", prestigeBaseCost);
        c.set("lifesteal.prestige-cost-multiplier", prestigeCostMultiplier);
        c.set("lifesteal.pvp-heart-steal", pvpHeartSteal);
        c.set("lifesteal.kill-cooldown-seconds", killCooldownSeconds);
        c.set("lifesteal.prestige-animation", prestigeAnimation);
        c.set("lifesteal.deathban-hours", deathbanHours);
        c.set("lifesteal.revive-hearts", reviveHearts);

        c.set("combatlog.timer-seconds", combatTimerSeconds);
        c.set("combatlog.punish-on-logout", punishOnLogout);
        c.set("combatlog.heart-penalty", heartPenaltyOnLog);
        c.set("combatlog.items-drop-on-logout", itemsDropOnLogout);
        c.set("combatlog.block-commands", blockCommands);
        c.set("combatlog.block-flight", blockFlight);
        c.set("combatlog.subtitle-message", combatSubtitleMsg);
        c.set("combatlog.block-spawn-entry", blockSpawnEntry);
        c.set("combatlog.spawn-region", spawnRegionName);
        c.set("combatlog.spawn-blocked-message", spawnBlockedMsg);
        plugin.saveConfig();
    }
}
