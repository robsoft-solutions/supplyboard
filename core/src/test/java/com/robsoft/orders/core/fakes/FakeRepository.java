package com.robsoft.orders.core.fakes;

import com.robsoft.orders.core.model.Collectable;
import com.robsoft.orders.core.model.Notice;
import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.model.OrderStatus;
import com.robsoft.orders.core.model.TransactionType;
import com.robsoft.orders.core.storage.OrderRepository;
import org.bukkit.Material;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** In-memory storage. {@link #failWrites} makes every write throw, like a broken disk. */
public final class FakeRepository implements OrderRepository {

    public record Tx(long orderId, UUID playerId, TransactionType type, Material material, int amount, double money) { }

    public boolean initialized;
    public boolean failWrites;
    public final Map<Long, Order> orders = new LinkedHashMap<>();
    public final Map<UUID, Map<Material, Integer>> collectables = new HashMap<>();
    public final List<Tx> transactions = new ArrayList<>();
    public final Map<UUID, List<Notice>> notices = new HashMap<>();
    private long nextId = 1;

    private void checkWrite() throws Exception {
        if (!initialized) throw new IllegalStateException("storage used before init()");
        if (failWrites) throw new Exception("disk full (test)");
    }

    @Override public void init() { initialized = true; }

    @Override public List<Order> loadActiveOrders() {
        if (!initialized) throw new IllegalStateException("storage used before init()");
        return orders.values().stream().filter(o -> o.status() == OrderStatus.ACTIVE).map(FakeRepository::copy).toList();
    }

    @Override public List<Order> loadOrdersOf(UUID buyerId, int limit) {
        return orders.values().stream().filter(o -> o.buyerId().equals(buyerId)).limit(limit).map(FakeRepository::copy).toList();
    }

    @Override public long insertOrder(Order o) throws Exception {
        checkWrite();
        long id = nextId++;
        orders.put(id, new Order(id, o.buyerId(), o.buyerName(), o.material(), o.amountTotal(), o.pricePerItem(),
                o.createdAt(), o.expiresAt(), o.amountDelivered(), o.status()));
        return id;
    }

    @Override public void updateOrder(Order o) throws Exception {
        checkWrite();
        orders.put(o.id(), copy(o));
    }

    @Override public void addCollectable(UUID ownerId, Material m, int amount) throws Exception {
        checkWrite();
        collectables.computeIfAbsent(ownerId, k -> new HashMap<>()).merge(m, amount, Integer::sum);
    }

    @Override public List<Collectable> loadCollectables(UUID ownerId) {
        List<Collectable> list = new ArrayList<>();
        collectables.getOrDefault(ownerId, Map.of()).forEach((m, n) -> { if (n > 0) list.add(new Collectable(ownerId, m, n)); });
        return list;
    }

    @Override public int removeCollectable(UUID ownerId, Material m, int amount) throws Exception {
        checkWrite();
        Map<Material, Integer> box = collectables.getOrDefault(ownerId, new HashMap<>());
        int have = box.getOrDefault(m, 0);
        int removed = Math.min(have, amount);
        box.put(m, have - removed);
        return removed;
    }

    @Override public void logTransaction(long orderId, UUID playerId, TransactionType type, Material material,
                                         int amount, double money) throws Exception {
        checkWrite();
        transactions.add(new Tx(orderId, playerId, type, material, amount, money));
    }

    @Override public void addNotice(UUID ownerId, Notice notice) throws Exception {
        checkWrite();
        notices.computeIfAbsent(ownerId, k -> new ArrayList<>()).add(notice);
    }

    @Override public List<Notice> takeNotices(UUID ownerId) {
        List<Notice> list = notices.remove(ownerId);
        return list == null ? List.of() : list;
    }

    @Override public void close() { }

    public int collectable(UUID ownerId, Material m) { return collectables.getOrDefault(ownerId, Map.of()).getOrDefault(m, 0); }

    public double sum(TransactionType type) {
        return transactions.stream().filter(t -> t.type() == type).mapToDouble(Tx::money).sum();
    }

    private static Order copy(Order o) {
        return new Order(o.id(), o.buyerId(), o.buyerName(), o.material(), o.amountTotal(), o.pricePerItem(),
                o.createdAt(), o.expiresAt(), o.amountDelivered(), o.status());
    }
}
