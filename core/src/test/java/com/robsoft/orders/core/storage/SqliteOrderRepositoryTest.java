package com.robsoft.orders.core.storage;

import com.robsoft.orders.core.model.Notice;
import com.robsoft.orders.core.model.NoticeType;
import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.model.OrderStatus;
import com.robsoft.orders.core.model.TransactionType;
import org.bukkit.Material;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Runs against a real SQLite file, like on a server. */
class SqliteOrderRepositoryTest {

    @TempDir
    File dir;

    private SqliteOrderRepository repo;
    private final UUID buyer = UUID.randomUUID();

    @BeforeEach
    void open() throws Exception {
        repo = new SqliteOrderRepository(new File(dir, "data/orders.db"));
        repo.init();
    }

    @AfterEach
    void close() {
        repo.close();
    }

    private Order newOrder(Material m) {
        return new Order(0, buyer, "Buyer", m, 64, 0.5, 1000, 2000, 0, OrderStatus.ACTIVE);
    }

    @Test
    void ordersSurviveReopening() throws Exception {
        long id = repo.insertOrder(newOrder(Material.DIAMOND));
        Order o = repo.loadActiveOrders().get(0);
        o.addDelivered(10);
        repo.updateOrder(o);
        repo.close();

        repo = new SqliteOrderRepository(new File(dir, "data/orders.db"));
        repo.init();
        List<Order> active = repo.loadActiveOrders();
        assertEquals(1, active.size());
        assertEquals(id, active.get(0).id());
        assertEquals(10, active.get(0).amountDelivered());
        assertEquals(0.5, active.get(0).pricePerItem(), 0);
    }

    @Test
    void closedOrdersAreNotLoadedAsActive() throws Exception {
        repo.insertOrder(newOrder(Material.DIAMOND));
        Order o = repo.loadActiveOrders().get(0);
        o.setStatus(OrderStatus.CANCELLED);
        repo.updateOrder(o);
        assertTrue(repo.loadActiveOrders().isEmpty());
        assertEquals(1, repo.loadOrdersOf(buyer, 45).size());
    }

    @Test
    void collectionBoxMergesAndRemoves() throws Exception {
        repo.addCollectable(buyer, Material.DIAMOND, 30);
        repo.addCollectable(buyer, Material.DIAMOND, 20);
        assertEquals(50, repo.loadCollectables(buyer).get(0).amount());
        assertEquals(40, repo.removeCollectable(buyer, Material.DIAMOND, 40));
        assertEquals(10, repo.removeCollectable(buyer, Material.DIAMOND, 40));
        assertTrue(repo.loadCollectables(buyer).isEmpty());
    }

    @Test
    void noticesAreReturnedOnce() throws Exception {
        repo.addNotice(buyer, new Notice(NoticeType.DELIVERY, 1, Material.DIAMOND, 5, 2.5, 123));
        repo.addNotice(buyer, new Notice(NoticeType.EXPIRED, 1, Material.DIAMOND, 59, 29.5, 456));
        List<Notice> first = repo.takeNotices(buyer);
        assertEquals(2, first.size());
        assertEquals(NoticeType.EXPIRED, first.get(1).type());
        assertTrue(repo.takeNotices(buyer).isEmpty());
    }

    @Test
    void transactionsCanBeLogged() throws Exception {
        repo.logTransaction(1, buyer, TransactionType.ESCROW_HOLD, Material.DIAMOND, 64, 32);
        repo.logTransaction(0, buyer, TransactionType.COLLECT, null, 0, 0);
    }
}
