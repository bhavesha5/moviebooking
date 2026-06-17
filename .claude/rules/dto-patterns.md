---
paths: "**/*Request.java,**/*Response.java"
---

# DTO Patterns

- Request DTOs: `@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor` with Jakarta validation annotations
- Response DTOs: `@Data`, `@Builder`, `@NoArgsConstructor`, `@AllArgsConstructor`
- Use `@Valid` on nested lists for cascading validation
- Use `@NotBlank` for strings, `@NotNull` for objects, `@NotEmpty` for collections
- Use `@DecimalMin` / `@DecimalMax` for BigDecimal constraints
- Use `@Future` for future date/time fields
- No business logic in DTOs
