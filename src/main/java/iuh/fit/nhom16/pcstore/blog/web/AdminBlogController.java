package iuh.fit.nhom16.pcstore.blog.web;

import iuh.fit.nhom16.pcstore.blog.application.BlogService;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticleDto;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticlePageResponse;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticleUpsertRequest;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogPublishStatusRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/blog")
public class AdminBlogController {

    private final BlogService blogService;

    public AdminBlogController(BlogService blogService) {
        this.blogService = blogService;
    }

    @GetMapping("/articles")
    public BlogArticlePageResponse listAdminArticles(
            @RequestParam(name = "query", required = false) String query,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "published", required = false) Boolean published,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "12") int size) {
        return blogService.getAdminArticles(query, category, published, page, size);
    }

    @GetMapping("/articles/{slug}")
    public BlogArticleDto getAdminArticle(@PathVariable String slug) {
        return blogService.getAdminArticleBySlug(slug);
    }

    @PostMapping("/articles")
    @ResponseStatus(HttpStatus.CREATED)
    public BlogArticleDto createArticle(@Valid @RequestBody BlogArticleUpsertRequest request) {
        return blogService.createArticle(request);
    }

    @PutMapping("/articles/{slug}")
    public BlogArticleDto updateArticle(
            @PathVariable String slug,
            @Valid @RequestBody BlogArticleUpsertRequest request) {
        return blogService.updateArticle(slug, request);
    }

    @PatchMapping("/articles/{slug}/publish")
    public BlogArticleDto updatePublishStatus(
            @PathVariable String slug,
            @Valid @RequestBody BlogPublishStatusRequest request) {
        return blogService.updatePublishStatus(slug, request.published());
    }

    @DeleteMapping("/articles/{slug}")
    public ResponseEntity<Void> deleteArticle(@PathVariable String slug) {
        blogService.deleteArticle(slug);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/sync")
    public Map<String, Object> syncMissingSeedData() {
        return blogService.syncMissingSeedData();
    }

    @GetMapping("/mongo-status")
    public Map<String, Object> getMongoOverview() {
        return blogService.getMongoOverview();
    }
}

