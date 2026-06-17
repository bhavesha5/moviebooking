---
name: seat-concurrency-test
description: Generate concurrency tests for seat locking using CountDownLatch and ExecutorService
---

# Seat Concurrency Test Skill

## When to Use
When writing tests to verify seat locking behavior under concurrent access.

## Concurrency Test Pattern

```java
@Test
void should_onlyOneUserSucceeds_when_multipleUsersHoldSameSeat() throws Exception {
    int threadCount = 5;
    ExecutorService executor = Executors.newFixedThreadPool(threadCount);
    CountDownLatch startLatch = new CountDownLatch(1);
    CountDownLatch doneLatch = new CountDownLatch(threadCount);
    AtomicInteger successCount = new AtomicInteger(0);
    AtomicInteger failCount = new AtomicInteger(0);

    for (int i = 0; i < threadCount; i++) {
        final long userId = i + 1;
        executor.submit(() -> {
            try {
                startLatch.await(); // all threads start simultaneously
                boolean locked = seatLockService.lockSeat(showId, seatId, userId);
                if (locked) successCount.incrementAndGet();
                else failCount.incrementAndGet();
            } catch (Exception e) {
                failCount.incrementAndGet();
            } finally {
                doneLatch.countDown();
            }
        });
    }

    startLatch.countDown(); // release all threads
    doneLatch.await(10, TimeUnit.SECONDS);

    assertThat(successCount.get()).isEqualTo(1);
    assertThat(failCount.get()).isEqualTo(threadCount - 1);
    executor.shutdown();
}
```

## Scenarios to Test

### Redis Lock Concurrency
1. **Multiple users hold same seat** → only 1 succeeds (Redis SET NX)
2. **Same user holds multiple seats** → all succeed
3. **Lock expiry and re-acquisition** → after TTL, another user can lock

### DB Pessimistic Lock Concurrency
1. **Multiple threads confirm same seats** → only 1 succeeds (SELECT FOR UPDATE)
2. **Different seats, same show** → both succeed (no contention)
3. **Mixed hold/confirm timing** → hold expires before confirm → HoldExpiredException

### End-to-End Race Conditions
1. **Hold + Cancel by another user** → cancel fails (not owner)
2. **Simultaneous bookings for last seats** → one gets 409, one gets 201
3. **Lock release during confirmation** → TTL expires mid-confirm → hard lock TTL prevents this

## Testcontainers Setup for Redis
```java
@Container
static GenericContainer<?> redis = new GenericContainer<>("redis:7-alpine")
    .withExposedPorts(6379);

@DynamicPropertySource
static void redisProperties(DynamicPropertyRegistry registry) {
    registry.add("spring.data.redis.host", redis::getHost);
    registry.add("spring.data.redis.port", redis::getFirstMappedPort);
}
```
