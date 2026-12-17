package com.robsoft.orders.core.economy;

import java.util.UUID;

/** The server's economy, as the order logic sees it. Production uses {@link VaultEconomyBridge}. */
public interface EconomyBridge {

    String providerName();

    boolean has(UUID playerId, double amount);

    /** Returns true if the money was taken (or the amount is zero). */
    boolean withdraw(UUID playerId, double amount);

    /** Returns true if the money was paid (or the amount is zero). */
    boolean deposit(UUID playerId, double amount);

    String format(double amount);
}
