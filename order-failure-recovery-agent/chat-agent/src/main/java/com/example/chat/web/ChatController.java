package com.example.chat.web;

import com.example.chat.service.ChatOrchestrationService;
import com.example.chat.service.ChatTurnResult;
import jakarta.validation.constraints.NotBlank;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chat")
public class ChatController {

    private final ChatOrchestrationService chatOrchestrationService;

    public ChatController(ChatOrchestrationService chatOrchestrationService) {
        this.chatOrchestrationService = chatOrchestrationService;
    }

    @PostMapping
    public ChatResponse chat(@RequestBody ChatRequest req) {
        ChatTurnResult r = chatOrchestrationService.handle(req.orderId(), req.message());
        return new ChatResponse(req.orderId(), r.waiting(), r.prompt(), r.assistantMessage());
    }

    public record ChatRequest(@NotBlank String orderId, String message) {}

    public record ChatResponse(String orderId, boolean waiting, String prompt, String assistantMessage) {}
}
