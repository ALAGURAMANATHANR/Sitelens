package com.seoanalytics.client;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class TtlCacheTest {

    @Test
    void storesAndReturnsValuesBeforeExpiry() {
        TtlCache<String, String> cache = new TtlCache<>();
        cache.put("a", "value", 60_000);
        assertThat(cache.get("a")).contains("value");
        assertThat(cache.get("missing")).isEmpty();
    }

    @Test
    void expiredEntriesAreNotReturned() throws InterruptedException {
        TtlCache<String, String> cache = new TtlCache<>();
        cache.put("a", "value", 20);
        Thread.sleep(40);
        assertThat(cache.get("a")).isEmpty();
    }

    @Test
    void zeroOrNegativeTtlDoesNotStore() {
        TtlCache<String, String> cache = new TtlCache<>();
        cache.put("a", "value", 0);
        assertThat(cache.get("a")).isEmpty();
        assertThat(cache.size()).isZero();
    }

    @Test
    void clearRemovesEverything() {
        TtlCache<String, String> cache = new TtlCache<>();
        cache.put("a", "1", 1000);
        cache.put("b", "2", 1000);
        cache.clear();
        assertThat(cache.size()).isZero();
    }

    @Test
    void evictsExpiredEntriesWhenBoundedLimitIsReached() throws InterruptedException {
        TtlCache<String, Integer> cache = new TtlCache<>(2);
        cache.put("a", 1, 20);
        Thread.sleep(40);
        cache.put("b", 2, 10_000);
        cache.put("c", 3, 10_000);
        assertThat(cache.get("b")).contains(2);
        assertThat(cache.get("c")).contains(3);
        assertThat(cache.get("a")).isEqualTo(Optional.empty());
    }
}
