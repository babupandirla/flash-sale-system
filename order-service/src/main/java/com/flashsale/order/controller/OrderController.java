package com.flashsale.order.controller;

import com.flashsale.order.dto.CreateOrderRequest;
import com.flashsale.order.entity.Order;
import com.flashsale.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping
    public ResponseEntity<?> placeOrder(
            @RequestHeader("X-Idempotency-Key") String idempotencyKey, @Valid @RequestBody CreateOrderRequest request
    ) {
        try {
            Order order = orderService.createOrder(idempotencyKey, request);
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(order);
        } catch (IllegalStateException e) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(Map.of("error", e.getMessage()));
        }
    }
}
