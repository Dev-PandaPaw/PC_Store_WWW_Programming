package iuh.fit.nhom16.pcstore.catalog.web;

import iuh.fit.nhom16.pcstore.advisory.domain.BuildCompatibility;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog.Item;
import iuh.fit.nhom16.pcstore.catalog.api.dto.StoreProduct;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;

/** Public, read-only catalog and compatibility checks for one showroom configuration. */
@RestController
@RequestMapping("/api/catalog/showroom")
public class BuildShowroomController {
    private static final Set<String> SLOTS = Set.of("case", "mainboard", "cpu", "ram", "storage", "vga", "psu", "cooling");
    private static final Set<String> MODEL_FIELDS = Set.of("length_mm", "width_mm", "height_mm", "thickness_mm", "socket",
            "color", "form_factor", "m2_form_factor", "module_count", "dimm_slots", "cooler_type",
            "radiator_size_mm", "fan_size_mm", "fan_count", "interface", "max_gpu_length_mm",
            "max_cooler_height_mm", "max_psu_length_mm");
    private final RecommendationCatalog catalog;
    private final Map<UUID, ReferencePart> referenceParts;

    public BuildShowroomController(RecommendationCatalog catalog, JsonMapper json) throws IOException {
        this.catalog = catalog;
        try (var stream = new ClassPathResource("catalog/showroom-parts.json").getInputStream()) {
            referenceParts = List.of(json.readValue(stream, ReferencePart[].class)).stream()
                    .collect(Collectors.toUnmodifiableMap(ReferencePart::id, part -> part));
        }
    }

    private record ReferencePart(String slug, String category, String brand, String name, String source,
                                 String image, String imageSource,
                                 Map<String, Object> facts) {
        UUID id() {
            return UUID.nameUUIDFromBytes(("pixelcore:showroom:" + slug).getBytes(StandardCharsets.UTF_8));
        }

        Item item() {
            var product = new StoreProduct(id().toString(), "showroom-" + slug, slug, name, category, brand,
                    "", 0, 0, List.of(), 0, image);
            var verified = new java.util.LinkedHashMap<>(facts);
            verified.put("verified_fields", List.copyOf(facts.keySet()));
            return new Item(id(), product, "PREVIEW", 0, 0, (String) facts.get("socket"), verified, "verified");
        }
    }

    public record Part(StoreProduct product, Map<String, Object> dimensions, String manufacturerSource) {}
    public record Compatibility(String status, List<String> missingSlots,
                                List<BuildCompatibility.Result> checks, String conflict) {}

    @GetMapping("/parts")
    public List<Part> parts() {
        var stocked = catalog.indexableProducts().stream()
                .filter(item -> SLOTS.contains(item.product().category()))
                .filter(item -> item.product().price() > 0)
                .toList();
        var slugs = stocked.stream().map(item -> item.product().slug()).collect(Collectors.toSet());
        var parts = new java.util.ArrayList<Part>();
        stocked.forEach(item -> parts.add(toPart(item, null)));
        referenceParts.values().stream().filter(part -> !slugs.contains(part.slug()))
                .sorted(java.util.Comparator.comparing(ReferencePart::slug))
                .forEach(part -> parts.add(toPart(part.item(), part.source())));
        return List.copyOf(parts);
    }

    private static Part toPart(Item item, String manufacturerSource) {
        var dimensions = item.componentSpecs().entrySet().stream()
                .filter(entry -> MODEL_FIELDS.contains(entry.getKey()) && entry.getValue() != null)
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, Map.Entry::getValue));
        return new Part(item.product(), dimensions, manufacturerSource);
    }

    @GetMapping("/compatibility")
    public ResponseEntity<Compatibility> compatibility(@RequestParam(name = "id") List<UUID> ids) {
        var uniqueIds = new HashSet<>(ids);
        if (ids.isEmpty() || ids.size() > SLOTS.size() || uniqueIds.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chọn tối đa một sản phẩm cho mỗi nhóm linh kiện.");
        }
        var productIds = uniqueIds.stream().filter(id -> !referenceParts.containsKey(id)).collect(Collectors.toSet());
        var found = catalog.findAll(productIds);
        var items = ids.stream().map(id -> {
            var reference = referenceParts.get(id);
            return reference == null ? found.get(id) : reference.item();
        }).filter(Objects::nonNull).toList();
        if (items.size() != ids.size()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Có linh kiện không còn trong danh mục.");
        }
        var categories = new HashSet<String>();
        for (Item item : items) {
            String category = item.product().category();
            if (!SLOTS.contains(category) || !categories.add(category)) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chọn tối đa một sản phẩm cho mỗi nhóm linh kiện.");
            }
        }
        var missing = SLOTS.stream().filter(slot -> !categories.contains(slot)).sorted().toList();
        String conflict = BuildCompatibility.firstConflict(items);
        var checks = conflict == null && missing.isEmpty() ? BuildCompatibility.checks(items) : List.<BuildCompatibility.Result>of();
        String status = "compatible";
        if (conflict != null) status = "incompatible";
        else if (!missing.isEmpty()) status = "incomplete";
        else if (checks.stream().anyMatch(check -> !check.status().equals("passed"))) status = "unknown";
        else if (items.stream().anyMatch(item -> !referenceParts.containsKey(item.id()) && !item.purchasable())) status = "warning";
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(new Compatibility(status, missing, checks, conflict));
    }
}
