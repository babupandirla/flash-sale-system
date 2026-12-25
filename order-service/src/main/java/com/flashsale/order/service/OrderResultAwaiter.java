package com.flashsale.order.service;

import com.flashsale.order.dto.OrderResponse;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class OrderResultAwaiter {

    private final Map<String, CompletableFuture<OrderResponse>> pendingFutures = new ConcurrentHashMap<>();

    public CompletableFuture<OrderResponse> register(String orderId) {
        CompletableFuture<OrderResponse> future = new CompletableFuture<>();
        pendingFutures.put(orderId, future);
        return future;
    }

    public void complete(OrderResponse response) {
        CompletableFuture<OrderResponse> future = pendingFutures.remove(
                response.orderId());
        if (future != null) {
            future.complete(response);
        }
    }

    public OrderResponse awaitResult(String orderId, long timeoutMs, OrderResponse fallback) {
        CompletableFuture<OrderResponse> future = pendingFutures.get(orderId);
        if (future == null) {
            return fallback;
        }
        try {
            return future.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            // Saga took longer than timeoutMs -> fall back cleanly to 202 PENDING
            return fallback;
        } catch (Exception e) {
            Thread.currentThread()
                    .interrupt();
            return fallback;
        } finally {
            pendingFutures.remove(orderId);
        }
    }
}
