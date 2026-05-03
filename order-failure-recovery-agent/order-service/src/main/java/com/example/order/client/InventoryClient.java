package com.example.order.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

@Component
public class InventoryClient {

    private final WebClient webClient;

    public InventoryClient(@Value("${inventory.base-url}") String baseUrl) {
        this.webClient = WebClient.builder().baseUrl(baseUrl).build();
    }

    public void allocate(String itemId, String fulfilmentNode, long quantity) {
        record AllocateBody(String itemId, String fulfilmentNode, long quantity) {}
        webClient
                .post()
                .uri("/api/inventory/allocate")
                .bodyValue(new AllocateBody(itemId, fulfilmentNode, quantity))
                .exchangeToMono(res -> {
                    HttpStatusCode st = res.statusCode();
                    if (st.is2xxSuccessful()) {
                        return res.releaseBody().then(Mono.empty());
                    }
                    if (st.value() == 400) {
                        return Mono.error(new AllocationException("Insufficient inventory"));
                    }
                    return Mono.error(new AllocationException("Inventory error: " + st.value()));
                })
                .block();
    }

    public static class AllocationException extends RuntimeException {
        public AllocationException(String message) {
            super(message);
        }
    }
}
