package iuh.fit.nhom16.pcstore.blog.web.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record BlogArticleUpsertRequest(
        @Size(max = 200, message = "Slug tối đa 200 ký tự.")
        String slug,

        @NotBlank(message = "Tiêu đề bài viết không được để trống.")
        @Size(max = 250, message = "Tiêu đề tối đa 250 ký tự.")
        String title,

        @NotBlank(message = "Mô tả ngắn không được để trống.")
        @Size(max = 500, message = "Mô tả ngắn tối đa 500 ký tự.")
        String excerpt,

        @NotBlank(message = "Chủ đề bài viết không được để trống.")
        @Size(max = 100, message = "Chủ đề tối đa 100 ký tự.")
        String category,

        @Size(max = 80, message = "Nhóm ảnh bìa tối đa 80 ký tự.")
        String imageCategory,

        @Min(value = 1, message = "Thời lượng đọc tối thiểu 1 phút.")
        @Max(value = 60, message = "Thời lượng đọc tối đa 60 phút.")
        Integer readMinutes,

        @Size(max = 20, message = "Ngày xuất bản không hợp lệ.")
        String date,

        @NotBlank(message = "Đoạn mở đầu không được để trống.")
        @Size(max = 2000, message = "Đoạn mở đầu tối đa 2000 ký tự.")
        String intro,

        @Size(max = 500, message = "Điểm nhấn cốt lõi tối đa 500 ký tự.")
        String takeaway,

        Boolean promotion,
        Boolean published,
        Integer sortOrder,

        @Valid
        List<SectionInput> sections,

        List<String> relatedCategories,

        @Valid
        List<SourceInput> sources,

        @Valid
        ActionInput action
) {
    public record SectionInput(
            @NotBlank(message = "Tiêu đề mục nội dung không được để trống.")
            @Size(max = 200, message = "Tiêu đề mục tối đa 200 ký tự.")
            String heading,
            List<String> paragraphs,
            List<String> bullets
    ) {
    }

    public record SourceInput(
            @NotBlank(message = "Tên nguồn tham khảo không được để trống.")
            String name,
            @NotBlank(message = "Đường dẫn nguồn tham khảo không được để trống.")
            String url
    ) {
    }

    public record ActionInput(
            String label,
            String to
    ) {
    }
}

