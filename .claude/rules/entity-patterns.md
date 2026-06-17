---
paths: "**/entity/*.java"
---

# Entity Patterns

- Use `@CreatedDate` / `@LastModifiedDate` with `@EntityListeners(AuditingEntityListener.class)`
- Enums: `@Enumerated(EnumType.STRING)` — always store as STRING, never ORDINAL
- Nullable columns: explicitly set `@Column(nullable = false)` where needed
- Soft deletes via `active` Boolean field (default true) — not `@SQLDelete`
- Use `@Builder.Default` for default values with Lombok `@Builder`
- BigDecimal for all monetary fields with `precision = 10, scale = 2`
- Lazy loading (`FetchType.LAZY`) on all `@ManyToOne` and `@OneToOne` relationships
