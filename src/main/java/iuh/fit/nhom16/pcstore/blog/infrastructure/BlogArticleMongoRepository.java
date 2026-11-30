package iuh.fit.nhom16.pcstore.blog.infrastructure;

import iuh.fit.nhom16.pcstore.blog.domain.BlogArticleDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface BlogArticleMongoRepository extends MongoRepository<BlogArticleDocument, String> {

    Optional<BlogArticleDocument> findBySlug(String slug);

    Optional<BlogArticleDocument> findBySlugAndPublishedTrue(String slug);

    boolean existsBySlug(String slug);

    boolean existsBySlugAndIdNot(String slug, String id);

    List<BlogArticleDocument> findByPublishedTrueOrderBySortOrderAscDateDesc();

    List<BlogArticleDocument> findAllByOrderBySortOrderAscDateDesc();

    long countByPublishedTrue();
}

