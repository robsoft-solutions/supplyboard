package com.robsoft.orders.lite.menu;

import com.robsoft.orders.core.model.Actor;
import com.robsoft.orders.core.model.Collectable;
import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.service.OrderService;
import com.robsoft.orders.core.service.Result;
import com.robsoft.orders.lite.Format;
import com.robsoft.orders.lite.OrdersLitePlugin;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;
import java.util.UUID;

/**
 * A player's orders (rows 1-4) and collection box (row 5).
 * Opened by the player themself, or by an admin with /orders admin view &lt;player&gt; (admin view:
 * the admin can cancel orders with a refund, but can't collect the player's items).
 */
public final class MyOrdersMenu extends Menu {

    private static final int ORDER_SLOTS = 36;
    private static final int COLLECT_START = 36;
    private final UUID ownerId;
    private final String ownerName;
    private final boolean adminView;
    private List<Order> orders = List.of();
    private List<Collectable> collectables = List.of();
    private boolean loaded;

    public MyOrdersMenu(OrdersLitePlugin plugin, Player viewer) {
        super(plugin, viewer, 6, plugin.messages().get("menu.my-orders.title"));
        this.ownerId = viewer.getUniqueId();
        this.ownerName = viewer.getName();
        this.adminView = false;
    }

    /** Admin view of another player's orders. */
    public MyOrdersMenu(OrdersLitePlugin plugin, Player admin, UUID ownerId, String ownerName) {
        super(plugin, admin, 6, plugin.messages().get("menu.my-orders.admin-title", "player", ownerName));
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.adminView = true;
    }

    @Override
    public void open() {
        super.open();
        reload();
    }

    private void reopen() {
        if (adminView) {
            new MyOrdersMenu(plugin, viewer, ownerId, ownerName).open();
        } else {
            new MyOrdersMenu(plugin, viewer).open();
        }
    }

    private void reload() {
        plugin.orders().loadOrdersOf(ownerId, list -> {
            orders = list.size() > ORDER_SLOTS ? list.subList(0, ORDER_SLOTS) : list;
            plugin.orders().loadCollectables(ownerId, c -> {
                collectables = c.size() > 9 ? c.subList(0, 9) : c;
                loaded = true;
                render();
            });
        });
    }

    @Override
    protected void render() {
        getInventory().clear();
        if (!loaded) {
            set(22, button(Material.CLOCK, plugin.messages().item("menu.common.loading"), List.of()));
            return;
        }
        var eco = plugin.orders().economy();
        long now = System.currentTimeMillis();
        for (int i = 0; i < orders.size(); i++) {
            Order stored = orders.get(i);
            Order live = plugin.orders().activeOrder(stored.id());
            Order o = live != null ? live : stored;
            ItemStack icon = new ItemStack(o.material());
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                meta.displayName(plugin.messages().item("menu.market.order-name", "item", Format.itemName(o.material())));
                meta.lore(plugin.messages().itemLore(o.isActive() ? "menu.my-orders.active-lore" : "menu.my-orders.closed-lore",
                        "status", plugin.messages().raw("status." + o.status().name().toLowerCase()),
                        "delivered", String.valueOf(o.amountDelivered()),
                        "total", String.valueOf(o.amountTotal()),
                        "price", eco.format(o.pricePerItem()),
                        "time", Format.timeLeft(o.expiresAt() - now),
                        "progress", Format.progressBar(o),
                        "id", String.valueOf(o.id())));
                icon.setItemMeta(meta);
            }
            set(i, icon);
        }
        for (int i = 0; i < collectables.size(); i++) {
            Collectable c = collectables.get(i);
            set(COLLECT_START + i, button(c.material(),
                    plugin.messages().item("menu.my-orders.collect-name",
                            "item", Format.itemName(c.material()), "amount", String.valueOf(c.amount())),
                    adminView ? List.of() : plugin.messages().itemLore("menu.my-orders.collect-lore")));
        }
        set(45, button(Material.ARROW, plugin.messages().item("menu.common.back"), List.of()));
        fillEmpty(45, 53);
    }

    @Override
    protected void onClick(int slot, InventoryClickEvent event) {
        if (slot < ORDER_SLOTS) {
            if (slot >= orders.size()) return;
            Order o = plugin.orders().activeOrder(orders.get(slot).id());
            if (o == null) return; // closed orders can't be cancelled
            new ConfirmMenu(plugin, viewer,
                    plugin.messages().item("menu.my-orders.confirm-cancel",
                            "item", Format.itemName(o.material()),
                            "money", plugin.orders().economy().format(o.escrowRemaining())),
                    () -> plugin.orders().cancel(new Actor(viewer.getUniqueId(), viewer.getName()), o.id(), adminView, r -> {
                        plugin.messages().send(viewer, r == Result.SUCCESS ? "cancel.success" : r.messageKey());
                        if (viewer.isOnline()) reopen();
                    }),
                    this::reopen).open();
            return;
        }
        if (!adminView && slot >= COLLECT_START && slot < COLLECT_START + collectables.size()) {
            Collectable c = collectables.get(slot - COLLECT_START);
            plugin.orders().collect(new Actor(viewer.getUniqueId(), viewer.getName()), c.material(), r -> {
                plugin.messages().send(viewer, r == Result.SUCCESS ? "collect.success" : r.messageKey(),
                        "item", Format.itemName(c.material()));
                reload();
            });
            return;
        }
        if (slot == 45) {
            if (adminView) {
                viewer.closeInventory();
            } else {
                new MarketMenu(plugin, viewer, OrderService.Sort.NEWEST, 0).open();
            }
        }
    }
}
