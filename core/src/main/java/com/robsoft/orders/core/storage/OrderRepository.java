package com.robsoft.orders.core.storage;

import com.robsoft.orders.core.model.Collectable;
import com.robsoft.orders.core.model.Notice;
import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.model.TransactionType;
import org.bukkit.Material;

import java.util.List;
import java.util.UUID;

/**
 * Storage for orders. Lite uses SQLite; Pro will add MySQL without touching game logic.
 * Implementations are called from a single background thread, never from the main server thread.
 */
public interface OrderRepository extends AutoCloseable {

    void init() throws Exception;

    /** Loads orders that are still active (used to fill the in-memory cache at startup). */
    List<Order> loadActiveOrders() throws Exception;

    /** Loads all orders of one buyer, newest first, up to {@code limit}. */
    List<Order> loadOrdersOf(UUID buyerId, int limit) throws Exception;

    /** Inserts a new order and returns its generated id. */
    long insertOrder(Order order) throws Exception;

    void updateOrder(Order order) throws Exception;

    /** Adds delivered items to a buyer's collection box (merging with an existing stack of the same material). */
    void addCollectable(UUID ownerId, Material material, int amount) throws Exception;

    List<Collectable> loadCollectables(UUID ownerId) throws Exception;

    /** Removes up to {@code amount} of a collectable; returns how many were removed. */
    int removeCollectable(UUID ownerId, Material material, int amount) throws Exception;

    void logTransaction(long orderId, UUID playerId, TransactionType type, Material material,
                        int amount, double money) throws Exception;

    /** Remembers something that happened while the player was offline. */
    void addNotice(UUID ownerId, Notice notice) throws Exception;

    /** Returns all waiting notices of a player and deletes them. */
    List<Notice> takeNotices(UUID ownerId) throws Exception;

    @Override
    void close();
}
