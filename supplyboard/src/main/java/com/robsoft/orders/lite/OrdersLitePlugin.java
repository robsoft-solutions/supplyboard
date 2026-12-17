package com.robsoft.orders.lite;

import com.robsoft.orders.core.economy.VaultEconomyBridge;
import com.robsoft.orders.core.model.Notice;
import com.robsoft.orders.core.model.NoticeType;
import com.robsoft.orders.core.platform.BukkitPlatform;
import com.robsoft.orders.core.service.BukkitItemAccess;
import com.robsoft.orders.core.service.Money;
import com.robsoft.orders.core.service.OrderService;
import com.robsoft.orders.core.storage.SqliteOrderRepository;
import com.robsoft.orders.lite.command.OrdersCommand;
import com.robsoft.orders.lite.menu.MenuListener;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.logging.Level;
import java.util.stream.Stream;

/** SupplyBoard (free edition). Class name kept from the working title "OrdersLite". */
public final class OrdersLitePlugin extends JavaPlugin implements Listener {

    private Messages messages;
    private LiteConfig liteConfig;
    private OrderService orders;

    @Override
    public void onEnable() {
        migrateOldDataFolder();
        saveDefaultConfig();
        if (!new File(getDataFolder(), "messages.yml").exists()) {
            saveResource("messages.yml", false);
        }
        loadFiles();

        OrdersCommand command = new OrdersCommand(this);
        PluginCommand pc = getCommand("supplyboard");
        if (pc != null) {
            pc.setExecutor(command);
            pc.setTabCompleter(command);
        }
        Bukkit.getPluginManager().registerEvents(new MenuListener(), this);
        Bukkit.getPluginManager().registerEvents(this, this);

        // Economy plugins register with Vault when they are enabled, and some (e.g. EzEconomy) are enabled
        // after us. The first scheduled tick runs once every plugin is enabled, so hook the economy there.
        Bukkit.getScheduler().runTask(this, this::finishStartup);
    }

    private void finishStartup() {
        VaultEconomyBridge economy = VaultEconomyBridge.hook();
        if (economy == null) {
            getLogger().severe("No economy found. Install Vault or VaultUnlocked plus an economy plugin (e.g. EssentialsX). Disabling.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        getLogger().info("Using economy: " + economy.providerName());

        OrderService service = new OrderService(new BukkitPlatform(this),
                new SqliteOrderRepository(new File(getDataFolder(), "orders.db")),
                economy, new BukkitItemAccess(), liteConfig.settings());
        try {
            service.start();
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not open the orders database. Disabling.", e);
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        service.setDeliveryListener((order, supplier, amount) -> {
            Player buyer = Bukkit.getPlayer(order.buyerId());
            if (buyer != null) {
                messages.send(buyer, "notify.delivered",
                        "supplier", supplier.name(),
                        "amount", String.valueOf(amount),
                        "item", Format.itemName(order.material()));
            }
        });
        orders = service;

        long fiveMinutes = 20L * 60 * 5;
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            int n = orders.expireOverdue();
            if (n > 0) getLogger().info("Expiring " + n + " order(s) and refunding the buyers.");
        }, 20L * 30, fiveMinutes);

        // Players who joined during a /reload: show their messages now.
        for (Player p : Bukkit.getOnlinePlayers()) {
            showJoinMessages(p);
        }
    }

    /** False until the economy and database are ready (a moment after the server starts). */
    public boolean isReady() { return orders != null; }

    @Override
    public void onDisable() {
        if (orders != null) {
            orders.shutdown();
        }
    }

    public void reload() {
        reloadConfig();
        loadFiles();
        if (orders != null) {
            orders.setSettings(liteConfig.settings());
        }
    }

    /** Servers that ran the 0.1 test builds have their data in plugins/OrdersLite; move it once. */
    private void migrateOldDataFolder() {
        Path oldDir = getDataFolder().toPath().resolveSibling("OrdersLite");
        Path newDir = getDataFolder().toPath();
        if (!Files.isDirectory(oldDir)) {
            return;
        }
        try {
            if (Files.isDirectory(newDir)) {
                try (Stream<Path> s = Files.list(newDir)) {
                    if (s.findAny().isPresent()) {
                        getLogger().warning("Found old data in plugins/OrdersLite but plugins/" + newDir.getFileName()
                                + " is not empty; not moving anything. Move orders.db by hand if needed.");
                        return;
                    }
                }
                Files.delete(newDir);
            }
            Files.move(oldDir, newDir);
            getLogger().info("Moved data from plugins/OrdersLite to plugins/" + newDir.getFileName() + ".");
        } catch (IOException e) {
            getLogger().log(Level.WARNING, "Could not move plugins/OrdersLite; move it by hand.", e);
        }
    }

    private void loadFiles() {
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "messages.yml"));
        // Texts missing from the server's copy (e.g. new ones added in an update) fall back to the built-in file.
        try (InputStream in = getResource("messages.yml")) {
            if (in != null) {
                yaml.setDefaults(YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        } catch (IOException e) {
            getLogger().warning("Could not read the built-in messages.yml: " + e.getMessage());
        }
        messages = new Messages(yaml);
        liteConfig = new LiteConfig(getConfig(), getLogger());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        if (isReady()) {
            showJoinMessages(event.getPlayer());
        }
    }

    private void showJoinMessages(Player player) {
        orders.takeNotices(player.getUniqueId(), notices -> {
            if (!notices.isEmpty() && player.isOnline()) {
                sendAwaySummary(player, notices);
            }
            orders.loadCollectables(player.getUniqueId(), list -> {
                if (!list.isEmpty() && player.isOnline()) {
                    messages.send(player, "notify.collect-waiting", "count", String.valueOf(list.size()));
                }
            });
        });
    }

    private void sendAwaySummary(Player player, List<Notice> notices) {
        int deliveries = 0;
        int items = 0;
        double paid = 0;
        int expired = 0;
        double refunded = 0;
        for (Notice n : notices) {
            if (n.type() == NoticeType.DELIVERY) {
                deliveries++;
                items += n.amount();
                paid += n.money();
            } else if (n.type() == NoticeType.EXPIRED) {
                expired++;
                refunded += n.money();
            }
        }
        var eco = orders.economy();
        if (deliveries > 0) {
            messages.send(player, "notify.away-deliveries",
                    "deliveries", String.valueOf(deliveries),
                    "items", String.valueOf(items),
                    "money", eco.format(Money.round(paid)));
        }
        if (expired > 0) {
            messages.send(player, "notify.away-expired",
                    "count", String.valueOf(expired),
                    "money", eco.format(Money.round(refunded)));
        }
    }

    public Messages messages() { return messages; }

    public LiteConfig liteConfig() { return liteConfig; }

    public OrderService orders() { return orders; }
}
