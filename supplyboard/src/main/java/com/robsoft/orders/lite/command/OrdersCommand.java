package com.robsoft.orders.lite.command;

import com.robsoft.orders.core.model.Actor;
import com.robsoft.orders.core.service.Money;
import com.robsoft.orders.core.service.OrderService;
import com.robsoft.orders.core.service.Result;
import com.robsoft.orders.lite.Format;
import com.robsoft.orders.lite.OrdersLitePlugin;
import com.robsoft.orders.lite.Perms;
import com.robsoft.orders.lite.menu.ItemPickMenu;
import com.robsoft.orders.lite.menu.MarketMenu;
import com.robsoft.orders.lite.menu.MyOrdersMenu;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * /orders (alias of /supplyboard)            open the market
 * /orders my                                 open my orders
 * /orders create                             create an order step by step in a menu
 * /orders create <item|hand> <amount> <price-per-item>
 * /orders admin reload | cancel <id> | view <player> | expire-now (debug only)
 */
public final class OrdersCommand implements CommandExecutor, TabCompleter {

    private final OrdersLitePlugin plugin;

    public OrdersCommand(OrdersLitePlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!plugin.isReady()) {
            plugin.messages().send(sender, "command.not-ready");
            return true;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("admin")) {
            return admin(sender, args);
        }
        if (!(sender instanceof Player player)) {
            plugin.messages().send(sender, "command.players-only");
            return true;
        }
        if (!player.hasPermission(Perms.USE)) {
            plugin.messages().send(player, "command.no-permission");
            return true;
        }
        if (args.length == 0) {
            new MarketMenu(plugin, player, OrderService.Sort.NEWEST, 0).open();
            return true;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "my" -> new MyOrdersMenu(plugin, player).open();
            case "create" -> create(player, args);
            default -> plugin.messages().send(player, "command.usage");
        }
        return true;
    }

    private void create(Player player, String[] args) {
        if (!player.hasPermission(Perms.CREATE)) {
            plugin.messages().send(player, "command.no-permission");
            return;
        }
        if (args.length == 1) {
            new ItemPickMenu(plugin, player, 0).open();
            return;
        }
        if (args.length != 4) {
            plugin.messages().send(player, "command.create-help");
            return;
        }
        Material material;
        if (args[1].equalsIgnoreCase("hand")) {
            ItemStack hand = player.getInventory().getItemInMainHand();
            material = hand.getType().isAir() ? null : hand.getType();
        } else {
            material = Material.matchMaterial(args[1]);
        }
        if (material == null) {
            plugin.messages().send(player, "command.unknown-item", "input", args[1]);
            return;
        }
        int amount;
        double price;
        try {
            amount = Integer.parseInt(args[2]);
            price = Double.parseDouble(args[3]);
        } catch (NumberFormatException e) {
            plugin.messages().send(player, "command.create-help");
            return;
        }
        submitOrder(plugin, player, material, amount, price, null);
    }

    /** Shared by the command and the create menu. {@code after} runs after a successful create (may be null). */
    public static void submitOrder(OrdersLitePlugin plugin, Player player, Material item, int amount, double price,
                                   Runnable after) {
        int max = plugin.liteConfig().maxActiveOrders(player);
        double rounded = Money.round(price);
        plugin.orders().createOrder(new Actor(player.getUniqueId(), player.getName()), item, amount, price, max, result -> {
            if (result == Result.SUCCESS) {
                plugin.messages().send(player, "create.success",
                        "amount", String.valueOf(amount),
                        "item", Format.itemName(item),
                        "price", plugin.orders().economy().format(rounded),
                        "total", plugin.orders().economy().format(Money.total(amount, rounded)));
                if (after != null && player.isOnline()) {
                    after.run();
                }
            } else {
                plugin.messages().send(player, result.messageKey(), "max", String.valueOf(max));
            }
        });
    }

    private boolean admin(CommandSender sender, String[] args) {
        if (!sender.hasPermission(Perms.ADMIN)) {
            plugin.messages().send(sender, "command.no-permission");
            return true;
        }
        String sub = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "";
        switch (sub) {
            case "reload" -> {
                plugin.reload();
                plugin.messages().send(sender, "admin.reloaded");
            }
            case "cancel" -> {
                if (args.length < 3) {
                    plugin.messages().send(sender, "command.admin-usage");
                    break;
                }
                try {
                    long id = Long.parseLong(args[2]);
                    Actor actor = sender instanceof Player p
                            ? new Actor(p.getUniqueId(), p.getName())
                            : new Actor(new UUID(0, 0), "Console");
                    plugin.orders().cancel(actor, id, true, r ->
                            plugin.messages().send(sender, r == Result.SUCCESS ? "cancel.success" : r.messageKey()));
                } catch (NumberFormatException e) {
                    plugin.messages().send(sender, "command.admin-usage");
                }
            }
            case "view" -> {
                if (!(sender instanceof Player player)) {
                    plugin.messages().send(sender, "command.players-only");
                    break;
                }
                if (args.length < 3) {
                    plugin.messages().send(sender, "command.admin-usage");
                    break;
                }
                OfflinePlayer target = Bukkit.getOfflinePlayerIfCached(args[2]);
                if (target == null) {
                    plugin.messages().send(sender, "admin.unknown-player", "player", args[2]);
                    break;
                }
                String name = target.getName() != null ? target.getName() : args[2];
                new MyOrdersMenu(plugin, player, target.getUniqueId(), name).open();
            }
            case "expire-now" -> {
                if (!plugin.liteConfig().debug()) {
                    plugin.messages().send(sender, "admin.debug-only");
                    break;
                }
                int n = plugin.orders().expireAllNow();
                plugin.messages().send(sender, "admin.expired-now", "count", String.valueOf(n));
            }
            default -> plugin.messages().send(sender, "command.admin-usage");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!plugin.isReady()) {
            return out;
        }
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("my", "create"));
            if (sender.hasPermission(Perms.ADMIN)) subs.add("admin");
            for (String s : subs) {
                if (s.startsWith(args[0].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("create")) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            if ("hand".startsWith(prefix)) out.add("hand");
            for (Material m : plugin.orders().settings().allowedMaterials()) {
                String name = m.name().toLowerCase(Locale.ROOT);
                if (name.startsWith(prefix) && out.size() < 50) out.add(name);
            }
        } else if (args.length == 2 && args[0].equalsIgnoreCase("admin") && sender.hasPermission(Perms.ADMIN)) {
            List<String> subs = new ArrayList<>(List.of("reload", "cancel", "view"));
            if (plugin.liteConfig().debug()) subs.add("expire-now");
            for (String s : subs) {
                if (s.startsWith(args[1].toLowerCase(Locale.ROOT))) out.add(s);
            }
        } else if (args.length == 3 && args[0].equalsIgnoreCase("admin") && args[1].equalsIgnoreCase("view")
                && sender.hasPermission(Perms.ADMIN)) {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(args[2].toLowerCase(Locale.ROOT))) out.add(p.getName());
            }
        }
        return out;
    }
}
