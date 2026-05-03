package com.example.inventory.web.dto;

import com.example.inventory.model.InventoryBucket;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record AdjustInventoryRequest(
        @NotBlank String itemId,
        @NotBlank String fulfilmentNode,
        @NotNull InventoryBucket bucket,
        long delta
) {}
