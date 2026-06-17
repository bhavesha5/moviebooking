package com.moviebooking.integration;

import com.moviebooking.service.SeatLockService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class SeatConcurrencyIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private SeatLockService seatLockService;

    @Test
    void should_onlyOneUserSucceeds_when_multipleUsersLockSameSeat() throws Exception {
        Long showId = 999L;
        Long seatId = 1L;
        int threadCount = 10;

        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failCount = new AtomicInteger(0);

        for (int i = 0; i < threadCount; i++) {
            final long userId = i + 1;
            executor.submit(() -> {
                try {
                    startLatch.await();
                    boolean locked = seatLockService.lockSeat(showId, seatId, userId);
                    if (locked) {
                        successCount.incrementAndGet();
                    } else {
                        failCount.incrementAndGet();
                    }
                } catch (Exception e) {
                    failCount.incrementAndGet();
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        boolean completed = doneLatch.await(10, TimeUnit.SECONDS);

        assertThat(completed).isTrue();
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failCount.get()).isEqualTo(threadCount - 1);

        seatLockService.releaseLock(showId, seatId);
        executor.shutdown();
    }

    @Test
    void should_allSucceed_when_sameUserLocksDifferentSeats() throws Exception {
        Long showId = 998L;
        Long userId = 1L;
        int seatCount = 5;

        for (long seatId = 1; seatId <= seatCount; seatId++) {
            boolean locked = seatLockService.lockSeat(showId, seatId, userId);
            assertThat(locked).isTrue();
        }

        for (long seatId = 1; seatId <= seatCount; seatId++) {
            assertThat(seatLockService.isLockedByUser(showId, seatId, userId)).isTrue();
            seatLockService.releaseLock(showId, seatId);
        }
    }

    @Test
    void should_differentUsersSucceed_when_lockingDifferentSeats() throws Exception {
        Long showId = 997L;

        boolean user1Locked = seatLockService.lockSeat(showId, 1L, 100L);
        boolean user2Locked = seatLockService.lockSeat(showId, 2L, 200L);

        assertThat(user1Locked).isTrue();
        assertThat(user2Locked).isTrue();
        assertThat(seatLockService.isLockedByUser(showId, 1L, 100L)).isTrue();
        assertThat(seatLockService.isLockedByUser(showId, 2L, 200L)).isTrue();

        seatLockService.releaseLock(showId, 1L);
        seatLockService.releaseLock(showId, 2L);
    }
}
