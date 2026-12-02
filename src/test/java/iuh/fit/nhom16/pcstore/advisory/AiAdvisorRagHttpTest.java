package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.ai.AiExceptionHandler;
import iuh.fit.nhom16.pcstore.ai.AiFailure;
import iuh.fit.nhom16.pcstore.ai.AiGateway;
import iuh.fit.nhom16.pcstore.ai.vector.ProductVectorIngestionService;
import iuh.fit.nhom16.pcstore.ai.vector.ProductVectorStore;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog;
import iuh.fit.nhom16.pcstore.catalog.api.dto.StoreProduct;
import iuh.fit.nhom16.pcstore.catalog.application.ProductRetrievalService;
import iuh.fit.nhom16.pcstore.catalog.application.StorefrontCatalog;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class AiAdvisorRagHttpTest {
    private final JsonMapper json = JsonMapper.builder().build();
    private final StorefrontCatalog catalog = mock(StorefrontCatalog.class);
    private final ProductVectorStore vectors = mock(ProductVectorStore.class);
    private final AiGateway ai = mock(AiGateway.class);
    private final GameAdvisor games = mock(GameAdvisor.class);
    private final RecommendationCatalog components = mock(RecommendationCatalog.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        doCallRealMethod().when(catalog).products(nullable(String.class), nullable(Long.class), nullable(Long.class));
        when(vectors.memoryDocumentCount()).thenReturn(1);
        when(ai.ask(anyString(), any(), eq(AiAdvisorService.Decision.class), anyString())).thenAnswer(call -> {
            JsonNode prompt = json.valueToTree(call.getArgument(1));
            String id = prompt.path("candidates").get(0).path("id").asText();
            return new AiAdvisorService.Decision("recommend",
                    List.of(new AiAdvisorService.Recommendation(id, List.of("specs"))), "none");
        });
        var retrieval = new ProductRetrievalService(vectors, mock(ProductVectorIngestionService.class));
        var builds = new ComponentBuildAdvisor(components, retrieval, new BenchmarkEvaluator(List.of()), json);
        var advisor = new AiAdvisorService(catalog, ai, json, games, builds, retrieval);
        mvc = MockMvcBuilders.standaloneSetup(new AiAdvisorController(advisor, ai, json))
                .setControllerAdvice(new AiExceptionHandler()).build();
    }

    @Test
    void relevantPcStaysInThePromptAndUsesLiveCatalogEvidence() throws Exception {
        var products = new ArrayList<StoreProduct>();
        for (int i = 0; i < 9; i++) {
            products.add(product("gaming-" + i, "pc-gaming", 20_000_000 + i * 250_000));
        }
        StoreProduct quiet = product("quiet", "pc-gaming", 12_000_000);
        products.add(quiet);
        products.add(product("over-budget", "pc-gaming", 27_000_000));
        when(catalog.products()).thenReturn(products);
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(
                hit("unlisted-doc", "unlisted"), hit("over-budget-doc", "over-budget"), hit("quiet-doc", quiet.id())));

        chat("PC bộ gaming dưới 25 triệu, ưu tiên độ ồn thấp")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products[0].id").value(quiet.id()))
                .andExpect(jsonPath("$.products[0].price").value(12_000_000))
                .andExpect(jsonPath("$.products[0].reasons[0]").value("Thông số đã xác minh: RAM: 32 GB."));

        JsonNode candidates = prompt().path("candidates");
        assertEquals(8, candidates.size());
        JsonNode match = candidates.get(0);
        assertEquals(quiet.id(), match.path("id").asText());
        assertEquals(12_000_000, match.path("price").asLong());
        JsonNode evidence = match.path("catalogEvidence");
        assertEquals("quiet-doc", evidence.path("documentId").asText());
        assertEquals("/products/quiet", evidence.path("sourcePath").asText());
        assertEquals("32 GB", evidence.path("technicalSpecs").get(0).path("value").asText());
        assertFalse(candidates.toString().contains("STALE VECTOR CONTENT"));
        assertFalse(candidates.toString().contains("over-budget"));
        assertFalse(candidates.toString().contains("unlisted"));

        var search = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectors).similaritySearch(search.capture());
        assertNotNull(search.getValue().getFilterExpression());
        assertFalse(search.getValue().getFilterExpression().toString().contains("over-budget"));
    }

    @Test
    void explicitWorkstationPurposeDoesNotGoToGameLookup() throws Exception {
        StoreProduct workstation = product("workstation", "pc-workstation", 23_000_000);
        when(catalog.products()).thenReturn(List.of(workstation));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(hit("workstation-doc", workstation.id())));

        chat("Tư vấn PC bộ chạy Blender dưới 25 triệu")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products[0].id").value(workstation.id()))
                .andExpect(jsonPath("$.criteria.purpose").value("graphics"));
        verifyNoInteractions(games);
    }

    @Test
    void vectorFailureKeepsCatalogFallbackAndDoesNotInventEvidence() throws Exception {
        StoreProduct available = product("available", "pc-office", 15_000_000);
        when(catalog.products()).thenReturn(List.of(available));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenThrow(
                new AiFailure(503, "VECTOR_UNAVAILABLE", "Vector unavailable"));

        chat("PC bộ văn phòng dưới 20 triệu")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.products[0].id").value(available.id()));
        assertFalse(prompt().path("candidates").get(0).has("catalogEvidence"));
    }

    @Test
    void normalizedDemandFindsBothGamingPcAndSeparatePartsWithReasons() throws Exception {
        var gaming = product("gaming", "pc-gaming", 14_000_000);
        var office = product("office", "pc-office", 13_000_000);
        when(catalog.products()).thenReturn(List.of(office, gaming, product("expensive", "pc-gaming", 16_000_000)));
        var parts = ComponentBuildAdvisorTest.fixtures();
        when(components.buildCandidates(anyList(), eq(15_000_000L))).thenReturn(parts);
        when(components.findAll(anySet())).thenReturn(parts.stream().collect(Collectors.toMap(
                RecommendationCatalog.Item::id, Function.identity())));
        var hits = new ArrayList<>(parts.stream().map(item -> hit("doc-" + item.id(), item.id().toString())).toList());
        hits.add(hit("gaming-doc", gaming.id()));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(hits);

        chat("So sánh PC bộ và cấu hình tự lắp từ linh kiện rời cho tác vụ nặng, từ 12 đến 15 triệu và RAM 16 GB")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.normalizedPrompt.category").value("gaming"))
                .andExpect(jsonPath("$.normalizedPrompt.minPrice").value(12_000_000))
                .andExpect(jsonPath("$.normalizedPrompt.maxPrice").value(15_000_000))
                .andExpect(jsonPath("$.normalizedPrompt.requirements.ramGb").value(16))
                .andExpect(jsonPath("$.normalizedPrompt.selection").value("both"))
                .andExpect(jsonPath("$.products[0].id").value(gaming.id()))
                .andExpect(jsonPath("$.buildAlternative.build.profile").value("closest_budget"))
                .andExpect(jsonPath("$.buildAlternative.build.total").value(12_500_000))
                .andExpect(jsonPath("$.buildAlternative.products.length()").value(8))
                .andExpect(jsonPath("$.buildAlternative.products[2].reasons[1]").value(
                        org.hamcrest.Matchers.containsString("16 GB")))
                .andExpect(jsonPath("$.buildAlternative.products[3].reasons[0]").value(
                        org.hamcrest.Matchers.containsString("chơi game")));
        var query = ArgumentCaptor.forClass(SearchRequest.class);
        verify(vectors, times(2)).similaritySearch(query.capture());
        for (SearchRequest request : query.getAllValues()) {
            var normalized = json.readTree(request.getQuery());
            assertEquals("gaming", normalized.path("category").asText());
            assertEquals(15_000_000, normalized.path("maxPrice").asLong());
        }
        assertEquals(12_000_000, prompt().path("normalizedPrompt").path("minPrice").asLong());
        verify(catalog, times(2)).products("pc-gaming", 12_000_000L, 15_000_000L);
    }

    @Test
    void generalPcRequestBuildsFromCurrentComponentsWithoutQueryingPrebuiltProducts() throws Exception {
        var initial = ComponentBuildAdvisorTest.fixtures();
        var changed = new ArrayList<>(ComponentBuildAdvisorTest.fixtures());
        changed.set(3, ComponentBuildAdvisorTest.item("vga", 10_000_000, null, Map.of()));
        when(components.buildCandidates(anyList(), eq(25_000_000L))).thenReturn(initial, changed);
        var byId = java.util.stream.Stream.concat(initial.stream(), changed.stream()).collect(Collectors.toMap(
                RecommendationCatalog.Item::id, Function.identity()));
        when(components.findAll(anySet())).thenReturn(byId);
        when(vectors.similaritySearch(any(SearchRequest.class))).thenThrow(
                new AiFailure(503, "VECTOR_UNAVAILABLE", "Vector unavailable"));

        chat("Tư vấn PC gaming dưới 25 triệu")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.normalizedPrompt.selection").value("components"))
                .andExpect(jsonPath("$.build.retrieval").value("catalog"))
                .andExpect(jsonPath("$.build.total").value(12_500_000))
                .andExpect(jsonPath("$.build.fitReasons").isEmpty())
                .andExpect(jsonPath("$.products[3].id").value(initial.get(3).id().toString()));
        chat("Tư vấn PC gaming dưới 25 triệu")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.build.total").value(18_500_000))
                .andExpect(jsonPath("$.products[3].id").value(changed.get(3).id().toString()));

        verify(components, times(2)).buildCandidates(anyList(), eq(25_000_000L));
        verifyNoInteractions(catalog, ai, games);
    }

    @Test
    void missingPartsAreReportedInsteadOfReplacingTheBuildWithAPrebuiltPc() throws Exception {
        var withoutCpu = ComponentBuildAdvisorTest.fixtures().stream()
                .filter(item -> !item.product().category().equals("cpu")).toList();
        when(components.buildCandidates(anyList(), eq(20_000_000L))).thenReturn(withoutCpu);

        chat("PC văn phòng dưới 20 triệu")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome").value("no_match"))
                .andExpect(jsonPath("$.build.missingCategories[0]").value("CPU"))
                .andExpect(jsonPath("$.products").isEmpty());
        verifyNoInteractions(catalog, ai);
    }

    @Test
    void gamingAndDockerChooseDifferentComponentsFromTheSameCatalogAndBudget() throws Exception {
        var parts = new ArrayList<>(ComponentBuildAdvisorTest.fixtures());
        parts.set(0, ComponentBuildAdvisorTest.item("cpu", 2_000_000, "LGA1700",
                Map.of("cores", 4, "verified_fields", List.of("cores"))));
        parts.set(3, ComponentBuildAdvisorTest.item("vga", 4_000_000, null,
                Map.of("vram_gb", 4, "verified_fields", List.of("vram_gb"))));
        var multicore = ComponentBuildAdvisorTest.item("cpu", 8_000_000, "LGA1700",
                Map.of("cores", 8, "verified_fields", List.of("cores")));
        var gamingGpu = ComponentBuildAdvisorTest.item("vga", 10_000_000, null,
                Map.of("vram_gb", 8, "verified_fields", List.of("vram_gb")));
        parts.add(multicore);
        parts.add(gamingGpu);
        when(components.buildCandidates(anyList(), eq(25_000_000L))).thenReturn(parts);
        when(components.findAll(anySet())).thenReturn(parts.stream().collect(Collectors.toMap(
                RecommendationCatalog.Item::id, Function.identity())));

        String firstQuestion = "Tư vấn PC chơi game dưới 25 triệu";
        chat(firstQuestion)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.build.workloads[0].id").value("GAMING"))
                .andExpect(jsonPath("$.products[3].id").value(gamingGpu.id().toString()))
                .andExpect(jsonPath("$.build.fitReasons[0].title").value("Card đồ họa cho chơi game"))
                .andExpect(jsonPath("$.build.fitReasons[0].detail").value(org.hamcrest.Matchers.containsString("8 GB VRAM")))
                .andExpect(jsonPath("$.build.total").value(24_500_000));

        chat("Giờ chỉ dùng Docker, ưu tiên chạy nhiều container", List.of(
                new AiAdvisorService.HistoryItem("user", firstQuestion),
                new AiAdvisorService.HistoryItem("assistant", "Đã có cấu hình chơi game.")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.normalizedPrompt.maxPrice").value(25_000_000))
                .andExpect(jsonPath("$.build.workloads.length()").value(1))
                .andExpect(jsonPath("$.build.workloads[0].id").value("DOCKER"))
                .andExpect(jsonPath("$.products[0].id").value(multicore.id().toString()))
                .andExpect(jsonPath("$.products[3].id").value(parts.get(3).id().toString()))
                .andExpect(jsonPath("$.build.fitReasons[0].title").value("CPU cho Docker"))
                .andExpect(jsonPath("$.build.fitReasons[0].detail").value(org.hamcrest.Matchers.containsString("8 nhân")))
                .andExpect(jsonPath("$.build.total").value(18_500_000))
                .andExpect(jsonPath("$.build.profile").value("best_value"));

        verifyNoInteractions(catalog, ai, games);
    }

    @Test
    void videoEditingUsesItsOwnReasonsAfterAProgrammingRequest() throws Exception {
        var parts = new ArrayList<>(ComponentBuildAdvisorTest.fixtures());
        parts.set(0, ComponentBuildAdvisorTest.item("cpu", 2_000_000, "LGA1700",
                Map.of("cores", 8, "verified_fields", List.of("cores"))));
        parts.set(2, ComponentBuildAdvisorTest.item("ram", 1_000_000, null,
                Map.of("memory_type", "DDR4", "capacity_gb", 32, "verified_fields", List.of("capacity_gb"))));
        parts.set(3, ComponentBuildAdvisorTest.item("vga", 4_000_000, null,
                Map.of("vram_gb", 8, "verified_fields", List.of("vram_gb"))));
        when(components.buildCandidates(anyList(), eq(25_000_000L))).thenReturn(parts);
        when(components.findAll(anySet())).thenReturn(parts.stream().collect(Collectors.toMap(
                RecommendationCatalog.Item::id, Function.identity())));
        var history = List.of(
                new AiAdvisorService.HistoryItem("user", "Tư vấn PC học lập trình dưới 25 triệu"),
                new AiAdvisorService.HistoryItem("assistant", "Đã có cấu hình lập trình."));

        for (String question : List.of("Học chỉnh sửa video", "PC đồ họa, chỉnh sửa video")) {
            chat(question, history)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.normalizedPrompt.category").value("graphics"))
                    .andExpect(jsonPath("$.normalizedPrompt.maxPrice").value(25_000_000))
                    .andExpect(jsonPath("$.build.workloads.length()").value(1))
                    .andExpect(jsonPath("$.build.workloads[0].id").value("VIDEO_EDITING"))
                    .andExpect(jsonPath("$.build.fitReasons[0].title").value("CPU cho chỉnh sửa video"))
                    .andExpect(jsonPath("$.build.fitReasons[0].detail").value(org.hamcrest.Matchers.containsString("mã hóa khi xuất tệp")))
                    .andExpect(jsonPath("$.build.fitReasons[1].title").value("Card đồ họa cho chỉnh sửa video"))
                    .andExpect(jsonPath("$.build.fitReasons[2].title").value("RAM cho chỉnh sửa video"));
        }
        verifyNoInteractions(catalog, ai, games);
    }

    @Test
    void explicitlyPrebuiltRequestDoesNotQueryLooseParts() throws Exception {
        var gaming = product("gaming", "pc-gaming", 14_000_000);
        when(catalog.products()).thenReturn(List.of(gaming));
        when(vectors.similaritySearch(any(SearchRequest.class))).thenReturn(List.of(hit("gaming-doc", gaming.id())));

        chat("Tìm PC bộ lắp sẵn chơi game dưới 15 triệu")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.normalizedPrompt.selection").value("prebuilt"))
                .andExpect(jsonPath("$.products[0].id").value(gaming.id()))
                .andExpect(jsonPath("$.buildAlternative").doesNotExist());
        verifyNoInteractions(components);
    }

    private JsonNode prompt() {
        var context = ArgumentCaptor.forClass(Object.class);
        verify(ai).ask(anyString(), context.capture(), eq(AiAdvisorService.Decision.class), anyString());
        return json.valueToTree(context.getValue());
    }

    private ResultActions chat(String question) throws Exception {
        return chat(question, List.of());
    }

    private ResultActions chat(String question, List<AiAdvisorService.HistoryItem> history) throws Exception {
        return mvc.perform(post("/api/ai/chat").contentType("application/json")
                .content(json.writeValueAsString(new AiAdvisorService.ChatRequest(question, history))));
    }

    private static StoreProduct product(String id, String category, long price) {
        return new StoreProduct(id, null, id, id, category, "PixelCore", "Mô tả hiện tại", price, price,
                List.of(), 3, "", List.of(new StoreProduct.TechnicalSpec("RAM", "32 GB", true)), false);
    }

    private static Document hit(String docId, String productId) {
        return new Document(docId, "STALE VECTOR CONTENT", Map.of("productId", productId, "price", 1));
    }
}
