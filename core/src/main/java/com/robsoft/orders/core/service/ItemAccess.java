package com.robsoft.orders.core.service;

import org.bukkit.Material;

import java.util.UUID;

/**
 * Item movements in a player's inventory. Production uses {@link BukkitItemAccess}; tests use a fake.
 * Only plain items count (no custom name, lore, enchantments or damage).
 */
public interface ItemAccess {

    int countPlain(UUID playerId, Material material);

    /** Removes up to {@code amount} plain items; returns how many were removed. 0 if the player is offline. */
    int removePlain(UUID playerId, Material material, int amount);

    /** How many more of {@code material} fit into the player's inventory. 0 if offline. */
    int freeSpace(UUID playerId, Material material);

    /** Adds items to the inventory; returns how many did NOT fit (all of them if the player is offline). */
    int give(UUID playerId, Material material, int amount);

    /** Gives items back, dropping what doesn't fit at the player's feet. Does nothing if offline. */
    void giveOrDrop(UUID playerId, Material material, int amount);
}
