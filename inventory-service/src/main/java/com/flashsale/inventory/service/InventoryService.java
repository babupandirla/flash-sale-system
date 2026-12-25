package com.flashsale.inventory.service;

import com.flashsale.events.OrderCreatedEvent;
import com.flashsale.inventory.entity.InventoryReservation;
import com.flashsale.inventory.entity.ProductInventory;
import com.flashsale.inventory.repository.InventoryReservationRepository;
import com.flashsale.inventory.repository.ProductInventoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final ProductInventoryRepository inventoryRepository;
    private final InventoryReservationRepository reservationRepository;
    private final StringRedisTemplate redisTemplate;

    /**
     * 1. Seed or update warehouse stock in MySQL and sync to Redis
     */
    @Transactional
    public ProductInventory seedStock(String productId, int quantity) {
        ProductInventory product = inventoryRepository.findById(productId)
                .orElse(new ProductInventory(productId, 0));
        product.setAvailableQuantity(quantity);
        product.setReservedQuantity(0);
        ProductInventory saved = inventoryRepository.save(product);

        redisTemplate.opsForValue()
                .set("stock:" + productId, String.valueOf(quantity));
        log.info("Seeded MySQL & Redis cache: product={}, available={}",
                productId, quantity);
        return saved;
    }

    /**
     * 2. Cache Warmup: Hydrates Redis from MySQL (run before flash sale or after Redis restart)
     */
    @Transactional(readOnly = true)
    public int warmUpRedisCache() {
        List<ProductInventory> allProducts = inventoryRepository.findAll();
        for (ProductInventory product : allProducts) {
            redisTemplate.opsForValue()
                    .set(
                            "stock:" + product.getProductId(),
                            String.valueOf(product.getAvailableQuantity())
                    );
        }
        log.info(
                "Cache warmup completed: synced {} products from MySQL to Redis",
                allProducts.size());
        return allProducts.size();
    }

    /**
     * 3. Lock real warehouse rows in MySQL and create an InventoryReservation record
     */
    @Transactional
    public String reserveStockForOrder(String orderId, List<OrderCreatedEvent.OrderItemEvent> items) {
        List<String> productIds = items.stream()
                .map(OrderCreatedEvent.OrderItemEvent::productId)
                .sorted()
                .toList();

        // Lock rows in alphabetical order to prevent deadlocks
        Map<String, ProductInventory> lockedInventory = inventoryRepository.findAllByIdForUpdate(
                        productIds)
                .stream()
                .collect(Collectors.toMap(ProductInventory::getProductId,
                        Function.identity()));

        // Validate all items have enough physical stock in MySQL
        for (OrderCreatedEvent.OrderItemEvent item : items) {
            ProductInventory stock = lockedInventory.get(item.productId());
            if (stock == null ||
                    stock.getAvailableQuantity() < item.quantity()) {
                throw new IllegalStateException(
                        "Insufficient warehouse stock for product: " +
                                item.productId());
            }
        }

        // Deduct availableQuantity and increment reservedQuantity
        for (OrderCreatedEvent.OrderItemEvent item : items) {
            ProductInventory stock = lockedInventory.get(item.productId());
            stock.setAvailableQuantity(
                    stock.getAvailableQuantity() - item.quantity());
            stock.setReservedQuantity(
                    stock.getReservedQuantity() + item.quantity());
        }

        // Create durable reservation record
        String reservationId = "RES-" + UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .toUpperCase();
        InventoryReservation reservation = new InventoryReservation();
        reservation.setReservationId(reservationId);
        reservation.setOrderId(orderId);
        reservation.setStatus("RESERVED");
        reservationRepository.save(reservation);

        return reservationId;
    }

    @Scheduled(fixedRate = 60_000) // Runs every 60 seconds
    @Transactional(readOnly = true)
    public void reconcileCache() {
        // Only overwrite Redis when there are no in-flight PENDING orders, or alert on drift!
        for (ProductInventory p : inventoryRepository.findAll()) {
            String cached = redisTemplate.opsForValue().get("stock:" + p.getProductId());
            if (cached != null && Integer.parseInt(cached) != p.getAvailableQuantity()) {
                log.warn("Cache drift detected for {}: Redis={}, MySQL={}",
                        p.getProductId(), cached, p.getAvailableQuantity());
            }
        }
    }
}
