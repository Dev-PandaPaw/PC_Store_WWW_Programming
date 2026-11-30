package iuh.fit.nhom16.pcstore.blog;

import iuh.fit.nhom16.pcstore.blog.application.BlogService;
import iuh.fit.nhom16.pcstore.blog.domain.BlogArticleDocument;
import iuh.fit.nhom16.pcstore.blog.infrastructure.BlogArticleMongoRepository;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticleDto;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticlePageResponse;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticleUpsertRequest;
import iuh.fit.nhom16.pcstore.catalog.domain.CatalogConflictException;
import iuh.fit.nhom16.pcstore.tracking.entity.UserActivityLog;
import iuh.fit.nhom16.pcstore.tracking.mongo.MongoActivityLogSyncService;
import iuh.fit.nhom16.pcstore.tracking.mongo.UserActivityLogDocument;
import iuh.fit.nhom16.pcstore.tracking.mongo.UserActivityLogMongoRepository;
import iuh.fit.nhom16.pcstore.tracking.repository.UserActivityLogRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class BlogServiceAndMongoTrackingTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    @DisplayName("Vietnamese title is normalized into clean URL slug")
    void shouldNormalizeVietnameseSlug() {
        String slug = BlogService.normalizeSlug("Hướng dẫn chọn ổ cứng SSD Đọc/Ghi tốc độ cao 2026!");
        assertEquals("huong-dan-chon-o-cung-ssd-doc-ghi-toc-do-cao-2026", slug);
    }

    @Test
    @DisplayName("Create article persists document to MongoDB and enforces unique slug")
    void shouldCreateArticleAndRejectDuplicateSlug() {
        BlogArticleMongoRepository mongoRepo = mock(BlogArticleMongoRepository.class);
        BlogService blogService = new BlogService(
                providerOf(mongoRepo),
                providerOf((JdbcTemplate) null),
                providerOf((MongoActivityLogSyncService) null),
                jsonMapper
        );

        when(mongoRepo.existsBySlug("chon-ram-ddr5-cho-sinh-vien")).thenReturn(false, true);
        when(mongoRepo.save(any(BlogArticleDocument.class))).thenAnswer(invocation -> {
            BlogArticleDocument doc = invocation.getArgument(0);
            doc.setId("674b1234567890abcdef1234");
            return doc;
        });

        BlogArticleUpsertRequest request = new BlogArticleUpsertRequest(
                null,
                "Chọn RAM DDR5 cho sinh viên",
                "Kinh nghiệm chọn dung lượng và bus RAM hợp lý.",
                "Nâng cấp",
                "ram",
                4,
                "2026-11-30",
                "Đoạn mở đầu bài viết chọn RAM DDR5.",
                "Ưu tiên dual-channel 2x16GB.",
                false,
                true,
                1,
                List.of(new BlogArticleUpsertRequest.SectionInput(
                        "Xác định nhu cầu thực tế",
                        List.of("Sinh viên CNTT mở Docker và IDE cần tối thiểu 16GB đến 32GB RAM."),
                        List.of("Kiểm tra bo mạch chủ hỗ trợ DDR4 hay DDR5")
                )),
                List.of("ram", "mainboard"),
                List.of(new BlogArticleUpsertRequest.SourceInput("Kingston Guide", "https://www.kingston.com")),
                null
        );

        BlogArticleDto created = blogService.createArticle(request);
        assertEquals("674b1234567890abcdef1234", created.id());
        assertEquals("chon-ram-ddr5-cho-sinh-vien", created.slug());
        assertEquals(1, created.sections().size());

        assertThrows(CatalogConflictException.class, () -> blogService.createArticle(request));
    }

    @Test
    @DisplayName("Fallback articles load and support accent-insensitive Vietnamese search when Mongo is offline")
    void shouldFallbackAndSearchWithoutDiacriticsWhenMongoUnavailable() {
        BlogArticleMongoRepository offlineRepo = mock(BlogArticleMongoRepository.class);
        when(offlineRepo.count()).thenThrow(new RuntimeException("Mongo offline"));

        BlogService blogService = new BlogService(
                providerOf(offlineRepo),
                providerOf((JdbcTemplate) null),
                providerOf((MongoActivityLogSyncService) null),
                jsonMapper
        );

        BlogArticlePageResponse page = blogService.searchPublishedArticles("tan nhiet", null, 0, 10);
        assertEquals("FALLBACK", page.storageEngine());
        assertFalse(page.items().isEmpty());
        assertTrue(page.items().stream().anyMatch(a -> a.slug().contains("tan-nhiet")));
    }

    @Test
    @DisplayName("MongoActivityLogSyncService parses JSON metadata into structured Map document")
    void shouldParseTrackingMetadataIntoStructuredMapForMongo() {
        UserActivityLogMongoRepository mongoLogRepo = mock(UserActivityLogMongoRepository.class);
        MongoActivityLogSyncService syncService = new MongoActivityLogSyncService(
                providerOf(mongoLogRepo),
                providerOf((UserActivityLogRepository) null),
                jsonMapper
        );

        UserActivityLog entity = new UserActivityLog(
                UUID.randomUUID(),
                "sess-123",
                "VIEW_PRODUCT",
                UUID.randomUUID(),
                "vga",
                "{\"dwellSeconds\":45,\"source\":\"storefront\"}"
        );
        entity.setId(UUID.randomUUID());

        syncService.recordActivity(entity);

        ArgumentCaptor<UserActivityLogDocument> captor = ArgumentCaptor.forClass(UserActivityLogDocument.class);
        verify(mongoLogRepo).save(captor.capture());
        UserActivityLogDocument savedDoc = captor.getValue();

        assertEquals("VIEW_PRODUCT", savedDoc.getEventType());
        assertEquals("vga", savedDoc.getCategorySlug());
        assertInstanceOf(Map.class, savedDoc.getMetadata());
        Map<?, ?> metadataMap = (Map<?, ?>) savedDoc.getMetadata();
        assertEquals(45, ((Number) metadataMap.get("dwellSeconds")).intValue());
        assertEquals("storefront", metadataMap.get("source"));
    }

    @SuppressWarnings("unchecked")
    private static <T> ObjectProvider<T> providerOf(T instance) {
        ObjectProvider<T> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(instance);
        return provider;
    }
}

