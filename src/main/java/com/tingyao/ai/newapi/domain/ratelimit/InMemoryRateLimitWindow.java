package com.tingyao.ai.newapi.domain.ratelimit;

import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class InMemoryRateLimitWindow {

    private final Map<String, Deque<Long>> requestTimes = new ConcurrentHashMap<>();
    private final Clock clock;

    public InMemoryRateLimitWindow(Clock clock) {
        this.clock = clock;
    }

    public boolean allow(String key, int maxCount, long windowSeconds) {
        if (maxCount == 0) {
            return true;
        }
        long now = clock.instant().getEpochSecond();
        Deque<Long> times = requestTimes.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (times) {
            removeExpired(times, now, windowSeconds);
            if (times.size() >= maxCount) {
                return false;
            }
            times.addLast(now);
            return true;
        }
    }

    private void removeExpired(Deque<Long> times, long now, long windowSeconds) {
        while (!times.isEmpty() && now - times.peekFirst() >= windowSeconds) {
            times.removeFirst();
        }
    }
}
