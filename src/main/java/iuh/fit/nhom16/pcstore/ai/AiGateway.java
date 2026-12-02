package iuh.fit.nhom16.pcstore.ai;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.content.Media;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.google.genai.GoogleGenAiChatOptions;
import org.springframework.ai.google.genai.common.GoogleGenAiThinkingLevel;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.net.URI;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** All inference goes through Spring AI's ChatClient and official Google GenAI ChatModel. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AiSettings.class)
public class AiGateway implements DisposableBean {
    private static final Logger LOG = LoggerFactory.getLogger(AiGateway.class);
    private static final String MODEL_NAME_REGEX = "[a-z0-9][a-z0-9.-]{0,99}";
    public record Source(String title, String url) {}
    public record Grounded<T>(T value, List<Source> sources) {}
    record ModelSlot(String name, ChatClient client) {}

    private final AiSettings settings;
    private final AiLimiter limiter;
    private final JsonMapper json;
    private final Clock clock;
    private final Client provider;
    private final List<ModelSlot> modelChain;
    private final Map<String, Long> modelCooldownUntil = new ConcurrentHashMap<>();
    private volatile String activeModel;

    @Autowired
    public AiGateway(AiSettings settings, AiLimiter limiter, JsonMapper json) {
        this(settings, limiter, json, Clock.systemUTC());
    }

    AiGateway(AiSettings settings, AiLimiter limiter, JsonMapper json, Clock clock) {
        this.settings = settings;
        this.limiter = limiter;
        this.json = json;
        this.clock = clock;
        this.activeModel = settings.model();
        URI uri = URI.create(settings.baseUrl());
        boolean google = "https".equals(uri.getScheme()) && "generativelanguage.googleapis.com".equals(uri.getHost());
        boolean local = settings.allowLocalMocks() && "http".equals(uri.getScheme())
                && Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost());
        if ((!google && !local) || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null)
            throw new IllegalArgumentException("Invalid Gemini base URL");
        List<String> configuredModels = settings.modelChain();
        if (settings.timeoutMs() < 100 || settings.timeoutMs() > 25000
                || configuredModels.isEmpty()
                || configuredModels.stream().anyMatch(name -> !name.matches(MODEL_NAME_REGEX))
                || settings.perMinute() < 1 || settings.perDay() < 1 || settings.globalPerDay() < 1)
            throw new IllegalArgumentException("Invalid AI settings");
        if (settings.configured()) {
            // One attempt per model: avoid hidden SDK retries multiplying usage and latency.
            provider = Client.builder().apiKey(settings.apiKey().trim()).httpOptions(HttpOptions.builder()
                    .baseUrl(settings.baseUrl().replaceFirst("/v1beta/?$", "")).apiVersion("v1beta").timeout(settings.timeoutMs())
                    .retryOptions(HttpRetryOptions.builder().attempts(1).build()).build()).build();
            modelChain = configuredModels.stream()
                    .map(name -> new ModelSlot(name, buildChatClient(provider, name)))
                    .toList();
        } else { provider = null; modelChain = List.of(); }
    }

    private static ChatClient buildChatClient(Client client, String modelName) {
        var options = GoogleGenAiChatOptions.builder()
                .model(modelName)
                .temperature(0.0)
                .maxOutputTokens(2400)
                .responseMimeType("application/json");
        // Gemini 4 models default to HIGH thinking, which adds unnecessary latency for structured catalog JSON.
        if (modelName.startsWith("gemini-4-")) {
            options.thinkingLevel(GoogleGenAiThinkingLevel.LOW);
        }
        return ChatClient.create(new SourcedGoogleChatModel(client, options.build()));
    }

    public <T> T ask(String system, Object context, Class<T> type, String client) {
        return invoke(system,context,type,client,false).value();
    }
    public <T> T askWithMedia(String system, Object context, List<Media> media, Class<T> type, String client) {
        return invoke(system,context,type,client,false,media).value();
    }
    public <T> Grounded<T> askGrounded(String system, Object context, Class<T> type, String client) {
        return invoke(system,context,type,client,true);
    }
    @SuppressWarnings("unchecked")
    private <T> Grounded<T> invoke(String system, Object context, Class<T> type, String client, boolean grounded) {
        return invoke(system,context,type,client,grounded,List.of());
    }
    @SuppressWarnings("unchecked")
    private <T> Grounded<T> invoke(String system, Object context, Class<T> type, String client, boolean grounded,List<Media> media) {
        if (modelChain.isEmpty()) throw new AiFailure(503, "AI_NOT_CONFIGURED", "Trợ lý AI tạm thời chưa sẵn sàng.");
        try (var lease = limiter.acquire(client)) {
            var converter = new BeanOutputConverter<>(type);
            String schema = converter.getJsonSchema();
            if (type == ProductCriteria.class) {
                ObjectNode root = (ObjectNode) json.readTree(schema);
                for (String field : Set.of("purpose", "minBudget", "maxBudget")) {
                    ObjectNode property = (ObjectNode) root.get("properties").get(field);
                    String propertyType = property.remove("type").asText();
                    property.set("anyOf", json.valueToTree(java.util.List.of(
                            java.util.Map.of("type", propertyType), java.util.Map.of("type", "null"))));
                }
                schema = root.toString();
            }
            String payload = json.writeValueAsString(context);
            ChatResponse response = callWithModelFallback(system, payload, media, schema, grounded);
            if (response == null || response.getResult() == null) throw new IllegalArgumentException("Empty AI response");
            String output = response.getResult().getOutput().getText();
            if (output == null || output.length() > 100000) throw new IllegalArgumentException("Invalid AI response");
            T value = json.readerFor(type).with(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).readValue(output);
            List<Source> sources = (List<Source>)response.getResult().getOutput().getMetadata().getOrDefault("groundingSources",List.of());
            if (grounded && sources.isEmpty()) throw new IllegalArgumentException("No provider grounding sources");
            return new Grounded<>(value,sources);
        } catch (AiFailure error) { throw error;
        } catch (Exception error) {
            for (Throwable cause = error; cause != null; cause = cause.getCause()) {
                if (cause instanceof ApiException api) {
                    if (api.code() == 429) {
                        limiter.cooldown(60);
                        throw new AiFailure(429, "AI_QUOTA_EXCEEDED", "AI đã đạt giới hạn lượt sử dụng. Vui lòng thử lại sau.", 60);
                    }
                    if (Set.of(400,401,403,404).contains(api.code()))
                        throw new AiFailure(503, "AI_CONFIGURATION_ERROR", "Trợ lý AI chưa thể kết nối. Bạn vui lòng thử lại sau.");
                    throw new AiFailure(502, "AI_UPSTREAM_ERROR", "Dịch vụ AI đang gián đoạn. Bạn vui lòng thử lại sau.");
                }
                if (cause instanceof java.io.InterruptedIOException || cause instanceof java.net.http.HttpTimeoutException
                        || cause instanceof java.util.concurrent.TimeoutException)
                    throw new AiFailure(504, "AI_TIMEOUT", "Trợ lý cần thêm thời gian phản hồi. Bạn vui lòng thử lại.");
            }
            // Never expose provider messages, prompts or credentials.
            AiFailure failure = new AiFailure(502, "AI_INVALID_RESPONSE", "Chưa xác minh được câu trả lời của AI. Bạn vui lòng thử lại.");
            failure.initCause(error);
            throw failure;
        }
    }
    private ChatResponse callWithModelFallback(String system, String payload, List<Media> media, String schema, boolean grounded) {
        long startMillis = clock.millis();
        long budgetMillis = Math.max(settings.timeoutMs(), 18_000L);
        List<ModelSlot> candidates = availableSlots(startMillis);
        Exception lastError = null;
        for (int i = 0; i < candidates.size(); i++) {
            ModelSlot slot = candidates.get(i);
            boolean hasNext = i + 1 < candidates.size();
            try {
                ChatResponse response = executeSlot(slot, system, payload, media, schema, grounded);
                activeModel = slot.name();
                return response;
            } catch (Exception error) {
                lastError = error;
                long cooldownMs = fallbackCooldownMs(error, hasNext);
                if (cooldownMs <= 0 || !hasNext) {
                    throw error;
                }
                modelCooldownUntil.put(slot.name(), clock.millis() + cooldownMs);
                // If latency budget is spent on middle tiers, jump straight to the lightest fallback model.
                if (i + 2 < candidates.size() && (clock.millis() - startMillis) >= budgetMillis) {
                    ModelSlot lightest = candidates.getLast();
                    LOG.warn("AI model {} unavailable/limited and fallback time budget reached; jumping to {}", slot.name(), lightest.name());
                    i = candidates.size() - 2;
                } else {
                    LOG.warn("AI model {} unavailable/limited (cooldown {}s); degrading to {}", slot.name(), cooldownMs / 1000, candidates.get(i + 1).name());
                }
            }
        }
        if (lastError instanceof RuntimeException runtime) throw runtime;
        throw new IllegalStateException("No AI models available", lastError);
    }
    private List<ModelSlot> availableSlots(long now) {
        List<ModelSlot> ready = modelChain.stream()
                .filter(slot -> modelCooldownUntil.getOrDefault(slot.name(), 0L) <= now)
                .toList();
        return ready.isEmpty() ? List.of(modelChain.getLast()) : ready;
    }
    ChatResponse executeSlot(ModelSlot slot, String system, String payload, List<Media> media, String schema, boolean grounded) {
        return slot.client().prompt().system(system)
                .user(user -> user.text(payload).media(media.toArray(Media[]::new)))
                .options(GoogleGenAiChatOptions.builder().responseSchema(schema).googleSearchRetrieval(grounded))
                .call().chatResponse();
    }
    private static long fallbackCooldownMs(Throwable error, boolean hasNext) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ApiException api) {
                int code = api.code();
                if (code == 429) return 60_000L;
                if (code == 503) return 45_000L;
                if (code == 500 || code == 502 || code == 504) return 30_000L;
                if (code == 404 && hasNext) return 600_000L;
                return 0L;
            }
            if (cause instanceof java.io.InterruptedIOException || cause instanceof java.net.http.HttpTimeoutException
                    || cause instanceof java.util.concurrent.TimeoutException) return 45_000L;
        }
        return 0L;
    }
    public boolean configured() { return settings.configured(); }
    public static boolean safeSource(String raw) {
        try { URI uri = URI.create(raw); return raw.length() <= 2000 && "https".equals(uri.getScheme())
                && uri.getHost() != null && uri.getUserInfo() == null && !uri.getHost().equals("localhost")
                && !uri.getHost().matches("[0-9.]+") && !uri.getHost().contains(":"); }
        catch (IllegalArgumentException e) { return false; }
    }
    public String model() { return activeModel; }
    public List<String> modelChain() { return settings.modelChain(); }
    @Override public void destroy() { if (provider != null) provider.close(); }
}
