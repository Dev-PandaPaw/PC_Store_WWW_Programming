package iuh.fit.nhom16.pcstore.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.ConstructorBinding;
import org.springframework.boot.context.properties.bind.DefaultValue;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@ConfigurationProperties("app.ai")
public record AiSettings(
        @DefaultValue("") String apiKey,
        @DefaultValue("gemini-3.5-flash-lite") String model,
        @DefaultValue("https://generativelanguage.googleapis.com") String baseUrl,
        @DefaultValue("20000") int timeoutMs,
        @DefaultValue("20") int perMinute,
        @DefaultValue("100") int perDay,
        @DefaultValue("1000") int globalPerDay,
        @DefaultValue("false") boolean allowLocalMocks,
        @DefaultValue("") String fallbackModel) {
    @ConstructorBinding
    public AiSettings {}
    public AiSettings(String apiKey, String model, String baseUrl, int timeoutMs,
                      int perMinute, int perDay, int globalPerDay, boolean allowLocalMocks) {
        this(apiKey, model, baseUrl, timeoutMs, perMinute, perDay, globalPerDay, allowLocalMocks, "");
    }
    public boolean configured() { return apiKey != null && !apiKey.isBlank(); }
    public List<String> fallbackModels() {
        if (fallbackModel == null || fallbackModel.isBlank()) return List.of();
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : fallbackModel.split(",")) {
            String candidate = raw.trim();
            if (!candidate.isEmpty() && !candidate.equals(model)) unique.add(candidate);
        }
        return List.copyOf(unique);
    }
    public List<String> modelChain() {
        List<String> chain = new ArrayList<>();
        if (model != null && !model.isBlank()) chain.add(model.trim());
        chain.addAll(fallbackModels());
        return List.copyOf(chain);
    }
    public boolean hasFallbackModel() { return !fallbackModels().isEmpty(); }
}
