package com.robsoft.orders.core.model;

/** Every money or item movement is logged with one of these types. */
public enum TransactionType {
    ESCROW_HOLD,      // buyer's money taken when an order is created
    DELIVERY,         // supplier delivered items to an order
    PAYOUT,           // supplier paid from escrow
    REFUND,           // remaining escrow returned (cancel / expiry)
    COLLECT           // buyer collected delivered items
}
