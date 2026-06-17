---
name: api-test-generator
description: Generate API test cases for REST endpoints with proper auth, validation, and edge cases
---

# API Test Generator Skill

## When to Use
When writing integration tests for REST API endpoints using `@SpringBootTest` + `MockMvc` or `WebTestClient`.

## Test Structure

```java
@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class XxxControllerIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:15");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>("redis:7").withExposedPorts(6379);

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired JwtTokenProvider jwtTokenProvider;

    private String adminToken;
    private String customerToken;

    @BeforeEach
    void setUp() {
        adminToken = jwtTokenProvider.generateToken(1L, "admin@test.com", "ADMIN");
        customerToken = jwtTokenProvider.generateToken(2L, "user@test.com", "CUSTOMER");
    }
}
```

## Test Categories to Generate

### 1. Happy Path Tests
- POST create → 201 + response body validation
- GET list → 200 + array response
- GET by ID → 200 + field validation
- PUT update → 200 + updated fields
- DELETE (soft) → 204

### 2. Validation Tests
- Missing required fields → 400
- Invalid email format → 400
- Negative numbers → 400
- Empty collections → 400

### 3. Auth/RBAC Tests
- No token → 401
- Customer accessing admin endpoint → 403
- Admin accessing customer endpoint → 403

### 4. Business Logic Tests
- Duplicate resource → 409
- Resource not found → 404
- Hold expired seats → 410
- Invalid discount code → 400
- Seat already booked → 409

### 5. Concurrency Tests (for booking)
- Concurrent seat holds → only one succeeds
- Concurrent bookings → pessimistic lock ensures consistency

## Naming Convention
```
should_return201_when_validCreateCityRequest()
should_return400_when_missingCityName()
should_return403_when_customerAccessesAdminEndpoint()
should_return409_when_seatAlreadyHeld()
```
