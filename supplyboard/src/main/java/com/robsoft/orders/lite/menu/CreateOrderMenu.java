package com.robsoft.orders.lite.menu;

import com.robsoft.orders.core.service.Money;
import com.robsoft.orders.core.service.OrderSettings;
import com.robsoft.orders.lite.Format;
import com.robsoft.orders.lite.OrdersLitePlugin;
import com.robsoft.orders.lite.command.OrdersCommand;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/**
 * Step 2 of creating an order: set amount and price with +/- buttons, then confirm.
 * Shift-click changes by 10x the step. The price is kept in cents so it never drifts.
 */
public final class CreateOrderMenu extends Menu {

    private static final int[] AMOUNT_STEPS = {64, 16, 1};
    private static final long[] PRICE_STEPS_CENTS = {1000, 100, 10};
    // slots: amount row 10-16 (minus 10/11/12, value 13, plus 14/15/16); price row 28-34 (same pattern)
    private static final int AMOUNT_VALUE = 13;
    private static final int PRICE_VALUE = 31;
    private static final int SUMMARY = 4;
    private static final int BACK = 36;
    private static final int CONFIRM = 40;
    private static final int CLOSE = 44;

    private final Material material;
    private int amount;
    private long priceCents;

    private CreateOrderMenu(OrdersLitePlugin plugin, Player viewer, Material material, int amount, long priceCents) {
        super(plugin, viewer, 5, plugin.messages().get("menu.create.title"));
        this.material = material;
        this.amount = amount;
        this.priceCents = priceCents;
        clamp();
    }

    /** Opens the menu with sensible defaults: one stack at 1.00 each (within the server's limits). */
    public static void start(OrdersLitePlugin plugin, Player viewer, Material material) {
        new CreateOrderMenu(plugin, viewer, material, material.getMaxStackSize(), 100).open();
    }

    private void clamp() {
        OrderSettings s = plugin.orders().settings();
        amount = Math.max(s.minAmount(), Math.min(s.maxAmount(), amount));
        // small epsilon: 0.01 * 100 is 1.0000000000000002 in floating point
        long minCents = Math.max(1, (long) Math.ceil(s.minPricePerItem() * 100 - 1e-6));
        long maxCents = Math.max(minCents, (long) Math.floor(s.maxPricePerItem() * 100 + 1e-6));
        priceCents = Math.max(minCents, Math.min(maxCents, priceCents));
    }

    private double price() { return priceCents / 100.0; }

    @Override
    protected void render() {
        getInventory().clear();
        var eco = plugin.orders().economy();
        String item = Format.itemName(material);
        String priceText = eco.format(price());
        String totalText = eco.format(Money.total(amount, price()));

        ItemStack summary = new ItemStack(material);
        ItemMeta meta = summary.getItemMeta();
        if (meta != null) {
            meta.displayName(plugin.messages().item("menu.create.summary", "item", item));
            meta.lore(plugin.messages().itemLore("menu.create.summary-lore",
                    "amount", String.valueOf(amount), "price", priceText, "total", totalText));
            summary.setItemMeta(meta);
        }
        set(SUMMARY, summary);

        for (int i = 0; i < 3; i++) {
            set(10 + i, step(Material.RED_STAINED_GLASS_PANE, "menu.create.minus", String.valueOf(AMOUNT_STEPS[i])));
            set(16 - i, step(Material.LIME_STAINED_GLASS_PANE, "menu.create.plus", String.valueOf(AMOUNT_STEPS[i])));
            String p = eco.format(PRICE_STEPS_CENTS[i] / 100.0);
            set(28 + i, step(Material.RED_STAINED_GLASS_PANE, "menu.create.minus", p));
            set(34 - i, step(Material.LIME_STAINED_GLASS_PANE, "menu.create.plus", p));
        }
        set(AMOUNT_VALUE, button(Material.CHEST, plugin.messages().item("menu.create.amount", "amount", String.valueOf(amount)),
                plugin.messages().itemLore("menu.create.amount-lore",
                        "min", String.valueOf(plugin.orders().settings().minAmount()),
                        "max", String.valueOf(plugin.orders().settings().maxAmount()))));
        set(PRICE_VALUE, button(Material.GOLD_NUGGET, plugin.messages().item("menu.create.price", "price", priceText),
                plugin.messages().itemLore("menu.create.price-lore")));

        set(BACK, button(Material.ARROW, plugin.messages().item("menu.common.back"), List.of()));
        set(CONFIRM, button(Material.LIME_CONCRETE, plugin.messages().item("menu.create.confirm"),
                plugin.messages().itemLore("menu.create.confirm-lore",
                        "amount", String.valueOf(amount), "item", item, "price", priceText, "total", totalText)));
        set(CLOSE, button(Material.BARRIER, plugin.messages().item("menu.create.close"), List.of()));
        fillEmpty(0, 44);
    }

    private ItemStack step(Material icon, String key, String value) {
        return button(icon, plugin.messages().item(key, "step", value), plugin.messages().itemLore("menu.create.step-lore"));
    }

    @Override
    protected void onClick(int slot, InventoryClickEvent event) {
        int factor = event.isShiftClick() ? 10 : 1;
        if (slot >= 10 && slot <= 12) {
            amount -= AMOUNT_STEPS[slot - 10] * factor;
        } else if (slot >= 14 && slot <= 16) {
            amount += AMOUNT_STEPS[16 - slot] * factor;
        } else if (slot >= 28 && slot <= 30) {
            priceCents -= PRICE_STEPS_CENTS[slot - 28] * factor;
        } else if (slot >= 32 && slot <= 34) {
            priceCents += PRICE_STEPS_CENTS[34 - slot] * factor;
        } else if (slot == BACK) {
            new ItemPickMenu(plugin, viewer, 0).open();
            return;
        } else if (slot == CLOSE) {
            viewer.closeInventory();
            return;
        } else if (slot == CONFIRM) {
            viewer.closeInventory();
            OrdersCommand.submitOrder(plugin, viewer, material, amount, price(),
                    () -> new MyOrdersMenu(plugin, viewer).open());
            return;
        } else {
            return;
        }
        clamp();
        render();
    }
}
