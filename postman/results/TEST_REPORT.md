# Báo Cáo Kết Quả Kiểm Thử API — Postman / Newman (Nhóm 16)

- **Collection:** `postman/PixelCore_PC_Store.postman_collection.json`
- **Environment:** `postman/PixelCore_Local.postman_environment.json` (`http://localhost:8080`)
- **Thời điểm chạy thực tế:** `2026-12-02 11:03 (+07:00)` trên Backend thật kết nối đồng thời **PostgreSQL (Supabase)** và **MongoDB Atlas (`pixelcore`)** — kiểm thử đủ 3 vai trò **Guest**, **Customer (`vovantester@gmail.com`)** và **Admin (`admin@pcstore.vn`)**

## 1. Tổng quan kết quả

| Chỉ số | Thực thi | Thất bại | Tỷ lệ đạt |
|---|---:|---:|---:|
| Requests | 87 | 0 | **100%** |
| Test Scripts | 87 | 0 | **100%** |
| Assertions (`pm.test`) | 128 | 0 | **100%** |
| Tổng thời gian chạy | 77.6 giây | — | Trung bình 811 ms/req |

## 2. Phân bố mã trạng thái HTTP (Bao phủ cả Happy Path & Error Cases)

| Mã HTTP | Ý nghĩa kiểm thử | Số lượng request |
|---|---|---:|
| `200` | Thành công (Đọc / Cập nhật / Đăng nhập / Đăng xuất) | 53 |
| `201` | Tạo tài nguyên mới thành công (Sổ địa chỉ Customer & MongoDB Blog) | 2 |
| `204` | Xóa tài nguyên thành công (Dọn sạch địa chỉ test & bài test MongoDB) | 2 |
| `400` | Lỗi dữ liệu đầu vào / Validation / Quy tắc nghiệp vụ (tự khóa bản thân, giá sai, số lượng âm/thập phân, sai UUID) | 13 |
| `401` | Chưa xác thực hoặc sai mật khẩu (Unauthorized) | 4 |
| `403` | Chặn truy cập (CSRF sai X-XSRF-TOKEN & RBAC Customer bị chặn vào API Admin) | 6 |
| `404` | Tài nguyên không tồn tại (Sản phẩm / Bài viết / User / Đơn hàng / Bảo hành) | 6 |
| `409` | Xung đột dữ liệu duy nhất (Trùng slug bài viết trên MongoDB) | 1 |

## 3. Chi tiết toàn bộ 87 Test Cases

| # | Method | Endpoint | Tên kịch bản kiểm thử | HTTP Status | Latency | Assertions | Kết quả |
|---:|---|---|---|---|---:|---:|---|
| 1 | `GET` | `/actuator/health` | Health Check (Actuator) | `200 OK` | 365 ms | 2/2 | **PASS** |
| 2 | `GET` | `/api/csrf` | Lấy CSRF Token (GET /api/csrf) | `200 OK` | 5 ms | 2/2 | **PASS** |
| 3 | `GET` | `/api/account/profile` | [ERROR 401] Truy cập Hồ sơ khi chưa đăng nhập | `401 Unauthorized` | 4 ms | 1/1 | **PASS** |
| 4 | `GET` | `/api/admin/users` | [ERROR 401] Truy cập Quản trị Users khi chưa đăng nhập | `401 Unauthorized` | 7 ms | 1/1 | **PASS** |
| 5 | `GET` | `/api/v1/recommendations/personalized` | [ERROR 401] Gợi ý cá nhân hóa khi chưa đăng nhập | `401 Unauthorized` | 6 ms | 1/1 | **PASS** |
| 6 | `POST` | `/api/auth/login` | [ERROR 403] Gửi POST với X-XSRF-TOKEN giả mạo bị chặn CSRF | `403 Forbidden` | 7 ms | 1/1 | **PASS** |
| 7 | `GET` | `/api/catalog/storefront` | Lấy dữ liệu tổng hợp Storefront (PostgreSQL + MongoDB) | `200 OK` | 1173 ms | 3/3 | **PASS** |
| 8 | `GET` | `/api/catalog/storefront?category=vga&minPrice=3000000&maxPrice=40000000&sort=price-asc` | Lọc Storefront theo danh mục VGA và khoảng giá | `200 OK` | 756 ms | 2/2 | **PASS** |
| 9 | `GET` | `/api/catalog/storefront?minPrice=30000000&maxPrice=5000000` | [ERROR 400] Lọc Storefront sai khoảng giá (minPrice > maxPrice) | `400 Bad Request` | 3 ms | 1/1 | **PASS** |
| 10 | `GET` | `/api/catalog/storefront?sort=invalid_sort` | [ERROR 400] Lọc Storefront sai tham số sort | `400 Bad Request` | 4 ms | 1/1 | **PASS** |
| 11 | `GET` | `/api/catalog/categories` | Danh sách danh mục sản phẩm | `200 OK` | 370 ms | 2/2 | **PASS** |
| 12 | `GET` | `/api/catalog/products/by-slug/pc-gvn-i5-12400f-rtx-3050` | Chi tiết sản phẩm theo slug hợp lệ | `200 OK` | 649 ms | 2/2 | **PASS** |
| 13 | `GET` | `/api/catalog/products/by-slug/san-pham-khong-ton-tai-9999` | [ERROR 404] Chi tiết sản phẩm không tồn tại | `404 Not Found` | 247 ms | 1/1 | **PASS** |
| 14 | `GET` | `/api/catalog/search?keyword=rtx&category=ALL&sort=featured` | Tìm kiếm thông minh sản phẩm (Smart Search) | `200 OK` | 4304 ms | 2/2 | **PASS** |
| 15 | `GET` | `/api/catalog/showroom/parts` | Lấy linh kiện 3D Build Showroom | `200 OK` | 267 ms | 1/1 | **PASS** |
| 16 | `GET` | `/api/blog/articles?q=tan%20nhiet&page=0&size=10` | Tìm kiếm bài viết không dấu trên MongoDB (q=tan nhiet) | `200 OK` | 154 ms | 2/2 | **PASS** |
| 17 | `GET` | `/api/blog/articles/chon-cpu-va-gpu-cho-pc-gaming` | Chi tiết bài viết phân cấp từ MongoDB | `200 OK` | 86 ms | 2/2 | **PASS** |
| 18 | `GET` | `/api/blog/articles/bai-viet-khong-ton-tai-404` | [ERROR 404] Đọc bài viết không tồn tại | `404 Not Found` | 43 ms | 1/1 | **PASS** |
| 19 | `POST` | `/api/tracking/events` | Guest ghi nhận VIEW_PRODUCT (Dual-Write PG + MongoDB) | `200 OK` | 462 ms | 2/2 | **PASS** |
| 20 | `POST` | `/api/tracking/events` | Guest ghi nhận SEARCH_KEYWORD | `200 OK` | 429 ms | 1/1 | **PASS** |
| 21 | `POST` | `/api/tracking/events` | [ERROR 400] Ghi nhận Tracking thiếu eventType | `400 Bad Request` | 3 ms | 1/1 | **PASS** |
| 22 | `GET` | `/api/tracking/profile?days=7` | Guest xem hồ sơ hành vi (chưa có userId) | `200 OK` | 1032 ms | 2/2 | **PASS** |
| 23 | `GET` | `/api/v1/cart` | Lấy giỏ hàng hiện tại (Guest) | `200 OK` | 3 ms | 1/1 | **PASS** |
| 24 | `POST` | `/api/v1/cart/items` | [ERROR 400] Thêm vào giỏ với số lượng âm (-2) | `400 Bad Request` | 6 ms | 1/1 | **PASS** |
| 25 | `POST` | `/api/v1/cart/items` | [ERROR 400] Thêm vào giỏ với số lượng thập phân (1.5) | `400 Bad Request` | 4 ms | 1/1 | **PASS** |
| 26 | `POST` | `/api/v1/cart/items` | [ERROR 400] Thêm vào giỏ với Idempotency-Key không phải UUID | `400 Bad Request` | 7 ms | 1/1 | **PASS** |
| 27 | `POST` | `/api/v1/cart/items` | [ERROR 404] Thêm sản phẩm không tồn tại vào giỏ | `404 Not Found` | 553 ms | 1/1 | **PASS** |
| 28 | `POST` | `/api/v1/cart/items` | Guest thêm sản phẩm vào giỏ (Idempotent) | `200 OK` | 650 ms | 2/2 | **PASS** |
| 29 | `PATCH` | `/api/v1/cart/items/e481e4b7-5cc4-5272-a3b1-a641ef0f9b71` | Guest cập nhật số lượng trong giỏ lên 2 | `200 OK` | 284 ms | 1/1 | **PASS** |
| 30 | `DELETE` | `/api/v1/cart/items/e481e4b7-5cc4-5272-a3b1-a641ef0f9b71?cartVersion=2` | Guest xóa sản phẩm khỏi giỏ (Dọn giỏ trước khi login) | `200 OK` | 6 ms | 1/1 | **PASS** |
| 31 | `POST` | `/api/auth/register` | [ERROR 400] Đăng ký tài khoản sai định dạng email & mật khẩu ngắn | `400 Bad Request` | 5 ms | 1/1 | **PASS** |
| 32 | `POST` | `/api/auth/login` | [ERROR 401] Đăng nhập Customer sai mật khẩu | `401 Unauthorized` | 452 ms | 1/1 | **PASS** |
| 33 | `POST` | `/api/auth/login` | Đăng nhập Customer thành công (vovantester@gmail.com) | `200 OK` | 1064 ms | 2/2 | **PASS** |
| 34 | `GET` | `/api/auth/me` | Customer kiểm tra phiên đăng nhập (GET /api/auth/me có userId) | `200 OK` | 247 ms | 2/2 | **PASS** |
| 35 | `GET` | `/api/account/profile` | Customer xem hồ sơ cá nhân (GET /api/account/profile) | `200 OK` | 255 ms | 2/2 | **PASS** |
| 36 | `PUT` | `/api/account/profile` | Customer cập nhật hồ sơ cá nhân (PUT /api/account/profile) | `200 OK` | 1124 ms | 2/2 | **PASS** |
| 37 | `POST` | `/api/account/change-password` | [ERROR 400] Customer đổi mật khẩu sai mật khẩu hiện tại | `400 Bad Request` | 677 ms | 1/1 | **PASS** |
| 38 | `POST` | `/api/account/addresses` | Customer thêm địa chỉ nhận hàng mới (POST /api/account/addresses -> 201) | `201 Created` | 726 ms | 2/2 | **PASS** |
| 39 | `GET` | `/api/account/addresses` | Customer xem sổ địa chỉ (GET /api/account/addresses) | `200 OK` | 606 ms | 2/2 | **PASS** |
| 40 | `PUT` | `/api/account/addresses/67466d0d-47d6-49da-8fe8-01c04be04835` | Customer cập nhật địa chỉ nhận hàng (PUT /api/account/addresses/{id}) | `200 OK` | 1150 ms | 2/2 | **PASS** |
| 41 | `DELETE` | `/api/account/addresses/67466d0d-47d6-49da-8fe8-01c04be04835` | Customer xóa địa chỉ test (DELETE /api/account/addresses/{id} -> 204) | `204 No Content` | 1099 ms | 1/1 | **PASS** |
| 42 | `POST` | `/api/tracking/events` | Customer ghi nhận Tracking VIEW_PRODUCT CÓ userId (PG + MongoDB) | `200 OK` | 420 ms | 2/2 | **PASS** |
| 43 | `POST` | `/api/tracking/events` | Customer ghi nhận Tracking DWELL_TIME_REACHED CÓ userId (30s) | `200 OK` | 287 ms | 1/1 | **PASS** |
| 44 | `GET` | `/api/tracking/profile?days=7` | Customer đọc Tracking Profile — Xác nhận gắn đúng userId thật | `200 OK` | 499 ms | 2/2 | **PASS** |
| 45 | `GET` | `/api/v1/cart` | Customer xem giỏ hàng gắn userId (GET /api/v1/cart) | `200 OK` | 511 ms | 1/1 | **PASS** |
| 46 | `POST` | `/api/v1/cart/items` | Customer thêm sản phẩm vào giỏ hàng User (POST /api/v1/cart/items) | `200 OK` | 1359 ms | 2/2 | **PASS** |
| 47 | `DELETE` | `/api/v1/cart/items/595defdd-f6a2-58fb-ba51-3025c564a9db?cartVersion=11` | Customer xóa món test khỏi giỏ hàng User (Dọn sạch) | `200 OK` | 978 ms | 1/1 | **PASS** |
| 48 | `GET` | `/api/v1/orders/account` | Customer kiểm tra tài khoản đặt hàng (GET /api/v1/orders/account) | `200 OK` | 860 ms | 2/2 | **PASS** |
| 49 | `GET` | `/api/v1/orders?page=0` | Customer xem danh sách đơn hàng của chính mình (GET /api/v1/orders) | `200 OK` | 2034 ms | 2/2 | **PASS** |
| 50 | `GET` | `/api/warranties/eligible-items` | Customer xem sản phẩm đủ điều kiện bảo hành & yêu cầu bảo hành | `200 OK` | 934 ms | 2/2 | **PASS** |
| 51 | `GET` | `/api/v1/recommendations/personalized` | Customer nhận gợi ý AI cá nhân hóa theo userId (Semantic Personalized) | `200 OK` | 2721 ms | 2/2 | **PASS** |
| 52 | `GET` | `/api/admin/users` | [ERROR 403 RBAC] Customer bị chặn vào Quản trị Users (/api/admin/users) | `403 Forbidden` | 4 ms | 1/1 | **PASS** |
| 53 | `GET` | `/api/admin/blog/articles` | [ERROR 403 RBAC] Customer bị chặn vào Quản trị Blog MongoDB (/api/admin/blog/articles) | `403 Forbidden` | 4 ms | 1/1 | **PASS** |
| 54 | `GET` | `/api/admin/catalog/products` | [ERROR 403 RBAC] Customer bị chặn vào Quản trị Sản phẩm (/api/admin/catalog/products) | `403 Forbidden` | 4 ms | 1/1 | **PASS** |
| 55 | `GET` | `/api/v1/admin/orders` | [ERROR 403 RBAC] Customer bị chặn vào Quản trị Đơn hàng (/api/v1/admin/orders) | `403 Forbidden` | 1226 ms | 1/1 | **PASS** |
| 56 | `GET` | `/api/admin/warranties` | [ERROR 403 RBAC] Customer bị chặn vào Quản trị Bảo hành (/api/admin/warranties) | `403 Forbidden` | 2 ms | 1/1 | **PASS** |
| 57 | `POST` | `/api/auth/logout` | Đăng xuất Customer (POST /api/auth/logout) | `200 OK` | 3 ms | 1/1 | **PASS** |
| 58 | `GET` | `/api/csrf` | Lấy CSRF Token mới sau khi Customer đăng xuất | `200 OK` | 3 ms | 1/1 | **PASS** |
| 59 | `POST` | `/api/auth/login` | Đăng nhập tài khoản Admin (admin@pcstore.vn) | `200 OK` | 821 ms | 2/2 | **PASS** |
| 60 | `GET` | `/api/admin/users?page=0&size=10` | Danh sách người dùng có phân trang (Admin) | `200 OK` | 1588 ms | 2/2 | **PASS** |
| 61 | `GET` | `/api/admin/users/51a19b7c-213a-4373-bd29-07d3eba44aa8` | Admin tra cứu chi tiết tài khoản Customer vovantester@gmail.com theo userId | `200 OK` | 255 ms | 2/2 | **PASS** |
| 62 | `PATCH` | `/api/admin/users/a0000000-0000-0000-0000-000000000001/status` | [ERROR 400] Admin tự khóa chính tài khoản của mình | `400 Bad Request` | 367 ms | 1/1 | **PASS** |
| 63 | `GET` | `/api/admin/users/00000000-0000-0000-0000-000000000099` | [ERROR 404] Xem chi tiết user không tồn tại | `404 Not Found` | 250 ms | 1/1 | **PASS** |
| 64 | `GET` | `/api/admin/catalog/products` | Danh sách sản phẩm quản trị (Admin Catalog) | `200 OK` | 16191 ms | 2/2 | **PASS** |
| 65 | `POST` | `/api/admin/catalog/products` | [ERROR 400] Tạo sản phẩm thiếu trường bắt buộc | `400 Bad Request` | 14 ms | 1/1 | **PASS** |
| 66 | `GET` | `/api/admin/vector/documents?offset=0&limit=5` | Kiểm tra danh sách tài liệu Vector AI (PgVector) | `200 OK` | 619 ms | 1/1 | **PASS** |
| 67 | `GET` | `/api/admin/blog/mongo-status` | Kiểm tra trạng thái kết nối MongoDB Atlas (pixelcore) | `200 OK` | 122 ms | 2/2 | **PASS** |
| 68 | `GET` | `/api/admin/blog/articles?page=0&size=10` | Danh sách bài viết quản trị (Admin Blog) | `200 OK` | 141 ms | 2/2 | **PASS** |
| 69 | `POST` | `/api/admin/blog/articles` | [ERROR 400] Tạo bài viết Blog thiếu tiêu đề và mục nội dung | `400 Bad Request` | 24 ms | 1/1 | **PASS** |
| 70 | `POST` | `/api/admin/blog/articles` | Tạo bài viết mới trên MongoDB (201 Created) | `201 Created` | 105 ms | 2/2 | **PASS** |
| 71 | `POST` | `/api/admin/blog/articles` | [ERROR 409] Tạo bài viết trùng slug đã tồn tại | `409 Conflict` | 63 ms | 1/1 | **PASS** |
| 72 | `PUT` | `/api/admin/blog/articles/postman-kiem-thu-mongodb-pixelcore` | Cập nhật nội dung bài viết trên MongoDB (PUT 200) | `200 OK` | 72 ms | 2/2 | **PASS** |
| 73 | `PATCH` | `/api/admin/blog/articles/postman-kiem-thu-mongodb-pixelcore/publish` | Ẩn bài viết trên MongoDB (PATCH /publish) | `200 OK` | 72 ms | 2/2 | **PASS** |
| 74 | `DELETE` | `/api/admin/blog/articles/postman-kiem-thu-mongodb-pixelcore` | Xóa dọn bài viết kiểm thử khỏi MongoDB (DELETE 204) | `204 No Content` | 111 ms | 1/1 | **PASS** |
| 75 | `GET` | `/api/v1/orders/shipping-options?province=Th%C3%A0nh%20ph%E1%BB%91%20H%E1%BB%93%20Ch%C3%AD%20Minh` | Lấy tùy chọn phí vận chuyển (TP.HCM) | `200 OK` | 768 ms | 2/2 | **PASS** |
| 76 | `GET` | `/api/v1/orders/vouchers` | Lấy danh sách Voucher khả dụng | `200 OK` | 1046 ms | 2/2 | **PASS** |
| 77 | `GET` | `/api/v1/orders/00000000-0000-0000-0000-000000000099` | [ERROR 404] Xem chi tiết đơn hàng không tồn tại | `404 Not Found` | 1387 ms | 1/1 | **PASS** |
| 78 | `GET` | `/api/v1/admin/orders?page=0` | Danh sách đơn hàng quản trị (Admin Orders) | `200 OK` | 10023 ms | 2/2 | **PASS** |
| 79 | `GET` | `/api/v1/admin/vouchers?page=0` | Danh sách Voucher quản trị (Admin Vouchers) | `200 OK` | 986 ms | 1/1 | **PASS** |
| 80 | `POST` | `/api/v1/payments/vnpay/create-url` | [ERROR 400] Tạo URL thanh toán VNPay với số tiền âm | `400 Bad Request` | 5 ms | 1/1 | **PASS** |
| 81 | `GET` | `/api/admin/warranties?page=0` | Danh sách yêu cầu bảo hành quản trị (Admin Warranties) | `200 OK` | 756 ms | 1/1 | **PASS** |
| 82 | `GET` | `/api/admin/warranties/00000000-0000-0000-0000-000000000099` | [ERROR 404] Xem yêu cầu bảo hành không tồn tại (Admin) | `404 Not Found` | 854 ms | 1/1 | **PASS** |
| 83 | `GET` | `/api/advisory/recommendations?purpose=GAMING&budget=25000000` | Tư vấn cấu hình theo quy tắc (Advisory GAMING <= 25 triệu) | `200 OK` | 384 ms | 2/2 | **PASS** |
| 84 | `GET` | `/api/ai/status` | Kiểm tra trạng thái Spring AI Advisor | `200 OK` | 2 ms | 2/2 | **PASS** |
| 85 | `POST` | `/api/ai/chat` | [ERROR 400] Gửi yêu cầu AI Chat sai cấu trúc JSON | `400 Bad Request` | 3 ms | 1/1 | **PASS** |
| 86 | `GET` | `/api/v1/recommendations/discover` | Gợi ý sản phẩm khám phá (Semantic Discover) | `200 OK` | 2392 ms | 1/1 | **PASS** |
| 87 | `POST` | `/api/auth/logout` | Đăng xuất Admin (Dọn sạch phiên cuối chuỗi) | `200 OK` | 3 ms | 1/1 | **PASS** |
