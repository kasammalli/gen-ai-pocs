package com.example.chat.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
public class OrderServiceClient {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    public OrderServiceClient(@Value("${services.order-base-url}") String baseUrl, ObjectMapper objectMapper) {
        this.webClient = WebClient.builder().baseUrl(baseUrl).build();
        this.objectMapper = objectMapper;
    }

    public JsonNode getOrder(String orderId) {
        String json = webClient.get().uri("/api/orders/{id}", orderId).retrieve().bodyToMono(String.class).block();
        return parse(json);
    }

    public JsonNode changeOrder(String orderId, String patchJson) {
        try {
            JsonNode body = objectMapper.readTree(patchJson);
            String json = webClient
                    .patch()
                    .uri("/api/orders/{id}", orderId)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();
            return parse(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    public JsonNode validatePayment(String orderId) {
        String json = webClient
                .post()
                .uri("/api/orders/{id}/validate-payment", orderId)
                .retrieve()
                .bodyToMono(String.class)
                .block();
        return parse(json);
    }

    public JsonNode schedule(String orderId) {
        String json = webClient
                .post()
                .uri("/api/orders/{id}/schedule", orderId)
                .retrieve()
                .bodyToMono(String.class)
                .block();
        return parse(json);
    }

    private JsonNode parse(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
