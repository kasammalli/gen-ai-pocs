package com.example.chat.service;

public record ChatTurnResult(boolean waiting, String prompt, String assistantMessage) {

    public static ChatTurnResult waiting(String prompt) {
        return new ChatTurnResult(true, prompt, null);
    }

    public static ChatTurnResult waitingWithPolicy(String prompt, String policyJson) {
        return new ChatTurnResult(true, prompt, "Policy context: " + policyJson);
    }

    public static ChatTurnResult reply(String text) {
        return new ChatTurnResult(false, null, text);
    }
}
