package com.robsoft.orders.core.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class MoneyTest {

    @Test
    void roundsHalfUpToCents() {
        assertEquals(0.33, Money.round(0.333), 0);
        assertEquals(0.34, Money.round(0.335), 0);
        assertEquals(10.0, Money.round(9.999), 0);
    }

    @Test
    void totalsHaveNoFloatingPointDrift() {
        // 0.1 * 3 is 0.30000000000000004 with plain doubles
        assertEquals(0.3, Money.total(3, 0.1), 0);
        assertEquals(382.0, Money.total(764, 0.5), 0);
        assertEquals(69.93, Money.total(999, 0.07), 0);
    }
}
