package com.robsoft.orders.core.service;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.inventory.meta.ItemMeta;

/** Helpers for counting and moving plain (unmodified) items. */
public final class InventoryUtil {

    private InventoryUtil() {
    }

    /** Lite only trades plain items: no custom name, lore, enchantments or damage (anti-scam rule). */
    public static boolean isPlain(ItemStack stack, Material material) {
        if (stack == null || stack.getType() != material) {
            return false;
        }
        if (!stack.hasItemMeta()) {
            return true;
        }
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return true;
        }
        if (meta.hasDisplayName() || meta.hasLore() || meta.hasEnchants()) {
            return false;
        }
        return !(meta instanceof Damageable damageable && damageable.hasDamage());
    }

    public static int countPlain(PlayerInventory inventory, Material material) {
        int count = 0;
        for (ItemStack stack : inventory.getStorageContents()) {
            if (isPlain(stack, material)) {
                count += stack.getAmount();
            }
        }
        return count;
    }

    /** Removes up to {@code amount} plain items; returns how many were removed. */
    public static int removePlain(PlayerInventory inventory, Material material, int amount) {
        int remaining = amount;
        ItemStack[] contents = inventory.getStorageContents();
        for (int i = 0; i < contents.length && remaining > 0; i++) {
            ItemStack stack = contents[i];
            if (!isPlain(stack, material)) {
                continue;
            }
            int take = Math.min(remaining, stack.getAmount());
            if (take == stack.getAmount()) {
                contents[i] = null;
            } else {
                stack.setAmount(stack.getAmount() - take);
            }
            remaining -= take;
        }
        inventory.setStorageContents(contents);
        return amount - remaining;
    }

    /** How many of {@code material} would fit into the inventory's storage slots. */
    public static int freeSpaceFor(PlayerInventory inventory, Material material) {
        int max = material.getMaxStackSize();
        int space = 0;
        for (ItemStack stack : inventory.getStorageContents()) {
            if (stack == null || stack.getType().isAir()) {
                space += max;
            } else if (isPlain(stack, material)) {
                space += Math.max(0, max - stack.getAmount());
            }
        }
        return space;
    }
}
