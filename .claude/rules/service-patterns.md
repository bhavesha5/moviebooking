---
paths: "**/*Service.java"
---

# Service Patterns

- `@Service` + `@RequiredArgsConstructor` + `@Slf4j`
- `@Transactional` on write methods, `@Transactional(readOnly = true)` on reads
- Publish events via `ApplicationEventPublisher` for notifications (non-blocking)
- Throw custom exceptions: `ResourceNotFoundException`, `SeatUnavailableException`, `HoldExpiredException`, `InvalidDiscountCodeException`, `BookingNotAllowedException`, `PaymentFailedException`
- Follow Single Responsibility — each service handles one domain concern
- BookingService is the facade/orchestrator for the booking flow
- Log business events at INFO level, errors at ERROR level
