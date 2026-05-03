package com.example.chat.service;

import com.example.chat.agent.AgentRequestContext;
import com.example.chat.agent.AskCustomerPendingException;
import com.example.chat.agent.OrderRecoveryAgentTools;
import com.example.chat.store.OrderChatState;
import com.example.chat.store.OrderScopedStateStore;
import com.embabel.agent.api.common.Ai;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.stereotype.Service;

/**
 * Embabel {@link com.embabel.agent.api.common.Ai} + Spring AI {@link org.springframework.ai.tool.annotation.Tool} methods on
 * {@link OrderRecoveryAgentTools} for autonomous recovery (see Embabel user guide §3.8–3.9).
 */
@Service
@ConditionalOnBean(Ai.class)
public class EmbabelOrderRecoveryService {

    private final Ai ai;
    private final OrderRecoveryAgentTools tools;
    private final OrderScopedStateStore stateStore;

    public EmbabelOrderRecoveryService(Ai ai, OrderRecoveryAgentTools tools, OrderScopedStateStore stateStore) {
        this.ai = ai;
        this.tools = tools;
        this.stateStore = stateStore;
    }

    public ChatTurnResult handle(String orderId, String userMessage) {
        AgentRequestContext.setOrderId(orderId);
        OrderChatState st = stateStore.getOrInit(orderId);
        final String userContent;
        if (st.isWaitingForUser()) {
            String pending = st.getPendingPrompt();
            userContent =
                    "The customer is replying to your previous question: \"" + pending + "\".\nTheir message:\n"
                            + (userMessage != null ? userMessage : "");
            st.clearWait();
        } else {
            userContent = userMessage != null ? userMessage : "";
        }

        try {
            String prompt = buildConversationPrompt(orderId, st, userContent);
            String text = ai.withDefaultLlm().withToolObject(tools).generateText(prompt);

            st.appendTranscript(new UserMessage(userContent), new AssistantMessage(text));
            return ChatTurnResult.reply(text);
        } catch (AskCustomerPendingException e) {
            st.appendUserOnly(new UserMessage(userContent));
            return ChatTurnResult.waiting(e.getPromptToCustomer());
        } catch (Exception ex) {
            Throwable t = ex;
            while (t != null) {
                if (t instanceof AskCustomerPendingException ac) {
                    st.appendUserOnly(new UserMessage(userContent));
                    return ChatTurnResult.waiting(ac.getPromptToCustomer());
                }
                t = t.getCause();
            }
            return ChatTurnResult.reply("Agent error: " + ex.getMessage());
        } finally {
            AgentRequestContext.clear();
        }
    }

    private static String buildConversationPrompt(String orderId, OrderChatState st, String userContent) {
        StringBuilder sb = new StringBuilder();
        sb.append(
                """
                You are an autonomous order-recovery agent. Active order id: %s.
                Pass this orderId into every tool that requires it.
                Use tools to inspect orders, inventory, policy (searchPolicy uses embeddings), payment, and scheduling.
                Call askCustomer only when you need information only the human can provide (e.g. alternate payment).
                Demo decline PAN: 4000000000000341; other PANs typically authorise in this demo.
                If scheduleOrder reports insufficient inventory or leaves lines unscheduled, call getAvailableToPromise
                (bulk itemIds from the order lines) to find fulfilment nodes with enough ATP, then changeOrder to move
                only the failing lines (or all lines if every allocation failed) to a node that can cover quantities,
                and call scheduleOrder again. Do not stop at the first insufficient message if another node can supply stock.
                """
                        .formatted(orderId));
        sb.append("\n\nConversation so far:\n");
        for (Message m : st.copyTranscript()) {
            sb.append(role(m)).append(": ").append(m.getText()).append('\n');
        }
        sb.append("\nCurrent user message:\n").append(userContent);
        return sb.toString();
    }

    private static String role(Message m) {
        if (m instanceof UserMessage) {
            return "User";
        }
        if (m instanceof AssistantMessage) {
            return "Assistant";
        }
        return "Message";
    }
}
