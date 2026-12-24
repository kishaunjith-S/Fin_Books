package com.finbooks.security.ratelimit;

/**
 * A token bucket: it holds up to `capacity` tokens and refills at `capacity` tokens per
 * `windowMillis`, a little at a time. Each attempt takes one token; with none left the
 * attempt is refused until enough time has passed.
 *
 * So "10 per minute" allows a burst of 10, then one more every 6 seconds; it never locks
 * someone out for a whole minute because of one burst, unlike counting per clock minute.
 *
 * Whole numbers only: one token is `windowMillis` units and each millisecond adds `capacity`
 * units, so refilling is exact. With doubles, 6 seconds gave 0.9999... of a token, not 1.
 *
 * synchronized: two requests from the same address can arrive on two threads at once.
 */
final class TokenBucket {

    private final long capacity;
    private final long unitsPerToken;
    private final long maxUnits;
    private long units;
    private long lastRefill;

    TokenBucket(int capacity, long windowMillis, long now) {
        this.capacity = capacity;
        this.unitsPerToken = windowMillis;
        this.maxUnits = capacity * windowMillis;
        this.units = maxUnits;
        this.lastRefill = now;
    }

    /** Takes a token if there is one; otherwise returns how many milliseconds until there is. */
    synchronized long tryTake(long now) {
        refill(now);
        if (units >= unitsPerToken) {
            units -= unitsPerToken;
            return 0;
        }
        long missing = unitsPerToken - units;
        return (missing + capacity - 1) / capacity;   // round up
    }

    /** Full again: nothing to remember about this address, so the entry can be dropped. */
    synchronized boolean isFull(long now) {
        refill(now);
        return units >= maxUnits;
    }

    private void refill(long now) {
        if (now > lastRefill) {
            long elapsed = now - lastRefill;
            // Cap elapsed first, so a long idle time cannot overflow the multiplication.
            units = Math.min(maxUnits, units + Math.min(elapsed, unitsPerToken) * capacity);
            lastRefill = now;
        }
    }
}
