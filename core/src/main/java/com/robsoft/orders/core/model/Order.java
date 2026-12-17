package com.robsoft.orders.core.model;

import com.robsoft.orders.core.service.Money;
import org.bukkit.Material;

import java.util.UUID;

/**
 * A buy order: a player wants {@code amountTotal} of {@code material} at {@code pricePerItem} each.
 * The money for the undelivered part is held in escrow by the plugin.
 */
public final class Order {

    private final long id;
    private final UUID buyerId;
    private final String buyerName;
    private final Material material;
    private final int amountTotal;
    private final double pricePerItem;
    private final long createdAt;
    private final long expiresAt;
    private int amountDelivered;
    private OrderStatus status;

    public Order(long id, UUID buyerId, String buyerName, Material material, int amountTotal,
                 double pricePerItem, long createdAt, long expiresAt, int amountDelivered, OrderStatus status) {
        this.id = id;
        this.buyerId = buyerId;
        this.buyerName = buyerName;
        this.material = material;
        this.amountTotal = amountTotal;
        this.pricePerItem = pricePerItem;
        this.createdAt = createdAt;
        this.expiresAt = expiresAt;
        this.amountDelivered = amountDelivered;
        this.status = status;
    }

    public long id() { return id; }
    public UUID buyerId() { return buyerId; }
    public String buyerName() { return buyerName; }
    public Material material() { return material; }
    public int amountTotal() { return amountTotal; }
    public double pricePerItem() { return pricePerItem; }
    public long createdAt() { return createdAt; }
    public long expiresAt() { return expiresAt; }
    public int amountDelivered() { return amountDelivered; }
    public OrderStatus status() { return status; }

    public int amountRemaining() { return amountTotal - amountDelivered; }

    /** Money still held in escrow for this order. */
    public double escrowRemaining() { return Money.total(amountRemaining(), pricePerItem); }

    public double progress() { return amountTotal == 0 ? 1.0 : (double) amountDelivered / amountTotal; }

    public boolean isActive() { return status == OrderStatus.ACTIVE; }

    public boolean isExpired(long now) { return isActive() && now >= expiresAt; }

    public void addDelivered(int amount) {
        if (amount <= 0 || amount > amountRemaining()) {
            throw new IllegalArgumentException("Invalid delivery amount: " + amount);
        }
        amountDelivered += amount;
        if (amountRemaining() == 0) {
            status = OrderStatus.COMPLETED;
        }
    }

    /** Undoes a delivery whose save failed. */
    public void revertDelivered(int amount) {
        if (amount <= 0 || amount > amountDelivered) {
            throw new IllegalArgumentException("Invalid revert amount: " + amount);
        }
        amountDelivered -= amount;
        status = OrderStatus.ACTIVE;
    }

    public void setStatus(OrderStatus status) { this.status = status; }
}
