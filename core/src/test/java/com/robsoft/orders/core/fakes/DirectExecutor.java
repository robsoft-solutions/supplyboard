package com.robsoft.orders.core.fakes;

import java.util.List;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.TimeUnit;

/** Runs "background" database work immediately on the calling thread, so tests are deterministic. */
public final class DirectExecutor extends AbstractExecutorService {

    private boolean shutdown;

    @Override public void execute(Runnable command) { command.run(); }
    @Override public void shutdown() { shutdown = true; }
    @Override public List<Runnable> shutdownNow() { shutdown = true; return List.of(); }
    @Override public boolean isShutdown() { return shutdown; }
    @Override public boolean isTerminated() { return shutdown; }
    @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return true; }
}
