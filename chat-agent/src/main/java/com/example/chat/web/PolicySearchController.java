package com.example.chat.web;

import com.example.chat.policy.PolicyRagService;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/policy")
public class PolicySearchController {

    private final PolicyRagService policyRagService;

    public PolicySearchController(PolicyRagService policyRagService) {
        this.policyRagService = policyRagService;
    }

    /** Embedding-backed policy RAG for MCP or external tools (when OpenAI is configured). */
    @GetMapping("/search")
    public Map<String, Object> search(@RequestParam("q") String query) {
        String excerpts = policyRagService.searchPolicy(query);
        return Map.of("query", query, "policyExcerpts", excerpts);
    }
}
