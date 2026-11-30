package iuh.fit.nhom16.pcstore.blog.web.dto;

import java.util.List;

public record BlogArticlePageResponse(
        List<BlogArticleDto> items,
        int page,
        int size,
        long totalElements,
        int totalPages,
        List<String> categories,
        String storageEngine,
        long totalPublished,
        long totalDrafts
) {
}

