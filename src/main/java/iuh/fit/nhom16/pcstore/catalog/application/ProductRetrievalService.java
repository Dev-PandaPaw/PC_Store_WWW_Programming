package iuh.fit.nhom16.pcstore.catalog.application;

import iuh.fit.nhom16.pcstore.ai.AiFailure;
import iuh.fit.nhom16.pcstore.ai.CriteriaParser;
import iuh.fit.nhom16.pcstore.ai.vector.ProductVectorIngestionService;
import iuh.fit.nhom16.pcstore.ai.vector.ProductVectorStore;
import iuh.fit.nhom16.pcstore.catalog.api.dto.StoreProduct;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Vectors supply relevance only. Product facts always come from the current catalog. */
@Service
public class ProductRetrievalService {
    private static final long CACHE_TTL_MS = 15 * 60_000L;
    private static final int MAX_CACHE_SIZE = 300;
    public record CatalogEvidence(List<StoreProduct> products, Map<String, String> documentIds) {}
    private record SearchKey(String query, List<String> eligibleIds) {}
    private record Hits(Map<String, Integer> rank, Map<String, String> documentIds, long expiresAt) {}

    private final ProductVectorStore vectors;
    private final ProductVectorIngestionService ingestion;
    private final Map<SearchKey, Hits> rankCache = new ConcurrentHashMap<>();
    private boolean persistentChecked;

    public ProductRetrievalService(ProductVectorStore vectors, ProductVectorIngestionService ingestion) {
        this.vectors=vectors; this.ingestion=ingestion;
    }

    public List<StoreProduct> rank(String query, List<StoreProduct> current) {
        return resolve(search(query).build(), current, List.of()).products();
    }

    public CatalogEvidence retrieve(String query, List<StoreProduct> eligible) {
        if (eligible.isEmpty()) return new CatalogEvidence(List.of(), Map.of());
        var productIds = eligible.stream().map(StoreProduct::id).distinct().sorted().toList();
        var filter = new FilterExpressionBuilder().in("productId", productIds.toArray()).build();
        return resolve(search(query).filterExpression(filter).build(), eligible, productIds);
    }

    private SearchRequest.Builder search(String query) {
        return SearchRequest.builder().query(query).topK(200).similarityThreshold(0);
    }

    private CatalogEvidence resolve(SearchRequest request, List<StoreProduct> products, List<String> eligibleIds) {
        ensureIndex();
        String query = CriteriaParser.normalize(Objects.toString(request.getQuery(), "")).trim().replaceAll("\\s+", " ");
        var key = new SearchKey(query, eligibleIds);
        long now = System.currentTimeMillis();
        Hits hits = query.isBlank() ? null : rankCache.get(key);
        if (hits == null || hits.expiresAt() <= now) {
            hits = searchHits(request, now);
            if (!query.isBlank()) {
                if (rankCache.size() >= MAX_CACHE_SIZE) clearCache();
                rankCache.put(key, hits);
            }
        }
        // Attach evidence only for products offered by the caller and read their facts from the live catalog.
        Hits current = hits;
        var ordered = products.stream()
                .sorted(Comparator.comparingInt(product -> current.rank().getOrDefault(product.id(), Integer.MAX_VALUE)))
                .toList();
        Map<String, String> evidence = new HashMap<>();
        ordered.forEach(product -> {
            String documentId = current.documentIds().get(product.id());
            if (documentId != null) evidence.put(product.id(), documentId);
        });
        return new CatalogEvidence(ordered, Map.copyOf(evidence));
    }

    private Hits searchHits(SearchRequest request, long now) {
        var documents = vectors.similaritySearch(request);
        if (documents == null || documents.isEmpty())
            throw new AiFailure(503,"VECTOR_INDEX_EMPTY","Chưa có dữ liệu vector sản phẩm. Vui lòng đồng bộ chỉ mục rồi thử lại.");

        Map<String, Integer> rank = new LinkedHashMap<>();
        Map<String, String> evidence = new HashMap<>();
        for (Document document : documents) {
            String productId = Objects.toString(document.getMetadata().get("productId"), "");
            if (!productId.isBlank() && rank.putIfAbsent(productId, rank.size()) == null) {
                evidence.put(productId, document.getId());
            }
        }
        return new Hits(Map.copyOf(rank), Map.copyOf(evidence), now + CACHE_TTL_MS);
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
