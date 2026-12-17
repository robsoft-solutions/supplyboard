package com.robsoft.orders.core.fakes;

import com.robsoft.orders.core.platform.Platform;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;

/** Runs "main thread" tasks immediately. Players listed in {@link #online} count as online. */
public final class FakePlatform implements Platform {

    public final Set<UUID> online = new HashSet<>();
    private final Logger logger = Logger.getLogger("test");

    @Override public void runSync(Runnable task) { task.run(); }
    @Override public boolean isEnabled() { return true; }
    @Override public boolean isOnline(UUID playerId) { return online.contains(playerId); }
    @Override public Logger logger() { return logger; }
}
