package com.robsoft.orders.lite.menu;

import com.robsoft.orders.core.service.OrderService;
import com.robsoft.orders.core.service.OrderSettings;
import com.robsoft.orders.lite.Format;
import com.robsoft.orders.lite.OrdersLitePlugin;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.List;

/** Step 1 of creating an order: pick the item (all items the server allows, 45 per page, or the item in hand). */
public final class ItemPickMenu extends Menu {

    private static final int PAGE_SIZE = 45;
    private final int page;
    private List<Material> shown = List.of();

    public ItemPickMenu(OrdersLitePlugin plugin, Player viewer, int page) {
        super(plugin, viewer, 6, plugin.messages().get("menu.pick.title"));
        this.page = Math.max(0, page);
    }

    @Override
    protected void render() {
        getInventory().clear();
        List<Material> all = new ArrayList<>(plugin.orders().settings().allowedMaterials());
        int from = page * PAGE_SIZE;
        shown = from >= all.size() ? List.of() : all.subList(from, Math.min(all.size(), from + PAGE_SIZE));
        for (int i = 0; i < shown.size(); i++) {
            Material m = shown.get(i);
            set(i, button(m, plugin.messages().item("menu.pick.item", "item", Format.itemName(m)),
                    plugin.messages().itemLore("menu.pick.item-lore")));
        }
        if (all.isEmpty()) {
            set(22, button(Material.BARRIER, plugin.messages().item("menu.pick.none"), List.of()));
        }
        if (page > 0) {
            set(45, button(Material.ARROW, plugin.messages().item("menu.common.previous"), List.of()));
        }
        Material hand = handItem();
        set(48, button(hand != null ? hand : Material.BARRIER,
                plugin.messages().item("menu.pick.hand"),
                hand != null
                        ? plugin.messages().itemLore("menu.pick.hand-lore", "item", Format.itemName(hand))
                        : plugin.messages().itemLore("menu.pick.hand-none")));
        set(49, button(Material.ARROW, plugin.messages().item("menu.common.back"), List.of()));
        if (from + PAGE_SIZE < all.size()) {
            set(53, button(Material.ARROW, plugin.messages().item("menu.common.next"), List.of()));
        }
        fillEmpty(45, 53);
    }

    /** The item in the main hand, if the server allows ordering it. */
    private Material handItem() {
        Material m = viewer.getInventory().getItemInMainHand().getType();
        OrderSettings s = plugin.orders().settings();
        return s.isAllowed(m) ? m : null;
    }

    @Override
    protected void onClick(int slot, InventoryClickEvent event) {
        if (slot < PAGE_SIZE) {
            if (slot < shown.size()) {
                CreateOrderMenu.start(plugin, viewer, shown.get(slot));
            }
            return;
        }
        switch (slot) {
            case 45 -> { if (page > 0) new ItemPickMenu(plugin, viewer, page - 1).open(); }
            case 48 -> {
                Material hand = handItem();
                if (hand != null) CreateOrderMenu.start(plugin, viewer, hand);
            }
            case 49 -> new MarketMenu(plugin, viewer, OrderService.Sort.NEWEST, 0).open();
            case 53 -> new ItemPickMenu(plugin, viewer, page + 1).open();
            default -> { }
        }
    }
}
