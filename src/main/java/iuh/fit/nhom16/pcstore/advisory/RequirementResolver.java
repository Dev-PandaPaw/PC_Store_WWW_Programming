package iuh.fit.nhom16.pcstore.advisory;

import iuh.fit.nhom16.pcstore.ai.CriteriaParser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class RequirementResolver {
    private static final Pattern WORKLOAD_SWITCH = Pattern.compile("\\b(?:chuyen sang|doi sang|chi dung|chi su dung|"
            + "build\\s+(?:mot\\s+)?pc|tu lap\\s+(?:bo\\s+)?pc)\\b");
    private static final Pattern PRIMARY_WORKLOAD = Pattern.compile(
            "^(?:(?:bay gio|gio|minh|toi|em|muon|can|de|cho)\\s+)*"
            + "(?:hoc|tap|lam quen|chu yeu|uu tien|nhu cau|(?:tu van\\s+)?pc)\\b"
            + "(?!\\s+(?:them|kem|cung|van)\\b)");
    public record Workload(String id, String label, boolean secondary, String evidenceId) {}
    public record HardwarePlan(List<Workload> workloads, int minimumRamGb, int minimumCpuCores, int minimumVramGb,
                               int preferredRamGb, int preferredSsdGb, boolean requireDedicatedGpu,
                               String requiredGpuBrand, String preferredGpuBrand, boolean prioritizeUpgrades, boolean cpuRenderer,
                               List<KnowledgeRetriever.Evidence> evidence) {
        @com.fasterxml.jackson.annotation.JsonProperty
        public Map<String, Double> priorityWeights() {
            Map<String, Double> weights = new LinkedHashMap<>();
            for (String type : List.of("cpu", "vga", "ram", "storage")) weights.put(type, weight(this, type));
            double total = weights.values().stream().mapToDouble(Double::doubleValue).sum();
            if (total > 0) weights.replaceAll((type, value) -> value / total);
            return weights;
        }
    }

    static List<String> workloadScope(List<String> messages) {
        int start = 0;
        var active = new LinkedHashSet<KnowledgeRetriever.Workload>();
        for (int index = 0; index < messages.size(); index++) {
            String message = CriteriaParser.normalize(messages.get(index)).strip();
            var mentioned = KnowledgeRetriever.retrieve(message);
            if (mentioned.isEmpty()) continue;
            boolean newPrimary = !active.isEmpty() && !active.containsAll(mentioned)
                    && (PRIMARY_WORKLOAD.matcher(message).find()
                            || mentioned.stream().anyMatch(workload -> message.matches(workload.aliases())));
            if (index > 0 && (WORKLOAD_SWITCH.matcher(message).find() || newPrimary)) {
                start = index;
                active.clear();
            }
            active.addAll(mentioned);
        }
        return messages.subList(start, messages.size());
    }

    static HardwarePlan resolve(List<String> workloadScope) {
        var scope = workloadScope.stream().map(CriteriaParser::normalize).toList();
        String text = String.join("\n", scope);
        var retrieved = KnowledgeRetriever.retrieve(text);
        List<Workload> workloads = new ArrayList<>();
        int minRam = 0, minCores = 0, minVram = 0, targetRam = 0, targetStorage = 0;
        boolean emulator = text.matches("(?s).*(android emulator|gia lap android|\\bavd\\b).*");
        boolean gpuRendering = text.matches("(?s).*(render bang gpu|render gpu|gpu rendering|optix|cuda).*");
        for (var entry : retrieved) {
            boolean secondary = KnowledgeRetriever.isSecondary(text, entry);
            workloads.add(new Workload(entry.id(), entry.title(), secondary, entry.evidence() == null ? null : entry.evidence().id()));
            minRam = Math.max(minRam, entry.id().equals("ANDROID_STUDIO") && emulator ? 16 : entry.ramMinimum());
            minCores = Math.max(minCores, entry.coresMinimum());
            minVram = Math.max(minVram, entry.id().equals("ANDROID_STUDIO") && emulator ? 4 : entry.vramMinimum());
            targetRam = Math.max(targetRam, entry.ramTarget());
            targetStorage = Math.max(targetStorage, entry.storageTarget());
        }
        minCores = Math.max(minCores, requestedMinimum(scope, "(?:nhan|cores?)"));
        minVram = Math.max(minVram, requestedMinimum(scope, "gb\\s*vram"));
        String requiredBrand = null, preferredBrand = null;
        for (String message : scope) {
            if (message.matches("(?s).*(?:khong can|khong bat buoc|bo yeu cau)[^.,\\n]*\\bnvidia\\b.*")) {
                requiredBrand = null;
                preferredBrand = null;
            } else if (message.matches("(?s).*(?:uu tien|thich)[^.,\\n]{0,24}\\bnvidia\\b.*")) {
                requiredBrand = null;
                preferredBrand = "nvidia";
            } else if (message.matches("(?s).*\\bnvidia\\b.*")) {
                requiredBrand = "nvidia";
                preferredBrand = null;
            }
        }
        boolean dedicated = requiredBrand != null || gpuRendering || emulator
                || text.matches("(?s).*(?:bat buoc|can)\\s+(?:gpu|card (?:do hoa|man hinh)) roi.*");
        return new HardwarePlan(List.copyOf(workloads), minRam, minCores, minVram, targetRam, targetStorage, dedicated,
                requiredBrand, preferredBrand,
                text.matches("(?s).*(nang cap|mo rong).*"), text.matches("(?s).*(render bang cpu|render cpu|cpu rendering).*"),
                retrieved.stream().map(KnowledgeRetriever.Workload::evidence).filter(java.util.Objects::nonNull).toList());
    }

    private static int requestedMinimum(List<String> messages, String unit) {
        var pattern = Pattern.compile("\\b(?:toi thieu|it nhat|bat buoc|tu)\\s*(\\d{1,3})\\s*" + unit + "\\b");
        int minimum = 0;
        for (String message : messages) {
            var match = pattern.matcher(message);
            if (match.find()) minimum = Integer.parseInt(match.group(1));
        }
        return minimum;
    }

    static double weight(HardwarePlan plan, String category) {
        return plan.workloads().stream().mapToDouble(workload -> weight(workload, category, plan.cpuRenderer())).sum();
    }

    static double weight(Workload workload, String category, boolean cpuRenderer) {
        var entry = KnowledgeRetriever.byId(workload.id());
        int priority = KnowledgeRetriever.priority(entry, category, cpuRenderer);
        return (workload.secondary() ? 0.35 : 1.0) * priority;
    }

    private RequirementResolver() {}
}
