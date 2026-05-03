package com.example.chat.agent;

/**
 * Request-scoped logical context for tool execution (active {@code orderId}).
 */
public final class AgentRequestContext {

    private static final ThreadLocal<String> ORDER_ID = new ThreadLocal<>();

    private AgentRequestContext() {}

    public static void setOrderId(String orderId) {
        ORDER_ID.set(orderId);
    }

    public static String requireOrderId() {
        String id = ORDER_ID.get();
        if (id == null || id.isBlank()) {
            throw new IllegalStateException("No active orderId in AgentRequestContext");
        }
        return id;
    }

    public static void clear() {
        ORDER_ID.remove();
    }
}
