package com.stockpurchaseorder.backend.purchaseorder.dto;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
public record RejectPurchaseOrderRequest(@NotBlank @Size(max=1000) String reason) {}
