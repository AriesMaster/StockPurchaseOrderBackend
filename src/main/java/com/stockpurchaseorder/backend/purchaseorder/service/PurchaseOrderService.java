package com.stockpurchaseorder.backend.purchaseorder.service;

import com.stockpurchaseorder.backend.purchaseorder.domain.*;
import com.stockpurchaseorder.backend.purchaseorder.dto.*;
import com.stockpurchaseorder.backend.purchaseorder.persistence.*;
import com.stockpurchaseorder.backend.product.repository.ProductRepository;
import com.stockpurchaseorder.backend.supplier.persistence.SupplierRepository;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.LinkedHashMap;
import java.util.Comparator;

@Service
public class PurchaseOrderService {
    private final PurchaseOrderRepository orders;
    private final SupplierRepository suppliers;
    private final ProductRepository products;
    private final com.stockpurchaseorder.backend.supplier.catalogue.SupplierProductRepository catalogue;
    public PurchaseOrderService(PurchaseOrderRepository orders, SupplierRepository suppliers, ProductRepository products,
        com.stockpurchaseorder.backend.supplier.catalogue.SupplierProductRepository catalogue) {
        this.orders=orders;this.suppliers=suppliers;this.products=products;this.catalogue=catalogue;
    }

    @Transactional
    public PurchaseOrderResponse create(CreatePurchaseOrderRequest request) {
        var snapshots = validateLines(request);
        var supplier = suppliers.findById(request.supplierId()).orElseThrow();
        return PurchaseOrderResponse.from(orders.saveAndFlush(new PurchaseOrderEntity(supplier,snapshots)));
    }

    private LinkedHashMap<String,OrderLineSnapshot> validateLines(CreatePurchaseOrderRequest request) {
        // Reuse the existing domain's duplicate-SKU and quantity rules before persistence.
        var draft=new PurchaseOrder(request.lines().stream()
            .map(line -> new PurchaseOrderLine(line.sku(),line.orderedQuantity())).toList());
        var supplier=suppliers.lockForPurchase(request.supplierId()).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"Supplier not found"));
        if(!supplier.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Supplier is inactive");
        var snapshots=new LinkedHashMap<String,OrderLineSnapshot>();
        // Lock catalogue rows in stable SKU order; prevent deactivation or price changes during creation.
        for(var line:draft.getLines().stream().sorted(Comparator.comparing(PurchaseOrderLine::getSku)).toList()){
            var product=products.lockForPurchase(line.getSku()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"Unknown SKU: "+line.getSku()));
            if(!product.isActive()) throw new ResponseStatusException(HttpStatus.CONFLICT,"Inactive SKU: "+line.getSku());
            var offer=catalogue.findBySupplier_IdAndProduct_Sku(supplier.getId(),line.getSku()).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"SKU is not supplied by the selected supplier: "+line.getSku()));
            if(!offer.isActive())throw new ResponseStatusException(HttpStatus.CONFLICT,"Supplier offer is inactive: "+line.getSku());
            snapshots.put(line.getSku(),new OrderLineSnapshot(product.getName(),line.getOrderedQuantity(),offer.getUnitPrice()));
        }
        return snapshots;
    }

    @Transactional
    public PurchaseOrderResponse update(long id, CreatePurchaseOrderRequest request) {
        var order = lockDraft(id);
        if (!java.util.Objects.equals(order.getSupplier().getId(), request.supplierId()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Draft supplier cannot be changed");
        order.replaceLines(validateLines(request));
        return PurchaseOrderResponse.from(orders.saveAndFlush(order));
    }

    @Transactional
    public PurchaseOrderResponse cancel(long id) {
        var order = lockDraft(id);
        order.cancel();
        return PurchaseOrderResponse.from(orders.saveAndFlush(order));
    }

    @Transactional
    public PurchaseOrderResponse submit(long id, long actor) {
        var order=lockDraft(id);
        var request=new CreatePurchaseOrderRequest(order.getSupplier().getId(),order.getLines().entrySet().stream()
            .map(entry -> new CreatePurchaseOrderRequest.Line(entry.getKey(),entry.getValue().getOrderedQuantity())).toList());
        // Recheck availability, but never silently change the reviewed draft's prices.
        var current=validateLines(request);
        if (current.entrySet().stream().anyMatch(entry ->
            entry.getValue().getUnitPrice().compareTo(order.getLines().get(entry.getKey()).getUnitPrice())!=0))
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Catalogue prices changed. Edit and save the draft before submitting.");
        order.submit(actor,java.time.Instant.now());
        return PurchaseOrderResponse.from(orders.saveAndFlush(order));
    }

    @Transactional
    public PurchaseOrderResponse decide(long id,long actor,String reason) {
        var order=orders.lockById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Purchase order not found"));
        if(order.getStatus()!=PurchaseOrderStatus.PENDING_APPROVAL)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Only pending orders can be decided");
        if(java.util.Objects.equals(order.getSubmittedBy(),actor))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Submitter cannot decide their own order");
        order.decide(actor,java.time.Instant.now(),reason==null?null:reason.strip());
        return PurchaseOrderResponse.from(orders.saveAndFlush(order));
    }

    private PurchaseOrderEntity lockDraft(long id) {
        var order = orders.lockById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Purchase order not found"));
        if (order.getStatus()!=PurchaseOrderStatus.DRAFT)
            throw new ResponseStatusException(HttpStatus.CONFLICT,"Only draft orders can be changed");
        return order;
    }

    @Transactional(readOnly=true)
    public PurchaseOrderResponse get(long id){
        return PurchaseOrderResponse.from(orders.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND,"Purchase order not found")));
    }

    @Transactional(readOnly=true)
    public Page<PurchaseOrderResponse> list(int page,int size,PurchaseOrderStatus status){
        if(page<0||size<1||size>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid pagination");
        var pageable=PageRequest.of(page,size,Sort.by(Sort.Direction.DESC,"createdAt","id"));
        return (status==null?orders.findAll(pageable):orders.findByStatus(status,pageable)).map(PurchaseOrderResponse::from);
    }
}
