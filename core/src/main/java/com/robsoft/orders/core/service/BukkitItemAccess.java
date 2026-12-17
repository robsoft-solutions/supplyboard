package com.robsoft.orders.core.service;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** {@link ItemAccess} for online players on the running server. Call from the main thread only. */
public final class BukkitItemAccess implements ItemAccess {

    @Override
    public int countPlain(UUID playerId, Material material) {
        Player p = Bukkit.getPlayer(playerId);
        return p == null ? 0 : InventoryUtil.countPlain(p.getInventory(), material);
    }

    @Override
    public int removePlain(UUID playerId, Material material, int amount) {
        Player p = Bukkit.getPlayer(playerId);
        return p == null ? 0 : InventoryUtil.removePlain(p.getInventory(), material, amount);
    }

    @Override
    public int freeSpace(UUID playerId, Material material) {
        Player p = Bukkit.getPlayer(playerId);
        return p == null ? 0 : InventoryUtil.freeSpaceFor(p.getInventory(), material);
    }

    @Override
    public int give(UUID playerId, Material material, int amount) {
        Player p = Bukkit.getPlayer(playerId);
        if (p == null) {
            return amount;
        }
        return p.getInventory().addItem(stacks(material, amount)).values().stream()
                .mapToInt(ItemStack::getAmount).sum();
    }

    @Override
    public void giveOrDrop(UUID playerId, Material material, int amount) {
        Player p = Bukkit.getPlayer(playerId);
        if (p == null) {
            return;
        }
        p.getInventory().addItem(stacks(material, amount)).values()
                .forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
    }

    private static ItemStack[] stacks(Material material, int amount) {
        int max = material.getMaxStackSize();
        List<ItemStack> list = new ArrayList<>();
        while (amount > 0) {
            int n = Math.min(max, amount);
            list.add(new ItemStack(material, n));
            amount -= n;
        }
        return list.toArray(new ItemStack[0]);
    }
}
