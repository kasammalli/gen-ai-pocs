package com.example.order.web.dto;

import com.example.order.domain.OrderStatus;
import java.util.List;

public record ScheduleResult(String orderId, OrderStatus status, List<LineSchedule> lines) {
    public record LineSchedule(int lineNumber, boolean success, String detail) {}
}
