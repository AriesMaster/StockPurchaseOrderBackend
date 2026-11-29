package com.stockpurchaseorder.backend.auth.service;

import java.util.Map;
import com.stockpurchaseorder.backend.auth.domain.Role;

/** Reserved, deliberately public portfolio identities. Never use these credentials for private data. */
public final class DemoAccounts {
    private DemoAccounts() {}
    public static final String PASSWORD = "StockFlowDemo2026!";
    public static final Map<String, Role> ROLES = Map.of(
        "admin@stockflow-demo.example", Role.ADMIN,
        "buyer@stockflow-demo.example", Role.PURCHASING_OFFICER,
        "approver@stockflow-demo.example", Role.APPROVER,
        "warehouse@stockflow-demo.example", Role.WAREHOUSE_OFFICER);
    public static boolean reserved(String email) { return ROLES.containsKey(email); }
}
