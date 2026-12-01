-- V28: Aftersales & Product Warranty requests, proof images, and audit timeline (UUID compatible with sales_orders).

CREATE TABLE IF NOT EXISTS sales_warranty_requests (
    id UUID PRIMARY KEY,
    request_code VARCHAR(50) NOT NULL UNIQUE,
    order_id UUID NOT NULL REFERENCES sales_orders(id),
    product_id UUID NOT NULL REFERENCES products(id),
    customer_id UUID NOT NULL REFERENCES users(id),
    order_code_snapshot VARCHAR(50) NOT NULL,
    product_name_snapshot VARCHAR(255) NOT NULL,
    product_sku_snapshot VARCHAR(100) NOT NULL,
    warranty_months_snapshot INTEGER NOT NULL,
    warranty_expires_at TIMESTAMPTZ NOT NULL,
    quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 99),
    serial_number VARCHAR(100),
    issue_type VARCHAR(40) NOT NULL,
    issue_description VARCHAR(2000) NOT NULL,
    service_method VARCHAR(30) NOT NULL DEFAULT 'COURIER',
    contact_name VARCHAR(150) NOT NULL,
    contact_phone VARCHAR(20) NOT NULL,
    return_address VARCHAR(500),
    status VARCHAR(30) NOT NULL DEFAULT 'SUBMITTED',
    staff_notes VARCHAR(1000),
    resolution_notes VARCHAR(1000),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS sales_warranty_images (
    id UUID PRIMARY KEY,
    warranty_request_id UUID NOT NULL REFERENCES sales_warranty_requests(id) ON DELETE CASCADE,
    image_url TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE IF NOT EXISTS sales_warranty_events (
    id BIGSERIAL PRIMARY KEY,
    warranty_request_id UUID NOT NULL REFERENCES sales_warranty_requests(id) ON DELETE CASCADE,
    from_status VARCHAR(30),
    to_status VARCHAR(30) NOT NULL,
    actor_id UUID REFERENCES users(id),
    notes VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_sales_warranty_customer
    ON sales_warranty_requests(customer_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_sales_warranty_order_product
    ON sales_warranty_requests(order_id, product_id);
CREATE INDEX IF NOT EXISTS idx_sales_warranty_status
    ON sales_warranty_requests(status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_sales_warranty_code
    ON sales_warranty_requests(request_code);

ALTER TABLE sales_warranty_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE sales_warranty_images ENABLE ROW LEVEL SECURITY;
ALTER TABLE sales_warranty_events ENABLE ROW LEVEL SECURITY;
