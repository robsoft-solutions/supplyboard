package com.robsoft.orders.core.service;

import com.robsoft.orders.core.fakes.DirectExecutor;
import com.robsoft.orders.core.fakes.FakeEconomy;
import com.robsoft.orders.core.fakes.FakeItems;
import com.robsoft.orders.core.fakes.FakePlatform;
import com.robsoft.orders.core.fakes.FakeRepository;
import com.robsoft.orders.core.model.Actor;
import com.robsoft.orders.core.model.NoticeType;
import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.model.OrderStatus;
import com.robsoft.orders.core.model.TransactionType;
import org.bukkit.Material;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OrderServiceTest {

    private static final double EPS = 1e-9;

    private final Actor buyer = new Actor(UUID.randomUUID(), "Buyer");
    private final Actor supplier = new Actor(UUID.randomUUID(), "Supplier");

    private FakePlatform platform;
    private FakeRepository repo;
    private FakeEconomy eco;
    private FakeItems items;
    private OrderService service;

    private static OrderSettings settings(boolean allowOwn) {
        return new OrderSettings(EnumSet.of(Material.DIAMOND, Material.COBBLESTONE, Material.STONE),
                1, 2304, 0.01, 1_000_000, TimeUnit.DAYS.toMillis(7), allowOwn);
    }

    @BeforeEach
    void setUp() throws Exception {
        platform = new FakePlatform();
        platform.online.add(buyer.id());
        platform.online.add(supplier.id());
        repo = new FakeRepository();
        eco = new FakeEconomy();
        items = new FakeItems();
        service = new OrderService(platform, repo, eco, items, settings(false), new DirectExecutor());
        service.start();
        eco.set(buyer.id(), 1000);
        eco.set(supplier.id(), 0);
    }

    private Result create(Material m, int amount, double price) {
        AtomicReference<Result> r = new AtomicReference<>();
        service.createOrder(buyer, m, amount, price, 5, r::set);
        return r.get();
    }

    private long onlyActiveId() {
        List<Order> list = service.activeOrders(OrderService.Sort.NEWEST);
        assertEquals(1, list.size());
        return list.get(0).id();
    }

    private int fill(Actor who, long id, int requested) {
        AtomicInteger delivered = new AtomicInteger(-1);
        service.fill(who, id, requested, (r, n) -> delivered.set(n));
        return delivered.get();
    }

    private Result cancel(Actor who, long id, boolean admin) {
        AtomicReference<Result> r = new AtomicReference<>();
        service.cancel(who, id, admin, r::set);
        return r.get();
    }

    // ------------------------------------------------------------------ startup

    @Test
    void startOpensStorageBeforeUsingIt() {
        // Regression for the 0.1.1 blocker: the database was never opened.
        assertTrue(repo.initialized);
    }

    @Test
    void startLoadsActiveOrdersOnly() throws Exception {
        assertEquals(Result.SUCCESS, create(Material.DIAMOND, 10, 1));
        assertEquals(Result.SUCCESS, create(Material.STONE, 10, 1));
        cancel(buyer, service.activeOrders(OrderService.Sort.NEWEST).get(0).id(), false);

        OrderService restarted = new OrderService(platform, repo, eco, items, settings(false), new DirectExecutor());
        restarted.start();
        assertEquals(1, restarted.activeOrders(OrderService.Sort.NEWEST).size());
    }

    // ------------------------------------------------------------------ create

    @Test
    void createHoldsMoneyAndSavesOrder() {
        assertEquals(Result.SUCCESS, create(Material.DIAMOND, 64, 10));
        assertEquals(360, eco.balance(buyer.id()), EPS);
        assertEquals(1, repo.orders.size());
        assertEquals(640, repo.sum(TransactionType.ESCROW_HOLD), EPS);
        assertEquals(1, service.activeCountOf(buyer.id()));
    }

    @Test
    void createRefusedWithoutEnoughMoney() {
        eco.set(buyer.id(), 100);
        assertEquals(Result.NOT_ENOUGH_MONEY, create(Material.DIAMOND, 64, 10));
        assertEquals(100, eco.balance(buyer.id()), EPS);
        assertTrue(repo.orders.isEmpty());
    }

    @Test
    void createChecksItemAmountAndPrice() {
        assertEquals(Result.ITEM_NOT_ALLOWED, create(Material.DIAMOND_SWORD, 1, 10));
        assertEquals(Result.AMOUNT_OUT_OF_RANGE, create(Material.DIAMOND, 0, 10));
        assertEquals(Result.AMOUNT_OUT_OF_RANGE, create(Material.DIAMOND, 999_999, 1));
        assertEquals(Result.PRICE_OUT_OF_RANGE, create(Material.DIAMOND, 1, -5));
        assertEquals(Result.PRICE_OUT_OF_RANGE, create(Material.DIAMOND, 1, 0));
        assertEquals(Result.PRICE_OUT_OF_RANGE, create(Material.DIAMOND, 1, 0.004)); // rounds to 0.00
        assertEquals(Result.PRICE_OUT_OF_RANGE, create(Material.DIAMOND, 1, Double.NaN));
        assertEquals(1000, eco.balance(buyer.id()), EPS);
    }

    @Test
    void createRespectsActiveOrderLimit() {
        AtomicReference<Result> r = new AtomicReference<>();
        for (int i = 0; i < 2; i++) {
            service.createOrder(buyer, Material.STONE, 1, 1, 2, r::set);
            assertEquals(Result.SUCCESS, r.get());
        }
        service.createOrder(buyer, Material.STONE, 1, 1, 2, r::set);
        assertEquals(Result.TOO_MANY_ORDERS, r.get());
        assertEquals(998, eco.balance(buyer.id()), EPS);
    }

    @Test
    void createSaveFailureRefundsBuyer() {
        repo.failWrites = true;
        assertEquals(Result.STORAGE_ERROR, create(Material.DIAMOND, 10, 10));
        assertEquals(1000, eco.balance(buyer.id()), EPS);
        assertTrue(service.activeOrders(OrderService.Sort.NEWEST).isEmpty());
        assertEquals(0, service.activeCountOf(buyer.id()));
    }

    @Test
    void priceIsRoundedToCentsAndTotalsAddUp() {
        assertEquals(Result.SUCCESS, create(Material.COBBLESTONE, 3, 0.333));
        Order o = service.activeOrder(onlyActiveId());
        assertEquals(0.33, o.pricePerItem(), EPS);
        assertEquals(1000 - 0.99, eco.balance(buyer.id()), EPS);
        assertEquals(0.99, repo.sum(TransactionType.ESCROW_HOLD), EPS);
    }

    // ------------------------------------------------------------------ fill

    @Test
    void fillTakesItemsSavesThenPays() {
        create(Material.DIAMOND, 64, 10);
        long id = onlyActiveId();
        items.set(supplier.id(), Material.DIAMOND, 100);

        assertEquals(64, fill(supplier, id, Integer.MAX_VALUE));
        assertEquals(36, items.count(supplier.id(), Material.DIAMOND));
        assertEquals(640, eco.balance(supplier.id()), EPS);
        assertEquals(64, repo.collectable(buyer.id(), Material.DIAMOND));
        assertEquals(OrderStatus.COMPLETED, repo.orders.get(id).status());
        assertNull(service.activeOrder(id));
        assertEquals(640, repo.sum(TransactionType.PAYOUT), EPS);
    }

    @Test
    void fillNeverDeliversMoreThanHeldOrWanted() {
        create(Material.DIAMOND, 64, 10);
        long id = onlyActiveId();
        items.set(supplier.id(), Material.DIAMOND, 10);
        assertEquals(10, fill(supplier, id, 64));
        assertEquals(0, fill(supplier, id, 64)); // nothing left in inventory
        assertEquals(54, service.activeOrder(id).amountRemaining());
        assertEquals(100, eco.balance(supplier.id()), EPS);
    }

    @Test
    void fillSaveFailureReturnsItemsAndPaysNothing() {
        create(Material.DIAMOND, 64, 10);
        long id = onlyActiveId();
        items.set(supplier.id(), Material.DIAMOND, 64);
        repo.failWrites = true;

        AtomicReference<Result> r = new AtomicReference<>();
        service.fill(supplier, id, 64, (res, n) -> r.set(res));
        assertEquals(Result.STORAGE_ERROR, r.get());
        assertEquals(64, items.count(supplier.id(), Material.DIAMOND));
        assertEquals(0, eco.balance(supplier.id()), EPS);
        assertNotNull(service.activeOrder(id));
        assertEquals(64, service.activeOrder(id).amountRemaining());
    }

    @Test
    void fillOwnOrderOnlyWhenAllowed() {
        create(Material.DIAMOND, 10, 1);
        long id = onlyActiveId();
        items.set(buyer.id(), Material.DIAMOND, 10);
        AtomicReference<Result> r = new AtomicReference<>();
        service.fill(buyer, id, 10, (res, n) -> r.set(res));
        assertEquals(Result.OWN_ORDER, r.get());

        service.setSettings(settings(true));
        assertEquals(10, fill(buyer, id, 10));
    }

    @Test
    void payoutFailureIsReportedNotRetried() {
        create(Material.DIAMOND, 10, 1);
        long id = onlyActiveId();
        items.set(supplier.id(), Material.DIAMOND, 10);
        eco.failDeposits = true;
        AtomicReference<Result> r = new AtomicReference<>();
        service.fill(supplier, id, 10, (res, n) -> r.set(res));
        assertEquals(Result.ECONOMY_ERROR, r.get());
        // the delivery itself was saved; the missing payment is logged for the admin (no PAYOUT entry)
        assertEquals(10, repo.collectable(buyer.id(), Material.DIAMOND));
        assertEquals(0, repo.sum(TransactionType.PAYOUT), EPS);
    }

    // ------------------------------------------------------------------ cancel / expire

    @Test
    void cancelRefundsExactlyTheUndeliveredPart() {
        create(Material.DIAMOND, 1000, 0.5);
        long id = onlyActiveId();
        items.set(supplier.id(), Material.DIAMOND, 236);
        fill(supplier, id, Integer.MAX_VALUE);

        assertEquals(Result.SUCCESS, cancel(buyer, id, false));
        assertEquals(1000 - 500 + 382, eco.balance(buyer.id()), EPS);
        assertEquals(OrderStatus.CANCELLED, repo.orders.get(id).status());
        assertNull(service.activeOrder(id));
    }

    @Test
    void cancelSaveFailureKeepsOrderAndMoney() {
        create(Material.DIAMOND, 10, 10);
        long id = onlyActiveId();
        repo.failWrites = true;
        assertEquals(Result.STORAGE_ERROR, cancel(buyer, id, false));
        assertNotNull(service.activeOrder(id));
        assertEquals(900, eco.balance(buyer.id()), EPS);
    }

    @Test
    void onlyOwnerOrAdminCanCancel() {
        create(Material.DIAMOND, 10, 10);
        long id = onlyActiveId();
        assertEquals(Result.NOT_OWNER, cancel(supplier, id, false));
        assertEquals(Result.SUCCESS, cancel(supplier, id, true));
        assertEquals(1000, eco.balance(buyer.id()), EPS);
    }

    @Test
    void expireRefundsAndTellsOfflineBuyerLater() {
        create(Material.DIAMOND, 10, 10);
        platform.online.remove(buyer.id());
        assertEquals(1, service.expireAllNow());
        assertEquals(1000, eco.balance(buyer.id()), EPS);

        List<com.robsoft.orders.core.model.Notice> got = new ArrayList<>();
        service.takeNotices(buyer.id(), got::addAll);
        assertEquals(1, got.size());
        assertEquals(NoticeType.EXPIRED, got.get(0).type());
        assertEquals(100, got.get(0).money(), EPS);

        List<com.robsoft.orders.core.model.Notice> again = new ArrayList<>();
        service.takeNotices(buyer.id(), again::addAll);
        assertTrue(again.isEmpty(), "notices are shown once");
    }

    @Test
    void offlineBuyerGetsDeliveryNoticeOnlineBuyerGetsMessage() {
        create(Material.DIAMOND, 20, 1);
        long id = onlyActiveId();
        items.set(supplier.id(), Material.DIAMOND, 20);
        List<Integer> told = new ArrayList<>();
        service.setDeliveryListener((order, who, n) -> told.add(n));

        fill(supplier, id, 5);                  // buyer online
        platform.online.remove(buyer.id());
        fill(supplier, id, 7);                  // buyer offline

        assertEquals(List.of(5), told);
        assertEquals(1, repo.notices.get(buyer.id()).size());
        assertEquals(7, repo.notices.get(buyer.id()).get(0).amount());
    }

    // ------------------------------------------------------------------ collect

    @Test
    void collectGivesWhatFitsAndKeepsTheRest() {
        service.setSettings(settings(true));
        create(Material.COBBLESTONE, 100, 0.1);
        long id = onlyActiveId();
        items.set(buyer.id(), Material.COBBLESTONE, 100);
        fill(buyer, id, 100);                   // all 100 now in the collection box
        items.set(buyer.id(), Material.COBBLESTONE, 0);
        items.capacity = 30;

        AtomicReference<Result> r = new AtomicReference<>();
        service.collect(buyer, Material.COBBLESTONE, r::set);
        assertEquals(Result.SUCCESS, r.get());
        assertEquals(30, items.count(buyer.id(), Material.COBBLESTONE));
        assertEquals(70, repo.collectable(buyer.id(), Material.COBBLESTONE));

        service.collect(buyer, Material.COBBLESTONE, r::set);
        assertEquals(Result.INVENTORY_FULL, r.get());
        assertEquals(70, repo.collectable(buyer.id(), Material.COBBLESTONE));
    }

    // ------------------------------------------------------------------ the money check (test G)

    @Test
    void noMoneyIsCreatedOrLost() {
        service.setSettings(settings(true));
        double start = eco.balance(buyer.id()) + eco.balance(supplier.id());
        create(Material.DIAMOND, 64, 10);
        create(Material.COBBLESTONE, 1000, 0.07);
        create(Material.STONE, 3, 0.333);
        List<Order> active = service.activeOrders(OrderService.Sort.NEWEST);
        items.set(supplier.id(), Material.DIAMOND, 50);
        items.set(supplier.id(), Material.COBBLESTONE, 777);
        for (Order o : active) {
            fill(supplier, o.id(), 13);
            fill(supplier, o.id(), Integer.MAX_VALUE);
        }
        cancel(buyer, active.get(1).id(), false);
        service.expireAllNow();

        double end = eco.balance(buyer.id()) + eco.balance(supplier.id());
        assertEquals(start, end, 1e-6, "all money must end up with a player");
        double held = repo.sum(TransactionType.ESCROW_HOLD);
        double out = repo.sum(TransactionType.PAYOUT) + repo.sum(TransactionType.REFUND);
        assertEquals(held, out, 1e-6, "every held cent is paid out or refunded");
        assertTrue(service.activeOrders(OrderService.Sort.NEWEST).isEmpty());
    }

    @Test
    void orderRejectsImpossibleDeliveries() {
        Order o = new Order(1, buyer.id(), "B", Material.DIAMOND, 10, 1, 0, 1, 0, OrderStatus.ACTIVE);
        assertThrows(IllegalArgumentException.class, () -> o.addDelivered(11));
        assertThrows(IllegalArgumentException.class, () -> o.addDelivered(0));
        o.addDelivered(10);
        assertFalse(o.isActive());
    }
}
