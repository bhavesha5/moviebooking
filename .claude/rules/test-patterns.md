---
paths: "**/*Test.java"
---

# Test Patterns

- JUnit 5 + `@ExtendWith(MockitoExtension.class)` for unit tests
- `@SpringBootTest` + Testcontainers (PostgreSQL + Redis) for integration tests
- Arrange-Act-Assert (AAA) pattern
- Meaningful test names: `should_expectedBehavior_when_condition`
- Use `@MockBean` for service-level mocks in integration tests
- CountDownLatch + ExecutorService for concurrency tests
- Test both success and failure paths
- Verify audit log and event publishing in booking tests
