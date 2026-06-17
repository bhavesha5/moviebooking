-- Seed admin user (password: admin123)
INSERT INTO users (name, email, password, phone, role, created_at)
VALUES ('Admin User', 'admin@moviebooking.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', '+1000000000', 'ADMIN', NOW())
ON CONFLICT (email) DO NOTHING;

-- Seed sample customer (password: customer123)
INSERT INTO users (name, email, password, phone, role, created_at)
VALUES ('John Doe', 'john@example.com', '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy', '+1234567890', 'CUSTOMER', NOW())
ON CONFLICT (email) DO NOTHING;

-- Seed cities
INSERT INTO cities (name, state, active, created_at, updated_at) VALUES ('Mumbai', 'Maharashtra', true, NOW(), NOW()) ON CONFLICT (name) DO NOTHING;
INSERT INTO cities (name, state, active, created_at, updated_at) VALUES ('Delhi', 'Delhi', true, NOW(), NOW()) ON CONFLICT (name) DO NOTHING;
INSERT INTO cities (name, state, active, created_at, updated_at) VALUES ('Bangalore', 'Karnataka', true, NOW(), NOW()) ON CONFLICT (name) DO NOTHING;

-- Seed default pricing tier: Standard Pricing
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'REGULAR', 'WEEKDAY', 200.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'REGULAR', 'WEEKEND', 300.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'REGULAR', 'HOLIDAY', 350.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'PREMIUM', 'WEEKDAY', 400.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'PREMIUM', 'WEEKEND', 500.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'PREMIUM', 'HOLIDAY', 550.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'VIP', 'WEEKDAY', 600.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'VIP', 'WEEKEND', 800.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;
INSERT INTO pricing_tiers (name, seat_type, day_type, price, active, created_at) VALUES ('Standard Pricing', 'VIP', 'HOLIDAY', 900.00, true, NOW()) ON CONFLICT (name, seat_type, day_type) DO NOTHING;

-- Seed default refund policy
INSERT INTO refund_policies (name, is_default, hours_before_show_min, hours_before_show_max, refund_percentage, active, created_at) VALUES ('Standard Refund Policy', true, 48, 999999, 100.00, true, NOW()) ON CONFLICT (name, hours_before_show_min, hours_before_show_max) DO NOTHING;
INSERT INTO refund_policies (name, is_default, hours_before_show_min, hours_before_show_max, refund_percentage, active, created_at) VALUES ('Standard Refund Policy', true, 24, 48, 75.00, true, NOW()) ON CONFLICT (name, hours_before_show_min, hours_before_show_max) DO NOTHING;
INSERT INTO refund_policies (name, is_default, hours_before_show_min, hours_before_show_max, refund_percentage, active, created_at) VALUES ('Standard Refund Policy', true, 2, 24, 50.00, true, NOW()) ON CONFLICT (name, hours_before_show_min, hours_before_show_max) DO NOTHING;
INSERT INTO refund_policies (name, is_default, hours_before_show_min, hours_before_show_max, refund_percentage, active, created_at) VALUES ('Standard Refund Policy', true, 0, 2, 0.00, true, NOW()) ON CONFLICT (name, hours_before_show_min, hours_before_show_max) DO NOTHING;

-- Seed discount code
INSERT INTO discount_codes (code, discount_type, discount_value, max_uses, current_uses, valid_from, valid_until, min_booking_amount, max_discount_amount, active, created_at)
VALUES ('WELCOME50', 'PERCENTAGE', 10.00, 100, 0, NOW(), NOW() + INTERVAL '90 days', 500.00, 200.00, true, NOW())
ON CONFLICT (code) DO NOTHING;
