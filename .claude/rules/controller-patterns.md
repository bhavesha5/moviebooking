---
paths: "**/*Controller.java"
---

# Controller Patterns

- Return `ResponseEntity<>` for all endpoints
- Use `@Valid` on all `@RequestBody` parameters
- No business logic in controllers — delegate to services
- Constructor injection via `@RequiredArgsConstructor`
- All endpoints under `/api/v1/` prefix
- HTTP status codes: 201 for POST creates, 200 for GET/PUT, 204 for DELETE
- Use `@AuthenticationPrincipal CustomUserDetails` for current user context
- Map entities to response DTOs in the controller (or via MapStruct)
- Admin endpoints: `/api/v1/admin/**`, Customer endpoints: direct resource paths
