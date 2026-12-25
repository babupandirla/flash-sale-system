package com.flashsale.order.controller;

import com.flashsale.order.dto.CreateOrderRequest;
import com.flashsale.order.dto.OrderResponse;
import com.flashsale.order.entity.Order;
import com.flashsale.order.repository.OrderRepository;
import com.flashsale.order.service.OrderResultAwaiter;
import com.flashsale.order.service.OrderService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;
    private final OrderRepository orderRepository;
    private final OrderResultAwaiter orderResultAwaiter;

    @PostMapping
    public ResponseEntity<OrderResponse> placeOrder(
            @RequestHeader("X-Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateOrderRequest request
    ) {

        Order order = orderService.createOrder(idempotencyKey, request);
        OrderResponse initialResponse = OrderResponse.from(order);

        if (!"PENDING".equals(order.getStatus())) {
            return ResponseEntity.ok(initialResponse);
        }

        orderResultAwaiter.register(order.getId());
        OrderResponse finalResponse = orderResultAwaiter.awaitResult(
                order.getId(), 1500L, initialResponse);

        if ("PENDING".equals(finalResponse.status())) {
            return ResponseEntity.status(HttpStatus.ACCEPTED)
                    .body(finalResponse);
        }

        HttpStatus status = "CONFIRMED".equals(finalResponse.status())
                ? HttpStatus.OK
                : HttpStatus.CONFLICT;
        return ResponseEntity.status(status)
                .body(finalResponse);
    }


    @GetMapping("/{orderId}")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable String orderId) {
        return orderRepository.findById(orderId)
                .map(order -> ResponseEntity.ok(OrderResponse.from(order)))
                .orElse(ResponseEntity.notFound()
                        .build());
    }
}
