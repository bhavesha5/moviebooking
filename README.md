# Movie Ticket Booking System

A production-ready REST API for movie ticket booking built with Spring Boot 3.x, featuring two-phase seat locking (Redis + DB pessimistic lock), dynamic pricing, discount codes, configurable refund policies, and async notifications.

## Features

- **Two-Phase Seat Locking** — Redis soft lock during seat selection (no DB write), DB `SELECT FOR UPDATE` during payment. Redis TTL auto-releases abandoned holds.
- **Dynamic Pricing** — Configurable pricing tiers by seat type (Regular/Premium/VIP) and day type (Weekday/Weekend/Holiday).
- **Discount Codes** — Percentage or flat discounts with validation (date window, max uses, min booking amount, max cap).
- **Refund Policies** — Time-based refund brackets (e.g., 100% if 48+ hrs before show, 50% if 2-24 hrs, 0% if <2 hrs).
- **Async Notifications** — Event-driven via `ApplicationEventPublisher` + `@Async` listeners. Non-blocking.
- **Reminder Scheduler** — `@Scheduled` job sends reminders for shows starting within 2 hours.
- **RBAC** — JWT authentication with Admin and Customer roles.
- **Audit Logging** — Tracks all business actions (seat selection, booking, cancellation, payment).
- **Soft Deletes** — All entities use `active` boolean field instead of physical DELETE.

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Framework | Spring Boot 3.3.5, Java 17 |
| Database | PostgreSQL, Spring Data JPA |
| Cache/Locking | Redis 7 (Lettuce) |
| Auth | Spring Security + JWT (jjwt 0.12.6) |
| Validation | Jakarta Bean Validation |
| API Docs | SpringDoc OpenAPI (Swagger UI) |
| Code Gen | Lombok |
| Testing | JUnit 5, Mockito, Testcontainers, AssertJ |

## Prerequisites

- **Java 17** (Microsoft OpenJDK 17 or any JDK 17 distribution)
- **PostgreSQL 15+** running on `localhost:5432`
- **Redis 7+** running on `localhost:6379`
- **Docker** (optional — only needed for integration tests via Testcontainers)

### Database Setup

PostgreSQL must be installed and running. The database must be created manually before starting the app — Hibernate will auto-create all tables but **not** the database itself.

```bash
# Option 1: Using psql CLI
psql -U postgres -c "CREATE DATABASE moviebooking;"

# Option 2: Using createdb
createdb -U postgres moviebooking

# Option 3: Using pgAdmin
# Right-click "Databases" → Create → Database → Name: moviebooking → Save
```

> **Connection details:** host=`localhost`, port=`5432`, database=`moviebooking`, user=`postgres`, password=`postgres`
> 
> On first startup, Hibernate (`ddl-auto: update`) auto-creates all tables and `data.sql` seeds initial data (admin user, cities, pricing tiers, etc.)

### Redis Setup

```bash
# Option 1: Using Docker
docker run -d --name movie-redis -p 6379:6379 redis:7-alpine

# Option 2: Local Redis installation (Windows)
# Download from https://github.com/microsoftarchive/redis/releases
# or install via Chocolatey: choco install redis-64

# Option 3: Local Redis installation (Mac/Linux)
brew install redis && brew services start redis
```

> Redis runs on `localhost:6379` — used for seat soft locks (TTL-based)

## Quick Start

```bash
# Clone
git clone <repo-url>
cd moviebooking

# Build (skips tests if no Docker)
mvn clean install -DskipTests

# Run
mvn spring-boot:run

# Access
# API:     http://localhost:8080/api/v1/
# Swagger: http://localhost:8080/swagger-ui.html
```

## Seed Data

The app auto-seeds on startup via `data.sql`:

| Entity | Data |
|--------|------|
| Admin User | `admin@moviebooking.com` / `admin123` |
| Customer User | `john@example.com` / `password123` |
| Cities | Mumbai, Delhi, Bangalore |
| Pricing Tier | "Standard" — 9 rules (3 seat types × 3 day types) |
| Refund Policy | "Standard" — 4 time brackets (48h+, 24-48h, 2-24h, 0-2h) |
| Discount Code | `WELCOME50` — 50% off, max ₹200 |

## API Endpoints

### Authentication (Public)
```
POST /api/v1/auth/register    — Register new user, returns JWT
POST /api/v1/auth/login       — Login, returns JWT
```

### Admin (Requires ADMIN role)
```
CRUD /api/v1/admin/cities
CRUD /api/v1/admin/theaters
CRUD /api/v1/admin/theaters/{id}/screens
CRUD /api/v1/admin/movies
CRUD /api/v1/admin/shows
CRUD /api/v1/admin/pricing-tiers       — by name
CRUD /api/v1/admin/discount-codes      — by code
CRUD /api/v1/admin/refund-policies     — by name
```

### Customer (Requires authentication)
```
GET  /api/v1/cities                              — Browse cities
GET  /api/v1/cities/{id}/movies                  — Movies showing in city
GET  /api/v1/cities/{id}/movies/{id}/shows       — Shows for movie
GET  /api/v1/movies/search?title=                — Search movies
GET  /api/v1/shows/{id}/seats                    — View seat map
POST /api/v1/shows/{id}/seats/hold               — Hold seats (Phase 1)
POST /api/v1/bookings                            — Confirm booking (Phase 2)
POST /api/v1/bookings/{id}/cancel                — Cancel with refund
GET  /api/v1/bookings                            — Booking history
GET  /api/v1/bookings/{id}                       — Booking details
```

## Booking Flow

```
1. Browse   → GET /cities → GET /cities/{id}/movies → GET /.../shows
2. Seat Map → GET /shows/{id}/seats                    ← merges Redis + DB status
3. Hold     → POST /shows/{id}/seats/hold              ← Redis SET NX, TTL 10 min
4. Confirm  → POST /bookings                           ← DB SELECT FOR UPDATE, payment
5. Cancel   → POST /bookings/{id}/cancel               ← refund by time bracket
```

### Two-Phase Seat Locking

| Phase | Where | Operation | Protection |
|-------|-------|-----------|------------|
| **Phase 1: Soft Lock** | Redis | `SET key userId NX EX 600` | Prevents double-selection during browsing |
| **Phase 2: Hard Lock** | PostgreSQL | `SELECT ... FOR UPDATE` | Prevents double-booking during payment |
| **Phase 3: Permanent** | PostgreSQL | `UPDATE status = BOOKED` | Final state, Redis lock released |

**Redis key pattern:** `lock:show:{showId}:seat:{seatId}` → value: `userId` → TTL: 600s (soft) / 900s (hard)

## Project Structure

```
src/main/java/com/moviebooking/
├── config/          — SecurityConfig, RedisConfig, AsyncConfig, etc.
├── controller/
│   ├── admin/       — 8 admin CRUD controllers
│   └── customer/    — 5 customer controllers (browse, book, cancel)
├── service/         — 15 service classes (BookingService is the orchestrator)
├── repository/      — 15 JPA repositories (pessimistic locking on ShowSeatRepo)
├── entity/          — 15 JPA entities
├── dto/request/     — 15 request DTOs with Jakarta validation
├── dto/response/    — 18 response DTOs
├── enums/           — 12 enum types
├── exception/       — 6 custom exceptions + GlobalExceptionHandler
├── event/           — 3 Spring ApplicationEvents
├── listener/        — Async notification listener
├── scheduler/       — Reminder scheduler
└── security/        — JWT provider, filter, UserDetails
```

## Design Patterns

| Pattern | Implementation |
|---------|---------------|
| **Facade** | `BookingService` orchestrates 6 services into a single booking flow |
| **Strategy** | `PricingService` resolves price by seat type × day type combination |
| **Observer** | `ApplicationEventPublisher` + `@Async @EventListener` for notifications |
| **Repository** | 15 Spring Data JPA repositories abstract all DB access |
| **Builder** | All DTOs and entities use Lombok `@Builder` |
| **Factory** | `ScreenService.createScreen()` generates seat layout from config |

## Testing

### Test Summary

| File | Type | Tests | What it covers |
|------|------|-------|---------------|
| `BookingServiceTest` | Unit | 31 | holdSeats, confirmBooking, cancelBooking, getBookingById |
| `SeatLockServiceTest` | Unit | 30 | All Redis lock/unlock, TTL, key patterns |
| `ShowServiceTest` | Unit | 7 | CRUD, overlap detection, pricing |
| `DiscountServiceTest` | Unit | 7 | Percentage/flat, all validation rules |
| `RefundServiceTest` | Unit | 6 | Time-bracket calculation, default policy |
| `BookingFlowIntegrationTest` | Integration | 3 | End-to-end: hold → confirm → cancel |
| `AuthControllerIntegrationTest` | Integration | 4 | Register, login, validation |
| `AdminCrudIntegrationTest` | Integration | 4 | City/Theater/Movie CRUD |
| `SeatConcurrencyIntegrationTest` | Integration | 3 | 10-thread race for same seat |

**~95 test scenarios total**

### Run Tests

```bash
# Unit tests only (no Docker needed)
mvn test -Dtest="BookingServiceTest,SeatLockServiceTest,ShowServiceTest,DiscountServiceTest,RefundServiceTest"

# Integration tests (requires Docker for Testcontainers)
mvn test -Dtest="AuthControllerIntegrationTest,BookingFlowIntegrationTest,SeatConcurrencyIntegrationTest,AdminCrudIntegrationTest"

# All tests
mvn test

# Specific test class
mvn test -Dtest=BookingServiceTest
```

## Configuration

### application.yml

```yaml
booking:
  soft-lock-ttl-seconds: 600      # 10 min — Phase 1 hold duration
  hard-lock-ttl-seconds: 900      # 15 min — Phase 2 lock duration
  max-seats-per-booking: 10       # Max seats per single booking
  reminder-interval-ms: 1800000   # 30 min — reminder check frequency
```

### Environment

| Variable | Default | Description |
|----------|---------|-------------|
| `spring.datasource.url` | `jdbc:postgresql://localhost:5432/moviebooking` | PostgreSQL URL |
| `spring.data.redis.host` | `localhost` | Redis host |
| `spring.data.redis.port` | `6379` | Redis port |
| `jwt.secret` | (configured) | Base64-encoded JWT signing key |
| `jwt.expiration-ms` | `86400000` | JWT token expiry (24 hrs) |

## Changing Database Connection

The database connection string is in `src/main/resources/application.yml`:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/moviebooking    # Change host/port/dbname here
    username: postgres                                     # Change DB username
    password: postgres                                     # Change DB password
```

If your PostgreSQL uses a different username/password, update these values before running the app.

## Postman Collection

A ready-to-use Postman collection is included: `MovieBooking.postman_collection.json`

**Import:** Open Postman → Import → select the file

**How to use:**
1. Run **"Admin Login"** → auto-saves `admin_token` variable
2. Run **"Customer Login"** → auto-saves `customer_token` variable
3. Follow numbered folders (1-12) in sequence
4. IDs auto-chain between requests (theater_id, screen_id, movie_id, show_id, booking_id)

**Includes:**
- 51 requests across 12 folders covering all endpoints
- Complete booking flow (browse → hold → book → cancel)
- Error cases (401, 403, 404, 400 validation)
- Both percentage and flat discount code examples

## AI Tool Configuration

This project includes configuration for AI coding assistants:

| File | Purpose |
|------|---------|
| `CLAUDE.md` | Project conventions and non-negotiable patterns |
| `AGENTS.md` | AI agents and skills documentation |
| `.claude/rules/*.md` | 6 pattern files (controller, service, repository, entity, dto, test) |
| `.claude/skills/*.md` | 10 skill files (entity/service/controller generators, api-test-generator, data-seeder, booking-flow-debug, redis-lock-debug, seat-concurrency-test, spring-security-debug, performance-review) |
| `CODEFLOW.md` | Detailed architecture, flows, and test documentation |

## Documentation

- [CODEFLOW.md](CODEFLOW.md) — Detailed code flow, architecture diagrams, and test strategy
- [PROJECT_PLAN.md](PROJECT_PLAN.md) — Original LLD and project plan
- [Swagger UI](http://localhost:8080/swagger-ui.html) — Interactive API docs (when running)
