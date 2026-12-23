package com.flashsale.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record CreateOrderRequest(
        @NotBlank(message = "User ID is required") String userId,

        @NotEmpty(message = "Order must contain at least one item") @Valid List<OrderItemRequest> items) {
    public record OrderItemRequest(
            @NotBlank(message = "Product ID is required") String productId,

            @Min(value = 1, message = "Quantity must be at least 1") int quantity) {
    }
}
