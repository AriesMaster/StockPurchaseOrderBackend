-- Read-only reporting examples for the isolated fictional dataset.
-- 1. Order totals: joins and aggregation.
SELECT p.id, s.name AS supplier, SUM(l.ordered_quantity * l.unit_price) AS order_total
FROM purchase_order p JOIN supplier s ON s.id = p.supplier_id
JOIN purchase_order_line l ON l.purchase_order_id = p.id
GROUP BY p.id, s.name ORDER BY p.id;

-- 2. Outstanding commitments: CTE and conditional filtering.
WITH outstanding AS (
    SELECT p.supplier_id, l.sku, l.ordered_quantity - l.received_quantity AS remaining,
           l.unit_price
    FROM purchase_order p JOIN purchase_order_line l ON l.purchase_order_id = p.id
    WHERE p.status IN ('APPROVED', 'PARTIALLY_RECEIVED')
)
SELECT s.name, SUM(o.remaining) AS outstanding_units,
       SUM(o.remaining * o.unit_price) AS outstanding_value
FROM outstanding o JOIN supplier s ON s.id = o.supplier_id
GROUP BY s.id, s.name ORDER BY outstanding_value DESC;

-- 3. Supplier ranking: aggregate before applying a window function.
WITH spend AS (
    SELECT s.id, s.name, SUM(l.ordered_quantity * l.unit_price) AS ordered_value
    FROM supplier s JOIN purchase_order p ON p.supplier_id = s.id
    JOIN purchase_order_line l ON l.purchase_order_id = p.id
    WHERE p.status IN ('APPROVED', 'PARTIALLY_RECEIVED', 'RECEIVED')
    GROUP BY s.id, s.name
)
SELECT name, ordered_value, DENSE_RANK() OVER (ORDER BY ordered_value DESC) AS supplier_rank
FROM spend ORDER BY supplier_rank, id;

-- 4. Running received quantity by SKU (not current stock balance).
SELECT sku, recorded_at, quantity_change,
       SUM(quantity_change) OVER (PARTITION BY sku ORDER BY recorded_at, id
           ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS cumulative_received
FROM stock_movement ORDER BY sku, recorded_at, id;

-- 5. Monthly order commitments, using UTC reporting months.
SELECT date_trunc('month', p.created_at AT TIME ZONE 'UTC') AS month_utc,
       COUNT(DISTINCT p.id) AS order_count,
       SUM(l.ordered_quantity * l.unit_price) AS ordered_value
FROM purchase_order p JOIN purchase_order_line l ON l.purchase_order_id = p.id
WHERE p.status IN ('APPROVED', 'PARTIALLY_RECEIVED', 'RECEIVED')
GROUP BY 1 ORDER BY 1;

-- 6. Inventory visibility, including products without balance rows.
SELECT p.sku, p.name, COALESCE(i.quantity_on_hand, 0) AS quantity
FROM product p LEFT JOIN inventory_balance i ON i.sku = p.sku
ORDER BY p.sku;

-- 7. Reconcile recorded receipts against order-line received quantities.
SELECT l.purchase_order_id, l.sku, l.received_quantity,
       COALESCE(SUM(r.quantity), 0) AS recorded_receipts
FROM purchase_order_line l LEFT JOIN receipt_line r
    ON r.purchase_order_id = l.purchase_order_id AND r.sku = l.sku
GROUP BY l.purchase_order_id, l.sku, l.received_quantity
HAVING l.received_quantity <> COALESCE(SUM(r.quantity), 0);
