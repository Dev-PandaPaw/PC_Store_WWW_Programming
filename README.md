# PixelCore PC Store

Hệ thống thương mại điện tử bán PC, linh kiện máy tính và tư vấn cấu hình thông minh — xây dựng với **Spring Boot 4 (Java 21)**, **React 19 (Vite)**, **PostgreSQL + pgvector**, **MongoDB**, **Spring AI (Google Gemini)** và tích hợp thanh toán **VNPay Sandbox**.

---

## Mục lục

- [Tổng quan dự án](#tổng-quan-dự-án)
- [Tính năng nổi bật](#tính-năng-nổi-bật)
- [Công nghệ sử dụng](#công-nghệ-sử-dụng)
- [Kiến trúc module Backend](#kiến-trúc-module-backend)
- [Cấu trúc thư mục](#cấu-trúc-thư-mục)
- [Hướng dẫn chạy cục bộ](#hướng-dẫn-chạy-cục-bộ)
- [Nhóm API chính & Tài liệu OpenAPI](#nhóm-api-chính--tài-liệu-openapi)
- [Kiểm thử (Unit Test & Postman)](#kiểm-thử-unit-test--postman)
- [Cộng tác & Thành viên](#cộng-tác--thành-viên)

---

## Tổng quan dự án

**PixelCore PC Store** (`iuh.fit.nhom16.pcstore`) là đồ án môn *Lập trình WWW (Java)* mô phỏng hoàn chỉnh một nền tảng bán máy tính lắp sẵn và linh kiện PC trực tuyến:

- **Storefront hiện đại:** Duyệt danh mục PC Gaming, Workstation, Văn phòng và linh kiện rời (CPU, Mainboard, VGA, RAM, SSD, Tản nhiệt, Case, PSU, Màn hình, Bàn phím, Chuột).
- **Trải nghiệm Build PC & AI:** Kết hợp phòng dựng máy **Build PC 3D (Three.js)** kiểm tra tương thích phần cứng (socket, RAM, nguồn, kích thước case/tản/GPU) cùng **Trợ lý AI (Spring AI + Google Gemini)** và **tìm kiếm/gợi ý ngữ nghĩa (`pgvector`)**.
- **Luồng mua hàng & hậu mãi khép kín:** Giỏ hàng bền vững (hỗ trợ cả sản phẩm lẻ và bộ Custom PC), đặt hàng chọn lọc, lưu bản nháp đơn hàng, áp mã giảm giá, thanh toán **COD / VNPay Sandbox** (hỗ trợ tiếp tục thanh toán nếu bị gián đoạn), xác thực tài khoản & thao tác nhạy cảm bằng **Email OTP**, quản lý sổ địa chỉ và quy trình **bảo hành điện tử**.

---

## Tính năng nổi bật

### Dành cho Khách vãng lai & Khách hàng (`Customer`)
- **Xác thực & Quản lý tài khoản:** Đăng ký xác thực Email OTP, đăng nhập theo Session cookie kèm bảo vệ CSRF (`XSRF-TOKEN`), quên mật khẩu qua OTP, đổi mật khẩu xác thực OTP (kết thúc phiên cũ), cập nhật hồ sơ và **Sổ địa chỉ giao hàng CRUD** có địa chỉ mặc định.
- **Tìm kiếm & Gợi ý sản phẩm:**
  - Tách biệt **Tìm kiếm từ khóa** và **Tìm kiếm thông minh bằng AI**.
  - **Gợi ý sản phẩm tương tự** và **Gợi ý cá nhân hóa** theo lịch sử tương tác tài khoản (dựa trên User Tracking + `pgvector`).
- **Tư vấn cấu hình AI & Build PC 3D:**
  - Chatbot AI tư vấn cấu hình theo nhu cầu/ngân sách, tư vấn nâng cấp phần cứng theo ảnh/tệp đính kèm và tra cứu cấu hình chơi game.
  - Showroom **Build PC 3D** trực quan cho phép chọn linh kiện từng khe và cảnh báo xung đột tương thích.
- **Giỏ hàng & Thanh toán (`Checkout`):**
  - Tự động gộp giỏ hàng khách vãng lai sau khi đăng nhập (`cart_merge_receipts`) và chống cộng trùng khi retry (`Idempotency-Key` / `cart_add_operations`).
  - Cho phép chọn mua một phần giỏ hàng, chỉnh số lượng trực tiếp, lưu bản nháp báo giá (**Đơn đã lưu**) và tự động chọn/nhập **Voucher**.
  - Thanh toán **COD** hoặc **VNPay Sandbox**; cho phép bấm **Tiếp tục thanh toán** ngay tại trang *Đơn hàng của tôi* hoặc *Thanh toán* nếu giao dịch trước bị gián đoạn/thất bại trong hạn 30 phút.
  - Gửi email HTML xác nhận đơn hàng & thanh toán.
- **Bảo hành & Góc kiến thức:**
  - Tra cứu sản phẩm đủ điều kiện bảo hành theo đơn đã giao, gửi yêu cầu kèm tối đa 5 ảnh minh chứng và theo dõi lịch sử xử lý.
  - Đọc và tìm kiếm bài viết công nghệ từ **Blog CMS (MongoDB)**.

### Dành cho Quản trị viên (`Admin` / `Staff`)
- **Quản lý sản phẩm & Tồn kho:** Thêm/sửa/ngừng bán sản phẩm, đồng bộ storefront và cập nhật giữ hàng/tồn kho.
- **Quản lý đơn hàng & Mã giảm giá:** Theo dõi danh sách đơn hàng, chuyển trạng thái (`PENDING_CONFIRMATION -> CONFIRMED -> PROCESSING -> SHIPPING -> DELIVERED -> COMPLETED`), hủy đơn và tạo/quản lý Voucher.
- **Quản lý Bảo hành:** Tiếp nhận, duyệt, cập nhật tiến độ xử lý và gửi thông báo qua email cho khách hàng.
- **Quản lý Người dùng & Blog CMS:** Tra cứu, phân quyền/khóa tài khoản; CRUD bài viết Blog trực tiếp trên MongoDB (có fallback PostgreSQL khi đọc public).
- **Quản trị Vector AI:** Kiểm tra danh sách vector embedding trong `product_semantic_vectors` và kích hoạt đồng bộ lại chỉ mục.

---

## Công nghệ sử dụng

| Lớp | Công nghệ chính |
|---|---|
| **Backend** | Java 21, Spring Boot `4.1.2`, Spring WebMVC, Spring Security, Spring Data JPA (Hibernate), Spring Data MongoDB, Spring Mail, SpringDoc OpenAPI (`3.2.0`), Lombok |
| **AI & Vector Search** | Spring AI `2.0.2`, Google GenAI Chat & Embedding (`gemini-embedding-001`, 768 chiều), `pgvector` (HNSW cosine index) |
| **Cơ sở dữ liệu** | PostgreSQL 16 (`pgvector/pgvector:pg16`, quản lý schema bằng **Flyway**), MongoDB (collection `blog_articles`, `user_activity_logs`) |
| **Frontend** | React `19`, Vite `6`, React Router `7`, Tailwind CSS `v4`, Three.js, Axios, Lucide React |
| **Thanh toán & Mail** | VNPay Sandbox (HMAC-SHA512), Mailpit (dev SMTP) / Gmail SMTP |
| **Kiểm thử** | JUnit 5, Mockito, H2 (test), Node built-in test runner (`node --test`), Postman Collection v2.1 / Newman CLI |

---

## Kiến trúc module Backend

Base package: `iuh.fit.nhom16.pcstore`

| Module / Package | Trách nhiệm chính |
|---|---|
| `identity` | Người dùng, phân quyền (`ROLE_CUSTOMER`, `ROLE_STAFF`, `ROLE_ADMIN`), phiên đăng nhập, xác thực OTP, sổ địa chỉ giao hàng |
| `catalog` | Danh mục, sản phẩm, thông số kỹ thuật (`product_specs`, `product_component_specs`), storefront API, tìm kiếm từ khóa/AI và Showroom 3D |
| `cart` | Giỏ hàng bền vững theo user & guest session, hỗ trợ gói Custom PC (`custom_pc_packs`), idempotency khi thêm/gộp giỏ |
| `sales` | Báo giá (`sales_quotes`), bản nháp checkout, đặt hàng (`sales_orders`), giữ/nhả tồn kho, voucher, lịch sử đơn và job tự hủy đơn quá hạn |
| `payment` | Tạo URL thanh toán VNPay Sandbox, xác minh chữ ký HMAC-SHA512 ở callback và lưu nhật ký `sales_payment_attempts` / `sales_payment_events` |
| `aftersales` | Yêu cầu bảo hành (`sales_warranty_requests`), tải/lưu ảnh chứng minh, timeline sự kiện xử lý và thông báo email |
| `advisory` | Tư vấn cấu hình PC theo catalog & workload (`KnowledgeRetriever`, `BuildOptimizer`, `BuildRules`, `BuildCompatibility`), phù hợp sản phẩm, gợi ý ngữ nghĩa & cá nhân hóa |
| `ai` | `AiGateway` điều phối gọi Google Gemini kèm rate limit, chuỗi fallback model theo tầng và `ProductVectorStore` |
| `blog` | Blog CMS lưu trên MongoDB (`blog_articles`) kèm cơ chế seed/fallback đọc từ PostgreSQL (`storefront_articles`) |
| `tracking` | Ghi nhận sự kiện hành vi người dùng (`user_activity_logs`) trên PostgreSQL và đồng bộ sang MongoDB để phục vụ gợi ý |
| `configuration` | Cấu hình Spring Security, CORS, CSRF cookie (`XSRF-TOKEN`) và các cấu hình dùng chung |

---

## Cấu trúc thư mục

```text
PC_Store_WWW_Programming/
├── src/
│   ├── main/
│   │   ├── java/iuh/fit/nhom16/pcstore/   # Mã nguồn Backend theo 11 module nghiệp vụ
│   │   └── resources/
│   │       ├── application*.yml           # Cấu hình Spring Boot & profile (local, semantic)
│   │       └── db/                        # Flyway migrations (migration/, orders/, recommendations/, order-demo/)
│   └── test/                              # Unit tests & Integration tests (JUnit / Mockito / Postgres)
├── frontend/
│   ├── src/
│   │   ├── components/                    # Header, Layout, AccountLayout, Cart, Recommendations...
│   │   ├── contexts/                      # AuthContext, CartContext
│   │   ├── pages/                         # Các trang Storefront, Checkout, VNPay, Account, Build 3D, Admin
│   │   ├── services/                      # Giao tiếp Axios API (/api/...)
│   │   ├── styles/                        # CSS từng phân hệ
│   │   └── utils/                         # Logic xử lý giỏ hàng, checkout, địa chỉ, phân quyền, 3D...
│   ├── scripts/                           # Unit tests frontend chạy bằng node --test
│   └── vite.config.js                     # Vite dev server (cổng 5173, proxy /api -> 8080)
├── ops/
│   └── docker-compose.yml                 # PostgreSQL 16 (pgvector) & Mailpit local
├── knowledge/                             # Cơ sở tri thức workload, luật tương thích & hướng dẫn build PC
├── postman/                               # Bộ Postman Collection (86 requests), Environment, OpenAPI specs & Test Report
├── scripts/                               # Script hỗ trợ kiểm tra AI/Vector và chuẩn bị dữ liệu catalog
├── .env.example                           # Mẫu biến môi trường cho Backend
├── CONTRIBUTING.md                        # Quy ước nhánh, commit và ranh giới module
└── pom.xml                                # Cấu hình Maven & thư viện Spring Boot 4 / Spring AI
```

---

## Hướng dẫn chạy cục bộ

### 1. Yêu cầu môi trường
- **Java JDK 21**
- **Node.js 20+** (kèm `npm`)
- **Docker Desktop** (để chạy PostgreSQL + pgvector và Mailpit nhanh gọn) và **MongoDB** (local `mongodb://localhost:27017/pixelcore` hoặc MongoDB Atlas URI)
- *(Tùy chọn cho tính năng AI / Embedding)* **Google Gemini API Key**

### 2. Cấu hình biến môi trường
Sao chép file mẫu `.env.example` thành `.env` tại thư mục gốc và điền các giá trị phù hợp:

```powershell
Copy-Item .env.example .env
```

Các biến quan trọng trong `.env`:
- **PostgreSQL:** `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (mặc định khớp `ops/docker-compose.yml`: `jdbc:postgresql://localhost:5432/pc_store`, user/pass `postgres`).
- **MongoDB:** `MONGODB_URI`, `MONGODB_SEED_ON_STARTUP=true`.
- **Mail (OTP & Email xác nhận):** dùng Mailpit local (`MAIL_HOST=localhost`, `MAIL_PORT=1025`) hoặc SMTP thật.
- **Google Gemini AI:** `GEMINI_API_KEY`, `GEMINI_MODEL`, `GEMINI_EMBEDDING_MODEL=gemini-embedding-001`.
  - Nếu chạy trên PostgreSQL không cài `pgvector`, có thể đặt `RECOMMENDATION_PROFILE=memory` (mặc định là `semantic` dùng `pgvector`).

### 3. Khởi động dịch vụ nền bằng Docker
```powershell
docker compose -f ops/docker-compose.yml up -d
```
- PostgreSQL + pgvector chạy ở cổng **`5432`**
- Mailpit SMTP chạy ở **`1025`**, giao diện xem email local tại **`http://localhost:8025`**

### 4. Khởi động Backend (Spring Boot)
Tại thư mục gốc dự án:

- **Windows (PowerShell / CMD):**
  ```powershell
  .\mvnw.cmd spring-boot:run
  ```
- **Linux / macOS:**
  ```bash
  ./mvnw spring-boot:run
  ```

Sau khi khởi động thành công (cổng `8080`):
- Health check: `http://localhost:8080/actuator/health`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

### 5. Khởi động Frontend (React + Vite)
Mở terminal mới:

```bash
cd frontend
npm install
npm run dev
```

Truy cập ứng dụng tại **`http://localhost:5173`** (`vite.config.js` tự động proxy các request `/api` về `http://localhost:8080`).

---

## Nhóm API chính & Tài liệu OpenAPI

| Nhóm API | Base Path | Mô tả |
|---|---|---|
| Auth & Account | `/api/auth/**`, `/api/account/**`, `/api/account/addresses/**` | Đăng ký/đăng nhập, OTP, hồ sơ, đổi mật khẩu, sổ địa chỉ |
| Catalog & Search | `/api/catalog/**`, `/api/catalog/storefront`, `/api/catalog/search/**`, `/api/catalog/showroom/**` | Sản phẩm, bộ lọc storefront, tìm kiếm thông minh, linh kiện & tương thích 3D |
| Cart | `/api/v1/cart/**` | Quản lý giỏ hàng sản phẩm lẻ & bộ Custom PC |
| Orders & Vouchers | `/api/v1/orders/**`, `/api/v1/admin/orders/**`, `/api/v1/admin/vouchers/**` | Báo giá, bản nháp, đặt đơn, hủy/chuyển trạng thái, mã giảm giá |
| Payments (VNPay) | `/api/v1/payments/vnpay/**` | Tạo URL thanh toán VNPay Sandbox và xử lý callback |
| Warranties | `/api/warranties/**`, `/api/admin/warranties/**` | Tạo, tra cứu, tải ảnh và xử lý yêu cầu bảo hành |
| AI & Recommendations | `/api/ai/**`, `/api/advisory/**`, `/api/v1/recommendations/**` | Chat tư vấn cấu hình, đính kèm phần cứng, gợi ý tương tự & cá nhân hóa |
| Blog & Tracking | `/api/blog/**`, `/api/admin/blog/**`, `/api/tracking/**` | Bài viết công nghệ (MongoDB) và ghi nhận/đọc hồ sơ hành vi |
| Admin Management | `/api/admin/users/**`, `/api/admin/catalog/products/**`, `/api/admin/vector/**` | Quản trị người dùng, sản phẩm và chỉ mục Vector AI |

Chi tiết đặc tả OpenAPI cho cụm tìm kiếm/AI/gợi ý xem thêm trong [`postman/specs/`](postman/specs/).

---

## Kiểm thử (Unit Test & Postman)

### 1. Chạy Unit Tests Backend
```powershell
.\mvnw.cmd test
```
Hoặc chạy theo từng nhóm test cụ thể (ví dụ `PaymentServiceTest`, `OrderServiceTest`, `RecommendationControllerTest`, `AiOptimizationTest`...):
```powershell
.\mvnw.cmd test "-Dtest=PaymentServiceTest,OrderServiceTest"
```

### 2. Chạy Unit Tests & Build Frontend
```bash
npm --prefix frontend run test:catalog
npm --prefix frontend run test:cart
npm --prefix frontend run test:checkout
npm --prefix frontend run test:showroom
npm --prefix frontend run test:tracking
npm --prefix frontend run build
```

### 3. Kiểm thử API toàn diện bằng Postman / Newman
Dự án có sẵn bộ Postman Collection cho đủ 3 vai trò (**Guest**, **Customer**, **Admin**). Xem hướng dẫn chi tiết tại [`postman/README.md`](postman/README.md) và báo cáo kiểm thử tại [`postman/results/TEST_REPORT.md`](postman/results/TEST_REPORT.md).

```powershell
npx --yes newman run "postman\PixelCore_PC_Store.postman_collection.json" -e "postman\PixelCore_Local.postman_environment.json"
```

---

## Cộng tác & Thành viên

- Tài liệu quy ước làm việc nhóm & cấu trúc nhánh: [`CONTRIBUTING.md`](CONTRIBUTING.md)
- Nhóm phát triển (**Nhóm 16 — IUH**):
  - **Võ Văn Cảnh**
  - **Bùi Ngọc Bửu**
  - **Lê Thị Kim Ngân**
  - **Huỳnh Đoàn Nhân**
  - **Văn Nhựt**
