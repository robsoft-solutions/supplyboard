package com.robsoft.orders.core.fakes;

import com.robsoft.orders.core.service.ItemAccess;
import org.bukkit.Material;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Inventories as simple counts per material, with a fixed capacity per player. */
public final class FakeItems implements ItemAccess {

    private final Map<UUID, Map<Material, Integer>> inv = new HashMap<>();
    public int capacity = 36 * 64;

    public void set(UUID id, Material m, int amount) { inv.computeIfAbsent(id, k -> new HashMap<>()).put(m, amount); }

    public int count(UUID id, Material m) { return inv.getOrDefault(id, Map.of()).getOrDefault(m, 0); }

    private int total(UUID id) { return inv.getOrDefault(id, Map.of()).values().stream().mapToInt(Integer::intValue).sum(); }

    @Override public int countPlain(UUID id, Material m) { return count(id, m); }

    @Override public int removePlain(UUID id, Material m, int amount) {
        int take = Math.min(amount, count(id, m));
        set(id, m, count(id, m) - take);
        return take;
    }

    @Override public int freeSpace(UUID id, Material m) { return Math.max(0, capacity - total(id)); }

    @Override public int give(UUID id, Material m, int amount) {
        int fit = Math.min(amount, freeSpace(id, m));
        set(id, m, count(id, m) + fit);
        return amount - fit;
    }

    @Override public void giveOrDrop(UUID id, Material m, int amount) { set(id, m, count(id, m) + amount); }
}
