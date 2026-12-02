package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.ai.CriteriaParser;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** Curated workload knowledge. Product descriptions and measured performance are separate sources. */
@Component
public final class KnowledgeRetriever {
    private static final String KNOWLEDGE_ROOT = "advisory/knowledge/";
    public record Evidence(String id, String title, String sourceUrl, String note) {}

    record Workload(String id, String title, String aliases, int ramMinimum, int coresMinimum, int vramMinimum,
                    int ramTarget, int storageTarget, int cpuWeight, int gpuWeight, int ramWeight, int storageWeight,
                    Evidence evidence) {}

    private record Priority(String id, List<String> priorityOrder) {}
    private record Rule(String id, String description) {}
    private static final Map<String, List<String>> PRIORITIES = readPriorities();
    private static final List<Evidence> POLICY = readPolicy();
    private static final Map<String, Evidence> RULES = readRules();
    private final EmbeddingModel embeddings;
    private volatile List<float[]> vectors;
    private long retryAfter;

    public KnowledgeRetriever(@Qualifier("productEmbeddingModel") EmbeddingModel embeddings) {
        this.embeddings = embeddings;
    }

    private static final List<Workload> ENTRIES = List.of(
            new Workload("PROGRAMMING", "Lập trình", "lap trinh|coding|web dev|visual studio code|\\bvscode\\b", 0, 0, 0,
                    16, 500, 4, 0, 4, 2, new Evidence("KB-VSCODE", "Visual Studio Code", "https://code.visualstudio.com/docs/supporting/requirements",
                    "Yêu cầu của trình soạn thảo chỉ là một phần. Quy mô dự án và công cụ chạy kèm quyết định mức RAM và SSD nên chọn.")),
            new Workload("DOCKER", "Docker", "\\bdocker\\b|container", 8, 0, 0, 32, 1000, 4, 0, 5, 2,
                    new Evidence("KB-DOCKER", "Docker Desktop trên Windows", "https://docs.docker.com/desktop/setup/install/windows-install/",
                            "Docker Desktop trên Windows yêu cầu 8 GB RAM. Nhiều container chạy song song cần tính thêm bộ nhớ và xác minh ảo hóa.")),
            new Workload("ANDROID_STUDIO", "Android Studio", "android studio|android emulator|\\bavd\\b", 8, 0, 0,
                    32, 1000, 4, 1, 5, 3, new Evidence("KB-ANDROID", "Android Studio", "https://developer.android.com/studio/install",
                    "Mức RAM phụ thuộc việc chạy Emulator. Google đề xuất 32 GB cho Studio cùng Emulator và yêu cầu hỗ trợ ảo hóa trên Windows.")),
            new Workload("VALORANT", "Valorant", "valorant", 4, 0, 0, 16, 0, 4, 4, 1, 0,
                    new Evidence("KB-VALORANT", "Yêu cầu Valorant", "https://support.riotgames.com/en-us/valorant/support-tools/minimum-recommended-pc-specs",
                            "Riot công bố các mức phần cứng khác nhau. Cần đối chiếu cả CPU, GPU, Windows và driver trước khi kết luận.")),
            new Workload("BLENDER", "Blender", "\\bblender\\b|cycles render", 8, 4, 2, 32, 1000, 3, 5, 3, 2,
                    new Evidence("KB-BLENDER", "Yêu cầu Blender", "https://www.blender.org/download/requirements/",
                            "Yêu cầu Windows/Linux gồm RAM, số nhân, tập lệnh, VRAM và API đồ họa. Hiệu năng render phụ thuộc thiết bị và renderer.")),
            new Workload("PHOTOSHOP", "Photoshop", "photoshop|\\bpts\\b", 8, 0, 0, 16, 500, 4, 2, 4, 3,
                    new Evidence("KB-PHOTOSHOP", "Yêu cầu Photoshop", "https://helpx.adobe.com/photoshop/desktop/get-started/technical-requirements-installation/adobe-photoshop-on-desktop-technical-requirements.html",
                            "Tài liệu Adobe phân biệt RAM, dung lượng trống và điều kiện tăng tốc đồ họa. Dung lượng dự án quyết định mức RAM phù hợp.")),
            new Workload("LOCAL_AI", "AI cục bộ", "ai local|local ai|ai cuc bo|ollama|llm local|chay llm", 0, 0, 0,
                    32, 1000, 2, 5, 4, 2, new Evidence("KB-OLLAMA", "Bộ nhớ khi chạy mô hình Ollama", "https://ollama.com/blog/new-model-scheduling",
                    "VRAM cần thiết phụ thuộc mô hình, lượng tử hóa và độ dài ngữ cảnh. Cần biết các thông tin này để xác định mức tối thiểu.")),
            new Workload("OFFICE", "Văn phòng", "van phong|excel|word|ke toan|hoc tap", 0, 0, 0, 16, 500, 2, 0, 4, 3, null),
            new Workload("GAMING", "Chơi game", "gaming|choi game|game aaa|\\bcs2\\b|pubg|wukong|lien minh", 0, 0, 0,
                    16, 1000, 3, 5, 2, 2, null),
            new Workload("GRAPHICS", "Đồ họa", "do hoa|render|thiet ke", 0, 0, 0,
                    32, 1000, 3, 4, 4, 2, null),
            new Workload("VIDEO_EDITING", "Dựng video", CriteriaParser.VIDEO_EDITING_ALIASES,
                    0, 0, 0, 32, 1000, 4, 3, 4, 4, null),
            new Workload("CAD", "CAD", "\\bcad\\b|autocad|solidworks|revit", 0, 0, 0, 16, 1000, 5, 2, 3, 2, null),
            new Workload("STREAMING", "Livestream", "live stream|livestream|streaming|\\bobs\\b", 0, 0, 0, 32, 1000, 4, 4, 4, 3, null),
            new Workload("DATA_ANALYSIS", "Phân tích dữ liệu", "phan tich du lieu|jupyter|data analysis", 0, 0, 0, 32, 1000, 4, 1, 5, 3, null),
            new Workload("MULTITASKING", "Đa nhiệm", "da nhiem|tac vu nang", 0, 0, 0, 16, 500, 4, 2, 4, 3, null));

    static List<Workload> retrieve(String text) {
        var matches = ENTRIES.stream().filter(entry -> Pattern.compile(entry.aliases()).matcher(text).find()).toList();
        boolean specificGraphics = matches.stream().anyMatch(entry -> switch (entry.id()) {
            case "BLENDER", "PHOTOSHOP" -> true;
            case "VIDEO_EDITING" -> !isSecondary(text, entry);
            default -> false;
        });
        boolean specificGame = matches.stream().anyMatch(entry -> entry.id().equals("VALORANT"));
        return matches.stream()
                .filter(entry -> !(specificGraphics && entry.id().equals("GRAPHICS")))
                .filter(entry -> !(specificGame && entry.id().equals("GAMING")))
                .toList();
    }

    static boolean isSecondary(String text, Workload entry) {
        return Pattern.compile("(?:thinh thoang|doi luc|thi thoang)[^,.\\n]{0,60}(?:" + entry.aliases() + ")")
                .matcher(text).find();
    }

    static Workload byId(String id) {
        return ENTRIES.stream().filter(entry -> entry.id().equals(id)).findFirst().orElseThrow();
    }

    static int priority(Workload workload, String category, boolean cpuRenderer) {
        String key = switch (workload.id()) {
            case "PROGRAMMING" -> "web_development";
            case "DOCKER" -> "docker_vm";
            case "VALORANT" -> "esports";
            case "GAMING" -> "aaa_gaming";
            case "BLENDER" -> cpuRenderer ? "blender_cpu" : "blender_gpu";
            case "MULTITASKING" -> "general_multitasking";
            default -> workload.id().toLowerCase(Locale.ROOT);
        };
        List<String> order = PRIORITIES.get(key);
        if (order == null || order.isEmpty()) return switch (category) {
            case "cpu" -> workload.cpuWeight();
            case "vga" -> workload.gpuWeight();
            case "ram" -> workload.ramWeight();
            case "storage" -> workload.storageWeight();
            default -> 0;
        };
        for (int i = 0; i < order.size(); i++) {
            if (componentGroup(order.get(i)).equals(category)) return Math.max(1, 5 - i);
        }
        return 0;
    }

    private static String componentGroup(String priority) {
        if (priority.startsWith("cpu")) return "cpu";
        if (priority.startsWith("gpu")) return "vga";
        return switch (priority) {
            case "vram", "framework_support" -> "vga";
            case "ssd" -> "storage";
            default -> priority;
        };
    }

    List<Evidence> guidance(String query, boolean useVectors) {
        Set<String> terms = tokens(query);
        Map<String, Double> score = new HashMap<>();
        POLICY.forEach(doc -> {
            long hits = tokens(doc.title() + " " + doc.note()).stream().filter(terms::contains).count();
            if (hits > 0) score.put(doc.id(), (double) hits);
        });
        if (useVectors && embeddings != null) addSemanticMatches(query, score);
        return POLICY.stream().filter(doc -> score.containsKey(doc.id()))
                .sorted(Comparator.comparingDouble((Evidence doc) -> score.get(doc.id())).reversed())
                .limit(4).toList();
    }

    static List<Evidence> ruleEvidence(Collection<String> ids) {
        return ids.stream().distinct().map(RULES::get).filter(Objects::nonNull).toList();
    }

    private void addSemanticMatches(String query, Map<String, Double> score) {
        try {
            var index = index();
            if (index.isEmpty()) return;
            float[] question = embeddings.embed(query);
            var hits = java.util.stream.IntStream.range(0, index.size()).boxed()
                    .map(i -> Map.entry(POLICY.get(i).id(), cosine(question, index.get(i))))
                    .filter(hit -> hit.getValue() >= 0.45).sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                    .limit(4).toList();
            for (int i = 0; i < hits.size(); i++) score.merge(hits.get(i).getKey(), 2.0 / (1 + i), Double::sum);
        } catch (RuntimeException unavailable) {
            // The reviewed lexical guidance remains available when the embedding provider fails.
        }
    }

    private synchronized List<float[]> index() {
        if (vectors != null) return vectors;
        if (System.currentTimeMillis() < retryAfter) return List.of();
        try {
            vectors = List.copyOf(embeddings.embed(POLICY.stream().map(doc -> doc.title() + "\n" + doc.note()).toList()));
            return vectors;
        } catch (RuntimeException unavailable) {
            retryAfter = System.currentTimeMillis() + 300_000;
            return List.of();
        }
    }

    private static double cosine(float[] left, float[] right) {
        if (left.length != right.length) return 0;
        double dot = 0, a = 0, b = 0;
        for (int i = 0; i < left.length; i++) {
            dot += (double) left[i] * right[i];
            a += (double) left[i] * left[i];
            b += (double) right[i] * right[i];
        }
        return a > 0 && b > 0 ? dot / Math.sqrt(a * b) : 0;
    }

    private static Set<String> tokens(String value) {
        return Arrays.stream(CriteriaParser.normalize(value).split("[^a-z0-9]+"))
                .filter(word -> word.length() > 2 && !Set.of("the", "khi", "nang", "theo", "trong", "khong", "cho").contains(word))
                .collect(Collectors.toSet());
    }

    private static Map<String, List<String>> readPriorities() {
        try (var input = new ClassPathResource(KNOWLEDGE_ROOT + "workloads.json").getInputStream()) {
            var mapper = JsonMapper.builder().disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
            List<Priority> entries = mapper.readValue(input, new TypeReference<List<Priority>>() {});
            return entries.stream().collect(Collectors.toUnmodifiableMap(Priority::id, Priority::priorityOrder));
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }

    private static Map<String, Evidence> readRules() {
        try (var input = new ClassPathResource(KNOWLEDGE_ROOT + "compatibility_rules.json").getInputStream()) {
            var mapper = JsonMapper.builder().disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();
            List<Rule> entries = mapper.readValue(input, new TypeReference<List<Rule>>() {});
            return entries.stream().collect(Collectors.toUnmodifiableMap(Rule::id,
                    entry -> new Evidence(entry.id(), entry.description(), null, "Quy tắc đối chiếu của PixelCore.")));
        } catch (IOException error) { throw new UncheckedIOException(error); }
    }

    private static List<Evidence> readPolicy() {
        List<Evidence> docs = new ArrayList<>();
        for (String name : List.of("hardware.md", "build_guidelines.md")) {
            try {
                String contents = new ClassPathResource(KNOWLEDGE_ROOT + name).getContentAsString(StandardCharsets.UTF_8);
                int part = 0;
                for (String section : contents.split("(?m)^# ")) {
                    if (section.isBlank()) continue;
                    String[] lines = section.strip().split("\\R", 2);
                    if (lines.length == 2) docs.add(new Evidence("KB-" + name.substring(0, name.length() - 3) + "-" + (++part),
                            lines[0], null, lines[1]));
                }
            } catch (IOException error) { throw new UncheckedIOException(error); }
        }
        return List.copyOf(docs);
    }
}
