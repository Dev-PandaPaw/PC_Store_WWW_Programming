package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.ai.*;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog.Item;
import iuh.fit.nhom16.pcstore.catalog.api.dto.StoreProduct;
import iuh.fit.nhom16.pcstore.catalog.application.ProductRetrievalService;
import org.junit.jupiter.api.*;
import tools.jackson.databind.json.JsonMapper;
import java.util.*;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ComponentBuildAdvisorTest {
    RecommendationCatalog catalog=mock(RecommendationCatalog.class);
    ProductRetrievalService retrieval=mock(ProductRetrievalService.class);
    ComponentBuildAdvisor advisor=new ComponentBuildAdvisor(catalog,retrieval,new BenchmarkEvaluator(List.of()),JsonMapper.builder().build());
    List<Item> products;
    @BeforeEach void setup() {
        products=new ArrayList<>(fixtures());
        when(catalog.buildCandidates(anyList(), anyLong())).thenAnswer(call->List.copyOf(products));
        when(catalog.findAll(anySet())).thenAnswer(call->products.stream().collect(Collectors.toMap(Item::id,i->i)));
        when(retrieval.retrieve(anyString(),anyList())).thenAnswer(call -> {
            List<StoreProduct> current = call.getArgument(1);
            return new ProductRetrievalService.CatalogEvidence(current, current.stream().collect(
                    Collectors.toMap(StoreProduct::id, StoreProduct::id)));
        });
    }
    static List<Item> fixtures() {
        return List.of(item("cpu",2_000_000,"LGA1700",Map.of()),item("mainboard",2_000_000,"LGA1700",Map.of("ram_type","DDR4")),
                item("ram",1_000_000,null,Map.of("memory_type","DDR4","capacity_gb",16)),item("vga",4_000_000,null,Map.of()),
                item("storage",1_000_000,null,Map.of("capacity_gb",1000)),item("psu",1_000_000,null,Map.of("wattage_w",650)),
                item("case",1_000_000,null,Map.of()),item("cooling",500_000,null,Map.of()));
    }
    static Item item(String group,long price,String socket,Map<String,Object> specs) {
        UUID id=UUID.randomUUID();
        var product=new StoreProduct(id.toString(),null,group+"-"+id,group.equals("cpu")?"Intel CPU":group,
                group,"brand","",price,price,List.of(new StoreProduct.Spec("catalog spec")),10,group);
        return new Item(id,product,"ACTIVE",10,0,socket,specs,"draft");
    }
    AiAdvisorService.ChatResponse build(String message) { return advisor.advise(List.of(message),CriteriaParser.parse(message),"client"); }
    static Item named(Item item,String name) {
        var p=item.product();
        var named=new StoreProduct(p.id(),p.catalogKey(),p.slug(),name,p.category(),p.brand(),p.description(),p.price(),p.originalPrice(),p.specs(),p.stockOnHand(),p.image());
        return new Item(item.id(),named,item.status(),item.stockOnHand(),item.reservedQuantity(),item.socket(),item.componentSpecs(),item.verificationStatus());
    }
    @Test void exactCpuAndGpuModelsDoNotMatchLongerSuffixVariants() {
        products.removeIf(i->Set.of("cpu","vga").contains(i.product().category()));
        products.add(named(item("cpu",2_000_000,"LGA1700",Map.of()),"Intel Core i5-12400F"));
        products.add(named(item("cpu",2_100_000,"LGA1700",Map.of()),"Intel Core i5-12400"));
        products.add(named(item("vga",4_000_000,null,Map.of()),"MSI GeForce RTX 5060 Ti"));
        products.add(named(item("vga",4_100_000,null,Map.of()),"Zotac GeForce RTX 5060"));
        var result=build("Build PC Intel Core i5-12400 và RTX 5060 dưới 20 triệu");
        assertEquals("recommendations",result.outcome());
        assertEquals("Intel Core i5-12400",result.products().getFirst().get("name"));
        assertEquals("Zotac GeForce RTX 5060",result.products().get(3).get("name"));
    }
    @Test void choosesBuildWithEvidenceBeforeEquallyPricedProvisionalCooler() throws Exception {
        BuildCompatibilityTest.load();
        products=new ArrayList<>(BuildCompatibilityTest.INTEL.stream().map(BuildCompatibilityTest.catalog::get).toList());
        products.addFirst(BuildCompatibilityTest.catalog.get("cooler-master-hyper-212-spectrum-v3"));
        var result=build("Build PC Intel DDR4 dưới 20 triệu");
        assertEquals("needs_verification",result.build().status());
        assertTrue(result.build().checks().stream().anyMatch(check -> check.label().equals("BIOS và CPU") && check.compatibility().equals("UNKNOWN")));
        assertEquals(BuildCompatibilityTest.catalog.get("deepcool-ag400-argb").id().toString(),result.build().items().getLast().productId());
    }
    @Test void completeBuildContainsExactlyEightSeparateGroupsAndCorrectTotal() {
        var result=build("Build PC linh kiện rời dưới 20 triệu");
        assertEquals("recommendations",result.outcome()); assertEquals(8,result.products().size());
        assertEquals(12_500_000,result.build().total()); assertEquals("vector",result.build().retrieval());
        assertEquals(8,result.products().stream().map(p->p.get("category")).distinct().count());
        assertEquals("needs_verification",result.build().status());
        assertTrue(result.build().checks().stream().allMatch(c->c.status().equals("needs_verification")));
        assertTrue(result.products().stream().noneMatch(p->p.get("category").toString().startsWith("pc-")));
    }
    @Test void missingBudgetClarifiesBeforeEmbeddingOrModelCall() {
        assertEquals("clarification",build("Build PC linh kiện rời").outcome());
        verifyNoInteractions(retrieval,catalog);
    }
    @Test void separateComponentCorrectionAndShortReplyKeepTheBuildIntent() {
        assertTrue(ComponentBuildAdvisor.requested(List.of("PC dưới 30 triệu", "Từng linh kiện chứ không phải 1 bộ mẫu sẵn", "hiệu năng")));
        assertTrue(ComponentBuildAdvisor.requested(List.of("Không phải PC bộ, mình muốn từng linh kiện")));
        assertEquals("components", AdvisorPrompt.normalize(List.of("Tìm PC bộ dưới 25 triệu",
                "Hãy tự xây thành một cấu hình luôn")).selection());
        assertFalse(ComponentBuildAdvisor.requested(List.of("Build PC dưới 30 triệu", "Không muốn build PC nữa, tìm chuột")));
        assertFalse(ComponentBuildAdvisor.requested(List.of("Build PC dưới 30 triệu", "Tìm PC bộ lắp sẵn")));
    }
    @Test void missingCategoryAndLowBudgetNeverReturnPartialPc() {
        products.removeIf(p->p.product().category().equals("psu"));
        var missing=build("Build PC dưới 20 triệu");
        assertEquals(List.of("Nguồn"),missing.build().missingCategories()); assertTrue(missing.products().isEmpty());
        products=new ArrayList<>(fixtures());
        var low=build("Build PC dưới 5 triệu");
        assertEquals("no_match",low.outcome()); assertTrue(low.products().isEmpty());
    }
    @Test void rejectsSocketAndDdrMismatchDespiteDraftData() {
        products.removeIf(p->p.product().category().equals("mainboard"));
        products.add(item("mainboard",1_000_000,"AM5",Map.of("ram_type","DDR4")));
        assertEquals("no_match",build("Build PC dưới 20 triệu").outcome());
        products.removeIf(p->p.product().category().equals("mainboard"));
        products.add(item("mainboard",1_000_000,"LGA1700",Map.of("ram_type","DDR5")));
        assertEquals("no_match",build("Build PC dưới 20 triệu").outcome());
    }
    @Test void filtersReservedStockAndExplicitCpuBrand() {
        assertEquals("no_match",build("Build PC AMD dưới 20 triệu").outcome());
        var cpu=products.removeFirst();
        products.add(new Item(cpu.id(),cpu.product(),"ACTIVE",10,10,cpu.socket(),cpu.componentSpecs(),"verified"));
        assertEquals("no_match",build("Build PC dưới 20 triệu").outcome());
    }
    @Test void rejectsKnownGpuPowerAndLengthConflicts() {
        products.removeIf(p->p.product().category().equals("vga"));
        products.add(item("vga",4_000_000,null,Map.of("recommended_psu_w",750)));
        assertEquals("no_match",build("Build PC dưới 20 triệu").outcome());
        products.removeIf(p->Set.of("vga","case").contains(p.product().category()));
        products.add(item("vga",4_000_000,null,Map.of("length_mm",350)));
        products.add(item("case",1_000_000,null,Map.of("max_gpu_length_mm",300)));
        assertEquals("no_match",build("Build PC dưới 20 triệu").outcome());
    }
    @Test void missingProductsOnRecheckAreRejected() {
        when(catalog.findAll(anySet())).thenReturn(Map.of());
        assertEquals("BUILD_CATALOG_CHANGED",assertThrows(AiFailure.class,()->build("Build PC dưới 20 triệu")).code);
    }
    @Test void vectorFailureUsesCheckedCatalogResults() {
        when(retrieval.retrieve(anyString(),anyList())).thenThrow(new AiFailure(503,"VECTOR_INDEX_EMPTY","empty"));
        var answer = build("Build PC dưới 20 triệu");
        assertEquals("catalog", answer.build().retrieval());
        assertEquals(8, answer.products().size());
    }
    @Test void priceAndStockAreReadAgainAfterModelSelection() {
        var changed=new HashMap<UUID,Item>(); products.forEach(item->changed.put(item.id(),item));
        var cpu=products.getFirst(); var old=cpu.product();
        var expensive=new StoreProduct(old.id(),old.catalogKey(),old.slug(),old.name(),old.category(),old.brand(),old.description(),
                30_000_000,30_000_000,old.specs(),old.stockOnHand(),old.image());
        changed.put(cpu.id(),new Item(cpu.id(),expensive,"ACTIVE",10,0,cpu.socket(),cpu.componentSpecs(),"draft"));
        when(catalog.findAll(anySet())).thenReturn(changed);
        assertEquals("BUILD_CATALOG_CHANGED",assertThrows(AiFailure.class,()->build("Build PC dưới 20 triệu")).code);
        changed.put(cpu.id(),new Item(cpu.id(),old,"ACTIVE",10,10,cpu.socket(),cpu.componentSpecs(),"draft"));
        assertEquals("BUILD_CATALOG_CHANGED",assertThrows(AiFailure.class,()->build("Build PC dưới 20 triệu")).code);
    }
    @Test void buildContextSurvivesBudgetFollowUpAndResetsForPrebuiltOrMouse() {
        assertTrue(ComponentBuildAdvisor.requested(List.of("Build PC linh kiện rời","Dưới 30 triệu")));
        assertTrue(ComponentBuildAdvisor.requested(List.of("Build PC chơi Valorant dưới 30 triệu")));
        assertFalse(ComponentBuildAdvisor.requested(List.of("Build PC linh kiện rời","Tìm PC bộ lắp sẵn")));
        assertFalse(ComponentBuildAdvisor.requested(List.of("Build PC linh kiện rời","Chuột dưới 1 triệu")));
    }

    @Test void lowerBudgetBoundAppliesToTheSumOfAllParts() {
        var noMatch = build("Build PC từ 13 đến 15 triệu");
        assertEquals("no_match", noMatch.outcome());
        assertTrue(noMatch.products().isEmpty());

        var result = build("Build PC từ 12 đến 15 triệu");
        assertEquals(12_500_000L, result.build().total());
    }

    @Test void hardwarePlanSeparatesSecondaryGamingAndKeepsExplicitBudget() {
        var prompt = AdvisorPrompt.normalize(List.of("Build PC 20 triệu để lập trình, chạy Docker, Android Studio và thỉnh thoảng chơi Valorant. RAM ít nhất 16 GB"));
        var plan = prompt.hardwarePlan();
        assertEquals(20_000_000L, prompt.maxPrice());
        assertEquals(List.of("PROGRAMMING", "DOCKER", "ANDROID_STUDIO", "VALORANT"), plan.workloads().stream()
                .map(RequirementResolver.Workload::id).toList());
        assertTrue(plan.workloads().getLast().secondary());
        assertEquals(32, plan.preferredRamGb());
        assertEquals(16, prompt.requirements().ramGb());
        assertTrue(plan.priorityWeights().get("ram") > plan.priorityWeights().get("vga"));
    }

    @Test void occasionalVideoEditingStaysSecondaryWhenAddedToProgramming() {
        var prompt = AdvisorPrompt.normalize(List.of("Build PC học lập trình dưới 25 triệu",
                "Thỉnh thoảng chỉnh sửa video bằng CapCut", "Tăng ngân sách lên 30 triệu"));

        assertEquals(30_000_000L, prompt.maxPrice());
        var workloads = prompt.hardwarePlan().workloads();
        assertEquals(List.of("PROGRAMMING", "VIDEO_EDITING"), workloads.stream()
                .map(RequirementResolver.Workload::id).toList());
        assertFalse(workloads.getFirst().secondary());
        assertTrue(workloads.getLast().secondary());
    }

    @Test void occasionalVideoEditingDoesNotReplaceGraphicsAsPrimaryWorkload() {
        var prompt = AdvisorPrompt.normalize(List.of("PC làm đồ họa, thỉnh thoảng dựng phim dưới 25 triệu"));
        var workloads = prompt.hardwarePlan().workloads();

        assertEquals(List.of("GRAPHICS", "VIDEO_EDITING"), workloads.stream()
                .map(RequirementResolver.Workload::id).toList());
        assertFalse(workloads.getFirst().secondary());
        assertTrue(workloads.getLast().secondary());
    }

    @Test void documentedKnowledgePrioritiesDriveDifferentBuildProfiles() {
        var cpuRender = AdvisorPrompt.normalize(List.of("Build PC Blender render bằng CPU dưới 20 triệu"));
        var gpuRender = AdvisorPrompt.normalize(List.of("Build PC Blender render bằng GPU dưới 20 triệu"));
        var docker = AdvisorPrompt.normalize(List.of("Build PC chạy Docker dưới 20 triệu"));

        assertTrue(cpuRender.hardwarePlan().priorityWeights().get("cpu") > cpuRender.hardwarePlan().priorityWeights().get("ram"));
        assertEquals(0.0, cpuRender.hardwarePlan().priorityWeights().get("vga"));
        assertEquals(0.0, gpuRender.hardwarePlan().priorityWeights().get("cpu"));
        assertTrue(gpuRender.hardwarePlan().priorityWeights().get("vga") > gpuRender.hardwarePlan().priorityWeights().get("ram"));
        assertTrue(docker.hardwarePlan().priorityWeights().get("ram") > docker.hardwarePlan().priorityWeights().get("cpu"));
        assertEquals(0.0, docker.hardwarePlan().priorityWeights().get("vga"));
    }

    @Test void secondaryWorkloadDoesNotSetTheRamTargetForTheWholeBuild() {
        var sixteen = item("ram", 1_000_000, null, Map.of("capacity_gb", 16, "verified_fields", List.of("capacity_gb")));
        var thirtyTwo = item("ram", 2_000_000, null, Map.of("capacity_gb", 32, "verified_fields", List.of("capacity_gb")));
        var occasionalDocker = AdvisorPrompt.normalize(List.of("Build PC văn phòng dưới 20 triệu, thỉnh thoảng chạy Docker"));
        var primaryDocker = AdvisorPrompt.normalize(List.of("Build PC chạy Docker dưới 20 triệu"));
        var officeRanking = new BuildRankingService(occasionalDocker, Map.of(), Map.of());
        var dockerRanking = new BuildRankingService(primaryDocker, Map.of(), Map.of());

        double officeGain = officeRanking.merit(thirtyTwo) - officeRanking.merit(sixteen);
        double dockerGain = dockerRanking.merit(thirtyTwo) - dockerRanking.merit(sixteen);
        assertTrue(officeGain > 0);
        assertTrue(officeGain < dockerGain);
    }

    @Test void hardNvidiaRequirementDoesNotRelaxAndPreferenceCanReturnAnAmdBuild() {
        products.removeIf(item -> item.product().category().equals("vga"));
        products.add(named(item("vga", 4_000_000, null, Map.of()), "AMD Radeon RX 6600"));
        assertEquals("no_match", build("Build PC dưới 20 triệu, bắt buộc GPU NVIDIA").outcome());
        assertEquals("recommendations", build("Build PC dưới 20 triệu, ưu tiên GPU NVIDIA").outcome());
    }

    @Test void explicitRamPreferenceRanksASuitableKitEvenWithoutANamedWorkload() {
        var preferred = item("ram", 2_000_000, null,
                Map.of("memory_type", "DDR4", "capacity_gb", 32, "verified_fields", List.of("capacity_gb")));
        products.add(preferred);
        var result = build("Build PC dưới 20 triệu, ưu tiên RAM 32 GB");
        assertEquals(preferred.id().toString(), result.build().items().stream().filter(part -> part.category().equals("ram"))
                .findFirst().orElseThrow().productId());
        products.remove(preferred);
        assertEquals("recommendations", build("Build PC dưới 20 triệu, ưu tiên RAM 32 GB").outcome());
        assertEquals("no_match", build("Build PC dưới 20 triệu, RAM tối thiểu 32 GB").outcome());
    }

    @Test void verifiedIntegratedGraphicsCanReplaceDiscreteGpuButMissingPortCannot() {
        products.removeIf(item -> Set.of("cpu", "mainboard", "vga").contains(item.product().category()));
        products.add(item("cpu", 2_000_000, "LGA1700", Map.of("integrated_graphics", "Intel UHD 730",
                "verified_fields", List.of("integrated_graphics"))));
        var board = item("mainboard", 2_000_000, "LGA1700", Map.of("ram_type", "DDR4", "display_outputs", List.of("HDMI"),
                "verified_fields", List.of("display_outputs")));
        products.add(board);
        var build = build("Build PC văn phòng dưới 15 triệu");
        assertEquals(7, build.products().size());
        assertTrue(build.build().checks().stream().anyMatch(check -> check.label().equals("Xuất hình tích hợp")));
        assertEquals("no_match", build("Build PC văn phòng RTX 5060 dưới 15 triệu").outcome());
        products.remove(board);
        products.add(item("mainboard", 2_000_000, "LGA1700", Map.of("ram_type", "DDR4", "display_outputs", List.of("HDMI"))));
        assertEquals("no_match", build("Build PC văn phòng dưới 15 triệu").outcome());
    }

    @Test void comparesThreeDistinctBlenderBuildsUsingTheBundledEvidence() throws Exception {
        products.removeIf(item -> item.product().category().equals("vga"));
        products.add(named(item("vga", 4_000_000, null, Map.of("vram_gb", 8)), "MSI GeForce RTX 4060 Ventus"));
        products.add(named(item("vga", 6_000_000, null, Map.of("vram_gb", 8)), "MSI GeForce RTX 5060 Ti"));
        products.add(named(item("vga", 8_000_000, null, Map.of("vram_gb", 12)), "Zotac GeForce RTX 5070"));
        var json = JsonMapper.builder().build();
        var source = new org.springframework.core.io.ClassPathResource("advisory/benchmarks.json");
        advisor = new ComponentBuildAdvisor(catalog, retrieval, new BenchmarkEvaluator(json, source), json);
        var result = build("Build PC Blender dưới 20 triệu");
        assertEquals("recommendations", result.outcome());
        assertEquals(2, result.build().alternatives().size());
        assertEquals(3, java.util.stream.Stream.concat(java.util.stream.Stream.of(result.build()), result.build().alternatives()
                        .stream().map(ComponentBuildAdvisor.Variant::build))
                .map(entry -> entry.items().stream().filter(part -> part.category().equals("vga")).findFirst().orElseThrow().productId()).distinct().count());
        assertEquals("BENCH-BMW27-5070", result.build().benchmarks().getFirst().evidenceId());
        assertTrue(result.build().alternatives().stream().allMatch(entry -> entry.build().total() <= 20_000_000));
        assertTrue(result.build().evidence().stream().anyMatch(evidence -> evidence.id().equals("KB-BLENDER")));
    }

    @Test void closestBuildKeepsTheBudgetCeilingAndRetainsTheEconomyAlternative() {
        useBlenderBenchmarkFixture(80);

        var result = build("Build PC Blender dưới 20 triệu");
        assertEquals("closest_budget", result.build().profile());
        assertEquals(18_500_000L, result.build().total());
        assertEquals("RTX 5070", result.products().get(3).get("name"));
        assertEquals("economy", result.build().alternatives().getFirst().build().profile());
        assertEquals(12_500_000L, result.build().alternatives().getFirst().build().total());
    }

    @Test void closerPriceWinsWhenBenchmarksAreSimilarUnlessCheapestIsExplicit() {
        useBlenderBenchmarkFixture(98);

        var result = build("Build PC Blender dưới 20 triệu");
        assertEquals("closest_budget", result.build().profile());
        assertEquals(18_500_000L, result.build().total());
        assertEquals("RTX 5070", result.products().get(3).get("name"));

        useBlenderBenchmarkFixture(80);
        var cheapest = build("Build PC Blender rẻ nhất dưới 20 triệu");
        assertEquals("economy", cheapest.build().profile());
        assertEquals(12_500_000L, cheapest.build().total());
    }

    @Test void budgetSearchRecoversTheClosestCompatibleBuildOutsideTheBeam() {
        for (int index = 1; index <= 70; index++) {
            products.add(item("ram", 1_000_000L + index * 500_000L, null, Map.of("memory_type", "DDR4", "capacity_gb", 16)));
        }
        products.add(item("ram", 38_300_000L, null, Map.of("memory_type", "DDR4", "capacity_gb", 16)));
        products.add(item("ram", 38_500_000L, null, Map.of("memory_type", "DDR5", "capacity_gb", 16)));
        products.add(item("ram", 38_700_000L, null, Map.of("memory_type", "DDR4", "capacity_gb", 16)));

        var result = build("Build PC chơi game dưới 50 triệu");
        assertEquals("closest_budget", result.build().profile());
        assertEquals(49_800_000L, result.build().total());
        assertEquals(50_000_000L, result.build().budget());
        assertEquals(49_800_000L, build("Build PC chơi game từ 45 đến 50 triệu").build().total());
    }

    @Test void requestToSpendCloseToTheBudgetOverridesAnEarlierCheapestPreference() {
        useBlenderBenchmarkFixture(98);
        var earlier = "Build PC Blender rẻ nhất dưới 20 triệu";
        var correction = "Hãy chọn cấu hình sát ngân sách";
        var messages = List.of(earlier, correction);
        var result = advisor.advise(messages, AdvisorPrompt.normalize(messages));

        assertEquals("closest_budget", result.build().profile());
        assertEquals(18_500_000L, result.build().total());
    }

    @Test void verifiedWorkloadFitWinsOverAPriceOnlyUpgrade() {
        products.removeIf(item -> item.product().category().equals("vga"));
        var suited = item("vga", 8_000_000L, null, Map.of("vram_gb", 8, "verified_fields", List.of("vram_gb")));
        var nearerBudget = item("vga", 11_000_000L, null, Map.of("vram_gb", 4, "verified_fields", List.of("vram_gb")));
        products.add(suited);
        products.add(nearerBudget);

        var result = build("Build PC chơi game dưới 20 triệu");
        assertEquals("best_value", result.build().profile());
        assertEquals(16_500_000L, result.build().total());
        assertEquals(suited.id().toString(), result.products().get(3).get("id"));
    }

    private void useBlenderBenchmarkFixture(double lowerCostScore) {
        products.removeIf(item -> item.product().category().equals("vga"));
        products.add(named(item("vga", 4_000_000, null, Map.of("vram_gb", 8)), "RTX 4060"));
        products.add(named(item("vga", 10_000_000, null, Map.of("vram_gb", 12)), "RTX 5070"));
        products.add(named(item("vga", 13_000_000, null, Map.of("vram_gb", 16)), "RTX 5070 Ti"));
        var samples = List.of(blenderSample("fixture-4060", "RTX 4060", lowerCostScore),
                blenderSample("fixture-5070", "RTX 5070", 100), blenderSample("fixture-5070ti", "RTX 5070 Ti", 150));
        advisor = new ComponentBuildAdvisor(catalog, retrieval, new BenchmarkEvaluator(samples), JsonMapper.builder().build());
    }

    private static BenchmarkEvaluator.Sample blenderSample(String id, String model, double score) {
        return new BenchmarkEvaluator.Sample(id, model, "vga", "BLENDER", "Fixture render", "4.4", "samples/minute",
                score, true, "https://example.com/fixture", "2020-01-01");
    }
}
