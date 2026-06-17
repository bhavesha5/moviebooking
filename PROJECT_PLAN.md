# Movie Ticket Booking System — Project Plan & Low-Level Design

## Table of Contents

- [1. Project Overview](#1-project-overview)
- [2. Technical Decisions](#2-technical-decisions)
- [3. Tech Stack](#3-tech-stack)
- [4. Entity Model](#4-entity-model)
- [5. API Design](#5-api-design)
- [6. Core Flows](#6-core-flows)
- [7. Package Structure](#7-package-structure)
- [8. Security & RBAC](#8-security--rbac)
- [9. Notifications](#9-notifications)
- [10. Pricing & Discounts](#10-pricing--discounts)
- [11. Refund Policies](#11-refund-policies)
- [12. Error Handling](#12-error-handling)
- [13. Testing Strategy](#13-testing-strategy)
- [14. Design Patterns & Principles](#14-design-patterns--principles)
- [15. AI Tool Configuration](#15-ai-tool-configuration)
- [16. Assumptions](#16-assumptions)

---

## 1. Project Overview

A movie ticket booking system at scale with:

- Multiple cities, theaters per city, screens per theater
- Seat-level booking with **two-phase locking** (Redis soft lock → DB hard lock)
- Redis TTL-based seat holds that auto-release on expiry — no DB polling
- Multiple pricing tiers (regular, premium, VIP) with weekday/weekend/holiday pricing
- Discount codes with usage limits and validity windows
- Payment processing with booking confirmation
- Cancellation with configurable refund policies (time-based refund percentages)
- Concurrent booking serialization — no double-allocation
- Async notifications (confirmation + reminders) that don't block booking flow
- Audit logging for user actions (extensible for future recommendation service)
- Two roles: Admin and Customer

---

## 2. Technical Decisions

### 2.1 Seat Hold & Release — Redis TTL (Two-Phase Locking)

**Chosen approach:** Redis TTL for soft locks + DB pessimistic locking for hard locks.

**Why Redis TTL over DB polling?**

| Concern | DB Polling | Redis TTL |
|---------|-----------|-----------|
| Scale | Scheduled query scans all held seats every 30s — bottleneck at scale | TTL auto-expires keys, zero polling overhead |
| Latency | DB write on every seat click (browsing users) | Redis SET is sub-millisecond, no DB hit |
| Wasted writes | 90% of users who select a seat never complete payment — unnecessary DB I/O | Redis absorbs the browsing load, DB only touched on real intent |
| Auto-release | Needs `@Scheduled` task + catch-up logic | Built-in TTL expiry, guaranteed |
| Concurrency | Row-level locks on every seat click | Redis NX (set-if-not-exists) is atomic, lock-free |

**The Two-Phase Model:**

```
User selects seat  →  User proceeds to payment  →  User confirms payment
       ↑                        ↑                          ↑
   Soft Lock                Hard Lock                  Write to DB
  (Redis only)          (Redis + DB lock)             (Permanent)
```

---

#### Phase 1 — Seat Selection (Soft Lock — Redis Only)

**When:** User clicks on a seat on the seat map.

**What happens:**

```
Redis: SET lock:show:{showId}:seat:{seatId} {userId} EX 600 NX
```

- Only Redis, **no DB write**
- TTL of 10 minutes (configurable)
- Seat shows as unavailable for other users instantly
- NX flag = set-if-not-exists (atomic, prevents double-lock)

**Why not DB here?**

- User might just be browsing seats, clicking different ones
- Could click 5 seats before deciding — you don't want 5 DB writes
- 90% of users who select a seat never complete payment
- Hitting DB on every seat click at scale = disaster

**What other users see:**

- User A clicks A5 → A5 shows as held for everyone else instantly
- User A clicks A6 → A5 lock released from Redis, A6 locked
- Lock follows the active selection

**Redis key pattern:**

```
lock:show:123:seat:45  →  value: "user_456"  →  TTL: 600s
```

---

#### Phase 2 — Proceed to Payment (Hard Lock — Redis + DB)

**When:** User clicks "Proceed to Pay" / enters the payment page.

**What happens:**

```
1. Validate Redis lock still exists and belongs to this user
2. Extend Redis TTL to 15 minutes (they need more time now)
3. DB pessimistic lock + write pending status

BEGIN;
SELECT * FROM show_seats
WHERE id IN (seatIds) AND show_id = :showId
FOR UPDATE;

-- validate still AVAILABLE in DB
UPDATE show_seats SET status = 'PENDING', booking_id = NULL
WHERE id IN (seatIds);
COMMIT;
```

**Why DB lock here and not earlier?**

- User has shown **real intent** (entering payment)
- You now need **durability** — if Redis crashes mid-payment, the DB pending record survives
- DB lock is held for seconds (payment processing), not minutes (browsing)

---

#### Phase 3 — Payment Confirmed (Permanent Write)

**When:** Payment succeeds.

**What happens:**

```
1. Update ShowSeat: status = BOOKED, booking_id = newBooking.id
2. Delete Redis lock key (no longer needed)
3. Create Booking, Payment records
```

---

#### Redis Configuration

```yaml
# application.yml
spring:
  data:
    redis:
      host: localhost
      port: 6379

booking:
  soft-lock-ttl-seconds: 600      # 10 min for seat selection
  hard-lock-ttl-seconds: 900      # 15 min for payment
  max-seats-per-booking: 10
```

**Redis can run via Docker:**

```bash
docker run -d --name movie-redis -p 6379:6379 redis:7-alpine
```

---

### 2.2 Locking — Pessimistic (`SELECT FOR UPDATE`) at Payment Phase Only

**Chosen approach:** Pessimistic row-level locking with `SELECT FOR UPDATE`, but **only during Phase 2 (payment)**, not during seat browsing.

**Why not `synchronized`?**

| Concern | Problem |
|---------|---------|
| Scalability | JVM-level lock — useless across multiple instances |
| Granularity | Locks ALL seats when you only need specific rows |
| Transaction safety | Doesn't survive transaction rollbacks properly |
| Scope | Can't lock specific DB rows from Java |

**Why not Optimistic (`@Version`)?**

| Concern | Problem |
|---------|---------|
| Contention | Seat booking for popular shows is **high-contention** |
| UX | Frequent `OptimisticLockException` → constant retries → bad user experience |
| Complexity | Need retry logic with exponential backoff |

**How pessimistic locking works (Phase 2 only):**

```java
@Query("SELECT ss FROM ShowSeat ss WHERE ss.id IN :seatIds AND ss.show.id = :showId")
@Lock(LockModeType.PESSIMISTIC_WRITE)
List<ShowSeat> findSeatsForUpdate(@Param("showId") Long showId, @Param("seatIds") List<Long> seatIds);
```

- Lock acquired only when user proceeds to payment (real intent)
- First user to acquire the lock wins
- Lock scope = only the specific seat rows, not the entire table
- Lock held for seconds (payment duration), not minutes (browsing duration)

---

### 2.3 Isolation Level — `READ_COMMITTED`

**Chosen:** `READ_COMMITTED` (PostgreSQL default).

| Level | Verdict | Reason |
|-------|---------|--------|
| `READ_UNCOMMITTED` | Too weak | Could read uncommitted holds |
| `READ_COMMITTED` | **Chosen** | Combined with `FOR UPDATE`, provides exact guarantees needed |
| `REPEATABLE_READ` | Unnecessary | We don't re-read within the same transaction |
| `SERIALIZABLE` | Overkill | Would cause serialization failures and need retry logic |

**Key insight:** `SELECT FOR UPDATE` already provides row-level exclusive locks. The isolation level only needs to prevent dirty reads, which `READ_COMMITTED` does.

---

### 2.4 Notifications — `@Async` + Spring Events

**Chosen approach:** `ApplicationEventPublisher` + `@Async` event listeners.

**Why not Kafka/RabbitMQ?**

- Assignment says no distributed systems / microservices
- The requirement is "without blocking the booking flow" — `@Async` satisfies this
- In-memory events are fine for a monolith
- Keeps infrastructure simple

**Reminder notifications:**

- `@Scheduled` task runs **every 30 minutes**
- Queries shows starting in next 2 hours with CONFIRMED bookings
- Filters bookings that haven't received a reminder yet
- Creates Notification record and simulates send

---

## 3. Tech Stack

| Component | Choice | Reasoning |
|-----------|--------|-----------|
| Framework | Spring Boot 3.x | Required by assignment |
| Language | Java 17+ | LTS, records, sealed classes, text blocks |
| Database | PostgreSQL | `SELECT FOR UPDATE` support, robust ACID, free |
| Cache / Locks | Redis 7 (Docker) | TTL-based seat soft locks, sub-ms latency |
| ORM | Spring Data JPA / Hibernate | Standard Spring ecosystem |
| Redis Client | Spring Data Redis (Lettuce) | Default Spring Boot Redis client |
| Auth | Spring Security + JWT | Simple RBAC without OAuth/SSO complexity (out of scope) |
| Validation | Jakarta Bean Validation | `@Valid`, `@NotNull`, `@NotBlank`, custom validators |
| Testing | JUnit 5 + Mockito + Testcontainers | Real PostgreSQL + Redis for integration tests |
| Build | Maven | Standard, widely supported |
| API Docs | SpringDoc OpenAPI (Swagger) | Auto-generated API documentation |
| Mapping | MapStruct | Compile-time DTO ↔ Entity mapping |
| Logging | SLF4J + Logback | Spring Boot default |

---

## 4. Entity Model

### 4.1 Entity Relationship Diagram

```
City (1) ──── (N) Theater (1) ──── (N) Screen (1) ──── (N) Seat
                                          │
                                          │ (1)
                                          ▼
Movie (1) ──── (N) Show (1) ──── (N) ShowSeat ──── (1) Seat
                     │
                     ├── pricing_tier_name → PricingTier (by name, not FK)
                     └── refund_policy_name → RefundPolicy (by name, not FK)

User (1) ──── (N) Booking ──── (N) ShowSeat (via booking_id FK on ShowSeat)
                     │
                     ├── discount_code_id → DiscountCode
                     └── (1) ──── (1) Payment

User (1) ──── (N) Notification
User (1) ──── (N) AuditLog

PricingTier: flat table, grouped by name (no parent-child)
RefundPolicy: flat table, grouped by name (no parent-child)
```

**Key simplifications:**

- **No BookingSeat table** — ShowSeat already has `booking_id` FK and `price`. To find seats for a booking, query `ShowSeat WHERE booking_id = X`.
- **PricingTier is a single flat table** — Each row is one pricing rule. Rows with the same `name` form a tier. No parent table, no `@OneToMany`, no cascade.
- **RefundPolicy is a single flat table** — Each row is one refund rule. Rows with the same `name` form a policy. No parent table, no `@OneToMany`, no cascade.
- **Show references by name, not FK** — `pricing_tier_name` and `refund_policy_name` are String fields, not foreign keys. Lookup via `findByName()`.
- **No held_by on ShowSeat** — Soft locks live in Redis, not the DB. ShowSeat status: `AVAILABLE / PENDING / BOOKED` (no `HELD` state in DB).
- **AuditLog table added** — Tracks user actions for analytics/recommendations.

---

### 4.2 Entity Definitions

#### City

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK, auto-generated |
| name | String | Not null, unique |
| state | String | Not null |
| active | Boolean | Default true (soft delete) |
| created_at | LocalDateTime | `@CreatedDate` |
| updated_at | LocalDateTime | `@LastModifiedDate` |

#### Theater

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| name | String | Not null |
| address | String | Not null |
| city_id | Long | FK → City |
| active | Boolean | Default true (soft delete) |
| created_at | LocalDateTime | `@CreatedDate` |
| updated_at | LocalDateTime | `@LastModifiedDate` |

#### Screen

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| name | String | Not null (e.g., "Screen 1", "IMAX") |
| theater_id | Long | FK → Theater |
| total_rows | Integer | Not null |
| total_columns | Integer | Not null |
| active | Boolean | Default true (soft delete) |
| created_at | LocalDateTime | `@CreatedDate` |

#### Seat (Template — physical layout definition)

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| screen_id | Long | FK → Screen |
| row_label | String | Not null (e.g., "A", "B", "C") |
| col_number | Integer | Not null (1, 2, 3...) |
| seat_type | Enum | REGULAR / PREMIUM / VIP |

**Unique constraint:** (screen_id, row_label, col_number)

#### Movie

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| title | String | Not null |
| description | String | Text |
| duration_minutes | Integer | Not null, > 0 |
| language | String | Not null |
| genre | String | Not null |
| rating | String | e.g., "PG-13", "R" |
| release_date | LocalDate | Not null |
| active | Boolean | Default true (soft delete) |
| created_at | LocalDateTime | `@CreatedDate` |

#### Show

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| movie_id | Long | FK → Movie |
| screen_id | Long | FK → Screen |
| start_time | LocalDateTime | Not null |
| end_time | LocalDateTime | Not null (computed: start + duration) |
| pricing_tier_name | String | Not null (references PricingTier rows by name) |
| refund_policy_name | String | Nullable (references RefundPolicy rows by name, falls back to default) |
| active | Boolean | Default true (soft delete / cancel show) |
| created_at | LocalDateTime | `@CreatedDate` |

**Validation:** No overlapping shows on the same screen.

#### ShowSeat (Per-show seat instance — tracks real-time availability)

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| show_id | Long | FK → Show |
| seat_id | Long | FK → Seat |
| status | Enum | AVAILABLE / PENDING / BOOKED |
| booking_id | Long | FK → Booking (nullable) |
| price | BigDecimal | Pre-calculated from PricingTier at show creation |

**Unique constraint:** (show_id, seat_id)

**Status transitions:**

```
AVAILABLE → (Redis soft lock) → PENDING (DB, Phase 2) → BOOKED (DB, Phase 3)
                                    ↓ (payment fails/timeout)
                                 AVAILABLE
```

**No `held_by` or `hold_expires_at`** — soft locks live entirely in Redis. DB only knows AVAILABLE / PENDING / BOOKED.

**Key behavior:** When a Show is created, ShowSeat rows are bulk-inserted for every Seat in the Screen, all with status = AVAILABLE. Price is pre-calculated based on the show's PricingTier + seat type + day of week.

#### PricingTier (Flat table — each row is one pricing rule, grouped by name)

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| name | String | Not null (e.g., "Standard Pricing" — groups rows into a tier) |
| seat_type | Enum | REGULAR / PREMIUM / VIP |
| day_type | Enum | WEEKDAY / WEEKEND / HOLIDAY |
| price | BigDecimal | Not null, > 0 |
| active | Boolean | Default true |
| created_at | LocalDateTime | `@CreatedDate` |

**Unique constraint:** (name, seat_type, day_type)

**No parent table, no foreign keys, no `@OneToMany`.** Rows with the same `name` form a tier. To get all rules for a tier: `findByName("Standard Pricing")`. To deactivate a tier: update `active = false` on all rows with that name.

**Example rows:**

| name | seat_type | day_type | price |
|------|-----------|----------|-------|
| Standard Pricing | REGULAR | WEEKDAY | 200.00 |
| Standard Pricing | REGULAR | WEEKEND | 300.00 |
| Standard Pricing | PREMIUM | WEEKDAY | 400.00 |
| Standard Pricing | PREMIUM | WEEKEND | 500.00 |
| Standard Pricing | VIP | WEEKDAY | 600.00 |
| Standard Pricing | VIP | WEEKEND | 800.00 |

#### DiscountCode

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| code | String | Not null, unique, uppercase |
| discount_type | Enum | PERCENTAGE / FLAT |
| discount_value | BigDecimal | Not null, > 0 |
| max_uses | Integer | Nullable (null = unlimited) |
| current_uses | Integer | Default 0 |
| valid_from | LocalDateTime | Not null |
| valid_until | LocalDateTime | Not null |
| min_booking_amount | BigDecimal | Nullable (minimum order value) |
| max_discount_amount | BigDecimal | Nullable (cap for percentage discounts) |
| active | Boolean | Default true (soft delete / deactivation) |
| created_at | LocalDateTime | `@CreatedDate` |

#### Booking

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| user_id | Long | FK → User |
| show_id | Long | FK → Show |
| status | Enum | CONFIRMED / CANCELLED |
| total_amount | BigDecimal | Sum of seat prices before discount |
| discount_amount | BigDecimal | Default 0 |
| final_amount | BigDecimal | total - discount |
| discount_code_id | Long | FK → DiscountCode (nullable) |
| booking_time | LocalDateTime | Auto-set |
| cancellation_time | LocalDateTime | Nullable |
| created_at | LocalDateTime | `@CreatedDate` |

**No BookingSeat table needed.** ShowSeat already has `booking_id` FK and `price`. To get seats for a booking:

```java
List<ShowSeat> seats = showSeatRepository.findByBookingId(bookingId);
```

#### Payment

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| booking_id | Long | FK → Booking |
| amount | BigDecimal | Not null |
| payment_method | String | e.g., "CREDIT_CARD", "UPI" |
| status | Enum | PENDING / COMPLETED / FAILED / REFUNDED |
| transaction_id | String | Unique, generated (UUID) |
| payment_time | LocalDateTime | Auto-set |
| refund_amount | BigDecimal | Nullable, set on cancellation |
| refund_time | LocalDateTime | Nullable |

#### RefundPolicy (Flat table — each row is one refund rule, grouped by name)

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| name | String | Not null (e.g., "Standard Refund Policy" — groups rows into a policy) |
| is_default | Boolean | Default false (all rows with same name share this flag) |
| hours_before_show_min | Integer | Not null |
| hours_before_show_max | Integer | Not null |
| refund_percentage | BigDecimal | 0–100 |
| active | Boolean | Default true |
| created_at | LocalDateTime | `@CreatedDate` |

**Unique constraint:** (name, hours_before_show_min, hours_before_show_max)

**No parent table, no foreign keys, no `@OneToMany`.** Rows with the same `name` form a policy. To get all rules for a policy: `findByName("Standard Refund Policy")`. To find the default policy: `findByIsDefaultTrue()`.

**Example rows:**

| name | is_default | hours_min | hours_max | refund % |
|------|-----------|-----------|-----------|----------|
| Standard Refund Policy | true | 48 | 999999 | 100% |
| Standard Refund Policy | true | 24 | 48 | 75% |
| Standard Refund Policy | true | 2 | 24 | 50% |
| Standard Refund Policy | true | 0 | 2 | 0% |
| Premium Refund Policy | false | 24 | 999999 | 100% |
| Premium Refund Policy | false | 0 | 24 | 50% |

#### User

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| name | String | Not null |
| email | String | Not null, unique |
| password | String | BCrypt hashed |
| phone | String | Not null |
| role | Enum | ADMIN / CUSTOMER |
| created_at | LocalDateTime | `@CreatedDate` |

#### Notification

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| user_id | Long | FK → User |
| booking_id | Long | FK → Booking |
| type | Enum | BOOKING_CONFIRMATION / REMINDER / CANCELLATION |
| channel | Enum | EMAIL / SMS |
| status | Enum | PENDING / SENT / FAILED |
| message | String | Text content |
| scheduled_at | LocalDateTime | When it should be sent |
| sent_at | LocalDateTime | Nullable, when actually sent |
| created_at | LocalDateTime | `@CreatedDate` |

#### AuditLog (New — for user action tracking & future recommendations)

| Field | Type | Constraints |
|-------|------|-------------|
| id | Long | PK |
| user_id | Long | FK → User (nullable for anonymous actions) |
| action | Enum | SEAT_SELECTED / SEAT_RELEASED / BOOKING_CREATED / BOOKING_CANCELLED / PAYMENT_MADE / PAYMENT_FAILED / LOGIN / SHOW_BROWSED |
| entity_type | String | e.g., "SHOW_SEAT", "BOOKING", "SHOW" |
| entity_id | Long | ID of the affected entity |
| details | String | JSON string with additional context |
| ip_address | String | Nullable |
| created_at | LocalDateTime | `@CreatedDate` |

**Use cases:**

- Track which seats/shows users browse → future recommendation service
- Payment failure analysis
- Admin audit trail
- Analytics (most popular shows, peak booking times)

---

## 5. API Design

**Base path:** `/api/v1/`

**Naming convention:** RESTful — plural nouns, no verbs, hierarchical where parent-child relationship exists.

**Admin vs Customer paths:** `/api/v1/admin/` prefix for admin endpoints. This is standard REST practice — makes Spring Security config clean and URLs self-documenting. The alternative (same endpoint, role-based filtering) adds complexity without benefit.

### 5.1 Authentication

| Method | Endpoint | Access | Description |
|--------|----------|--------|-------------|
| POST | `/api/v1/auth/register` | Public | Register new user (default role: CUSTOMER) |
| POST | `/api/v1/auth/login` | Public | Login → returns JWT access token |

**Register Request:**

```json
{
  "name": "John Doe",
  "email": "john@example.com",
  "password": "securePassword123",
  "phone": "+1234567890"
}
```

**Login Response:**

```json
{
  "accessToken": "eyJhbGciOi...",
  "tokenType": "Bearer",
  "expiresIn": 86400
}
```

---

### 5.2 Admin APIs

#### Cities

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/admin/cities` | Create city |
| GET | `/api/v1/admin/cities` | List all cities |
| GET | `/api/v1/admin/cities/{id}` | Get city by ID |
| PUT | `/api/v1/admin/cities/{id}` | Update city |
| DELETE | `/api/v1/admin/cities/{id}` | Soft delete city (sets active=false) |

#### Theaters

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/admin/theaters` | Create theater in a city |
| GET | `/api/v1/admin/theaters?cityId={id}` | List theaters (filter by city) |
| GET | `/api/v1/admin/theaters/{id}` | Get theater details with screens |
| PUT | `/api/v1/admin/theaters/{id}` | Update theater |
| DELETE | `/api/v1/admin/theaters/{id}` | Soft delete theater (sets active=false) |

#### Screens & Seat Layouts

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/admin/theaters/{theaterId}/screens` | Add screen with seat layout |
| GET | `/api/v1/admin/theaters/{theaterId}/screens` | List screens for theater |
| GET | `/api/v1/admin/screens/{id}` | Get screen with seat layout |
| PUT | `/api/v1/admin/screens/{id}` | Update screen |
| DELETE | `/api/v1/admin/screens/{id}` | Soft delete screen (sets active=false) |

**Create Screen Request (with auto-generated seat layout):**

```json
{
  "name": "Screen 1",
  "totalRows": 10,
  "totalColumns": 15,
  "seatLayout": [
    { "rowStart": "A", "rowEnd": "C", "seatType": "VIP" },
    { "rowStart": "D", "rowEnd": "F", "seatType": "PREMIUM" },
    { "rowStart": "G", "rowEnd": "J", "seatType": "REGULAR" }
  ]
}
```

#### Movies

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/admin/movies` | Create movie |
| GET | `/api/v1/admin/movies` | List all movies |
| GET | `/api/v1/admin/movies/{id}` | Get movie by ID |
| GET | `/api/v1/admin/movies/search?title={title}` | Search movie by title (partial match) |
| PUT | `/api/v1/admin/movies/{id}` | Update movie |
| DELETE | `/api/v1/admin/movies/{id}` | Soft delete movie (sets active=false) |

#### Shows

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/admin/shows` | Create show (auto-generates ShowSeats with pre-calculated prices) |
| GET | `/api/v1/admin/shows?screenId={id}&date={date}` | List shows |
| GET | `/api/v1/admin/shows/{id}` | Get show details |
| PUT | `/api/v1/admin/shows/{id}` | Update show |
| DELETE | `/api/v1/admin/shows/{id}` | Cancel show (soft delete, sets active=false) |

**Create Show Request:**

```json
{
  "movieId": 1,
  "screenId": 1,
  "startTime": "2026-06-20T14:00:00",
  "pricingTierName": "Standard Pricing",
  "refundPolicyName": "Standard Refund Policy"
}
```

**On creation:** System auto-generates ShowSeat rows for every Seat in the Screen, calculates price per seat based on PricingTier rules + seat type + day of week.

#### Pricing Tiers

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/admin/pricing-tiers` | Create pricing tier (batch of rows with same name) |
| GET | `/api/v1/admin/pricing-tiers` | List all pricing tiers |
| GET | `/api/v1/admin/pricing-tiers/{name}` | Get tier by name (with rules) |
| PUT | `/api/v1/admin/pricing-tiers/{name}` | Update tier and rules by name |
| DELETE | `/api/v1/admin/pricing-tiers/{name}` | Soft delete tier (sets active=false) |

**Create Pricing Tier Request (inserts multiple rows with same name):**

```json
{
  "name": "Standard Pricing",
  "pricingRules": [
    { "seatType": "REGULAR", "dayType": "WEEKDAY", "price": 200.00 },
    { "seatType": "REGULAR", "dayType": "WEEKEND", "price": 300.00 },
    { "seatType": "REGULAR", "dayType": "HOLIDAY", "price": 350.00 },
    { "seatType": "PREMIUM", "dayType": "WEEKDAY", "price": 400.00 },
    { "seatType": "PREMIUM", "dayType": "WEEKEND", "price": 500.00 },
    { "seatType": "PREMIUM", "dayType": "HOLIDAY", "price": 550.00 },
    { "seatType": "VIP",     "dayType": "WEEKDAY", "price": 600.00 },
    { "seatType": "VIP",     "dayType": "WEEKEND", "price": 800.00 },
    { "seatType": "VIP",     "dayType": "HOLIDAY", "price": 900.00 }
  ]
}
```

Each rule becomes one row in the `pricing_tier` table, all sharing `name = "Standard Pricing"`.

#### Discount Codes

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/admin/discount-codes` | Create discount code |
| GET | `/api/v1/admin/discount-codes` | List all discount codes |
| GET | `/api/v1/admin/discount-codes/{code}` | Get discount by code (e.g., "SUMMER20") |
| PUT | `/api/v1/admin/discount-codes/{code}` | Update discount by code |
| DELETE | `/api/v1/admin/discount-codes/{code}` | Deactivate discount (sets active=false) |

#### Refund Policies

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/admin/refund-policies` | Create refund policy (batch of rows with same name) |
| GET | `/api/v1/admin/refund-policies` | List all policies |
| GET | `/api/v1/admin/refund-policies/{name}` | Get policy by name (with rules) |
| PUT | `/api/v1/admin/refund-policies/{name}` | Update policy and rules by name |
| DELETE | `/api/v1/admin/refund-policies/{name}` | Soft delete policy (sets active=false) |

**Create Refund Policy Request (inserts multiple rows with same name):**

```json
{
  "name": "Standard Refund Policy",
  "isDefault": true,
  "refundRules": [
    { "hoursBeforeShowMin": 48, "hoursBeforeShowMax": 999999, "refundPercentage": 100 },
    { "hoursBeforeShowMin": 24, "hoursBeforeShowMax": 48, "refundPercentage": 75 },
    { "hoursBeforeShowMin": 2,  "hoursBeforeShowMax": 24, "refundPercentage": 50 },
    { "hoursBeforeShowMin": 0,  "hoursBeforeShowMax": 2,  "refundPercentage": 0 }
  ]
}
```

Each rule becomes one row in the `refund_policy` table, all sharing `name = "Standard Refund Policy"` and `is_default = true`.

---

### 5.3 Customer APIs

#### Browse

| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/v1/cities` | List all active cities |
| GET | `/api/v1/cities/{cityId}/movies` | Movies currently showing in a city |
| GET | `/api/v1/movies/search?title={title}` | Search movies by title (partial match) |
| GET | `/api/v1/cities/{cityId}/movies/{movieId}/shows?date=2026-06-20` | Shows for a movie in a city on a date |
| GET | `/api/v1/shows/{showId}/seats` | Seat map with availability and prices |

**Seat Map Response:**

The seat map merges DB state (PENDING/BOOKED) with Redis state (soft-locked) to show real-time availability:

```json
{
  "showId": 1,
  "movieTitle": "Inception",
  "theaterName": "PVR Cinemas",
  "screenName": "Screen 1",
  "startTime": "2026-06-20T14:00:00",
  "seats": [
    {
      "id": 101,
      "row": "A",
      "col": 1,
      "type": "VIP",
      "status": "AVAILABLE",
      "price": 600.00
    },
    {
      "id": 102,
      "row": "A",
      "col": 2,
      "type": "VIP",
      "status": "HELD",
      "price": 600.00
    },
    {
      "id": 103,
      "row": "A",
      "col": 3,
      "type": "VIP",
      "status": "BOOKED",
      "price": 600.00
    }
  ]
}
```

**Status resolution logic:**

```
1. If ShowSeat.status == BOOKED → "BOOKED"
2. If ShowSeat.status == PENDING → "HELD" (in payment flow)
3. If Redis key exists for this seat → "HELD" (soft lock)
4. Otherwise → "AVAILABLE"
```

#### Booking Flow

| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/shows/{showId}/seats/hold` | Phase 1: Soft lock seats in Redis |
| POST | `/api/v1/bookings` | Phase 2+3: Hard lock + create booking + payment |
| POST | `/api/v1/bookings/{bookingId}/cancel` | Cancel booking → refund per policy |
| GET | `/api/v1/bookings` | Booking history for logged-in user |
| GET | `/api/v1/bookings/{bookingId}` | Booking detail with seats |

**Hold Seats Request (Phase 1 — Redis only):**

```json
{
  "seatIds": [101, 102, 103]
}
```

**Hold Seats Response:**

```json
{
  "showId": 1,
  "heldSeats": [101, 102, 103],
  "holdExpiresInSeconds": 600,
  "message": "Seats held for 10 minutes. Complete booking before expiry."
}
```

**Confirm Booking Request (Phase 2+3 — DB lock + booking + payment):**

```json
{
  "showId": 1,
  "seatIds": [101, 102, 103],
  "discountCode": "SUMMER20",
  "paymentMethod": "CREDIT_CARD"
}
```

**Booking Response:**

```json
{
  "bookingId": 1,
  "status": "CONFIRMED",
  "show": {
    "movieTitle": "Inception",
    "theater": "PVR Cinemas",
    "screen": "Screen 1",
    "startTime": "2026-06-20T14:00:00"
  },
  "seats": [
    { "row": "A", "col": 1, "type": "VIP", "price": 600.00 },
    { "row": "A", "col": 2, "type": "VIP", "price": 600.00 },
    { "row": "A", "col": 3, "type": "VIP", "price": 600.00 }
  ],
  "totalAmount": 1800.00,
  "discountCode": "SUMMER20",
  "discountAmount": 360.00,
  "finalAmount": 1440.00,
  "payment": {
    "transactionId": "txn_abc123",
    "method": "CREDIT_CARD",
    "status": "COMPLETED"
  },
  "bookingTime": "2026-06-20T13:52:00"
}
```

**Cancel Booking Response:**

```json
{
  "bookingId": 1,
  "status": "CANCELLED",
  "refundAmount": 1080.00,
  "refundPercentage": 75,
  "reason": "Cancelled 30 hours before show time (75% refund per policy)",
  "cancellationTime": "2026-06-19T08:00:00"
}
```

---

## 6. Core Flows

### 6.1 Phase 1 — Seat Selection (Soft Lock via Redis)

```
POST /api/v1/shows/{showId}/seats/hold { seatIds: [101, 102, 103] }

├── 1. Validate show exists and is in the future
├── 2. For each seatId, check:
│       ├── DB: ShowSeat.status must be AVAILABLE (not PENDING or BOOKED)
│       └── Redis: key lock:show:{showId}:seat:{seatId} must NOT exist
│           (or if it exists, must belong to current user — allow re-selection)
├── 3. If any seat unavailable → throw SeatUnavailableException
├── 4. Release any previously held seats by this user for this show (Redis DEL)
├── 5. For each seat, set Redis key:
│       └── SET lock:show:{showId}:seat:{seatId} {userId} EX 600 NX
│           ├── NX = set-if-not-exists (atomic)
│           ├── EX 600 = 10 minute TTL
│           └── If NX fails (race condition) → someone else got it first → throw SeatUnavailableException
├── 6. Log AuditLog (action=SEAT_SELECTED)
└── 7. Return hold confirmation with TTL
```

**No DB writes in this phase.** Entirely Redis.

---

### 6.2 Phase 2+3 — Booking Confirmation (Hard Lock + Payment + Permanent Write)

```
POST /api/v1/bookings { showId, seatIds, discountCode?, paymentMethod }

@Transactional
├── 1. Validate Redis soft locks exist for all seats AND belong to current user
│       └── If any lock missing/expired → throw HoldExpiredException
├── 2. Extend Redis TTL to 15 minutes (user is now in payment flow)
├── 3. SELECT show_seats FOR UPDATE WHERE id IN (seatIds) AND show_id = showId
│       └── Pessimistic DB lock acquired
├── 4. Validate each seat in DB:
│       └── Status must be AVAILABLE (not PENDING or BOOKED by someone else)
│       └── If not → throw SeatUnavailableException
├── 5. Update ShowSeat rows → status = PENDING
├── 6. Calculate pricing:
│       └── Sum of pre-calculated prices on ShowSeat rows
├── 7. Apply discount code (if provided):
│       ├── Validate: code exists, active, within validity window
│       ├── Validate: current_uses < max_uses
│       ├── Validate: totalAmount >= min_booking_amount
│       ├── Calculate discount (PERCENTAGE or FLAT, cap at max_discount_amount)
│       └── Increment current_uses atomically
├── 8. Create Booking entity (status = CONFIRMED)
├── 9. Process payment (simulated):
│       ├── Create Payment record (status = COMPLETED)
│       └── Generate transaction_id (UUID)
├── 10. Update ShowSeat rows → status = BOOKED, booking_id = newBooking.id
├── 11. Delete Redis lock keys (no longer needed)
├── 12. Publish BookingConfirmedEvent (async notification)
├── 13. Log AuditLog (action=BOOKING_CREATED, action=PAYMENT_MADE)
└── 14. Return booking response with payment details
```

---

### 6.3 Cancellation & Refund Flow

```
POST /api/v1/bookings/{bookingId}/cancel

@Transactional
├── 1. Load booking, validate:
│       ├── Belongs to current user
│       ├── Status is CONFIRMED
│       └── Show has not already started
├── 2. Determine refund policy name:
│       ├── Use show.refundPolicyName if set
│       └── Otherwise find rows where is_default = true
├── 3. Load all RefundPolicy rows with that name
├── 4. Calculate hours until show:
│       └── hours = ChronoUnit.HOURS.between(NOW(), show.startTime)
├── 5. Find matching row:
│       └── WHERE hours >= hours_before_show_min AND hours < hours_before_show_max
├── 6. Calculate refund:
│       └── refund_amount = booking.final_amount * (refund_percentage / 100)
├── 7. Update booking:
│       ├── status = CANCELLED
│       └── cancellation_time = NOW()
├── 8. Release ShowSeat rows:
│       ├── status = AVAILABLE
│       └── booking_id = NULL
├── 9. Update Payment:
│       ├── status = REFUNDED
│       ├── refund_amount = calculated amount
│       └── refund_time = NOW()
├── 10. If discount code was used → decrement current_uses
├── 11. Publish BookingCancelledEvent (async notification)
├── 12. Log AuditLog (action=BOOKING_CANCELLED)
└── 13. Return cancellation response with refund details
```

---

### 6.4 Concurrent Booking — Race Condition Handling

#### Scenario 1: Two users click same seat (Phase 1 — Redis)

```
User A and User B both click Seat A5 at the same time:

  T1: User A → Redis SET lock:show:123:seat:A5 userA EX 600 NX
      └── NX succeeds (key didn't exist) → User A holds seat

  T1: User B → Redis SET lock:show:123:seat:A5 userB EX 600 NX
      └── NX fails (key already exists) → SeatUnavailableException

  Result: Only User A gets the soft lock. Redis NX is atomic.
```

#### Scenario 2: Two users proceed to payment (Phase 2 — DB)

```
User A has Redis lock, User B's Redis lock expired but they still click "Pay":

  T1: User A → SELECT ... FOR UPDATE on seat A5
      └── Acquires DB row lock

  T1: User B → SELECT ... FOR UPDATE on seat A5
      └── BLOCKS — waiting for User A's lock

  T2: User A's transaction: status = PENDING → BOOKED, commits
      └── Lock released

  T3: User B's lock acquired, reads seat A5 → status is BOOKED
      └── Throws SeatUnavailableException

  Result: Only User A books. DB pessimistic lock is the last line of defense.
```

---

### 6.5 Seat Map — Merging Redis + DB State

```
GET /api/v1/shows/{showId}/seats

├── 1. Load all ShowSeat rows for the show from DB
├── 2. Load all Redis keys matching pattern lock:show:{showId}:seat:*
├── 3. For each ShowSeat, resolve display status:
│       ├── DB status == BOOKED → display "BOOKED"
│       ├── DB status == PENDING → display "HELD" (in payment flow)
│       ├── Redis key exists → display "HELD" (soft lock)
│       └── Otherwise → display "AVAILABLE"
└── 4. Return seat map with resolved statuses
```

---

## 7. Package Structure

```
src/main/java/com/moviebooking/
├── MovieBookingApplication.java
│
├── config/
│   ├── SecurityConfig.java           # Spring Security + JWT filter chain
│   ├── AsyncConfig.java              # @EnableAsync, thread pool config
│   ├── RedisConfig.java              # RedisTemplate, connection factory
│   ├── SchedulerConfig.java          # @EnableScheduling
│   ├── JpaAuditingConfig.java        # @EnableJpaAuditing for @CreatedDate
│   └── OpenApiConfig.java            # Swagger/OpenAPI config
│
├── entity/
│   ├── City.java
│   ├── Theater.java
│   ├── Screen.java
│   ├── Seat.java
│   ├── Movie.java
│   ├── Show.java
│   ├── ShowSeat.java
│   ├── PricingTier.java              # Flat table, grouped by name
│   ├── DiscountCode.java
│   ├── Booking.java
│   ├── Payment.java
│   ├── RefundPolicy.java            # Flat table, grouped by name
│   ├── User.java
│   ├── Notification.java
│   └── AuditLog.java
│
├── enums/
│   ├── SeatType.java                 # REGULAR, PREMIUM, VIP
│   ├── SeatStatus.java               # AVAILABLE, PENDING, BOOKED
│   ├── DayType.java                  # WEEKDAY, WEEKEND, HOLIDAY
│   ├── BookingStatus.java            # CONFIRMED, CANCELLED
│   ├── PaymentStatus.java            # PENDING, COMPLETED, FAILED, REFUNDED
│   ├── DiscountType.java             # PERCENTAGE, FLAT
│   ├── NotificationType.java         # BOOKING_CONFIRMATION, REMINDER, CANCELLATION
│   ├── NotificationChannel.java      # EMAIL, SMS
│   ├── NotificationStatus.java       # PENDING, SENT, FAILED
│   ├── AuditAction.java              # SEAT_SELECTED, BOOKING_CREATED, etc.
│   └── Role.java                     # ADMIN, CUSTOMER
│
├── repository/
│   ├── CityRepository.java
│   ├── TheaterRepository.java
│   ├── ScreenRepository.java
│   ├── SeatRepository.java
│   ├── MovieRepository.java
│   ├── ShowRepository.java
│   ├── ShowSeatRepository.java       # @Lock(PESSIMISTIC_WRITE) queries
│   ├── PricingTierRepository.java    # findByName()
│   ├── DiscountCodeRepository.java   # findByCode()
│   ├── BookingRepository.java
│   ├── PaymentRepository.java
│   ├── RefundPolicyRepository.java   # findByName(), findByIsDefaultTrue()
│   ├── UserRepository.java
│   ├── NotificationRepository.java
│   └── AuditLogRepository.java
│
├── dto/
│   ├── request/
│   │   ├── RegisterRequest.java
│   │   ├── LoginRequest.java
│   │   ├── CreateCityRequest.java
│   │   ├── CreateTheaterRequest.java
│   │   ├── CreateScreenRequest.java
│   │   ├── SeatLayoutConfig.java
│   │   ├── CreateMovieRequest.java
│   │   ├── CreateShowRequest.java
│   │   ├── CreatePricingTierRequest.java
│   │   ├── CreateDiscountCodeRequest.java
│   │   ├── CreateRefundPolicyRequest.java
│   │   ├── HoldSeatsRequest.java
│   │   └── BookingRequest.java
│   └── response/
│       ├── AuthResponse.java
│       ├── CityResponse.java
│       ├── TheaterResponse.java
│       ├── ScreenResponse.java
│       ├── MovieResponse.java
│       ├── ShowResponse.java
│       ├── SeatMapResponse.java
│       ├── SeatResponse.java
│       ├── HoldResponse.java
│       ├── BookingResponse.java
│       ├── PaymentResponse.java
│       ├── CancellationResponse.java
│       ├── PricingTierResponse.java
│       ├── DiscountCodeResponse.java
│       ├── RefundPolicyResponse.java
│       └── ApiErrorResponse.java
│
├── service/
│   ├── CityService.java
│   ├── TheaterService.java
│   ├── ScreenService.java
│   ├── MovieService.java
│   ├── ShowService.java
│   ├── SeatLockService.java          # Redis soft lock operations
│   ├── BookingService.java           # Core booking + cancellation (orchestrator)
│   ├── PricingService.java           # Price calculation (Strategy pattern)
│   ├── DiscountService.java          # Discount validation + application
│   ├── RefundService.java            # Refund calculation per policy
│   ├── PaymentService.java           # Payment processing (simulated)
│   ├── NotificationService.java      # Create + send notifications
│   ├── AuditLogService.java          # Async audit logging
│   └── UserService.java
│
├── controller/
│   ├── AuthController.java
│   ├── admin/
│   │   ├── AdminCityController.java
│   │   ├── AdminTheaterController.java
│   │   ├── AdminScreenController.java
│   │   ├── AdminMovieController.java
│   │   ├── AdminShowController.java
│   │   ├── AdminPricingTierController.java
│   │   ├── AdminDiscountCodeController.java
│   │   └── AdminRefundPolicyController.java
│   └── customer/
│       ├── CityBrowseController.java
│       ├── MovieBrowseController.java
│       ├── ShowBrowseController.java
│       ├── SeatController.java       # Hold seats + view seat map
│       └── BookingController.java    # Create booking, cancel, history
│
├── security/
│   ├── JwtTokenProvider.java         # Generate + validate JWT
│   ├── JwtAuthenticationFilter.java  # OncePerRequestFilter
│   ├── CustomUserDetails.java
│   └── CustomUserDetailsService.java
│
├── event/
│   ├── BookingConfirmedEvent.java
│   ├── BookingCancelledEvent.java
│   └── PaymentCompletedEvent.java
│
├── listener/
│   └── NotificationEventListener.java  # @Async @EventListener
│
├── scheduler/
│   └── ReminderScheduler.java          # @Scheduled every 30 min, sends show reminders
│
├── exception/
│   ├── GlobalExceptionHandler.java     # @RestControllerAdvice
│   ├── ResourceNotFoundException.java
│   ├── SeatUnavailableException.java
│   ├── HoldExpiredException.java
│   ├── InvalidDiscountCodeException.java
│   ├── BookingNotAllowedException.java
│   ├── PaymentFailedException.java
│   └── UnauthorizedException.java
│
└── mapper/
    ├── CityMapper.java
    ├── TheaterMapper.java
    ├── MovieMapper.java
    ├── ShowMapper.java
    ├── BookingMapper.java
    └── SeatMapper.java
```

**Key changes from original:**

- Added `RedisConfig.java`, `JpaAuditingConfig.java`
- Added `SeatLockService.java` (Redis operations, replaces `SeatHoldService`)
- Added `AuditLogService.java`, `AuditLogRepository.java`, `AuditLog.java`
- Removed `SeatHoldCleanupScheduler.java` (Redis TTL handles cleanup)
- Removed `BookingSeatRepository.java` (no BookingSeat entity)
- Repository methods use `findByName()` / `findByCode()` instead of only `findById()`

---

## 8. Security & RBAC

### JWT Authentication Flow

```
1. POST /api/v1/auth/register → creates user with CUSTOMER role, BCrypt password
2. POST /api/v1/auth/login → validates credentials → returns JWT
3. All subsequent requests include: Authorization: Bearer <token>
4. JwtAuthenticationFilter extracts token, validates, sets SecurityContext
```

### Role-Based Access Control

```java
http.authorizeHttpRequests(auth -> auth
    .requestMatchers("/api/v1/auth/**").permitAll()
    .requestMatchers("/swagger-ui/**", "/v3/api-docs/**").permitAll()
    .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
    .requestMatchers("/api/v1/bookings/**").hasRole("CUSTOMER")
    .requestMatchers(HttpMethod.GET, "/api/v1/cities/**", "/api/v1/movies/**", "/api/v1/shows/**").authenticated()
    .requestMatchers(HttpMethod.POST, "/api/v1/shows/*/seats/hold").hasRole("CUSTOMER")
    .anyRequest().authenticated()
);
```

### JWT Token Structure

```json
{
  "sub": "john@example.com",
  "userId": 1,
  "role": "CUSTOMER",
  "iat": 1718841600,
  "exp": 1718928000
}
```

---

## 9. Notifications

### Event-Driven Architecture

```
BookingService                    NotificationEventListener
     │                                     │
     ├── confirmBooking()                  │
     │   └── publishEvent(                 │
     │        BookingConfirmedEvent)  ────► │  @Async @EventListener
     │                                     ├── Create Notification (type=CONFIRMATION)
     │   return response ◄─ non-blocking   ├── Log notification content
     │                                     └── Mark as SENT
     │
     ├── cancelBooking()                   │
     │   └── publishEvent(                 │
     │        BookingCancelledEvent)  ────► │  @Async @EventListener
     │                                     ├── Create Notification (type=CANCELLATION)
     │                                     └── Log refund details
```

### Reminder Notifications

```
ReminderScheduler (@Scheduled, runs every 30 minutes)
├── Query: shows starting in next 2 hours with CONFIRMED bookings
├── Filter: bookings that haven't received a reminder yet
├── For each: create Notification (type=REMINDER) and simulate send
└── Mark as SENT
```

### Async Configuration

```java
@Configuration
@EnableAsync
public class AsyncConfig {
    @Bean("notificationExecutor")
    public Executor notificationExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("notification-");
        executor.initialize();
        return executor;
    }
}
```

---

## 10. Pricing & Discounts

### Price Calculation

```
When a Show is created:
1. Get all PricingTier rows where name = show.pricingTierName
   └── e.g., findByNameAndActiveTrue("Standard Pricing") → returns 9 rows
2. Determine day_type from show.startTime:
   ├── Saturday/Sunday → WEEKEND
   ├── Configured holiday dates → HOLIDAY
   └── Otherwise → WEEKDAY
3. For each Seat in the Screen:
   └── Find the PricingTier row matching (name + seat.seatType + dayType)
   └── Set ShowSeat.price = matchingRow.price
4. Prices are pre-calculated and stored on ShowSeat rows
```

### Discount Application

```
When booking with a discount code:
1. Validate: code exists, active, valid_from <= now <= valid_until
2. Validate: current_uses < max_uses (or max_uses is null)
3. Validate: totalAmount >= min_booking_amount (if set)
4. Calculate:
   ├── PERCENTAGE: discount = totalAmount * (value / 100)
   │   └── Cap: min(discount, max_discount_amount) if max_discount_amount set
   └── FLAT: discount = value
5. final_amount = total_amount - discount_amount
6. Increment current_uses atomically
```

---

## 11. Refund Policies

### Configurable Refund Rules

Each Show can have its own RefundPolicy (by name), or fall back to the system default.

```
Example: "Standard Refund Policy"
┌──────────────────────────────────┬─────────────┐
│ Time Before Show                 │ Refund %    │
├──────────────────────────────────┼─────────────┤
│ > 48 hours                       │ 100%        │
│ 24–48 hours                      │ 75%         │
│ 2–24 hours                       │ 50%         │
│ < 2 hours                        │ 0% (no ref) │
└──────────────────────────────────┴─────────────┘
```

### Refund Calculation Logic

```java
public BigDecimal calculateRefund(Booking booking, Show show) {
    // Determine which policy name to use
    String policyName = show.getRefundPolicyName() != null
        ? show.getRefundPolicyName()
        : refundPolicyRepository.findFirstByIsDefaultTrue()
            .orElseThrow(() -> new ResourceNotFoundException("No default refund policy"))
            .getName();

    // Get all rules for this policy (all rows with same name)
    List<RefundPolicy> rules = refundPolicyRepository.findByNameAndActiveTrue(policyName);

    long hoursBeforeShow = ChronoUnit.HOURS.between(LocalDateTime.now(), show.getStartTime());

    // Find matching rule by hours range
    RefundPolicy matchingRule = rules.stream()
        .filter(r -> hoursBeforeShow >= r.getHoursBeforeShowMin()
                  && hoursBeforeShow < r.getHoursBeforeShowMax())
        .findFirst()
        .orElseThrow(() -> new BookingNotAllowedException("No refund rule applies"));

    return booking.getFinalAmount()
        .multiply(matchingRule.getRefundPercentage())
        .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
}
```

---

## 12. Error Handling

### Global Exception Handler

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ResourceNotFoundException.class)       → 404 NOT_FOUND
    @ExceptionHandler(SeatUnavailableException.class)        → 409 CONFLICT
    @ExceptionHandler(HoldExpiredException.class)            → 410 GONE
    @ExceptionHandler(InvalidDiscountCodeException.class)    → 400 BAD_REQUEST
    @ExceptionHandler(BookingNotAllowedException.class)      → 422 UNPROCESSABLE_ENTITY
    @ExceptionHandler(PaymentFailedException.class)          → 402 PAYMENT_REQUIRED
    @ExceptionHandler(MethodArgumentNotValidException.class) → 400 BAD_REQUEST (field-level errors)
    @ExceptionHandler(AccessDeniedException.class)           → 403 FORBIDDEN
    @ExceptionHandler(Exception.class)                       → 500 INTERNAL_SERVER_ERROR
}
```

### Standard Error Response

```json
{
  "timestamp": "2026-06-20T14:00:00",
  "status": 409,
  "error": "Conflict",
  "message": "Seats [A-5, A-6] are no longer available",
  "path": "/api/v1/shows/1/seats/hold"
}
```

---

## 13. Testing Strategy

### Unit Tests

| Layer | What to test | Mocking |
|-------|-------------|---------|
| Service | Price calculation, refund calculation, discount logic | Mock repositories |
| Service | Discount validation edge cases (expired, exhausted, min amount) | Mock repositories |
| SeatLockService | Redis lock/unlock/extend operations | Mock RedisTemplate |
| Security | JWT generation, validation, expiry | None (utility class) |
| Mapper | Entity ↔ DTO conversion | None |

### Integration Tests (Testcontainers + PostgreSQL + Redis)

| Flow | What to test |
|------|-------------|
| Seat Hold | Phase 1: Redis soft lock → verify key exists with TTL |
| Booking | Phase 1 → Phase 2+3 → verify seats BOOKED, amounts correct |
| Concurrent Booking | Two threads try Redis NX on same seat → only one succeeds |
| Concurrent Payment | Two threads SELECT FOR UPDATE → only one books |
| Cancellation | Book → Cancel → verify refund amount per policy, seats released |
| Discount Codes | Apply valid/invalid/expired/exhausted/below-minimum codes |
| Hold Expiry | Hold seats → wait for Redis TTL → verify key gone, seat bookable |
| RBAC | Admin endpoints reject CUSTOMER role, vice versa |
| Seat Map | Verify merged Redis + DB state shows correct availability |

### Concurrency Test — Redis Phase

```java
@Test
void shouldPreventDoubleSoftLock() throws Exception {
    // 10 threads simultaneously try to Redis SET NX the same seat
    ExecutorService executor = Executors.newFixedThreadPool(10);
    CountDownLatch latch = new CountDownLatch(1);
    AtomicInteger successCount = new AtomicInteger(0);

    for (int i = 0; i < 10; i++) {
        final long userId = i;
        executor.submit(() -> {
            latch.await();
            Boolean locked = redisTemplate.opsForValue()
                .setIfAbsent("lock:show:1:seat:42", String.valueOf(userId),
                    Duration.ofSeconds(600));
            if (Boolean.TRUE.equals(locked)) {
                successCount.incrementAndGet();
            }
        });
    }
    latch.countDown();
    executor.awaitTermination(5, TimeUnit.SECONDS);

    assertThat(successCount.get()).isEqualTo(1);
}
```

### Concurrency Test — DB Phase

```java
@Test
void shouldPreventDoubleBookingAtDBLevel() throws Exception {
    // Given: Seat already soft-locked in Redis by user, proceed to payment
    // When: 10 threads simultaneously try SELECT FOR UPDATE + book
    ExecutorService executor = Executors.newFixedThreadPool(10);
    CountDownLatch latch = new CountDownLatch(1);
    AtomicInteger successCount = new AtomicInteger(0);
    AtomicInteger failureCount = new AtomicInteger(0);

    for (int i = 0; i < 10; i++) {
        executor.submit(() -> {
            latch.await();
            try {
                bookingService.confirmBooking(bookingRequest, userId);
                successCount.incrementAndGet();
            } catch (SeatUnavailableException e) {
                failureCount.incrementAndGet();
            }
        });
    }
    latch.countDown();
    executor.awaitTermination(10, TimeUnit.SECONDS);

    assertThat(successCount.get()).isEqualTo(1);
    assertThat(failureCount.get()).isEqualTo(9);
}
```

---

## 14. Design Patterns & Principles

### SOLID Principles Applied

| Principle | Where Applied |
|-----------|--------------|
| **Single Responsibility** | Each service has one job: `PricingService` calculates prices, `DiscountService` validates/applies discounts, `RefundService` calculates refunds. Controllers only handle HTTP, services handle business logic, repositories handle DB. |
| **Open/Closed** | `PricingService` uses Strategy pattern — add new pricing strategies without modifying existing code. Notification types extensible via new event classes. |
| **Liskov Substitution** | All custom exceptions extend appropriate base classes. Repository interfaces extend `JpaRepository` — interchangeable with any Spring Data implementation. |
| **Interface Segregation** | Repositories expose only needed query methods. DTOs are split into Request/Response — no god object. |
| **Dependency Inversion** | Services depend on repository interfaces, not implementations. `BookingService` depends on `PricingService` interface, not concrete calculation logic. |

### Design Patterns Used

| Pattern | Where | Why |
|---------|-------|-----|
| **Strategy** | `PricingService` — different pricing calculation strategies per seat type / day type | New pricing logic without modifying existing code |
| **Observer** | `ApplicationEventPublisher` + `@EventListener` for notifications | Decouple booking from notification (booking doesn't know/care about notification) |
| **Builder** | Request/Response DTOs with builder pattern (Lombok `@Builder`) | Clean object construction, especially for complex responses |
| **Repository** | Spring Data JPA repositories | Abstract data access, hide query complexity |
| **Template Method** | Base service class with common CRUD operations (optional) | Reduce boilerplate across admin CRUD services |
| **Factory** | `NotificationFactory` — creates appropriate notification based on event type | Centralize notification creation logic |
| **Facade** | `BookingService` orchestrates `SeatLockService`, `PricingService`, `DiscountService`, `PaymentService` | Single entry point for complex multi-step booking flow |

### Code Quality Conventions

- **DTOs everywhere** — never expose JPA entities in API responses
- **Repository for all DB calls** — no raw JDBC or EntityManager in services
- **Validate all input** — Jakarta `@Valid` on request DTOs, custom validators where needed
- **Constructor injection** — `@RequiredArgsConstructor` (Lombok), no field injection
- **Consistent error responses** — `GlobalExceptionHandler` returns uniform `ApiErrorResponse`
- **Reusable code** — common operations extracted to utility/helper methods
- **Meaningful names** — classes, methods, and variables self-document intent
- **Logging** — structured logging at service boundaries (INFO for business events, ERROR for failures)

---

## 15. AI Tool Configuration

### 15.1 CLAUDE.md (Root — always loaded)

Contains:

- Project overview and architecture
- Tech stack: Spring Boot 3.x, PostgreSQL, Redis, JWT
- Build/run/test commands: `mvn clean install`, `mvn spring-boot:run`, `mvn test`
- **Non-negotiable patterns:**
  - Follow SOLID principles
  - Use design patterns where applicable
  - Reusable code with proper syntax
  - Always use DTOs — never expose entities in responses
  - Repository pattern for all DB calls
  - Validate all input with Jakarta `@Valid`
  - `@Transactional` boundaries on service methods
  - Constructor injection only (`@RequiredArgsConstructor`)
  - Custom exceptions, no generic `RuntimeException`
  - Consistent error responses via `GlobalExceptionHandler`
- Key architecture decisions: Redis two-phase locking, pessimistic DB locking at payment only, `READ_COMMITTED` isolation
- Entity relationships summary
- Redis key patterns

### 15.2 AGENTS.md (Root — for Copilot agent mode)

Contains: pointers to project conventions, API design patterns, testing patterns, entity relationships. Auto-loaded when using GitHub Copilot in agent mode.

### 15.3 `.claude/rules/` (Auto-triggered by file patterns)

| Rule File | Trigger Pattern | What It Enforces |
|-----------|----------------|-----------------|
| `controller-patterns.md` | `**/*Controller.java` | Return `ResponseEntity<>`, use `@Valid` on request bodies, no business logic in controllers, constructor injection, `/api/v1/` prefix, proper HTTP status codes |
| `repository-patterns.md` | `**/*Repository.java` | Use `@Lock(PESSIMISTIC_WRITE)` for seat queries, `@Modifying` + `@Transactional` for updates, avoid N+1 with `@EntityGraph`, `findByName()`/`findByCode()` for admin lookups |
| `service-patterns.md` | `**/*Service.java` | `@Transactional` on write methods, publish events via `ApplicationEventPublisher`, throw custom exceptions, follow SOLID, use constructor injection |
| `entity-patterns.md` | `**/*.java` in `entity/` | `@CreatedDate`/`@LastModifiedDate` for auditing, `@Enumerated(EnumType.STRING)` for enums, `@Column(nullable = false)` where needed, `active` field for soft deletes |
| `test-patterns.md` | `**/*Test.java` | JUnit 5 + `@ExtendWith(MockitoExtension)` for unit, `@SpringBootTest` + Testcontainers (PostgreSQL + Redis) for integration, meaningful test names, AAA pattern |
| `dto-patterns.md` | `**/*Request.java`, `**/*Response.java` | Jakarta validation annotations on requests, use `@Builder` (Lombok), records for simple responses, no business logic in DTOs |

### 15.4 `.claude/skills/` (Custom — on-demand)

#### `booking-flow-debug/SKILL.md`

**Activates on:** debugging seat holds, concurrency issues, double-booking, race conditions, Redis lock problems.

**Contains:** Step-by-step debugging guide for the two-phase booking pipeline — check Redis keys (`redis-cli KEYS lock:show:*`), verify ShowSeat DB status, inspect lock acquisition logs, check TTL (`redis-cli TTL lock:show:X:seat:Y`), trace the full Phase 1 → Phase 2 → Phase 3 flow.

#### `api-test-generator/SKILL.md`

**Activates on:** writing integration tests, testing endpoints, controller tests.

**Contains:** Template for generating complete controller integration tests with MockMvc, JWT auth setup, Testcontainers (PostgreSQL + Redis), test data builders, assertion patterns, @Sql for data setup.

#### `seat-concurrency-test/SKILL.md`

**Activates on:** testing concurrent booking, race condition tests, thread safety.

**Contains:** Templates for multi-threaded tests:
- Redis NX concurrency test (CountDownLatch pattern)
- DB pessimistic lock concurrency test
- End-to-end Phase 1 → Phase 2 race condition test

#### `redis-lock-debug/SKILL.md`

**Activates on:** Redis connection issues, TTL problems, key expiry debugging, lock not releasing.

**Contains:** Redis CLI commands for debugging (`KEYS`, `TTL`, `GET`, `MONITOR`), Spring Data Redis troubleshooting, connection pool diagnostics, Testcontainers Redis setup.

#### `data-seeder/SKILL.md`

**Activates on:** seed data, test data, sample data, demo data, initial setup.

**Contains:** Template for generating `CommandLineRunner` or `data.sql` with realistic seed data — cities, theaters, screens with seat layouts, movies, shows, pricing tiers, refund policies, admin user, sample customers.

#### `performance-load-test/SKILL.md`

**Activates on:** load testing, stress testing, performance testing, benchmarking booking.

**Contains:** Template for writing load tests simulating concurrent seat selection and booking — multiple users, same show, same seats. Measures throughput, latency, and verifies no double-allocation under load.

### 15.5 Built-in Skills Used During Development

| Skill | When Used | Purpose |
|-------|-----------|---------|
| `/init` | Project start | Bootstrap CLAUDE.md with auto-detected conventions |
| `/code-review` | After implementing booking concurrency, payment, refund | Review for correctness bugs, race conditions, SOLID violations |
| `/security-review` | After implementing auth + JWT + payment endpoints | Audit for OWASP vulnerabilities, injection, broken auth |
| `/verify` | After implementing seat locking | Confirm double-booking prevention works end-to-end |
| `/deep-research` | Design phase | Research Redis locking patterns, Testcontainers setup, Spring Data Redis best practices |
| `/simplify` | After feature completion | Clean up code for reuse, efficiency, reduce duplication |
| `/review` | Before PR merge | Full pull request review |

---

## 16. Assumptions

1. **Single JVM deployment** — Redis handles distributed-safe locking via NX; no distributed DB locking needed (assignment says no microservices)
2. **Redis is required infrastructure** — runs via Docker (`docker run -d --name movie-redis -p 6379:6379 redis:7-alpine`) or local install
3. **Payment is simulated** — no real payment gateway; Payment record created and marked COMPLETED immediately
4. **Notifications are logged** — no real email/SMS provider; Notification records created and logged (actual sending simulated)
5. **One admin user is seeded** — via `data.sql` or `CommandLineRunner` at startup
6. **Show creation auto-generates ShowSeats** — bulk insert of one ShowSeat per Seat in the Screen
7. **Prices are pre-calculated at show creation** — stored on ShowSeat, not computed at booking time. If pricing tier changes, existing shows keep old prices
8. **Discount codes are global** — not per-movie or per-theater
9. **Hold duration is configurable** — default 10 min (soft lock), 15 min (hard lock), set via `application.yml`
10. **Seats are not selectable by gap rules** — users can pick any available seats (no "leave no single seat gap" logic)
11. **Shows cannot overlap on the same screen** — validated at creation, including buffer for cleanup between shows
12. **Soft deletes via `active` flag** — on City, Theater, Screen, Movie, Show, PricingTier, DiscountCode, RefundPolicy
13. **Admin lookups by name/code** — PricingTier by name, DiscountCode by code, RefundPolicy by name (admin-friendly, no need to look up IDs)
14. **Time zone: server default** — all times in server's local time zone (no multi-timezone support)
15. **Holidays are manually configured** — admin sets `DayType.HOLIDAY` pricing rules; no automatic holiday calendar
16. **Maximum seats per booking** — configurable limit (default 10) to prevent bulk hoarding
17. **Reminder scheduler runs every 30 minutes** — checks for shows starting within 2 hours
18. **Audit log is write-only** — no admin API to query audit logs (can be added later for analytics dashboard)
