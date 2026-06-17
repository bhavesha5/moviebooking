package com.moviebooking.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SeatLockServiceTest {

    @Mock
    private RedisTemplate<String, String> redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private SeatLockService seatLockService;

    private static final Long SHOW_ID = 1L;
    private static final Long SEAT_ID = 10L;
    private static final Long USER_ID = 100L;
    private static final Long OTHER_USER_ID = 200L;
    private static final int SOFT_LOCK_TTL = 600;
    private static final int HARD_LOCK_TTL = 900;
    private static final String EXPECTED_KEY = "lock:show:1:seat:10";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(seatLockService, "softLockTtlSeconds", SOFT_LOCK_TTL);
        ReflectionTestUtils.setField(seatLockService, "hardLockTtlSeconds", HARD_LOCK_TTL);
    }

    // ========================================================================
    // lockSeat
    // ========================================================================
    @Nested
    @DisplayName("lockSeat")
    class LockSeat {

        @Test
        @DisplayName("should_acquireLock_when_seatIsNotLocked")
        void should_acquireLock_when_seatIsNotLocked() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.setIfAbsent(
                    eq(EXPECTED_KEY),
                    eq(USER_ID.toString()),
                    eq(Duration.ofSeconds(SOFT_LOCK_TTL))
            )).thenReturn(true);

            // Act
            boolean result = seatLockService.lockSeat(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            assertThat(result).isTrue();
            verify(valueOperations).setIfAbsent(EXPECTED_KEY, USER_ID.toString(), Duration.ofSeconds(SOFT_LOCK_TTL));
        }

        @Test
        @DisplayName("should_failToAcquireLock_when_seatIsAlreadyLocked")
        void should_failToAcquireLock_when_seatIsAlreadyLocked() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.setIfAbsent(
                    eq(EXPECTED_KEY),
                    eq(USER_ID.toString()),
                    eq(Duration.ofSeconds(SOFT_LOCK_TTL))
            )).thenReturn(false);

            // Act
            boolean result = seatLockService.lockSeat(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            assertThat(result).isFalse();
            verify(valueOperations).setIfAbsent(EXPECTED_KEY, USER_ID.toString(), Duration.ofSeconds(SOFT_LOCK_TTL));
        }

        @Test
        @DisplayName("should_returnFalse_when_redisReturnsNull")
        void should_returnFalse_when_redisReturnsNull() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.setIfAbsent(
                    eq(EXPECTED_KEY),
                    eq(USER_ID.toString()),
                    eq(Duration.ofSeconds(SOFT_LOCK_TTL))
            )).thenReturn(null);

            // Act
            boolean result = seatLockService.lockSeat(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            assertThat(result).isFalse();
        }
    }

    // ========================================================================
    // isLockedByUser
    // ========================================================================
    @Nested
    @DisplayName("isLockedByUser")
    class IsLockedByUser {

        @Test
        @DisplayName("should_returnTrue_when_userHoldsTheLock")
        void should_returnTrue_when_userHoldsTheLock() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(EXPECTED_KEY)).thenReturn(USER_ID.toString());

            // Act
            boolean result = seatLockService.isLockedByUser(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            assertThat(result).isTrue();
        }

        @Test
        @DisplayName("should_returnFalse_when_differentUserHoldsLock")
        void should_returnFalse_when_differentUserHoldsLock() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(EXPECTED_KEY)).thenReturn(OTHER_USER_ID.toString());

            // Act
            boolean result = seatLockService.isLockedByUser(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("should_returnFalse_when_noLockExists")
        void should_returnFalse_when_noLockExists() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(EXPECTED_KEY)).thenReturn(null);

            // Act
            boolean result = seatLockService.isLockedByUser(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            assertThat(result).isFalse();
        }
    }

    // ========================================================================
    // isLocked
    // ========================================================================
    @Nested
    @DisplayName("isLocked")
    class IsLocked {

        @Test
        @DisplayName("should_returnTrue_when_keyExists")
        void should_returnTrue_when_keyExists() {
            // Arrange
            when(redisTemplate.hasKey(EXPECTED_KEY)).thenReturn(true);

            // Act
            boolean result = seatLockService.isLocked(SHOW_ID, SEAT_ID);

            // Assert
            assertThat(result).isTrue();
            verify(redisTemplate).hasKey(EXPECTED_KEY);
        }

        @Test
        @DisplayName("should_returnFalse_when_keyDoesNotExist")
        void should_returnFalse_when_keyDoesNotExist() {
            // Arrange
            when(redisTemplate.hasKey(EXPECTED_KEY)).thenReturn(false);

            // Act
            boolean result = seatLockService.isLocked(SHOW_ID, SEAT_ID);

            // Assert
            assertThat(result).isFalse();
        }

        @Test
        @DisplayName("should_returnFalse_when_hasKeyReturnsNull")
        void should_returnFalse_when_hasKeyReturnsNull() {
            // Arrange
            when(redisTemplate.hasKey(EXPECTED_KEY)).thenReturn(null);

            // Act
            boolean result = seatLockService.isLocked(SHOW_ID, SEAT_ID);

            // Assert
            assertThat(result).isFalse();
        }
    }

    // ========================================================================
    // getLockHolder
    // ========================================================================
    @Nested
    @DisplayName("getLockHolder")
    class GetLockHolder {

        @Test
        @DisplayName("should_returnUserId_when_lockExists")
        void should_returnUserId_when_lockExists() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(EXPECTED_KEY)).thenReturn(USER_ID.toString());

            // Act
            String holder = seatLockService.getLockHolder(SHOW_ID, SEAT_ID);

            // Assert
            assertThat(holder).isEqualTo(USER_ID.toString());
        }

        @Test
        @DisplayName("should_returnNull_when_noLockExists")
        void should_returnNull_when_noLockExists() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(EXPECTED_KEY)).thenReturn(null);

            // Act
            String holder = seatLockService.getLockHolder(SHOW_ID, SEAT_ID);

            // Assert
            assertThat(holder).isNull();
        }
    }

    // ========================================================================
    // extendLock
    // ========================================================================
    @Nested
    @DisplayName("extendLock")
    class ExtendLock {

        @Test
        @DisplayName("should_extendTtl_when_userIsLockOwner")
        void should_extendTtl_when_userIsLockOwner() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(EXPECTED_KEY)).thenReturn(USER_ID.toString());
            when(redisTemplate.expire(eq(EXPECTED_KEY), eq(Duration.ofSeconds(HARD_LOCK_TTL)))).thenReturn(true);

            // Act
            seatLockService.extendLock(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            verify(redisTemplate).expire(EXPECTED_KEY, Duration.ofSeconds(HARD_LOCK_TTL));
        }

        @Test
        @DisplayName("should_notExtendTtl_when_differentUserOwnsLock")
        void should_notExtendTtl_when_differentUserOwnsLock() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(EXPECTED_KEY)).thenReturn(OTHER_USER_ID.toString());

            // Act
            seatLockService.extendLock(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            verify(redisTemplate, never()).expire(anyString(), any(Duration.class));
        }

        @Test
        @DisplayName("should_notExtendTtl_when_noLockExists")
        void should_notExtendTtl_when_noLockExists() {
            // Arrange
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get(EXPECTED_KEY)).thenReturn(null);

            // Act
            seatLockService.extendLock(SHOW_ID, SEAT_ID, USER_ID);

            // Assert
            verify(redisTemplate, never()).expire(anyString(), any(Duration.class));
        }
    }

    // ========================================================================
    // releaseLock
    // ========================================================================
    @Nested
    @DisplayName("releaseLock")
    class ReleaseLock {

        @Test
        @DisplayName("should_deleteKey_when_lockExists")
        void should_deleteKey_when_lockExists() {
            // Arrange
            when(redisTemplate.delete(EXPECTED_KEY)).thenReturn(true);

            // Act
            seatLockService.releaseLock(SHOW_ID, SEAT_ID);

            // Assert
            verify(redisTemplate).delete(EXPECTED_KEY);
        }

        @Test
        @DisplayName("should_callDelete_when_lockDoesNotExist")
        void should_callDelete_when_lockDoesNotExist() {
            // Arrange
            when(redisTemplate.delete(EXPECTED_KEY)).thenReturn(false);

            // Act
            seatLockService.releaseLock(SHOW_ID, SEAT_ID);

            // Assert
            verify(redisTemplate).delete(EXPECTED_KEY);
        }
    }

    // ========================================================================
    // releaseAllLocksForShow
    // ========================================================================
    @Nested
    @DisplayName("releaseAllLocksForShow")
    class ReleaseAllLocksForShow {

        @Test
        @DisplayName("should_deleteAllKeys_when_multipleSeatsProvided")
        void should_deleteAllKeys_when_multipleSeatsProvided() {
            // Arrange
            List<Long> seatIds = List.of(10L, 20L, 30L);
            List<String> expectedKeys = List.of(
                    "lock:show:1:seat:10",
                    "lock:show:1:seat:20",
                    "lock:show:1:seat:30"
            );

            // Act
            seatLockService.releaseAllLocksForShow(SHOW_ID, seatIds);

            // Assert
            verify(redisTemplate).delete(expectedKeys);
        }

        @Test
        @DisplayName("should_deleteEmptyList_when_noSeatsProvided")
        void should_deleteEmptyList_when_noSeatsProvided() {
            // Arrange
            List<Long> seatIds = List.of();

            // Act
            seatLockService.releaseAllLocksForShow(SHOW_ID, seatIds);

            // Assert
            verify(redisTemplate).delete(Collections.emptyList());
        }

        @Test
        @DisplayName("should_deleteSingleKey_when_oneSeatProvided")
        void should_deleteSingleKey_when_oneSeatProvided() {
            // Arrange
            List<Long> seatIds = List.of(SEAT_ID);
            List<String> expectedKeys = List.of(EXPECTED_KEY);

            // Act
            seatLockService.releaseAllLocksForShow(SHOW_ID, seatIds);

            // Assert
            verify(redisTemplate).delete(expectedKeys);
        }
    }

    // ========================================================================
    // releaseUserLocksForShow
    // ========================================================================
    @Nested
    @DisplayName("releaseUserLocksForShow")
    class ReleaseUserLocksForShow {

        @Test
        @DisplayName("should_releaseOnlyUserLocksNotInCurrentSet")
        void should_releaseOnlyUserLocksNotInCurrentSet() {
            // Arrange
            String keyPattern = "lock:show:" + SHOW_ID + ":seat:*";
            Set<String> existingKeys = Set.of(
                    "lock:show:1:seat:10",
                    "lock:show:1:seat:20",
                    "lock:show:1:seat:30"
            );
            List<Long> currentSeatIds = List.of(10L); // user wants to keep seat 10

            when(redisTemplate.keys(keyPattern)).thenReturn(existingKeys);
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            // All three seats locked by the same user
            when(valueOperations.get("lock:show:1:seat:10")).thenReturn(USER_ID.toString());
            when(valueOperations.get("lock:show:1:seat:20")).thenReturn(USER_ID.toString());
            when(valueOperations.get("lock:show:1:seat:30")).thenReturn(USER_ID.toString());

            // Act
            seatLockService.releaseUserLocksForShow(SHOW_ID, USER_ID, currentSeatIds);

            // Assert: seats 20 and 30 should be released, seat 10 should be kept
            verify(redisTemplate, never()).delete("lock:show:1:seat:10");
            verify(redisTemplate).delete("lock:show:1:seat:20");
            verify(redisTemplate).delete("lock:show:1:seat:30");
        }

        @Test
        @DisplayName("should_notReleaseLocksOwnedByDifferentUser")
        void should_notReleaseLocksOwnedByDifferentUser() {
            // Arrange
            String keyPattern = "lock:show:" + SHOW_ID + ":seat:*";
            Set<String> existingKeys = Set.of("lock:show:1:seat:10", "lock:show:1:seat:20");
            List<Long> currentSeatIds = List.of();

            when(redisTemplate.keys(keyPattern)).thenReturn(existingKeys);
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            // Seats locked by a different user
            when(valueOperations.get("lock:show:1:seat:10")).thenReturn(OTHER_USER_ID.toString());
            when(valueOperations.get("lock:show:1:seat:20")).thenReturn(OTHER_USER_ID.toString());

            // Act
            seatLockService.releaseUserLocksForShow(SHOW_ID, USER_ID, currentSeatIds);

            // Assert: no locks should be released since they belong to another user
            verify(redisTemplate, never()).delete(anyString());
        }

        @Test
        @DisplayName("should_doNothing_when_keysReturnNull")
        void should_doNothing_when_keysReturnNull() {
            // Arrange
            String keyPattern = "lock:show:" + SHOW_ID + ":seat:*";
            when(redisTemplate.keys(keyPattern)).thenReturn(null);

            // Act
            seatLockService.releaseUserLocksForShow(SHOW_ID, USER_ID, List.of(10L));

            // Assert
            verify(redisTemplate, never()).delete(anyString());
            verify(redisTemplate, never()).opsForValue();
        }
    }

    // ========================================================================
    // getLockedSeatsForShow
    // ========================================================================
    @Nested
    @DisplayName("getLockedSeatsForShow")
    class GetLockedSeatsForShow {

        @Test
        @DisplayName("should_returnMapOfLockedSeats_when_locksExist")
        void should_returnMapOfLockedSeats_when_locksExist() {
            // Arrange
            String keyPattern = "lock:show:" + SHOW_ID + ":seat:*";
            Set<String> keys = new LinkedHashSet<>(List.of(
                    "lock:show:1:seat:10",
                    "lock:show:1:seat:20"
            ));

            when(redisTemplate.keys(keyPattern)).thenReturn(keys);
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get("lock:show:1:seat:10")).thenReturn(USER_ID.toString());
            when(valueOperations.get("lock:show:1:seat:20")).thenReturn(OTHER_USER_ID.toString());

            // Act
            Map<Long, String> result = seatLockService.getLockedSeatsForShow(SHOW_ID);

            // Assert
            assertThat(result).hasSize(2);
            assertThat(result).containsEntry(10L, USER_ID.toString());
            assertThat(result).containsEntry(20L, OTHER_USER_ID.toString());
        }

        @Test
        @DisplayName("should_returnEmptyMap_when_noLocksExist")
        void should_returnEmptyMap_when_noLocksExist() {
            // Arrange
            String keyPattern = "lock:show:" + SHOW_ID + ":seat:*";
            when(redisTemplate.keys(keyPattern)).thenReturn(Collections.emptySet());

            // Act
            Map<Long, String> result = seatLockService.getLockedSeatsForShow(SHOW_ID);

            // Assert
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("should_returnEmptyMap_when_keysReturnNull")
        void should_returnEmptyMap_when_keysReturnNull() {
            // Arrange
            String keyPattern = "lock:show:" + SHOW_ID + ":seat:*";
            when(redisTemplate.keys(keyPattern)).thenReturn(null);

            // Act
            Map<Long, String> result = seatLockService.getLockedSeatsForShow(SHOW_ID);

            // Assert
            assertThat(result).isEmpty();
        }

        @Test
        @DisplayName("should_skipEntries_when_holderIsNull")
        void should_skipEntries_when_holderIsNull() {
            // Arrange
            String keyPattern = "lock:show:" + SHOW_ID + ":seat:*";
            Set<String> keys = Set.of("lock:show:1:seat:10");

            when(redisTemplate.keys(keyPattern)).thenReturn(keys);
            when(redisTemplate.opsForValue()).thenReturn(valueOperations);
            when(valueOperations.get("lock:show:1:seat:10")).thenReturn(null);

            // Act
            Map<Long, String> result = seatLockService.getLockedSeatsForShow(SHOW_ID);

            // Assert
            assertThat(result).isEmpty();
        }
    }

    // ========================================================================
    // getSoftLockTtlSeconds
    // ========================================================================
    @Nested
    @DisplayName("getSoftLockTtlSeconds")
    class GetSoftLockTtlSeconds {

        @Test
        @DisplayName("should_returnConfiguredValue")
        void should_returnConfiguredValue() {
            // Arrange - value set in @BeforeEach

            // Act
            int ttl = seatLockService.getSoftLockTtlSeconds();

            // Assert
            assertThat(ttl).isEqualTo(SOFT_LOCK_TTL);
        }

        @Test
        @DisplayName("should_returnUpdatedValue_when_configChanges")
        void should_returnUpdatedValue_when_configChanges() {
            // Arrange
            int customTtl = 300;
            ReflectionTestUtils.setField(seatLockService, "softLockTtlSeconds", customTtl);

            // Act
            int ttl = seatLockService.getSoftLockTtlSeconds();

            // Assert
            assertThat(ttl).isEqualTo(customTtl);
        }
    }

    // ========================================================================
    // Key format verification
    // ========================================================================
    @Nested
    @DisplayName("Redis key format")
    class RedisKeyFormat {

        @Test
        @DisplayName("should_useCorrectKeyPattern_when_buildingKey")
        void should_useCorrectKeyPattern_when_buildingKey() {
            // Arrange
            Long showId = 42L;
            Long seatId = 99L;
            String expectedKey = "lock:show:42:seat:99";
            when(redisTemplate.hasKey(expectedKey)).thenReturn(true);

            // Act
            seatLockService.isLocked(showId, seatId);

            // Assert - verifies the key format by checking the exact key passed to Redis
            verify(redisTemplate).hasKey(expectedKey);
        }
    }
}
