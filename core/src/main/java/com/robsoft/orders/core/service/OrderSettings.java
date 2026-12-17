package com.robsoft.orders.core.service;

import org.bukkit.Material;

import java.util.Set;

/** Rules for creating and filling orders, read from config.yml. Only real items should be in the allowed set. */
public record OrderSettings(
        Set<Material> allowedMaterials,
        int minAmount,
        int maxAmount,
        double minPricePerItem,
        double maxPricePerItem,
        long expiryMillis,
        boolean allowFillOwnOrders
) {
    public boolean isAllowed(Material material) {
        return material != null && allowedMaterials.contains(material);
    }
}
