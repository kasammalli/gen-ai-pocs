package com.example.mcp.tools;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.Optional;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * MCP tools mapping to Order and Inventory REST APIs (see docs/MASTER_SPEC.md).
 */
@Service
public class OrderRecoveryMcpTools {

    private final WebClient orderClient;
    private final WebClient inventoryClient;
    private final Optional<WebClient> chatAgentPolicyClient;
    private final ObjectMapper objectMapper;

    public OrderRecoveryMcpTools(
            @Value("${services.order-base-url}") String orderBaseUrl,
            @Value("${services.inventory-base-url}") String inventoryBaseUrl,
            @Value("${policy.chat-agent-base-url:}") String chatAgentBaseUrl,
            ObjectMapper objectMapper) {
        this.orderClient = WebClient.builder().baseUrl(orderBaseUrl).build();
        this.inventoryClient = WebClient.builder().baseUrl(inventoryBaseUrl).build();
        this.objectMapper = objectMapper;
        if (StringUtils.hasText(chatAgentBaseUrl)) {
            this.chatAgentPolicyClient = Optional.of(WebClient.builder().baseUrl(chatAgentBaseUrl).build());
        } else {
            this.chatAgentPolicyClient = Optional.empty();
        }
    }

    @Tool(description = "Load full order details including status and lines")
    public String getOrder(@ToolParam(description = "Order id (business order number)") String orderId) {
        return orderClient.get().uri("/api/orders/{id}", orderId).retrieve().bodyToMono(String.class).block();
    }

    @Tool(description = "Apply partial updates to an order: JSON body with optional cardNumber, status, lines[{lineNumber, quantity?, fulfilmentNode?}]")
    public String changeOrder(
            @ToolParam(description = "Order id") String orderId,
            @ToolParam(description = "JSON patch matching ChangeOrderRequest") String updatesJson) {
        return orderClient
                .patch()
                .uri("/api/orders/{id}", orderId)
                .bodyValue(parseJson(updatesJson))
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    @Tool(description = "Run mocked payment authorisation and update order status")
    public String authorizePayment(@ToolParam(description = "Order id") String orderId) {
        return orderClient
                .post()
                .uri("/api/orders/{id}/validate-payment", orderId)
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    @Tool(description = "Allocate inventory from onhand to allocated for item at fulfilment node")
    public String allocateInventory(
            @ToolParam(description = "Item id") String itemId,
            @ToolParam(description = "Fulfilment node") String fulfilmentNode,
            @ToolParam(description = "Quantity") long quantity) {
        Map<String, Object> body = Map.of("itemId", itemId, "fulfilmentNode", fulfilmentNode, "quantity", quantity);
        return inventoryClient
                .post()
                .uri("/api/inventory/allocate")
                .bodyValue(body)
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    @Tool(description = "Check quantity for itemId, fulfilmentNode, bucket (onhand|allocated|reserved)")
    public String checkInventory(
            @ToolParam(description = "Item id") String itemId,
            @ToolParam(description = "Fulfilment node") String fulfilmentNode,
            @ToolParam(description = "Bucket name") String bucket) {
        return inventoryClient
                .get()
                .uri(uriBuilder -> uriBuilder
                        .path("/api/inventory/check")
                        .queryParam("itemId", itemId)
                        .queryParam("fulfilmentNode", fulfilmentNode)
                        .queryParam("bucket", bucket)
                        .build())
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    @Tool(description =
            "ATP: pass JSON {\"itemIds\":[\"a\",\"b\"]} OR {\"itemId\":\"x\",\"fulfilmentNode\":\"NODE\"}")
    public String getAvailableToPromise(@ToolParam(description = "JSON ATP request") String atpRequestJson) {
        return inventoryClient
                .post()
                .uri("/api/inventory/atp")
                .bodyValue(parseJson(atpRequestJson))
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    @Tool(description = "Schedule order lines against inventory; may yield partially-scheduled status")
    public String scheduleOrder(@ToolParam(description = "Order id") String orderId) {
        return orderClient
                .post()
                .uri("/api/orders/{id}/schedule", orderId)
                .retrieve()
                .bodyToMono(String.class)
                .block();
    }

    @Tool(description =
            "Semantic policy search (OpenAI embeddings via chat-agent when configured); otherwise keyword fallback.")
    public String searchPolicy(@ToolParam(description = "Natural language query") String query) {
        return chatAgentPolicyClient
                .map(c -> c.get()
                        .uri(uriBuilder -> uriBuilder
                                .path("/api/policy/search")
                                .queryParam("q", query)
                                .build())
                        .retrieve()
                        .bodyToMono(String.class)
                        .block())
                .orElseGet(() -> PolicyCatalog.search(query));
    }

    @Tool(description = "Notify customer (demo): logs recommendation to confirm via chat or email template")
    public String notifyCustomer(
            @ToolParam(description = "Order id") String orderId,
            @ToolParam(description = "Short notification summary") String summary) {
        return "{\"orderId\":\""
                + orderId
                + "\",\"channel\":\"chat\",\"summary\":\""
                + summary.replace("\"", "\\\"")
                + "\",\"status\":\"queued_demo\"}";
    }

    private JsonNode parseJson(String raw) {
        try {
            return objectMapper.readTree(raw);
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid JSON: " + e.getMessage());
        }
    }
}
