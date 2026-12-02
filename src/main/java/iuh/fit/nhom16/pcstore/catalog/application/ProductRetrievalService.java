package iuh.fit.nhom16.pcstore.catalog.application;

import iuh.fit.nhom16.pcstore.ai.AiFailure;
import iuh.fit.nhom16.pcstore.ai.CriteriaParser;
import iuh.fit.nhom16.pcstore.ai.vector.ProductVectorIngestionService;
import iuh.fit.nhom16.pcstore.ai.vector.ProductVectorStore;
import iuh.fit.nhom16.pcstore.catalog.api.dto.StoreProduct;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Vectors supply relevance only. Product facts always come from the current catalog. */
@Service
public class ProductRetrievalService {
    private static final long CACHE_TTL_MS = 15 * 60_000L;
    private static final int MAX_CACHE_SIZE = 300;
    private record CachedRank(Map<String, Integer> rank, long expiresAt) {}

    private final ProductVectorStore vectors;
    private final ProductVectorIngestionService ingestion;
    private final Map<String, CachedRank> rankCache = new ConcurrentHashMap<>();
    private boolean persistentChecked;

    public ProductRetrievalService(ProductVectorStore vectors, ProductVectorIngestionService ingestion) {
        this.vectors=vectors; this.ingestion=ingestion;
    }

    public List<StoreProduct> rank(String query, List<StoreProduct> current) {
        ensureIndex();
        String cacheKey = CriteriaParser.normalize(query == null ? "" : query).trim().replaceAll("\\s+", " ");
        long now = System.currentTimeMillis();
        CachedRank cached = cacheKey.isBlank() ? null : rankCache.get(cacheKey);
        Map<String, Integer> rank;
        if (cached != null && cached.expiresAt() > now) {
            rank = cached.rank();
        } else {
            var documents = vectors.similaritySearch(SearchRequest.builder().query(query).topK(200)
                    .similarityThreshold(0).build());
            if (documents == null || documents.isEmpty())
                throw new AiFailure(503, "VECTOR_INDEX_EMPTY", "Chưa có dữ liệu vector sản phẩm. Vui lòng đồng bộ chỉ mục rồi thử lại.");
            Map<String, Integer> computed = new LinkedHashMap<>();
            for (var document : documents) {
                Object id = document.getMetadata().get("productId");
                if (id != null) computed.putIfAbsent(id.toString(), computed.size());
            }
            rank = Map.copyOf(computed);
            if (!cacheKey.isBlank()) {
                if (rankCache.size() >= MAX_CACHE_SIZE) rankCache.clear();
                rankCache.put(cacheKey, new CachedRank(rank, now + CACHE_TTL_MS));
            }
        }
        // Include unmatched catalog rows: hard filters and completeness must not depend on top-K recall.
        return current.stream().sorted(Comparator.comparingInt(p -> rank.getOrDefault(p.id(), Integer.MAX_VALUE))).toList();
    }

    public void clearCache() { rankCache.clear(); }

    private synchronized void ensureIndex() {
        if(!vectors.isPersistent() && vectors.memoryDocumentCount()==0) ingestion.reindexAll();
        else if(vectors.isPersistent() && !persistentChecked) {
            // Persistent synchronization is hash-based and only embeds changed products.
            ingestion.reindexAll(); persistentChecked=true;
        }
    }
}
