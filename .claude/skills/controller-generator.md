---
name: controller-generator
description: Generate REST controller classes following project conventions (ResponseEntity, @Valid, status codes, DTO mapping)
---

# Controller Generator Skill

## When to Use
When creating new REST controller classes for admin CRUD or customer endpoints.

## Admin Controller Template

```java
package com.moviebooking.controller.admin;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/admin/resources")
@RequiredArgsConstructor
public class AdminResourceController {

    private final ResourceService resourceService;

    @PostMapping
    public ResponseEntity<ResourceResponse> create(@Valid @RequestBody CreateResourceRequest request) {
        Resource resource = resourceService.create(request.getField1(), request.getField2());
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(resource));
    }

    @GetMapping
    public ResponseEntity<List<ResourceResponse>> getAll() {
        return ResponseEntity.ok(resourceService.getAll().stream()
                .map(this::toResponse).toList());
    }

    @GetMapping("/{id}")
    public ResponseEntity<ResourceResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(toResponse(resourceService.getById(id)));
    }

    @PutMapping("/{id}")
    public ResponseEntity<ResourceResponse> update(@PathVariable Long id,
                                                   @Valid @RequestBody CreateResourceRequest request) {
        Resource resource = resourceService.update(id, request.getField1(), request.getField2());
        return ResponseEntity.ok(toResponse(resource));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        resourceService.delete(id);
        return ResponseEntity.noContent().build();
    }

    private ResourceResponse toResponse(Resource resource) {
        return ResourceResponse.builder()
                .id(resource.getId())
                .field1(resource.getField1())
                .build();
    }
}
```

## HTTP Status Codes
| Operation | Status | Method |
|-----------|--------|--------|
| Create | 201 CREATED | `ResponseEntity.status(HttpStatus.CREATED).body(...)` |
| Read | 200 OK | `ResponseEntity.ok(...)` |
| Update | 200 OK | `ResponseEntity.ok(...)` |
| Delete | 204 NO_CONTENT | `ResponseEntity.noContent().build()` |

## Rules
- `@Valid` on every `@RequestBody`
- Controllers extract fields from DTOs, pass primitives to services
- Entity-to-Response mapping via private helper methods
- `@AuthenticationPrincipal CustomUserDetails` for current user context
- Admin endpoints: `/api/v1/admin/**`
- Customer endpoints: direct resource paths under `/api/v1/`
