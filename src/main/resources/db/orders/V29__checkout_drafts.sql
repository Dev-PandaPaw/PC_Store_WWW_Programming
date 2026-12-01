ALTER TABLE sales_quotes
    ADD COLUMN IF NOT EXISTS draft_request TEXT,
    ADD COLUMN IF NOT EXISTS superseded BOOLEAN NOT NULL DEFAULT FALSE;

CREATE INDEX IF NOT EXISTS sales_quotes_customer_drafts ON sales_quotes (customer_id, expires_at DESC, id)
    WHERE draft_request IS NOT NULL AND consumed = FALSE AND superseded = FALSE;
