package iuh.fit.nhom16.pcstore.blog.web.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.Instant;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record BlogArticleDto(
        String id,
        String slug,
        String title,
        String excerpt,
        String category,
        String imageCategory,
        int readMinutes,
        String date,
        String intro,
        String takeaway,
        boolean promotion,
        boolean published,
        int sortOrder,
        List<SectionDto> sections,
        List<String> relatedCategories,
        List<SourceDto> sources,
        ActionDto action,
        Instant updatedAt
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record SectionDto(
            String heading,
            List<String> paragraphs,
            List<String> bullets
    ) {
    }

    public record SourceDto(
            String name,
            String url
    ) {
    }

    public record ActionDto(
            String label,
            String to
    ) {
    }
}
