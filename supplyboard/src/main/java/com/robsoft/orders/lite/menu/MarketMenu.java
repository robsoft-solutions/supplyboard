package com.robsoft.orders.lite.menu;

import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.service.OrderService;
import com.robsoft.orders.lite.Format;
import com.robsoft.orders.lite.OrdersLitePlugin;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** /orders — all active orders, 45 per page. */
public final class MarketMenu extends Menu {

    private static final int PAGE_SIZE = 45;
    private final OrderService.Sort sort;
    private final int page;
    private List<Order> shown = List.of();

    public MarketMenu(OrdersLitePlugin plugin, Player viewer, OrderService.Sort sort, int page) {
        super(plugin, viewer, 6, plugin.messages().get("menu.market.title"));
        this.sort = sort;
        this.page = Math.max(0, page);
    }

    @Override
    protected void render() {
        getInventory().clear();
        List<Order> all = plugin.orders().activeOrders(sort);
        int from = page * PAGE_SIZE;
        shown = from >= all.size() ? List.of() : all.subList(from, Math.min(all.size(), from + PAGE_SIZE));
        long now = System.currentTimeMillis();
        var eco = plugin.orders().economy();
        for (int i = 0; i < shown.size(); i++) {
            Order o = shown.get(i);
            ItemStack icon = new ItemStack(o.material());
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                meta.displayName(plugin.messages().item("menu.market.order-name",
                        "item", Format.itemName(o.material())));
                meta.lore(plugin.messages().itemLore("menu.market.order-lore",
                        "buyer", o.buyerName(),
                        "remaining", String.valueOf(o.amountRemaining()),
                        "total", String.valueOf(o.amountTotal()),
                        "price", eco.format(o.pricePerItem()),
                        "time", Format.timeLeft(o.expiresAt() - now),
                        "progress", Format.progressBar(o)));
                icon.setItemMeta(meta);
            }
            set(i, icon);
        }
        if (shown.isEmpty()) {
            set(22, button(Material.BARRIER, plugin.messages().item("menu.market.empty"), List.of()));
        }
        if (page > 0) {
            set(45, button(Material.ARROW, plugin.messages().item("menu.common.previous"), List.of()));
        }
        set(47, button(Material.HOPPER, plugin.messages().item("menu.market.sort",
                "sort", plugin.messages().raw(sort == OrderService.Sort.NEWEST
                        ? "menu.market.sort-newest" : "menu.market.sort-price")), List.of()));
        set(49, button(Material.EMERALD, plugin.messages().item("menu.market.new-order"),
                plugin.messages().itemLore("menu.market.new-order-lore")));
        set(51, button(Material.CHEST, plugin.messages().item("menu.market.my-orders"), List.of()));
        if (from + PAGE_SIZE < all.size()) {
            set(53, button(Material.ARROW, plugin.messages().item("menu.common.next"), List.of()));
        }
        fillEmpty(45, 53);
    }

    @Override
    protected void onClick(int slot, InventoryClickEvent event) {
        if (slot < PAGE_SIZE) {
            if (slot < shown.size()) {
                new FillMenu(plugin, viewer, shown.get(slot).id(), sort, page).open();
            }
            return;
        }
        switch (slot) {
            case 45 -> { if (page > 0) new MarketMenu(plugin, viewer, sort, page - 1).open(); }
            case 47 -> new MarketMenu(plugin, viewer,
                    sort == OrderService.Sort.NEWEST ? OrderService.Sort.HIGHEST_PRICE : OrderService.Sort.NEWEST, 0).open();
            case 49 -> {
                if (viewer.hasPermission(com.robsoft.orders.lite.Perms.CREATE)) {
                    new ItemPickMenu(plugin, viewer, 0).open();
                } else {
                    plugin.messages().send(viewer, "command.no-permission");
                }
            }
            case 51 -> new MyOrdersMenu(plugin, viewer).open();
            case 53 -> new MarketMenu(plugin, viewer, sort, page + 1).open();
            default -> { }
        }
    }
}
