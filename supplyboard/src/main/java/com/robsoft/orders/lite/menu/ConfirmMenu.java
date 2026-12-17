package com.robsoft.orders.lite.menu;

import com.robsoft.orders.lite.OrdersLitePlugin;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.List;

/** Yes / No screen for destructive actions. */
public final class ConfirmMenu extends Menu {

    private final Component question;
    private final Runnable onYes;
    private final Runnable onNo;

    public ConfirmMenu(OrdersLitePlugin plugin, Player viewer, Component question, Runnable onYes, Runnable onNo) {
        super(plugin, viewer, 3, plugin.messages().get("menu.confirm.title"));
        this.question = question;
        this.onYes = onYes;
        this.onNo = onNo;
    }

    @Override
    protected void render() {
        set(11, button(Material.RED_CONCRETE, plugin.messages().item("menu.confirm.decline"), List.of()));
        set(13, button(Material.PAPER, question, List.of()));
        set(15, button(Material.LIME_CONCRETE, plugin.messages().item("menu.confirm.accept"), List.of()));
        fillEmpty(0, 26);
    }

    @Override
    protected void onClick(int slot, InventoryClickEvent event) {
        if (slot == 15) onYes.run();
        else if (slot == 11) onNo.run();
    }
}
