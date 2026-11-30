package com.stockpurchaseorder.backend.receiving.controller;
import com.stockpurchaseorder.backend.receiving.dto.*;
import com.stockpurchaseorder.backend.receiving.service.*;
import com.stockpurchaseorder.backend.common.dto.PageResponse;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;

@RestController
public class ReceivingController {
    private final ReceivingService receiving;
    private final InventoryService inventory;
    public ReceivingController(ReceivingService receiving,InventoryService inventory){this.receiving=receiving;this.inventory=inventory;}
    @PostMapping("/api/purchase-orders/{id}/receipts")
    public ReceiptResponse receive(@PathVariable long id,@Valid @RequestBody ReceiptRequest request,Authentication actor){
        return receiving.receive(id,Long.parseLong(actor.getName()),request);
    }
    @GetMapping("/api/purchase-orders/{id}/receipts")
    public PageResponse<ReceiptResponse> history(@PathVariable long id,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){
        return receiving.history(id,page,size);
    }
    @GetMapping("/api/inventory")
    public PageResponse<InventoryService.Balance> inventory(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size,@RequestParam(defaultValue="") String search){
        return inventory.list(page,size,search);
    }
    @GetMapping("/api/inventory/{sku}/movements")
    public PageResponse<InventoryService.Movement> movements(@PathVariable String sku,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="10") int size){
        return inventory.movements(sku,page,size);
    }
}
