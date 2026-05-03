package com.example.mcp.tools;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.util.StringUtils;

/**
 * In-memory “RAG” for demo; replace with vector store in production.
 */
public final class PolicyCatalog {

    private static final List<PolicyRecord> POLICIES = List.of(
            new PolicyRecord(
                    "payment failure handling",
                    "If payment authorisation fails, do not ship. Ask the customer for an alternate card, "
                            + "update payment details, re-run validateOrderPayment, and only then continue scheduling."),
            new PolicyRecord(
                    "inventory unavailable",
                    "If scheduling fails or order becomes partially-scheduled, consult ATP by item and node, "
                            + "consider changing fulfilment node on affected lines, then re-run scheduling."),
            new PolicyRecord(
                    "shipping gate",
                    "Never ship while status is payment-authorisation-failed or partially-scheduled; resolve first."),
            new PolicyRecord(
                    "order status lifecycle",
                    "Statuses include created, payment-authorised, payment-authorisation-failed, scheduled, "
                            + "partially-scheduled, shipped, delivered. Use getOrderStatus before advising next steps."),
            new PolicyRecord(
                    "schedule order retry",
                    "On partially-scheduled, retry scheduleOrder for remaining lines after fixing inventory or nodes."),
            new PolicyRecord(
                    "payment mock demo",
                    "Order service mock performs authorisation; one demo PAN always fails; do not log full PANs."),
            new PolicyRecord(
                    "inventory buckets atp",
                    "Buckets onhand, allocated, reserved. Use getAvailableToPromise bulk or single pair as needed."),
            new PolicyRecord(
                    "observability security",
                    "Correlate with orderId in summaries; no full card numbers in logs or transcripts."),
            new PolicyRecord(
                    "customer communication",
                    "Use in-chat summaries and askCustomer when required; external notify may be absent in demo."),
            new PolicyRecord(
                    "general",
                    "Always correlate actions with the active order id and explain next steps to the customer."));

    private PolicyCatalog() {}

    public static String search(String query) {
        List<PolicyRecord> out = new ArrayList<>();
        if (StringUtils.hasText(query)) {
            String q = query.toLowerCase(Locale.ROOT);
            for (PolicyRecord p : POLICIES) {
                if (p.key().contains(q) || p.text().toLowerCase(Locale.ROOT).contains(q)
                        || q.contains("payment") && p.key().contains("payment")
                        || q.contains("inventory") && p.key().contains("inventory")
                        || q.contains("ship") && p.key().contains("shipping")
                        || q.contains("status") && p.key().contains("status")
                        || q.contains("schedule") && p.key().contains("schedule")
                        || q.contains("atp") && p.key().contains("atp")
                        || q.contains("mock") && p.key().contains("mock")
                        || q.contains("log") && p.key().contains("observability")
                        || q.contains("notify") && p.key().contains("communication")) {
                    out.add(p);
                }
            }
        }
        if (out.isEmpty()) {
            out.addAll(POLICIES);
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            PolicyRecord p = out.get(i);
            sb.append("{\"id\":\"").append(escape(p.key())).append("\",\"excerpt\":\"").append(escape(p.text())).append("\"}");
        }
        sb.append("]");
        return sb.toString();
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private record PolicyRecord(String key, String text) {}
}
