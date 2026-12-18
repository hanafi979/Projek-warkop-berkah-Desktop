package com.warkop.api.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.warkop.api.controller.AuthController;
import com.warkop.api.dto.LoginRequest;
import com.warkop.api.exception.GlobalExceptionHandler;
import com.warkop.api.service.AuthService;
import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class AuthRateLimiterTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void permitsRequestsBelowAndExactlyAtUsernameLimit() {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        for (int i = 0; i < 10; i++) limiter.checkLogin("127.0.0.1", "cashier");
        assertEquals(2, bucketCount(limiter));
    }

    @Test
    void rejectsRequestAboveLimitAndProvidesRetryAfter() {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        for (int i = 0; i < 10; i++) limiter.checkLogin("127.0.0.1", "cashier");
        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> limiter.checkLogin("127.0.0.1", "cashier"));
        assertEquals(90, ex.getRetryAfterSeconds());
    }

    @Test
    void recoversAfterWindowRefills() {
        AtomicLong now = new AtomicLong();
        AuthRateLimiter limiter = new AuthRateLimiter(now::get);
        for (int i = 0; i < 10; i++) limiter.checkLogin("127.0.0.1", "cashier");
        now.set(15L * 60 * SECOND);
        limiter.checkLogin("127.0.0.1", "cashier");
    }

    @Test
    void separatesLoginBucketsByIp() {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        for (int i = 0; i < 10; i++) limiter.checkLogin("10.0.0.1", "cashier");
        assertThrows(RateLimitExceededException.class, () -> limiter.checkLogin("10.0.0.1", "cashier"));
        limiter.checkLogin("10.0.0.2", "cashier");
    }

    @Test
    void normalizesUsernameBeforeDigestingItsKey() {
        AtomicLong now = new AtomicLong();
        AuthRateLimiter limiter = new AuthRateLimiter(now::get);
        for (int i = 0; i < 10; i++) limiter.checkLogin("10.0.0.1", "Cashier");
        now.addAndGet(10 * SECOND); // one IP token refills; username bucket remains empty
        assertThrows(RateLimitExceededException.class, () -> limiter.checkLogin("10.0.0.1", " cashier "));
        limiter.checkLogin("10.0.0.1", "another-user");
        assertNoRawSensitiveKey(limiter, "Cashier", "another-user");
    }

    @Test
    void separatesRefreshBucketsByTokenDigest() {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        for (int i = 0; i < 10; i++) limiter.checkRefresh("127.0.0.1", "opaque-token-A");
        assertThrows(RateLimitExceededException.class,
                () -> limiter.checkRefresh("127.0.0.1", "opaque-token-A"));
        limiter.checkRefresh("127.0.0.1", "opaque-token-B");
        assertNoRawSensitiveKey(limiter, "opaque-token-A", "opaque-token-B");
    }

    @Test
    void loginIpBucketAllowsTenBurstRequestsThenRefillsAtConfiguredRate() {
        AtomicLong now = new AtomicLong();
        AuthRateLimiter limiter = new AuthRateLimiter(now::get);
        for (int i = 0; i < 10; i++) limiter.checkLogin("127.0.0.1", "user-" + i);
        assertThrows(RateLimitExceededException.class, () -> limiter.checkLogin("127.0.0.1", "new-user"));
        now.addAndGet(10 * SECOND);
        limiter.checkLogin("127.0.0.1", "new-user");
    }

    @Test
    void refreshIpBucketAllowsTwentyBurstRequestsThenRejectsTheNext() {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        for (int i = 0; i < 20; i++) limiter.checkRefresh("127.0.0.1", "token-" + i);
        assertThrows(RateLimitExceededException.class,
                () -> limiter.checkRefresh("127.0.0.1", "twenty-first-token"));
    }

    @Test
    void concurrentRequestsCannotExceedBucketCapacity() throws Exception {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        AtomicInteger allowed = new AtomicInteger();
        int requests = 100;
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(12)) {
            for (int i = 0; i < requests; i++) {
                executor.submit(() -> {
                    try {
                        start.await();
                        limiter.checkLogin("127.0.0.1", "same-user");
                        allowed.incrementAndGet();
                    } catch (RateLimitExceededException ignored) {
                        // expected once the bucket is empty
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            start.countDown();
        }
        assertEquals(10, allowed.get());
    }

    @Test
    void removesEntriesAfterCacheTtl() {
        AtomicLong now = new AtomicLong();
        AuthRateLimiter limiter = new AuthRateLimiter(now::get);
        limiter.checkLogin("127.0.0.1", "first");
        assertEquals(2, bucketCount(limiter));
        now.set(AuthRateLimiter.CACHE_TTL_NANOS + 1);
        limiter.checkLogin("127.0.0.2", "second");
        assertEquals(2, bucketCount(limiter));
    }

    @Test
    void cacheHasHardCapacityAndRejectsNewKeysWhenFull() {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        for (int i = 0; i < AuthRateLimiter.MAX_BUCKETS / 2; i++) {
            limiter.checkLogin("10.0." + (i / 256) + "." + (i % 256), "user-" + i);
        }
        assertEquals(AuthRateLimiter.MAX_BUCKETS, bucketCount(limiter));
        RateLimitExceededException ex = assertThrows(RateLimitExceededException.class,
                () -> limiter.checkLogin("10.0.0.2", "new-user"));
        assertEquals(60, ex.getRetryAfterSeconds());
        assertEquals(AuthRateLimiter.MAX_BUCKETS, bucketCount(limiter));
    }

    @Test
    void controllerReturns429BeforeCallingAuthServiceAndIgnoresForwardedFor() throws Exception {
        AuthService authService = mock(AuthService.class);
        when(authService.login(any(LoginRequest.class))).thenReturn(null);
        AuthController controller = new AuthController(authService, new AuthRateLimiter());
        MockMvc mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();

        for (int i = 0; i < 10; i++) {
            mvc.perform(loginRequest("127.0.0.1", "198.51.100." + i))
                    .andExpect(status().isOk());
        }
        mvc.perform(loginRequest("127.0.0.1", "203.0.113.1"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.error").value("Too Many Requests"));
        mvc.perform(loginRequest("127.0.0.2", "203.0.113.1"))
                .andExpect(status().isOk());
        verify(authService, times(11)).login(any(LoginRequest.class));
    }

    @Test
    void normalizedLoginIdentityUsesDigestRatherThanRawUsername() {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        limiter.checkLogin("ip", "HiddenUser");
        assertNoRawSensitiveKey(limiter, "HiddenUser");
    }

    @Test
    void refreshIdentityUsesDigestRatherThanRawToken() {
        AuthRateLimiter limiter = new AuthRateLimiter(() -> 0L);
        limiter.checkRefresh("ip", "refresh-secret-value");
        assertNoRawSensitiveKey(limiter, "refresh-secret-value");
    }

    private static MockHttpServletRequestBuilder loginRequest(String remoteAddr, String forwardedFor) {
        return post("/api/auth/login")
                .contentType("application/json")
                .content("{\"username\":\"user\",\"password\":\"not-logged\"}")
                .header("X-Forwarded-For", forwardedFor)
                .with(request -> {
                    request.setRemoteAddr(remoteAddr);
                    return request;
                });
    }

    @SuppressWarnings("unchecked")
    private static int bucketCount(AuthRateLimiter limiter) {
        try {
            Field field = AuthRateLimiter.class.getDeclaredField("buckets");
            field.setAccessible(true);
            return ((Map<Object, Object>) field.get(limiter)).size();
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @SuppressWarnings("unchecked")
    private static void assertNoRawSensitiveKey(AuthRateLimiter limiter, String... values) {
        try {
            Field field = AuthRateLimiter.class.getDeclaredField("buckets");
            field.setAccessible(true);
            String keys = ((Map<Object, Object>) field.get(limiter)).keySet().toString();
            for (String value : values) assertFalse(keys.contains(value));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }
}
