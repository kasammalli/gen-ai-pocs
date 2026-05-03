package com.example.chat.service;

import com.example.chat.client.InventoryServiceClient;
import com.example.chat.client.OrderServiceClient;
import com.example.chat.policy.EmbeddedPolicy;
import com.example.chat.store.OrderChatState;
import com.example.chat.store.OrderScopedStateStore;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

@Service
public class RecoveryChatService {

    private static final String PAYMENT_FAILED = "payment-authorisation-failed";
    private static final String PAYMENT_OK = "payment-authorised";
    private static final String PARTIAL = "partially-scheduled";
    private static final String SCHEDULED = "scheduled";

    private final OrderScopedStateStore stateStore;
    private final OrderServiceClient orderClient;
    private final InventoryServiceClient inventoryClient;

    public RecoveryChatService(
            OrderScopedStateStore stateStore,
            OrderServiceClient orderClient,
            InventoryServiceClient inventoryClient) {
        this.stateStore = stateStore;
        this.orderClient = orderClient;
        this.inventoryClient = inventoryClient;
    }

    public ChatTurnResult handle(String orderId, String userMessage) {
        OrderChatState st = stateStore.getOrInit(orderId);
        String msg = userMessage == null ? "" : userMessage.trim();

        if (st.isWaitingForUser()) {
            return resumeAfterAsk(orderId, st, msg);
        }

        JsonNode order = orderClient.getOrder(orderId);
        String status = order.path("status").asText();

        if ("created".equals(status)) {
            orderClient.validatePayment(orderId);
            order = orderClient.getOrder(orderId);
            status = order.path("status").asText();
        }

        if (PAYMENT_FAILED.equals(status)) {
            return askPayment(orderId, st);
        }

        if (!PAYMENT_OK.equals(status)) {
            return ChatTurnResult.reply(
                    "Order status is `" + status + "`. Automated recovery expects `payment-authorised` after validation.");
        }

        return continueScheduling(orderId, order);
    }

    private ChatTurnResult resumeAfterAsk(String orderId, OrderChatState st, String msg) {
        if (!StringUtils.hasText(msg)) {
            return ChatTurnResult.waiting(st.getPendingPrompt());
        }
        String policy = EmbeddedPolicy.search("payment failure handling");
        String newCard = msg.replaceAll("\\s", "");
        orderClient.changeOrder(orderId, "{\"cardNumber\":\"" + newCard + "\"}");
        orderClient.validatePayment(orderId);
        JsonNode order = orderClient.getOrder(orderId);
        st.clearWait();
        String status = order.path("status").asText();
        if (PAYMENT_FAILED.equals(status)) {
            return ChatTurnResult.reply(
                    "Payment still declined for this demo card. Try a non-decline card. Policy: " + policy);
        }
        if (!PAYMENT_OK.equals(status)) {
            return ChatTurnResult.reply("Unexpected status after payment: " + status);
        }
        return continueScheduling(orderId, order);
    }

    private ChatTurnResult askPayment(String orderId, OrderChatState st) {
        String prompt =
                "Payment authorisation failed. Provide a replacement card number (PAN). Demo decline PAN is 4000000000000341; any other test PAN authorises.";
        st.setWaitingForUser(true);
        st.setPendingPrompt(prompt);
        String snippet = EmbeddedPolicy.search("payment failure handling");
        return ChatTurnResult.waitingWithPolicy(prompt, snippet);
    }

    private ChatTurnResult continueScheduling(String orderId, JsonNode order) {
        String cur = order.path("status").asText();
        if (SCHEDULED.equals(cur) || "shipped".equals(cur) || "delivered".equals(cur)) {
            return ChatTurnResult.reply("Order already progressed beyond scheduling (status: " + cur + ").");
        }

        JsonNode scheduleResult = orderClient.schedule(orderId);
        JsonNode orderAfter = orderClient.getOrder(orderId);
        String orderStatus =
                scheduleResult.path("status").asText(orderAfter.path("status").asText(""));

        if (SCHEDULED.equals(orderStatus)) {
            return ChatTurnResult.reply("Order fully scheduled. notifyCustomer would fire here. Status: scheduled.");
        }

        Set<Integer> failedLines = failedLineNumbers(scheduleResult);
        boolean hadFailures = !failedLines.isEmpty();

        boolean shouldTryReroute =
                PARTIAL.equals(orderStatus) || (PAYMENT_OK.equals(orderStatus) && hadFailures);

        if (shouldTryReroute && !(PARTIAL.equals(orderStatus) && failedLines.isEmpty())) {
            ChatTurnResult rerouted = tryRerouteUsingAtp(orderId, orderAfter, failedLines, orderStatus);
            if (rerouted != null) {
                return rerouted;
            }
        }

        if (PARTIAL.equals(orderStatus)) {
            String invPolicy = EmbeddedPolicy.search("inventory unavailable");
            List<String> itemIds = extractItemIds(orderAfter);
            String atpBody = atpRequestBody(itemIds);
            JsonNode atp = inventoryClient.getAvailableToPromise(atpBody);
            return ChatTurnResult.reply(
                    "Order is partially-scheduled; could not find a single fulfilment node that covers every line. "
                            + "Policy: "
                            + invPolicy
                            + " ATP: "
                            + atp);
        }

        return ChatTurnResult.reply("Scheduling outcome: " + scheduleResult);
    }

    /**
     * When some or all lines fail allocation, find a fulfilment node where every line has enough ATP,
     * update only failed lines' nodes (or all lines if everything failed), then schedule again.
     */
    private ChatTurnResult tryRerouteUsingAtp(
            String orderId, JsonNode orderAfter, Set<Integer> failedLines, String orderStatusBeforePatch) {
        List<String> itemIds = extractItemIds(orderAfter);
        String atpBody = atpRequestBody(itemIds);
        JsonNode atp = inventoryClient.getAvailableToPromise(atpBody);

        Set<Integer> linesToPatch =
                PARTIAL.equals(orderStatusBeforePatch) ? failedLines : allLineNumbers(orderAfter);
        if (linesToPatch.isEmpty()) {
            return null;
        }

        String node = pickNodeCoveringLines(atp, orderAfter, linesToPatch);
        if (node == null) {
            return null;
        }

        applyFulfilmentNodeToLines(orderId, orderAfter, node, linesToPatch);

        JsonNode second = orderClient.schedule(orderId);
        String st2 = second.path("status").asText(orderClient.getOrder(orderId).path("status").asText(""));
        if (SCHEDULED.equals(st2)) {
            String invPolicy = EmbeddedPolicy.search("inventory unavailable");
            return ChatTurnResult.reply(
                    "Inventory was insufficient at the original node(s). ATP picked node `"
                            + node
                            + "` that can cover all lines; lines updated and scheduling succeeded. "
                            + invPolicy);
        }
        return null;
    }

    private static String atpRequestBody(List<String> itemIds) {
        if (itemIds.isEmpty()) {
            return "{}";
        }
        return "{\"itemIds\":"
                + itemIds.stream().map(s -> "\"" + s + "\"").collect(Collectors.joining(",", "[", "]"))
                + "}";
    }

    private static Set<Integer> failedLineNumbers(JsonNode scheduleResult) {
        Set<Integer> out = new LinkedHashSet<>();
        JsonNode lines = scheduleResult.path("lines");
        if (!lines.isArray()) {
            return out;
        }
        for (JsonNode line : lines) {
            if (!line.path("success").asBoolean(true)) {
                out.add(line.path("lineNumber").asInt());
            }
        }
        return out;
    }

    private static Set<Integer> allLineNumbers(JsonNode order) {
        Set<Integer> out = new LinkedHashSet<>();
        JsonNode lines = order.path("lines");
        if (!lines.isArray()) {
            return out;
        }
        for (JsonNode line : lines) {
            out.add(line.path("lineNumber").asInt());
        }
        return out;
    }

    /**
     * Choose a fulfilment node where each targeted line has available ATP &gt;= that line's quantity (one node for the
     * lines we are about to repoint).
     */
    private static String pickNodeCoveringLines(JsonNode atp, JsonNode order, Set<Integer> lineNumbers) {
        Set<String> nodes = new LinkedHashSet<>();
        JsonNode rows = atp.path("rows");
        if (rows.isArray()) {
            for (JsonNode row : rows) {
                nodes.add(row.path("fulfilmentNode").asText());
            }
        }
        if (nodes.isEmpty()) {
            return null;
        }

        String bestNode = null;
        long bestMinSpare = Long.MIN_VALUE;
        for (String node : nodes) {
            long minSpare = Long.MAX_VALUE;
            boolean viable = true;
            JsonNode lines = order.path("lines");
            if (!lines.isArray()) {
                return null;
            }
            for (JsonNode line : lines) {
                int ln = line.path("lineNumber").asInt();
                if (!lineNumbers.contains(ln)) {
                    continue;
                }
                String itemId = line.path("itemId").asText();
                long need = line.path("quantity").asLong();
                long av = availableFor(atp, itemId, node);
                if (av < need) {
                    viable = false;
                    break;
                }
                minSpare = Math.min(minSpare, av - need);
            }
            if (viable && minSpare >= bestMinSpare) {
                bestMinSpare = minSpare;
                bestNode = node;
            }
        }
        return bestNode;
    }

    private static long availableFor(JsonNode atp, String itemId, String node) {
        JsonNode rows = atp.path("rows");
        if (!rows.isArray()) {
            return 0;
        }
        for (JsonNode row : rows) {
            if (itemId.equals(row.path("itemId").asText()) && node.equals(row.path("fulfilmentNode").asText())) {
                return row.path("availableQuantity").asLong();
            }
        }
        return 0;
    }

    private void applyFulfilmentNodeToLines(String orderId, JsonNode order, String node, Set<Integer> lineNumbers) {
        if (lineNumbers.isEmpty()) {
            return;
        }
        JsonNode lines = order.path("lines");
        if (!lines.isArray()) {
            return;
        }
        StringBuilder patch = new StringBuilder("{\"lines\":[");
        int i = 0;
        for (JsonNode line : lines) {
            int ln = line.path("lineNumber").asInt();
            if (!lineNumbers.contains(ln)) {
                continue;
            }
            if (i++ > 0) {
                patch.append(',');
            }
            patch.append("{\"lineNumber\":").append(ln).append(",\"fulfilmentNode\":\"").append(node).append("\"}");
        }
        patch.append("]}");
        if (i == 0) {
            return;
        }
        orderClient.changeOrder(orderId, patch.toString());
    }

    private static List<String> extractItemIds(JsonNode order) {
        JsonNode lines = order.path("lines");
        List<String> ids = new ArrayList<>();
        if (lines.isArray()) {
            for (JsonNode line : lines) {
                ids.add(line.path("itemId").asText());
            }
        }
        return ids.stream().distinct().collect(Collectors.toList());
    }
}
