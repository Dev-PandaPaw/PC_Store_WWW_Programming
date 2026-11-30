package iuh.fit.nhom16.pcstore.blog.application;

import iuh.fit.nhom16.pcstore.blog.domain.BlogArticleDocument;
import iuh.fit.nhom16.pcstore.blog.infrastructure.BlogArticleMongoRepository;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticleDto;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticlePageResponse;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticleUpsertRequest;
import iuh.fit.nhom16.pcstore.catalog.domain.CatalogConflictException;
import iuh.fit.nhom16.pcstore.catalog.domain.CatalogNotFoundException;
import iuh.fit.nhom16.pcstore.tracking.mongo.MongoActivityLogSyncService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class BlogService {

    private static final Logger log = LoggerFactory.getLogger(BlogService.class);
    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final ObjectProvider<BlogArticleMongoRepository> mongoRepositoryProvider;
    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;
    private final ObjectProvider<MongoActivityLogSyncService> activitySyncProvider;
    private final JsonMapper jsonMapper;

    private final AtomicBoolean initialSeedChecked = new AtomicBoolean(false);
    private volatile long cooldownUntilMs = 0L;
    private volatile List<BlogArticleDto> cachedDefaultArticles;

    public BlogService(
            ObjectProvider<BlogArticleMongoRepository> mongoRepositoryProvider,
            ObjectProvider<JdbcTemplate> jdbcTemplateProvider,
            ObjectProvider<MongoActivityLogSyncService> activitySyncProvider,
            JsonMapper jsonMapper) {
        this.mongoRepositoryProvider = mongoRepositoryProvider;
        this.jdbcTemplateProvider = jdbcTemplateProvider;
        this.activitySyncProvider = activitySyncProvider;
        this.jsonMapper = jsonMapper;
    }

    public List<BlogArticleDto> getPublishedArticles() {
        BlogArticleMongoRepository mongoRepo = getActiveMongoRepo();
        if (mongoRepo != null) {
            try {
                ensureSeededOnceWhenEmpty(mongoRepo);
                List<BlogArticleDocument> docs = mongoRepo.findByPublishedTrueOrderBySortOrderAscDateDesc();
                return docs.stream().map(this::toDto).toList();
            } catch (Exception ex) {
                enterCooldown(ex);
            }
        }
        return loadDefaultFallbackDtos();
    }

    public JsonNode getPublishedArticlesJsonNode() {
        return jsonMapper.valueToTree(getPublishedArticles());
    }

    public BlogArticlePageResponse searchPublishedArticles(String query, String category, int page, int size) {
        String storage = isMongoReachableNow() ? "MONGODB" : "FALLBACK";
        List<BlogArticleDto> allPublished = getPublishedArticles();
        if ("MONGODB".equals(storage) && System.currentTimeMillis() < cooldownUntilMs) {
            storage = "FALLBACK";
        }
        List<String> categories = extractCategories(allPublished);
        List<BlogArticleDto> filtered = filterDtos(allPublished, query, category, null);
        return paginate(filtered, page, size, categories, storage, allPublished.size(), 0L);
    }

    public BlogArticleDto getPublishedArticleBySlug(String slug) {
        String normalizedSlug = slug == null ? "" : slug.trim().toLowerCase(Locale.ROOT);
        BlogArticleMongoRepository mongoRepo = getActiveMongoRepo();
        if (mongoRepo != null) {
            try {
                ensureSeededOnceWhenEmpty(mongoRepo);
                return mongoRepo.findBySlugAndPublishedTrue(normalizedSlug)
                        .map(this::toDto)
                        .orElseThrow(() -> new CatalogNotFoundException("Không tìm thấy bài viết: " + normalizedSlug));
            } catch (CatalogNotFoundException notFound) {
                throw notFound;
            } catch (Exception ex) {
                enterCooldown(ex);
            }
        }
        return loadDefaultFallbackDtos().stream()
                .filter(a -> a.slug().equalsIgnoreCase(normalizedSlug))
                .findFirst()
                .orElseThrow(() -> new CatalogNotFoundException("Không tìm thấy bài viết: " + normalizedSlug));
    }

    public BlogArticlePageResponse getAdminArticles(
            String query,
            String category,
            Boolean published,
            int page,
            int size) {
        BlogArticleMongoRepository mongoRepo = requireMongoRepo();
        try {
            ensureSeededOnceWhenEmpty(mongoRepo);
            List<BlogArticleDto> all = mongoRepo.findAllByOrderBySortOrderAscDateDesc()
                    .stream()
                    .map(this::toDto)
                    .toList();
            long publishedCount = all.stream().filter(BlogArticleDto::published).count();
            long draftCount = all.size() - publishedCount;
            List<String> categories = extractCategories(all);
            List<BlogArticleDto> filtered = filterDtos(all, query, category, published);
            cooldownUntilMs = 0L;
            return paginate(filtered, page, size, categories, "MONGODB", publishedCount, draftCount);
        } catch (Exception ex) {
            throw translateMongoWriteFailure(ex);
        }
    }

    public BlogArticleDto getAdminArticleBySlug(String slug) {
        BlogArticleMongoRepository mongoRepo = requireMongoRepo();
        String normalizedSlug = normalizeSlug(slug);
        try {
            BlogArticleDocument doc = mongoRepo.findBySlug(normalizedSlug)
                    .orElseThrow(() -> new CatalogNotFoundException("Không tìm thấy bài viết: " + normalizedSlug));
            cooldownUntilMs = 0L;
            return toDto(doc);
        } catch (CatalogNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            throw translateMongoWriteFailure(ex);
        }
    }

    public BlogArticleDto createArticle(BlogArticleUpsertRequest request) {
        BlogArticleMongoRepository mongoRepo = requireMongoRepo();
        String resolvedSlug = resolveRequestedSlug(request.slug(), request.title());
        try {
            if (mongoRepo.existsBySlug(resolvedSlug)) {
                throw new CatalogConflictException("Đường dẫn (slug) bài viết đã tồn tại: " + resolvedSlug);
            }
            BlogArticleDocument doc = new BlogArticleDocument();
            doc.setSlug(resolvedSlug);
            Instant now = Instant.now();
            doc.setCreatedAt(now);
            doc.setUpdatedAt(now);
            applyUpsertFields(doc, request, resolvedSlug);
            if (request.sortOrder() == null) {
                doc.setSortOrder(0);
            }
            BlogArticleDocument saved = mongoRepo.save(doc);
            cooldownUntilMs = 0L;
            return toDto(saved);
        } catch (CatalogConflictException | IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw translateMongoWriteFailure(ex);
        }
    }

    public BlogArticleDto updateArticle(String currentSlug, BlogArticleUpsertRequest request) {
        BlogArticleMongoRepository mongoRepo = requireMongoRepo();
        String lookupSlug = normalizeSlug(currentSlug);
        try {
            BlogArticleDocument doc = mongoRepo.findBySlug(lookupSlug)
                    .orElseThrow(() -> new CatalogNotFoundException("Không tìm thấy bài viết: " + lookupSlug));

            String nextSlug = (request.slug() != null && !request.slug().isBlank())
                    ? normalizeSlug(request.slug())
                    : doc.getSlug();
            if (nextSlug.isBlank()) {
                throw new IllegalArgumentException("Slug bài viết không hợp lệ.");
            }
            if (!nextSlug.equals(doc.getSlug()) && mongoRepo.existsBySlugAndIdNot(nextSlug, doc.getId())) {
                throw new CatalogConflictException("Đường dẫn (slug) bài viết đã tồn tại: " + nextSlug);
            }

            applyUpsertFields(doc, request, nextSlug);
            doc.setUpdatedAt(Instant.now());
            BlogArticleDocument saved = mongoRepo.save(doc);
            cooldownUntilMs = 0L;
            return toDto(saved);
        } catch (CatalogNotFoundException | CatalogConflictException | IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw translateMongoWriteFailure(ex);
        }
    }

    public BlogArticleDto updatePublishStatus(String slug, boolean published) {
        BlogArticleMongoRepository mongoRepo = requireMongoRepo();
        String lookupSlug = normalizeSlug(slug);
        try {
            BlogArticleDocument doc = mongoRepo.findBySlug(lookupSlug)
                    .orElseThrow(() -> new CatalogNotFoundException("Không tìm thấy bài viết: " + lookupSlug));
            doc.setPublished(published);
            doc.setUpdatedAt(Instant.now());
            BlogArticleDocument saved = mongoRepo.save(doc);
            cooldownUntilMs = 0L;
            return toDto(saved);
        } catch (CatalogNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            throw translateMongoWriteFailure(ex);
        }
    }

    public void deleteArticle(String slug) {
        BlogArticleMongoRepository mongoRepo = requireMongoRepo();
        String lookupSlug = normalizeSlug(slug);
        try {
            BlogArticleDocument doc = mongoRepo.findBySlug(lookupSlug)
                    .orElseThrow(() -> new CatalogNotFoundException("Không tìm thấy bài viết: " + lookupSlug));
            mongoRepo.delete(doc);
            cooldownUntilMs = 0L;
        } catch (CatalogNotFoundException ex) {
            throw ex;
        } catch (Exception ex) {
            throw translateMongoWriteFailure(ex);
        }
    }

    public Map<String, Object> syncMissingSeedData() {
        BlogArticleMongoRepository mongoRepo = requireMongoRepo();
        try {
            int insertedArticles = insertMissingSeedArticles(mongoRepo);
            int migratedLogs = 0;
            long totalActivityLogs = -1L;
            MongoActivityLogSyncService activitySync = activitySyncProvider.getIfAvailable();
            if (activitySync != null) {
                migratedLogs = activitySync.migrateRecentFromPostgres(500);
                totalActivityLogs = activitySync.countDocumentsSafe();
            }
            long totalArticles = mongoRepo.count();
            long publishedArticles = mongoRepo.countByPublishedTrue();
            cooldownUntilMs = 0L;

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("database", "pixelcore");
            result.put("storageEngine", "MONGODB");
            result.put("insertedArticles", insertedArticles);
            result.put("totalArticles", totalArticles);
            result.put("publishedArticles", publishedArticles);
            result.put("migratedActivityLogs", migratedLogs);
            result.put("totalActivityLogs", totalActivityLogs);
            return result;
        } catch (Exception ex) {
            throw translateMongoWriteFailure(ex);
        }
    }

    public Map<String, Object> getMongoOverview() {
        BlogArticleMongoRepository mongoRepo = mongoRepositoryProvider.getIfAvailable();
        Map<String, Object> overview = new LinkedHashMap<>();
        if (mongoRepo == null) {
            overview.put("connected", false);
            overview.put("storageEngine", "FALLBACK");
            return overview;
        }
        try {
            long totalArticles = mongoRepo.count();
            long publishedArticles = mongoRepo.countByPublishedTrue();
            MongoActivityLogSyncService activitySync = activitySyncProvider.getIfAvailable();
            long totalActivityLogs = activitySync != null ? activitySync.countDocumentsSafe() : -1L;
            overview.put("connected", true);
            overview.put("database", "pixelcore");
            overview.put("storageEngine", "MONGODB");
            overview.put("blogArticlesCount", totalArticles);
            overview.put("publishedArticlesCount", publishedArticles);
            overview.put("userActivityLogsCount", totalActivityLogs);
            cooldownUntilMs = 0L;
            return overview;
        } catch (Exception ex) {
            enterCooldown(ex);
            overview.put("connected", false);
            overview.put("storageEngine", "FALLBACK");
            overview.put("reason", ex.getClass().getSimpleName());
            return overview;
        }
    }

    public int seedOnStartupIfEmpty() {
        BlogArticleMongoRepository mongoRepo = mongoRepositoryProvider.getIfAvailable();
        if (mongoRepo == null) {
            return 0;
        }
        initialSeedChecked.set(true);
        if (mongoRepo.count() == 0) {
            return insertMissingSeedArticles(mongoRepo);
        }
        return 0;
    }

    private void ensureSeededOnceWhenEmpty(BlogArticleMongoRepository mongoRepo) {
        if (initialSeedChecked.compareAndSet(false, true)) {
            if (mongoRepo.count() == 0) {
                insertMissingSeedArticles(mongoRepo);
            }
        }
    }

    private int insertMissingSeedArticles(BlogArticleMongoRepository mongoRepo) {
        Map<String, BlogArticleDocument> seedMap = buildCombinedSeedDocuments();
        if (seedMap.isEmpty()) {
            return 0;
        }
        Set<String> existingSlugs = new LinkedHashSet<>();
        for (BlogArticleDocument existing : mongoRepo.findAll()) {
            if (existing.getSlug() != null) {
                existingSlugs.add(existing.getSlug());
            }
        }
        List<BlogArticleDocument> missing = new ArrayList<>();
        for (Map.Entry<String, BlogArticleDocument> entry : seedMap.entrySet()) {
            if (!existingSlugs.contains(entry.getKey())) {
                missing.add(entry.getValue());
            }
        }
        if (!missing.isEmpty()) {
            mongoRepo.saveAll(missing);
        }
        return missing.size();
    }

    private Map<String, BlogArticleDocument> buildCombinedSeedDocuments() {
        Map<String, BlogArticleDocument> merged = new LinkedHashMap<>();
        Instant now = Instant.now();

        List<BlogArticleDto> classpathDefaults = loadDefaultFallbackDtos();
        int order = 0;
        for (BlogArticleDto dto : classpathDefaults) {
            BlogArticleDocument doc = fromDto(dto, order++, now);
            merged.put(doc.getSlug(), doc);
        }

        JdbcTemplate jdbc = jdbcTemplateProvider.getIfAvailable();
        if (jdbc != null) {
            try {
                List<Map<String, Object>> pgRows = jdbc.queryForList(
                        "SELECT slug, content::text AS content_json, published, sort_order FROM storefront_articles ORDER BY sort_order ASC, slug ASC"
                );
                for (Map<String, Object> row : pgRows) {
                    String slug = String.valueOf(row.get("slug")).trim();
                    String contentJson = String.valueOf(row.get("content_json"));
                    boolean published = row.get("published") == null || Boolean.parseBoolean(String.valueOf(row.get("published")));
                    int sortOrder = row.get("sort_order") instanceof Number n ? n.intValue() : order++;

                    JsonNode node = jsonMapper.readTree(contentJson);
                    BlogArticleDocument existingDefault = merged.get(slug);
                    BlogArticleDocument fromPg = fromJsonNode(node, slug, published, sortOrder, now, existingDefault);
                    merged.put(slug, fromPg);
                }
            } catch (Exception ex) {
                log.debug("PostgreSQL storefront_articles read skipped during Mongo seed: {}", ex.getMessage());
            }
        }
        return merged;
    }

    private void applyUpsertFields(BlogArticleDocument doc, BlogArticleUpsertRequest req, String resolvedSlug) {
        doc.setSlug(resolvedSlug);
        doc.setTitle(req.title().trim());
        doc.setExcerpt(req.excerpt().trim());
        doc.setCategory(req.category().trim());
        doc.setImageCategory(req.imageCategory() != null && !req.imageCategory().isBlank()
                ? req.imageCategory().trim()
                : "pc-office");
        doc.setReadMinutes(req.readMinutes() != null ? req.readMinutes() : 4);
        doc.setDate(req.date() != null && !req.date().isBlank()
                ? req.date().trim()
                : LocalDate.now(VN_ZONE).toString());
        doc.setIntro(req.intro().trim());
        doc.setTakeaway(req.takeaway() != null ? req.takeaway().trim() : "");
        doc.setPromotion(Boolean.TRUE.equals(req.promotion()));
        doc.setPublished(req.published() == null || req.published());
        if (req.sortOrder() != null) {
            doc.setSortOrder(req.sortOrder());
        }

        List<BlogArticleDocument.ArticleSection> sections = new ArrayList<>();
        if (req.sections() != null) {
            for (BlogArticleUpsertRequest.SectionInput s : req.sections()) {
                if (s == null || s.heading() == null || s.heading().isBlank()) {
                    continue;
                }
                List<String> paragraphs = cleanStringList(s.paragraphs());
                List<String> bullets = cleanStringList(s.bullets());
                sections.add(new BlogArticleDocument.ArticleSection(s.heading().trim(), paragraphs, bullets));
            }
        }
        if (sections.isEmpty()) {
            throw new IllegalArgumentException("Bài viết cần ít nhất 1 mục nội dung (section).");
        }
        doc.setSections(sections);
        doc.setRelatedCategories(cleanStringList(req.relatedCategories()));

        List<BlogArticleDocument.ArticleSource> sources = new ArrayList<>();
        if (req.sources() != null) {
            for (BlogArticleUpsertRequest.SourceInput src : req.sources()) {
                if (src != null && src.name() != null && !src.name().isBlank()
                        && src.url() != null && !src.url().isBlank()) {
                    sources.add(new BlogArticleDocument.ArticleSource(src.name().trim(), src.url().trim()));
                }
            }
        }
        doc.setSources(sources);

        if (req.action() != null
                && req.action().label() != null && !req.action().label().isBlank()
                && req.action().to() != null && !req.action().to().isBlank()) {
            doc.setAction(new BlogArticleDocument.ArticleAction(
                    req.action().label().trim(),
                    req.action().to().trim()
            ));
        } else {
            doc.setAction(null);
        }
    }

    private List<String> cleanStringList(List<String> items) {
        if (items == null) {
            return new ArrayList<>();
        }
        List<String> cleaned = new ArrayList<>();
        for (String item : items) {
            if (item != null && !item.trim().isEmpty()) {
                cleaned.add(item.trim());
            }
        }
        return cleaned;
    }

    private BlogArticleDto toDto(BlogArticleDocument doc) {
        List<BlogArticleDto.SectionDto> sectionDtos = doc.getSections() == null ? List.of() :
                doc.getSections().stream()
                        .map(s -> new BlogArticleDto.SectionDto(
                                s.getHeading(),
                                s.getParagraphs() != null ? s.getParagraphs() : List.of(),
                                s.getBullets() != null && !s.getBullets().isEmpty() ? s.getBullets() : null
                        ))
                        .toList();

        List<BlogArticleDto.SourceDto> sourceDtos = doc.getSources() == null ? List.of() :
                doc.getSources().stream()
                        .map(src -> new BlogArticleDto.SourceDto(src.getName(), src.getUrl()))
                        .toList();

        BlogArticleDto.ActionDto actionDto = doc.getAction() != null
                ? new BlogArticleDto.ActionDto(doc.getAction().getLabel(), doc.getAction().getTo())
                : null;

        return new BlogArticleDto(
                doc.getId(),
                doc.getSlug(),
                doc.getTitle(),
                doc.getExcerpt(),
                doc.getCategory(),
                doc.getImageCategory(),
                doc.getReadMinutes() > 0 ? doc.getReadMinutes() : 4,
                doc.getDate(),
                doc.getIntro(),
                doc.getTakeaway(),
                doc.isPromotion(),
                doc.isPublished(),
                doc.getSortOrder(),
                sectionDtos,
                doc.getRelatedCategories() != null ? doc.getRelatedCategories() : List.of(),
                sourceDtos,
                actionDto,
                doc.getUpdatedAt()
        );
    }

    private BlogArticleDocument fromDto(BlogArticleDto dto, int defaultOrder, Instant now) {
        BlogArticleDocument doc = new BlogArticleDocument();
        doc.setSlug(dto.slug());
        doc.setTitle(dto.title());
        doc.setExcerpt(dto.excerpt());
        doc.setCategory(dto.category());
        doc.setImageCategory(dto.imageCategory() != null ? dto.imageCategory() : "pc-office");
        doc.setReadMinutes(dto.readMinutes() > 0 ? dto.readMinutes() : 4);
        doc.setDate(dto.date() != null ? dto.date() : "2026-10-25");
        doc.setIntro(dto.intro());
        doc.setTakeaway(dto.takeaway());
        doc.setPromotion(dto.promotion());
        doc.setPublished(true);
        doc.setSortOrder(defaultOrder);
        doc.setCreatedAt(now);
        doc.setUpdatedAt(now);

        if (dto.sections() != null) {
            doc.setSections(dto.sections().stream()
                    .map(s -> new BlogArticleDocument.ArticleSection(
                            s.heading(),
                            s.paragraphs(),
                            s.bullets()
                    ))
                    .toList());
        }
        doc.setRelatedCategories(dto.relatedCategories() != null ? new ArrayList<>(dto.relatedCategories()) : new ArrayList<>());
        if (dto.sources() != null) {
            doc.setSources(dto.sources().stream()
                    .map(src -> new BlogArticleDocument.ArticleSource(src.name(), src.url()))
                    .toList());
        }
        if (dto.action() != null) {
            doc.setAction(new BlogArticleDocument.ArticleAction(dto.action().label(), dto.action().to()));
        }
        return doc;
    }

    private BlogArticleDocument fromJsonNode(
            JsonNode node,
            String slug,
            boolean published,
            int sortOrder,
            Instant now,
            BlogArticleDocument fallbackDefault) {
        BlogArticleDocument doc = fallbackDefault != null ? fallbackDefault : new BlogArticleDocument();
        doc.setSlug(slug);
        doc.setTitle(textOr(node, "title", doc.getTitle()));
        doc.setExcerpt(textOr(node, "excerpt", doc.getExcerpt()));
        doc.setCategory(textOr(node, "category", doc.getCategory()));
        doc.setImageCategory(textOr(node, "imageCategory", doc.getImageCategory() != null ? doc.getImageCategory() : "pc-office"));
        doc.setReadMinutes(node.hasNonNull("readMinutes") ? node.get("readMinutes").asInt(4) : 4);
        doc.setDate(textOr(node, "date", doc.getDate() != null ? doc.getDate() : "2026-10-25"));
        doc.setIntro(textOr(node, "intro", doc.getIntro()));
        doc.setTakeaway(textOr(node, "takeaway", doc.getTakeaway()));
        doc.setPromotion(node.hasNonNull("promotion") ? node.get("promotion").asBoolean(false) : doc.isPromotion());
        doc.setPublished(published);
        doc.setSortOrder(sortOrder);
        doc.setCreatedAt(now);
        doc.setUpdatedAt(now);

        if (node.has("sections") && node.get("sections").isArray()) {
            List<BlogArticleDocument.ArticleSection> sections = new ArrayList<>();
            for (JsonNode sNode : node.get("sections")) {
                List<String> paragraphs = new ArrayList<>();
                if (sNode.has("paragraphs") && sNode.get("paragraphs").isArray()) {
                    for (JsonNode p : sNode.get("paragraphs")) {
                        paragraphs.add(p.asText());
                    }
                }
                List<String> bullets = new ArrayList<>();
                if (sNode.has("bullets") && sNode.get("bullets").isArray()) {
                    for (JsonNode b : sNode.get("bullets")) {
                        bullets.add(b.asText());
                    }
                }
                sections.add(new BlogArticleDocument.ArticleSection(
                        textOr(sNode, "heading", ""),
                        paragraphs,
                        bullets
                ));
            }
            doc.setSections(sections);
        }
        if (node.has("relatedCategories") && node.get("relatedCategories").isArray()) {
            List<String> rel = new ArrayList<>();
            for (JsonNode r : node.get("relatedCategories")) {
                rel.add(r.asText());
            }
            doc.setRelatedCategories(rel);
        }
        if (node.has("sources") && node.get("sources").isArray()) {
            List<BlogArticleDocument.ArticleSource> sources = new ArrayList<>();
            for (JsonNode src : node.get("sources")) {
                sources.add(new BlogArticleDocument.ArticleSource(
                        textOr(src, "name", ""),
                        textOr(src, "url", "")
                ));
            }
            doc.setSources(sources);
        }
        if (node.has("action") && node.get("action").isObject()) {
            JsonNode act = node.get("action");
            doc.setAction(new BlogArticleDocument.ArticleAction(
                    textOr(act, "label", ""),
                    textOr(act, "to", "")
            ));
        }
        return doc;
    }

    private String textOr(JsonNode node, String field, String fallback) {
        if (node != null && node.hasNonNull(field)) {
            return node.get(field).asText();
        }
        return fallback != null ? fallback : "";
    }

    private List<BlogArticleDto> loadDefaultFallbackDtos() {
        if (cachedDefaultArticles != null) {
            return cachedDefaultArticles;
        }
        try (InputStream is = new ClassPathResource("blog/default-articles.json").getInputStream()) {
            JsonNode arrayNode = jsonMapper.readTree(is);
            List<BlogArticleDto> loaded = new ArrayList<>();
            int idx = 0;
            Instant now = Instant.now();
            if (arrayNode.isArray()) {
                for (JsonNode item : arrayNode) {
                    String slug = textOr(item, "slug", "article-" + idx);
                    BlogArticleDocument doc = fromJsonNode(item, slug, true, idx++, now, null);
                    loaded.add(toDto(doc));
                }
            }
            cachedDefaultArticles = List.copyOf(loaded);
            return cachedDefaultArticles;
        } catch (Exception ex) {
            log.warn("Could not read classpath blog/default-articles.json: {}", ex.getMessage());
            return List.of();
        }
    }

    private List<BlogArticleDto> filterDtos(
            List<BlogArticleDto> source,
            String query,
            String category,
            Boolean publishedFilter) {
        String normQuery = normalizeSearch(query);
        String normCategory = category == null || category.isBlank() || "ALL".equalsIgnoreCase(category.trim())
                ? null
                : category.trim();

        return source.stream()
                .filter(a -> publishedFilter == null || a.published() == publishedFilter)
                .filter(a -> normCategory == null || normCategory.equalsIgnoreCase(a.category()))
                .filter(a -> {
                    if (normQuery.isEmpty()) {
                        return true;
                    }
                    String haystack = normalizeSearch(
                            (a.title() != null ? a.title() : "") + " "
                                    + (a.excerpt() != null ? a.excerpt() : "") + " "
                                    + (a.category() != null ? a.category() : "") + " "
                                    + (a.slug() != null ? a.slug() : "")
                    );
                    return haystack.contains(normQuery);
                })
                .sorted(Comparator
                        .comparingInt(BlogArticleDto::sortOrder)
                        .thenComparing((BlogArticleDto a) -> a.date() != null ? a.date() : "", Comparator.reverseOrder()))
                .toList();
    }

    private BlogArticlePageResponse paginate(
            List<BlogArticleDto> filtered,
            int page,
            int size,
            List<String> categories,
            String storageEngine,
            long totalPublished,
            long totalDrafts) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(50, Math.max(1, size));
        int totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / safeSize);
        int fromIndex = Math.min(safePage * safeSize, totalElements);
        int toIndex = Math.min(fromIndex + safeSize, totalElements);
        List<BlogArticleDto> pageItems = filtered.subList(fromIndex, toIndex);
        return new BlogArticlePageResponse(
                pageItems,
                safePage,
                safeSize,
                totalElements,
                totalPages,
                categories,
                storageEngine,
                totalPublished,
                totalDrafts
        );
    }

    private List<String> extractCategories(List<BlogArticleDto> articles) {
        Set<String> set = new LinkedHashSet<>();
        for (BlogArticleDto a : articles) {
            if (a.category() != null && !a.category().isBlank()) {
                set.add(a.category());
            }
        }
        return List.copyOf(set);
    }

    public static String normalizeSlug(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String withoutDiacritics = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .toLowerCase(Locale.ROOT);
        return withoutDiacritics
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
    }

    private static String normalizeSearch(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        return Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'd')
                .toLowerCase(Locale.ROOT);
    }

    private String resolveRequestedSlug(String rawSlug, String title) {
        String candidate = (rawSlug != null && !rawSlug.isBlank()) ? normalizeSlug(rawSlug) : normalizeSlug(title);
        if (candidate.isBlank()) {
            throw new IllegalArgumentException("Không thể tạo đường dẫn (slug) từ tiêu đề đã nhập.");
        }
        return candidate;
    }

    private boolean isMongoReachableNow() {
        return mongoRepositoryProvider.getIfAvailable() != null && System.currentTimeMillis() >= cooldownUntilMs;
    }

    private BlogArticleMongoRepository getActiveMongoRepo() {
        if (System.currentTimeMillis() < cooldownUntilMs) {
            return null;
        }
        return mongoRepositoryProvider.getIfAvailable();
    }

    private BlogArticleMongoRepository requireMongoRepo() {
        BlogArticleMongoRepository repo = mongoRepositoryProvider.getIfAvailable();
        if (repo == null) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Chưa cấu hình kết nối MongoDB (MONGODB_URI)."
            );
        }
        return repo;
    }

    private void enterCooldown(Exception ex) {
        cooldownUntilMs = System.currentTimeMillis() + 30_000L;
        log.warn("MongoDB read fallback activated for 30s ({}): {}", ex.getClass().getSimpleName(), ex.getMessage());
    }

    private ResponseStatusException translateMongoWriteFailure(Exception ex) {
        log.error("MongoDB operation failed", ex);
        return new ResponseStatusException(
                HttpStatus.SERVICE_UNAVAILABLE,
                "Không thể kết nối tới MongoDB PixelCore. Vui lòng kiểm tra MONGODB_URI và mạng."
        );
    }
}

