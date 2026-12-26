package dev.arxivsearch.api;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/**
 * Token bucket, one bucket per client. A request takes one token and tokens come back at a steady
 * rate, so short bursts pass but a constant flood does not. Kept in memory: a restart resets it.
 */
final class RateLimiter {

    private static final int CLEAN_EVERY = 1000;

    private record Bucket(double tokens, long updated) {
    }

    private final int capacity;
    private final double tokensPerNano;
    private final LongSupplier clock;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();
    private final AtomicInteger calls = new AtomicInteger();

    /** `perMinute` is both the size of a burst and the number of tokens that come back each minute. */
    RateLimiter(int perMinute, LongSupplier clock) {
        this.capacity = perMinute;
        this.tokensPerNano = perMinute / 60e9;
        this.clock = clock;
    }

    /** Takes a token if there is one. Returns 0, or else the seconds to wait for the next token. */
    long tryTake(String client) {
        long now = clock.getAsLong();
        if (calls.incrementAndGet() % CLEAN_EVERY == 0) {
            // a full bucket is the same as no bucket, so forgetting it changes nothing
            buckets.values().removeIf(bucket -> refilled(bucket, now) >= capacity);
        }
        long[] wait = {0};
        buckets.compute(client, (key, bucket) -> { // atomic, so two requests cannot take the same token
            double tokens = bucket == null ? capacity : refilled(bucket, now);
            if (tokens >= 1) {
                return new Bucket(tokens - 1, now);
            }
            wait[0] = (long) Math.ceil((1 - tokens) / tokensPerNano / 1e9);
            return new Bucket(tokens, now);
        });
        return wait[0];
    }

    /** There is no timer: the refill is worked out when it is needed. */
    private double refilled(Bucket bucket, long now) {
        return Math.min(capacity, bucket.tokens() + (now - bucket.updated()) * tokensPerNano);
    }

    int size() {
        return buckets.size();
    }
}
