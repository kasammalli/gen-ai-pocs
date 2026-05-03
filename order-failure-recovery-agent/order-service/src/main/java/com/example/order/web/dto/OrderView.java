package com.example.order.web.dto;

import com.example.order.domain.OrderStatus;
import java.util.List;

public record OrderView(String orderId, OrderStatus status, String cardMasked, List<OrderLineDto> lines) {}
