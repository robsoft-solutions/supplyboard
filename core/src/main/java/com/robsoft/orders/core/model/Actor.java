package com.robsoft.orders.core.model;

import java.util.UUID;

/** A player taking part in an order action (buyer, supplier or admin). */
public record Actor(UUID id, String name) {
}
