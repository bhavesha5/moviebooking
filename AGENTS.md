# AI Agents & Skills Used During Development

## Overview

This document catalogs all AI tools, agents, and skills used during the development of the Movie Ticket Booking System. The project was built entirely using Claude Code (Anthropic's AI coding assistant) as the primary development tool.

---

## Built-in Claude Code Capabilities Used

### 1. Code Generation Agent
- **Purpose:** Generated all Java source code — entities, services, controllers, repositories, DTOs, exceptions, security classes
- **Usage:** Full-stack Spring Boot application generation from architectural requirements
- **Files affected:** All `.java` files under `src/main/java/com/moviebooking/`

### 2. Code Review & Fix Agent
- **Purpose:** Identified and fixed compilation errors, type mismatches, and architectural inconsistencies
- **Usage:** Fixed 40+ compilation errors across 14 controllers where service method signatures didn't match controller calls
- **Example fix:** Controllers were passing DTO objects but services expected individual fields — all controllers rewritten to extract fields from DTOs

### 3. Test Generation Agent
- **Purpose:** Generated comprehensive unit tests (JUnit 5 + Mockito) and integration tests (Testcontainers)
- **Usage:** Created 5 unit test files (~81 tests) and 4 integration test files (~14 tests)
- **Test files:**
  - `BookingServiceTest.java` — 31 tests (holdSeats, confirmBooking, cancelBooking, history)
  - `SeatLockServiceTest.java` — 30 tests (Redis operations, TTL, concurrent locks)
  - `ShowServiceTest.java` — 7 tests (CRUD, overlap detection, soft delete)
  - `DiscountServiceTest.java` — 7 tests (percentage/flat discounts, validation)
  - `RefundServiceTest.java` — 6 tests (time brackets, default policy)
  - `AuthControllerIntegrationTest.java` — register, login, validation flows
  - `BookingFlowIntegrationTest.java` — end-to-end booking + RBAC tests
  - `SeatConcurrencyIntegrationTest.java` — 10-thread race condition tests
  - `AdminCrudIntegrationTest.java` — CRUD operations + 404 handling

### 4. File Search & Navigation (Glob/Grep)
- **Purpose:** Located files by pattern, searched for symbols, found method signatures
- **Usage:** Finding service method signatures to fix controller mismatches, locating entity relationships, verifying import paths

### 5. Dependency Management & Build Debugging
- **Purpose:** Diagnosed and fixed Maven build issues
- **Usage:**
  - Removed unused MapStruct dependency causing IntelliJ annotation processor failures
  - Pinned Lombok version to 1.18.36 to fix JDK TypeTag compatibility error
  - Configured proper annotation processor paths in pom.xml

### 6. Documentation Generation
- **Purpose:** Generated project documentation from code analysis
- **Usage:** Created `CODEFLOW.md` (17-section architecture doc), `README.md`, and this `AGENTS.md`

### 7. Multi-Agent Orchestration (Parallel Subagents)
- **Purpose:** Parallelized independent code generation tasks
- **Usage:** Multiple services, controllers, and test files generated concurrently using parallel agent spawning

---

## Custom Skills (`.claude/skills/`)

### Development Skills (Code Generation Templates)

| # | Skill File | Purpose |
|---|-----------|---------|
| 1 | `entity-generator.md` | JPA entity template with auditing, soft delete, Lombok, enum-as-STRING conventions |
| 2 | `service-generator.md` | Spring service template with @Transactional, constructor injection, SRP, custom exceptions |
| 3 | `controller-generator.md` | REST controller template with proper HTTP status codes, @Valid, DTO-to-entity mapping |
| 4 | `api-test-generator.md` | Generate JUnit 5 + Mockito unit tests following project test patterns |
| 5 | `data-seeder.md` | Generate seed data SQL scripts or CommandLineRunner classes |

### Debugging Skills

| # | Skill File | Purpose |
|---|-----------|---------|
| 6 | `booking-flow-debug.md` | Debug the two-phase seat locking flow (Redis soft lock → DB pessimistic lock → BOOKED) |
| 7 | `redis-lock-debug.md` | Debug Redis lock issues — key patterns, TTL expiry, race conditions |
| 8 | `seat-concurrency-test.md` | Generate concurrent seat booking tests with CountDownLatch and thread pools |
| 9 | `spring-security-debug.md` | Debug JWT authentication/authorization issues (401/403 errors, token validation) |
| 10 | `performance-review.md` | Review for N+1 queries, missing indexes, connection pool issues, Redis performance |

---

## Custom Rules (`.claude/rules/`)

Rules auto-activate when editing files matching their `paths:` pattern.

| # | Rule File | Activates On | Purpose |
|---|----------|-------------|---------|
| 1 | `controller-patterns.md` | `**/controller/**/*.java` | ResponseEntity wrapping, @Valid, status codes, no business logic |
| 2 | `service-patterns.md` | `**/service/**/*.java` | @Transactional, constructor injection, custom exceptions, SRP |
| 3 | `repository-patterns.md` | `**/repository/**/*.java` | Spring Data JPA conventions, query method naming, @Query |
| 4 | `entity-patterns.md` | `**/entity/**/*.java` | JPA auditing, soft delete, Lombok, enum handling |
| 5 | `dto-patterns.md` | `**/dto/**/*.java` | Jakarta validation, @Builder, record vs class choice |
| 6 | `test-patterns.md` | `**/*Test.java`, `**/*IntegrationTest.java` | JUnit 5, Mockito, @Nested, Testcontainers conventions |

---

## Project Instructions (`CLAUDE.md`)

The `CLAUDE.md` file contains the master configuration for the AI assistant, including:
- **Project overview** and tech stack
- **Build & run commands** (Maven)
- **Non-negotiable coding patterns** (SOLID, design patterns, DTOs, validation, error handling)
- **Entity relationships** and database conventions
- **Redis key patterns** for seat locking
- **Configuration** values (TTLs, max seats, reminder intervals)

---

## Development Workflow

```
1. Architecture Design
   └── Claude analyzed LLD requirements → designed entity model, API structure, two-phase locking

2. Code Generation (Parallel Agents)
   ├── Agent 1: Entity classes (12 entities)
   ├── Agent 2: Repository interfaces (12 repos)
   ├── Agent 3: Service classes (10 services)
   ├── Agent 4: Controller classes (14 controllers)
   ├── Agent 5: DTO classes (request/response)
   ├── Agent 6: Security (JWT, filters, config)
   └── Agent 7: Exception handling, events, scheduler

3. Compilation Fix Pass
   └── Claude identified 40+ errors from agent mismatches → fixed all controllers

4. Test Generation
   ├── Unit tests: 5 files, ~81 tests
   └── Integration tests: 4 files, ~14 tests (Testcontainers)

5. Build Debugging
   ├── MapStruct removal (unused dependency causing failures)
   └── Lombok version pin (JDK compatibility)

6. Documentation
   ├── CODEFLOW.md (architecture)
   ├── README.md (project overview)
   └── AGENTS.md (this file)
```

---

## Key AI-Assisted Decisions

1. **Two-phase locking over single-phase**: Claude recommended Redis soft lock + DB pessimistic lock for optimal concurrency handling
2. **Flat entity model for PricingTier/RefundPolicy**: Avoided complex parent-child JPA relationships in favor of flat tables grouped by `name`
3. **No MapStruct**: Manual DTO mapping in controllers was simpler for this project size — MapStruct removed after causing build issues
4. **Facade pattern for BookingService**: Claude identified BookingService as an orchestrator and applied the Facade pattern
5. **Strategy pattern for pricing**: Different seat categories with different pricing rules implemented via Strategy pattern
6. **Event-driven notifications**: `ApplicationEventPublisher` + `@Async` for non-blocking notification delivery

---

## File Structure

```
.claude/
├── rules/                          # Auto-activated coding conventions
│   ├── controller-patterns.md
│   ├── service-patterns.md
│   ├── repository-patterns.md
│   ├── entity-patterns.md
│   ├── dto-patterns.md
│   └── test-patterns.md
├── skills/                         # Reusable development skills
│   ├── entity-generator.md
│   ├── service-generator.md
│   ├── controller-generator.md
│   ├── api-test-generator.md
│   ├── data-seeder.md
│   ├── booking-flow-debug.md
│   ├── redis-lock-debug.md
│   ├── seat-concurrency-test.md
│   ├── spring-security-debug.md
│   └── performance-review.md
CLAUDE.md                           # Project instructions & conventions
AGENTS.md                           # This file (AI tools documentation)
CODEFLOW.md                         # Architecture & code flow documentation
README.md                           # Project overview
```
