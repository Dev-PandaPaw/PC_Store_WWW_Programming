package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.ai.*;
import iuh.fit.nhom16.pcstore.advisory.BuildOptimizer.Option;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog.Item;
import iuh.fit.nhom16.pcstore.catalog.application.ProductRetrievalService;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;
import java.text.NumberFormat;
import java.util.*;
import java.util.regex.Pattern;

/** Retrieves live products and returns complete, checked builds with grounded explanations. */
@Service
public class ComponentBuildAdvisor {
    public record BuildItem(String category,String label,String productId,int quantity) {}
    public record Check(String label,String status,String detail,String compatibility,List<String> ruleIds) {}
    public record ComponentDecision(String productId, String componentType, List<String> matchedRequirements,
                                    List<String> evidenceIds, List<String> advantages, List<String> limitations,
                                    List<String> tradeOffs, String compatibilityStatus) {}
    public record Variant(List<Map<String,Object>> products, BuildReport build) {}
    public record FitReason(String title, String detail) {}
    public record BuildReport(String status,long total,long budget,List<BuildItem> items,List<Check> checks,
                              List<String> missingCategories,String retrieval,String profile,String summary,
                              List<RequirementResolver.Workload> workloads,List<KnowledgeRetriever.Evidence> evidence,
                              List<BenchmarkEvaluator.Sample> benchmarks,List<ComponentDecision> decisions,
                              List<Variant> alternatives, List<FitReason> fitReasons) {
        BuildReport withAlternatives(List<Variant> options) {
            return new BuildReport(status,total,budget,items,checks,missingCategories,retrieval,profile,summary,
                    workloads,evidence,benchmarks,decisions,options,fitReasons);
        }
    }
    private static final List<String> GROUPS=List.of("cpu","mainboard","ram","vga","storage","psu","case","cooling");
    private static final Map<String,String> LABELS=Map.of("cpu","CPU","mainboard","Mainboard","ram","RAM",
            "vga","Card đồ họa","storage","SSD / ổ lưu trữ","psu","Nguồn","case","Vỏ máy","cooling","Tản nhiệt CPU");
    private static final List<String> SUGGESTIONS=List.of("Build linh kiện rời dưới 35 triệu","Build PC màu trắng dưới 35 triệu","Tìm PC bộ lắp sẵn");
    private final RecommendationCatalog catalog;
    private final ProductRetrievalService retrieval;
    private final BenchmarkEvaluator benchmarks;
    private final KnowledgeRetriever knowledge;
    private final JsonMapper json;

    @org.springframework.beans.factory.annotation.Autowired
    public ComponentBuildAdvisor(RecommendationCatalog catalog, ProductRetrievalService retrieval,
                                 BenchmarkEvaluator benchmarks, JsonMapper json, KnowledgeRetriever knowledge) {
        this.catalog=catalog; this.retrieval=retrieval; this.benchmarks=benchmarks; this.json=json; this.knowledge=knowledge;
    }

    ComponentBuildAdvisor(RecommendationCatalog catalog, ProductRetrievalService retrieval, BenchmarkEvaluator benchmarks, JsonMapper json) {
        this(catalog, retrieval, benchmarks, json, new KnowledgeRetriever(null));
    }

    public static boolean requested(List<String> messages) {
        boolean build=false;
        for(String message:messages) {
            String text=CriteriaParser.normalize(message);
            boolean separate=text.matches("(?s).*(tung linh kien|linh kien roi|tron bo linh kien|tu (?:xay|ghep)\\s*(?:thanh\\s+)?(?:mot\\s*)?(?:bo\\s*)?(?:pc|cau hinh|may tinh)|khong(?: phai)?\\s*(?:mot|1)?\\s*(?:pc bo|bo (?:pc|may|mau))\\s*(?:hoan chinh|lap san|san)?).*");
            if(text.matches("(?s).*khong\\s*(?:muon|can)?\\s*(?:build|tu lap).*")) build=false;
            else if(separate) build=true;
            else if(text.matches("(?s).*(pc bo|lap san|may bo hoan chinh).*")) build=false;
            else if(text.matches("(?s).*(build\\s*(?:mot\\s*)?pc|(?:tu lap|lap rap|rap|lap)\\s*(?:mot\\s*)?(?:bo\\s*)?(?:pc|may tinh)).*")) build=true;
            else if(text.matches("(?s).*(chuot|ban phim|man hinh).*" ) && CriteriaParser.hasExplicitGroup(message)
                    && !text.matches("(?s).*(card man hinh|kem|them|cau hinh|build).*")) build=false;
        }
        return build;
    }

    public AiAdvisorService.ChatResponse advise(List<String> messages,ProductCriteria criteria,String client) {
        return advise(messages,criteria,client,item->true);
    }

    public AiAdvisorService.ChatResponse advise(List<String> messages,ProductCriteria criteria,String client,java.util.function.Predicate<Item> required) {
        return advise(messages, AdvisorPrompt.forBuild(messages, criteria), required);
    }

    AiAdvisorService.ChatResponse advise(List<String> messages, AdvisorPrompt prompt) {
        return advise(messages, prompt, item -> true);
    }

    private AiAdvisorService.ChatResponse advise(List<String> messages, AdvisorPrompt prompt,
                                                java.util.function.Predicate<Item> required) {
        ProductCriteria criteria = prompt.criteria();
        if (prompt.maxPrice() == null) return response("Bạn dự kiến chi tối đa bao nhiêu cho cấu hình tự lắp?",
                List.of(), "clarification", criteria, null);
        if (prompt.minPrice() != null && prompt.minPrice() > prompt.maxPrice())
            return response("Mức giá tối thiểu đang cao hơn ngân sách tối đa. Bạn muốn dùng khoảng giá nào?",
                    List.of(), "clarification", criteria, null);
        String last = CriteriaParser.normalize(messages.getLast());
        if (last.matches("(?s).*(?:bao gom|kem theo|kem ca|tinh ca|ngan sach cho ca|va)\\s+(?:mot\\s+)?(?:man hinh|chuot|ban phim).*"))
            return response("Bạn muốn dành tối đa bao nhiêu cho thùng máy và bao nhiêu cho màn hình hoặc phụ kiện?",
                    List.of(), "clarification", criteria, null);
        if (last.matches("(?s).*(da co|giu lai|dang dung).*"))
            return response("Bạn có thể chọn linh kiện đang có trong mục Build PC để kiểm tra tương thích. Bạn có muốn mình đề xuất một cấu hình lắp mới không?",
                    List.of(), "clarification", criteria, null);

        var plan = prompt.hardwarePlan();
        var candidates = catalog.buildCandidates(GROUPS, prompt.maxPrice()).stream()
                .filter(item -> eligible(item, prompt, required)).toList();
        List<String> withoutGpu = GROUPS.stream().filter(group -> !group.equals("vga")).toList();
        List<String> missing = withoutGpu.stream().filter(group -> BuildRules.part(candidates, group) == null)
                .map(LABELS::get).toList();
        if (!missing.isEmpty()) return noMatch("Thiếu linh kiện còn hàng đáp ứng yêu cầu: " + String.join(", ", missing) + ".",
                criteria, missing, "catalog");

        Map<String, Integer> relevance = relevance(prompt, candidates);
        String retrievalMode = relevance.isEmpty() ? "catalog" : "vector";
        var ranking = new BuildRankingService(prompt, benchmarks.evaluate(candidates, plan), relevance);
        List<Option> found = new ArrayList<>(BuildOptimizer.search(GROUPS, candidates, prompt, ranking, false));
        if (!plan.requireDedicatedGpu() && plan.minimumVramGb() == 0 && prompt.requirements().gpu() == null
                && !"gaming".equals(prompt.category()) && RequirementResolver.weight(plan, "vga") < 3) {
            found.addAll(BuildOptimizer.search(withoutGpu, candidates, prompt, ranking, true));
        }
        if (found.isEmpty()) {
            List<String> missingGpu = BuildRules.part(candidates, "vga") == null ? List.of(LABELS.get("vga")) : List.of();
            return noMatch("Chưa tìm được cấu hình đầy đủ trong khoảng ngân sách và các điều kiện đã nêu. "
                    + "Hệ thống đã loại các xung đột đã biết và giữ nguyên yêu cầu phần cứng của bạn.",
                    criteria, missingGpu, retrievalMode);
        }

        Set<UUID> ids = new HashSet<>();
        found.forEach(option -> option.items().forEach(item -> ids.add(item.id())));
        var current = catalog.findAll(ids);
        var refreshed = ids.stream().sorted().map(current::get).filter(Objects::nonNull)
                .filter(item -> eligible(item, prompt, required)).toList();
        ranking = new BuildRankingService(prompt, benchmarks.evaluate(refreshed, plan), relevance);
        var valid = refresh(found, current, prompt, required, ranking);
        if (valid.isEmpty())
            throw new AiFailure(409, "BUILD_CATALOG_CHANGED", "Giá, tồn kho hoặc thông số vừa thay đổi. Hãy gửi lại yêu cầu để chọn cấu hình mới.");

        var choices = ranking.rank(valid);
        List<KnowledgeRetriever.Evidence> sources = new ArrayList<>(plan.evidence());
        String context = String.join(" ", plan.workloads().stream().map(RequirementResolver.Workload::label).toList())
                + " CPU GPU RAM SSD " + String.join(" ", prompt.priorities());
        sources.addAll(knowledge.guidance(context, !relevance.isEmpty()));
        var primary = render(choices.getFirst(), prompt, retrievalMode, ranking, null, sources);
        List<Variant> alternatives = new ArrayList<>();
        for (var choice : choices.subList(1, choices.size())) {
            alternatives.add(render(choice, prompt, retrievalMode, ranking, choices.getFirst().option(), sources));
        }
        var build = primary.build().withAlternatives(List.copyOf(alternatives));
        String message = "Phương án chính có tổng giá " + vnd(build.total()) + ", trong ngân sách " + vnd(build.budget()) + ".";
        if (!alternatives.isEmpty()) message += " Có thêm " + alternatives.size() + " phương án để so sánh.";
        return response(message, primary.products(), "recommendations", criteria, build);
    }

    private static boolean eligible(Item item, AdvisorPrompt prompt, java.util.function.Predicate<Item> required) {
        return item.purchasable() && GROUPS.contains(item.product().category()) && item.product().price() > 0
                && item.product().price() <= prompt.maxPrice() && prompt.requirements().matches(item)
                && BuildRules.matchesMinimum(item, prompt.hardwarePlan()) && required.test(item);
    }

    private static List<Option> refresh(List<Option> found, Map<UUID, Item> current, AdvisorPrompt prompt,
                                        java.util.function.Predicate<Item> required, BuildRankingService ranking) {
        List<Option> valid = new ArrayList<>();
        for (Option option : found) {
            List<Item> items = new ArrayList<>();
            for (Item old : option.items()) {
                Item active = current.get(old.id());
                if (active == null || !active.product().category().equals(old.product().category()) || !eligible(active, prompt, required)) break;
                items.add(active);
            }
            if (items.size() != option.items().size() || !BuildRules.valid(items)) continue;
            if (BuildRules.part(items, "vga") == null && !BuildRules.canUseIntegratedGraphics(items, prompt.hardwarePlan())) continue;
            long total = items.stream().mapToLong(item -> item.product().price()).sum();
            if (total > prompt.maxPrice() || total < Objects.requireNonNullElse(prompt.minPrice(), 0L)) continue;
            valid.add(new Option(List.copyOf(items), total, items.stream().mapToDouble(ranking::merit).sum(),
                    items.stream().mapToDouble(ranking::balanced).sum()));
        }
        return valid;
    }

    private Map<String,Integer> relevance(AdvisorPrompt prompt, List<Item> current) {
        try {
            var evidence = retrieval.retrieve(json.writeValueAsString(prompt), current.stream().map(Item::product).toList());
            Map<String,Integer> result = new LinkedHashMap<>();
            for (var product : evidence.products()) {
                if (evidence.documentIds().containsKey(product.id())) result.put(product.id(), result.size());
            }
            return result;
        } catch (RuntimeException unavailable) {
            return Map.of();
        }
    }

    private Variant render(BuildRankingService.Ranked chosen, AdvisorPrompt prompt, String retrievalMode,
                           BuildRankingService ranking, Option baseline, List<KnowledgeRetriever.Evidence> sources) {
        var plan = prompt.hardwarePlan();
        var option = chosen.option();
        var items = option.items();
        List<Check> checks = chosen.checks().stream().map(check -> new Check(check.label(),
                check.status() == BuildRules.Status.COMPATIBLE ? "passed" : "needs_verification",
                check.detail(), check.status().name(), check.rules())).toList();
        var decisions = items.stream().map(item -> decision(item, chosen, prompt, ranking, baseline)).toList();
        var evidence = new ArrayList<>(sources);
        var ruleIds = new ArrayList<>(List.of("CR19", "CR20", "CR21"));
        chosen.checks().forEach(check -> ruleIds.addAll(check.rules()));
        evidence.addAll(KnowledgeRetriever.ruleEvidence(ruleIds));
        var build = new BuildReport(checks.stream().allMatch(check -> check.status().equals("passed")) ? "compatible" : "needs_verification",
                option.total(), prompt.maxPrice(), items.stream().map(item -> new BuildItem(item.product().category(),
                LABELS.get(item.product().category()), item.id().toString(), 1)).toList(),
                checks, List.of(), retrievalMode, chosen.profile(), summary(option, baseline, chosen.profile()), plan.workloads(), List.copyOf(evidence),
                items.stream().flatMap(item -> ranking.evidence(item).stream()).distinct().toList(), decisions, List.of(),
                fitReasons(items, prompt));
        List<Map<String,Object>> cards = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            var product = items.get(i).product();
            Map<String,Object> card = json.convertValue(product, new TypeReference<LinkedHashMap<String,Object>>() {});
            card.put("url", "/products/" + product.slug());
            card.put("reasons", decisions.get(i).advantages());
            cards.add(card);
        }
        return new Variant(List.copyOf(cards), build);
    }

    private static String summary(Option option, Option baseline, String profile) {
        if (baseline == null) return switch (profile) {
            case "economy" -> "Ưu tiên tổng giá thấp nhất trong các phương án tìm được.";
            case "best_value" -> "Ưu tiên mức đáp ứng tác vụ theo thông số có thể kiểm chứng, rồi chọn giá sát ngân sách.";
            default -> "Phương án có tổng giá sát nhất với ngân sách trong nhóm cấu hình có mức đáp ứng tương đương.";
        };
        var changed = option.items().stream().filter(item -> {
            var old = BuildRules.part(baseline.items(), item.product().category());
            return old == null || !old.id().equals(item.id());
        }).map(item -> LABELS.get(item.product().category())).toList();
        long difference = option.total() - baseline.total();
        String price = difference == 0 ? "Cùng tổng giá" : difference < 0 ? "Tiết kiệm " + vnd(-difference) : "Thêm " + vnd(difference);
        if (BuildRules.part(option.items(), "vga") == null && BuildRules.part(baseline.items(), "vga") != null)
            return price + ". Dùng đồ họa tích hợp để xuất hình.";
        return price + ". Các nhóm thay đổi gồm " + String.join(", ", changed) + ".";
    }

    private static List<FitReason> fitReasons(List<Item> items, AdvisorPrompt prompt) {
        var plan = prompt.hardwarePlan();
        return items.stream()
                .sorted(Comparator.comparingDouble((Item item) -> RequirementResolver.weight(plan, item.product().category())).reversed())
                .map(item -> fitReason(item, prompt))
                .filter(Objects::nonNull).limit(3).toList();
    }

    private static FitReason fitReason(Item item, AdvisorPrompt prompt) {
        String group = item.product().category();
        String field = switch (group) {
            case "cpu" -> "cores";
            case "vga" -> "vram_gb";
            case "ram", "storage" -> "capacity_gb";
            default -> null;
        };
        if (field == null) return null;
        Double value = BuildRules.number(BuildRules.verified(item, field));
        if (value == null || value <= 0) return null;
        String amount = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(value);
        Integer requested = switch (group) {
            case "ram" -> prompt.requirements().ramGb();
            case "storage" -> prompt.requirements().storageGb();
            default -> null;
        };
        if (requested != null && value >= requested) {
            return new FitReason(group.equals("ram") ? "RAM đúng dung lượng bạn cần" : "Đủ dung lượng lưu trữ bạn cần",
                    item.product().name() + " có " + amount + " GB, đáp ứng yêu cầu từ "
                            + NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN")).format(requested) + " GB của bạn.");
        }

        var plan = prompt.hardwarePlan();
        var workload = plan.workloads().stream()
                .filter(entry -> RequirementResolver.weight(entry, group, plan.cpuRenderer()) > 0)
                .max(Comparator.comparingDouble(entry -> RequirementResolver.weight(entry, group, plan.cpuRenderer())))
                .orElse(null);
        if (workload == null) return null;
        String context = switch (workload.id()) {
            case "DOCKER" -> "các container và công cụ phát triển";
            case "ANDROID_STUDIO", "PROGRAMMING" -> "dự án, IDE và các tác vụ biên dịch";
            case "GAMING", "VALORANT" -> "trò chơi và các ứng dụng chạy cùng";
            case "VIDEO_EDITING" -> "phần mềm chỉnh sửa video và dự án đang dựng";
            case "BLENDER", "GRAPHICS", "PHOTOSHOP" -> "dự án đồ họa và các tệp đang xử lý";
            case "LOCAL_AI" -> "mô hình AI và công cụ chạy cục bộ";
            case "OFFICE" -> "bảng tính, trình duyệt và ứng dụng văn phòng";
            default -> "ứng dụng bạn chạy cho " + workload.label();
        };
        String benefit = switch (group) {
            case "cpu" -> value > 1
                    ? " Các nhân có thể chia tải khi chạy đồng thời " + context + "."
                    : " CPU đảm nhiệm việc chạy " + context + ".";
            case "vga" -> switch (workload.id()) {
                case "GAMING", "VALORANT" -> " VRAM lưu texture và dữ liệu hình ảnh trong lúc chơi.";
                case "BLENDER" -> " VRAM chứa hình học và texture khi render bằng GPU.";
                case "VIDEO_EDITING" -> " VRAM lưu khung hình và dữ liệu hiệu ứng khi phần mềm dùng tăng tốc GPU.";
                case "LOCAL_AI" -> " VRAM dành cho mô hình và dữ liệu đang chạy trên GPU.";
                default -> " VRAM lưu dữ liệu đang được xử lý trên GPU.";
            };
            case "ram" -> " Dung lượng này cấp bộ nhớ làm việc cho " + context + ".";
            default -> " Ổ lưu trữ dành chỗ cho " + context + ".";
        };
        if (workload.id().equals("VIDEO_EDITING")) {
            benefit = switch (group) {
                case "cpu" -> " CPU xử lý các tác vụ như giải mã video nguồn và mã hóa khi xuất tệp.";
                case "storage" -> " Dung lượng này dành cho video nguồn, bộ nhớ đệm và tệp đã xuất.";
                default -> benefit;
            };
        }
        String unit = switch (group) {
            case "cpu" -> " nhân";
            case "vga" -> " GB VRAM";
            default -> " GB";
        };
        String purpose = switch (workload.id()) {
            case "GAMING" -> "chơi game";
            case "OFFICE" -> "công việc văn phòng";
            case "PROGRAMMING" -> "lập trình";
            case "GRAPHICS" -> "đồ họa";
            case "VIDEO_EDITING" -> "chỉnh sửa video";
            default -> workload.label();
        };
        return new FitReason(LABELS.get(group) + " cho " + purpose, item.product().name()
                + " có " + amount + unit + " theo thông số đã xác minh." + benefit);
    }

    private static ComponentDecision decision(Item item, BuildRankingService.Ranked chosen, AdvisorPrompt prompt,
                                              BuildRankingService ranking, Option baseline) {
        var plan = prompt.hardwarePlan();
        String group = item.product().category();
        var groupChecks = chosen.checks().stream().filter(check -> check.categories().contains(group)).toList();
        var applicable = plan.workloads().stream().filter(workload -> RequirementResolver.weight(workload, group, plan.cpuRenderer()) > 0).toList();
        var measurements = ranking.evidence(item);
        List<String> advantages = new ArrayList<>(reasons(item, prompt));
        measurements.forEach(sample -> advantages.add("Có phép đo " + sample.testName() + " trên phiên bản " + sample.softwareVersion() + "."));
        var evidence = new LinkedHashSet<String>();
        evidence.add("CATALOG:" + item.id());
        groupChecks.forEach(check -> evidence.addAll(check.rules()));
        applicable.stream().map(RequirementResolver.Workload::evidenceId).filter(Objects::nonNull).forEach(evidence::add);
        measurements.stream().map(BenchmarkEvaluator.Sample::evidenceId).forEach(evidence::add);
        List<String> limitations = new ArrayList<>();
        groupChecks.stream().filter(check -> check.status() == BuildRules.Status.UNKNOWN)
                .map(BuildRules.Check::detail).distinct().forEach(limitations::add);
        if (List.of("cpu", "vga").contains(group) && !applicable.isEmpty() && measurements.isEmpty())
            limitations.add("Chưa có benchmark cùng điều kiện để so sánh linh kiện này theo workload.");
        List<String> tradeOffs = new ArrayList<>();
        if (baseline != null) {
            var old = BuildRules.part(baseline.items(), group);
            if (old != null && !old.id().equals(item.id())) {
                long difference = item.product().price() - old.product().price();
                tradeOffs.add("Thay " + old.product().name() + (difference == 0 ? " với cùng giá."
                        : difference < 0 ? " và giảm " + vnd(-difference) + "." : " và tăng " + vnd(difference) + "."));
            }
        }
        if (plan.prioritizeUpgrades() && group.equals("mainboard")) {
            Double slots = BuildRules.number(BuildRules.verified(item, "dimm_slots"));
            Double used = BuildRules.number(BuildRules.verified(BuildRules.part(chosen.option().items(), "ram"), "module_count"));
            if (slots != null && used != null && slots > used)
                advantages.add("Còn " + (int) (slots - used) + " khe RAM theo thông số đã xác minh.");
        }
        return new ComponentDecision(item.id().toString(), group, applicable.stream().map(RequirementResolver.Workload::label).toList(),
                List.copyOf(evidence), List.copyOf(advantages), List.copyOf(limitations), List.copyOf(tradeOffs),
                groupChecks.stream().allMatch(check -> check.status() == BuildRules.Status.COMPATIBLE) ? "COMPATIBLE" : "UNKNOWN");
    }

    private AiAdvisorService.ChatResponse noMatch(String message, ProductCriteria criteria, List<String> missing, String retrievalMode) {
        return response(message, List.of(), "no_match", criteria,
                new BuildReport("no_match", 0, criteria.maxBudget(), List.of(), List.of(), missing, retrievalMode,
                        null, null, List.of(), List.of(), List.of(), List.of(), List.of(), List.of()));
    }

    private AiAdvisorService.ChatResponse response(String message, List<Map<String,Object>> products, String outcome,
                                                   ProductCriteria criteria, BuildReport build) {
        return new AiAdvisorService.ChatResponse(message, products, outcome, null, criteria, SUGGESTIONS, null, build);
    }

    private static String fact(Item item,String... keys) {
        if(item==null) return null;
        for(String key:keys) {
            Object value=item.componentSpecs().get(key);
            if(value!=null && !value.toString().isBlank()) return value.toString().toUpperCase(Locale.ROOT).replaceAll("[\\s-]","");
        }
        return null;
    }
    private static Double number(Item item,String... keys) {
        String value=fact(item,keys);
        if(value==null) return null;
        try { double n=Double.parseDouble(value); return Double.isFinite(n)&&n>0 ? n : null; } catch(NumberFormatException error) { return null; }
    }

    private static List<String> reasons(Item item, AdvisorPrompt prompt) {
        String use = switch (Objects.toString(prompt.category(), "general")) {
            case "gaming" -> "chơi game và xử lý tác vụ nặng";
            case "graphics" -> "thiết kế và xử lý đồ họa";
            case "office" -> "học tập và làm việc văn phòng";
            default -> "sử dụng PC";
        };
        String group = item.product().category();
        String role = switch (group) {
            case "cpu" -> "CPU xử lý ứng dụng và các tác vụ nền trong lúc " + use + ".";
            case "vga" -> "GPU rời xử lý hình ảnh cho cấu hình " + use + ".";
            case "ram" -> "RAM giữ dữ liệu ứng dụng đang mở khi " + use + ".";
            case "storage" -> "Ổ lưu trữ dành cho hệ điều hành, ứng dụng và dữ liệu phục vụ nhu cầu " + use + ".";
            case "mainboard" -> "Mainboard được đối chiếu với socket CPU và chuẩn RAM khi danh mục có thông số.";
            case "psu" -> "Nguồn được đối chiếu với công suất và đầu cấp điện của cấu hình khi danh mục có thông số.";
            case "case" -> "Vỏ được đối chiếu với kích thước và khổ của linh kiện đã chọn khi danh mục có thông số.";
            default -> "Tản CPU được đối chiếu với socket và khoảng trống trong vỏ khi danh mục có thông số.";
        };
        String spec = switch (group) {
            case "cpu" -> describe(item, "cores", "CPU", " nhân");
            case "vga" -> describe(item, "vram_gb", "VRAM", " GB");
            case "ram" -> describe(item, "capacity_gb", "Dung lượng RAM", " GB");
            case "storage" -> describe(item, "capacity_gb", "Dung lượng lưu trữ", " GB");
            case "psu" -> describe(item, "wattage_w", "Công suất nguồn", " W");
            case "case" -> describe(item, "max_gpu_length_mm", "Chiều dài GPU tối đa", " mm");
            case "cooling" -> prompt.priorities().contains("low-noise") ? describe(item, "noise_dba", "Độ ồn công bố", " dBA") : null;
            default -> null;
        };
        return spec == null ? List.of(role) : List.of(role, spec);
    }

    private static String describe(Item item, String key, String label, String unit) {
        if (number(item, key) == null) return null;
        String note = item.componentSpecs().get("verified_fields") instanceof Collection<?> fields && fields.contains(key)
                ? " theo thông số đã xác minh." : " theo danh mục, cần đối chiếu với nhà sản xuất.";
        return label + " " + item.componentSpecs().get(key) + unit + note;
    }
    public record Requirements(String cpuBrand,String cpuModel,String gpu,String ddr,String color,Integer ramGb,Integer storageGb,
                               String preferredGpu, String preferredColor, Integer preferredRamGb, Integer preferredStorageGb) {
        private static final Pattern CPU_MODEL=Pattern.compile("\\bi[3579][- ]?\\d{4,5}[a-z]*\\b|\\bryzen\\s*[3579][ -]*\\d{4}[a-z0-9]*\\b");
        private static final Pattern GPU_MODEL=Pattern.compile("\\b(?:rtx|gtx|rx)\\s*\\d{3,4}(?:\\s*(?:ti|xtx|xt))?(?:\\s*super)?\\b");
        private static String model(Pattern pattern,String value) {
            var match=pattern.matcher(CriteriaParser.normalize(value));
            return match.find()?match.group().replaceAll("[\\s-]",""):null;
        }
        static Requirements from(List<String> messages) {
            String brand=null,cpuModel=null,gpu=null,ddr=null,color=null,preferredGpu=null,preferredColor=null;
            Integer ram=null,storage=null,preferredRam=null,preferredStorage=null;
            for(String message:messages) {
                String text=CriteriaParser.normalize(message);
                if(text.matches("(?s).*\\bintel\\b.*")) brand="intel";
                if(text.matches("(?s).*\\b(?:amd|ryzen)\\b.*")) brand="amd";
                var match=CPU_MODEL.matcher(text);
                if(match.find()) cpuModel=match.group().replaceAll("[\\s-]","");
                match=GPU_MODEL.matcher(text);
                if(match.find()) {
                    String value=match.group().replaceAll("\\s","");
                    if (preferred(text, match.start())) preferredGpu = value;
                    else gpu = value;
                }
                match=Pattern.compile("\\bddr[345]\\b").matcher(text); if(match.find()) ddr=match.group();
                match=Pattern.compile("mau (trang|den)").matcher(text);
                if (match.find()) {
                    String value=match.group(1).equals("trang") ? "white" : "black";
                    if (preferred(text, match.start())) preferredColor = value;
                    else color = value;
                }
                match=Pattern.compile("(?:ram\\s*(?:ddr[345]\\s*)?(?:toi thieu\\s+|it nhat\\s+|tu\\s+)?(\\d{1,5})\\s*gb|\\b(\\d{1,5})\\s*gb\\s*(?:ram|ddr[345]))").matcher(text);
                if(match.find()) {
                    int value = Integer.parseInt(match.group(1)!=null ? match.group(1) : match.group(2));
                    if (preferred(text, match.start())) preferredRam = value;
                    else ram = value;
                }
                match=Pattern.compile("(?:ssd|o cung|luu tru)\\s*(?:toi thieu\\s+|it nhat\\s+|tu\\s+)?(\\d{1,5})\\s*(tb|gb)").matcher(text);
                if(match.find()) {
                    int value = Integer.parseInt(match.group(1))*(match.group(2).equals("tb")?1000:1);
                    if (preferred(text, match.start())) preferredStorage = value;
                    else storage = value;
                }
            }
            return new Requirements(brand,cpuModel,gpu,ddr,color,ram,storage,preferredGpu,preferredColor,preferredRam,preferredStorage);
        }

        private static boolean preferred(String text, int offset) {
            String prefix = text.substring(Math.max(0, offset - 48), offset);
            return prefix.matches("(?s).*(?:uu tien|thich|neu co the)[^,.!?:\\n]*")
                    && !prefix.matches("(?s).*(?:bat buoc|toi thieu|it nhat)[^,.!?:\\n]*");
        }

        boolean matchesPreferredGpu(Item item) {
            return preferredGpu != null && preferredGpu.equals(model(GPU_MODEL, item.product().name()));
        }

        boolean matchesPreferredColor(Item item) {
            if (preferredColor == null) return false;
            String text=CriteriaParser.normalize(item.product().searchable());
            return text.contains(preferredColor) || text.contains(preferredColor.equals("white") ? "trang" : "den");
        }
        boolean matches(Item item) {
            String group=item.product().category(),text=CriteriaParser.normalize(item.product().searchable()).replaceAll("[\\s-]","");
            if(group.equals("cpu") && cpuBrand!=null && !text.contains(cpuBrand)) return false;
            if(group.equals("cpu") && cpuModel!=null && !cpuModel.equals(model(CPU_MODEL,item.product().name()))) return false;
            if(group.equals("vga") && gpu!=null && !gpu.equals(model(GPU_MODEL,item.product().name()))) return false;
            if(Set.of("ram","mainboard").contains(group) && ddr!=null && !text.contains(ddr)) return false;
            if(group.equals("case") && color!=null && !text.contains(color) && !text.contains(color.equals("white")?"trang":"den")) return false;
            if(group.equals("ram") && ramGb!=null && (number(item,"capacity_gb")==null || number(item,"capacity_gb")<ramGb)) return false;
            return !group.equals("storage") || storageGb==null || number(item,"capacity_gb")!=null && number(item,"capacity_gb")>=storageGb;
        }
    }
    private static String vnd(long amount) { return NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN")).format(amount)+" ₫"; }
}
