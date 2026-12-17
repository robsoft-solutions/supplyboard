package com.robsoft.orders.core.service;

import com.robsoft.orders.core.fakes.DirectExecutor;
import com.robsoft.orders.core.fakes.FakeEconomy;
import com.robsoft.orders.core.fakes.FakeItems;
import com.robsoft.orders.core.fakes.FakePlatform;
import com.robsoft.orders.core.fakes.FakeRepository;
import com.robsoft.orders.core.model.Actor;
import com.robsoft.orders.core.model.Notice;
import com.robsoft.orders.core.model.NoticeType;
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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Several players acting on the same orders (what a second tester would check in-game). */
class MultiPlayerTest {

    private static final double EPS = 1e-9;

    private final Actor buyer = new Actor(UUID.randomUUID(), "Buyer");
    private final Actor alice = new Actor(UUID.randomUUID(), "Alice");
    private final Actor bob = new Actor(UUID.randomUUID(), "Bob");

    private FakePlatform platform;
    private FakeRepository repo;
    private FakeEconomy eco;
    private FakeItems items;
    private OrderService service;
    private long orderId;

    @BeforeEach
    void setUp() throws Exception {
        platform = new FakePlatform();
        platform.online.add(buyer.id());
        platform.online.add(alice.id());
        platform.online.add(bob.id());
        repo = new FakeRepository();
        eco = new FakeEconomy();
        items = new FakeItems();
        service = new OrderService(platform, repo, eco, items,
                new OrderSettings(EnumSet.of(Material.DIAMOND), 1, 2304, 0.01, 1_000_000,
                        TimeUnit.DAYS.toMillis(7), false),
                new DirectExecutor());
        service.start();
        eco.set(buyer.id(), 1000);
        eco.set(alice.id(), 0);
        eco.set(bob.id(), 0);
        AtomicReference<Result> r = new AtomicReference<>();
        service.createOrder(buyer, Material.DIAMOND, 64, 2.5, 5, r::set);
        assertEquals(Result.SUCCESS, r.get());
        orderId = service.activeOrders(OrderService.Sort.NEWEST).get(0).id();
    }

    private int fill(Actor who, int requested) {
        AtomicInteger n = new AtomicInteger(-1);
        service.fill(who, orderId, requested, (res, delivered) -> n.set(delivered));
        return n.get();
    }

    @Test
    void twoSuppliersShareOneOrder() {
        items.set(alice.id(), Material.DIAMOND, 40);
        items.set(bob.id(), Material.DIAMOND, 40);

        assertEquals(40, fill(alice, Integer.MAX_VALUE));
        assertEquals(24, fill(bob, Integer.MAX_VALUE));   // only what was still wanted
        assertEquals(0, fill(bob, Integer.MAX_VALUE));    // order is complete now

        assertEquals(100, eco.balance(alice.id()), EPS);
        assertEquals(60, eco.balance(bob.id()), EPS);
        assertEquals(16, items.count(bob.id(), Material.DIAMOND)); // Bob keeps the rest
        assertEquals(64, repo.collectable(buyer.id(), Material.DIAMOND));
        assertEquals(OrderStatus.COMPLETED, repo.orders.get(orderId).status());
        assertEquals(840, eco.balance(buyer.id()), EPS);           // paid 160 once, nothing more
    }

    @Test
    void deliveryTellsTheBuyerNotTheSupplier() {
        List<String> told = new ArrayList<>();
        service.setDeliveryListener((order, supplier, n) -> told.add(supplier.name() + ":" + n));
        items.set(alice.id(), Material.DIAMOND, 10);
        fill(alice, 10);
        assertEquals(List.of("Alice:10"), told);
    }

    @Test
    void buyerOfflineGetsSummaryThenCollects() {
        platform.online.remove(buyer.id());
        items.set(alice.id(), Material.DIAMOND, 10);
        items.set(bob.id(), Material.DIAMOND, 5);
        fill(alice, 10);
        fill(bob, 5);

        platform.online.add(buyer.id()); // buyer logs in
        List<Notice> notices = new ArrayList<>();
        service.takeNotices(buyer.id(), notices::addAll);
        assertEquals(2, notices.size());
        assertTrue(notices.stream().allMatch(n -> n.type() == NoticeType.DELIVERY));
        assertEquals(15, notices.stream().mapToInt(Notice::amount).sum());
        assertEquals(37.5, notices.stream().mapToDouble(Notice::money).sum(), EPS);

        AtomicReference<Result> r = new AtomicReference<>();
        service.collect(buyer, Material.DIAMOND, r::set);
        assertEquals(Result.SUCCESS, r.get());
        assertEquals(15, items.count(buyer.id(), Material.DIAMOND));
        assertEquals(0, repo.collectable(buyer.id(), Material.DIAMOND));
    }

    @Test
    void cancelAfterSomeoneDeliveredRefundsOnlyTheRest() {
        items.set(alice.id(), Material.DIAMOND, 10);
        fill(alice, 10);
        AtomicReference<Result> r = new AtomicReference<>();
        service.cancel(buyer, orderId, false, r::set);
        assertEquals(Result.SUCCESS, r.get());
        assertEquals(1000 - 160 + 54 * 2.5, eco.balance(buyer.id()), EPS);
        assertEquals(25, eco.balance(alice.id()), EPS);
        assertEquals(10, repo.collectable(buyer.id(), Material.DIAMOND)); // delivered items stay for the buyer
    }

    @Test
    void deliveringToACancelledOrderTakesNothing() {
        AtomicReference<Result> r = new AtomicReference<>();
        service.cancel(buyer, orderId, false, r::set);
        items.set(bob.id(), Material.DIAMOND, 30);

        AtomicReference<Result> fillResult = new AtomicReference<>();
        service.fill(bob, orderId, 30, (res, n) -> fillResult.set(res));
        assertEquals(Result.ORDER_NOT_FOUND, fillResult.get());
        assertEquals(30, items.count(bob.id(), Material.DIAMOND));
        assertEquals(0, eco.balance(bob.id()), EPS);
        assertNull(service.activeOrder(orderId));
    }

    @Test
    void moneyAddsUpAcrossThreePlayers() {
        items.set(alice.id(), Material.DIAMOND, 33);
        items.set(bob.id(), Material.DIAMOND, 7);
        fill(alice, 13);
        fill(bob, 7);
        fill(alice, 20);
        service.expireAllNow();
        double total = eco.balance(buyer.id()) + eco.balance(alice.id()) + eco.balance(bob.id());
        assertEquals(1000, total, 1e-6);
        assertEquals(repo.sum(TransactionType.ESCROW_HOLD),
                repo.sum(TransactionType.PAYOUT) + repo.sum(TransactionType.REFUND), 1e-6);
    }
}
