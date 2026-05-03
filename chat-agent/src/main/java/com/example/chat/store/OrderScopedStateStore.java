package com.example.chat.store;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/**
 * Resume state keyed only by {@code orderId} (String), per master spec.
 */
@Component
public class OrderScopedStateStore {

    private final Map<String, OrderChatState> map = new ConcurrentHashMap<>();

    public Optional<OrderChatState> get(String orderId) {
        return Optional.ofNullable(map.get(orderId));
    }

    public OrderChatState getOrInit(String orderId) {
        return map.computeIfAbsent(orderId, id -> new OrderChatState());
    }

    public void put(String orderId, OrderChatState state) {
        map.put(orderId, state);
    }
}
