-- Nearbite Flyway Baseline Schema (PostgreSQL 16)
-- All primary keys are UUIDs. All money values are stored as integer paise.

CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- 1. Users
CREATE TABLE users (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    phone VARCHAR(20) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    role VARCHAR(32) NOT NULL CHECK (role IN ('CUSTOMER', 'HOTEL_OWNER', 'DELIVERY_PARTNER', 'ADMIN')),
    language VARCHAR(8) NOT NULL DEFAULT 'ta' CHECK (language IN ('ta', 'en')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_users_role ON users (role);
CREATE INDEX idx_users_created_at ON users (created_at);

-- 2. Saved Addresses (map pin + landmark note)
CREATE TABLE addresses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    label VARCHAR(50) NOT NULL,
    lat DOUBLE PRECISION NOT NULL,
    lng DOUBLE PRECISION NOT NULL,
    landmark_text VARCHAR(255) NOT NULL,
    full_text VARCHAR(500),
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_addresses_user_id ON addresses (user_id);
CREATE INDEX idx_addresses_location ON addresses (lat, lng);

-- 3. Vendors (Hotels modeled generically with vendor_type; FOOD active for MVP)
CREATE TABLE vendors (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_user_id UUID NOT NULL REFERENCES users (id),
    vendor_type VARCHAR(24) NOT NULL DEFAULT 'FOOD' CHECK (vendor_type IN ('FOOD', 'GROCERY', 'PHARMACY', 'PARCEL')),
    name VARCHAR(160) NOT NULL,
    description TEXT,
    phone VARCHAR(20) NOT NULL,
    lat DOUBLE PRECISION NOT NULL,
    lng DOUBLE PRECISION NOT NULL,
    address_text VARCHAR(400) NOT NULL,
    logo_url VARCHAR(500),
    cover_url VARCHAR(500),
    is_open BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'SUSPENDED')),
    avg_prep_minutes INTEGER NOT NULL DEFAULT 20,
    commission_percent INTEGER NOT NULL DEFAULT 15 CHECK (commission_percent >= 0 AND commission_percent <= 100),
    min_order_amount INTEGER NOT NULL DEFAULT 0 CHECK (min_order_amount >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_vendors_owner_user_id ON vendors (owner_user_id);
CREATE INDEX idx_vendors_status ON vendors (status);
CREATE INDEX idx_vendors_type_status ON vendors (vendor_type, status);
CREATE INDEX idx_vendors_location ON vendors (lat, lng);
CREATE INDEX idx_vendors_created_at ON vendors (created_at);

-- 4. Menu Categories
CREATE TABLE menu_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    name VARCHAR(120) NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_menu_categories_vendor_id ON menu_categories (vendor_id);

-- 5. Menu Items
CREATE TABLE menu_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    vendor_id UUID NOT NULL REFERENCES vendors (id) ON DELETE CASCADE,
    category_id UUID REFERENCES menu_categories (id) ON DELETE SET NULL,
    name VARCHAR(160) NOT NULL,
    description TEXT,
    price_paise INTEGER NOT NULL CHECK (price_paise >= 0),
    image_url VARCHAR(500),
    is_veg BOOLEAN NOT NULL DEFAULT TRUE,
    is_available BOOLEAN NOT NULL DEFAULT TRUE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_menu_items_vendor_id ON menu_items (vendor_id);
CREATE INDEX idx_menu_items_category_id ON menu_items (category_id);
CREATE INDEX idx_menu_items_created_at ON menu_items (created_at);

-- 6. Orders
CREATE TABLE orders (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_number VARCHAR(32) NOT NULL UNIQUE,
    customer_id UUID NOT NULL REFERENCES users (id),
    vendor_id UUID NOT NULL REFERENCES vendors (id),
    delivery_address_snapshot JSONB NOT NULL,
    status VARCHAR(24) NOT NULL CHECK (status IN ('PLACED', 'ACCEPTED', 'PREPARING', 'READY', 'PICKED_UP', 'DELIVERED', 'REJECTED', 'CANCELLED')),
    payment_method VARCHAR(24) NOT NULL CHECK (payment_method IN ('COD', 'RAZORPAY')),
    payment_status VARCHAR(24) NOT NULL CHECK (payment_status IN ('PENDING', 'PAID', 'FAILED', 'REFUNDED')),
    subtotal_paise INTEGER NOT NULL CHECK (subtotal_paise >= 0),
    delivery_fee_paise INTEGER NOT NULL CHECK (delivery_fee_paise >= 0),
    total_paise INTEGER NOT NULL CHECK (total_paise >= 0),
    delivery_code VARCHAR(8) NOT NULL,
    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
    placed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    accepted_at TIMESTAMPTZ,
    ready_at TIMESTAMPTZ,
    picked_up_at TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    cancelled_reason VARCHAR(500),
    cancelled_by UUID REFERENCES users (id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_orders_customer_id ON orders (customer_id);
CREATE INDEX idx_orders_vendor_id ON orders (vendor_id);
CREATE INDEX idx_orders_status ON orders (status);
CREATE INDEX idx_orders_created_at ON orders (created_at);

-- 7. Order Items (immutable price & name snapshots)
CREATE TABLE order_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    menu_item_id UUID REFERENCES menu_items (id) ON DELETE SET NULL,
    name_snapshot VARCHAR(160) NOT NULL,
    unit_price_paise_snapshot INTEGER NOT NULL CHECK (unit_price_paise_snapshot >= 0),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    line_total_paise INTEGER NOT NULL CHECK (line_total_paise >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_order_items_order_id ON order_items (order_id);

-- 8. Order Status History
CREATE TABLE order_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    from_status VARCHAR(24),
    to_status VARCHAR(24) NOT NULL,
    changed_by UUID REFERENCES users (id),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    note VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_order_status_history_order_id ON order_status_history (order_id);
CREATE INDEX idx_order_status_history_created_at ON order_status_history (created_at);

-- 9. Payments
CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    gateway VARCHAR(32) NOT NULL,
    gateway_order_id VARCHAR(128),
    gateway_payment_id VARCHAR(128) UNIQUE,
    amount_paise INTEGER NOT NULL CHECK (amount_paise >= 0),
    status VARCHAR(24) NOT NULL CHECK (status IN ('CREATED', 'CAPTURED', 'FAILED', 'REFUNDED')),
    raw_payload JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_payments_order_id ON payments (order_id);
CREATE INDEX idx_payments_status ON payments (status);
CREATE INDEX idx_payments_created_at ON payments (created_at);

-- 10. Delivery Partners
CREATE TABLE delivery_partners (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL UNIQUE REFERENCES users (id) ON DELETE CASCADE,
    vehicle_type VARCHAR(32) NOT NULL,
    vehicle_number VARCHAR(32) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'SUSPENDED')),
    is_online BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_delivery_partners_status ON delivery_partners (status);

-- 11. Deliveries
CREATE TABLE deliveries (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL UNIQUE REFERENCES orders (id) ON DELETE CASCADE,
    partner_id UUID REFERENCES delivery_partners (id),
    status VARCHAR(24) NOT NULL CHECK (status IN ('SEARCHING', 'ASSIGNED', 'PICKED_UP', 'DELIVERED', 'CANCELLED')),
    assigned_at TIMESTAMPTZ,
    earnings_paise INTEGER NOT NULL DEFAULT 0 CHECK (earnings_paise >= 0),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_deliveries_partner_id ON deliveries (partner_id);
CREATE INDEX idx_deliveries_status ON deliveries (status);
CREATE INDEX idx_deliveries_created_at ON deliveries (created_at);

-- 12. Reviews
CREATE TABLE reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id UUID NOT NULL UNIQUE REFERENCES orders (id) ON DELETE CASCADE,
    customer_id UUID NOT NULL REFERENCES users (id),
    vendor_id UUID NOT NULL REFERENCES vendors (id),
    rating INTEGER NOT NULL CHECK (rating >= 1 AND rating <= 5),
    comment VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_reviews_vendor_id ON reviews (vendor_id);
CREATE INDEX idx_reviews_customer_id ON reviews (customer_id);
CREATE INDEX idx_reviews_created_at ON reviews (created_at);

-- 13. App Settings (configurable radius & fees in paise)
CREATE TABLE app_settings (
    key VARCHAR(64) PRIMARY KEY,
    value VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

INSERT INTO app_settings (key, value) VALUES
    ('delivery_radius_km', '7'),
    ('delivery_base_fee_paise', '2000'),
    ('delivery_free_distance_km', '2'),
    ('delivery_per_km_fee_paise', '800');
