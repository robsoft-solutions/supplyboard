package com.robsoft.orders.lite.menu;

import com.robsoft.orders.lite.OrdersLitePlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.List;

/** Base class for all chest menus. Clicks are always cancelled; subclasses react to slots. */
public abstract class Menu implements InventoryHolder {

    protected final OrdersLitePlugin plugin;
    protected final Player viewer;
    private final Inventory inventory;

    protected Menu(OrdersLitePlugin plugin, Player viewer, int rows, Component title) {
        this.plugin = plugin;
        this.viewer = viewer;
        this.inventory = Bukkit.createInventory(this, rows * 9, title);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    /** Fills the inventory with the current content. */
    protected abstract void render();

    /** Called for clicks in the top (menu) inventory. */
    protected abstract void onClick(int slot, InventoryClickEvent event);

    public void open() {
        render();
        viewer.openInventory(inventory);
    }

    protected void set(int slot, ItemStack item) {
        inventory.setItem(slot, item);
    }

    protected void fillEmpty(int fromSlot, int toSlot) {
        ItemStack filler = button(Material.GRAY_STAINED_GLASS_PANE, Component.text(" "), List.of());
        for (int i = fromSlot; i <= toSlot; i++) {
            if (inventory.getItem(i) == null) {
                inventory.setItem(i, filler);
            }
        }
    }

    protected static ItemStack button(Material material, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(name);
            meta.lore(lore);
            item.setItemMeta(meta);
        }
        return item;
    }
}
