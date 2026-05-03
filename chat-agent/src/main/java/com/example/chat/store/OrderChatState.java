package com.example.chat.store;

import java.util.ArrayList;
import java.util.List;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.UserMessage;

/**
 * Continuation state after {@code askCustomer} plus transcript for LLM turns (bounded).
 */
public class OrderChatState {

    private static final int MAX_TRANSCRIPT_MESSAGES = 36;

    private boolean waitingForUser;
    private String pendingPrompt;

    private final List<Message> transcript = new ArrayList<>();

    public boolean isWaitingForUser() {
        return waitingForUser;
    }

    public void setWaitingForUser(boolean waitingForUser) {
        this.waitingForUser = waitingForUser;
    }

    public String getPendingPrompt() {
        return pendingPrompt;
    }

    public void setPendingPrompt(String pendingPrompt) {
        this.pendingPrompt = pendingPrompt;
    }

    public void clearWait() {
        this.waitingForUser = false;
        this.pendingPrompt = null;
    }

    /** Snapshot for prompt construction (copied list). */
    public List<Message> copyTranscript() {
        return List.copyOf(transcript);
    }

    public void appendTranscript(UserMessage user, AssistantMessage assistant) {
        transcript.add(user);
        transcript.add(assistant);
        trimTranscript();
    }

    /** Append only user side when the assistant response did not complete (e.g. askCustomer suspend). */
    public void appendUserOnly(UserMessage user) {
        transcript.add(user);
        trimTranscript();
    }

    private void trimTranscript() {
        while (transcript.size() > MAX_TRANSCRIPT_MESSAGES) {
            transcript.remove(0);
        }
    }
}
