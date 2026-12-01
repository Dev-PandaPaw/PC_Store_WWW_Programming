package iuh.fit.nhom16.pcstore.aftersales.domain;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

public final class WarrantyEntities {
    private WarrantyEntities() { }

    @Entity(name = "WarrantyRequest")
    @Table(name = "sales_warranty_requests")
    public static class WarrantyRequestEntity {
        @Id
        private UUID id;

        @Column(name = "request_code", nullable = false, unique = true, length = 50)
        private String requestCode;

        @Column(name = "order_id", nullable = false)
        private UUID orderId;

        @Column(name = "product_id", nullable = false)
        private UUID productId;

        @Column(name = "customer_id", nullable = false)
        private UUID customerId;

        @Column(name = "order_code_snapshot", nullable = false, length = 50)
        private String orderCodeSnapshot;

        @Column(name = "product_name_snapshot", nullable = false, length = 255)
        private String productNameSnapshot;

        @Column(name = "product_sku_snapshot", nullable = false, length = 100)
        private String productSkuSnapshot;

        @Column(name = "warranty_months_snapshot", nullable = false)
        private int warrantyMonthsSnapshot;

        @Column(name = "warranty_expires_at", nullable = false)
        private Instant warrantyExpiresAt;

        @Column(nullable = false)
        private int quantity;

        @Column(name = "serial_number", length = 100)
        private String serialNumber;

        @Enumerated(EnumType.STRING)
        @Column(name = "issue_type", nullable = false, length = 40)
        private WarrantyIssueType issueType;

        @Column(name = "issue_description", nullable = false, length = 2000)
        private String issueDescription;

        @Enumerated(EnumType.STRING)
        @Column(name = "service_method", nullable = false, length = 30)
        private WarrantyServiceMethod serviceMethod = WarrantyServiceMethod.COURIER;

        @Column(name = "contact_name", nullable = false, length = 150)
        private String contactName;

        @Column(name = "contact_phone", nullable = false, length = 20)
        private String contactPhone;

        @Column(name = "return_address", length = 500)
        private String returnAddress;

        @Enumerated(EnumType.STRING)
        @Column(nullable = false, length = 30)
        private WarrantyStatus status = WarrantyStatus.SUBMITTED;

        @Column(name = "staff_notes", length = 1000)
        private String staffNotes;

        @Column(name = "resolution_notes", length = 1000)
        private String resolutionNotes;

        @Version
        @Column(nullable = false)
        private long version;

        @Column(name = "created_at", nullable = false, updatable = false)
        private Instant createdAt;

        @Column(name = "updated_at", nullable = false)
        private Instant updatedAt;

        public WarrantyRequestEntity() { }

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public String getRequestCode() { return requestCode; }
        public void setRequestCode(String requestCode) { this.requestCode = requestCode; }
        public UUID getOrderId() { return orderId; }
        public void setOrderId(UUID orderId) { this.orderId = orderId; }
        public UUID getProductId() { return productId; }
        public void setProductId(UUID productId) { this.productId = productId; }
        public UUID getCustomerId() { return customerId; }
        public void setCustomerId(UUID customerId) { this.customerId = customerId; }
        public String getOrderCodeSnapshot() { return orderCodeSnapshot; }
        public void setOrderCodeSnapshot(String orderCodeSnapshot) { this.orderCodeSnapshot = orderCodeSnapshot; }
        public String getProductNameSnapshot() { return productNameSnapshot; }
        public void setProductNameSnapshot(String productNameSnapshot) { this.productNameSnapshot = productNameSnapshot; }
        public String getProductSkuSnapshot() { return productSkuSnapshot; }
        public void setProductSkuSnapshot(String productSkuSnapshot) { this.productSkuSnapshot = productSkuSnapshot; }
        public int getWarrantyMonthsSnapshot() { return warrantyMonthsSnapshot; }
        public void setWarrantyMonthsSnapshot(int warrantyMonthsSnapshot) { this.warrantyMonthsSnapshot = warrantyMonthsSnapshot; }
        public Instant getWarrantyExpiresAt() { return warrantyExpiresAt; }
        public void setWarrantyExpiresAt(Instant warrantyExpiresAt) { this.warrantyExpiresAt = warrantyExpiresAt; }
        public int getQuantity() { return quantity; }
        public void setQuantity(int quantity) { this.quantity = quantity; }
        public String getSerialNumber() { return serialNumber; }
        public void setSerialNumber(String serialNumber) { this.serialNumber = serialNumber; }
        public WarrantyIssueType getIssueType() { return issueType; }
        public void setIssueType(WarrantyIssueType issueType) { this.issueType = issueType; }
        public String getIssueDescription() { return issueDescription; }
        public void setIssueDescription(String issueDescription) { this.issueDescription = issueDescription; }
        public WarrantyServiceMethod getServiceMethod() { return serviceMethod; }
        public void setServiceMethod(WarrantyServiceMethod serviceMethod) { this.serviceMethod = serviceMethod; }
        public String getContactName() { return contactName; }
        public void setContactName(String contactName) { this.contactName = contactName; }
        public String getContactPhone() { return contactPhone; }
        public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }
        public String getReturnAddress() { return returnAddress; }
        public void setReturnAddress(String returnAddress) { this.returnAddress = returnAddress; }
        public WarrantyStatus getStatus() { return status; }
        public void setStatus(WarrantyStatus status) { this.status = status; }
        public String getStaffNotes() { return staffNotes; }
        public void setStaffNotes(String staffNotes) { this.staffNotes = staffNotes; }
        public String getResolutionNotes() { return resolutionNotes; }
        public void setResolutionNotes(String resolutionNotes) { this.resolutionNotes = resolutionNotes; }
        public long getVersion() { return version; }
        public void setVersion(long version) { this.version = version; }
        public Instant getCreatedAt() { return createdAt; }
        public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
        public Instant getUpdatedAt() { return updatedAt; }
        public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
    }

    @Entity(name = "WarrantyImage")
    @Table(name = "sales_warranty_images")
    public static class WarrantyImageEntity {
        @Id
        private UUID id;

        @Column(name = "warranty_request_id", nullable = false)
        private UUID warrantyRequestId;

        @Column(name = "image_url", nullable = false, columnDefinition = "text")
        private String imageUrl;

        @Column(name = "created_at", nullable = false, updatable = false)
        private Instant createdAt;

        public WarrantyImageEntity() { }

        public UUID getId() { return id; }
        public void setId(UUID id) { this.id = id; }
        public UUID getWarrantyRequestId() { return warrantyRequestId; }
        public void setWarrantyRequestId(UUID warrantyRequestId) { this.warrantyRequestId = warrantyRequestId; }
        public String getImageUrl() { return imageUrl; }
        public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
        public Instant getCreatedAt() { return createdAt; }
        public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    }

    @Entity(name = "WarrantyEvent")
    @Table(name = "sales_warranty_events")
    public static class WarrantyEventEntity {
        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        private Long id;

        @Column(name = "warranty_request_id", nullable = false)
        private UUID warrantyRequestId;

        @Column(name = "from_status", length = 30)
        private String fromStatus;

        @Column(name = "to_status", nullable = false, length = 30)
        private String toStatus;

        @Column(name = "actor_id")
        private UUID actorId;

        @Column(nullable = false, length = 1000)
        private String notes;

        @Column(name = "created_at", nullable = false, updatable = false)
        private Instant createdAt;

        public WarrantyEventEntity() { }

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public UUID getWarrantyRequestId() { return warrantyRequestId; }
        public void setWarrantyRequestId(UUID warrantyRequestId) { this.warrantyRequestId = warrantyRequestId; }
        public String getFromStatus() { return fromStatus; }
        public void setFromStatus(String fromStatus) { this.fromStatus = fromStatus; }
        public String getToStatus() { return toStatus; }
        public void setToStatus(String toStatus) { this.toStatus = toStatus; }
        public UUID getActorId() { return actorId; }
        public void setActorId(UUID actorId) { this.actorId = actorId; }
        public String getNotes() { return notes; }
        public void setNotes(String notes) { this.notes = notes; }
        public Instant getCreatedAt() { return createdAt; }
        public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    }
}
