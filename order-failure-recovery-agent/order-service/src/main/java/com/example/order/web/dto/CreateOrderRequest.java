package com.example.order.web.dto;

import com.example.order.domain.OrderStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;

public record CreateOrderRequest(
        @NotBlank String orderId,
        @NotNull OrderStatus status,
        String cardNumber,
        @NotEmpty @Valid List<OrderLineDto> lines
) {}
