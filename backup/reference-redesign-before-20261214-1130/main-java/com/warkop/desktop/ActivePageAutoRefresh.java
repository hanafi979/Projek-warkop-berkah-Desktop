package com.warkop.desktop;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** Runs one asynchronous refresh timer for the currently visible page. */
final class ActivePageAutoRefresh {
    private static final int MAX_BACKOFF_MULTIPLIER = 4;

    private Timer timer;
    private String activePage;
    private BooleanSupplier allowed = () -> false;
    private Supplier<? extends CompletionStage<?>> refresh = () -> CompletableFuture.completedFuture(null);
    private int intervalMillis;
    private int currentDelayMillis;
    private boolean inFlight;
    private long generation;

    void activate(String page, int intervalMillis, BooleanSupplier allowed,
            Supplier<? extends CompletionStage<?>> refresh) {
        requireEdt();
        stop();
        this.activePage = Objects.requireNonNull(page);
        this.intervalMillis = Math.max(1, intervalMillis);
        this.currentDelayMillis = this.intervalMillis;
        this.allowed = Objects.requireNonNull(allowed);
        this.refresh = Objects.requireNonNull(refresh);
        long activeGeneration = generation;
        timer = new Timer(this.intervalMillis, event -> tick(activeGeneration));
        timer.setRepeats(true);
        timer.start();
    }

    void stop() {
        requireEdt();
        generation++;
        if (timer != null) {
            timer.stop();
            timer = null;
        }
        activePage = null;
        inFlight = false;
        allowed = () -> false;
        refresh = () -> CompletableFuture.completedFuture(null);
    }

    String activePage() {
        return activePage;
    }

    boolean isRunning() {
        return timer != null && timer.isRunning();
    }

    private void tick(long activeGeneration) {
        if (timer == null || activeGeneration != generation || inFlight || !allowed.getAsBoolean()) return;
        inFlight = true;
        CompletionStage<?> result;
        try {
            result = Objects.requireNonNull(refresh.get(), "Refresh stage must not be null");
        } catch (Throwable error) {
            result = CompletableFuture.failedFuture(error);
        }
        result.whenComplete((ignored, error) -> SwingUtilities.invokeLater(() -> {
            if (activeGeneration != generation || timer == null) return;
            inFlight = false;
            if (error == null) {
                currentDelayMillis = intervalMillis;
            } else {
                currentDelayMillis = Math.min(intervalMillis * MAX_BACKOFF_MULTIPLIER,
                        Math.max(intervalMillis, currentDelayMillis * 2));
            }
            timer.setDelay(currentDelayMillis);
        }));
    }

    private static void requireEdt() {
        if (!SwingUtilities.isEventDispatchThread()) {
            throw new IllegalStateException("Auto refresh must be controlled on the Swing EDT.");
        }
    }
}
