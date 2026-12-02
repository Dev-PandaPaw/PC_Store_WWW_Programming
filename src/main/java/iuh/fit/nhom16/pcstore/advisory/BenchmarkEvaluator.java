package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.ai.CriteriaParser;
import iuh.fit.nhom16.pcstore.catalog.api.RecommendationCatalog.Item;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Component
public class BenchmarkEvaluator {
    public record Sample(String evidenceId, String hardwareModel, String componentType, String workload,
                         String testName, String softwareVersion, String unit, Double score,
                         boolean higherIsBetter, String sourceUrl, String verifiedAt) {
        boolean usable() {
            if (score == null || !Double.isFinite(score) || score <= 0
                    || !List.of("cpu", "vga").contains(Objects.toString(componentType, ""))
                    || java.util.stream.Stream.of(evidenceId, hardwareModel, workload, testName, softwareVersion,
                            unit, sourceUrl, verifiedAt).anyMatch(value -> value == null || value.isBlank())) return false;
            try {
                URI source = URI.create(sourceUrl);
                return "https".equals(source.getScheme()) && source.getHost() != null && source.getUserInfo() == null
                        && !LocalDate.parse(verifiedAt).isAfter(LocalDate.now());
            } catch (IllegalArgumentException | java.time.format.DateTimeParseException error) {
                return false;
            }
        }
    }

    record Measurement(Sample sample, double normalized) {}
    private record Cohort(String group, String workload, String test, String version, String unit, boolean higher) {}
    private final List<Sample> samples;

    @org.springframework.beans.factory.annotation.Autowired
    public BenchmarkEvaluator(JsonMapper json, @Value("${app.advisor.benchmarks:classpath:/advisory/benchmarks.json}") Resource source) throws IOException {
        try (var input = source.getInputStream()) {
            this.samples = json.readValue(input, new TypeReference<List<Sample>>() {}).stream().filter(Sample::usable).toList();
        }
    }

    BenchmarkEvaluator(List<Sample> samples) {
        this.samples = samples.stream().filter(Sample::usable).toList();
    }

    Map<UUID, List<Measurement>> evaluate(List<Item> candidates, RequirementResolver.HardwarePlan plan) {
        var cohorts = samples.stream().filter(sample -> plan.workloads().stream().anyMatch(workload ->
                workload.id().equals(sample.workload())
                        && RequirementResolver.weight(workload, sample.componentType(), plan.cpuRenderer()) > 0))
                .collect(Collectors.groupingBy(sample -> new Cohort(sample.componentType(), sample.workload(),
                        sample.testName(), sample.softwareVersion(), sample.unit(), sample.higherIsBetter())));
        Map<UUID, List<Measurement>> result = new HashMap<>();
        // Build comparable cohorts first. A single or differently versioned measurement is not a ranking input.
        var eligible = cohorts.entrySet().stream().sorted(Comparator.comparing(entry -> entry.getKey().toString())).toList();
        Set<String> compared = new HashSet<>();
        for (var entry : eligible) {
            Cohort cohort = entry.getKey();
            String key = cohort.group() + ":" + cohort.workload();
            if (compared.contains(key)) continue;
            Map<UUID, Sample> matched = new HashMap<>();
            for (Item item : candidates) {
                if (!cohort.group().equals(item.product().category())) continue;
                String model = model(Objects.toString(item.componentSpecs().get("benchmark_model"), item.product().name()), cohort.group());
                entry.getValue().stream().filter(sample -> model(sample.hardwareModel(), cohort.group()).equals(model))
                        .max(Comparator.comparing(Sample::verifiedAt)).ifPresent(sample -> matched.put(item.id(), sample));
            }
            if (matched.values().stream().map(sample -> model(sample.hardwareModel(), cohort.group())).distinct().count() < 2) continue;
            double best = cohort.higher() ? matched.values().stream().mapToDouble(Sample::score).max().orElseThrow()
                    : matched.values().stream().mapToDouble(Sample::score).min().orElseThrow();
            matched.forEach((id, sample) -> result.computeIfAbsent(id, ignored -> new ArrayList<>())
                    .add(new Measurement(sample, cohort.higher() ? sample.score() / best : best / sample.score())));
            compared.add(key);
        }
        return result;
    }

    private static String model(String value, String group) {
        String text = CriteriaParser.normalize(value);
        if (group.equals("vga") && !text.matches(".*\\b(laptop|mobile)\\b.*")) {
            var match = java.util.regex.Pattern.compile("\\b(rtx\\s*\\d{4}(?:\\s+ti)?(?:\\s+super)?)\\b").matcher(text);
            if (match.find()) text = match.group(1);
        }
        return text.replaceAll("[^a-z0-9]", "");
    }
}
