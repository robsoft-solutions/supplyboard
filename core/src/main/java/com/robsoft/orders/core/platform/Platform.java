package com.robsoft.orders.core.platform;

import java.util.UUID;
import java.util.logging.Logger;

/**
 * The few server services the order logic needs. Keeps {@code OrderService} free of Bukkit calls,
 * so it can be unit-tested without a running server.
 */
public interface Platform {

    /** Runs a task on the main server thread (next tick). */
    void runSync(Runnable task);

    /** False once the plugin is being disabled; background callbacks are then dropped. */
    boolean isEnabled();

    boolean isOnline(UUID playerId);

    Logger logger();
}
