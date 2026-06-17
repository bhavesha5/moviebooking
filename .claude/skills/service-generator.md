---
name: service-generator
description: Generate Spring service classes following project conventions (transactional, SRP, custom exceptions, audit logging)
---

# Service Generator Skill

## When to Use
When creating new service classes for CRUD operations or business logic.

## Service Template

```java
package com.moviebooking.service;

import com.moviebooking.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class XxxService {

    private final XxxRepository xxxRepository;

    @Transactional
    public Xxx create(String field1, String field2) {
        Xxx entity = Xxx.builder()
                .field1(field1)
                .field2(field2)
                .build();
        Xxx saved = xxxRepository.save(entity);
        log.info("Xxx created: id={}", saved.getId());
        return saved;
    }

    @Transactional(readOnly = true)
    public List<Xxx> getAll() {
        return xxxRepository.findByActiveTrue();
    }

    @Transactional(readOnly = true)
    public Xxx getById(Long id) {
        return xxxRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Xxx not found with id: " + id));
    }

    @Transactional
    public Xxx update(Long id, String field1, String field2) {
        Xxx entity = getById(id);
        entity.setField1(field1);
        entity.setField2(field2);
        Xxx updated = xxxRepository.save(entity);
        log.info("Xxx updated: id={}", updated.getId());
        return updated;
    }

    @Transactional
    public void delete(Long id) {
        Xxx entity = getById(id);
        entity.setActive(false);
        xxxRepository.save(entity);
        log.info("Xxx soft-deleted: id={}", id);
    }
}
```

## Conventions
- `@Transactional` on writes, `@Transactional(readOnly = true)` on reads
- Constructor injection only — `@RequiredArgsConstructor`
- Throw `ResourceNotFoundException` for missing entities
- Log at INFO level for business operations
- Services accept primitive/String arguments, NOT DTOs (controllers extract fields)
- Single Responsibility — one domain per service
- `BookingService` is the only exception — it orchestrates multiple services (Facade pattern)
