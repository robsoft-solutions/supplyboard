package com.robsoft.orders.core.model;

import org.bukkit.Material;

/** One offline event for the login summary. {@code money}: paid from escrow (delivery) or refunded (expiry). */
public record Notice(NoticeType type, long orderId, Material material, int amount, double money, long createdAt) {
}
