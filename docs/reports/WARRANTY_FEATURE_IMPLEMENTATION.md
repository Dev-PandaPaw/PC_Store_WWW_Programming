# Tài liệu đặc tả nghiệp vụ, kiến trúc và cơ sở dữ liệu — Chức năng Bảo hành Sản phẩm

Tài liệu này tổng hợp toàn bộ quy định nghiệp vụ, cách vận hành backend/frontend, API, quy tắc bảo mật và cấu trúc cơ sở dữ liệu hiện hành của chức năng **Bảo hành & Hậu mãi (`Aftersales Care`)** trong dự án PixelCore PC Store (cập nhật sau migration `V30`).

---

## 1. Phạm vi và mục tiêu chức năng

Chức năng bảo hành hỗ trợ hai nhóm người dùng chính:
- **Khách hàng (`ROLE_CUSTOMER`):**
  - Xem thời hạn bảo hành sản phẩm trước khi mua trên trang chi tiết sản phẩm và trong email xác nhận đơn hàng.
  - Theo dõi hạn bảo hành điện tử cho từng sản phẩm thuộc các đơn hàng đã giao (`DELIVERED` hoặc `COMPLETED`) tại trang `/warranties` hoặc từ trang chi tiết đơn hàng `/orders`.
  - Tra cứu nhanh theo mã phiếu bảo hành (`BH-...`), mã đơn hàng đầy đủ (`PC-...`), hoặc mã đơn rút gọn trên giao diện (VD: `PC-8C21-F59E`).
  - Gửi yêu cầu bảo hành kèm số serial (tùy chọn), phân loại lỗi, mô tả tình trạng, hình thức tiếp nhận (`COURIER` hoặc `STORE_PICKUP`) và tối đa 5 ảnh minh họa.
  - Hủy phiếu bảo hành khi phiếu đang ở trạng thái mới gửi (`SUBMITTED`) và theo dõi timeline xử lý + nhận email thông báo tự động.
- **Quản trị viên (`ROLE_ADMIN`):**
  - Cấu hình thời hạn bảo hành theo sản phẩm tại `/admin/products` (tự động gợi ý theo danh mục).
  - Quản lý danh sách phiếu bảo hành tại `/admin/warranties`: lọc theo trạng thái, tìm kiếm theo mã phiếu, mã đơn (đầy đủ hoặc rút gọn), SKU, tên sản phẩm, SĐT, serial.
  - Xử lý chuyển trạng thái phiếu bảo hành theo quy trình từng bước có khóa phiên bản (`@Version`), cập nhật số serial thực tế, ghi chú nội bộ và kết quả kỹ thuật cho khách hàng.

---

## 2. Quy định chuẩn về thời hạn bảo hành

### 2.1. Thời hạn mặc định theo 14 danh mục sản phẩm

Quy định chuẩn được khai báo đồng bộ tại `CategoryWarrantyPolicy` (backend), `CATEGORY_WARRANTY_DEFAULTS` (frontend) và chuẩn hóa trên database tại migration `V30`:

| Thời hạn chuẩn | Danh mục (`categories.slug`) | Tên danh mục | Số SP trong DB hiện tại |
| :---: | :--- | :--- | :---: |
| **12 tháng** | `case` | Vỏ case | 5 |
| **24 tháng** | `mouse` | Chuột máy tính | 3 |
| **24 tháng** | `keyboard` | Bàn phím | 3 |
| **24 tháng** | `cooling` | Tản nhiệt | 5 |
| **24 tháng** | `pc-office` | PC văn phòng | 2 |
| **36 tháng** | `pc-gaming` | PC Gaming | 4 |
| **36 tháng** | `pc-workstation` | PC đồ họa | 2 |
| **36 tháng** | `cpu` | Bộ vi xử lý | 13 |
| **36 tháng** | `mainboard` | Bo mạch chủ | 7 |
| **36 tháng** | `vga` | Card đồ họa | 10 |
| **36 tháng** | `monitor` | Màn hình | 11 |
| **36 tháng** | `psu` | Nguồn máy tính | 7 |
| **36 tháng** | `storage` | Ổ cứng SSD | 10 |
| **60 tháng** | `ram` | Bộ nhớ RAM | 10 |

- **Fallback mặc định chung:** `24` tháng (`CategoryWarrantyPolicy.FALLBACK_WARRANTY_MONTHS` và `DEFAULT 24` ở cột `products.warranty_months`).
- **Quy tắc xử lý giá trị thiếu hoặc `0`:**
  - Khi Admin tạo mới/cập nhật sản phẩm mà bỏ trống `warrantyMonths` (hoặc gửi `<= 0`), `CatalogService` tự động điền chuẩn theo `category.slug`.
  - Khi khách đặt hàng (`OrderRepository.lockProduct`), nếu vì lý do dữ liệu cũ mà `product.getWarrantyMonths()` bị `null` hoặc `<= 0`, hệ thống tự quy đổi về chuẩn của danh mục (`CategoryWarrantyPolicy.resolveWarrantyMonths`) trước khi lưu snapshot vào đơn hàng.
  - Khi tạo email xác nhận đơn (`OrderEmailBuilder`), nếu `item.warrantyMonths() > 0` sẽ hiển thị `Bảo hành X tháng`, ngược lại hiển thị `Không áp dụng bảo hành`.

### 2.2. Nguyên tắc Snapshot bất biến theo từng chặng dữ liệu

Thời hạn bảo hành được **chụp ảnh cố định (snapshot)** qua các tầng để việc thay đổi cấu hình sản phẩm về sau không làm sai lệch cam kết với đơn hàng đã mua:

```
products.warranty_months (dữ liệu hiện hành theo SP/danh mục)
   └─► sales_quote_items.warranty_months (chốt giá & bảo hành lúc tạo quote)
         └─► sales_order_items.warranty_months (snapshot hợp đồng lúc đặt đơn)
               └─► sales_warranty_requests.warranty_months_snapshot + warranty_expires_at (snapshot khi tạo phiếu BH)
```

---

## 3. Cách tính thời điểm bắt đầu, ngày hết hạn và điều kiện hợp lệ

### 3.1. Điều kiện đơn hàng đủ điều kiện bảo hành
- Đơn hàng phải thuộc chính tài khoản khách hàng đang đăng nhập (`order.customerId().equals(actorId)`) và tài khoản đang `ACTIVE` với `ROLE_CUSTOMER`.
- Trạng thái đơn hàng phải là `DELIVERED` hoặc `COMPLETED` (`OrderStatus.DELIVERED || OrderStatus.COMPLETED`). Các đơn đang `PENDING_PAYMENT`, `PENDING_CONFIRMATION`, `CONFIRMED`, `PROCESSING`, `SHIPPING`, `CANCELLED`, `EXPIRED` không thể tạo phiếu bảo hành.

### 3.2. Thời điểm bắt đầu tính bảo hành (`warrantyStartAt`)
Hàm `WarrantyService.resolveWarrantyStartAt(Order order)` xác định mốc bắt đầu theo thứ tự ưu tiên:
1. **`sales_orders.delivered_at`** nếu khác `NULL` (được ghi tự động tại `OrderRepository.state(...)` khi đơn chuyển sang `DELIVERED`, hoặc khi chuyển thẳng `SHIPPING -> COMPLETED` mà `delivered_at` đang `NULL`).
2. **Lịch sử `sales_history` (fallback cho dữ liệu cũ/mock):** lấy `MIN(created_at)` của bản ghi có `to_status = 'DELIVERED'`, nếu không có thì lấy `MIN(created_at)` của `to_status = 'COMPLETED'`.
3. **Fallback cuối cùng:** `sales_orders.created_at`.

### 3.3. Cách tính ngày hết hạn làm tròn `23:59:59` (giờ Việt Nam)
Hàm `WarrantyService.computeWarrantyExpiresAt(Instant startAt, int warrantyMonths)` tính theo múi giờ **`Asia/Ho_Chi_Minh`** (`UTC+7`):

```java
ZonedDateTime.ofInstant(startAt, ZoneId.of("Asia/Ho_Chi_Minh"))
        .plusMonths(Math.max(0, warrantyMonths))
        .withHour(23)
        .withMinute(59)
        .withSecond(59)
        .withNano(0)
        .toInstant();
```

- **Ví dụ:** Đơn giao lúc `26/11/2026 15:55:53` (giờ VN) với chuột bảo hành `24 tháng` -> `warrantyExpiresAt = 26/11/2028 23:59:59` (giờ VN).
- **Trạng thái còn hạn (`warrantyActive`):**
  - `warrantyActive = line.warrantyMonths() > 0 && !now.isAfter(expiresAt)`
  - Từ `00:00:00` đến hết `23:59:59` ngày hết hạn theo giờ VN, khách vẫn được tính là còn hạn bảo hành; sang `00:00:00` ngày kế tiếp sẽ bị từ chối với mã lỗi `WARRANTY_EXPIRED` (`409 CONFLICT`).
- **Số ngày còn lại (`daysRemaining`):**
  - Nếu `warrantyActive = true`: `Math.max(0, ChronoUnit.DAYS.between(now, expiresAt))`
  - Nếu `warrantyActive = false`: `0`.

### 3.4. Quy tắc kiểm soát số lượng (`remainingWarrantyQuantity`)
Khách hàng có thể mua nhiều chiếc cùng 1 SKU trong một đơn (ví dụ `quantity = 2`) và gửi nhiều phiếu bảo hành riêng lẻ. Để tránh gửi trùng vượt quá số lượng đã mua:
- `openWarrantyQuantity` = tổng `quantity` của các phiếu thuộc cùng `(order_id, product_id)` có trạng thái đang mở (`WarrantyStatus.isOpenForQuantity()`):
  - **Các trạng thái giữ hạn mức (đang mở):** `SUBMITTED`, `APPROVED`, `RECEIVED`, `IN_PROGRESS`, `RESOLVED`.
  - **Các trạng thái giải phóng hạn mức (đã đóng):** `COMPLETED`, `REJECTED`, `CANCELLED`.
- `remainingWarrantyQuantity = Math.max(0, purchasedQuantity - openWarrantyQuantity)`.
- Khi tạo phiếu mới, nếu `req.quantity() > remainingWarrantyQuantity`, API trả `WARRANTY_QUANTITY_EXCEEDED` (`409 CONFLICT`).

---

## 4. Quy trình nghiệp vụ, phân loại và máy trạng thái

### 4.1. Sơ đồ chuyển trạng thái phiếu bảo hành (`WarrantyStatus`)

```mermaid
stateDiagram-v2
    [*] --> SUBMITTED : Khách hàng gửi phiếu
    SUBMITTED --> CANCELLED : Khách hàng hủy
    SUBMITTED --> APPROVED : Admin duyệt tiếp nhận
    SUBMITTED --> REJECTED : Admin từ chối
    APPROVED --> RECEIVED : Admin xác nhận đã nhận hàng
    APPROVED --> REJECTED : Admin từ chối
    RECEIVED --> IN_PROGRESS : Kỹ thuật kiểm tra / sửa chữa
    RECEIVED --> REJECTED : Admin từ chối
    IN_PROGRESS --> RESOLVED : Đã xử lý xong
    IN_PROGRESS --> REJECTED : Admin từ chối
    RESOLVED --> COMPLETED : Hoàn tất bàn giao
    CANCELLED --> [*]
    REJECTED --> [*]
    COMPLETED --> [*]
```

| Trạng thái | Nhãn tiếng Việt | Ai chuyển tới | Giữ hạn mức SL | Gửi email cho khách |
| :--- | :--- | :--- | :---: | :---: |
| `SUBMITTED` | Đã gửi yêu cầu | Khách hàng | Có | Có |
| `APPROVED` | Đã duyệt tiếp nhận | Admin | Có | Có |
| `RECEIVED` | Đã nhận sản phẩm | Admin | Có | Không |
| `IN_PROGRESS` | Đang kiểm tra / sửa chữa | Admin | Có | Không |
| `RESOLVED` | Đã xử lý xong | Admin | Có | Có |
| `COMPLETED` | Đã bàn giao hoàn tất (UI Admin: `Hoàn tất bàn giao`) | Admin | Không | Có |
| `REJECTED` | Từ chối bảo hành | Admin | Không | Có |
| `CANCELLED` | Khách hàng đã hủy (UI: `Đã hủy`) | Khách hàng | Không | Không |

### 4.2. Phân loại lỗi (`WarrantyIssueType`) và Hình thức tiếp nhận (`WarrantyServiceMethod`)

**Phân loại lỗi (`issue_type`):**
- `HARDWARE_DEFECT` — Lỗi phần cứng / hoạt động chập chờn
- `NO_POWER` — Không lên nguồn / không khởi động
- `DISPLAY_OR_NOISE` — Lỗi hiển thị / quá nhiệt / tiếng ồn bất thường
- `DOA_EXCHANGE` — Lỗi kỹ thuật ngay khi nhận hàng (DOA)
- `OTHER` — Lỗi kỹ thuật khác

**Hình thức tiếp nhận (`service_method`):**
- `COURIER` — Thu hồi / trả bảo hành qua đơn vị vận chuyển (**bắt buộc** nhập `returnAddress >= 5` ký tự).
- `STORE_PICKUP` — Mang trực tiếp đến showroom PixelCore (nếu khách bỏ trống `returnAddress`, backend mặc định lưu `"Nhận/trả trực tiếp tại Showroom PixelCore"`).

---

## 5. Ràng buộc dữ liệu, Upload ảnh & Bảo mật

### 5.1. Validation đầu vào
- **`CreateWarrantyRequest`:**
  - `orderId`, `productId`, `issueType`, `serviceMethod`: bắt buộc (`@NotNull`).
  - `quantity`: số nguyên `1..99` và `<= remainingWarrantyQuantity`.
  - `serialNumber`: tối đa `100` ký tự (tùy chọn).
  - `issueDescription`: bắt buộc, độ dài `10..2000` ký tự sau `.trim()`.
  - `contactName`: bắt buộc, `2..150` ký tự.
  - `contactPhone`: bắt buộc, chuẩn hóa qua `AuthService.normalizePhoneOrNull(...)` và bắt buộc hợp lệ theo `AuthService.isValidVnPhone(...)` (trả mã `INVALID_CONTACT_PHONE` nếu sai định dạng SĐT Việt Nam).
  - `returnAddress`: tối đa `500` ký tự; bắt buộc `>= 5` ký tự khi `serviceMethod = COURIER` (trả `RETURN_ADDRESS_REQUIRED` nếu thiếu).
  - `imageUrls`: tối đa `5` phần tử, mỗi phần tử tối đa `500` ký tự; chỉ chấp nhận đường dẫn bắt đầu bằng `/api/warranties/images/`, `https://`, hoặc `http://` (lọc trùng).
- **`AdminWarrantyTransitionRequest`:**
  - `version`: `@PositiveOrZero`, đối chiếu optimistic locking (`entity.getVersion() != req.version()` -> `409 VERSION_CONFLICT`).
  - `status`: `@NotNull`, kiểm tra chuyển trạng thái hợp lệ qua `WarrantyStatus.requireTransition(target, true)`.
  - `notes`: bắt buộc `2..1000` ký tự (ghi vào timeline `sales_warranty_events` và gửi trong email nếu thuộc mốc thông báo).
  - `serialNumber` (`<= 100`), `staffNotes` (`<= 1000`), `resolutionNotes` (`<= 1000`): tùy chọn.

### 5.2. Lưu trữ và kiểm tra ảnh minh họa (`WarrantyImageStorage`)
- **Thư mục lưu:** cấu hình qua `app.warranty.upload-dir` (mặc định `media/warranty`), được resolve & normalize chống path traversal (`!target.startsWith(uploadDir)`).
- **Kích thước:** tối đa `5 MB` / tệp (`WARRANTY_IMAGE_TOO_LARGE`).
- **Kiểm tra định dạng bằng magic bytes** (không tin `Content-Type` hay đuôi file từ client, chặn HTML/SVG XSS):
  - JPEG (`FF D8 FF`) -> `.jpg`
  - PNG (`89 50 4E 47`) -> `.png`
  - WEBP (`RIFF....WEBP`) -> `.webp`
- **Tên tệp & HTTP header khi trả ảnh:** sinh `UUID + ext`, regex tải ảnh `^[0-9a-f\-]{36}\.(jpg|png|webp)$`, trả header `X-Content-Type-Options: nosniff` và `Cache-Control: max-age=7 days, private`.

### 5.3. Phân quyền & CSRF (`SecurityConfig`)
- Tất cả endpoint `/api/warranties/**` yêu cầu `.authenticated()` trong `SecurityConfig`; controller dùng `OrderActorResolver.resolve(...)` và service gọi `actors.require(actorId, "CUSTOMER")` (kể cả `uploadImage`).
- Tất cả endpoint `/api/admin/warranties/**` yêu cầu `.hasRole("ADMIN")` trong `SecurityConfig` và service gọi `actors.require(actorId, "ADMIN")`.
- Các request ghi (`POST`, `PATCH`) đều được bảo vệ bằng CSRF cookie token (`CookieCsrfTokenRepository.withHttpOnlyFalse()`).

---

## 6. Thông báo Email bất đồng bộ (`WarrantyNotificationListener`)

- Được kích hoạt qua `ApplicationEventPublisher` trong `WarrantyService`, lắng nghe bằng `@Async` + `@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)` (nhờ `@EnableAsync` ở `OrderConfiguration`).
- **Email người nhận:** ưu tiên `order.email()`, fallback `users.email` theo `customerId`.
- **Các trạng thái gửi mail:** `SUBMITTED`, `APPROVED`, `RESOLVED`, `COMPLETED`, `REJECTED`.
- **Nội dung:** Tiêu đề `[PixelCore PC Store] Phiếu bảo hành #BH-... — <Trạng thái>`, bảng thông tin (mã phiếu, mã đơn, sản phẩm & SL, hình thức tiếp nhận, hạn bảo hành `dd/MM/yyyy (đến 23:59)`), ghi chú xử lý & kết quả kỹ thuật (được `OrderEmailBuilder.escapeHtml` chống HTML injection), cùng nút dẫn tới `${app.frontend.base-url}/warranties`.
- Nếu chưa cấu hình SMTP trên môi trường local/test/default, listener chỉ ghi log thông tin và không ném exception làm ảnh hưởng giao dịch chính.

---

## 7. Thiết kế Cơ sở dữ liệu (PostgreSQL / Supabase)

### 7.1. Sơ đồ quan hệ thực thể (ERD)

```mermaid
erDiagram
    users ||--o{ sales_orders : "customer_id"
    users ||--o{ sales_warranty_requests : "customer_id"
    users ||--o{ sales_history : "actor_id"
    users ||--o{ sales_warranty_events : "actor_id"

    categories ||--o{ products : "category_id"
    products ||--o{ sales_quote_items : "product_id"
    products ||--o{ sales_order_items : "product_id"
    products ||--o{ sales_warranty_requests : "product_id"

    sales_quotes ||--|{ sales_quote_items : "quote_id"
    sales_quotes ||--|| sales_orders : "quote_id"
    sales_orders ||--|{ sales_order_items : "order_id"
    sales_orders ||--o{ sales_history : "order_id"
    sales_orders ||--o{ sales_warranty_requests : "order_id"

    sales_warranty_requests ||--o{ sales_warranty_images : "warranty_request_id"
    sales_warranty_requests ||--o{ sales_warranty_events : "warranty_request_id"

    categories {
        uuid id PK
        varchar slug UK
        varchar name
    }

    products {
        uuid id PK
        uuid category_id FK
        varchar sku UK
        varchar slug UK
        varchar name
        smallint warranty_months
        varchar status
    }

    sales_orders {
        uuid id PK
        varchar code UK
        uuid customer_id FK
        uuid quote_id FK
        varchar status
        timestamptz created_at
        timestamptz delivered_at
        timestamptz updated_at
    }

    sales_order_items {
        uuid order_id PK, FK
        uuid product_id PK, FK
        varchar name
        varchar sku
        integer quantity
        integer warranty_months
    }

    sales_history {
        bigserial id PK
        uuid order_id FK
        varchar from_status
        varchar to_status
        uuid actor_id FK
        timestamptz created_at
    }

    sales_warranty_requests {
        uuid id PK
        varchar request_code UK
        uuid order_id FK
        uuid product_id FK
        uuid customer_id FK
        varchar order_code_snapshot
        varchar product_name_snapshot
        varchar product_sku_snapshot
        integer warranty_months_snapshot
        timestamptz warranty_expires_at
        integer quantity
        varchar serial_number
        varchar issue_type
        varchar issue_description
        varchar service_method
        varchar contact_name
        varchar contact_phone
        varchar return_address
        varchar status
        varchar staff_notes
        varchar resolution_notes
        bigint version
        timestamptz created_at
        timestamptz updated_at
    }

    sales_warranty_images {
        uuid id PK
        uuid warranty_request_id FK
        text image_url
        timestamptz created_at
    }

    sales_warranty_events {
        bigserial id PK
        uuid warranty_request_id FK
        varchar from_status
        varchar to_status
        uuid actor_id FK
        varchar notes
        timestamptz created_at
    }
```

### 7.2. Từ điển dữ liệu chi tiết từng bảng liên quan

#### A. Bảng `products` & `categories` (nguồn thời hạn bảo hành chuẩn)
- **`categories`**: lưu `id (UUID PK)`, `slug (VARCHAR UNIQUE NOT NULL)`, `name (VARCHAR NOT NULL)`. Dùng `slug` để tra cứu thời hạn mặc định `12/24/36/60` tháng.
- **`products`**:
  - `warranty_months (SMALLINT NOT NULL DEFAULT 24)`: số tháng bảo hành của sản phẩm (hiện đã chuẩn hóa toàn bộ `92` sản phẩm theo 14 danh mục ở `V30`).
  - `category_id (UUID NOT NULL REFERENCES categories(id))`.

#### B. Bảng `sales_orders`, `sales_order_items`, `sales_quote_items` & `sales_history` (nguồn đơn hàng & mốc thời gian)
- **`sales_orders`** (`RLS = true`):
  - `delivered_at (TIMESTAMPTZ, nullable)` — thêm ở `V30`: lưu mốc đơn được giao (`DELIVERED`), hoặc mốc hoàn tất (`COMPLETED`) nếu đơn đi thẳng `SHIPPING -> COMPLETED`. Là nguồn ưu tiên số 1 để tính `warrantyStartAt`.
  - `status (VARCHAR(30) NOT NULL)`: điều kiện mở bảo hành khi `status IN ('DELIVERED', 'COMPLETED')`.
  - `code (VARCHAR(50) NOT NULL UNIQUE)`: mã đầy đủ `PC-<32-hex>`, giao diện hiển thị rút gọn thành `PC-XXXX-YYYY` qua `shortOrderCode`.
- **`sales_order_items`** (`RLS = true`, `PK(order_id, product_id)`):
  - `warranty_months (INTEGER NOT NULL)`: snapshot số tháng bảo hành tại thời điểm đặt đơn.
  - `quantity (INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 99))`: trần số lượng có thể mở bảo hành.
- **`sales_quote_items`** (`PK(quote_id, product_id)`):
  - `warranty_months (INTEGER NOT NULL)`: snapshot tạm trong báo giá trước khi đặt đơn.
- **`sales_history`**:
  - `order_id`, `to_status`, `created_at (TIMESTAMPTZ)`: dùng làm fallback tính `warrantyStartAt` nếu `delivered_at` chưa có trên dữ liệu cũ hoặc test fixture.

#### C. Bảng `sales_warranty_requests` (tạo ở `V28`, `RLS = true`)

| Cột | Kiểu dữ liệu | Ràng buộc / Mặc định | Ý nghĩa |
| :--- | :--- | :--- | :--- |
| `id` | `UUID` | `PRIMARY KEY` | Khóa chính phiếu bảo hành |
| `request_code` | `VARCHAR(50)` | `NOT NULL UNIQUE` | Mã phiếu dạng `BH-XXXXXXXX` |
| `order_id` | `UUID` | `NOT NULL REFERENCES sales_orders(id)` | Tham chiếu đơn hàng |
| `product_id` | `UUID` | `NOT NULL REFERENCES products(id)` | Tham chiếu sản phẩm |
| `customer_id` | `UUID` | `NOT NULL REFERENCES users(id)` | Khách hàng sở hữu đơn & phiếu |
| `order_code_snapshot` | `VARCHAR(50)` | `NOT NULL` | Snapshot mã đơn lúc tạo phiếu |
| `product_name_snapshot` | `VARCHAR(255)` | `NOT NULL` | Snapshot tên sản phẩm |
| `product_sku_snapshot` | `VARCHAR(100)` | `NOT NULL` | Snapshot mã SKU |
| `warranty_months_snapshot` | `INTEGER` | `NOT NULL` | Snapshot số tháng bảo hành từ dòng đơn hàng |
| `warranty_expires_at` | `TIMESTAMPTZ` | `NOT NULL` | Mốc hết hạn (`23:59:59` giờ VN) |
| `quantity` | `INTEGER` | `NOT NULL CHECK (quantity BETWEEN 1 AND 99)` | Số lượng sản phẩm yêu cầu bảo hành |
| `serial_number` | `VARCHAR(100)` | `NULL` | Số serial / tem bảo hành |
| `issue_type` | `VARCHAR(40)` | `NOT NULL` | Mã enum `WarrantyIssueType` |
| `issue_description` | `VARCHAR(2000)` | `NOT NULL` | Mô tả chi tiết lỗi |
| `service_method` | `VARCHAR(30)` | `NOT NULL DEFAULT 'COURIER'` | `COURIER` hoặc `STORE_PICKUP` |
| `contact_name` | `VARCHAR(150)` | `NOT NULL` | Tên người liên hệ |
| `contact_phone` | `VARCHAR(20)` | `NOT NULL` | SĐT đã chuẩn hóa (`0...`) |
| `return_address` | `VARCHAR(500)` | `NULL` | Địa chỉ nhận/trả bảo hành |
| `status` | `VARCHAR(30)` | `NOT NULL DEFAULT 'SUBMITTED'` | Trạng thái enum `WarrantyStatus` |
| `staff_notes` | `VARCHAR(1000)` | `NULL` | Ghi chú nội bộ của nhân viên |
| `resolution_notes` | `VARCHAR(1000)` | `NULL` | Kết quả xử lý hiển thị cho khách hàng |
| `version` | `BIGINT` | `NOT NULL DEFAULT 0` | Optimistic lock chống cập nhật đè |
| `created_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT now()` | Thời điểm tạo phiếu |
| `updated_at` | `TIMESTAMPTZ` | `NOT NULL DEFAULT now()` | Thời điểm cập nhật gần nhất |

**Indexes trên `sales_warranty_requests`:**
- `idx_sales_warranty_customer (customer_id, created_at DESC)` — liệt kê phiếu của khách.
- `idx_sales_warranty_order_product (order_id, product_id)` — tổng hợp số lượng đang mở (`sumOpenQuantity`) và lookup theo đơn.
- `idx_sales_warranty_status (status, created_at DESC)` — lọc danh sách Admin theo trạng thái.
- `idx_sales_warranty_code (request_code)` — tra cứu theo mã phiếu `BH-...`.

#### D. Bảng `sales_warranty_images` & `sales_warranty_events` (tạo ở `V28`, `RLS = true`)
- **`sales_warranty_images`**: `id (UUID PK)`, `warranty_request_id (UUID NOT NULL REFERENCES sales_warranty_requests(id) ON DELETE CASCADE)`, `image_url (TEXT NOT NULL)`, `created_at (TIMESTAMPTZ NOT NULL DEFAULT now())`.
- **`sales_warranty_events`**: `id (BIGSERIAL PK)`, `warranty_request_id (UUID NOT NULL REFERENCES sales_warranty_requests(id) ON DELETE CASCADE)`, `from_status (VARCHAR(30))`, `to_status (VARCHAR(30) NOT NULL)`, `actor_id (UUID REFERENCES users(id))`, `notes (VARCHAR(1000) NOT NULL)`, `created_at (TIMESTAMPTZ NOT NULL DEFAULT now())`.

#### E. Lưu ý về Row Level Security (RLS) và bảng Legacy
- **RLS trên Supabase:** `V28` bật `ENABLE ROW LEVEL SECURITY` trên 3 bảng `sales_warranty_*` (giống `sales_orders` ở `V9`). Backend Spring Boot kết nối bằng role PostgreSQL có quyền chủ/bypass RLS, còn truy cập công khai qua PostgREST/Supabase anon key sẽ bị chặn mặc định.
- **Bảng legacy không sử dụng:** trong DB vẫn còn các bảng `warranty_requests` (khác schema cũ, `rls = false`), `warranty_request_images`, `warranty_request_events` (từ `V5`). Module bảo hành hiện hành chỉ làm việc với cụm bảng `sales_warranty_*` tương thích khóa `UUID` của `sales_orders`.

### 7.3. Lịch sử Flyway Migrations liên quan bảo hành
- `src/main/resources/db/orders/V9__checkout_orders.sql` — Tạo `sales_quotes`, `sales_quote_items`, `sales_orders`, `sales_order_items` (kèm cột `warranty_months`), `sales_history`.
- `src/main/resources/db/orders/V28__sales_warranty.sql` — Tạo `sales_warranty_requests`, `sales_warranty_images`, `sales_warranty_events`, các index và bật RLS.
- `src/main/resources/db/orders/V30__standardize_warranty_and_delivered_at.sql` — Thêm cột `sales_orders.delivered_at`, backfill `delivered_at` từ `sales_history`, chuẩn hóa toàn bộ `products.warranty_months` theo quy định 14 danh mục và đồng bộ lại `sales_order_items.warranty_months` + `sales_quote_items.warranty_months`.

---

## 8. API Endpoints & Cơ chế tra cứu

### 8.1. API cho Khách hàng (`/api/warranties`)
| Method & Path | Chức năng |
| :--- | :--- |
| `GET /api/warranties/eligible-items` | Liệt kê tối đa 100 đơn `DELIVERED`/`COMPLETED` gần nhất của khách cùng hạn bảo hành, `warrantyActive`, `daysRemaining`, `remainingWarrantyQuantity` |
| `GET /api/warranties/lookup?code=...` | Tra cứu theo mã phiếu (`BH-...`), mã đơn đầy đủ (`PC-...`), hoặc mã đơn rút gọn (`PC-XXXX-YYYY`) thuộc khách hàng hiện tại |
| `GET /api/warranties/requests` | Danh sách phiếu bảo hành của khách hàng (`ORDER BY created_at DESC`) |
| `GET /api/warranties/requests/{id}` | Chi tiết một phiếu bảo hành kèm ảnh minh họa và timeline sự kiện |
| `POST /api/warranties/requests` | Tạo phiếu bảo hành mới (`201 Created`) |
| `POST /api/warranties/requests/{id}/cancel` | Hủy phiếu đang ở trạng thái `SUBMITTED` |
| `POST /api/warranties/images` | Upload ảnh minh họa JPG/PNG/WEBP (`<= 5 MB`), trả `{ "url": "/api/warranties/images/<uuid>.<ext>" }` |
| `GET /api/warranties/images/{filename}` | Trả ảnh đã tải lên (yêu cầu đăng nhập) |

### 8.2. API cho Admin (`/api/admin/warranties`)
| Method & Path | Chức năng |
| :--- | :--- |
| `GET /api/admin/warranties?query=&status=&page=0` | Phân trang 20 phiếu/trang (`ADMIN_PAGE_SIZE = 20`), lọc trạng thái, tìm theo mã phiếu, mã đơn đầy đủ hoặc rút gọn `PC-XXXX-YYYY`, tên/SKU sản phẩm, tên/SĐT khách, serial |
| `GET /api/admin/warranties/{id}` | Xem chi tiết đầy đủ phiếu bảo hành (bao gồm `staffNotes`, ảnh, timeline) |
| `PATCH /api/admin/warranties/{id}/status` | Chuyển trạng thái theo `WarrantyStatus.requireTransition(..., true)` kèm kiểm tra `version` |

---

## 9. Bản đồ mã nguồn & Kiểm thử

- **Backend:**
  - `src/main/java/iuh/fit/nhom16/pcstore/aftersales/domain/`: `WarrantyStatus.java`, `WarrantyIssueType.java`, `WarrantyServiceMethod.java`, `WarrantyEntities.java`
  - `src/main/java/iuh/fit/nhom16/pcstore/aftersales/infrastructure/`: `WarrantyRequestRepository.java`, `WarrantyImageRepository.java`, `WarrantyEventRepository.java`
  - `src/main/java/iuh/fit/nhom16/pcstore/aftersales/application/`: `WarrantyService.java`, `WarrantyImageStorage.java`, `WarrantyNotification.java`, `WarrantyNotificationListener.java`
  - `src/main/java/iuh/fit/nhom16/pcstore/aftersales/web/`: `WarrantyController.java`, `AdminWarrantyController.java`, `dto/WarrantyDtos.java`
  - `src/main/java/iuh/fit/nhom16/pcstore/catalog/`: `domain/CategoryWarrantyPolicy.java`, `domain/Product.java`, `application/CatalogService.java`, `infrastructure/persistence/StorefrontDataRepository.java`
  - `src/main/java/iuh/fit/nhom16/pcstore/sales/`: `repository/CheckoutEntities.java`, `repository/OrderRepository.java`, `dto/OrderDtos.java`, `service/OrderEmailBuilder.java`
- **Frontend:**
  - `frontend/src/pages/WarrantiesPage.jsx` — Trang bảo hành khách hàng (`/warranties`)
  - `frontend/src/pages/AdminWarrantiesPage.jsx` — Trang xử lý bảo hành Admin (`/admin/warranties`)
  - `frontend/src/pages/AdminProductsPage.jsx` — Form tạo/sửa sản phẩm tự gợi ý bảo hành theo danh mục (`/admin/products`)
  - `frontend/src/pages/ProductDetailPage.jsx` — Hiển thị thời hạn bảo hành chính hãng trên trang sản phẩm
  - `frontend/src/pages/OrdersPage.jsx` & `frontend/src/pages/ProfilePage.jsx` — Hiển thị thời điểm giao hàng, hạn bảo hành từng món và nút điều hướng sang `/warranties`
  - `frontend/src/services/warranties.js` & `frontend/src/styles/warranties.css`
- **Unit Test:**
  - `src/test/java/iuh/fit/nhom16/pcstore/aftersales/WarrantyServiceTest.java`: kiểm thử luồng tạo phiếu, chặn vượt số lượng, tra cứu mã đầy đủ & mã rút gọn `PC-8C21-F59E`, ưu tiên `deliveredAt`, làm tròn hạn bảo hành `23:59:59` giờ VN, quy trình chuyển trạng thái Admin + optimistic locking, chuẩn `CategoryWarrantyPolicy` 14 danh mục, kiểm tra magic bytes upload ảnh và gửi email không ném lỗi khi SMTP lỗi.
