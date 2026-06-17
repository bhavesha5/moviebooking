---
name: spring-security-debug
description: Debug Spring Security and JWT authentication issues (401/403 errors, token validation, role mismatches)
---

# Spring Security Debug Skill

## When to Use
When debugging authentication (401) or authorization (403) errors in the API.

## JWT Token Structure

```json
{
  "sub": "user@example.com",
  "userId": 1,
  "role": "CUSTOMER",
  "iat": 1718000000,
  "exp": 1718086400
}
```

## Authentication Flow

```
Request → JwtAuthenticationFilter.doFilterInternal()
  1. Extract "Bearer <token>" from Authorization header
  2. jwtTokenProvider.validateToken(token) → parse + verify signature
  3. Extract email from token → userDetailsService.loadUserByUsername(email)
  4. Create UsernamePasswordAuthenticationToken
  5. Set SecurityContextHolder.getContext().setAuthentication(auth)
  6. Continue filter chain
```

## Common Issues

### 401 Unauthorized
1. **Missing header** — No `Authorization: Bearer <token>` header
2. **Expired token** — Check `jwt.expiration-ms` config (default 24 hrs)
3. **Invalid signature** — JWT secret mismatch between generation and validation
4. **User not found** — Email in token doesn't match any user in DB
5. **Malformed token** — Token format incorrect, not Base64

### 403 Forbidden
1. **Wrong role** — Customer accessing `/api/v1/admin/**` or admin accessing customer endpoints
2. **Role prefix** — Spring Security expects `ROLE_ADMIN`, token stores `ADMIN`. CustomUserDetails prepends `ROLE_`
3. **Missing endpoint rule** — Check SecurityConfig.java `authorizeHttpRequests()` chain

### Debug Checklist
```bash
# Decode JWT token (without verification)
echo "<token>" | cut -d'.' -f2 | base64 -d 2>/dev/null | jq .

# Check token claims
curl -v -H "Authorization: Bearer <token>" http://localhost:8080/api/v1/cities
```

## Key Files
- `JwtTokenProvider.java` — Token generation and validation
- `JwtAuthenticationFilter.java` — Extracts and validates token per request
- `CustomUserDetails.java` — Wraps User entity, prepends ROLE_ prefix
- `CustomUserDetailsService.java` — Loads user by email from DB
- `SecurityConfig.java` — URL → role mapping rules
