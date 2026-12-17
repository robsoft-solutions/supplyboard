package com.robsoft.orders.core.storage;

import com.robsoft.orders.core.model.Collectable;
import com.robsoft.orders.core.model.Notice;
import com.robsoft.orders.core.model.NoticeType;
import com.robsoft.orders.core.model.Order;
import com.robsoft.orders.core.model.OrderStatus;
import com.robsoft.orders.core.model.TransactionType;
import org.bukkit.Material;

import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** SQLite storage. Paper ships the SQLite JDBC driver, so no extra library is bundled. */
public final class SqliteOrderRepository implements OrderRepository {

    private final File file;
    private Connection connection;

    public SqliteOrderRepository(File file) {
        this.file = file;
    }

    @Override
    public void init() throws Exception {
        Class.forName("org.sqlite.JDBC");
        File parent = file.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Could not create data folder " + parent);
        }
        connection = DriverManager.getConnection("jdbc:sqlite:" + file.getAbsolutePath());
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA journal_mode=WAL");
            st.execute("PRAGMA foreign_keys=ON");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS orders (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        buyer_id TEXT NOT NULL,
                        buyer_name TEXT NOT NULL,
                        material TEXT NOT NULL,
                        amount_total INTEGER NOT NULL,
                        amount_delivered INTEGER NOT NULL DEFAULT 0,
                        price_per_item REAL NOT NULL,
                        status TEXT NOT NULL,
                        created_at INTEGER NOT NULL,
                        expires_at INTEGER NOT NULL
                    )""");
            st.execute("CREATE INDEX IF NOT EXISTS idx_orders_status ON orders(status)");
            st.execute("CREATE INDEX IF NOT EXISTS idx_orders_buyer ON orders(buyer_id)");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS collectables (
                        owner_id TEXT NOT NULL,
                        material TEXT NOT NULL,
                        amount INTEGER NOT NULL,
                        PRIMARY KEY (owner_id, material)
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS transactions (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        order_id INTEGER NOT NULL,
                        player_id TEXT NOT NULL,
                        type TEXT NOT NULL,
                        material TEXT,
                        amount INTEGER NOT NULL,
                        money REAL NOT NULL,
                        created_at INTEGER NOT NULL
                    )""");
            st.execute("""
                    CREATE TABLE IF NOT EXISTS notices (
                        id INTEGER PRIMARY KEY AUTOINCREMENT,
                        owner_id TEXT NOT NULL,
                        type TEXT NOT NULL,
                        order_id INTEGER NOT NULL,
                        material TEXT NOT NULL,
                        amount INTEGER NOT NULL,
                        money REAL NOT NULL,
                        created_at INTEGER NOT NULL
                    )""");
            st.execute("CREATE INDEX IF NOT EXISTS idx_notices_owner ON notices(owner_id)");
        }
    }

    @Override
    public List<Order> loadActiveOrders() throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM orders WHERE status = ?")) {
            ps.setString(1, OrderStatus.ACTIVE.name());
            return readOrders(ps);
        }
    }

    @Override
    public List<Order> loadOrdersOf(UUID buyerId, int limit) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT * FROM orders WHERE buyer_id = ? ORDER BY created_at DESC LIMIT ?")) {
            ps.setString(1, buyerId.toString());
            ps.setInt(2, limit);
            return readOrders(ps);
        }
    }

    @Override
    public long insertOrder(Order o) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO orders (buyer_id, buyer_name, material, amount_total, amount_delivered,
                                    price_per_item, status, created_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)""", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, o.buyerId().toString());
            ps.setString(2, o.buyerName());
            ps.setString(3, o.material().name());
            ps.setInt(4, o.amountTotal());
            ps.setInt(5, o.amountDelivered());
            ps.setDouble(6, o.pricePerItem());
            ps.setString(7, o.status().name());
            ps.setLong(8, o.createdAt());
            ps.setLong(9, o.expiresAt());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
            }
            throw new SQLException("No id returned for new order");
        }
    }

    @Override
    public void updateOrder(Order o) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE orders SET amount_delivered = ?, status = ? WHERE id = ?")) {
            ps.setInt(1, o.amountDelivered());
            ps.setString(2, o.status().name());
            ps.setLong(3, o.id());
            ps.executeUpdate();
        }
    }

    @Override
    public void addCollectable(UUID ownerId, Material material, int amount) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO collectables (owner_id, material, amount) VALUES (?, ?, ?)
                ON CONFLICT(owner_id, material) DO UPDATE SET amount = amount + excluded.amount""")) {
            ps.setString(1, ownerId.toString());
            ps.setString(2, material.name());
            ps.setInt(3, amount);
            ps.executeUpdate();
        }
    }

    @Override
    public List<Collectable> loadCollectables(UUID ownerId) throws SQLException {
        List<Collectable> result = new ArrayList<>();
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT material, amount FROM collectables WHERE owner_id = ? AND amount > 0")) {
            ps.setString(1, ownerId.toString());
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Material m = Material.matchMaterial(rs.getString("material"));
                    if (m != null) {
                        result.add(new Collectable(ownerId, m, rs.getInt("amount")));
                    }
                }
            }
        }
        return result;
    }

    @Override
    public int removeCollectable(UUID ownerId, Material material, int amount) throws SQLException {
        connection.setAutoCommit(false);
        try {
            int available = 0;
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT amount FROM collectables WHERE owner_id = ? AND material = ?")) {
                ps.setString(1, ownerId.toString());
                ps.setString(2, material.name());
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        available = rs.getInt(1);
                    }
                }
            }
            int removed = Math.min(available, amount);
            if (removed > 0) {
                try (PreparedStatement ps = connection.prepareStatement(
                        "UPDATE collectables SET amount = amount - ? WHERE owner_id = ? AND material = ?")) {
                    ps.setInt(1, removed);
                    ps.setString(2, ownerId.toString());
                    ps.setString(3, material.name());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = connection.prepareStatement(
                        "DELETE FROM collectables WHERE amount <= 0")) {
                    ps.executeUpdate();
                }
            }
            connection.commit();
            return removed;
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    @Override
    public void logTransaction(long orderId, UUID playerId, TransactionType type, Material material,
                               int amount, double money) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO transactions (order_id, player_id, type, material, amount, money, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)""")) {
            ps.setLong(1, orderId);
            ps.setString(2, playerId.toString());
            ps.setString(3, type.name());
            ps.setString(4, material == null ? null : material.name());
            ps.setInt(5, amount);
            ps.setDouble(6, money);
            ps.setLong(7, System.currentTimeMillis());
            ps.executeUpdate();
        }
    }

    @Override
    public void addNotice(UUID ownerId, Notice notice) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("""
                INSERT INTO notices (owner_id, type, order_id, material, amount, money, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)""")) {
            ps.setString(1, ownerId.toString());
            ps.setString(2, notice.type().name());
            ps.setLong(3, notice.orderId());
            ps.setString(4, notice.material().name());
            ps.setInt(5, notice.amount());
            ps.setDouble(6, notice.money());
            ps.setLong(7, notice.createdAt());
            ps.executeUpdate();
        }
    }

    @Override
    public List<Notice> takeNotices(UUID ownerId) throws SQLException {
        List<Notice> result = new ArrayList<>();
        connection.setAutoCommit(false);
        try {
            try (PreparedStatement ps = connection.prepareStatement(
                    "SELECT * FROM notices WHERE owner_id = ? ORDER BY id")) {
                ps.setString(1, ownerId.toString());
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        Material m = Material.matchMaterial(rs.getString("material"));
                        if (m == null) {
                            continue;
                        }
                        result.add(new Notice(NoticeType.valueOf(rs.getString("type")), rs.getLong("order_id"), m,
                                rs.getInt("amount"), rs.getDouble("money"), rs.getLong("created_at")));
                    }
                }
            }
            try (PreparedStatement ps = connection.prepareStatement("DELETE FROM notices WHERE owner_id = ?")) {
                ps.setString(1, ownerId.toString());
                ps.executeUpdate();
            }
            connection.commit();
            return result;
        } catch (SQLException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(true);
        }
    }

    @Override
    public void close() {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                // closing on shutdown; nothing else to do
            }
        }
    }

    private List<Order> readOrders(PreparedStatement ps) throws SQLException {
        List<Order> result = new ArrayList<>();
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Material material = Material.matchMaterial(rs.getString("material"));
                if (material == null) {
                    continue; // material removed in a newer Minecraft version; skip safely
                }
                result.add(new Order(
                        rs.getLong("id"),
                        UUID.fromString(rs.getString("buyer_id")),
                        rs.getString("buyer_name"),
                        material,
                        rs.getInt("amount_total"),
                        rs.getDouble("price_per_item"),
                        rs.getLong("created_at"),
                        rs.getLong("expires_at"),
                        rs.getInt("amount_delivered"),
                        OrderStatus.valueOf(rs.getString("status"))));
            }
        }
        return result;
    }
}
