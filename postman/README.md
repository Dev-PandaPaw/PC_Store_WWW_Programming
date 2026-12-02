# Hướng Dẫn Sử Dụng & Kiểm Thử Postman Collection — PixelCore PC Store (Nhóm 16)

Thư mục này chứa trọn bộ **Postman Collection v2.1**, **Environment**, **OpenAPI Specs** và **Kết quả kiểm thử thực tế** cho toàn bộ hệ thống **PixelCore PC Store** (PostgreSQL Supabase + MongoDB Atlas `pixelcore` + Spring AI), kiểm thử đủ cả **3 vai trò: Guest, Customer (`vovantester@gmail.com`) và Admin (`admin@pcstore.vn`)**.

---

## 1. Cấu trúc tệp kiểm thử chính

| Tệp | Mô tả |
|---|---|
| [PixelCore_PC_Store.postman_collection.json](./PixelCore_PC_Store.postman_collection.json) | Collection chuẩn Postman v2.1 gồm **9 nhóm chức năng, 87 requests, 128 assertions (`pm.test`)**, bao phủ đầy đủ luồng thành công (`200/201/204`), luồng có đăng nhập gắn `userId`, phân quyền RBAC (`403`) và các trường hợp lỗi (`400/401/403/404/409`). |
| [PixelCore_Local.postman_environment.json](./PixelCore_Local.postman_environment.json) | Bộ biến môi trường cho `http://localhost:8080`, tài khoản Customer (`vovantester@gmail.com`), tài khoản Admin (`admin@pcstore.vn`) và các biến động (`xsrfToken`, `customerUserId`, `createdAddressId`, `createdBlogSlug`, `cartVersion`...). |
| [results/TEST_REPORT.md](./results/TEST_REPORT.md) | Báo cáo chi tiết kết quả chạy thực tế **87/87 PASS (128/128 assertions)**. |
| [results/postman-test-summary.json](./results/postman-test-summary.json) | Tóm tắt kết quả chạy dạng JSON (đã lọc bỏ cookie/header nhạy cảm). |
| [specs/](./specs) | Các tệp đặc tả OpenAPI YAML cho AI Advisor, Smart Search, Storefront, Recommendations, Vector Inspection. |

---

## 2. Điều kiện trước khi chạy

1. Khởi động Backend Spring Boot tại thư mục gốc dự án:
   ```powershell
   .\mvnw.cmd spring-boot:run
   ```
2. Đảm bảo Backend đã lên cổng `8080` (`GET http://localhost:8080/actuator/health` trả về `{"status":"UP"}`) và đã cấu hình `MONGODB_URI` trong `.env`.

---

## 3. Cách 1: Chạy trực quan bằng ứng dụng Postman Desktop (Khuyên dùng khi Demo với Giảng viên)

1. Mở ứng dụng **Postman**.
2. Bấm nút **Import** (góc trên bên trái) $\rightarrow$ chọn **cả 2 tệp** (nếu đã import bản cũ trước đó thì chọn **Replace** khi Postman hỏi):
   - `postman/PixelCore_PC_Store.postman_collection.json`
   - `postman/PixelCore_Local.postman_environment.json`
3. Ở góc trên bên phải của Postman, chọn Environment là **`PixelCore Local (localhost:8080)`**.
4. **Chạy toàn bộ tự động (Collection Runner):**
   - Nhấp dấu **`...`** bên cạnh tên Collection $\rightarrow$ chọn **Run collection**.
   - Bỏ tick **`Stop run if an error occurs`** (giữ nguyên không tick `Run collection without using stored cookies`).
   - Bấm nút cam **`Start run`** để chạy tuần tự từ Folder `01` đến `09` (**87 requests / 128 assertions** PASS 100%, tự dọn sạch địa chỉ test, món giỏ test và bài viết Blog test).

---

## 4. Cách 2: Chạy tự động qua dòng lệnh (Newman CLI)

```powershell
npx --yes newman run "postman\PixelCore_PC_Store.postman_collection.json" -e "postman\PixelCore_Local.postman_environment.json"
```

---

## 5. Danh mục 9 nhóm API (3 vai trò Guest $\rightarrow$ Customer $\rightarrow$ Admin)

1. **01. System Health, CSRF & Security Guards (Guest):** Kiểm tra `UP`, cấp `XSRF-TOKEN`, chặn `401` khi chưa đăng nhập và chặn `403 Forbidden` khi gửi `X-XSRF-TOKEN` giả mạo.
2. **02. Catalog, Storefront & Showroom 3D:** Kiểm tra tổng hợp đa nguồn PostgreSQL + MongoDB, `Cache-Control: no-store`, lọc khoảng giá, lỗi `400` (`minPrice > maxPrice`, sai `sort`), lỗi `404` slug không tồn tại.
3. **03. Blog CMS (MongoDB NoSQL — Public):** Tìm kiếm Tiếng Việt không dấu (`q=tan nhiet`), xác nhận `storageEngine = MONGODB`, đọc cấu trúc phân cấp `sections` & `relatedCategories`, lỗi `404`.
4. **04. User Tracking (Guest Session):** Ghi sự kiện khách vãng lai (chỉ có `sessionId`, `userId` rỗng), lỗi validation `400`.
5. **05. Cart (Guest Session & Idempotency):** Chặn số lượng âm (`400`), chặn số thập phân `1.5` (`400`), chặn `Idempotency-Key` sai UUID (`400`), chặn sản phẩm không tồn tại (`404`), thêm/sửa/xóa giỏ Guest.
6. **06. Customer Authenticated Flow (`vovantester@gmail.com` — có `userId`):**
   - Lỗi đăng ký (`400`), sai mật khẩu (`401`), **Đăng nhập Customer thành công (`200`)** lấy `customerUserId` thật (`51a19b7c-213a-4373-bd29-07d3eba44aa8`).
   - Kiểm tra `/api/auth/me`, xem & cập nhật Hồ sơ (`/api/account/profile`), đổi mật khẩu sai mật khẩu cũ (`400`).
   - **Sổ địa chỉ nhận hàng Full CRUD** gắn `userId` (`POST 201` $\rightarrow$ `GET 200` $\rightarrow$ `PUT 200` $\rightarrow$ `DELETE 204`).
   - **Tracking CÓ `userId` thật** (`VIEW_PRODUCT`, `DWELL_TIME_REACHED` $\rightarrow$ đồng bộ sang MongoDB `user_activity_logs` có trường `userId` + kiểm tra `/api/tracking/profile` trả đúng `userId`).
   - Giỏ hàng persistent gắn `userId`, xem tài khoản đặt hàng, đơn hàng, sản phẩm đủ điều kiện bảo hành và **Gợi ý AI cá nhân hóa theo `userId`** (`/api/v1/recommendations/personalized`).
   - **5 case RBAC Phân quyền `403 Forbidden`:** Customer bị chặn khi gọi `/api/admin/users`, `/api/admin/blog/articles`, `/api/admin/catalog/products`, `/api/v1/admin/orders`, `/api/admin/warranties`, sau đó đăng xuất sạch.
7. **07. Admin Auth, Users, Catalog & Vector Inspection (`admin@pcstore.vn`):** Đăng nhập Admin, phân trang Users, tra cứu chi tiết `vovantester@gmail.com` theo `userId`, **chặn Admin tự khóa bản thân (`400`)**, lỗi `404`, Admin Catalog & tài liệu Vector AI.
8. **08. Admin Blog CRUD (MongoDB Atlas Live):** Kiểm tra `/mongo-status` (`pixelcore`), lỗi validation (`400`), tạo mới (`201`), **chặn trùng slug (`409 Conflict`)**, cập nhật (`200`), ẩn bài viết (`200`), xóa dọn sạch (`204`).
9. **09. Admin Orders, Vouchers, VNPay, Warranties & AI Advisory:** Vận chuyển, Voucher, Đơn hàng (`200`/`404`), VNPay số tiền âm (`400`), Quản trị Bảo hành (`200`/`404`), Advisory & Spring AI (`200`/`400`), Semantic Discover và Đăng xuất Admin cuối chuỗi.
