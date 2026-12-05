package com.lifesteal.core.listener;
import com.lifesteal.core.LifestealCore;
import com.lifesteal.core.manager.RegionHelper;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.AbstractWindCharge;
import org.bukkit.entity.EnderPearl;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class CombatListener implements Listener {
    private final LifestealCore plugin;
    // Who each player is fighting: player -> (opponent -> time that fight's timer runs out).
    // Every fight has its own timer, so ending one fight never ends another.
    private final Map<UUID, Map<UUID, Long>> fights = new HashMap<>();
    // Players being killed right now for logging out in combat (read by PlayerListener.onDeath)
    private final Set<UUID> combatLoggers = new HashSet<>();
    // Players other plugins made immune (e.g. LifestealEvents during a tournament match):
    // they never get combat tagged, so leaving isn't a combat log and teleports aren't blocked.
    private final Set<UUID> immune = new HashSet<>();
    private BukkitTask tickerTask;
    private final RegionHelper regions;

    public CombatListener(LifestealCore plugin) {
        this.plugin = plugin;
        this.regions = new RegionHelper(plugin);
        startSubtitleTicker();
    }

    /** Starts (or refreshes) the fight between these two players, for both of them. */
    public void tagFight(Player a, Player b) {
        if (immune.contains(a.getUniqueId()) || immune.contains(b.getUniqueId())) return;
        long expire = System.currentTimeMillis() + (plugin.getConfigManager().combatTimerSeconds * 1000L);
        fights.computeIfAbsent(a.getUniqueId(), k -> new HashMap<>()).put(b.getUniqueId(), expire);
        fights.computeIfAbsent(b.getUniqueId(), k -> new HashMap<>()).put(a.getUniqueId(), expire);
    }

    /**
     * Puts a player in combat without a specific opponent (wind charge or ender pearl damage).
     * Stored as a "fight" against themselves, with its own timer, so it never touches
     * their real fights and simply runs out on its own.
     */
    public void tagSolo(Player player) {
        if (immune.contains(player.getUniqueId())) return;
        long expire = System.currentTimeMillis() + (plugin.getConfigManager().combatTimerSeconds * 1000L);
        fights.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>()).put(player.getUniqueId(), expire);
    }

    /** Kept so anything that used the old method still works. Same as tagSolo. */
    public void tagPlayer(Player player) {
        tagSolo(player);
    }

    /** Turns combat immunity on/off. Turning it on also ends any fight they're in. */
    public void setImmune(UUID uuid, boolean value) {
        if (value) {
            immune.add(uuid);
            endAllFightsWith(uuid);
        } else {
            immune.remove(uuid);
        }
    }

    public boolean isImmune(UUID uuid) {
        return immune.contains(uuid);
    }

    /** Citizens (and most NPC plugins) mark their NPCs with "NPC" metadata. */
    public static boolean isNpc(Entity entity) {
        return entity != null && entity.hasMetadata("NPC");
    }

    /** The time this player's last remaining fight runs out (0 = not fighting anyone). */
    private long latestExpiry(UUID uuid) {
        Map<UUID, Long> opponents = fights.get(uuid);
        if (opponents == null) return 0L;
        long latest = 0L;
        for (long expire : opponents.values()) latest = Math.max(latest, expire);
        return latest;
    }

    public boolean isInCombat(Player player) {
        return latestExpiry(player.getUniqueId()) > System.currentTimeMillis();
    }

    /** True while a player is being killed for combat logging. */
    public boolean isCombatLogging(UUID uuid) {
        return combatLoggers.contains(uuid);
    }

    public int getCombatTimeLeft(Player player) {
        long diff = latestExpiry(player.getUniqueId()) - System.currentTimeMillis();
        return (int) Math.max(0, diff / 1000L);
    }

    /**
     * A player died or left: every fight THEY were in is over. Each opponent only loses
     * the fight with this player. If someone is also fighting another player, that fight
     * (and its timer) stays, so they're still in combat.
     */
    private void endAllFightsWith(UUID uuid) {
        Map<UUID, Long> theirFights = fights.remove(uuid);
        if (theirFights == null) return;
        long now = System.currentTimeMillis();
        for (UUID opponentId : theirFights.keySet()) {
            Map<UUID, Long> opponentFights = fights.get(opponentId);
            if (opponentFights == null) continue;
            opponentFights.remove(uuid);
            opponentFights.values().removeIf(expire -> expire <= now);
            if (opponentFights.isEmpty()) {
                fights.remove(opponentId);
                notifyOutOfCombat(opponentId);
            }
        }
    }

    private void notifyOutOfCombat(UUID uuid) {
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && p.isOnline()) {
            p.sendActionBar(LifestealCore.fmt("<green><bold>✔ <gray>You are no longer in combat."));
        }
    }

    private void startSubtitleTicker() {
        tickerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (Map.Entry<UUID, Map<UUID, Long>> entry : new HashMap<>(fights).entrySet()) {
                UUID uuid = entry.getKey();
                Map<UUID, Long> opponents = entry.getValue();
                opponents.values().removeIf(expire -> expire <= now); // drop fights whose timer ran out
                if (opponents.isEmpty()) {
                    fights.remove(uuid);
                    notifyOutOfCombat(uuid);
                    continue;
                }
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && p.isOnline()) {
                    int timeLeft = (int) Math.max(0, (latestExpiry(uuid) - now) / 1000L);
                    String msgTemplate = plugin.getConfigManager().combatSubtitleMsg;
                    String formatted = msgTemplate.replace("{time}", String.valueOf(timeLeft));
                    p.sendActionBar(LifestealCore.fmt(formatted));
                }
            }
        }, 0L, 20L);
    }

    public void stopTicker() {
        if (tickerTask != null) tickerTask.cancel();
    }

    // ignoreCancelled: a hit that was blocked (e.g. WorldGuard pvp deny inside spawn)
    // no longer combat-tags anyone. MONITOR: runs after other plugins have decided.
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        // Only real players get combat tagged (NPCs are fake players, so skip them)
        if (!(event.getEntity() instanceof Player victim) || isNpc(victim)) return;

        // Work out which real player did it: a direct hit, or a projectile they fired
        // (arrows, tridents, snowballs, wind charges, etc.). Hits from NPCs don't count.
        Player attacker = null;
        if (event.getDamager() instanceof Player p) {
            attacker = p;
        } else if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player shooter) {
            attacker = shooter;
        }
        if (attacker != null && (isNpc(attacker) || attacker.getUniqueId().equals(victim.getUniqueId()))) {
            attacker = null;
        }

        if (attacker != null) {
            // Hit by another real player: start/refresh the fight between the two of them
            tagFight(victim, attacker);
        } else if (event.getDamager() instanceof AbstractWindCharge || event.getDamager() instanceof EnderPearl) {
            // Taking wind charge damage (yours, a breeze's, anyone's) or ender pearl landing damage
            tagSolo(victim);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (isInCombat(player) && plugin.getConfigManager().punishOnLogout) {
            // Mark them so the death below knows it's a combat log. The death itself takes
            // the 1 heart (if heart-penalty is on), so the heart is no longer taken twice.
            combatLoggers.add(uuid);
            try {
                if (plugin.getConfigManager().itemsDropOnLogout) {
                    // getContents() already includes armor and the offhand, so this drops
                    // everything exactly once (armor used to be dropped a second time = dupe)
                    for (org.bukkit.inventory.ItemStack item : player.getInventory().getContents()) {
                        if (item != null && item.getType() != org.bukkit.Material.AIR) {
                            player.getWorld().dropItemNaturally(player.getLocation(), item);
                        }
                    }
                    player.getInventory().clear();
                }
                player.setHealth(0.0);
            } finally {
                combatLoggers.remove(uuid);
            }
        }
        // Leaving ends all their fights (their opponents keep any other fights they're in)
        endAllFightsWith(uuid);
    }

    // Dying ends every fight the dead player was in. So when you kill the person you were
    // fighting, that fight ends for you too, but a fight with anyone else keeps going.
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(PlayerDeathEvent event) {
        endAllFightsWith(event.getEntity().getUniqueId());
    }

    // ── Block entering spawn while in combat ─────────────────────────────

    private boolean isSpawn(Location location) {
        return regions.isInRegion(location, plugin.getConfigManager().spawnRegionName);
    }

    /** True if this move/teleport goes from outside spawn to inside spawn. */
    private boolean isEnteringSpawn(Location from, Location to) {
        return isSpawn(to) && !isSpawn(from);
    }

    // Walking, running, swimming or flying into spawn
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!plugin.getConfigManager().blockSpawnEntry) return;
        if (!event.hasChangedBlock()) return; // ignore just looking around, keeps it cheap
        Player player = event.getPlayer();
        if (!isInCombat(player)) return;
        if (isEnteringSpawn(event.getFrom(), event.getTo())) {
            event.setCancelled(true); // keeps them where they were, outside spawn
            player.sendActionBar(LifestealCore.fmt(plugin.getConfigManager().spawnBlockedMsg));
        }
    }

    // Ender pearls, chorus fruit, /spawn, /home, /tpa, etc.
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        if (!plugin.getConfigManager().blockSpawnEntry) return;
        Player player = event.getPlayer();
        if (!isInCombat(player)) return;
        if (isEnteringSpawn(event.getFrom(), event.getTo())) {
            event.setCancelled(true);
            player.sendMessage(LifestealCore.fmt(plugin.getConfigManager().spawnBlockedMsg));
        }
    }

    @EventHandler
    public void onCommand(PlayerCommandPreprocessEvent event) {
        Player player = event.getPlayer();
        if (plugin.getConfigManager().blockCommands && isInCombat(player)) {
            String msg = event.getMessage().toLowerCase();
            if (msg.startsWith("/spawn") || msg.startsWith("/home") || msg.startsWith("/tp") || msg.startsWith("/withdraw")) {
                event.setCancelled(true);
                player.sendMessage(LifestealCore.fmt("<red><bold>✖ <gray>You cannot use this command while in combat!"));
            }
        }
    }
}
