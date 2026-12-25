package com.flashsale.inventory.repository;

import com.flashsale.inventory.entity.ProductInventory;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ProductInventoryRepository extends JpaRepository<ProductInventory, String> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM ProductInventory p WHERE p.productId IN :productIds ORDER BY p.productId ASC")
    List<ProductInventory> findAllByIdForUpdate(@Param("productIds") List<String> productIds);
}
