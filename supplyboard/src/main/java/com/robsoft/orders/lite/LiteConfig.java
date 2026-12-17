package com.robsoft.orders.lite;

import com.robsoft.orders.core.service.OrderSettings;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;

import java.util.EnumSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;

/** Reads config.yml into typed settings. */
public final class LiteConfig {

    private final OrderSettings settings;
    private final int defaultMaxOrders;
    private final boolean debug;

    public LiteConfig(FileConfiguration cfg, Logger logger) {
        Set<Material> allowed = EnumSet.noneOf(Material.class);
        for (String name : cfg.getStringList("allowed-items")) {
            Material m = Material.matchMaterial(name);
            if (m == null || !m.isItem() || m.isAir()) {
                logger.warning("Unknown item in allowed-items: " + name + " (skipped)");
            } else {
                allowed.add(m);
            }
        }
        this.settings = new OrderSettings(
                allowed,
                Math.max(1, cfg.getInt("limits.min-amount", 1)),
                Math.max(1, cfg.getInt("limits.max-amount", 2304)),
                Math.max(0.0, cfg.getDouble("limits.min-price-per-item", 0.01)),
                Math.max(0.0, cfg.getDouble("limits.max-price-per-item", 1_000_000)),
                TimeUnit.DAYS.toMillis(Math.max(1, cfg.getInt("orders.expiry-days", 7))),
                cfg.getBoolean("orders.allow-fill-own-orders", false));
        this.defaultMaxOrders = Math.max(1, cfg.getInt("orders.default-max-active", 5));
        this.debug = cfg.getBoolean("debug", false);
    }

    /** Enables test-only admin commands such as /orders admin expire-now. Never on a live server. */
    public boolean debug() { return debug; }

    public OrderSettings settings() { return settings; }

    private static final String LIMIT_PREFIX = "supplyboard.limit.";

    /** Highest supplyboard.limit.N permission the player has, or the default from config. */
    public int maxActiveOrders(Player player) {
        int best = -1;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            String perm = info.getPermission();
            if (info.getValue() && perm.startsWith(LIMIT_PREFIX)) {
                try {
                    best = Math.max(best, Integer.parseInt(perm.substring(LIMIT_PREFIX.length())));
                } catch (NumberFormatException ignored) {
                    // not a number, ignore
                }
            }
        }
        return best > 0 ? best : defaultMaxOrders;
    }
}
