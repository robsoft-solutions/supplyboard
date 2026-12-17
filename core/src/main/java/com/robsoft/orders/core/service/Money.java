package com.robsoft.orders.core.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * All money amounts are rounded to 2 decimals in one place. Prices are rounded when an order is
 * created, so amount x price is always a whole number of cents and hold, payouts and refunds add up exactly.
 */
public final class Money {

    private Money() {
    }

    public static double round(double amount) {
        if (!Double.isFinite(amount)) {
            return amount;
        }
        return BigDecimal.valueOf(amount).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    /** amount x pricePerItem, rounded to cents. */
    public static double total(int amount, double pricePerItem) {
        return BigDecimal.valueOf(pricePerItem).multiply(BigDecimal.valueOf(amount))
                .setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
