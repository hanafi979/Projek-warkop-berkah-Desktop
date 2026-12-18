package com.warkop.api.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.LongSupplier;
import org.springframework.stereotype.Component;

/** In-memory, bounded token-bucket limits for authentication endpoints only. */
@Component
public final class AuthRateLimiter {
    static final int MAX_BUCKETS = 10_000;
    static final long CACHE_TTL_NANOS = 30L * 60 * 1_000_000_000;
    private static final long CLEANUP_INTERVAL_NANOS = 60L * 1_000_000_000;

    private static final Policy LOGIN_IP = new Policy(10, 30, 5L * 60 * 1_000_000_000);
    private static final Policy LOGIN_USER = new Policy(10, 10, 15L * 60 * 1_000_000_000);
    private static final Policy REFRESH_IP = new Policy(20, 60, 5L * 60 * 1_000_000_000);
    private static final Policy REFRESH_TOKEN = new Policy(10, 10, 5L * 60 * 1_000_000_000);

    private final Map<BucketKey, Bucket> buckets = new HashMap<>();
    private final LongSupplier nanoTime;
    private long nextCleanupAt;

    public AuthRateLimiter() {
        this(System::nanoTime);
    }

    AuthRateLimiter(LongSupplier nanoTime) {
        this.nanoTime = Objects.requireNonNull(nanoTime);
    }

    public void checkLogin(String remoteAddress, String username) {
        String ip = requireRemoteAddress(remoteAddress);
        String normalizedUsername = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        String usernameDigest = digest(normalizedUsername);
        acquire(new BucketKey("login-ip", ip, ""), LOGIN_IP,
                new BucketKey("login-user", ip, usernameDigest), LOGIN_USER);
    }

    public void checkRefresh(String remoteAddress, String refreshToken) {
        String ip = requireRemoteAddress(remoteAddress);
        String tokenDigest = digest(refreshToken == null ? "" : refreshToken);
        acquire(new BucketKey("refresh-ip", ip, ""), REFRESH_IP,
                new BucketKey("refresh-token", ip, tokenDigest), REFRESH_TOKEN);
    }

    private synchronized void acquire(BucketKey firstKey, Policy firstPolicy,
            BucketKey secondKey, Policy secondPolicy) {
        long now = nanoTime.getAsLong();
        cleanupIfDue(now);
        Bucket first = getOrCreate(firstKey, firstPolicy, now);
        Bucket second = getOrCreate(secondKey, secondPolicy, now);
        long firstWait = first.nanosUntilAvailable(firstPolicy, now);
        long secondWait = second.nanosUntilAvailable(secondPolicy, now);
        if (firstWait > 0 || secondWait > 0) {
            throw new RateLimitExceededException(retryAfterSeconds(Math.max(firstWait, secondWait)));
        }
        first.consume(now);
        second.consume(now);
    }

    private Bucket getOrCreate(BucketKey key, Policy policy, long now) {
        Bucket bucket = buckets.get(key);
        if (bucket != null) {
            bucket.refill(policy, now);
            bucket.lastTouched = now;
            return bucket;
        }
        if (buckets.size() >= MAX_BUCKETS) {
            removeExpired(now);
        }
        if (buckets.size() >= MAX_BUCKETS) {
            throw new RateLimitExceededException(60);
        }
        bucket = new Bucket(policy.capacity, now);
        buckets.put(key, bucket);
        return bucket;
    }

    private void cleanupIfDue(long now) {
        if (now >= nextCleanupAt) {
            removeExpired(now);
            nextCleanupAt = now + CLEANUP_INTERVAL_NANOS;
        }
    }

    private void removeExpired(long now) {
        Iterator<Bucket> iterator = buckets.values().iterator();
        while (iterator.hasNext()) {
            if (now - iterator.next().lastTouched >= CACHE_TTL_NANOS) iterator.remove();
        }
    }

    private static String requireRemoteAddress(String address) {
        if (address == null || address.isBlank()) return "unknown";
        return address;
    }

    private static String digest(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private static long retryAfterSeconds(long waitNanos) {
        return Math.max(1, (waitNanos + 999_999_999L) / 1_000_000_000L);
    }

    record Policy(int capacity, int refillTokens, long refillPeriodNanos) {
        Policy {
            if (capacity < 1 || refillTokens < 1 || refillPeriodNanos < 1) {
                throw new IllegalArgumentException("Invalid token bucket policy.");
            }
        }

        double tokensPerNano() {
            return (double) refillTokens / refillPeriodNanos;
        }
    }

    private record BucketKey(String scope, String ip, String digest) {}

    private static final class Bucket {
        private double tokens;
        private long lastRefill;
        private long lastTouched;

        private Bucket(int capacity, long now) {
            tokens = capacity;
            lastRefill = now;
            lastTouched = now;
        }

        private void refill(Policy policy, long now) {
            long elapsed = Math.max(0, now - lastRefill);
            tokens = Math.min(policy.capacity, tokens + elapsed * policy.tokensPerNano());
            lastRefill = now;
        }

        private long nanosUntilAvailable(Policy policy, long now) {
            refill(policy, now);
            if (tokens >= 1) return 0;
            return (long) Math.ceil((1 - tokens) / policy.tokensPerNano());
        }

        private void consume(long now) {
            tokens -= 1;
            lastTouched = now;
        }
    }
}
