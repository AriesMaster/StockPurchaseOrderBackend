-- Preserve legacy receipt history; all new receipts record an authenticated employee.
ALTER TABLE receipt ADD COLUMN recorded_by bigint REFERENCES app_user(id);
CREATE INDEX ix_receipt_order_recorded ON receipt(purchase_order_id, recorded_at DESC, id DESC);
