package dev.arxivsearch.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    private static final long SECOND = 1_000_000_000L;

    private final AtomicLong now = new AtomicLong();
    private final RateLimiter limiter = new RateLimiter(2, now::get); // one token every 30 seconds

    @Test
    void allowsABurstThenSaysHowLongToWait() {
        assertThat(limiter.tryTake("a")).isZero();
        assertThat(limiter.tryTake("a")).isZero();
        assertThat(limiter.tryTake("a")).isEqualTo(30);
    }

    @Test
    void refillsOverTimeButNotBeyondTheCapacity() {
        limiter.tryTake("a");
        limiter.tryTake("a");
        now.addAndGet(30 * SECOND);
        assertThat(limiter.tryTake("a")).isZero();
        assertThat(limiter.tryTake("a")).isPositive();

        now.addAndGet(3600 * SECOND);
        assertThat(limiter.tryTake("a")).isZero();
        assertThat(limiter.tryTake("a")).isZero();
        assertThat(limiter.tryTake("a")).isPositive();
    }

    @Test
    void givesEveryClientItsOwnBucket() {
        limiter.tryTake("a");
        limiter.tryTake("a");

        assertThat(limiter.tryTake("b")).isZero();
    }

    @Test
    void forgetsBucketsThatAreFullAgain() {
        for (int i = 0; i < 999; i++) {
            limiter.tryTake("client " + i);
        }
        now.addAndGet(60 * SECOND);

        limiter.tryTake("new");

        assertThat(limiter.size()).isEqualTo(1);
    }
}
