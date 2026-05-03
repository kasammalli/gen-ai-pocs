package com.example.chat.policy;

import java.util.List;
import java.util.stream.Collectors;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Semantic policy search using OpenAI embeddings + {@link VectorStore}.
 * Falls back to keyword policy when the vector store is not configured.
 */
@Service
public class PolicyRagService {

    private final VectorStore vectorStore;

    public PolicyRagService(@Autowired(required = false) VectorStore policyVectorStore) {
        this.vectorStore = policyVectorStore;
    }

    public String searchPolicy(String query) {
        if (vectorStore == null) {
            return EmbeddedPolicy.search(query);
        }
        SearchRequest req = SearchRequest.builder().query(query).topK(4).build();
        List<Document> docs = vectorStore.similaritySearch(req);
        if (docs.isEmpty()) {
            return EmbeddedPolicy.search(query);
        }
        return docs.stream()
                .map(d -> {
                    String meta = d.getMetadata() != null ? d.getMetadata().getOrDefault("source", "?").toString() : "?";
                    return "[source:" + meta + "]\n" + d.getText();
                })
                .collect(Collectors.joining("\n\n---\n\n"));
    }
}
