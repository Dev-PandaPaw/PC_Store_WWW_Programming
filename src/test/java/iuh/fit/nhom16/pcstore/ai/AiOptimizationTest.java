package iuh.fit.nhom16.pcstore.ai;

import com.google.genai.errors.ApiException;
import iuh.fit.nhom16.pcstore.advisory.*;
import iuh.fit.nhom16.pcstore.ai.vector.ProductVectorIngestionService;
import iuh.fit.nhom16.pcstore.ai.vector.ProductVectorStore;
import iuh.fit.nhom16.pcstore.catalog.api.dto.StoreProduct;
import iuh.fit.nhom16.pcstore.catalog.application.ProductRetrievalService;
import iuh.fit.nhom16.pcstore.catalog.application.StorefrontCatalog;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.content.Media;
import org.springframework.ai.document.Document;
import org.springframework.mock.web.MockMultipartFile;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class AiOptimizationTest {
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Test
    void advisorCachesDecisionWithoutCachingDatabasePricesOrStock() throws Exception {
        var products = ProductIntelligenceTest.products();
        var mouse = products.stream().filter(p -> p.category().equals("mouse") && p.price() <= 1_000_000).findFirst().orElseThrow();
        var updated = new StoreProduct(mouse.id(), mouse.catalogKey(), mouse.slug(), mouse.name(), mouse.category(),
                mouse.brand(), mouse.description(), mouse.price() + 50_000, mouse.originalPrice(), mouse.specs(), 3, mouse.image());
        var updatedCatalog = products.stream().map(p -> p.id().equals(mouse.id()) ? updated : p).toList();

        var catalog = mock(StorefrontCatalog.class);
        when(catalog.products()).thenReturn(products, products, updatedCatalog, updatedCatalog);
        doCallRealMethod().when(catalog).products(nullable(String.class), nullable(Long.class), nullable(Long.class));

        var ai = mock(AiGateway.class);
        when(ai.model()).thenReturn("gemini-4-hydrogen");
        when(ai.ask(anyString(), any(), eq(AiAdvisorService.Decision.class), anyString()))
                .thenReturn(new AiAdvisorService.Decision("recommend",
                        List.of(new AiAdvisorService.Recommendation(mouse.id(), List.of("budget", "specs"))), "none"));

        var service = new AiAdvisorService(catalog, ai, JSON);
        var first = service.advise(new AiAdvisorService.ChatRequest("Chuột dưới 1 triệu", List.of()), "client-1");
        var second = service.advise(new AiAdvisorService.ChatRequest("  chuột dưới 1 triệu  ", List.of()), "client-2");

        assertEquals("recommendations", first.outcome());
        assertEquals("recommendations", second.outcome());
        assertEquals(updated.price(), ((Number) second.products().getFirst().get("price")).longValue());
        assertEquals(3, second.products().getFirst().get("stockOnHand"));
        verify(ai, times(1)).ask(anyString(), any(), eq(AiAdvisorService.Decision.class), anyString());
    }

    @Test
    void attachmentServiceCachesValidatedExtractionByContentHash() {
        var ai = mock(AiGateway.class);
        when(ai.model()).thenReturn("gemini-4-hydrogen");
        var extraction = new HardwareAttachmentService.Extraction(true,
                List.of(new HardwareContext.Part("ram", "RAM 16GB DDR4", "", "DDR4", 16, 0, "high")), List.of());
        when(ai.ask(anyString(), any(), eq(HardwareAttachmentService.Extraction.class), anyString())).thenReturn(extraction);

        var service = new HardwareAttachmentService(ai);
        var file1 = new MockMultipartFile("file", "specs-a.txt", "text/plain", "RAM 16GB DDR4".getBytes(StandardCharsets.UTF_8));
        var file2 = new MockMultipartFile("file", "specs-b.txt", "text/plain", "RAM 16GB DDR4".getBytes(StandardCharsets.UTF_8));

        assertEquals(extraction, service.analyze(file1, "c1"));
        assertEquals(extraction, service.analyze(file2, "c2"));
        verify(ai, times(1)).ask(anyString(), any(), eq(HardwareAttachmentService.Extraction.class), anyString());
    }

    @Test
    void retrievalServiceCachesVectorRankingButAlwaysReturnsLiveCatalogFacts() {
        var vectors = mock(ProductVectorStore.class);
        var ingestion = mock(ProductVectorIngestionService.class);
        when(vectors.memoryDocumentCount()).thenReturn(1);
        when(vectors.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                .thenReturn(List.of(new Document("chunk", Map.of("productId", "p2"))));

        var service = new ProductRetrievalService(vectors, ingestion);
        var p1 = new StoreProduct("p1", null, "p1", "RAM A", "ram", "", "", 100, 100, List.of(), 5, "");
        var p2 = new StoreProduct("p2", null, "p2", "RAM B", "ram", "", "", 200, 200, List.of(), 5, "");
        var p2Updated = new StoreProduct("p2", null, "p2", "RAM B", "ram", "", "", 250, 250, List.of(), 1, "");

        var first = service.rank("RAM 32GB", List.of(p1, p2));
        var second = service.rank("  ram 32gb ", List.of(p1, p2Updated));

        assertEquals(List.of("p2", "p1"), first.stream().map(StoreProduct::id).toList());
        assertEquals(250, second.getFirst().price());
        assertEquals(1, second.getFirst().stockOnHand());
        verify(vectors, times(1)).similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class));
    }

    @Test
    void scopedRetrievalKeepsEvidenceSeparateFromOtherCandidateSets() {
        var vectors = mock(ProductVectorStore.class);
        when(vectors.memoryDocumentCount()).thenReturn(1);
        when(vectors.similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class)))
                .thenReturn(List.of(new Document("doc-one", "indexed", Map.of("productId", "p1"))),
                        List.of(new Document("doc-two", "indexed", Map.of("productId", "p2"))));
        var service = new ProductRetrievalService(vectors, mock(ProductVectorIngestionService.class));
        var p1 = new StoreProduct("p1", null, "p1", "RAM A", "ram", "", "", 100, 100, List.of(), 5, "");
        var p2 = new StoreProduct("p2", null, "p2", "RAM B", "ram", "", "", 200, 200, List.of(), 5, "");

        assertEquals(Map.of("p1", "doc-one"), service.retrieve("RAM", List.of(p1)).documentIds());
        assertEquals(Map.of("p2", "doc-two"), service.retrieve("RAM", List.of(p2)).documentIds());
        assertEquals(Map.of("p1", "doc-one"), service.retrieve("ram", List.of(p1)).documentIds());
        verify(vectors, times(2)).similaritySearch(any(org.springframework.ai.vectorstore.SearchRequest.class));
    }

    @Test
    void settingsAcceptsFallbackModelChainAndRejectsInvalidEntry() {
        var valid = new AiSettings("", "gemini-4-hydrogen", "https://generativelanguage.googleapis.com",
                12000, 20, 100, 1000, false, "gemini-3.8-flash, gemini-3.7-flash, gemini-3.5-flash-lite, gemini-4-hydrogen");
        assertTrue(valid.hasFallbackModel());
        assertEquals(List.of("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.7-flash", "gemini-3.5-flash-lite"), valid.modelChain());
        assertDoesNotThrow(() -> new AiGateway(valid, new AiLimiter(valid), JSON));

        var invalid = new AiSettings("", "gemini-4-hydrogen", "https://generativelanguage.googleapis.com",
                12000, 20, 100, 1000, false, "gemini-3.8-flash, invalid model!");
        assertThrows(IllegalArgumentException.class, () -> new AiGateway(invalid, new AiLimiter(invalid), JSON));
    }

    public record Ping(boolean ok) {}

    private static Clock mutableClock(AtomicLong millis) {
        return new Clock() {
            @Override public ZoneId getZone() { return ZoneId.of("UTC"); }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return Instant.ofEpochMilli(millis.get()); }
        };
    }

    @Test
    void degradesThroughModelChainOn429And503AndSkipsCooledDownModels() {
        var now = new AtomicLong(1_000_000L);
        var settings = new AiSettings("test-key", "gemini-4-hydrogen", "https://generativelanguage.googleapis.com",
                12000, 20, 100, 1000, false, "gemini-3.8-flash,gemini-3.7-flash,gemini-3.5-flash-lite");
        var calls = new ArrayList<String>();
        var failPrimary = new boolean[]{true};

        var gateway = new AiGateway(settings, new AiLimiter(settings, mutableClock(now)), JSON, mutableClock(now)) {
            @Override
            ChatResponse executeSlot(ModelSlot slot, String system, String payload, List<Media> media, String schema, boolean grounded) {
                calls.add(slot.name());
                if (slot.name().equals("gemini-4-hydrogen") && failPrimary[0]) {
                    throw new ApiException(429, "RESOURCE_EXHAUSTED", "model 4 limit");
                }
                if (slot.name().equals("gemini-3.8-flash")) {
                    throw new ApiException(503, "UNAVAILABLE", "model 3.8 high demand");
                }
                return new ChatResponse(List.of(new Generation(new AssistantMessage("{\"ok\":true}"))));
            }
        };
        try {
            // Turn 1: 4-hydrogen (429) -> 3.8-flash (503) -> 3.7-flash (OK)
            assertTrue(gateway.ask("sys", Map.of("q", "1"), Ping.class, "c1").ok());
            assertEquals(List.of("gemini-4-hydrogen", "gemini-3.8-flash", "gemini-3.7-flash"), calls);
            assertEquals("gemini-3.7-flash", gateway.model());

            // Turn 2 (+10s): skips cooled-down 4-hydrogen and 3.8-flash, goes straight to 3.7-flash
            calls.clear();
            now.addAndGet(10_000L);
            assertTrue(gateway.ask("sys", Map.of("q", "2"), Ping.class, "c1").ok());
            assertEquals(List.of("gemini-3.7-flash"), calls);

            // Turn 3 (+61s): cooldown expired, automatically promotes back to gemini-4-hydrogen
            calls.clear();
            failPrimary[0] = false;
            now.addAndGet(61_000L);
            assertTrue(gateway.ask("sys", Map.of("q", "3"), Ping.class, "c1").ok());
            assertEquals(List.of("gemini-4-hydrogen"), calls);
            assertEquals("gemini-4-hydrogen", gateway.model());
        } finally {
            gateway.destroy();
        }
    }

    @Test
    void stopsImmediatelyOn401AndCooldownsOnlyWhenAllModelsExhaust429() {
        var now = new AtomicLong(1_000_000L);
        var settings = new AiSettings("test-key", "gemini-4-hydrogen", "https://generativelanguage.googleapis.com",
                12000, 20, 100, 1000, false, "gemini-3.8-flash");
        var authCalls = new ArrayList<String>();
        var authGateway = new AiGateway(settings, new AiLimiter(settings, mutableClock(now)), JSON, mutableClock(now)) {
            @Override
            ChatResponse executeSlot(ModelSlot slot, String system, String payload, List<Media> media, String schema, boolean grounded) {
                authCalls.add(slot.name());
                throw new ApiException(401, "UNAUTHENTICATED", "bad key");
            }
        };
        try {
            var error = assertThrows(AiFailure.class, () -> authGateway.ask("sys", Map.of("q", "1"), Ping.class, "c1"));
            assertEquals("AI_CONFIGURATION_ERROR", error.code);
            assertEquals(List.of("gemini-4-hydrogen"), authCalls);
        } finally {
            authGateway.destroy();
        }

        var quotaCalls = new ArrayList<String>();
        var limiter = new AiLimiter(settings, mutableClock(now));
        var quotaGateway = new AiGateway(settings, limiter, JSON, mutableClock(now)) {
            @Override
            ChatResponse executeSlot(ModelSlot slot, String system, String payload, List<Media> media, String schema, boolean grounded) {
                quotaCalls.add(slot.name());
                throw new ApiException(429, "RESOURCE_EXHAUSTED", "quota");
            }
        };
        try {
            var error = assertThrows(AiFailure.class, () -> quotaGateway.ask("sys", Map.of("q", "1"), Ping.class, "c1"));
            assertEquals(429, error.status);
            assertEquals("AI_QUOTA_EXCEEDED", error.code);
            assertEquals(List.of("gemini-4-hydrogen", "gemini-3.8-flash"), quotaCalls);
            assertEquals("AI_QUOTA_EXCEEDED", assertThrows(AiFailure.class, () -> limiter.acquire("c2")).code);
        } finally {
            quotaGateway.destroy();
        }
    }
}
