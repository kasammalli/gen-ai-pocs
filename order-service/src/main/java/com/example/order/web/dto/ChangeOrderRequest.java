package com.example.order.web.dto;

import com.example.order.domain.OrderStatus;
import jakarta.validation.Valid;
import java.util.List;

public record ChangeOrderRequest(
        String cardNumber,
        OrderStatus status,
        @Valid List<LineUpdate> lines
) {
    public record LineUpdate(int lineNumber, Long quantity, String fulfilmentNode) {}
}
