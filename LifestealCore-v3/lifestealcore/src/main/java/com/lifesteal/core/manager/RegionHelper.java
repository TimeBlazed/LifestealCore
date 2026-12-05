package com.lifesteal.core.manager;

import com.lifesteal.core.LifestealCore;
import org.bukkit.Bukkit;
import org.bukkit.Location;

import java.lang.reflect.Method;

/**
 * Checks whether a location is inside a WorldGuard region.
 *
 * WorldGuard is reached through reflection on purpose: the plugin builds without a
 * WorldGuard dependency (so a WorldGuard version change can never break your build),
 * and if WorldGuard isn't installed this simply reports "not in the region".
 */
public class RegionHelper {

    private final LifestealCore plugin;
    private boolean ready = false;
    private boolean warned = false;

    private Object regionContainer;
    private Method createQuery;
    private Method adapt;
    private Method getApplicableRegions;
    private Method getId;

    public RegionHelper(LifestealCore plugin) {
        this.plugin = plugin;
    }

    private boolean setup() {
        if (ready) return true;
        if (Bukkit.getPluginManager().getPlugin("WorldGuard") == null) {
            warnOnce("WorldGuard isn't installed, so the spawn combat block is turned off.");
            return false;
        }
        try {
            Class<?> wgClass = Class.forName("com.sk89q.worldguard.WorldGuard");
            Object wg = wgClass.getMethod("getInstance").invoke(null);
            Object platform = wgClass.getMethod("getPlatform").invoke(wg);
            regionContainer = platform.getClass().getMethod("getRegionContainer").invoke(platform);
            createQuery = regionContainer.getClass().getMethod("createQuery");

            Class<?> adapter = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter");
            adapt = adapter.getMethod("adapt", Location.class);

            Class<?> weLocation = Class.forName("com.sk89q.worldedit.util.Location");
            Class<?> queryClass = Class.forName("com.sk89q.worldguard.protection.regions.RegionQuery");
            getApplicableRegions = queryClass.getMethod("getApplicableRegions", weLocation);

            Class<?> regionClass = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion");
            getId = regionClass.getMethod("getId");

            ready = true;
            return true;
        } catch (Throwable t) {
            warnOnce("Couldn't hook into WorldGuard (" + t + "), so the spawn combat block is turned off.");
            return false;
        }
    }

    /** True if the location is inside the region with this name (not case sensitive). */
    public boolean isInRegion(Location location, String regionName) {
        if (location == null || location.getWorld() == null || regionName == null || regionName.isEmpty()) return false;
        if (!setup()) return false;
        try {
            Object query = createQuery.invoke(regionContainer);
            Object set = getApplicableRegions.invoke(query, adapt.invoke(null, location));
            for (Object region : (Iterable<?>) set) {
                if (regionName.equalsIgnoreCase((String) getId.invoke(region))) return true;
            }
        } catch (Throwable t) {
            warnOnce("WorldGuard region check failed: " + t);
        }
        return false;
    }

    private void warnOnce(String message) {
        if (warned) return;
        warned = true;
        plugin.getLogger().warning(message);
    }
}
