package com.example.order.service;

import org.springframework.stereotype.Service;

@Service
public class PaymentAuthorizationService {

    /**
     * Demo-only: this PAN always fails authorisation (hard-coded for demo).
     * All other values authorise successfully.
     */
    public static final String DEMO_DECLINE_PAN = "4000000000000341";

    public boolean authorise(String cardNumber) {
        if (cardNumber == null || cardNumber.isBlank()) {
            return false;
        }
        return !DEMO_DECLINE_PAN.equals(cardNumber.replaceAll("\\s", ""));
    }
}
