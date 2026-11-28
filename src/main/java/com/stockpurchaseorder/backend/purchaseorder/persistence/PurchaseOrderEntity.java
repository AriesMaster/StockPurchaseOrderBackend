package com.stockpurchaseorder.backend.purchaseorder.persistence;

import com.stockpurchaseorder.backend.purchaseorder.domain.PurchaseOrderStatus;
import com.stockpurchaseorder.backend.supplier.persistence.SupplierEntity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@Entity
@Table(name="purchase_order")
public class PurchaseOrderEntity {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false)
    @JoinColumn(name="supplier_id", nullable=false, updatable=false)
    private SupplierEntity supplier;
    @Enumerated(EnumType.STRING)
    @Column(nullable=false, columnDefinition="text")
    private PurchaseOrderStatus status=PurchaseOrderStatus.DRAFT;
    @Column(name="created_at", nullable=false, updatable=false)
    private Instant createdAt=Instant.now();

    @Column(name="submitted_by") private Long submittedBy;
    @Column(name="submitted_at") private Instant submittedAt;
    @Column(name="decided_by") private Long decidedBy;
    @Column(name="decided_at") private Instant decidedAt;
    @Column(name="rejection_reason", columnDefinition="text") private String rejectionReason;

    public void submit(long actor, Instant now) {
        if (status != PurchaseOrderStatus.DRAFT) throw new IllegalStateException("Only drafts may be submitted");
        submittedBy=actor; submittedAt=now; status=PurchaseOrderStatus.PENDING_APPROVAL;
    }
    public void decide(long actor, Instant now, String reason) {
        if (status != PurchaseOrderStatus.PENDING_APPROVAL) throw new IllegalStateException("Order is not pending approval");
        if (java.util.Objects.equals(submittedBy, actor)) throw new IllegalArgumentException("Submitter cannot decide their own order");
        decidedBy=actor; decidedAt=now; rejectionReason=reason;
        status=reason==null?PurchaseOrderStatus.APPROVED:PurchaseOrderStatus.REJECTED;
    }
    public Long getSubmittedBy(){return submittedBy;}
    public Instant getSubmittedAt(){return submittedAt;}
    public Long getDecidedBy(){return decidedBy;}
    public Instant getDecidedAt(){return decidedAt;}
    public String getRejectionReason(){return rejectionReason;}

    @ElementCollection
    @CollectionTable(name="purchase_order_line", joinColumns=@JoinColumn(name="purchase_order_id"))
    @MapKeyColumn(name="sku", nullable=false, columnDefinition="text")
    @org.hibernate.annotations.BatchSize(size=20)
    private Map<String, OrderLineSnapshot> lines=new LinkedHashMap<>();

    protected PurchaseOrderEntity() {}
    public PurchaseOrderEntity(SupplierEntity supplier, Map<String, OrderLineSnapshot> lines) {
        if (lines.isEmpty()) throw new IllegalArgumentException("Order must contain lines");
        this.supplier=supplier;
        this.lines.putAll(lines);
    }
    public void replaceLines(Map<String, OrderLineSnapshot> replacement) {
        if (status != PurchaseOrderStatus.DRAFT) throw new IllegalStateException("Order is not a draft");
        if (replacement.isEmpty()) throw new IllegalArgumentException("Order must contain lines");
        lines.clear();
        lines.putAll(replacement);
    }
    public void cancel() {
        if (status != PurchaseOrderStatus.DRAFT) throw new IllegalStateException("Order is not a draft");
        status = PurchaseOrderStatus.CANCELLED;
    }
    public Long getId(){return id;}
    public SupplierEntity getSupplier(){return supplier;}
    public PurchaseOrderStatus getStatus(){return status;}
    public Instant getCreatedAt(){return createdAt;}
    public Map<String, OrderLineSnapshot> getLines(){return java.util.Collections.unmodifiableMap(lines);}
}
