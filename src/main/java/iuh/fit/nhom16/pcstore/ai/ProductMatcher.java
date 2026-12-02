package iuh.fit.nhom16.pcstore.ai;

import iuh.fit.nhom16.pcstore.catalog.api.dto.StoreProduct;
import java.util.*;
import java.util.stream.Stream;

public final class ProductMatcher {
    private ProductMatcher() {}
    public static boolean category(StoreProduct product, String category) {
        if (category == null || category.isBlank() || category.equals("ALL")) return true;
        if (product.category().equals(category)) return true;
        List<String> categories = switch (category) {
            case "components" -> List.of("cpu","vga","mainboard","ram","storage","cooling","case","psu");
            case "memory" -> List.of("ram","storage"); case "build" -> List.of("cooling","case","psu");
            case "gear" -> List.of("mouse","keyboard");
            default -> ProductCriteria.GROUPS.getOrDefault(category,List.of());
        };
        return categories.contains(product.category());
    }
    public static boolean matches(StoreProduct product, ProductCriteria criteria) {
        if (!criteria.groups().isEmpty() && criteria.groups().stream().noneMatch(group -> category(product,group))) return false;
        if (criteria.groups().contains("pc") && criteria.purpose() != null && product.category().startsWith("pc-")) {
            String expected = switch (criteria.purpose()) { case "gaming" -> "pc-gaming"; case "office" -> "pc-office"; default -> "pc-workstation"; };
            if (!product.category().equals(expected)) return false;
        }
        if (criteria.inStockOnly() && product.stockOnHand() <= 0) return false;
        if (criteria.maxBudget() != null && product.price() > criteria.maxBudget()) return false;
        if (criteria.minBudget() != null && product.price() < criteria.minBudget()) return false;
        String text = CriteriaParser.normalize(product.searchable()).replaceAll("[\\s-]+", "");
        return criteria.keywords().stream().allMatch(word -> {
            String keyword = CriteriaParser.normalize(word).replaceAll("[\\s-]+", "");
            return switch (keyword) {
                case "wireless" -> text.matches(".*(wireless|khongday|bluetooth).*");
                case "white" -> text.contains("white") || text.contains("trang");
                case "curved" -> curvedMonitor(product);
                case "ultrawide" -> product.category().equals("monitor")
                        && (text.contains("ultrawide") || text.contains("21:9") || text.contains("32:9"));
                default -> text.contains(keyword);
            };
        });
    }
    private static boolean curvedMonitor(StoreProduct product) {
        if (!product.category().equals("monitor")) return false;
        // "Cổng hình ảnh" also normalizes to "cong"; use the model name or curvature facts.
        if (CriteriaParser.normalize(product.name()).matches(".*\\b(cong|curved)\\b.*")) return true;
        return product.technicalSpecs().stream().anyMatch(spec ->
                CriteriaParser.normalize(spec.label()).matches(".*(ban kinh cong|do cong|curvature).*")
                && spec.value().matches(".*[1-9][0-9]{2,3}.*"));
    }
    public static List<StoreProduct> candidates(List<StoreProduct> products, ProductCriteria criteria) {
        return candidates(products, criteria, false);
    }

    public static List<StoreProduct> rankedCandidates(List<StoreProduct> rankedProducts, ProductCriteria criteria) {
        return candidates(rankedProducts, criteria, true);
    }

    private static List<StoreProduct> candidates(List<StoreProduct> products, ProductCriteria criteria, boolean ranked) {
        List<StoreProduct> pool = products.stream().filter(p -> matches(p,criteria)).toList();
        pool = cheapest(pool, criteria);
        Map<String, StoreProduct> cheapest = new HashMap<>();
        Comparator<StoreProduct> ascendingPrice = Comparator.comparingLong(StoreProduct::price);
        for (String group : criteria.groups()) {
            StoreProduct lowest = pool.stream().filter(p -> category(p, group)).min(ascendingPrice).orElse(null);
            if (lowest == null) return List.of();
            cheapest.put(group, lowest);
        }
        int groups = criteria.groups().size();
        boolean sharedBudget = groups > 1 && criteria.maxBudget() != null;
        long minimum = cheapest.values().stream().mapToLong(StoreProduct::price).sum();
        if (sharedBudget && minimum > criteria.maxBudget()) return List.of();
        int limit = Math.max(2, 8 / Math.max(1, groups));
        List<StoreProduct> selected = new ArrayList<>();
        for (String group : criteria.groups().stream().limit(4).toList()) {
            StoreProduct lowest = cheapest.get(group);
            long reserve = minimum - lowest.price();
            Stream<StoreProduct> offers = pool.stream().filter(p -> category(p, group))
                    .filter(p -> !sharedBudget || p.price() <= criteria.maxBudget() - reserve);
            if (criteria.cheaper()) {
                offers = offers.sorted(ascendingPrice);
            } else if (!ranked) {
                offers = offers.sorted(criteria.maxBudget() == null ? ascendingPrice : ascendingPrice.reversed());
            }
            List<StoreProduct> shortlist = new ArrayList<>(offers.limit(limit).toList());
            // Keep a feasible combination available even if the top matches are expensive.
            if (sharedBudget && shortlist.stream().noneMatch(p -> p.price() == lowest.price())) {
                shortlist.set(shortlist.size() - 1, lowest);
            }
            selected.addAll(shortlist);
        }
        return selected.stream().distinct().limit(8).toList();
    }
    /** Apply only after suitability, user filters and stock checks. Keep all exact-price ties. */
    public static List<StoreProduct> cheapest(List<StoreProduct> products, ProductCriteria criteria) {
        if (!criteria.cheapest() || products.isEmpty()) return products;
        Map<String,Long> prices = new HashMap<>();
        for (StoreProduct product : products) {
            String group = criteria.groups().stream().filter(g -> category(product,g)).findFirst().orElse("all");
            prices.merge(group,product.price(),Math::min);
        }
        return products.stream().filter(product -> {
            String group = criteria.groups().stream().filter(g -> category(product,g)).findFirst().orElse("all");
            return product.price() == prices.get(group);
        }).toList();
    }
}
