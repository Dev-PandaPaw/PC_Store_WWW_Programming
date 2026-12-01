-- V30: Add sales_orders.delivered_at and standardize warranty_months across catalog and existing order snapshots.

ALTER TABLE sales_orders
    ADD COLUMN IF NOT EXISTS delivered_at TIMESTAMPTZ;

UPDATE sales_orders o
SET delivered_at = COALESCE(
    (SELECT MIN(h.created_at)
     FROM sales_history h
     WHERE h.order_id = o.id AND UPPER(h.to_status) = 'DELIVERED'),
    (SELECT MIN(h.created_at)
     FROM sales_history h
     WHERE h.order_id = o.id AND UPPER(h.to_status) = 'COMPLETED'),
    o.updated_at,
    o.created_at
)
WHERE o.delivered_at IS NULL
  AND o.status IN ('DELIVERED', 'COMPLETED');

WITH warranty_policy(slug, warranty_months) AS (
    VALUES
        ('case', 12),
        ('mouse', 24),
        ('keyboard', 24),
        ('cooling', 24),
        ('pc-office', 24),
        ('pc-gaming', 36),
        ('pc-workstation', 36),
        ('cpu', 36),
        ('mainboard', 36),
        ('vga', 36),
        ('monitor', 36),
        ('psu', 36),
        ('storage', 36),
        ('ram', 60)
)
UPDATE products p
SET warranty_months = COALESCE(wp.warranty_months, 24),
    updated_at = NOW()
FROM categories c
LEFT JOIN warranty_policy wp ON wp.slug = c.slug
WHERE p.category_id = c.id
  AND p.warranty_months IS DISTINCT FROM COALESCE(wp.warranty_months, 24);

UPDATE sales_order_items i
SET warranty_months = p.warranty_months
FROM products p
WHERE i.product_id = p.id
  AND i.warranty_months IS DISTINCT FROM p.warranty_months;

UPDATE sales_quote_items q
SET warranty_months = p.warranty_months
FROM products p
WHERE q.product_id = p.id
  AND q.warranty_months IS DISTINCT FROM p.warranty_months;
