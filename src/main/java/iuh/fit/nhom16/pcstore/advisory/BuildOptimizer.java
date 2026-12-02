package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog.Item;

import java.util.*;
import java.util.function.ToDoubleFunction;

final class BuildOptimizer {
    private static final int BEAM_WIDTH = 64;
    private static final int BUDGET_SEARCH_LIMIT = 60_000;
    record Option(List<Item> items, long total, double merit, double balanced) {}

    static List<Option> search(List<String> stages, List<Item> candidates, AdvisorPrompt prompt,
                               BuildRankingService ranking, boolean integratedGraphics) {
        List<List<Item>> groups = stages.stream().map(group -> candidates.stream()
                .filter(item -> group.equals(item.product().category())).toList()).toList();
        if (groups.stream().anyMatch(List::isEmpty)) return List.of();
        long[] minimum = new long[groups.size() + 1];
        long[] maximum = new long[groups.size() + 1];
        for (int i = groups.size() - 1; i >= 0; i--) {
            var prices = groups.get(i).stream().mapToLong(item -> item.product().price()).summaryStatistics();
            minimum[i] = minimum[i + 1] + prices.getMin();
            maximum[i] = maximum[i + 1] + prices.getMax();
        }
        long minPrice = Objects.requireNonNullElse(prompt.minPrice(), 0L);
        List<Option> beam = List.of(new Option(List.of(), 0, 0, 0));
        for (int depth = 0; depth < groups.size(); depth++) {
            List<Option> expanded = new ArrayList<>();
            for (Option partial : beam) {
                for (Item item : groups.get(depth)) {
                    long total = partial.total() + item.product().price();
                    if (total + minimum[depth + 1] > prompt.maxPrice() || total + maximum[depth + 1] < minPrice) continue;
                    List<Item> parts = new ArrayList<>(partial.items());
                    parts.add(item);
                    if (!BuildRules.valid(parts)) continue;
                    if (integratedGraphics && depth == 1 && !BuildRules.canUseIntegratedGraphics(parts, prompt.hardwarePlan())) continue;
                    expanded.add(new Option(List.copyOf(parts), total, partial.merit() + ranking.merit(item),
                            partial.balanced() + ranking.balanced(item)));
                }
            }
            if (expanded.isEmpty() || depth + 1 == groups.size()) {
                if (!prompt.criteria().cheapest()) {
                    var budgetSearch = new BudgetSearch(groups, minimum, maximum, minPrice, prompt, ranking, integratedGraphics);
                    var nearest = budgetSearch.find(expanded);
                    if (nearest != null) expanded.add(nearest);
                }
                return expanded;
            }
            beam = nextBeam(expanded);
        }
        return List.of();
    }

    private static final class BudgetSearch {
        private final List<List<Item>> groups;
        private final long[] minimum;
        private final long[] maximum;
        private final long minPrice;
        private final AdvisorPrompt prompt;
        private final BuildRankingService ranking;
        private final boolean integratedGraphics;
        private int remainingVisits = BUDGET_SEARCH_LIMIT;
        private long bestTotal;
        private List<Item> bestParts;

        private BudgetSearch(List<List<Item>> groups, long[] minimum, long[] maximum, long minPrice,
                             AdvisorPrompt prompt, BuildRankingService ranking, boolean integratedGraphics) {
            this.groups = groups.stream().map(group -> group.stream()
                    .sorted(Comparator.comparingLong((Item item) -> item.product().price()).reversed()
                            .thenComparing(Comparator.comparingDouble(ranking::merit).reversed())).toList()).toList();
            this.minimum = minimum;
            this.maximum = maximum;
            this.minPrice = minPrice;
            this.prompt = prompt;
            this.ranking = ranking;
            this.integratedGraphics = integratedGraphics;
        }

        private Option find(List<Option> seed) {
            bestTotal = seed.stream().mapToLong(Option::total).max().orElse(-1);
            search(new ArrayList<>(), 0);
            if (bestParts == null) return null;
            return new Option(bestParts, bestTotal, bestParts.stream().mapToDouble(ranking::merit).sum(),
                    bestParts.stream().mapToDouble(ranking::balanced).sum());
        }

        private void search(List<Item> parts, long total) {
            if (bestTotal == prompt.maxPrice()) return;
            int depth = parts.size();
            if (total + maximum[depth] <= bestTotal) return;
            if (depth == groups.size()) {
                bestTotal = total;
                bestParts = List.copyOf(parts);
                return;
            }
            for (Item item : groups.get(depth)) {
                if (remainingVisits-- <= 0) return;
                long next = total + item.product().price();
                long reachable = next + maximum[depth + 1];
                // All following products in this group are cheaper.
                if (reachable <= bestTotal || reachable < minPrice) break;
                if (next + minimum[depth + 1] > prompt.maxPrice()) continue;
                parts.add(item);
                if (BuildRules.valid(parts)
                        && (!integratedGraphics || depth != 1 || BuildRules.canUseIntegratedGraphics(parts, prompt.hardwarePlan()))) {
                    search(parts, next);
                }
                parts.removeLast();
                if (bestTotal == prompt.maxPrice()) return;
            }
        }
    }

    private static List<Option> nextBeam(List<Option> expanded) {
        Set<Option> selected = new LinkedHashSet<>();
        var cheapest = Comparator.comparingLong(Option::total);
        retain(expanded, cheapest.thenComparing(Comparator.comparingDouble(Option::balanced).reversed()), selected);
        retain(expanded, best(Option::balanced).thenComparing(cheapest), selected);
        retain(expanded, best(Option::merit).thenComparing(cheapest), selected);
        return List.copyOf(selected);
    }

    private static Comparator<Option> best(ToDoubleFunction<Option> criterion) {
        return Comparator.comparingDouble(criterion).reversed();
    }

    private static void retain(List<Option> options, Comparator<Option> order, Set<Option> selected) {
        var sorted = options.stream().sorted(order).toList();
        // Reserve space for different CPU/GPU pairs before filling a lane with similar builds.
        Set<List<UUID>> cores = new HashSet<>();
        sorted.stream().filter(option -> cores.add(option.items().stream()
                .filter(item -> List.of("cpu", "vga").contains(item.product().category()))
                .map(Item::id).toList())).limit(BEAM_WIDTH / 2).forEach(selected::add);
        sorted.stream().limit(BEAM_WIDTH / 2).forEach(selected::add);
    }

    private BuildOptimizer() {}
}
