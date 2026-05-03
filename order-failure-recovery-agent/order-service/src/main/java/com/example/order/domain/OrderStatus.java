package com.example.order.domain;

import com.fasterxml.jackson.annotation.JsonProperty;

public enum OrderStatus {
    @JsonProperty("created")
    created,
    @JsonProperty("payment-authorised")
    payment_authorised,
    @JsonProperty("payment-authorisation-failed")
    payment_authorisation_failed,
    @JsonProperty("scheduled")
    scheduled,
    @JsonProperty("partially-scheduled")
    partially_scheduled,
    @JsonProperty("shipped")
    shipped,
    @JsonProperty("delivered")
    delivered
}
