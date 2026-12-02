package iuh.fit.nhom16.pcstore.advisory;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import iuh.fit.nhom16.pcstore.ai.CriteriaParser;
import iuh.fit.nhom16.pcstore.ai.ProductCriteria;
import iuh.fit.nhom16.pcstore.catalog.api.dto.StoreProduct;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

public record AdvisorPrompt(@JsonIgnore ProductCriteria criteria, String selection, String gameTitle,
        List<String> priorities, ComponentBuildAdvisor.Requirements requirements,
        RequirementResolver.HardwarePlan hardwarePlan) {
    private static final Pattern GAMING = Pattern.compile("\\bgame\\b|tac vu nang|da nhiem nang");
    private static final Pattern PREBUILT = Pattern.compile("\\bpc bo\\b|lap san|may bo hoan chinh|nguyen bo"
            + "|khong\\s*(?:muon|can)?\\s*(?:build|tu lap)");
    private static final Pattern COMPARISON = Pattern.compile("so sanh|ca hai");

    public static AdvisorPrompt normalize(List<String> messages) {
        ProductCriteria criteria = ProductCriteria.empty();
        Set<String> priorities = new LinkedHashSet<>();
        boolean prebuilt = false;
        boolean compare = false;
        var scope = RequirementResolver.workloadScope(messages);
        int scopeStart = messages.size() - scope.size();
        for (int index = 0; index < messages.size(); index++) {
            if (index > 0 && index == scopeStart) {
                criteria = new ProductCriteria(List.of(), null, criteria.minBudget(), criteria.maxBudget(),
                        false, false, false, List.of());
                priorities.clear();
                prebuilt = false;
                compare = false;
            }
            String message = messages.get(index);
            String text = CriteriaParser.normalize(message);
            criteria = CriteriaParser.parse(message, criteria);
            if (GAMING.matcher(text).find() && CriteriaParser.purpose(text) == null
                    && (criteria.groups().isEmpty() || criteria.groups().contains("pc"))) {
                criteria = gaming(criteria);
            }
            boolean mentionsPrebuilt = PREBUILT.matcher(text).find();
            boolean mentionsBuild = ComponentBuildAdvisor.requested(List.of(message));
            if (CriteriaParser.hasExplicitGroup(message) && !criteria.groups().contains("pc")) {
                prebuilt = false;
                compare = false;
            }
            if (mentionsPrebuilt || mentionsBuild) {
                compare = mentionsPrebuilt && COMPARISON.matcher(text).find()
                        && (mentionsBuild || text.matches("(?s).*(?:tu lap|lap rap|build pc).*"));
                prebuilt = mentionsPrebuilt && !mentionsBuild;
            }
            if (text.matches("(?s).*(?:yen tinh|do on thap|chay em|it on).*"))
                priorities.add("low-noise");
            if (text.matches("(?s).*(?:hieu nang|toc do|tac vu nang|da nhiem nang).*"))
                priorities.add("performance");
            if (text.matches("(?s).*(?:tiet kiem|gia thap|gia re).*"))
                priorities.add("value");
            if (text.matches("(?s).*(?:tiet kiem dien|it ton dien|hieu suat nang luong).*"))
                priorities.add("energy");
        }
        var hardwarePlan = RequirementResolver.resolve(scope);
        boolean components = ComponentBuildAdvisor.requested(scope);
        var requirements = ComponentBuildAdvisor.Requirements.from(scope);
        boolean software = hardwarePlan.workloads().stream().anyMatch(workload -> List.of("DOCKER", "ANDROID_STUDIO",
                "PROGRAMMING", "BLENDER", "PHOTOSHOP", "LOCAL_AI", "CAD", "DATA_ANALYSIS", "VIDEO_EDITING").contains(workload.id()));
        if (criteria.groups().isEmpty() && !hardwarePlan.workloads().isEmpty()) {
            criteria = new ProductCriteria(List.of("pc"), criteria.purpose(), criteria.minBudget(), criteria.maxBudget(),
                    criteria.inStockOnly(), criteria.cheaper(), criteria.cheapest(), criteria.keywords());
        }
        if (criteria.groups().contains("pc")) {
            List<String> groups = criteria.groups().stream().filter(group -> switch (group) {
                case "cpu" -> requirements.cpuModel() == null;
                case "vga" -> requirements.gpu() == null && requirements.preferredGpu() == null;
                case "ram" -> requirements.ramGb() == null && requirements.preferredRamGb() == null && requirements.ddr() == null;
                case "storage" -> requirements.storageGb() == null && requirements.preferredStorageGb() == null;
                default -> true;
            }).toList();
            criteria = new ProductCriteria(groups, criteria.purpose(), criteria.minBudget(), criteria.maxBudget(),
                    criteria.inStockOnly(), criteria.cheaper(), criteria.cheapest(), criteria.keywords());
        }
        boolean singlePc = criteria.groups().isEmpty() || criteria.groups().equals(List.of("pc"));
        String title = singlePc && !components && !software ? GameRequirementsService.gameTitle(scope) : null;
        if (title != null)
            criteria = gaming(criteria);
        String selection = compare && criteria.groups().equals(List.of("pc")) ? "both"
                : components ? "components"
                : criteria.groups().equals(List.of("pc"))
                        ? (prebuilt ? "prebuilt" : "components")
                        : "products";
        return new AdvisorPrompt(criteria, selection, title, List.copyOf(priorities), requirements, hardwarePlan);
    }

    static AdvisorPrompt forBuild(List<String> messages, ProductCriteria criteria) {
        AdvisorPrompt parsed = normalize(messages);
        return new AdvisorPrompt(criteria, "components", parsed.gameTitle(), parsed.priorities(), parsed.requirements(),
                parsed.hardwarePlan());
    }

    private static ProductCriteria gaming(ProductCriteria criteria) {
        return new ProductCriteria(criteria.groups().isEmpty() ? List.of("pc") : criteria.groups(),
                "gaming", criteria.minBudget(), criteria.maxBudget(),
                criteria.inStockOnly(), criteria.cheaper(), criteria.cheapest(), criteria.keywords());
    }

    String catalogCategory() {
        if (criteria.groups().size() != 1)
            return null;
        String group = criteria.groups().getFirst();
        return group.equals("pc") ? pcCategory(criteria.purpose()) : group;
    }

    static String pcCategory(String purpose) {
        return switch (purpose == null ? "" : purpose) {
            case "gaming" -> "pc-gaming";
            case "graphics" -> "pc-workstation";
            case "office" -> "pc-office";
            default -> "pc";
        };
    }

    boolean matchesCapacity(StoreProduct product) {
        if (!product.category().startsWith("pc-"))
            return true;
        if (hardwarePlan.requiredGpuBrand() != null && !BuildRules.gpuBrandMatches(product.searchable(), hardwarePlan.requiredGpuBrand()))
            return false;
        int minimumRam = Math.max(hardwarePlan.minimumRamGb(), requirements.ramGb() == null ? 0 : requirements.ramGb());
        if (minimumRam == 0 && requirements.storageGb() == null) return true;
        var descriptions = new ArrayList<>(product.specs().stream().map(StoreProduct.Spec::label).toList());
        product.technicalSpecs().forEach(spec -> descriptions.add(spec.label() + " " + spec.value()));
        var specs = ComponentBuildAdvisor.Requirements.from(descriptions);
        return (minimumRam == 0 || enough(specs.ramGb(), minimumRam)) && enough(specs.storageGb(), requirements.storageGb());
    }

    private static boolean enough(Integer capacity, Integer minimum) {
        return minimum == null || capacity != null && capacity >= minimum;
    }

    @JsonProperty
    public String category() {
        return criteria.purpose();
    }

    @JsonProperty
    public Long minPrice() {
        return criteria.minBudget();
    }

    @JsonProperty
    public Long maxPrice() {
        return criteria.maxBudget();
    }

    @JsonProperty
    public List<String> productGroups() {
        return criteria.groups();
    }

    @JsonProperty
    public List<String> keywords() {
        return criteria.keywords();
    }

    @JsonProperty
    public boolean inStockOnly() {
        return criteria.inStockOnly();
    }
}
