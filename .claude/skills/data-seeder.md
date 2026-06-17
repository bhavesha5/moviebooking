---
name: data-seeder
description: Generate SQL seed data for testing — users, cities, theaters, screens, movies, shows, pricing, discounts
---

# Data Seeder Skill

## When to Use
When generating `data.sql` entries or test fixtures for the movie booking system.

## Seed Data Dependencies (Order Matters)
1. **users** — admin and customer accounts (passwords BCrypt-encoded)
2. **cities** — city names with states
3. **theaters** — linked to cities
4. **screens** — linked to theaters with row/column config
5. **seats** — auto-generated from screen layout (row A-Z, cols 1-N)
6. **movies** — movie catalog
7. **pricing_tiers** — rows grouped by name (one row per seatType × dayType combo)
8. **refund_policies** — rows grouped by name (one row per time-range bracket)
9. **discount_codes** — promotional codes
10. **shows** — linked to movie + screen, references pricing/refund by name
11. **show_seats** — one row per seat per show, price from pricing tier

## BCrypt Password Generation
```sql
-- Password "password123" encoded with BCrypt
'$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy'
```

## Pricing Tier Template (9 rows for full coverage)
```sql
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active) VALUES
('Standard', 'REGULAR', 'WEEKDAY', 200.00, true),
('Standard', 'REGULAR', 'WEEKEND', 250.00, true),
('Standard', 'REGULAR', 'HOLIDAY', 300.00, true),
('Standard', 'PREMIUM', 'WEEKDAY', 350.00, true),
('Standard', 'PREMIUM', 'WEEKEND', 400.00, true),
('Standard', 'PREMIUM', 'HOLIDAY', 450.00, true),
('Standard', 'VIP', 'WEEKDAY', 500.00, true),
('Standard', 'VIP', 'WEEKEND', 600.00, true),
('Standard', 'VIP', 'HOLIDAY', 700.00, true);
```

## Refund Policy Template (4 rows for time brackets)
```sql
INSERT INTO refund_policies (name, is_default, hours_before_show_min, hours_before_show_max, refund_percentage, active) VALUES
('Standard', true, 48, 999, 100.00, true),  -- 48+ hours: full refund
('Standard', true, 24, 48, 75.00, true),    -- 24-48 hours: 75%
('Standard', true, 2, 24, 50.00, true),     -- 2-24 hours: 50%
('Standard', true, 0, 2, 0.00, true);       -- <2 hours: no refund
```

## Idempotency
Always use `ON CONFLICT DO NOTHING` to make seed data re-runnable:
```sql
INSERT INTO cities (name, state, active) VALUES ('Mumbai', 'Maharashtra', true)
ON CONFLICT (name) DO NOTHING;
```

## Test Data Variations
- **Edge case dates**: Shows in the past (for refund testing), shows within 2 hours (for reminder testing)
- **Expired discount codes**: `valid_until` in the past
- **Maxed-out discount codes**: `current_uses = max_uses`
- **Inactive entities**: `active = false` for soft-delete testing
