package com.example.chat.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
public class InventoryServiceClient {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    public InventoryServiceClient(@Value("${services.inventory-base-url}") String baseUrl, ObjectMapper objectMapper) {
        this.webClient = WebClient.builder().baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    public JsonNode getAvailableToPromise(String jsonBody) {
        try {
            JsonNode body = objectMapper.readTree(jsonBody);
            String json = webClient
                    .post()
                    .uri("/api/inventory/atp")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public String postAllocate(String jsonBody) {
        try {
            JsonNode body = objectMapper.readTree(jsonBody);
            return webClient
                    .post()
                    .uri("/api/inventory/allocate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();
        } catch (Exception e) {
            return "{\"error\":\"" + e.getMessage().replace("\"", "'") + "\"}";
        }
    }

    public JsonNode checkInventory(String itemId, String fulfilmentNode, String bucket) {
        String json = webClient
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
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
