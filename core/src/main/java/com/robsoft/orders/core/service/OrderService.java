package com.robsoft.orders.core.service;

import com.robsoft.orders.core.economy.EconomyBridge;
import com.robsoft.orders.core.model.Actor;
import com.robsoft.orders.core.model.Collectable;
import com.robsoft.orders.core.model.Notice;
import com.robsoft.orders.core.model.NoticeType;
import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.model.OrderStatus;
import com.robsoft.orders.core.model.TransactionType;
import com.robsoft.orders.core.platform.Platform;
import com.robsoft.orders.core.storage.OrderRepository;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * All order logic.
 *
 * <p>Threading rules: active orders live in an in-memory cache that is only touched on the main
 * server thread, so two players can never fill the same order at the same moment. Database writes
 * go to a single background thread, so the server never waits for the disk.</p>
 *
 * <p>Money rule ("save first, pay second"): money is only paid out after the change that justifies
 * it has been saved. A crash in between can delay a payment (visible in the transaction log) but can
 * never create money. Money is only taken from players before saving, never paid.</p>
 *
 * <p>Money amounts are rounded to cents ({@link Money}); prices are rounded when the order is created.</p>
 *
 * <p>This class makes no Bukkit calls: the server is reached through {@link Platform}, {@link ItemAccess}
 * and {@link EconomyBridge}, so it can be unit-tested.</p>
 */
public final class OrderService {

    public enum Sort { NEWEST, HIGHEST_PRICE }

    /** Called when a buyer should be told about a delivery right away (buyer is online). */
    public interface DeliveryListener {
        void onDelivered(Order order, Actor supplier, int amount);
    }

    private final Platform platform;
    private final OrderRepository repository;
    private final EconomyBridge economy;
    private final ItemAccess items;
    private final ExecutorService db;
    private final Map<Long, Order> active = new LinkedHashMap<>();
    private final Map<UUID, Integer> pendingCreates = new HashMap<>();
    private volatile OrderSettings settings;
    private DeliveryListener deliveryListener = (order, supplier, amount) -> { };

    public OrderService(Platform platform, OrderRepository repository, EconomyBridge economy, ItemAccess items,
                        OrderSettings settings) {
        this(platform, repository, economy, items, settings, Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "RobSoft-Orders-DB");
            t.setDaemon(true);
            return t;
        }));
    }

    /** For tests: lets the caller supply the database executor. */
    public OrderService(Platform platform, OrderRepository repository, EconomyBridge economy, ItemAccess items,
                        OrderSettings settings, ExecutorService db) {
        this.platform = platform;
        this.repository = repository;
        this.economy = economy;
        this.items = items;
        this.settings = settings;
        this.db = db;
    }

    /** Opens the database and loads active orders at startup (the only blocking database calls). */
    public void start() throws Exception {
        repository.init();
        for (Order order : repository.loadActiveOrders()) {
            active.put(order.id(), order);
        }
    }

    public void shutdown() {
        db.shutdown();
        try {
            if (!db.awaitTermination(10, TimeUnit.SECONDS)) {
                platform.logger().warning("Database writes did not finish within 10 seconds.");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        repository.close();
    }

    public void setSettings(OrderSettings settings) { this.settings = settings; }

    public OrderSettings settings() { return settings; }

    public void setDeliveryListener(DeliveryListener listener) { this.deliveryListener = listener; }

    public EconomyBridge economy() { return economy; }

    // ---------------------------------------------------------------- queries (main thread)

    public List<Order> activeOrders(Sort sort) {
        List<Order> list = new ArrayList<>(active.values());
        Comparator<Order> cmp = sort == Sort.HIGHEST_PRICE
                ? Comparator.comparingDouble(Order::pricePerItem).reversed()
                : Comparator.comparingLong(Order::createdAt).reversed();
        list.sort(cmp);
        return list;
    }

    public Order activeOrder(long id) { return active.get(id); }

    /** Active orders of a player, including ones still being saved. */
    public long activeCountOf(UUID buyerId) {
        return active.values().stream().filter(o -> o.buyerId().equals(buyerId)).count()
                + pendingCreates.getOrDefault(buyerId, 0);
    }

    /** Loads a player's recent orders in the background and calls back on the main thread. */
    public void loadOrdersOf(UUID buyerId, Consumer<List<Order>> callback) {
        async(() -> repository.loadOrdersOf(buyerId, 45), callback, List.of());
    }

    public void loadCollectables(UUID ownerId, Consumer<List<Collectable>> callback) {
        async(() -> repository.loadCollectables(ownerId), callback, List.of());
    }

    /** Loads and clears what happened while the player was offline (for the login summary). */
    public void takeNotices(UUID ownerId, Consumer<List<Notice>> callback) {
        async(() -> repository.takeNotices(ownerId), callback, List.of());
    }

    // ---------------------------------------------------------------- actions (main thread)

    public void createOrder(Actor buyer, Material material, int amount, double requestedPrice, int maxActive,
                            Consumer<Result> callback) {
        OrderSettings s = settings;
        double pricePerItem = Money.round(requestedPrice);
        if (!s.isAllowed(material)) { callback.accept(Result.ITEM_NOT_ALLOWED); return; }
        if (amount < s.minAmount() || amount > s.maxAmount()) { callback.accept(Result.AMOUNT_OUT_OF_RANGE); return; }
        if (!Double.isFinite(pricePerItem) || pricePerItem <= 0
                || pricePerItem < s.minPricePerItem() || pricePerItem > s.maxPricePerItem()) {
            callback.accept(Result.PRICE_OUT_OF_RANGE); return;
        }
        if (activeCountOf(buyer.id()) >= maxActive) { callback.accept(Result.TOO_MANY_ORDERS); return; }

        double total = Money.total(amount, pricePerItem);
        if (!economy.has(buyer.id(), total)) { callback.accept(Result.NOT_ENOUGH_MONEY); return; }
        if (!economy.withdraw(buyer.id(), total)) { callback.accept(Result.ECONOMY_ERROR); return; }

        long now = System.currentTimeMillis();
        Order draft = new Order(0, buyer.id(), buyer.name(), material, amount, pricePerItem,
                now, now + s.expiryMillis(), 0, OrderStatus.ACTIVE);

        pendingCreates.merge(buyer.id(), 1, Integer::sum);
        CompletableFuture.supplyAsync(() -> {
            try {
                long id = repository.insertOrder(draft);
                repository.logTransaction(id, buyer.id(), TransactionType.ESCROW_HOLD, material, amount, total);
                return id;
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }, db).whenComplete((id, error) -> platform.runSync(() -> {
            pendingCreates.computeIfPresent(buyer.id(), (k, n) -> n <= 1 ? null : n - 1);
            if (error != null) {
                platform.logger().log(Level.SEVERE, "Could not save new order; refunding " + buyer.name(), error);
                economy.deposit(buyer.id(), total);
                callback.accept(Result.STORAGE_ERROR);
                return;
            }
            Order saved = new Order(id, draft.buyerId(), draft.buyerName(), material, amount, pricePerItem,
                    draft.createdAt(), draft.expiresAt(), 0, OrderStatus.ACTIVE);
            active.put(id, saved);
            callback.accept(Result.SUCCESS);
        }));
    }

    /**
     * Delivers up to {@code requested} items from the supplier's inventory to an order.
     * The callback receives the result and how many items were delivered.
     */
    public void fill(Actor supplier, long orderId, int requested, BiConsumer<Result, Integer> callback) {
        Order order = active.get(orderId);
        if (order == null) { callback.accept(Result.ORDER_NOT_FOUND, 0); return; }
        if (!order.isActive()) { callback.accept(Result.ORDER_NOT_ACTIVE, 0); return; }
        if (!settings.allowFillOwnOrders() && order.buyerId().equals(supplier.id())) {
            callback.accept(Result.OWN_ORDER, 0); return;
        }
        int have = items.countPlain(supplier.id(), order.material());
        int amount = Math.min(Math.min(requested, have), order.amountRemaining());
        if (amount <= 0) { callback.accept(Result.NO_MATCHING_ITEMS, 0); return; }

        // 1. Take the items and reserve that part of the order (main thread, so nobody can fill it twice).
        int removed = items.removePlain(supplier.id(), order.material(), amount);
        if (removed <= 0) { callback.accept(Result.NO_MATCHING_ITEMS, 0); return; }
        order.addDelivered(removed);
        if (!order.isActive()) {
            active.remove(order.id());
        }
        double payout = Money.total(removed, order.pricePerItem());

        // 2. Save the delivery. 3. Only then pay the supplier.
        CompletableFuture.runAsync(() -> {
            try {
                repository.updateOrder(order);
                repository.addCollectable(order.buyerId(), order.material(), removed);
                repository.logTransaction(order.id(), supplier.id(), TransactionType.DELIVERY, order.material(), removed, 0);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }, db).whenComplete((ignored, error) -> platform.runSync(() -> {
            if (error != null) {
                platform.logger().log(Level.SEVERE, "Could not save delivery to order #" + order.id()
                        + "; returning items to " + supplier.name(), error);
                order.revertDelivered(removed);
                active.put(order.id(), order);
                items.giveOrDrop(supplier.id(), order.material(), removed);
                callback.accept(Result.STORAGE_ERROR, 0);
                return;
            }
            if (!economy.deposit(supplier.id(), payout)) {
                platform.logger().severe("PAYOUT FAILED: " + supplier.name() + " delivered " + removed + "x "
                        + order.material() + " to order #" + order.id() + " but could not be paid "
                        + payout + ". Pay manually.");
                callback.accept(Result.ECONOMY_ERROR, 0);
                return;
            }
            write(() -> repository.logTransaction(order.id(), supplier.id(), TransactionType.PAYOUT,
                    order.material(), removed, payout));
            if (platform.isOnline(order.buyerId())) {
                deliveryListener.onDelivered(order, supplier, removed);
            } else {
                long now = System.currentTimeMillis();
                write(() -> repository.addNotice(order.buyerId(),
                        new Notice(NoticeType.DELIVERY, order.id(), order.material(), removed, payout, now)));
            }
            callback.accept(Result.SUCCESS, removed);
        }));
    }

    /** Cancels an order and refunds the remaining escrow. Admins may cancel any order. */
    public void cancel(Actor actor, long orderId, boolean admin, Consumer<Result> callback) {
        Order order = active.get(orderId);
        if (order == null) { callback.accept(Result.ORDER_NOT_FOUND); return; }
        if (!admin && !order.buyerId().equals(actor.id())) { callback.accept(Result.NOT_OWNER); return; }
        closeWithRefund(order, OrderStatus.CANCELLED, callback);
    }

    /** Expires overdue orders; call every few minutes from the main thread. Returns how many were started. */
    public int expireOverdue() {
        long now = System.currentTimeMillis();
        int expired = 0;
        for (Order order : new ArrayList<>(active.values())) {
            if (order.isExpired(now)) {
                closeWithRefund(order, OrderStatus.EXPIRED, result -> { });
                expired++;
            }
        }
        return expired;
    }

    /** Test helper (admin command, only with debug on): expires every active order now. */
    public int expireAllNow() {
        int n = 0;
        for (Order order : new ArrayList<>(active.values())) {
            closeWithRefund(order, OrderStatus.EXPIRED, result -> { });
            n++;
        }
        return n;
    }

    /** Moves collectable items of one material into the player's inventory, as many as fit. */
    public void collect(Actor player, Material material, Consumer<Result> callback) {
        int space = items.freeSpace(player.id(), material);
        if (space <= 0) { callback.accept(Result.INVENTORY_FULL); return; }
        UUID id = player.id();
        async(() -> {
            int removed = repository.removeCollectable(id, material, space);
            if (removed > 0) {
                repository.logTransaction(0, id, TransactionType.COLLECT, material, removed, 0);
            }
            return removed;
        }, removed -> {
            if (removed <= 0) { callback.accept(Result.NOTHING_TO_COLLECT); return; }
            int notGiven = items.give(id, material, removed);
            if (notGiven > 0) {
                write(() -> repository.addCollectable(id, material, notGiven)); // put back, nothing is lost
            }
            callback.accept(Result.SUCCESS);
        }, 0);
    }

    // ---------------------------------------------------------------- internals

    /** Save first (status + refund log), refund second. */
    private void closeWithRefund(Order order, OrderStatus newStatus, Consumer<Result> callback) {
        double refund = order.escrowRemaining();
        int remaining = order.amountRemaining();
        order.setStatus(newStatus);
        active.remove(order.id());
        CompletableFuture.runAsync(() -> {
            try {
                repository.updateOrder(order);
                repository.logTransaction(order.id(), order.buyerId(), TransactionType.REFUND,
                        order.material(), remaining, refund);
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }, db).whenComplete((ignored, error) -> platform.runSync(() -> {
            if (error != null) {
                platform.logger().log(Level.SEVERE, "Could not close order #" + order.id() + "; it stays active.", error);
                order.setStatus(OrderStatus.ACTIVE);
                active.put(order.id(), order);
                callback.accept(Result.STORAGE_ERROR);
                return;
            }
            if (!economy.deposit(order.buyerId(), refund)) {
                platform.logger().severe("REFUND FAILED for order #" + order.id() + ": " + refund
                        + " to " + order.buyerName() + ". Pay manually.");
                callback.accept(Result.ECONOMY_ERROR);
                return;
            }
            if (newStatus == OrderStatus.EXPIRED && !platform.isOnline(order.buyerId())) {
                long now = System.currentTimeMillis();
                write(() -> repository.addNotice(order.buyerId(),
                        new Notice(NoticeType.EXPIRED, order.id(), order.material(), remaining, refund, now)));
            }
            callback.accept(Result.SUCCESS);
        }));
    }

    @FunctionalInterface
    private interface DbTask { void run() throws Exception; }

    @FunctionalInterface
    private interface DbQuery<T> { T get() throws Exception; }

    private void write(DbTask task) {
        db.execute(() -> {
            try {
                task.run();
            } catch (Exception e) {
                platform.logger().log(Level.SEVERE, "Database write failed", e);
            }
        });
    }

    private <T> void async(DbQuery<T> query, Consumer<T> callback, T fallback) {
        db.execute(() -> {
            T value;
            try {
                value = query.get();
            } catch (Exception e) {
                platform.logger().log(Level.SEVERE, "Database read failed", e);
                value = fallback;
            }
            T result = value;
            if (platform.isEnabled()) {
                platform.runSync(() -> callback.accept(result));
            }
        });
    }
}
