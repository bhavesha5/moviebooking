---
name: redis-lock-debug
description: Debug Redis seat lock issues — key patterns, TTL, race conditions
---

# Redis Lock Debug Skill

## When to Use
When debugging Redis seat locking behavior — lock failures, TTL issues, stale locks, or key pattern problems.

## Redis Key Architecture

### Key Pattern
```
lock:show:{showId}:seat:{seatId}
```
- **Value**: userId (as string)
- **Soft Lock TTL**: `booking.soft-lock-ttl-seconds` (default 600s = 10 min)
- **Hard Lock TTL**: `booking.hard-lock-ttl-seconds` (default 900s = 15 min)

### Operations
| Operation | Redis Command | When |
|-----------|--------------|------|
| Acquire lock | `SET key userId NX EX ttl` | Seat hold request |
| Check owner | `GET key` → compare userId | Before confirm |
| Extend lock | `EXPIRE key hardLockTtl` | During confirmation |
| Release | `DEL key` | After booking/cancel |
| Scan show | `KEYS lock:show:{showId}:seat:*` | Seat map display |

## Debug Commands (Redis CLI)

```bash
# Check if a seat is locked
GET lock:show:1:seat:42

# Check TTL remaining
TTL lock:show:1:seat:42

# List all locked seats for a show
KEYS lock:show:1:seat:*

# Manually release a lock (emergency)
DEL lock:show:1:seat:42

# Check all locks in the system
KEYS lock:show:*
```

## Common Issues

### 1. Lock Acquisition Fails
- **Cause**: Another user already holds the lock
- **Check**: `GET lock:show:{showId}:seat:{seatId}` — see who holds it
- **Resolution**: Wait for TTL expiry or other user releases

### 2. Hold Expired Before Confirmation
- **Cause**: User took too long (> soft lock TTL)
- **Symptom**: `HoldExpiredException` on confirm
- **Fix**: Increase `booking.soft-lock-ttl-seconds` or prompt user sooner

### 3. Stale Locks After App Restart
- **Cause**: App crashed after setting Redis locks but before DB write
- **Impact**: Seats appear locked but no DB record exists
- **Resolution**: Redis TTL auto-expires — no manual cleanup needed

### 4. KEYS Command Performance
- **Issue**: `KEYS lock:show:{showId}:seat:*` scans all keys — O(N) on Redis
- **Impact**: Acceptable for show-level scans (max ~300 seats per screen)
- **Alternative**: Use SCAN cursor-based iteration for production at scale

### 5. Race Between Lock Check and DB Write
- **Scenario**: Redis lock valid, but another thread already wrote to DB
- **Protection**: `SELECT FOR UPDATE` (pessimistic lock) in `ShowSeatRepository`
- **Result**: Second thread blocks until first commits, then sees updated status

## Key Files
- `SeatLockService.java` — all Redis lock operations
- `RedisConfig.java` — connection and serializer setup
- `application.yml` — TTL configuration under `booking:` section
