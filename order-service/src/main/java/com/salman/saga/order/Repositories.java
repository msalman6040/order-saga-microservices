package com.salman.saga.order;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {
    List<PurchaseOrder> findByCustomerIdOrderByCreatedAtDesc(String customerId);
}

interface CatalogRepository extends JpaRepository<CatalogItem, String> {
}
