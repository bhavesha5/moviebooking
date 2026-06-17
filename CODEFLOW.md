# Movie Ticket Booking System — Code Flow & Architecture Document

## Table of Contents
1. [Project Overview](#1-project-overview)
2. [Tech Stack](#2-tech-stack)
3. [Package Structure](#3-package-structure)
4. [Entity Model & Relationships](#4-entity-model--relationships)
5. [API Endpoints](#5-api-endpoints)
6. [Core Flows](#6-core-flows)
7. [Two-Phase Seat Locking](#7-two-phase-seat-locking)
8. [Pricing Engine](#8-pricing-engine)
9. [Discount System](#9-discount-system)
10. [Refund Policy Engine](#10-refund-policy-engine)
11. [Security & Authentication](#11-security--authentication)
12. [Event-Driven Notifications](#12-event-driven-notifications)
13. [Error Handling](#13-error-handling)
14. [Design Patterns Used](#14-design-patterns-used)
15. [Test Strategy](#15-test-strategy)
16. [Configuration](#16-configuration)
17. [AI Tool Configuration](#17-ai-tool-configuration)

---

## 1. Project Overview

A Spring Boot 3.x REST API for movie ticket booking featuring:
- Two-phase seat locking (Redis soft lock → DB pessimistic lock)
- Multiple pricing tiers (seat type × day type)
- Discount codes (percentage/flat)
- Configurable refund policies (time-based brackets)
- Async notifications via Spring Events
- RBAC (Admin / Customer roles) with JWT authentication
- Audit logging for all business actions

---

## 2. Tech Stack

| Layer | Technology |
|-------|-----------|
| Framework | Spring Boot 3.3.5, Java 17 |
| Persistence | Spring Data JPA, PostgreSQL |
| Caching/Locking | Redis (Lettuce driver) |
| Security | Spring Security + JWT (jjwt 0.12.6) |
| Validation | Jakarta Bean Validation |
| API Docs | SpringDoc OpenAPI / Swagger UI |
| Code Gen | Lombok |
| Testing | JUnit 5, Mockito, Testcontainers (PostgreSQL + Redis), AssertJ |
| Build | Maven |

---

## 3. Package Structure

```
src/main/java/com/moviebooking/
├── MovieBookingApplication.java          # Entry point
├── config/                               # Spring configurations
│   ├── SecurityConfig.java               #   URL-based RBAC, JWT filter registration
│   ├── RedisConfig.java                  #   RedisTemplate with String serializers
│   ├── AsyncConfig.java                  #   Thread pool for async notifications
│   ├── SchedulerConfig.java              #   @EnableScheduling
│   ├── JpaAuditingConfig.java            #   @EnableJpaAuditing
│   └── OpenApiConfig.java                #   Swagger metadata
├── controller/
│   ├── AuthController.java               # POST /api/v1/auth/register, /login
│   ├── admin/                            # All under /api/v1/admin/**
│   │   ├── AdminCityController.java
│   │   ├── AdminTheaterController.java
│   │   ├── AdminScreenController.java
│   │   ├── AdminMovieController.java
│   │   ├── AdminShowController.java
│   │   ├── AdminPricingTierController.java
│   │   ├── AdminDiscountCodeController.java
│   │   └── AdminRefundPolicyController.java
│   └── customer/                         # Customer-facing endpoints
│       ├── CityBrowseController.java     #   Browse cities, movies, shows
│       ├── MovieBrowseController.java    #   Search movies
│       ├── ShowBrowseController.java     #   View seat map
│       ├── SeatController.java           #   Hold seats
│       └── BookingController.java        #   Confirm, cancel, history
├── service/                              # Business logic
│   ├── BookingService.java               #   Orchestrator (Facade pattern)
│   ├── SeatLockService.java              #   Redis seat lock operations
│   ├── SeatMapService.java               #   Merges Redis + DB seat status
│   ├── ShowService.java                  #   Show CRUD + ShowSeat creation
│   ├── PricingService.java               #   Pricing tier management
│   ├── DiscountService.java              #   Discount code validation & application
│   ├── RefundService.java                #   Refund calculation by time brackets
│   ├── PaymentService.java               #   Payment processing & refunds
│   ├── NotificationService.java          #   Notification record creation
│   ├── AuditLogService.java              #   Async audit trail
│   ├── UserService.java                  #   Registration
│   ├── CityService.java                  #   City CRUD
│   ├── TheaterService.java               #   Theater CRUD
│   ├── ScreenService.java                #   Screen + seat generation
│   └── MovieService.java                 #   Movie CRUD
├── repository/                           # Spring Data JPA repositories (15 files)
├── entity/                               # JPA entities (15 files)
├── dto/
│   ├── request/                          # 15 request DTOs with validation
│   └── response/                         # 18 response DTOs
├── enums/                                # 12 enum types
├── exception/                            # 6 custom exceptions + GlobalExceptionHandler
├── event/                                # 3 Spring ApplicationEvents
├── listener/                             # NotificationEventListener (@Async)
├── scheduler/                            # ReminderScheduler (@Scheduled)
└── security/                             # JWT auth (4 files)
```

**Total: 100+ Java source files**

---

## 4. Entity Model & Relationships

```
City ──(1:N)──> Theater ──(1:N)──> Screen ──(1:N)──> Seat (template)
                                      │                   │
                                      │                   │
                                 Show (N:1 Movie)         │
                                   │                      │
                              (1:N) ShowSeat (N:1 Seat) ──┘
                                   │
                              (N:1) Booking
                                   │
                     ┌─────────────┼─────────────┐
                     │             │             │
                (N:1) User   (N:1) Show   (N:1) DiscountCode
                     │
               Payment (1:1 Booking)
               Notification (N:1 User, N:1 Booking)
```

### Key Design Decisions

| Decision | Rationale |
|----------|-----------|
| **Seat vs ShowSeat** | `Seat` = physical template (row/col/type), `ShowSeat` = per-show instance (status/price/booking_id). Avoids recreating seat layouts for every show. |
| **No BookingSeat table** | `ShowSeat.booking_id` FK replaces a join table. Query `findByBookingId()` gets seats for a booking. |
| **PricingTier/RefundPolicy by name** | Show references these by `String name`, not FK. Flat tables grouped by name field. No parent-child JPA relationships. |
| **No HELD status in DB** | Seat holds live only in Redis (TTL auto-expires). DB only has AVAILABLE → PENDING → BOOKED. |
| **Soft deletes** | All major entities use `active` boolean field, not physical DELETE. |
| **AuditLog standalone** | Uses plain `userId Long`, not a JPA relationship — decoupled from entity graph. |

---

## 5. API Endpoints

### Authentication (Public)
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST | `/api/v1/auth/register` | Register new user (returns JWT) |
| POST | `/api/v1/auth/login` | Login (returns JWT) |

### Admin Endpoints (ADMIN role required)
| Method | Endpoint | Description |
|--------|----------|-------------|
| POST/GET/PUT/DELETE | `/api/v1/admin/cities/**` | City CRUD |
| POST/GET/PUT/DELETE | `/api/v1/admin/theaters/**` | Theater CRUD (filter by cityId) |
| POST/GET/DELETE | `/api/v1/admin/theaters/{id}/screens/**` | Screen CRUD with seat layout |
| POST/GET/PUT/DELETE | `/api/v1/admin/movies/**` | Movie CRUD + search |
| POST/GET/DELETE | `/api/v1/admin/shows/**` | Show CRUD (filter by screenId, date) |
| POST/GET/PUT/DELETE | `/api/v1/admin/pricing-tiers/**` | Pricing tier by name |
| POST/GET/PUT/DELETE | `/api/v1/admin/discount-codes/**` | Discount code by code |
| POST/GET/PUT/DELETE | `/api/v1/admin/refund-policies/**` | Refund policy by name |

### Customer Endpoints (CUSTOMER role required for booking; authenticated for browsing)
| Method | Endpoint | Description |
|--------|----------|-------------|
| GET | `/api/v1/cities` | Browse cities |
| GET | `/api/v1/cities/{id}/movies` | Movies showing in a city |
| GET | `/api/v1/cities/{id}/movies/{id}/shows` | Shows for movie in city |
| GET | `/api/v1/movies/search?title=` | Search movies |
| GET | `/api/v1/shows/{id}/seats` | View seat map |
| POST | `/api/v1/shows/{id}/seats/hold` | Hold seats (Phase 1) |
| POST | `/api/v1/bookings` | Confirm booking (Phase 2+3) |
| POST | `/api/v1/bookings/{id}/cancel` | Cancel booking |
| GET | `/api/v1/bookings` | Booking history |
| GET | `/api/v1/bookings/{id}` | Booking details |

---

## 6. Core Flows

### 6.1 Customer Browse Flow

```
Customer → GET /cities
        → GET /cities/{cityId}/movies
        → GET /cities/{cityId}/movies/{movieId}/shows?date=2026-06-20
        → GET /shows/{showId}/seats         ← SeatMapService merges Redis + DB status
```

**SeatMapService.getSeatMap()** logic:
1. Load all `ShowSeat` rows for the show from DB
2. Query Redis for all locks on this show (`KEYS lock:show:{showId}:seat:*`)
3. For each seat: if DB status is BOOKED/PENDING → "BOOKED"; else if Redis lock exists → "HELD"; else → "AVAILABLE"
4. Return `SeatMapResponse` with merged seat statuses

### 6.2 Booking Flow (see Section 7 for details)

```
Customer → POST /shows/{showId}/seats/hold     ← Phase 1: Redis soft lock
        → POST /bookings                       ← Phase 2: DB pessimistic lock + Phase 3: BOOKED
```

### 6.3 Cancellation Flow

```
Customer → POST /bookings/{id}/cancel
        → BookingService.cancelBooking()
           1. Verify ownership + CONFIRMED status
           2. RefundService.calculateRefund() using time-based policy
           3. Set ShowSeat status → AVAILABLE, clear booking_id
           4. PaymentService.processRefund()
           5. If discount was used, decrement DiscountCode.currentUses
           6. Set Booking.status → CANCELLED
           7. Publish BookingCancelledEvent → async notification
           8. AuditLogService.log(BOOKING_CANCELLED)
```

### 6.4 Admin CRUD Flow

```
Admin → POST /api/v1/admin/cities      → CityService.createCity()
     → POST /api/v1/admin/theaters     → TheaterService.createTheater()
     → POST /api/v1/admin/.../screens  → ScreenService.createScreen()  ← auto-generates Seat rows
     → POST /api/v1/admin/movies       → MovieService.createMovie()
     → POST /api/v1/admin/shows        → ShowService.createShow()     ← auto-generates ShowSeat rows with pricing
```

**Screen creation with seat auto-generation:**
```
CreateScreenRequest {
    name: "Screen 1",
    totalRows: 5,
    totalColumns: 10,
    seatLayout: [
        { rowStart: "A", rowEnd: "B", seatType: "REGULAR" },
        { rowStart: "C", rowEnd: "D", seatType: "PREMIUM" },
        { rowStart: "E", rowEnd: "E", seatType: "VIP" }
    ]
}
→ ScreenService generates 50 Seat entities (rows A-E × cols 1-10)
```

**Show creation with ShowSeat auto-generation:**
```
CreateShowRequest { movieId, screenId, startTime, pricingTierName, refundPolicyName }
→ ShowService:
   1. Validate no overlapping shows on same screen
   2. Calculate endTime = startTime + movie.durationMinutes
   3. Determine dayType (WEEKDAY/WEEKEND) from startTime
   4. For each Seat on the screen:
      - Look up price from PricingTier (by tierName + seatType + dayType)
      - Create ShowSeat (status=AVAILABLE, price=looked-up price)
```

---

## 7. Two-Phase Seat Locking

This is the core concurrency mechanism. It ensures no two users can book the same seat.

### Phase 1: Soft Lock (Redis)

**Trigger:** `POST /shows/{showId}/seats/hold`
**Handler:** `BookingService.holdSeats(showId, seatIds, userId)`

```
                    ┌─────────────────────────────┐
                    │   BookingService.holdSeats() │
                    └──────────────┬──────────────┘
                                   │
                    ┌──────────────▼──────────────┐
                    │  Validate: show active,      │
                    │  not started, seats exist     │
                    └──────────────┬──────────────┘
                                   │
              ┌────────────────────▼────────────────────┐
              │  For each seatId:                       │
              │    Check DB: ShowSeat.status == AVAILABLE│
              │    Redis: SET NX lock:show:{showId}     │
              │           :seat:{seatId} → userId       │
              │           EX 600 (10 min TTL)           │
              │    If SET NX fails → rollback all       │
              │       acquired locks + throw            │
              │       SeatUnavailableException          │
              └────────────────────┬────────────────────┘
                                   │
                    ┌──────────────▼──────────────┐
                    │  Return HoldResponse:        │
                    │  { showId, heldSeats,         │
                    │    holdExpiresInSeconds: 600 }│
                    └─────────────────────────────┘
```

**Redis key:** `lock:show:{showId}:seat:{seatId}` → value: `userId` → TTL: 600s

### Phase 2: Hard Lock (DB Pessimistic Lock)

**Trigger:** `POST /bookings`
**Handler:** `BookingService.confirmBooking(showId, seatIds, discountCode, paymentMethod, userId)`

```
                    ┌──────────────────────────────────┐
                    │  BookingService.confirmBooking()   │
                    └───────────────┬──────────────────┘
                                    │
                    ┌───────────────▼──────────────────┐
                    │  Step 1: Validate Redis locks     │
                    │  For each seat:                   │
                    │    seatLockService.isLockedByUser()│
                    │    If not → throw HoldExpired     │
                    └───────────────┬──────────────────┘
                                    │
                    ┌───────────────▼──────────────────┐
                    │  Step 2: Extend Redis TTL         │
                    │  seatLockService.extendLock()     │
                    │  New TTL: 900s (hard lock)        │
                    └───────────────┬──────────────────┘
                                    │
                    ┌───────────────▼──────────────────┐
                    │  Step 3: DB Pessimistic Lock      │
                    │  SELECT ... FOR UPDATE            │
                    │  showSeatRepo                     │
                    │    .findByShowIdAndSeatIdIn       │
                    │    ForUpdate()                    │
                    │  Verify all status == AVAILABLE   │
                    └───────────────┬──────────────────┘
                                    │
                    ┌───────────────▼──────────────────┐
                    │  Step 4: Set status → PENDING     │
                    │  Assign booking_id to ShowSeats   │
                    └───────────────┬──────────────────┘
                                    │
                    ┌───────────────▼──────────────────┐
                    │  Step 5: Apply discount (optional)│
                    │  discountService                  │
                    │    .validateAndApplyDiscount()    │
                    └───────────────┬──────────────────┘
                                    │
                    ┌───────────────▼──────────────────┐
                    │  Step 6: Create Booking entity    │
                    │  (status = CONFIRMED)             │
                    └───────────────┬──────────────────┘
                                    │
                    ┌───────────────▼──────────────────┐
                    │  Step 7: Process payment          │
                    │  paymentService.processPayment()  │
                    └───────────────┬──────────────────┘
                                    │
                    ┌───────────────▼──────────────────┐
                    │  Step 8: Set status → BOOKED      │
                    │  Release Redis locks              │
                    │  Publish BookingConfirmedEvent     │
                    │  Log audit: BOOKING_CREATED        │
                    └──────────────────────────────────┘
```

### Why Two Phases?

| Concern | Solution |
|---------|----------|
| **Browsing contention** | Redis soft lock (Phase 1) is lightweight — no DB writes during seat selection |
| **Payment race condition** | DB `SELECT FOR UPDATE` (Phase 2) ensures only one transaction can modify the same seats |
| **Abandoned holds** | Redis TTL auto-expires — no need for a cleanup scheduler |
| **Crash recovery** | If app crashes between Redis lock and DB write, Redis TTL expires and seat becomes available again |

---

## 8. Pricing Engine

**Model:** Flat `pricing_tiers` table with unique constraint on `(name, seat_type, day_type)`

```
┌──────────────────────────────────────────────────────┐
│ pricing_tiers table                                   │
├──────────┬───────────┬───────────┬──────────┬────────┤
│ name     │ seat_type │ day_type  │ price    │ active │
├──────────┼───────────┼───────────┼──────────┼────────┤
│ Standard │ REGULAR   │ WEEKDAY   │ 200.00   │ true   │
│ Standard │ REGULAR   │ WEEKEND   │ 250.00   │ true   │
│ Standard │ PREMIUM   │ WEEKDAY   │ 350.00   │ true   │
│ Standard │ PREMIUM   │ WEEKEND   │ 400.00   │ true   │
│ Standard │ VIP       │ WEEKDAY   │ 500.00   │ true   │
│ Standard │ VIP       │ WEEKEND   │ 600.00   │ true   │
│ Premium  │ REGULAR   │ WEEKDAY   │ 300.00   │ true   │
│ ...      │ ...       │ ...       │ ...      │ ...    │
└──────────┴───────────┴───────────┴──────────┴────────┘
```

**Price resolution during show creation:**
```
ShowService.createShow() →
  for each Seat on the Screen:
    DayType dayType = isWeekend(startTime) ? WEEKEND : WEEKDAY
    BigDecimal price = pricingService.findPrice(pricingTierName, seat.getSeatType(), dayType)
    new ShowSeat(show, seat, AVAILABLE, price)
```

---

## 9. Discount System

**DiscountService.validateAndApplyDiscount(code, totalAmount):**

```
Validation checks (in order):
  1. Code exists and is active
  2. Current date is within validFrom — validUntil window
  3. currentUses < maxUses (if maxUses is set)
  4. totalAmount >= minBookingAmount (if set)

Calculation:
  PERCENTAGE → discountAmount = totalAmount × (discountValue / 100)
               capped at maxDiscountAmount (if set)
  FLAT       → discountAmount = discountValue
               capped at maxDiscountAmount (if set)

Side effect: discountCode.currentUses++ (decremented on cancellation)
```

---

## 10. Refund Policy Engine

**Model:** Flat `refund_policies` table grouped by name with time brackets

```
┌────────────────────────────────────────────────────────────────────┐
│ refund_policies table                                              │
├──────────┬───────────┬──────────────────┬──────────────────┬──────┤
│ name     │ is_default│ hours_before_min │ hours_before_max │ %    │
├──────────┼───────────┼──────────────────┼──────────────────┼──────┤
│ Standard │ true      │ 48               │ 999              │ 100  │
│ Standard │ true      │ 24               │ 48               │ 75   │
│ Standard │ true      │ 2                │ 24               │ 50   │
│ Standard │ true      │ 0                │ 2                │ 0    │
└──────────┴───────────┴──────────────────┴──────────────────┴──────┘
```

**RefundService.calculateRefund(booking, show):**
```
1. hoursBeforeShow = ChronoUnit.HOURS.between(now, show.startTime)
2. Load refund policy by show.refundPolicyName (or default if null)
3. Find the row where hoursBeforeShowMin <= hoursBeforeShow < hoursBeforeShowMax
4. refundAmount = booking.finalAmount × (refundPercentage / 100)
```

---

## 11. Security & Authentication

### JWT Flow

```
Register/Login → JwtTokenProvider.generateToken(userId, email, role)
              → Returns JWT with claims: { sub: email, userId: Long, role: String }
              → Client stores token

Every request → Authorization: Bearer <token>
             → JwtAuthenticationFilter (OncePerRequestFilter)
               1. Extract token from header
               2. Validate signature + expiry
               3. Load UserDetails by email
               4. Set SecurityContextHolder
             → Controller receives @AuthenticationPrincipal CustomUserDetails
```

### RBAC Rules (SecurityConfig.java)

```
/api/v1/auth/**              → permitAll (public)
/swagger-ui/**, /v3/api-docs → permitAll (public)
/api/v1/admin/**             → hasRole("ADMIN")
POST /api/v1/shows/*/seats/hold → hasRole("CUSTOMER")
POST /api/v1/bookings/**     → hasRole("CUSTOMER")
GET  /api/v1/bookings/**     → hasRole("CUSTOMER")
GET  /api/v1/cities/**       → authenticated
GET  /api/v1/movies/**       → authenticated
GET  /api/v1/shows/**        → authenticated
anyRequest                   → authenticated
```

---

## 12. Event-Driven Notifications

```
BookingService.confirmBooking()
    │
    ├── eventPublisher.publishEvent(new BookingConfirmedEvent(booking))
    │                                          │
    │                          ┌───────────────▼────────────────┐
    │                          │ NotificationEventListener      │
    │                          │ @Async("notificationExecutor") │
    │                          │ @EventListener                 │
    │                          │                                │
    │                          │ → notificationService          │
    │                          │     .createNotification(...)   │
    │                          └────────────────────────────────┘
    │
BookingService.cancelBooking()
    │
    └── eventPublisher.publishEvent(new BookingCancelledEvent(booking, refundAmount))
                                               │
                               ┌───────────────▼────────────────┐
                               │ Same listener, same async pool │
                               └────────────────────────────────┘

ReminderScheduler (@Scheduled every 30 min)
    │
    └── Find bookings with show starting within 2 hours
        → Skip if REMINDER notification already exists
        → notificationService.createNotification(REMINDER)
```

**Thread pool:** `notificationExecutor` — core: 2, max: 5, queue: 100

---

## 13. Error Handling

### Custom Exceptions → HTTP Status Mapping

| Exception | HTTP Status | When |
|-----------|-------------|------|
| `ResourceNotFoundException` | 404 NOT_FOUND | Entity not found by ID/name |
| `SeatUnavailableException` | 409 CONFLICT | Seat already locked/booked |
| `HoldExpiredException` | 410 GONE | Redis lock expired before confirm |
| `InvalidDiscountCodeException` | 400 BAD_REQUEST | Invalid/expired/maxed discount code |
| `BookingNotAllowedException` | 422 UNPROCESSABLE | Not owner, show started, already cancelled |
| `PaymentFailedException` | 402 PAYMENT_REQUIRED | Payment processing failed |
| `MethodArgumentNotValidException` | 400 BAD_REQUEST | Jakarta validation failure |
| `AccessDeniedException` | 403 FORBIDDEN | Wrong role for endpoint |
| `Exception` (catch-all) | 500 INTERNAL_SERVER_ERROR | Unexpected errors |

### Error Response Format
```json
{
    "timestamp": "2026-06-16T10:30:00",
    "status": 409,
    "error": "Conflict",
    "message": "Seat 42 is already locked by another user",
    "path": "/api/v1/shows/1/seats/hold"
}
```

---

## 14. Design Patterns Used

| Pattern | Where | Why |
|---------|-------|-----|
| **Facade** | `BookingService` | Orchestrates SeatLockService, ShowService, DiscountService, PaymentService, RefundService into a single booking flow |
| **Strategy** | `PricingService` | Different pricing rules per seat type × day type |
| **Observer** | `ApplicationEventPublisher` + `@EventListener` | Decoupled notification system — booking doesn't wait for notifications |
| **Repository** | All 15 `*Repository` interfaces | Abstraction over JPA/DB access |
| **Builder** | All DTOs and entities via Lombok `@Builder` | Clean object construction |
| **Template Method** | `BaseIntegrationTest` | Shared Testcontainers setup for all integration tests |
| **Factory** | `ScreenService.createScreen()` | Generates seat layout from configuration |

---

## 15. Test Strategy

### File Overview

| File | Type | Tests | Coverage |
|------|------|-------|----------|
| `BookingServiceTest.java` | Unit | 31 | holdSeats, confirmBooking, cancelBooking, getBookingById, getBookingHistory |
| `SeatLockServiceTest.java` | Unit | 30 | All Redis lock/unlock operations, TTL, key patterns |
| `ShowServiceTest.java` | Unit | 7 | CRUD, overlap detection, seat pricing, soft delete |
| `DiscountServiceTest.java` | Unit | 7 | Percentage/flat discounts, all validation rules |
| `RefundServiceTest.java` | Unit | 6 | Time-bracket refund calculation, default policy |
| `BookingFlowIntegrationTest.java` | Integration | 3 | End-to-end: seat map → hold → confirm → history → cancel |
| `AuthControllerIntegrationTest.java` | Integration | 4 | Register, login, validation, wrong password |
| `AdminCrudIntegrationTest.java` | Integration | 4 | City/Theater/Movie CRUD, 404 handling |
| `SeatConcurrencyIntegrationTest.java` | Integration | 3 | 10-thread race condition, multi-seat, cross-user |

**Total: ~95 test scenarios**

### Unit Tests (Mockito)

```java
@ExtendWith(MockitoExtension.class)
class BookingServiceTest {
    @Mock ShowSeatRepository showSeatRepository;
    @Mock SeatLockService seatLockService;
    // ... all dependencies mocked
    @InjectMocks BookingService bookingService;

    @Test
    void should_holdSeatsSuccessfully_when_seatsAreAvailable() {
        // Arrange — set up mocks
        // Act — call bookingService.holdSeats()
        // Assert — verify HoldResponse, mock interactions
    }
}
```

### Integration Tests (Testcontainers)

```java
class BookingFlowIntegrationTest extends BaseIntegrationTest {
    // BaseIntegrationTest spins up PostgreSQL + Redis containers
    // @DynamicPropertySource wires Spring to container ports
    // @BeforeEach seeds test data directly via repositories

    @Test
    void should_completeFull_bookingFlow() throws Exception {
        // 1. GET /shows/{id}/seats → view seat map
        // 2. POST /shows/{id}/seats/hold → hold seats
        // 3. POST /bookings → confirm booking
        // 4. GET /bookings → verify history
        // 5. POST /bookings/{id}/cancel → cancel with refund
    }
}
```

### Concurrency Tests

```java
@Test
void should_onlyOneUserSucceeds_when_multipleUsersLockSameSeat() {
    ExecutorService executor = Executors.newFixedThreadPool(10);
    CountDownLatch startLatch = new CountDownLatch(1);
    // 10 threads race to lock the same seat
    // Assert: exactly 1 succeeds, 9 fail
}
```

### Running Tests

```bash
# All unit tests (no Docker needed)
mvn test -Dtest="BookingServiceTest,SeatLockServiceTest,ShowServiceTest,DiscountServiceTest,RefundServiceTest"

# All integration tests (Docker must be running for Testcontainers)
mvn test -Dtest="AuthControllerIntegrationTest,BookingFlowIntegrationTest,SeatConcurrencyIntegrationTest,AdminCrudIntegrationTest"

# All tests
mvn test
```

---

## 16. Configuration

### application.yml (key settings)

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/moviebooking
    username: postgres
    password: postgres
  data:
    redis:
      host: localhost
      port: 6379

booking:
  soft-lock-ttl-seconds: 600     # 10 min — Redis Phase 1
  hard-lock-ttl-seconds: 900     # 15 min — Redis Phase 2
  max-seats-per-booking: 10
  reminder-interval-ms: 1800000  # 30 min — scheduler interval

jwt:
  secret: <base64-encoded-secret>
  expiration-ms: 86400000        # 24 hours
```

### Redis Key Pattern
```
lock:show:{showId}:seat:{seatId} → value: userId → TTL: 600s/900s
```

### Seed Data (data.sql)
- Admin user: admin@moviebooking.com
- Customer user: john@example.com
- 3 cities: Mumbai, Delhi, Bangalore
- Standard Pricing (9 rows: 3 seat types × 3 day types)
- Standard Refund Policy (4 time brackets)
- WELCOME50 discount code

---

## 17. AI Tool Configuration

### Files Created

| File | Purpose |
|------|---------|
| `CLAUDE.md` | Project conventions, non-negotiable patterns, architecture decisions |
| `AGENTS.md` | GitHub Copilot agent mode context |
| `.claude/rules/controller-patterns.md` | Controller conventions (ResponseEntity, @Valid, status codes) |
| `.claude/rules/service-patterns.md` | Service conventions (@Transactional, exceptions, SRP) |
| `.claude/rules/repository-patterns.md` | Repository conventions (pessimistic lock, JOIN FETCH) |
| `.claude/rules/entity-patterns.md` | Entity conventions (auditing, enums, soft deletes) |
| `.claude/rules/dto-patterns.md` | DTO conventions (validation, @Builder) |
| `.claude/rules/test-patterns.md` | Test conventions (JUnit 5, Mockito, AAA pattern) |
| `.claude/skills/booking-flow-debug.md` | Debug guide for two-phase booking flow |
| `.claude/skills/api-test-generator.md` | Test generation patterns for REST endpoints |
| `.claude/skills/seat-concurrency-test.md` | Concurrency test patterns with CountDownLatch |
| `.claude/skills/redis-lock-debug.md` | Redis lock debugging guide |
| `.claude/skills/data-seeder.md` | SQL seed data generation patterns |

### How AI Tools Use These Files

- **Rules files** activate when editing files matching the `paths` glob pattern — they inject conventions automatically
- **Skills files** provide domain-specific knowledge that can be invoked when debugging or generating code
- **CLAUDE.md** is always loaded as project context — ensures consistent code style across all AI-generated code
