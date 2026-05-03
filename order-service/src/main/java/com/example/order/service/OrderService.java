package com.example.order.service;

import com.example.order.client.InventoryClient;
import com.example.order.domain.OrderStatus;
import com.example.order.entity.OrderEntity;
import com.example.order.entity.OrderLineEntity;
import com.example.order.repo.OrderRepository;
import com.example.order.web.dto.ChangeOrderRequest;
import com.example.order.web.dto.CreateOrderRequest;
import com.example.order.web.dto.OrderLineDto;
import com.example.order.web.dto.OrderView;
import com.example.order.web.dto.ScheduleResult;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final InventoryClient inventoryClient;
    private final PaymentAuthorizationService paymentAuthorizationService;

    public OrderService(
            OrderRepository orderRepository,
            InventoryClient inventoryClient,
            PaymentAuthorizationService paymentAuthorizationService) {
        this.orderRepository = orderRepository;
        this.inventoryClient = inventoryClient;
        this.paymentAuthorizationService = paymentAuthorizationService;
    }

    public OrderView createOrder(CreateOrderRequest req) {
        if (orderRepository.existsById(req.orderId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Order already exists");
        }
        OrderEntity o = new OrderEntity();
        o.setOrderId(req.orderId());
        o.setStatus(req.status());
        o.setCardNumber(req.cardNumber());
        for (OrderLineDto line : req.lines()) {
            OrderLineEntity le = new OrderLineEntity();
            le.setLineNumber(line.lineNumber());
            le.setItemId(line.itemId());
            le.setQuantity(line.quantity());
            le.setFulfilmentNode(line.fulfilmentNode());
            o.getLines().add(le);
        }
        orderRepository.save(o);
        return toView(o);
    }

    public OrderView getOrderStatus(String orderId) {
        OrderEntity o = orderRepository
                .findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        return toView(o);
    }

    public OrderView changeOrder(String orderId, ChangeOrderRequest req) {
        OrderEntity o = orderRepository
                .findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));

        if (req.cardNumber() != null) {
            o.setCardNumber(req.cardNumber());
        }
        if (req.status() != null) {
            assertCanTransitionToShip(o.getStatus(), req.status());
            o.setStatus(req.status());
        }
        if (req.lines() != null) {
            for (ChangeOrderRequest.LineUpdate u : req.lines()) {
                OrderLineEntity line = o.getLines().stream()
                        .filter(l -> l.getLineNumber() == u.lineNumber())
                        .findFirst()
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown line " + u.lineNumber()));
                if (u.quantity() != null) {
                    line.setQuantity(u.quantity());
                }
                if (u.fulfilmentNode() != null) {
                    line.setFulfilmentNode(u.fulfilmentNode());
                }
            }
        }
        orderRepository.save(o);
        return toView(o);
    }

    private void assertCanTransitionToShip(OrderStatus current, OrderStatus target) {
        if (target != OrderStatus.shipped) {
            return;
        }
        if (current == OrderStatus.payment_authorisation_failed || current == OrderStatus.partially_scheduled) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Cannot ship: status must not be payment_authorisation_failed or partially_scheduled");
        }
    }

    public OrderView validateOrderPayment(String orderId) {
        OrderEntity o = orderRepository
                .findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        boolean ok = paymentAuthorizationService.authorise(o.getCardNumber());
        o.setStatus(ok ? OrderStatus.payment_authorised : OrderStatus.payment_authorisation_failed);
        orderRepository.save(o);
        return toView(o);
    }

    public ScheduleResult scheduleOrder(String orderId) {
        OrderEntity o = orderRepository
                .findById(orderId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Order not found"));
        if (o.getStatus() != OrderStatus.payment_authorised && o.getStatus() != OrderStatus.partially_scheduled) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "scheduleOrder requires payment_authorised or partially_scheduled");
        }
        List<ScheduleResult.LineSchedule> details = new ArrayList<>();
        for (OrderLineEntity line : o.getLines()) {
            if (line.isLineScheduled()) {
                details.add(new ScheduleResult.LineSchedule(line.getLineNumber(), true, "already_scheduled"));
                continue;
            }
            try {
                inventoryClient.allocate(line.getItemId(), line.getFulfilmentNode(), line.getQuantity());
                line.setLineScheduled(true);
                details.add(new ScheduleResult.LineSchedule(line.getLineNumber(), true, null));
            } catch (InventoryClient.AllocationException e) {
                details.add(new ScheduleResult.LineSchedule(line.getLineNumber(), false, e.getMessage()));
            }
        }
        boolean allLinesScheduled = o.getLines().stream().allMatch(OrderLineEntity::isLineScheduled);
        boolean anyLineScheduled = o.getLines().stream().anyMatch(OrderLineEntity::isLineScheduled);
        if (allLinesScheduled) {
            o.setStatus(OrderStatus.scheduled);
        } else if (anyLineScheduled) {
            o.setStatus(OrderStatus.partially_scheduled);
        } else {
            o.setStatus(OrderStatus.payment_authorised);
        }
        orderRepository.save(o);
        return new ScheduleResult(o.getOrderId(), o.getStatus(), details);
    }

    private static OrderView toView(OrderEntity o) {
        List<OrderLineEntity> raw = o.getLines();
        List<OrderLineDto> lines =
                raw == null || raw.isEmpty()
                        ? Collections.emptyList()
                        : raw.stream()
                                .map(l -> new OrderLineDto(
                                        l.getLineNumber(), l.getItemId(), l.getQuantity(), l.getFulfilmentNode()))
                                .collect(Collectors.toList());
        OrderStatus status = o.getStatus() != null ? o.getStatus() : OrderStatus.created;
        return new OrderView(o.getOrderId(), status, maskCard(o.getCardNumber()), lines);
    }

    private static String maskCard(String cardNumber) {
        if (cardNumber == null || cardNumber.length() < 4) {
            return cardNumber;
        }
        return "****" + cardNumber.substring(cardNumber.length() - 4);
    }
}
