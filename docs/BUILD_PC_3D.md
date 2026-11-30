# Showroom Build PC 3D

Mở [Build PC 3D](http://127.0.0.1:5173/build-pc/3d) từ thanh điều hướng PixelCore. Trang tư vấn theo giỏ và thẻ cấu hình AI cũng có lối vào. Thẻ AI mở showroom với các linh kiện của cấu hình được đề xuất.

## Chạy dự án

Dùng cấu hình database và biến môi trường của PixelCore. Khởi động Spring Boot bằng `.\mvnw.cmd spring-boot:run` trong thư mục gốc. Ở cửa sổ khác, chạy `npm ci` và `npm run dev` trong `frontend`. Không cần API AI hay dịch vụ 3D để dùng showroom. Database cần có dữ liệu danh mục của dự án, gồm các migration đến V23 nếu muốn nạp đủ cấu hình mẫu.

## Sử dụng

- Chọn hoặc thay linh kiện trong tám nhóm. Tổng giá dùng đơn giá danh mục cho một sản phẩm mỗi nhóm, kể cả khi một sản phẩm là bộ nhiều thanh RAM. Mở kết quả kiểm tra để xem điều kiện đã đối chiếu và dữ liệu còn thiếu.
- Kéo để xoay, cuộn để zoom, kéo bằng nút chuột phải để pan. Trên màn hình cảm ứng, dùng hai ngón để zoom và pan. Dùng phím mũi tên khi canvas đang được chọn hoặc chọn một góc nhìn cố định.
- Ở chế độ Lắp ráp, bấm linh kiện trong cảnh để mở nhóm tương ứng. Có thể ẩn kính, tách linh kiện, phát lắp ráp, đổi chế độ RGB hoặc tắt nguồn. Các hiệu ứng chuyển động tự động tôn trọng cài đặt giảm chuyển động của hệ điều hành.
- Lưu cấu hình trên thiết bị hoặc chia sẻ qua URL. Liên kết lưu slug của sản phẩm và lấy giá hiện tại khi mở lại. Có thể xuất danh sách linh kiện và tải ảnh PNG từ cảnh 3D.

## Bổ sung một mẫu linh kiện

Thêm sản phẩm vào danh mục PixelCore với một trong các category `case`, `mainboard`, `cpu`, `ram`, `storage`, `vga`, `psu`, `cooling`. Gắn ảnh sản phẩm qua hệ thống ảnh hiện tại. API `GET /api/catalog/showroom/parts` cấp dữ liệu giá, ảnh và metadata được hỗ trợ. Tệp `frontend/src/components/showroom/modelProfiles.js` khai báo kiểu vỏ, bề mặt, số quạt và các dấu hiệu nhận diện của từng SKU. Kích thước từ `product_component_specs.specs` được đổi từ mm sang mét.

Nên cung cấp `length_mm`, `width_mm`, `height_mm` hoặc `thickness_mm` theo bản vẽ của hãng. Thêm `form_factor` cho mainboard, `module_count` cho bộ RAM, `fan_count` cho GPU và `cooler_type` cùng `radiator_size_mm` cho AIO. Với vỏ mới có kiểu bố trí khác, bổ sung cấu hình theo slug và cập nhật vị trí khay, khoang nguồn, quạt trong `models.js`. Các mốc gắn CPU, RAM, GPU và SSD phụ thuộc vào vị trí mainboard. Những mặt phẳng có ảnh chụp trực diện như mặt tem SSD được ánh xạ từ ảnh danh mục lên linh kiện 3D.

Lưu riêng dữ liệu đã xác minh trong `verified_fields`. API `GET /api/catalog/showroom/compatibility` dùng lại `BuildCompatibility` để kiểm tra các ID đang chọn. Chi tiết hợp đồng nằm trong `postman/specs/storefront.openapi.yaml`.

## Phạm vi mô hình

Showroom dùng ánh sáng studio ấm/lạnh, phản xạ môi trường, kính có lớp phủ và bóng tiếp xúc trên nền. Ở chất lượng Vừa/Cao, bloom chỉ lấy các vùng sáng vượt ngưỡng để tạo quầng LED; chất lượng Thấp bỏ qua hậu kỳ. Ảnh PNG sử dụng cùng quy trình render với màn hình. Vòng ARGB có dải màu chạy theo chu vi; tùy chỉnh có bốn màu cài sẵn. Giảm chuyển động vẫn giữ màu đèn và dừng quạt/hiệu ứng chạy màu.

Mainboard có đường mạch, chữ in PCB, linh kiện SMD dạng instancing, tụ điện, pin CMOS, chốt DIMM và dây ATX/EPS khi có nguồn. GPU có ốc backplate, khe thoát nhiệt và heatpipe; AIO RGB có vòng sáng ở bơm cùng vây radiator. Các chi tiết nhỏ này là hình học minh họa, không phải bản CAD của từng SKU.

Chế độ Lắp ráp dựng hình khối theo thông số và ảnh hãng. Mặt lưới, kính, bố trí quạt và kích thước vỏ được đối chiếu theo từng mẫu. [Montech AIR 100 ARGB](https://www.montechpc.com/air-100-argb) · [Corsair FRAME 4000D](https://www.corsair.com/us/en/p/pc-cases/cc-9011290-ww/frame-4000d-modular-mid-tower-pc-case-cc-9011290-ww) · [Corsair 3500X trắng](https://www.corsair.com/us/en/p/pc-cases/cc-9011277-ww/3500x-mid-tower-pc-case-white-cc-9011277-ww) · [Lian Li O11 Vision Compact](https://lian-li.com/product/o11-vision-compact/).

Khi thiếu bản vẽ, mốc gắn, vây tản, quạt và các phần khuất dùng kích thước đại diện. Kết quả kiểm tra dựa trên thông số danh mục. BIOS đã cài, khoảng trống radiator gồm quạt, dây thực tế, gá GPU dọc và va chạm theo bản vẽ cơ khí cần dữ liệu chi tiết hơn. Nếu WebGL2 không khả dụng, vẫn có thể chọn linh kiện, kiểm tra và lưu cấu hình.

Showroom mở ở chế độ Lắp ráp. Tab Xem trước đặt cấu hình đang chọn vào góc làm việc 3D và hiển thị màn hình đã chọn từ danh mục cửa hàng. Màn hình là tùy chọn ngoài tám nhóm linh kiện của thùng PC và được giữ khi lưu hoặc chia sẻ cấu hình. Nút giỏ hàng thêm các sản phẩm có giá và còn hàng, rồi mở giỏ để người dùng xem lại trước khi thanh toán.
