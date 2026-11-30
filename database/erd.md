# Database relationships

```mermaid
erDiagram
    app_user ||--o{ account_token : "references"
    app_user ||--o{ auth_session : "references"
    product ||--o{ inventory_balance : "references"
    app_user ||--o{ purchase_order : "references"
    app_user ||--o{ purchase_order : "references"
    supplier ||--o{ purchase_order : "references"
    purchase_order ||--o{ purchase_order_line : "references"
    product ||--o{ purchase_order_line : "references"
    purchase_order ||--o{ receipt : "references"
    app_user ||--o{ receipt : "references"
    purchase_order_line ||--o{ receipt_line : "references"
    receipt ||--o{ receipt_line : "references"
    auth_session ||--o{ refresh_token : "references"
    receipt_line ||--o{ stock_movement : "references"
    product ||--o{ supplier_product : "references"
    supplier ||--o{ supplier_product : "references"
```

Diagram simplifies optional foreign keys; exact constraints are in schema.sql.
