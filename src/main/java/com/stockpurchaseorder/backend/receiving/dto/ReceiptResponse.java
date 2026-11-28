package com.stockpurchaseorder.backend.receiving.dto;
import java.time.Instant;
import java.util.List;
public record ReceiptResponse(long id,long purchaseOrderId,Long recordedBy,Instant recordedAt,String orderStatusAfter,List<Line> lines) {
    public record Line(String sku,int quantity,int outstandingQuantityAfter) {}
}
