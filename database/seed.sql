-- Synthetic local-only examples. Never run against production.
BEGIN;
INSERT INTO product (sku,name,unit_price) VALUES ('DEMO-P01','Fictional notebook',40), ('DEMO-P02','Fictional pen',10);
INSERT INTO supplier (name) VALUES ('Fictional Office Supplies'), ('Fictional Stationery');
INSERT INTO purchase_order (supplier_id,status,created_at)
SELECT id,'PARTIALLY_RECEIVED','2026-01-10T09:00:00Z' FROM supplier WHERE name='Fictional Office Supplies';
INSERT INTO purchase_order (supplier_id,status,created_at)
SELECT id,'APPROVED','2026-02-10T09:00:00Z' FROM supplier WHERE name='Fictional Stationery';
INSERT INTO purchase_order_line (purchase_order_id,sku,ordered_quantity,received_quantity,unit_price,product_name)
SELECT id,'DEMO-P01',10,4,40,'Fictional notebook' FROM purchase_order WHERE status='PARTIALLY_RECEIVED'
UNION ALL SELECT id,'DEMO-P02',20,0,10,'Fictional pen' FROM purchase_order WHERE status='APPROVED';
INSERT INTO receipt (purchase_order_id,idempotency_key,request_fingerprint,recorded_at,order_status_after)
SELECT id,'fictional-receipt-1','fictional-fingerprint','2026-01-11T09:00:00Z','PARTIALLY_RECEIVED' FROM purchase_order WHERE status='PARTIALLY_RECEIVED';
INSERT INTO receipt_line (receipt_id,purchase_order_id,sku,quantity,outstanding_quantity_after)
SELECT id,purchase_order_id,'DEMO-P01',4,6 FROM receipt WHERE idempotency_key='fictional-receipt-1';
INSERT INTO stock_movement (receipt_id,sku,quantity_change,recorded_at)
SELECT id,'DEMO-P01',4,recorded_at FROM receipt WHERE idempotency_key='fictional-receipt-1';
INSERT INTO inventory_balance (sku,quantity_on_hand) VALUES ('DEMO-P01',4);
COMMIT;
