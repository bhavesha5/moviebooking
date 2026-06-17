package com.moviebooking.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;

@Service
@RequiredArgsConstructor
@Slf4j
public class SeatLockService {

    private final RedisTemplate<String, String> redisTemplate;

    @Value("${booking.soft-lock-ttl-seconds:600}")
    private int softLockTtlSeconds;

    @Value("${booking.hard-lock-ttl-seconds:900}")
    private int hardLockTtlSeconds;

    private static final String LOCK_KEY_PREFIX = "lock:show:%d:seat:%d";

    public boolean lockSeat(Long showId, Long seatId, Long userId) {
        String key = buildKey(showId, seatId);
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(key, userId.toString(), Duration.ofSeconds(softLockTtlSeconds));
        if (Boolean.TRUE.equals(acquired)) {
            log.info("Soft lock acquired: show={}, seat={}, user={}", showId, seatId, userId);
        }
        return Boolean.TRUE.equals(acquired);
    }

    public boolean isLockedByUser(Long showId, Long seatId, Long userId) {
        String key = buildKey(showId, seatId);
        String holder = redisTemplate.opsForValue().get(key);
        return userId.toString().equals(holder);
    }

    public boolean isLocked(Long showId, Long seatId) {
        String key = buildKey(showId, seatId);
        return Boolean.TRUE.equals(redisTemplate.hasKey(key));
    }

    public String getLockHolder(Long showId, Long seatId) {
        String key = buildKey(showId, seatId);
        return redisTemplate.opsForValue().get(key);
    }

    public void extendLock(Long showId, Long seatId, Long userId) {
        String key = buildKey(showId, seatId);
        String holder = redisTemplate.opsForValue().get(key);
        if (userId.toString().equals(holder)) {
            redisTemplate.expire(key, Duration.ofSeconds(hardLockTtlSeconds));
            log.info("Lock extended to {}s: show={}, seat={}, user={}", hardLockTtlSeconds, showId, seatId, userId);
        }
    }

    public void releaseLock(Long showId, Long seatId) {
        String key = buildKey(showId, seatId);
        redisTemplate.delete(key);
        log.info("Lock released: show={}, seat={}", showId, seatId);
    }

    public void releaseAllLocksForShow(Long showId, List<Long> seatIds) {
        List<String> keys = seatIds.stream()
                .map(seatId -> buildKey(showId, seatId))
                .toList();
        redisTemplate.delete(keys);
    }

    public void releaseUserLocksForShow(Long showId, Long userId, List<Long> currentSeatIds) {
        Set<String> keys = redisTemplate.keys("lock:show:" + showId + ":seat:*");
        if (keys == null) return;

        Set<Long> currentSet = new HashSet<>(currentSeatIds);
        for (String key : keys) {
            String holder = redisTemplate.opsForValue().get(key);
            if (userId.toString().equals(holder)) {
                Long seatId = extractSeatId(key);
                if (seatId != null && !currentSet.contains(seatId)) {
                    redisTemplate.delete(key);
                    log.info("Released previous lock: show={}, seat={}, user={}", showId, seatId, userId);
                }
            }
        }
    }

    public Map<Long, String> getLockedSeatsForShow(Long showId) {
        Set<String> keys = redisTemplate.keys("lock:show:" + showId + ":seat:*");
        Map<Long, String> lockedSeats = new HashMap<>();
        if (keys == null) return lockedSeats;

        for (String key : keys) {
            String holder = redisTemplate.opsForValue().get(key);
            Long seatId = extractSeatId(key);
            if (seatId != null && holder != null) {
                lockedSeats.put(seatId, holder);
            }
        }
        return lockedSeats;
    }

    public int getSoftLockTtlSeconds() {
        return softLockTtlSeconds;
    }

    private String buildKey(Long showId, Long seatId) {
        return String.format(LOCK_KEY_PREFIX, showId, seatId);
    }

    private Long extractSeatId(String key) {
        try {
            String[] parts = key.split(":");
            return Long.parseLong(parts[parts.length - 1]);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
