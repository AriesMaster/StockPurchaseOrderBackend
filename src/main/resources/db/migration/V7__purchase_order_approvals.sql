ALTER TABLE purchase_order DROP CONSTRAINT purchase_order_status_check;
ALTER TABLE purchase_order ADD CONSTRAINT purchase_order_status_check
    CHECK (status IN ('DRAFT','PENDING_APPROVAL','APPROVED','REJECTED','PARTIALLY_RECEIVED','RECEIVED','CANCELLED'));
ALTER TABLE purchase_order
    ADD COLUMN submitted_by bigint REFERENCES app_user(id),
    ADD COLUMN submitted_at timestamptz,
    ADD COLUMN decided_by bigint REFERENCES app_user(id),
    ADD COLUMN decided_at timestamptz,
    ADD COLUMN rejection_reason text;
ALTER TABLE purchase_order ADD CONSTRAINT purchase_order_approval_audit_check CHECK (
    (submitted_by IS NULL) = (submitted_at IS NULL)
    AND (decided_by IS NULL) = (decided_at IS NULL)
    AND (decided_by IS NULL OR (submitted_by IS NOT NULL AND decided_by <> submitted_by))
    AND (status <> 'PENDING_APPROVAL' OR (submitted_by IS NOT NULL AND decided_by IS NULL))
    AND (status <> 'REJECTED' OR (decided_by IS NOT NULL AND rejection_reason IS NOT NULL))
    AND (rejection_reason IS NULL OR (status = 'REJECTED' AND btrim(rejection_reason) <> '' AND char_length(rejection_reason) <= 1000))
);
CREATE INDEX ix_purchase_order_status_created ON purchase_order(status,created_at DESC,id DESC);
