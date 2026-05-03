package com.example.chat.agent;

/**
 * Signals human-in-the-loop suspend when the {@code askCustomer} tool is invoked.
 */
public class AskCustomerPendingException extends RuntimeException {

    private final String orderId;
    private final String promptToCustomer;

    public AskCustomerPendingException(String orderId, String promptToCustomer) {
        super("Waiting for customer reply");
        this.orderId = orderId;
        this.promptToCustomer = promptToCustomer;
    }

    public String getOrderId() {
        return orderId;
    }

    public String getPromptToCustomer() {
        return promptToCustomer;
    }
}
