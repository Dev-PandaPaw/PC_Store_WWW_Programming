package iuh.fit.nhom16.pcstore.tracking.mongo;

import iuh.fit.nhom16.pcstore.tracking.entity.UserActivityLog;
import iuh.fit.nhom16.pcstore.tracking.repository.UserActivityLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class MongoActivityLogSyncService {

    private static final Logger log = LoggerFactory.getLogger(MongoActivityLogSyncService.class);
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};

    private final ObjectProvider<UserActivityLogMongoRepository> mongoRepositoryProvider;
    private final ObjectProvider<UserActivityLogRepository> jpaRepositoryProvider;
    private final JsonMapper jsonMapper;
    private volatile long cooldownUntilMs = 0L;

    public MongoActivityLogSyncService(
            ObjectProvider<UserActivityLogMongoRepository> mongoRepositoryProvider,
            ObjectProvider<UserActivityLogRepository> jpaRepositoryProvider,
            JsonMapper jsonMapper) {
        this.mongoRepositoryProvider = mongoRepositoryProvider;
        this.jpaRepositoryProvider = jpaRepositoryProvider;
        this.jsonMapper = jsonMapper;
    }

    public void recordActivity(UserActivityLog entity) {
        if (entity == null || System.currentTimeMillis() < cooldownUntilMs) {
            return;
        }
        UserActivityLogMongoRepository mongoRepo = mongoRepositoryProvider.getIfAvailable();
        if (mongoRepo == null) {
            return;
        }
        try {
            UserActivityLogDocument doc = toDocument(entity);
            mongoRepo.save(doc);
        } catch (Exception ex) {
            cooldownUntilMs = System.currentTimeMillis() + 30_000L;
            log.debug("MongoDB tracking write skipped (cooldown 30s): {}", ex.getMessage());
        }
    }

    public int migrateRecentFromPostgres(int maxRows) {
        UserActivityLogMongoRepository mongoRepo = mongoRepositoryProvider.getIfAvailable();
        UserActivityLogRepository jpaRepo = jpaRepositoryProvider.getIfAvailable();
        if (mongoRepo == null || jpaRepo == null) {
            return 0;
        }
        List<UserActivityLog> rows = jpaRepo.findAll(
                PageRequest.of(0, Math.max(1, maxRows), Sort.by(Sort.Direction.DESC, "createdAt"))
        ).getContent();

        List<String> candidateIds = rows.stream()
                .filter(r -> r.getId() != null)
                .map(r -> r.getId().toString())
                .toList();
        if (candidateIds.isEmpty()) {
            return 0;
        }
        Set<String> existingPgIds = new HashSet<>();
        for (UserActivityLogDocument existing : mongoRepo.findByPostgresLogIdIn(candidateIds)) {
            if (existing.getPostgresLogId() != null) {
                existingPgIds.add(existing.getPostgresLogId());
            }
        }

        List<UserActivityLogDocument> toInsert = new ArrayList<>();
        for (UserActivityLog row : rows) {
            if (row.getId() == null) {
                continue;
            }
            String pgId = row.getId().toString();
            if (!existingPgIds.contains(pgId)) {
                toInsert.add(toDocument(row));
            }
        }
        if (!toInsert.isEmpty()) {
            mongoRepo.saveAll(toInsert);
        }
        cooldownUntilMs = 0L;
        return toInsert.size();
    }

    public long countDocumentsSafe() {
        UserActivityLogMongoRepository mongoRepo = mongoRepositoryProvider.getIfAvailable();
        if (mongoRepo == null || System.currentTimeMillis() < cooldownUntilMs) {
            return -1L;
        }
        try {
            return mongoRepo.count();
        } catch (Exception ex) {
            cooldownUntilMs = System.currentTimeMillis() + 30_000L;
            return -1L;
        }
    }

    private UserActivityLogDocument toDocument(UserActivityLog entity) {
        UserActivityLogDocument doc = new UserActivityLogDocument();
        if (entity.getId() != null) {
            doc.setPostgresLogId(entity.getId().toString());
        }
        if (entity.getUserId() != null) {
            doc.setUserId(entity.getUserId().toString());
        }
        doc.setSessionId(entity.getSessionId());
        doc.setEventType(entity.getEventType());
        if (entity.getProductId() != null) {
            doc.setProductId(entity.getProductId().toString());
        }
        doc.setCategorySlug(entity.getCategorySlug());
        doc.setMetadata(parseMetadata(entity.getMetadata()));
        doc.setCreatedAt(entity.getCreatedAt() != null ? entity.getCreatedAt().toInstant() : Instant.now());
        return doc;
    }

    private Object parseMetadata(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.startsWith("{") && trimmed.endsWith("}")) {
            try {
                return jsonMapper.readValue(trimmed, MAP_TYPE);
            } catch (Exception ignored) {
                return raw;
            }
        }
        return raw;
    }
}
