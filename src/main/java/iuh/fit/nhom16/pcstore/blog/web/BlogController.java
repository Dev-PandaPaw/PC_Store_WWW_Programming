package iuh.fit.nhom16.pcstore.blog.web;

import iuh.fit.nhom16.pcstore.blog.application.BlogService;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticleDto;
import iuh.fit.nhom16.pcstore.blog.web.dto.BlogArticlePageResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/blog")
public class BlogController {

    private final BlogService blogService;

    public BlogController(BlogService blogService) {
        this.blogService = blogService;
    }

    @GetMapping("/articles")
    public BlogArticlePageResponse listPublishedArticles(
            @RequestParam(name = "q", required = false) String query,
            @RequestParam(name = "category", required = false) String category,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "20") int size) {
        return blogService.searchPublishedArticles(query, category, page, size);
    }

    @GetMapping("/articles/{slug}")
    public BlogArticleDto getPublishedArticle(@PathVariable String slug) {
        return blogService.getPublishedArticleBySlug(slug);
    }
}

