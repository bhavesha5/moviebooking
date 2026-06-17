---
name: performance-review
description: Review code for N+1 queries, missing indexes, connection pool issues, and Redis performance
---

# Performance Review Skill

## When to Use
When reviewing or optimizing database queries, Redis operations, or API response times.

## Common Performance Issues

### 1. N+1 Query Problem
**Symptom:** Hibernate logs show hundreds of SELECT queries for a list endpoint.

**Where to look:**
- Any service returning `List<Entity>` where entity has `@ManyToOne(fetch = LAZY)`
- Controller mapping methods that access lazy-loaded relationships (e.g., `theater.getCity().getName()`)

**Fix:** Use `JOIN FETCH` in repository queries:
```java
@Query("SELECT s FROM Show s JOIN FETCH s.movie JOIN FETCH s.screen sc JOIN FETCH sc.theater WHERE s.id = :id")
Optional<Show> findByIdWithDetails(@Param("id") Long id);
```

### 2. Redis KEYS Command
**Where:** `SeatLockService.getLockedSeatsForShow()` uses `KEYS lock:show:{showId}:seat:*`
**Impact:** O(N) scan of all Redis keys — acceptable for ~300 seats per show, problematic at scale.
**Fix (if needed):** Use Redis SET to track seat IDs per show, or SCAN with cursor.

### 3. Missing Database Indexes
**Check these queries have indexes:**
- `ShowSeat.findByShowId()` — index on `show_id`
- `ShowSeat.findByBookingId()` — index on `booking_id`
- `Show.findShowsByCityAndMovieAndDate()` — composite index on city+movie+date
- `Booking.findByUserIdOrderByBookingTimeDesc()` — index on `user_id`
- `DiscountCode.findByCodeAndActiveTrue()` — index on `code`

### 4. Pessimistic Lock Duration
**Where:** `ShowSeatRepository.findByShowIdAndSeatIdInForUpdate()` acquires row-level locks.
**Impact:** Long-held locks block other transactions on the same rows.
**Mitigation:** Keep the `@Transactional` method (confirmBooking) as short as possible. Hard lock TTL (900s) is the upper bound.

### 5. Connection Pool
**Default:** HikariCP with 10 connections.
**Risk:** Under high concurrent bookings, all connections may be held by `SELECT FOR UPDATE` waits.
**Fix:** Increase pool size or add timeout:
```yaml
spring.datasource.hikari.maximum-pool-size: 20
spring.datasource.hikari.connection-timeout: 5000
```

## Quick Diagnosis
```bash
# Enable Hibernate SQL logging
logging.level.org.hibernate.SQL=DEBUG
logging.level.org.hibernate.type.descriptor.sql.BasicBinder=TRACE

# Monitor Redis
redis-cli MONITOR

# Check slow queries in PostgreSQL
SELECT * FROM pg_stat_activity WHERE state = 'active' AND wait_event_type = 'Lock';
```
