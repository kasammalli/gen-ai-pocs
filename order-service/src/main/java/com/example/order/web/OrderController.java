package com.example.order.web;

import com.example.order.service.OrderService;
import com.example.order.web.dto.ChangeOrderRequest;
import com.example.order.web.dto.CreateOrderRequest;
import com.example.order.web.dto.OrderView;
import com.example.order.web.dto.ScheduleResult;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderView createOrder(@Valid @RequestBody CreateOrderRequest req) {
        return orderService.createOrder(req);
    }

    @GetMapping("/{orderId}")
    public OrderView getOrderStatus(@PathVariable("orderId") String orderId) {
        return orderService.getOrderStatus(orderId);
    }

    @PatchMapping("/{orderId}")
    public OrderView changeOrder(
            @PathVariable("orderId") String orderId, @Valid @RequestBody ChangeOrderRequest req) {
        return orderService.changeOrder(orderId, req);
    }

    @PostMapping("/{orderId}/validate-payment")
    public OrderView validatePayment(@PathVariable("orderId") String orderId) {
        return orderService.validateOrderPayment(orderId);
    }

    @PostMapping("/{orderId}/schedule")
    public ScheduleResult schedule(@PathVariable("orderId") String orderId) {
        return orderService.scheduleOrder(orderId);
    }
}
