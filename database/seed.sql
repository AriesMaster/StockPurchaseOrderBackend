-- Synthetic local-only examples. Never run against production.
BEGIN;
INSERT INTO product (sku,name,unit_price) VALUES ('DEMO-P01','Fictional notebook',40);
INSERT INTO supplier (name) VALUES ('Fictional Office Supplies');
COMMIT;
