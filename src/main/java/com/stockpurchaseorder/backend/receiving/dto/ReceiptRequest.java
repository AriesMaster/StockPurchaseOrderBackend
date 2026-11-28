package com.stockpurchaseorder.backend.receiving.dto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;
public record ReceiptRequest(@NotBlank @Size(max=100) String idempotencyKey,
    @NotEmpty @Size(max=100) List<@NotNull @Valid Line> lines) {
    public record Line(@NotBlank @Size(max=80) String sku,@NotNull @Positive Integer quantity) {}
}
