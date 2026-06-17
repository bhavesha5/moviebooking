---
paths: "**/*Repository.java"
---

# Repository Patterns

- Extend `JpaRepository<Entity, Long>`
- Use `@Lock(LockModeType.PESSIMISTIC_WRITE)` for seat booking queries (SELECT FOR UPDATE)
- Use `@Modifying` + `@Transactional` for UPDATE/DELETE queries
- Avoid N+1 queries — use `JOIN FETCH` or `@EntityGraph` where needed
- Use `findByName()` / `findByCode()` for admin-facing lookups (not just findById)
- PricingTier and RefundPolicy are flat tables — use `findByNameAndActiveTrue()` to get all rows for a tier/policy
- Return `Optional<>` for single-entity lookups
- Add `@Repository` annotation
