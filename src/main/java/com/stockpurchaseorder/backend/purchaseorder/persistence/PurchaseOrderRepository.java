package com.stockpurchaseorder.backend.purchaseorder.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.stockpurchaseorder.backend.purchaseorder.domain.PurchaseOrderStatus;

public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrderEntity,Long> {
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select o from PurchaseOrderEntity o where o.id = :id")
    java.util.Optional<PurchaseOrderEntity> lockById(@org.springframework.data.repository.query.Param("id") long id);
    Page<PurchaseOrderEntity> findByStatus(PurchaseOrderStatus status, Pageable pageable);
}
