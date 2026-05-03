package com.example.order.web.dto;

public record OrderLineDto(int lineNumber, String itemId, long quantity, String fulfilmentNode) {}
