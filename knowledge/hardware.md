# CPU
Core/thread hỗ trợ xử lý song song nhưng không đủ để so sánh CPU khác kiến trúc. Clock phải xét IPC, giới hạn điện, nhiệt và benchmark. Ưu tiên benchmark đơn nhân cho tác vụ ít song song, đa nhân cho compile/render phù hợp. Socket, BIOS và danh sách CPU hỗ trợ phải được kiểm tra. iGPU cần xác minh theo model.
# GPU
VRAM là giới hạn dung lượng dữ liệu, không phải thước đo tốc độ. So sánh benchmark cùng workload, độ phân giải, thiết lập và phiên bản. Kiểm tra API, CUDA/ROCm hoặc renderer theo phần mềm; kích thước, công suất và connector theo SKU.
# Mainboard
Kiểm tra socket, CPU support list, BIOS, DDR, số khe, dung lượng, form factor, M.2/SATA và chia sẻ lane. Socket giống nhau chưa đủ.
# RAM
Dung lượng phụ thuộc working set; thiếu RAM gây paging. DDR4/DDR5 không thay thế nhau. Kiểm tra số DIMM, dung lượng tối đa và tốc độ hỗ trợ; XMP/EXPO không bảo đảm ổn định ở mọi cấu hình.
# SSD
Dung lượng, interface, form factor, độ trễ, random I/O và độ bền có ý nghĩa khác nhau. Tốc độ tuần tự không đại diện mọi workload. Kiểm tra khe và chia sẻ lane.
# PSU
Dựa trên tải CPU/GPU và phần còn lại, tải đột biến, khuyến nghị hãng, đầu nối và chất lượng model. Chứng nhận hiệu suất không bảo đảm chất lượng. Không dùng TDP CPU làm tổng công suất hệ thống.
# Case
Kiểm tra form factor mainboard/PSU, chiều dài và độ dày GPU, chiều cao cooler, radiator và khoảng trống khi lắp đồng thời. Airflow phụ thuộc thiết kế và quạt.
# Cooler
Kiểm tra socket, bộ gá, kích thước, RAM clearance, radiator và khả năng làm mát ở tải thực tế. Không so sánh trực tiếp mọi nhãn TDP của hãng.
