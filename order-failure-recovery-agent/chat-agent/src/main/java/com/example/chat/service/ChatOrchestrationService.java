package com.example.chat.service;

import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

/**
 * Uses Embabel {@link com.embabel.agent.api.common.Ai} when present; otherwise scripted flow.
 */
@Service
public class ChatOrchestrationService {

    private final Optional<EmbabelOrderRecoveryService> embabel;
    private final RecoveryChatService scripted;

    public ChatOrchestrationService(
            ObjectProvider<EmbabelOrderRecoveryService> embabelProvider, RecoveryChatService scripted) {
        this.embabel = Optional.ofNullable(embabelProvider.getIfAvailable());
        this.scripted = scripted;
    }

    public ChatTurnResult handle(String orderId, String message) {
        return embabel.map(s -> s.handle(orderId, message)).orElseGet(() -> scripted.handle(orderId, message));
    }
}
