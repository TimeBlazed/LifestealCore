package com.lifesteal.core.listener;

import com.lifesteal.core.LifestealCore;
import com.lifesteal.core.manager.DataManager;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemStack;

public class PlayerListener implements Listener {
    private final LifestealCore plugin;

    public PlayerListener(LifestealCore plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        DataManager.PlayerData data = plugin.getDataManager().getData(player);

        // Back from a deathban (0 hearts): give them their hearts back
        if (data.currentHearts <= 0) {
            int revive = plugin.getConfigManager().reviveHearts;
            data.currentHearts = revive > 0 ? Math.min(revive, data.maxHearts) : data.maxHearts;
            plugin.getDataManager().savePlayer(player);
            player.sendMessage(LifestealCore.fmt("<green><bold>❤ <gray>Your deathban is over. You're back with <red>"
                    + data.currentHearts + " ❤<gray>."));
        }
        plugin.getDataManager().syncHeartsToPlayer(player);
    }

    // Respawning can reset the health bar, so set it to the player's hearts again
    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                plugin.getDataManager().syncHeartsToPlayer(player);
                player.setHealth(player.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue());
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.getDataManager().savePlayer(event.getPlayer());
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        Action action = event.getAction();
        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            ItemStack item = event.getItem();
            if (plugin.getDataManager().isPhysicalHeart(item)) {
                event.setCancelled(true);
                DataManager.PlayerData data = plugin.getDataManager().getData(player);

                // Can't go past max hearts (default + prestige). The item is NOT used up.
                if (data.currentHearts >= data.maxHearts) {
                    player.sendMessage(LifestealCore.fmt("<red><bold>✖ <gray>You're already at your max of <red>"
                            + data.maxHearts + " ❤<gray>. Prestige to raise your max!"));
                    return;
                }

                item.setAmount(item.getAmount() - 1);
                data.currentHearts++;
                plugin.getDataManager().syncHeartsToPlayer(player);
                plugin.getDataManager().savePlayer(player);
                player.sendMessage(LifestealCore.fmt("<green><bold>❤ +1 Heart consumed into your health bar! <gray>("
                        + data.currentHearts + "/" + data.maxHearts + ")"));
            }
        }
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        Player victim = event.getEntity();
        // NPCs are fake players: they never lose hearts, and killing one never gives a heart
        if (com.lifesteal.core.listener.CombatListener.isNpc(victim)) return;
        Player killer = victim.getKiller();
        if (killer != null && com.lifesteal.core.listener.CombatListener.isNpc(killer)) killer = null;

        // Killed for combat logging with heart-penalty turned off: no heart is lost or stolen
        if (plugin.getCombatListener().isCombatLogging(victim.getUniqueId())
                && !plugin.getConfigManager().heartPenaltyOnLog) {
            return;
        }

        DataManager.PlayerData vData = plugin.getDataManager().getData(victim);

        // Victim loses 1 heart
        vData.currentHearts = Math.max(0, vData.currentHearts - 1);
        plugin.getDataManager().syncHeartsToPlayer(victim);
        plugin.getDataManager().savePlayer(victim);

        // Killer gains 1 heart (either directly or as physical item drop/deposit)
        if (killer != null && plugin.getConfigManager().pvpHeartSteal && killer != victim) {
            plugin.getDataManager().giveOrDropHeart(killer, 1);
            killer.sendMessage(LifestealCore.fmt("<green><bold>❤ +1 HEART! <gray>You defeated <red>" + victim.getName() + "<gray>!"));
        }

        // Out of hearts: deathban (1 day by default, set by deathban-hours in config.yml)
        if (vData.currentHearts <= 0) {
            int hours = Math.max(1, plugin.getConfigManager().deathbanHours);
            String reason = "You ran out of Lifesteal hearts! Come back in " + hours + " hour(s).";
            victim.ban(reason, java.time.Duration.ofHours(hours), "LifestealCore", false);
            // Kick on the next tick (kicking during the death itself can glitch)
            org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> {
                if (victim.isOnline()) victim.kick(LifestealCore.fmt("<red>" + reason));
            });
        }
    }
}
