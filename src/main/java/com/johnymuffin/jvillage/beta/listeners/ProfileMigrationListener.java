package com.johnymuffin.jvillage.beta.listeners;

import com.johnymuffin.jvillage.beta.JVillage;
import com.johnymuffin.jvillage.beta.config.JPlayerData;
import com.johnymuffin.jvillage.beta.models.Village;
import com.legacyminecraft.poseidon.event.profile.PlayerProfileIdChangedEvent;
import com.legacyminecraft.poseidon.event.profile.PlayerProfileNameChangedEvent;
import org.bukkit.Bukkit;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.UUID;
import java.util.logging.Level;

/**
 * Migrates player data and village memberships when a player's name or UUID
 * changes. Changes are batched and saved once on the next tick. Only villages
 * that referenced a migrated player are saved.
 */
public class ProfileMigrationListener implements Listener {

    private final JVillage plugin;

    private boolean flushScheduled;
    private int renamed;
    private int rekeyed;
    private int villages;
    private int skipped;

    public ProfileMigrationListener(JVillage plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onProfileNameChanged(PlayerProfileNameChangedEvent event) {
        if (plugin.getPlayerData().renamePlayer(event.getProfile().getUniqueId(), event.getOldName(), event.getNewName())) {
            renamed++;
            scheduleFlush();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onProfileIdChanged(PlayerProfileIdChangedEvent event) {
        UUID oldId = event.getOldId();
        UUID newId = event.getNewId();
        JPlayerData playerData = plugin.getPlayerData();
        if (oldId.equals(newId) || !playerData.isPlayerKnown(oldId)) return;

        if (playerData.isPlayerKnown(newId)) {
            plugin.logger(Level.WARNING, "Not migrating player data of " + event.getProfile().getName()
                    + " from " + oldId + " to " + newId + ": player data already exists for the new UUID");
            skipped++;
            scheduleFlush();
            return;
        }

        playerData.rekeyPlayer(oldId, newId);
        for (UUID villageId : plugin.getVillageMap().getKnownVillages()) {
            Village village = plugin.getVillageMap().getVillage(villageId);
            if (village != null && village.replacePlayer(oldId, newId)) {
                villages++;
            }
        }
        plugin.getPlayerMap().removePlayer(oldId);
        plugin.getPlayerMap().removePlayer(newId);
        rekeyed++;
        scheduleFlush();
    }

    private void scheduleFlush() {
        if (flushScheduled) return;
        flushScheduled = true;
        Bukkit.getScheduler().scheduleSyncDelayedTask(plugin, this::flush, 1L);
    }

    private void flush() {
        flushScheduled = false;
        if (renamed > 0 || rekeyed > 0) {
            plugin.getPlayerData().save();
            plugin.getVillageMap().saveData();
        }
        plugin.logger(Level.INFO, "Profile migration: " + renamed + " players renamed, " + rekeyed
                + " players re-keyed (" + villages + " village updates), " + skipped + " skipped");
        renamed = 0;
        rekeyed = 0;
        villages = 0;
        skipped = 0;
    }
}
