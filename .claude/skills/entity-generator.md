---
name: entity-generator
description: Generate JPA entity classes following project conventions (auditing, soft delete, Lombok, enums as STRING)
---

# Entity Generator Skill

## When to Use
When creating new JPA entity classes for the movie booking system.

## Entity Template

```java
package com.moviebooking.entity;

import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

@Entity
@Table(name = "table_name")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@EntityListeners(AuditingEntityListener.class)
public class EntityName {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    // Enums always as STRING
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SomeEnum status;

    // Money fields: BigDecimal with precision
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    // Relationships: always LAZY
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_id", nullable = false)
    private ParentEntity parent;

    // Soft delete
    @Builder.Default
    @Column(nullable = false)
    private Boolean active = true;

    // Audit fields
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
```

## Checklist
- [ ] `@EntityListeners(AuditingEntityListener.class)` added
- [ ] `@Builder.Default` on fields with default values
- [ ] All `@ManyToOne` use `FetchType.LAZY`
- [ ] Enums use `@Enumerated(EnumType.STRING)`
- [ ] Money fields use `BigDecimal` with `precision = 10, scale = 2`
- [ ] Soft delete via `active` Boolean field (default true)
- [ ] Unique constraints defined at `@Table` level
