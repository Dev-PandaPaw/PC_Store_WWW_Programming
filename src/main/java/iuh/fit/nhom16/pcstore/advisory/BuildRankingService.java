package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.advisory.BuildOptimizer.Option;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog.Item;

import java.util.*;

final class BuildRankingService {
    private static final double NEAR_BEST_FIT = 0.95;
    record Ranked(String profile, Option option, List<BuildRules.Check> checks) {}

    private final AdvisorPrompt prompt;
    private final Map<UUID, List<BenchmarkEvaluator.Measurement>> benchmarks;
    private final Map<UUID, Double> merit = new HashMap<>();
    private final Map<UUID, Double> balanced = new HashMap<>();

    BuildRankingService(AdvisorPrompt prompt, Map<UUID, List<BenchmarkEvaluator.Measurement>> benchmarks,
                        Map<String, Integer> relevance) {
        this.prompt = prompt;
        this.benchmarks = benchmarks;
        for (var entry : relevance.entrySet()) {
            // Relevance is a query matching signal. It never contributes to measured performance.
            semantic.put(entry.getKey(), 0.008 / (1 + entry.getValue()));
        }
    }

    private final Map<String, Double> semantic = new HashMap<>();

    double merit(Item item) { return merit.computeIfAbsent(item.id(), ignored -> score(item)); }

    double balanced(Item item) {
        return balanced.computeIfAbsent(item.id(), ignored -> {
            String group = item.product().category();
            double expense = item.product().price() / (double) Math.max(1, prompt.maxPrice());
            double target = switch (group) {
                case "cpu", "vga", "ram", "storage" -> {
                    double weight = Math.max(1, RequirementResolver.weight(prompt.hardwarePlan(), group));
                    double sum = List.of("cpu", "vga", "ram", "storage").stream()
                            .mapToDouble(type -> Math.max(1, RequirementResolver.weight(prompt.hardwarePlan(), type))).sum();
                    yield 0.68 * weight / sum;
                }
                default -> 0.08;
            };
            // Allocation guides partial search. It never rejects an item or caps its individual share.
            return merit(item) - 0.18 * Math.max(0, expense - target) + semantic.getOrDefault(item.product().id(), 0.0);
        });
    }

    private double score(Item item) {
        String group = item.product().category();
        var plan = prompt.hardwarePlan();
        var measurements = benchmarks.getOrDefault(item.id(), List.of());
        double benchmark = measurements.stream().mapToDouble(measurement -> measurement.normalized()
                * plan.workloads().stream().filter(workload -> workload.id().equals(measurement.sample().workload()))
                        .mapToDouble(workload -> RequirementResolver.weight(workload, group, plan.cpuRenderer()) / 5)
                        .findFirst().orElse(0)).sum();
        double sizing = switch (group) {
            case "ram" -> sizing(item, "capacity_gb", prompt.requirements().preferredRamGb(), KnowledgeRetriever.Workload::ramTarget);
            case "storage" -> sizing(item, "capacity_gb", prompt.requirements().preferredStorageGb(), KnowledgeRetriever.Workload::storageTarget);
            case "cpu" -> sizing(item, "cores", null, workload -> cpuCoreTarget(workload, plan.cpuRenderer()));
            case "vga" -> sizing(item, "vram_gb", null, workload -> vramTarget(workload, plan.cpuRenderer()));
            default -> 0;
        };
        double preferences = 0;
        if (group.equals("vga") && prompt.requirements().matchesPreferredGpu(item)) preferences += 0.15;
        if (group.equals("case") && prompt.requirements().matchesPreferredColor(item)) preferences += 0.08;
        if (group.equals("vga") && plan.preferredGpuBrand() != null && item.product().name().toLowerCase(Locale.ROOT).matches(".*\\b(rtx|gtx|geforce|nvidia)\\b.*")) preferences += 0.08;
        if (group.equals("mainboard") && plan.prioritizeUpgrades()) {
            Double slots = BuildRules.number(BuildRules.verified(item, "dimm_slots"));
            if (slots != null && slots >= 4) preferences += 0.10;
        }
        if (group.equals("cooling") && prompt.priorities().contains("low-noise")) {
            Double noise = BuildRules.number(BuildRules.verified(item, "noise_dba"));
            if (noise != null) preferences += Math.max(0, Math.min(1, (45 - noise) / 30)) * 0.10;
        }
        if (group.equals("psu") && prompt.priorities().contains("energy")) {
            String rating = Objects.toString(BuildRules.verified(item, "efficiency_rating"), "").toLowerCase(Locale.ROOT);
            if (rating.matches(".*(gold|platinum|titanium).*")) preferences += 0.05;
        }
        return 0.5 * benchmark / Math.max(1, plan.workloads().size()) + 0.10 * sizing + preferences;
    }

    private double sizing(Item item, String property, Integer userTarget,
                          java.util.function.ToIntFunction<KnowledgeRetriever.Workload> target) {
        var plan = prompt.hardwarePlan();
        String group = item.product().category();
        double totalWeight = RequirementResolver.weight(plan, group);
        if (userTarget != null) return capacity(item, property, userTarget) * Math.clamp(totalWeight, 3, 6);
        if (totalWeight == 0) return 0;
        double score = plan.workloads().stream().mapToDouble(workload ->
                capacity(item, property, target.applyAsInt(KnowledgeRetriever.byId(workload.id())))
                        * RequirementResolver.weight(workload, group, plan.cpuRenderer())).sum();
        return score * Math.min(6, totalWeight) / totalWeight;
    }

    private static double capacity(Item item, String property, int target) {
        Double value = BuildRules.number(BuildRules.verified(item, property));
        if (value == null || target == 0) return 0;
        return Math.min(1, value / target);
    }

    // These are sizing targets for specific workloads, not benchmark measurements or hard requirements.
    private static int cpuCoreTarget(KnowledgeRetriever.Workload workload, boolean cpuRenderer) {
        return switch (workload.id()) {
            case "OFFICE" -> 4;
            case "PROGRAMMING" -> 6;
            case "DOCKER", "ANDROID_STUDIO", "VIDEO_EDITING", "DATA_ANALYSIS" -> 8;
            case "BLENDER" -> cpuRenderer ? 8 : 0;
            default -> 0;
        };
    }

    private static int vramTarget(KnowledgeRetriever.Workload workload, boolean cpuRenderer) {
        return switch (workload.id()) {
            case "GAMING", "VIDEO_EDITING" -> 8;
            case "LOCAL_AI" -> 12;
            case "BLENDER" -> cpuRenderer ? 0 : 8;
            default -> 0;
        };
    }

    List<Ranked> rank(List<Option> options) {
        var ranked = options.stream().map(option -> new Ranked("", option, BuildRules.checks(option.items(), prompt.hardwarePlan()))).toList();
        var verified = Comparator.comparingLong(BuildRankingService::pendingChecks);
        var price = Comparator.comparingLong((Ranked option) -> option.option().total());
        var fit = Comparator.comparingDouble((Ranked entry) -> entry.option().merit()).reversed();
        var balancedFit = Comparator.comparingDouble((Ranked entry) -> entry.option().balanced()).reversed();
        List<Ranked> selected = new ArrayList<>();
        if (prompt.criteria().cheapest()) {
            add("economy", ranked, price.thenComparing(verified).thenComparing(fit), selected);
        } else {
            double bestFit = ranked.stream().mapToDouble(entry -> entry.option().merit()).max().orElseThrow();
            var suitable = ranked.stream().filter(entry -> entry.option().merit() >= bestFit * NEAR_BEST_FIT).toList();
            if (shouldMinimizeGpuCost()) {
                // A GPU may still be required for display output, even for CPU and RAM-focused workloads.
                long leastGpuCost = suitable.stream().mapToLong(BuildRankingService::gpuCost).min().orElseThrow();
                suitable = suitable.stream().filter(entry -> gpuCost(entry) == leastGpuCost).toList();
            }
            long closestPrice = ranked.stream().mapToLong(entry -> entry.option().total()).max().orElseThrow();
            long suitablePrice = suitable.stream().mapToLong(entry -> entry.option().total()).max().orElseThrow();
            String profile = suitablePrice == closestPrice ? "closest_budget" : "best_value";
            add(profile, suitable, price.reversed().thenComparing(verified).thenComparing(fit).thenComparing(balancedFit), selected);
        }
        long basePrice = selected.getFirst().option().total();
        add("economy", ranked.stream().filter(candidate -> candidate.option().total() < basePrice).toList(),
                price.thenComparing(verified).thenComparing(fit), selected);
        add("workload", ranked, fit.thenComparing(verified).thenComparing(price), selected);
        while (selected.size() < 3) {
            int size = selected.size();
            add("alternative", ranked, verified.thenComparing(balancedFit).thenComparing(price), selected);
            if (selected.size() == size) break;
        }
        return List.copyOf(selected);
    }

    private boolean shouldMinimizeGpuCost() {
        var plan = prompt.hardwarePlan();
        return !plan.workloads().isEmpty() && RequirementResolver.weight(plan, "vga") == 0
                && !plan.requireDedicatedGpu() && plan.preferredGpuBrand() == null
                && prompt.requirements().gpu() == null && prompt.requirements().preferredGpu() == null;
    }

    private static long gpuCost(Ranked entry) {
        Item gpu = BuildRules.part(entry.option().items(), "vga");
        return gpu == null ? 0 : gpu.product().price();
    }

    private static long pendingChecks(Ranked option) {
        return option.checks().stream().filter(check -> check.status() != BuildRules.Status.COMPATIBLE).count();
    }

    private static void add(String profile, List<Ranked> ranked, Comparator<Ranked> order, List<Ranked> selected) {
        ranked.stream().filter(candidate -> selected.stream().noneMatch(current -> similar(candidate.option(), current.option())))
                .filter(candidate -> !profile.equals("workload") || candidate.option().merit() > selected.getFirst().option().merit() + 0.001)
                .min(order).ifPresent(candidate -> selected.add(new Ranked(profile, candidate.option(), candidate.checks())));
    }

    private static boolean similar(Option left, Option right) {
        if (left.items().size() != right.items().size()) return false;
        int changed = 0;
        for (int i = 0; i < left.items().size(); i++) {
            Item before = left.items().get(i), after = right.items().get(i);
            if (before.id().equals(after.id())) continue;
            String category = before.product().category();
            if (List.of("cpu", "vga").contains(category) && !before.product().name().equalsIgnoreCase(after.product().name())) return false;
            if (List.of("ram", "storage").contains(category) && !Objects.equals(BuildRules.verified(before, "capacity_gb"),
                    BuildRules.verified(after, "capacity_gb"))) return false;
            changed++;
        }
        return changed < 2 && Math.abs(left.total() - right.total()) < 500_000;
    }

    List<BenchmarkEvaluator.Sample> evidence(Item item) {
        return benchmarks.getOrDefault(item.id(), List.of()).stream().map(BenchmarkEvaluator.Measurement::sample).toList();
    }
}
