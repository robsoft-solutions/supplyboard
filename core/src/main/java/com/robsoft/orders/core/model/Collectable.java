package com.robsoft.orders.core.model;

import org.bukkit.Material;

import java.util.UUID;

/** Items delivered to a buyer that are waiting in their collection box. */
public record Collectable(UUID ownerId, Material material, int amount) {
}
