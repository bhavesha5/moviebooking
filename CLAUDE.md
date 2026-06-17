# Movie Ticket Booking System

## Project Overview
Spring Boot 3.x REST API for movie ticket booking with two-phase seat locking (Redis soft lock → DB pessimistic lock), multiple pricing tiers, discount codes, configurable refund policies, and async notifications.

## Tech Stack
- Java 17, Spring Boot 3.3.5, Spring Data JPA, Spring Security + JWT
- PostgreSQL (persistence), Redis (seat soft locks via TTL)
- MapStruct (DTO mapping), Lombok, SpringDoc OpenAPI (Swagger)
- JUnit 5, Mockito, Testcontainers (PostgreSQL + Redis)

## Build & Run
```bash
mvn clean install                    # Build + run tests
mvn spring-boot:run                  # Start app (needs PostgreSQL + Redis running)
mvn test                             # Run all tests
mvn test -Dtest=BookingServiceTest   # Run specific test class
```

## Prerequisites
- PostgreSQL running on localhost:5432 (db: moviebooking, user: postgres, pass: postgres)
- Redis running on localhost:6379
- Docker quick start: `docker run -d --name movie-redis -p 6379:6379 redis:7-alpine`

## Architecture
- **Two-phase seat locking**: Phase 1 = Redis soft lock (seat selection, no DB write). Phase 2 = DB pessimistic lock (payment, SELECT FOR UPDATE). Phase 3 = permanent BOOKED status.
- **Flat entity model**: PricingTier and RefundPolicy are flat tables grouped by `name` field — no parent-child JPA relationships.
- **Event-driven notifications**: `ApplicationEventPublisher` + `@Async` listeners. Non-blocking.
- **Reminder scheduler**: `@Scheduled` every 30 min, sends reminders for shows starting within 2 hours.

## Non-Negotiable Patterns
- Follow SOLID principles in all code
- Use design patterns where applicable (Strategy for pricing, Observer for events, Facade for booking orchestration, Builder for DTOs)
- Write reusable code — extract common operations to utility/helper methods
- Always use DTOs — never expose JPA entities in API responses
- Repository pattern for all DB calls — no raw JDBC or EntityManager in services
- Validate all input with Jakarta `@Valid` on request DTOs
- `@Transactional` on service write methods, `@Transactional(readOnly = true)` on reads
- Constructor injection only (`@RequiredArgsConstructor`) — no field injection
- Custom exceptions for business errors — never throw generic RuntimeException
- Consistent error responses via `GlobalExceptionHandler` returning `ApiErrorResponse`
- All API endpoints under `/api/v1/` prefix
- Proper HTTP status codes: 201 for creates, 200 for reads/updates, 204 for deletes
- Enums stored as STRING in DB (`@Enumerated(EnumType.STRING)`)
- Audit fields via `@CreatedDate` / `@LastModifiedDate` with JPA Auditing
- Soft deletes via `active` boolean field

## Entity Relationships
- City → Theater → Screen → Seat (template)
- Show → ShowSeat (per-show instance, has status + price + booking_id)
- Show references PricingTier and RefundPolicy by name (String), not FK
- Booking → ShowSeat (via booking_id FK on ShowSeat)
- PricingTier: flat table, rows grouped by `name`
- RefundPolicy: flat table, rows grouped by `name`

## Redis Key Pattern
```
lock:show:{showId}:seat:{seatId} → value: userId → TTL: 600s (soft lock) / 900s (hard lock)
```

## Key Configuration (application.yml)
```yaml
booking:
  soft-lock-ttl-seconds: 600    # 10 min soft lock
  hard-lock-ttl-seconds: 900    # 15 min hard lock
  max-seats-per-booking: 10
  reminder-interval-ms: 1800000 # 30 min
```
