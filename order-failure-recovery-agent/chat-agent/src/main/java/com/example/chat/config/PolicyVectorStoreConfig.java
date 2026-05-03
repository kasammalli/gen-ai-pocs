package com.example.chat.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/**
 * Loads classpath {@code policy/*.txt} (from {@code policy-content} jar), embeds with OpenAI, stores in memory.
 */
@Configuration
@ConditionalOnBean(EmbeddingModel.class)
public class PolicyVectorStoreConfig {

    @Bean
    VectorStore policyVectorStore(EmbeddingModel embeddingModel) throws IOException {
        SimpleVectorStore store = SimpleVectorStore.builder(embeddingModel).build();
        List<Document> docs = loadPolicyDocuments();
        if (!docs.isEmpty()) {
            store.add(docs);
        }
        return store;
    }

    private static List<Document> loadPolicyDocuments() throws IOException {
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        Resource[] resources = resolver.getResources("classpath*:policy/*.txt");
        List<Document> out = new ArrayList<>();
        for (Resource resource : resources) {
            String text = resource.getContentAsString(StandardCharsets.UTF_8);
            String name = resource.getFilename() != null ? resource.getFilename() : "policy";
            out.add(new Document(
                    text,
                    Map.of(
                            "source", name,
                            "kind", "policy")));
        }
        return out;
    }
}
