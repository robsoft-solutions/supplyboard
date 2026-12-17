package com.robsoft.orders.core.model;

/** Things a buyer is told about on their next login if they happened while they were offline. */
public enum NoticeType {
    DELIVERY,   // someone delivered items to their order
    EXPIRED     // their order expired and the rest of the money was refunded
}
