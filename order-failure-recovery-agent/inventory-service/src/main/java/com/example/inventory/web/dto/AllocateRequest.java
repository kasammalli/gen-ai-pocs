package com.example.inventory.web.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record AllocateRequest(
        @NotBlank String itemId,
        @NotBlank String fulfilmentNode,
        @NotNull @Positive long quantity
) {}
