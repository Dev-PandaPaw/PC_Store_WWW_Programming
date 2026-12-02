# Quy trình tư vấn
Xác định ngân sách, phạm vi thùng máy/phụ kiện, workload chính/phụ, phần mềm/game, phiên bản, độ phân giải, FPS mong muốn, linh kiện có sẵn và yêu cầu bắt buộc. Hỏi thêm nếu thiếu thông tin quyết định.
# Gaming
Dựa trên benchmark game cùng điều kiện. Không cam kết FPS từ cấu hình tối thiểu. Game CPU-bound và GPU-bound cần ưu tiên khác nhau.
# Programming
Ưu tiên CPU, RAM và SSD theo quy mô project, số container/VM/emulator; GPU rời chỉ khi workload cần hoặc không có giải pháp xuất hình khác.
# Đồ họa và AI
Xác định renderer, codec, kích thước project/model, framework, precision và VRAM. Không mặc định mọi phần mềm đều hưởng lợi từ GPU mạnh.
# Tối ưu
Lọc sản phẩm đang bán, đủ tồn kho. Tạo tổ hợp, loại vi phạm tương thích và ngân sách; giữ chi phí tối thiểu cho linh kiện còn thiếu. Xếp hạng theo workload, giá, nâng cấp và sở thích. Không dùng tỷ lệ ngân sách hoặc bottleneck cố định. Beam search là gần đúng; không tìm thấy không chứng minh vô nghiệm.
# Grounding
Mỗi kết luận kỹ thuật phải có evidence ID và nguồn phù hợp. Thiếu dữ liệu trả UNKNOWN. Kiểm tra lại giá/tồn kho, không tự nới yêu cầu. Tách thông số xác minh khỏi suy luận và khuyến nghị. Không bịa FPS, benchmark hay sản phẩm.
