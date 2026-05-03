package com.example.chat.agent;

import com.example.chat.client.InventoryServiceClient;
import com.example.chat.client.OrderServiceClient;
import com.example.chat.policy.PolicyRagService;
import com.example.chat.store.OrderScopedStateStore;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Service;

@Service
public class OrderRecoveryAgentTools {

    private final OrderServiceClient orderClient;
    private final InventoryServiceClient inventoryClient;
    private final PolicyRagService policyRagService;
    private final OrderScopedStateStore stateStore;
    private final ObjectMapper objectMapper;

    public OrderRecoveryAgentTools(
            OrderServiceClient orderClient,
            InventoryServiceClient inventoryClient,
            PolicyRagService policyRagService,
            OrderScopedStateStore stateStore,
            ObjectMapper objectMapper) {
        this.orderClient = orderClient;
        this.inventoryClient = inventoryClient;
        this.policyRagService = policyRagService;
        this.stateStore = stateStore;
        this.objectMapper = objectMapper;
    }

    @Tool(description = "Load full order JSON including status and lines. Always pass the active order id.")
    public String getOrder(@ToolParam(description = "Business order id") String orderId) {
        assertOrder(orderId);
        return orderClient.getOrder(orderId).toString();
    }

    @Tool(description =
            "Patch order: JSON with optional cardNumber, status, lines[{lineNumber, quantity?, fulfilmentNode?}]")
    public String changeOrder(
            @ToolParam(description = "Order id") String orderId,
            @ToolParam(description = "JSON body for ChangeOrderRequest") String updatesJson) {
        assertOrder(orderId);
        JsonNode n = orderClient.changeOrder(orderId, updatesJson);
        return n.toString();
    }

    @Tool(description = "Run mocked payment authorisation for the order (updates status).")
    public String authorizePayment(@ToolParam(description = "Order id") String orderId) {
        assertOrder(orderId);
        return orderClient.validatePayment(orderId).toString();
    }

    @Tool(description =
            "Schedule order lines against inventory; may set partially-scheduled or revert to payment-authorised if "
                    + "every line fails. On insufficient inventory, use getAvailableToPromise then changeOrder "
                    + "fulfilmentNode on failing lines and retry scheduleOrder.")
    public String scheduleOrder(@ToolParam(description = "Order id") String orderId) {
        assertOrder(orderId);
        return orderClient.schedule(orderId).toString();
    }

    @Tool(description = "Allocate quantity from onhand to allocated for item at fulfilment node.")
    public String allocateInventory(
            @ToolParam(description = "Item id") String itemId,
            @ToolParam(description = "Fulfilment node") String fulfilmentNode,
            @ToolParam(description = "Quantity") long quantity) {
        record Body(String itemId, String fulfilmentNode, long quantity) {}
        try {
            String json = objectMapper.writeValueAsString(new Body(itemId, fulfilmentNode, quantity));
            return inventoryClient.postAllocate(json);
        } catch (Exception e) {
            return "{\"error\":\"" + e.getMessage() + "\"}";
        }
    }

    @Tool(description = "Check inventory quantity for itemId, fulfilmentNode, bucket (onhand|allocated|reserved).")
    public String checkInventory(
            @ToolParam(description = "Item id") String itemId,
            @ToolParam(description = "Fulfilment node") String fulfilmentNode,
            @ToolParam(description = "Bucket") String bucket) {
        return inventoryClient.checkInventory(itemId, fulfilmentNode, bucket).toString();
    }

    @Tool(description =
            "ATP: JSON {\"itemIds\":[\"a\"]} OR {\"itemId\":\"x\",\"fulfilmentNode\":\"NODE\"} — returns availability.")
    public String getAvailableToPromise(@ToolParam(description = "JSON ATP request body") String atpRequestJson) {
        return inventoryClient.getAvailableToPromise(atpRequestJson).toString();
    }

    @Tool(description =
            "Semantic search over corporate policy using OpenAI embeddings (RAG). Use before compliance-sensitive advice.")
    public String searchPolicy(@ToolParam(description = "What to look up") String query) {
        return policyRagService.searchPolicy(query);
    }

    @Tool(description =
            "Ask the customer a question and pause autonomous execution until they reply in chat with the next message.")
    public String askCustomer(@ToolParam(description = "Question or instruction to show the customer") String message) {
        String oid = AgentRequestContext.requireOrderId();
        var st = stateStore.getOrInit(oid);
        st.setWaitingForUser(true);
        st.setPendingPrompt(message);
        throw new AskCustomerPendingException(oid, message);
    }

    @Tool(description = "Queue a demo customer notification (no external email in this build).")
    public String notifyCustomer(
            @ToolParam(description = "Order id") String orderId,
            @ToolParam(description = "Summary for the customer") String summary) {
        assertOrder(orderId);
        try {
            return objectMapper.writeValueAsString(
                    java.util.Map.of("orderId", orderId, "channel", "chat", "summary", summary, "status", "queued_demo"));
        } catch (Exception e) {
            return "{\"error\":\"" + e.getMessage() + "\"}";
        }
    }

    private void assertOrder(String orderId) {
        String expected = AgentRequestContext.requireOrderId();
        if (!expected.equals(orderId)) {
            throw new IllegalArgumentException("Tool orderId must match session orderId " + expected);
        }
    }
}
