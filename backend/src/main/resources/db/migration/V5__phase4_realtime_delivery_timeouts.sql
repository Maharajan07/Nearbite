ALTER TABLE orders
    ADD COLUMN IF NOT EXISTS accept_alert_sent_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS ready_alert_sent_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS delivery_code_attempts INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS delivery_code_locked BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE delivery_partners
    ADD COLUMN IF NOT EXISTS last_lat DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS last_lng DOUBLE PRECISION,
    ADD COLUMN IF NOT EXISTS last_location_at TIMESTAMPTZ;

CREATE TABLE IF NOT EXISTS admin_alerts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    alert_type VARCHAR(64) NOT NULL,
    order_id UUID NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    vendor_id UUID,
    message VARCHAR(500) NOT NULL,
    acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (order_id, alert_type)
);

CREATE INDEX IF NOT EXISTS idx_admin_alerts_acknowledged ON admin_alerts (acknowledged);
CREATE INDEX IF NOT EXISTS idx_admin_alerts_created_at ON admin_alerts (created_at);

INSERT INTO app_settings (key, value) VALUES
    ('rider_broadcast_radius_km', '7'),
    ('hotel_accept_alert_minutes', '3'),
    ('hotel_auto_cancel_minutes', '6'),
    ('rider_pickup_alert_minutes', '5'),
    ('delivery_code_max_attempts', '5')
ON CONFLICT (key) DO NOTHING;
