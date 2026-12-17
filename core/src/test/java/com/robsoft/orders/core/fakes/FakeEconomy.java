package com.robsoft.orders.core.fakes;

import com.robsoft.orders.core.economy.EconomyBridge;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Balances in memory (exact decimals). Deposits can be made to fail. */
public final class FakeEconomy implements EconomyBridge {

    private final Map<UUID, BigDecimal> balances = new HashMap<>();
    public boolean failDeposits;

    public void set(UUID id, double amount) { balances.put(id, BigDecimal.valueOf(amount)); }

    public double balance(UUID id) { return balances.getOrDefault(id, BigDecimal.ZERO).doubleValue(); }

    @Override public String providerName() { return "Fake"; }

    @Override public boolean has(UUID id, double amount) {
        return balances.getOrDefault(id, BigDecimal.ZERO).compareTo(BigDecimal.valueOf(amount)) >= 0;
    }

    @Override public boolean withdraw(UUID id, double amount) {
        if (!has(id, amount)) return false;
        balances.merge(id, BigDecimal.valueOf(amount).negate(), BigDecimal::add);
        return true;
    }

    @Override public boolean deposit(UUID id, double amount) {
        if (failDeposits) return false;
        balances.merge(id, BigDecimal.valueOf(amount), BigDecimal::add);
        return true;
    }

    @Override public String format(double amount) { return String.format("$%.2f", amount); }
}
