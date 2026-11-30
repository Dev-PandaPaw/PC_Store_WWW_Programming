package iuh.fit.nhom16.pcstore.tracking.mongo;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Document(collection = "user_activity_logs")
public class UserActivityLogDocument {

    @Id
    private String id;

    @Indexed(unique = true, sparse = true)
    private String postgresLogId;

    @Indexed
    private String userId;

    @Indexed
    private String sessionId;

    @Indexed
    private String eventType;

    private String productId;

    @Indexed
    private String categorySlug;

    private Object metadata;

    @Indexed
    private Instant createdAt;

    public UserActivityLogDocument() {
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getPostgresLogId() {
        return postgresLogId;
    }

    public void setPostgresLogId(String postgresLogId) {
        this.postgresLogId = postgresLogId;
    }

    public String getUserId() {
        return userId;
    }

    public void setUserId(String userId) {
        this.userId = userId;
    }

    public String getSessionId() {
        return sessionId;
    }

    public void setSessionId(String sessionId) {
        this.sessionId = sessionId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getProductId() {
        return productId;
    }

    public void setProductId(String productId) {
        this.productId = productId;
    }

    public String getCategorySlug() {
        return categorySlug;
    }

    public void setCategorySlug(String categorySlug) {
        this.categorySlug = categorySlug;
    }

    public Object getMetadata() {
        return metadata;
    }

    public void setMetadata(Object metadata) {
        this.metadata = metadata;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }
}

