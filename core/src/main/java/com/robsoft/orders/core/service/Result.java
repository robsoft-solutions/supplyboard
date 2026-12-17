package com.robsoft.orders.core.service;

/** Outcome of an order action; each value maps to a message key in messages.yml. */
public enum Result {
    SUCCESS,
    ITEM_NOT_ALLOWED,
    AMOUNT_OUT_OF_RANGE,
    PRICE_OUT_OF_RANGE,
    TOO_MANY_ORDERS,
    NOT_ENOUGH_MONEY,
    ECONOMY_ERROR,
    STORAGE_ERROR,
    ORDER_NOT_FOUND,
    ORDER_NOT_ACTIVE,
    OWN_ORDER,
    NOT_OWNER,
    NO_MATCHING_ITEMS,
    NOTHING_TO_COLLECT,
    INVENTORY_FULL;

    public String messageKey() {
        return "result." + name().toLowerCase().replace('_', '-');
    }
}
