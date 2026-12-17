package com.robsoft.orders.lite.menu;

import com.robsoft.orders.core.model.Actor;
import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.service.InventoryUtil;
import com.robsoft.orders.core.service.Money;
import com.robsoft.orders.core.service.OrderService;
import com.robsoft.orders.core.service.Result;
import com.robsoft.orders.lite.Format;
import com.robsoft.orders.lite.OrdersLitePlugin;
import com.robsoft.orders.lite.Perms;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** Deliver items to one order and get paid instantly. */
public final class FillMenu extends Menu {

    private final long orderId;
    private final OrderService.Sort backSort;
    private final int backPage;

    public FillMenu(OrdersLitePlugin plugin, Player viewer, long orderId, OrderService.Sort backSort, int backPage) {
        super(plugin, viewer, 6, plugin.messages().get("menu.fill.title"));
        this.orderId = orderId;
        this.backSort = backSort;
        this.backPage = backPage;
    }

    @Override
    protected void render() {
        getInventory().clear();
        Order o = plugin.orders().activeOrder(orderId);
        var eco = plugin.orders().economy();
        if (o == null) {
            set(13, button(Material.BARRIER, plugin.messages().item("menu.fill.gone"), List.of()));
        } else {
            int have = InventoryUtil.countPlain(viewer.getInventory(), o.material());
            int canDeliver = Math.min(have, o.amountRemaining());
            int stack = Math.min(o.material().getMaxStackSize(), canDeliver);
            ItemStack icon = new ItemStack(o.material());
            ItemMeta meta = icon.getItemMeta();
            if (meta != null) {
                meta.displayName(plugin.messages().item("menu.market.order-name", "item", Format.itemName(o.material())));
                meta.lore(plugin.messages().itemLore("menu.fill.info",
                        "remaining", String.valueOf(o.amountRemaining()),
                        "price", eco.format(o.pricePerItem()),
                        "have", String.valueOf(have),
                        "buyer", o.buyerName()));
                icon.setItemMeta(meta);
            }
            set(13, icon);
            set(29, button(Material.LIME_DYE, plugin.messages().item("menu.fill.deliver-stack",
                    "amount", String.valueOf(stack)),
                    plugin.messages().itemLore("menu.fill.receive", "money", eco.format(Money.total(stack, o.pricePerItem())))));
            set(33, button(Material.LIME_CONCRETE, plugin.messages().item("menu.fill.deliver-all",
                    "amount", String.valueOf(canDeliver)),
                    plugin.messages().itemLore("menu.fill.receive", "money", eco.format(Money.total(canDeliver, o.pricePerItem())))));
        }
        set(45, button(Material.ARROW, plugin.messages().item("menu.common.back"), List.of()));
        fillEmpty(45, 53);
    }

    @Override
    protected void onClick(int slot, InventoryClickEvent event) {
        switch (slot) {
            case 29 -> deliver(true);
            case 33 -> deliver(false);
            case 45 -> new MarketMenu(plugin, viewer, backSort, backPage).open();
            default -> { }
        }
    }

    private void deliver(boolean oneStack) {
        if (!viewer.hasPermission(Perms.FILL)) {
            plugin.messages().send(viewer, "command.no-permission");
            return;
        }
        Order o = plugin.orders().activeOrder(orderId);
        if (o == null) {
            plugin.messages().send(viewer, Result.ORDER_NOT_FOUND.messageKey());
            render();
            return;
        }
        int requested = oneStack ? o.material().getMaxStackSize() : Integer.MAX_VALUE;
        double price = o.pricePerItem();
        plugin.orders().fill(new Actor(viewer.getUniqueId(), viewer.getName()), orderId, requested, (result, delivered) -> {
            if (result == Result.SUCCESS) {
                plugin.messages().send(viewer, "fill.success",
                        "amount", String.valueOf(delivered),
                        "item", Format.itemName(o.material()),
                        "money", plugin.orders().economy().format(Money.total(delivered, price)));
            } else {
                plugin.messages().send(viewer, result.messageKey());
            }
            render();
        });
        render(); // show the reduced item count straight away
    }
}
