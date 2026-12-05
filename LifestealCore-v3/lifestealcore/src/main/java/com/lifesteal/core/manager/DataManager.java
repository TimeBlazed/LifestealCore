package com.lifesteal.core.manager;

import com.lifesteal.core.LifestealCore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class DataManager {
    private final LifestealCore plugin;
    private final File dataFolder;
    private final Map<UUID, PlayerData> cache = new HashMap<>();
    private final NamespacedKey heartKey;

    public static class PlayerData {
        public String lastKnownName;
        public int currentHearts;
        public int maxHearts;
        public int prestigeLevel;
        public String peakDate;
        public boolean depositToInventory = false; // false = Health Bar, true = Inventory
        public boolean consumeFromInventory = true; // true = Inventory, false = Health Bar
        public long lastKillTime = 0;

        public PlayerData(String name, int current, int max, int prestige, String peak, boolean depInv, boolean conInv) {
            this.lastKnownName = name;
            this.currentHearts = current;
            this.maxHearts = max;
            this.prestigeLevel = prestige;
            this.peakDate = peak;
            this.depositToInventory = depInv;
            this.consumeFromInventory = conInv;
        }
    }

    public DataManager(LifestealCore plugin) {
        this.plugin = plugin;
        this.dataFolder = new File(plugin.getDataFolder(), "userdata");
        if (!dataFolder.exists()) dataFolder.mkdirs();
        this.heartKey = new NamespacedKey(plugin, "lifesteal_heart_item");
    }

    public PlayerData getData(Player player) {
        PlayerData data = cache.computeIfAbsent(player.getUniqueId(), uuid -> loadFromFile(player));
        data.lastKnownName = player.getName();
        refreshMaxHearts(data);
        return data;
    }

    /**
     * Max hearts formula: default max hearts (from /lsconfig) + prestige level,
     * never above the server's absolute max. Example: 15 default + prestige 1 = 16.
     */
    public int calculateMaxHearts(PlayerData data) {
        ConfigManager cfg = plugin.getConfigManager();
        int max = cfg.defaultMaxHearts + Math.max(0, data.prestigeLevel);
        return Math.max(1, Math.min(cfg.absoluteMaxHearts, max));
    }

    /** Recalculates max hearts from the formula and makes sure current hearts never go above it. */
    public void refreshMaxHearts(PlayerData data) {
        data.maxHearts = calculateMaxHearts(data);
        if (data.currentHearts > data.maxHearts) data.currentHearts = data.maxHearts;
    }

    /** How many physical heart items the player is carrying. */
    public int countPhysicalHearts(Player player) {
        int total = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (isPhysicalHeart(item)) total += item.getAmount();
        }
        return total;
    }

    /** Removes this many physical heart items from the player's inventory. */
    public void removePhysicalHearts(Player player, int amount) {
        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length && amount > 0; i++) {
            ItemStack item = contents[i];
            if (!isPhysicalHeart(item)) continue;
            int take = Math.min(amount, item.getAmount());
            item.setAmount(item.getAmount() - take);
            amount -= take;
            if (item.getAmount() <= 0) contents[i] = null;
        }
        player.getInventory().setContents(contents);
    }

    /** Gives physical heart items, dropping any that don't fit. */
    public void givePhysicalHearts(Player player, int amount) {
        if (amount <= 0) return;
        for (ItemStack drop : player.getInventory().addItem(createPhysicalHeart(amount)).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), drop);
        }
    }

    private PlayerData loadFromFile(Player player) {
        File file = new File(dataFolder, player.getUniqueId().toString() + ".yml");
        int defMax = plugin.getConfigManager().defaultMaxHearts;
        if (!file.exists()) {
            String date = java.time.LocalDate.now().toString();
            return new PlayerData(player.getName(), defMax, defMax, 0, date, false, true);
        }
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        String name = cfg.getString("player-name", player.getName());
        int current = cfg.getInt("current-hearts", defMax);
        int max = cfg.getInt("max-hearts", defMax);
        int prestige = cfg.getInt("prestige-level", 0);
        String peak = cfg.getString("peak-date", java.time.LocalDate.now().toString());
        boolean depInv = cfg.getBoolean("deposit-to-inventory", false);
        boolean conInv = cfg.getBoolean("consume-from-inventory", true);
        return new PlayerData(name, current, max, prestige, peak, depInv, conInv);
    }

    /**
     * Makes the player's health bar match their CURRENT hearts. Losing a heart on death
     * shrinks the bar; max hearts is only the limit current hearts can grow to.
     */
    public void syncHeartsToPlayer(Player player) {
        PlayerData data = getData(player); // also recalculates max hearts
        double barHealth = Math.max(1, data.currentHearts) * 2.0;
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        if (attr != null) {
            attr.setBaseValue(barHealth);
        }
        if (!player.isDead() && player.getHealth() > barHealth) {
            player.setHealth(barHealth);
        }
    }

    public ItemStack createPhysicalHeart(int amount) {
        ItemStack item = new ItemStack(Material.RED_DYE, amount);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(LifestealCore.fmt("<red><bold>❤ Lifesteal Heart ❤"));
            meta.lore(List.of(
                    LifestealCore.fmt("<gray>A pulsing container of life force."),
                    LifestealCore.fmt("<yellow>▸ Right-Click to consume & gain +1 Heart!"),
                    LifestealCore.fmt("<dark_gray>Can also be stored or traded.")
            ));
            meta.getPersistentDataContainer().set(heartKey, PersistentDataType.BYTE, (byte) 1);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        return item;
    }

    public boolean isPhysicalHeart(ItemStack item) {
        if (item == null || item.getType() != Material.RED_DYE || !item.hasItemMeta()) return false;
        ItemMeta meta = item.getItemMeta();
        return meta.getPersistentDataContainer().has(heartKey, PersistentDataType.BYTE);
    }

    /**
     * Gives hearts. With "Health Bar" chosen, they're added to current hearts but never
     * past max hearts (default + prestige); any extra become physical heart items.
     * With "Inventory" chosen, they're always given as physical heart items.
     */
    public void giveOrDropHeart(Player player, int amount) {
        PlayerData data = getData(player);
        if (data.depositToInventory) {
            givePhysicalHearts(player, amount);
            player.sendMessage(LifestealCore.fmt("<green><bold>✔ <gray>Received <red>+" + amount + " Physical Heart(s) <gray>in your inventory/drops!"));
            return;
        }

        int room = Math.max(0, data.maxHearts - data.currentHearts);
        int toBar = Math.min(amount, room);
        int extra = amount - toBar;

        if (toBar > 0) {
            data.currentHearts += toBar;
            syncHeartsToPlayer(player);
            savePlayer(player);
            player.sendMessage(LifestealCore.fmt("<green><bold>❤ +<red>" + toBar + " Heart(s) <gray>added to your health bar!"));
        }
        if (extra > 0) {
            givePhysicalHearts(player, extra);
            player.sendMessage(LifestealCore.fmt("<yellow>⚠ You're at your max of <red>" + data.maxHearts
                    + " ❤<yellow>, so <red>" + extra + " <yellow>heart(s) were given as items. Prestige to raise your max!"));
        }
    }

    public void savePlayer(Player player) {
        PlayerData data = cache.get(player.getUniqueId());
        if (data == null) return;
        File file = new File(dataFolder, player.getUniqueId().toString() + ".yml");
        FileConfiguration cfg = YamlConfiguration.loadConfiguration(file);
        cfg.set("player-name", player.getName());
        cfg.set("current-hearts", data.currentHearts);
        cfg.set("max-hearts", data.maxHearts);
        cfg.set("prestige-level", data.prestigeLevel);
        cfg.set("peak-date", data.peakDate);
        cfg.set("deposit-to-inventory", data.depositToInventory);
        cfg.set("consume-from-inventory", data.consumeFromInventory);
        try {
            cfg.save(file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    public void saveAllSync() {
        for (UUID uuid : cache.keySet()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null) savePlayer(p);
        }
    }
}
