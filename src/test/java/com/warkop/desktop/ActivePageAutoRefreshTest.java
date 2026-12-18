package com.warkop.desktop;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class ActivePageAutoRefreshTest {
    @Test
    void allPagesUseTenSecondAutoRefreshInterval() {
        assertEquals(10_000, MainFrame.AUTO_REFRESH_INTERVAL_MILLIS);
    }

    @Test
    void onlyTheActivePageRefreshesAndStopDisablesTimer() throws Exception {
        ActivePageAutoRefresh controller = new ActivePageAutoRefresh();
        AtomicInteger firstPageCalls = new AtomicInteger();
        AtomicInteger secondPageCalls = new AtomicInteger();
        CountDownLatch firstPageTick = new CountDownLatch(1);
        CountDownLatch secondPageTick = new CountDownLatch(1);
        SwingUtilities.invokeAndWait(() -> controller.activate("dashboard", 30,
                () -> true, () -> {
                    firstPageCalls.incrementAndGet();
                    firstPageTick.countDown();
                    return CompletableFuture.completedFuture(null);
                }));

        assertTrue(firstPageTick.await(2, TimeUnit.SECONDS));
        SwingUtilities.invokeAndWait(() -> controller.activate("produk", 30,
                () -> true, () -> {
                    secondPageCalls.incrementAndGet();
                    secondPageTick.countDown();
                    return CompletableFuture.completedFuture(null);
                }));
        assertTrue(secondPageTick.await(2, TimeUnit.SECONDS));
        int firstCountAfterSwitch = firstPageCalls.get();
        Thread.sleep(80);
        assertEquals(firstCountAfterSwitch, firstPageCalls.get());
        assertTrue(secondPageCalls.get() >= 2);

        SwingUtilities.invokeAndWait(controller::stop);
        int secondCountAfterStop = secondPageCalls.get();
        Thread.sleep(80);
        assertEquals(secondCountAfterStop, secondPageCalls.get());
        assertFalse(controller.isRunning());
    }

    @Test
    void doesNotStartOverlappingRefreshesAndRespectsPageGuard() throws Exception {
        ActivePageAutoRefresh controller = new ActivePageAutoRefresh();
        AtomicBoolean allowed = new AtomicBoolean(false);
        AtomicInteger calls = new AtomicInteger();
        CountDownLatch firstCall = new CountDownLatch(1);
        CompletableFuture<Void> pending = new CompletableFuture<>();
        SwingUtilities.invokeAndWait(() -> controller.activate("pesanan", 20,
                allowed::get, () -> {
                    calls.incrementAndGet();
                    firstCall.countDown();
                    return pending;
                }));
        Thread.sleep(70);
        assertEquals(0, calls.get(), "Page guard prevents a refresh when the page is busy");

        allowed.set(true);
        assertTrue(firstCall.await(2, TimeUnit.SECONDS));
        Thread.sleep(80);
        assertEquals(1, calls.get(), "An unresolved refresh prevents timer overlap");

        pending.complete(null);
        Thread.sleep(70);
        assertTrue(calls.get() >= 2, "A new refresh can start after the previous one completes");
        SwingUtilities.invokeAndWait(controller::stop);
    }
}
