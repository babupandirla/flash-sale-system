package com.flashsale.inventory.controller;

import com.flashsale.inventory.entity.ProductInventory;
import com.flashsale.inventory.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @PostMapping("/seed/{productId}")
    public ResponseEntity<ProductInventory> seedProduct(
            @PathVariable String productId,
            @RequestParam int quantity
    ) {
        return ResponseEntity.ok(
                inventoryService.seedStock(productId, quantity));
    }

    @PostMapping("/warmup")
    public ResponseEntity<Map<String, Object>> warmUpCache() {
        int count = inventoryService.warmUpRedisCache();
        return ResponseEntity.ok(
                Map.of("status", "WARMED_UP", "productsSynced", count));
    }
}
