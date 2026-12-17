package com.robsoft.orders.lite;

import com.robsoft.orders.core.model.Order;
import org.bukkit.Material;

import java.util.concurrent.TimeUnit;

/** Small text helpers for menus and messages. */
public final class Format {

    private Format() {
    }

    public static String itemName(Material material) {
        String[] words = material.name().toLowerCase().split("_");
        StringBuilder sb = new StringBuilder();
        for (String w : words) {
            if (!sb.isEmpty()) sb.append(' ');
            sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
        }
        return sb.toString();
    }

    public static String timeLeft(long millis) {
        if (millis <= 0) return "0m";
        long days = TimeUnit.MILLISECONDS.toDays(millis);
        long hours = TimeUnit.MILLISECONDS.toHours(millis) % 24;
        long minutes = TimeUnit.MILLISECONDS.toMinutes(millis) % 60;
        if (days > 0) return days + "d " + hours + "h";
        if (hours > 0) return hours + "h " + minutes + "m";
        return minutes + "m";
    }

    public static String progressBar(Order order) {
        int filled = (int) Math.round(order.progress() * 10);
        return "■".repeat(filled) + "□".repeat(10 - filled) + " " + Math.round(order.progress() * 100) + "%";
    }
}
