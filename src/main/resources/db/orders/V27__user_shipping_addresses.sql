-- V27: Saved shipping addresses per user with single default address constraint.

CREATE TABLE IF NOT EXISTS user_addresses (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    label VARCHAR(60),
    recipient_name VARCHAR(150) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    province VARCHAR(100) NOT NULL,
    district VARCHAR(100) NOT NULL,
    ward VARCHAR(100) NOT NULL,
    address_line VARCHAR(255) NOT NULL,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_user_addresses_user
    ON user_addresses(user_id, is_default DESC, created_at ASC);

CREATE UNIQUE INDEX IF NOT EXISTS uq_user_addresses_default
    ON user_addresses(user_id)
    WHERE is_default = TRUE;

ALTER TABLE user_addresses ENABLE ROW LEVEL SECURITY;

INSERT INTO user_addresses (
    id, user_id, label, recipient_name, phone, province, district, ward, address_line, is_default, created_at, updated_at
)
SELECT
    gen_random_uuid(),
    u.id,
    'Địa chỉ mặc định',
    COALESCE(NULLIF(TRIM(u.recipient_name), ''), NULLIF(TRIM(u.full_name), ''), 'Khách hàng'),
    TRIM(u.phone),
    TRIM(u.province),
    TRIM(u.district),
    TRIM(u.ward),
    TRIM(u.address_line),
    TRUE,
    now(),
    now()
FROM users u
WHERE NULLIF(TRIM(u.phone), '') IS NOT NULL
  AND NULLIF(TRIM(u.province), '') IS NOT NULL
  AND NULLIF(TRIM(u.district), '') IS NOT NULL
  AND NULLIF(TRIM(u.ward), '') IS NOT NULL
  AND NULLIF(TRIM(u.address_line), '') IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM user_addresses ua WHERE ua.user_id = u.id
  );
