package com.example.inventory.web.dto;

import java.util.List;

/**
 * Mode A: itemIds populated.
 * Mode B: itemId + fulfilmentNode populated.
 */
public record AtpRequest(List<String> itemIds, String itemId, String fulfilmentNode) {}
