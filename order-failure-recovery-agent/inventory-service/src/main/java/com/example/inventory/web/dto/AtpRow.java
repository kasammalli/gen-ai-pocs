package com.example.inventory.web.dto;

public record AtpRow(String itemId, String fulfilmentNode, long availableQuantity, String deliveryDate) {}
