package iuh.fit.nhom16.pcstore.blog.domain;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Document(collection = "blog_articles")
public class BlogArticleDocument {

    @Id
    private String id;

    @Indexed(unique = true)
    private String slug;

    private String title;
    private String excerpt;

    @Indexed
    private String category;

    private String imageCategory;
    private int readMinutes = 4;
    private String date;
    private String intro;
    private String takeaway;
    private boolean promotion;

    @Indexed
    private boolean published = true;

    private int sortOrder;
    private List<ArticleSection> sections = new ArrayList<>();
    private List<String> relatedCategories = new ArrayList<>();
    private List<ArticleSource> sources = new ArrayList<>();
    private ArticleAction action;
    private Instant createdAt;
    private Instant updatedAt;

    public BlogArticleDocument() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSlug() {
        return slug;
    }

    public void setSlug(String slug) {
        this.slug = slug;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getExcerpt() {
        return excerpt;
    }

    public void setExcerpt(String excerpt) {
        this.excerpt = excerpt;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getImageCategory() {
        return imageCategory;
    }

    public void setImageCategory(String imageCategory) {
        this.imageCategory = imageCategory;
    }

    public int getReadMinutes() {
        return readMinutes;
    }

    public void setReadMinutes(int readMinutes) {
        this.readMinutes = readMinutes;
    }

    public String getDate() {
        return date;
    }

    public void setDate(String date) {
        this.date = date;
    }

    public String getIntro() {
        return intro;
    }

    public void setIntro(String intro) {
        this.intro = intro;
    }

    public String getTakeaway() {
        return takeaway;
    }

    public void setTakeaway(String takeaway) {
        this.takeaway = takeaway;
    }

    public boolean isPromotion() {
        return promotion;
    }

    public void setPromotion(boolean promotion) {
        this.promotion = promotion;
    }

    public boolean isPublished() {
        return published;
    }

    public void setPublished(boolean published) {
        this.published = published;
    }

    public int getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(int sortOrder) {
        this.sortOrder = sortOrder;
    }

    public List<ArticleSection> getSections() {
        return sections;
    }

    public void setSections(List<ArticleSection> sections) {
        this.sections = sections != null ? sections : new ArrayList<>();
    }

    public List<String> getRelatedCategories() {
        return relatedCategories;
    }

    public void setRelatedCategories(List<String> relatedCategories) {
        this.relatedCategories = relatedCategories != null ? relatedCategories : new ArrayList<>();
    }

    public List<ArticleSource> getSources() {
        return sources;
    }

    public void setSources(List<ArticleSource> sources) {
        this.sources = sources != null ? sources : new ArrayList<>();
    }

    public ArticleAction getAction() {
        return action;
    }

    public void setAction(ArticleAction action) {
        this.action = action;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public static class ArticleSection {
        private String heading;
        private List<String> paragraphs = new ArrayList<>();
        private List<String> bullets = new ArrayList<>();

        public ArticleSection() {
        }

        public ArticleSection(String heading, List<String> paragraphs, List<String> bullets) {
            this.heading = heading;
            this.paragraphs = paragraphs != null ? paragraphs : new ArrayList<>();
            this.bullets = bullets != null ? bullets : new ArrayList<>();
        }

        public String getHeading() {
            return heading;
        }

        public void setHeading(String heading) {
            this.heading = heading;
        }

        public List<String> getParagraphs() {
            return paragraphs;
        }

        public void setParagraphs(List<String> paragraphs) {
            this.paragraphs = paragraphs != null ? paragraphs : new ArrayList<>();
        }

        public List<String> getBullets() {
            return bullets;
        }

        public void setBullets(List<String> bullets) {
            this.bullets = bullets != null ? bullets : new ArrayList<>();
        }
    }

    public static class ArticleSource {
        private String name;
        private String url;

        public ArticleSource() {
        }

        public ArticleSource(String name, String url) {
            this.name = name;
            this.url = url;
        }

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getUrl() {
            return url;
        }

        public void setUrl(String url) {
            this.url = url;
        }
    }

    public static class ArticleAction {
        private String label;
        private String to;

        public ArticleAction() {
        }

        public ArticleAction(String label, String to) {
            this.label = label;
            this.to = to;
        }

        public String getLabel() {
            return label;
        }

        public void setLabel(String label) {
            this.label = label;
        }

        public String getTo() {
            return to;
        }

        public void setTo(String to) {
            this.to = to;
        }
    }
}

