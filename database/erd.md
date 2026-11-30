# Database relationships

Cardinalities below describe database constraints, not additional application rules.

```mermaid
erDiagram
    app_user ||--o{ account_token : owns
    app_user ||--o{ auth_session : opens
    auth_session ||--o{ refresh_token : issues
    product ||--o| inventory_balance : tracks
    app_user |o--o{ purchase_order : submits
    app_user |o--o{ purchase_order : decides
    supplier ||--o{ purchase_order : supplies
    purchase_order ||--o{ purchase_order_line : contains
    product ||--o{ purchase_order_line : identifies
    purchase_order ||--o{ receipt : receives
    app_user |o--o{ receipt : records
    purchase_order_line ||--o{ receipt_line : fulfils
    receipt ||--o{ receipt_line : contains
    receipt_line ||--o| stock_movement : generates
    product ||--o{ supplier_product : listed_in
    supplier ||--o{ supplier_product : offers
```

- Optional employee references reflect nullable foreign keys.
- Inventory balance uses SKU as its primary key; stock movement has a unique receipt/SKU pair.
- Receipt lines use composite foreign keys to enforce order and receipt consistency.
- Supplier/product pairs are unique in the catalogue.
- An order can have zero lines at the database constraint level; application rules can be stricter.
- See [schema.sql](schema.sql) for exact constraints.
