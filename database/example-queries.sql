SELECT p.id,s.name,SUM(l.ordered_quantity*l.unit_price) AS total FROM purchase_order p JOIN supplier s ON s.id=p.supplier_id JOIN purchase_order_line l ON l.purchase_order_id=p.id GROUP BY p.id,s.name;
SELECT p.sku,p.name,COALESCE(i.quantity_on_hand,0) AS quantity FROM product p LEFT JOIN inventory_balance i ON i.sku=p.sku;
