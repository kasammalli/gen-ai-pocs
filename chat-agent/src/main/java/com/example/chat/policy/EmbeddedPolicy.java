package com.example.chat.policy;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.util.StringUtils;

/** Demo policy snippets (aligned with policy-content files and MCP PolicyCatalog). */
public final class EmbeddedPolicy {

    private static final List<Entry> ENTRIES = List.of(
            new Entry(
                    "payment failure handling",
                    "If payment authorisation fails, do not ship. Ask the customer for an alternate card, "
                            + "update payment details, re-run validateOrderPayment, and only then continue scheduling."),
            new Entry(
                    "inventory unavailable",
                    "If scheduling fails or order becomes partially-scheduled, consult ATP by item and node, "
                            + "consider changing fulfilment node on affected lines, then re-run scheduleOrder."),
            new Entry(
                    "shipping gate",
                    "Never ship while status is payment-authorisation-failed or partially-scheduled; resolve first."),
            new Entry(
                    "order status lifecycle",
                    "Statuses include created, payment-authorised, payment-authorisation-failed, scheduled, "
                            + "partially-scheduled, shipped, delivered. Use getOrderStatus before advising next steps."),
            new Entry(
                    "schedule order retry",
                    "On partially-scheduled, retry scheduleOrder for remaining lines after fixing inventory or nodes."),
            new Entry(
                    "payment mock demo",
                    "Order service mock performs authorisation; one demo PAN always fails; do not log full PANs."),
            new Entry(
                    "inventory buckets atp",
                    "Buckets onhand, allocated, reserved. Use getAvailableToPromise bulk or single pair as needed."),
            new Entry(
                    "observability security",
                    "Correlate with orderId in summaries; no full card numbers in logs or transcripts."),
            new Entry(
                    "customer communication",
                    "Use in-chat summaries and askCustomer when required; external notify may be absent in demo."),
            new Entry(
                    "general",
                    "Always correlate actions with the active order id and explain next steps to the customer."));

    private EmbeddedPolicy() {}

    public static String search(String query) {
        List<Entry> out = new ArrayList<>();
        if (StringUtils.hasText(query)) {
            String q = query.toLowerCase(Locale.ROOT);
            for (Entry e : ENTRIES) {
                if (e.title.contains(q) || e.body.toLowerCase(Locale.ROOT).contains(q)) {
                    out.add(e);
                }
            }
        }
        if (out.isEmpty()) {
            out.addAll(ENTRIES);
        }
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < out.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            Entry e = out.get(i);
            sb.append("{\"id\":\"")
                    .append(e.title.replace("\"", "\\\""))
                    .append("\",\"excerpt\":\"")
                    .append(e.body.replace("\\", "\\\\").replace("\"", "\\\""))
                    .append("\"}");
        }
        sb.append("]");
        return sb.toString();
    }

    private record Entry(String title, String body) {}
}
