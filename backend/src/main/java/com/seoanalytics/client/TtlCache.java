package com.seoanalytics.client;

import java.time.Duration;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Minimal bounded TTL cache (no external dependencies). Values expire after their TTL and the map
 * never grows beyond the configured entry count.
 */
public class TtlCache<K, V> {

    private static final int DEFAULT_MAX_ENTRIES = 512;

    private record Entry<V>(V value, long expiresAtMillis) {
    }

    private final Map<K, Entry<V>> entries = new ConcurrentHashMap<>();
    private final int maxEntries;

    public TtlCache() {
        this(DEFAULT_MAX_ENTRIES);
    }

    public TtlCache(int maxEntries) {
        this.maxEntries = Math.max(1, maxEntries);
    }

    public Optional<V> get(K key) {
        Entry<V> entry = entries.get(key);
        if (entry == null) {
            return Optional.empty();
        }
        if (entry.expiresAtMillis() <= System.currentTimeMillis()) {
            entries.remove(key, entry);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    public void put(K key, V value, long ttlMillis) {
        if (ttlMillis <= 0) {
            return;
        }
        if (entries.size() >= maxEntries) {
            evict();
        }
        entries.put(key, new Entry<>(value, System.currentTimeMillis() + ttlMillis));
    }

    public void put(K key, V value, Duration ttl) {
        put(key, value, ttl == null ? 0 : ttl.toMillis());
    }

    public int size() {
        return entries.size();
    }

    public void clear() {
        entries.clear();
    }

    private void evict() {
        long now = System.currentTimeMillis();
        entries.values().removeIf(entry -> entry.expiresAtMillis() <= now);
        int overflow = entries.size() - maxEntries + 1;
        if (overflow <= 0) {
            return;
        }
        entries.entrySet().stream()
                .sorted(Comparator.comparingLong(entry -> entry.getValue().expiresAtMillis()))
                .limit(overflow)
                .map(Map.Entry::getKey)
                .toList()
                .forEach(entries::remove);
    }
}
