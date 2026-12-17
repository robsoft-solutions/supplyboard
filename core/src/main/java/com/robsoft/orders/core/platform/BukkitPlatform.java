package com.robsoft.orders.core.platform;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.UUID;
import java.util.logging.Logger;

/** {@link Platform} backed by the running Paper server. */
public final class BukkitPlatform implements Platform {

    private final Plugin plugin;

    public BukkitPlatform(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void runSync(Runnable task) {
        if (plugin.isEnabled()) {
            Bukkit.getScheduler().runTask(plugin, task);
        }
    }

    @Override
    public boolean isEnabled() { return plugin.isEnabled(); }

    @Override
    public boolean isOnline(UUID playerId) { return Bukkit.getPlayer(playerId) != null; }

    @Override
    public Logger logger() { return plugin.getLogger(); }
}
