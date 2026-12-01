# Vietnamese report content. Each use case has its own rules and failure paths.
U=[]
def uc(id,name,actor,goal,pre,post,flow,short,decision,error,rules,alt,seq,group):
    U.append(dict(id=f'UC{id:03}',name=name,actor=actor,goal=goal,pre=pre,post=post,flow=flow,short=short,decision=decision,error=error,rules=rules,alt=alt,seq=seq,group=group))

uc(1,'Đặt hàng','Customer',
'Tạo một đơn hàng từ giỏ đã kiểm tra và lưu thông tin mua hàng tại thời điểm xác nhận.',
'Tài khoản ACTIVE đã đăng nhập; số điện thoại đáp ứng điều kiện xác minh; giỏ có sản phẩm hợp lệ.',
'Tạo đơn, dòng hàng và lượng giữ trong cùng giao dịch; COD ở PENDING_CONFIRMATION. Khi thất bại, không tạo đơn hoặc giữ hàng một phần.',
['Khách hàng mở chức năng thanh toán từ giỏ.', 'Hệ thống kiểm tra chủ giỏ, giá, trạng thái và lượng có thể bán; hiển thị biểu mẫu nhận hàng.', 'Khách hàng nhập người nhận, điện thoại, địa chỉ và chọn COD.', 'Hệ thống xác thực dữ liệu và lập báo giá gồm sản phẩm, phí giao hàng, tổng tiền và hạn hiệu lực.', 'Khách hàng kiểm tra báo giá và xác nhận đặt hàng.', 'Hệ thống kiểm tra khóa chống lặp, hạn báo giá, phiên bản giỏ; khóa và đọc lại sản phẩm.', 'Hệ thống tạo đơn và snapshot, tăng lượng giữ, ghi lịch sử và cập nhật giỏ trong giao dịch.', 'Hệ thống trả mã đơn và hiển thị thông báo đặt hàng thành công.'],
['Mở thanh toán','Kiểm tra giỏ và hiển thị form','Nhập địa chỉ và chọn COD','Kiểm tra và lập báo giá','Xác nhận đặt hàng','Khóa và kiểm tra lại dữ liệu','Tạo đơn và giữ hàng cùng giao dịch','Hiển thị mã đơn thành công'],
6,'Báo giá và tồn hợp lệ?','BR01, BR03, BR04, BR05',
['A1 tại bước 4: dữ liệu nhận hàng sai thì báo lỗi tại trường và cho nhập lại.', 'A2 tại bước 6: giá, phí hoặc tồn thay đổi thì từ chối báo giá cũ, yêu cầu xác nhận báo giá mới.', 'A3 tại bước 6: gửi lại cùng khóa hợp lệ trả kết quả đơn đã tạo, không tạo đơn thứ hai.', 'E1 tại bước 7: lỗi ghi dữ liệu làm rollback toàn bộ; giỏ và lượng giữ không bị cập nhật dở dang.'],
['Lập báo giá và kiểm tra giỏ','Đọc giá, tồn và thông tin giao','Báo giá có hạn hiệu lực','Xác nhận đơn và khóa chống lặp','Khóa sản phẩm, tạo đơn, giữ hàng','Mã đơn và trạng thái COD'], 'sales')

uc(2,'Xem danh sách đơn hàng','Customer','Tra cứu các đơn của tài khoản đang đăng nhập.',
'Khách hàng đã đăng nhập bằng tài khoản ACTIVE.', 'Hiển thị các đơn thuộc khách hàng; không sửa dữ liệu đơn.',
['Khách hàng mở mục Đơn hàng của tôi.', 'Hệ thống xác thực tài khoản và tạo điều kiện truy vấn theo customerId.', 'Khách hàng chọn trạng thái, trang hoặc thứ tự hiển thị.', 'Hệ thống kiểm tra bộ lọc và tham số phân trang.', 'Hệ thống truy vấn các đơn thuộc tài khoản theo tiêu chí.', 'Hệ thống trả mã đơn, thời điểm đặt, tổng tiền và trạng thái.', 'Khách hàng xem kết quả hoặc chuyển trang.', 'Hệ thống cập nhật danh sách theo trang được chọn.'],
['Mở Đơn hàng của tôi','Xác thực tài khoản','Chọn bộ lọc hoặc trang','Kiểm tra tham số','Truy vấn đơn theo chủ sở hữu','Trả danh sách và tổng số','Xem hoặc chuyển trang','Hiển thị trang tương ứng'],4,'Phiên và tham số hợp lệ?','BR01, BR02, BR10',
['A1 tại bước 5: chưa có đơn phù hợp thì hiển thị danh sách rỗng và hướng dẫn tiếp tục mua hàng.', 'A2 tại bước 4: bộ lọc hoặc số trang sai thì báo lỗi hoặc đưa về tham số mặc định hợp lệ.', 'E1 tại bước 2: phiên hết hạn thì yêu cầu đăng nhập; không trả danh sách của tài khoản khác.'],
['Yêu cầu danh sách đơn','Kiểm tra tài khoản và bộ lọc','Truy vấn đơn của customerId','Đổi trạng thái lọc hoặc trang','Truy vấn trang đơn mới','Danh sách hoặc trạng thái rỗng'], 'sales')

uc(3,'Xem chi tiết đơn hàng','Customer','Xem sản phẩm đã mua, thông tin nhận hàng và tiến trình của một đơn.',
'Đã đăng nhập; đơn được yêu cầu thuộc tài khoản hiện tại.', 'Hiển thị snapshot đơn và các thao tác được phép theo trạng thái.',
['Khách hàng chọn một đơn trong danh sách.', 'Hệ thống xác thực tài khoản và tiếp nhận mã đơn.', 'Hệ thống truy vấn đơn với điều kiện chủ sở hữu.', 'Hệ thống kiểm tra đơn tồn tại và quyền xem.', 'Hệ thống đọc dòng hàng, thanh toán và lịch sử trạng thái.', 'Hệ thống tổng hợp dữ liệu chi tiết và quyền hủy hiện tại.', 'Khách hàng xem thông tin và tiến trình xử lý.', 'Hệ thống duy trì trang chi tiết để khách tiếp tục thao tác.'],
['Chọn mã đơn','Xác thực tài khoản','Truy vấn theo đơn và chủ sở hữu','Kiểm tra quyền xem','Đọc dòng hàng và lịch sử','Tổng hợp snapshot đơn','Xem chi tiết và tiến trình','Hiển thị thao tác được phép'],4,'Đơn thuộc khách hàng?','BR01, BR02, BR04',
['A1 tại bước 4: đơn không tồn tại hoặc không thuộc khách thì trả thông báo không tìm thấy/không có quyền theo chính sách bảo mật.', 'A2 tại bước 6: đơn không đủ điều kiện hủy thì không cho thực hiện thao tác hủy.', 'E1 tại bước 5: lỗi truy vấn thì hiển thị thông báo thử lại, không tiết lộ lỗi SQL.'],
['Chọn đơn cần xem','Xác thực tài khoản','Tìm đơn theo id và customerId','Đọc chi tiết đơn hợp lệ','Đọc dòng hàng và lịch sử','Thông tin chi tiết và quyền thao tác'], 'sales')

uc(4,'Thêm PC mới','Admin','Tạo sản phẩm PC kèm cấu hình, giá bán và số lượng tồn ban đầu.',
'Admin ACTIVE đã đăng nhập; có danh mục hợp lệ để gán sản phẩm.', 'Sản phẩm và cấu hình được lưu nhất quán; SKU/slug duy nhất; lượng giữ ban đầu bằng 0.',
['Admin mở chức năng Thêm PC.', 'Hệ thống kiểm tra quyền và cung cấp danh mục cùng biểu mẫu.', 'Admin nhập SKU, slug, tên, loại, giá, tồn, bảo hành và cấu hình.', 'Hệ thống kiểm tra kiểu dữ liệu, danh mục và tính duy nhất của SKU/slug.', 'Admin kiểm tra thông tin và chọn Lưu.', 'Hệ thống xác thực lại quyền và dữ liệu trước khi ghi.', 'Hệ thống lưu sản phẩm, cấu hình và thông tin liên quan trong giao dịch.', 'Hệ thống hiển thị PC mới cùng thông báo thành công.'],
['Chọn Thêm PC','Kiểm tra quyền và hiển thị form','Nhập thông tin và cấu hình','Kiểm tra danh mục, SKU và slug','Chọn Lưu PC','Xác thực dữ liệu lần cuối','Lưu sản phẩm và cấu hình','Hiển thị PC vừa tạo'],6,'Dữ liệu tạo PC hợp lệ?','BR01, BR06, BR07, BR08',
['A1 tại bước 4: SKU/slug đã tồn tại thì báo trường bị trùng và giữ dữ liệu đã nhập.', 'A2 tại bước 4: giá hoặc tồn âm, danh mục sai, cấu hình thiếu thì yêu cầu điều chỉnh.', 'E1 tại bước 7: lỗi ghi dữ liệu làm rollback; không giữ sản phẩm thiếu cấu hình vì giao dịch lỗi.', 'E2 tại bước 2 hoặc 6: không có quyền ADMIN thì trả 403 và không tạo sản phẩm.'],
['Mở form thêm PC','Kiểm tra quyền quản trị','Đọc danh mục sản phẩm','Gửi dữ liệu PC mới','Kiểm tra khóa duy nhất và lưu','PC mới hoặc lỗi từng trường'], 'catalog')

uc(5,'Cập nhật thông tin PC','Admin','Điều chỉnh thông tin của PC đã tồn tại mà giữ nguyên dữ liệu mua hàng lịch sử.',
'Admin có quyền; PC tồn tại; biểu mẫu chứa dữ liệu và phiên bản hiện tại.', 'Cập nhật thông tin hợp lệ; snapshot đơn cũ không đổi; giao dịch lỗi giữ bản ghi cũ.',
['Admin chọn PC cần sửa.', 'Hệ thống kiểm tra quyền và nạp thông tin hiện tại.', 'Admin chỉnh tên, danh mục, cấu hình, mô tả, giá hoặc bảo hành.', 'Hệ thống kiểm tra dữ liệu, danh mục và SKU/slug không trùng sản phẩm khác.', 'Admin xác nhận lưu thông tin.', 'Hệ thống kiểm tra lại phiên bản và các điều kiện tồn kho nếu có điều chỉnh.', 'Hệ thống lưu thay đổi sản phẩm và cấu hình trong giao dịch.', 'Hệ thống hiển thị thông tin mới và thông báo thành công.'],
['Chọn PC cần sửa','Nạp thông tin và kiểm tra quyền','Chỉnh thông tin PC','Kiểm tra dữ liệu và khóa duy nhất','Xác nhận lưu','Kiểm tra phiên bản và tồn kho','Lưu thay đổi cùng giao dịch','Hiển thị thông tin mới'],6,'Dữ liệu và phiên bản hợp lệ?','BR01, BR04, BR06, BR07',
['A1 tại bước 4: dữ liệu sai hoặc trùng khóa thì hiển thị lỗi tại trường và cho sửa.', 'A2 tại bước 6: sản phẩm bị cập nhật đồng thời thì yêu cầu tải lại và xác nhận dữ liệu mới.', 'A3 tại bước 6: không cho tồn thực tế nhỏ hơn lượng đã giữ; lượng giữ không nhận trực tiếp từ biểu mẫu.', 'E1 tại bước 7: cập nhật thất bại thì rollback và giữ dữ liệu trước đó.'],
['Mở thông tin PC','Kiểm tra quyền và tìm sản phẩm','Đọc sản phẩm, cấu hình','Gửi nội dung chỉnh sửa','Kiểm tra phiên bản và cập nhật','Sản phẩm mới hoặc lỗi xung đột'], 'catalog')

uc(6,'Xem danh sách sản phẩm','Guest hoặc Customer','Duyệt danh mục PC đang công bố để lựa chọn sản phẩm.',
'Không yêu cầu đăng nhập; người dùng truy cập trang danh mục.', 'Hiển thị sản phẩm được phép công bố cùng giá và khả năng còn hàng hiện tại.',
['Người dùng mở trang danh mục sản phẩm.', 'Hệ thống tiếp nhận yêu cầu với trang và thứ tự hiển thị mặc định.', 'Người dùng chọn trang hoặc cách sắp xếp.', 'Hệ thống chuẩn hóa tham số truy vấn.', 'Hệ thống lấy danh sách sản phẩm ACTIVE theo điều kiện.', 'Hệ thống tổng hợp tên, giá, ảnh và tình trạng còn hàng.', 'Người dùng duyệt danh sách sản phẩm.', 'Hệ thống cho phép chuyển trang hoặc mở chi tiết PC được chọn.'],
['Mở danh mục PC','Nhận yêu cầu danh sách','Chọn trang hoặc sắp xếp','Chuẩn hóa tham số','Truy vấn PC đang ACTIVE','Tổng hợp giá và khả dụng','Duyệt danh sách PC','Cho phép mở chi tiết'],4,'Tham số truy vấn hợp lệ?','BR06, BR09, BR10',
['A1 tại bước 5: không có sản phẩm thì hiển thị trạng thái rỗng.', 'A2 tại bước 6: thiếu ảnh thì dùng ảnh thay thế; không làm hỏng toàn bộ danh sách.', 'E1 tại bước 5: lỗi tải dữ liệu thì hiển thị thông báo thử lại và giữ tiêu chí người dùng đã chọn.'],
['Mở danh mục PC','Chuẩn hóa trang và sắp xếp','Tìm sản phẩm đang công bố','Chuyển trang danh sách','Truy vấn trang được chọn','Danh sách PC và trạng thái rỗng'], 'catalog')

uc(7,'Thêm sản phẩm vào giỏ','Guest hoặc Customer','Thêm một PC hoặc tăng số lượng của PC đã có trong giỏ hiện tại.',
'Sản phẩm tồn tại, ACTIVE và đủ lượng có thể bán; giỏ được xác định từ phiên hoặc tài khoản.', 'Giỏ được cập nhật; tồn thực tế và lượng giữ không đổi.',
['Người dùng chọn PC và số lượng cần thêm.', 'Hệ thống xác định giỏ của khách hoặc tài khoản hiện tại.', 'Người dùng nhấn Thêm vào giỏ.', 'Hệ thống đọc trạng thái, tồn khả dụng và số lượng đã có trong giỏ.', 'Hệ thống tính lượng mới và kiểm tra giới hạn giỏ.', 'Hệ thống kiểm tra phiên bản và khóa chống lặp của thao tác nếu có.', 'Hệ thống thêm dòng mới hoặc tăng lượng của dòng đã có.', 'Hệ thống trả giỏ mới, cập nhật biểu tượng giỏ và thông báo thành công.'],
['Chọn PC và số lượng','Xác định giỏ hiện tại','Nhấn Thêm vào giỏ','Đọc trạng thái và lượng khả dụng','Kiểm tra lượng mới và giới hạn','Kiểm tra phiên bản thao tác','Thêm dòng hoặc tăng số lượng','Trả giỏ và thông báo thành công'],6,'Sản phẩm và lượng hợp lệ?','BR03, BR06, BR11, BR12',
['A1 tại bước 7: PC đã có thì cộng số lượng; chưa có thì tạo dòng mới.', 'A2 tại bước 5: vượt 99 sản phẩm mỗi SKU, 20 SKU hoặc tồn khả dụng thì giữ nguyên giỏ và báo lỗi.', 'A3 tại bước 4: PC không còn ACTIVE thì không thêm vào giỏ.', 'E1 tại bước 6: phiên bản cũ hoặc yêu cầu trùng thì xử lý theo cơ chế xung đột/chống lặp; không cộng lượng hai lần cho cùng thao tác.'],
['Chọn Thêm vào giỏ','Xác định chủ giỏ','Đọc PC và giỏ hiện tại','Gửi yêu cầu thêm số lượng','Kiểm tra giới hạn và ghi giỏ','Giỏ mới hoặc lỗi khả dụng'], 'cart')

uc(8,'Xem sản phẩm trong giỏ','Guest hoặc Customer','Kiểm tra các PC đã chọn, giá hiện tại và tổng tiền tạm tính.',
'Có phiên truy cập; không bắt buộc giỏ có sản phẩm.', 'Hiển thị giỏ và cảnh báo; thao tác xem không giữ hàng hoặc tạo đơn.',
['Người dùng mở trang Giỏ hàng.', 'Hệ thống xác định chủ giỏ theo phiên hoặc tài khoản.', 'Hệ thống đọc các dòng và số lượng đang lưu.', 'Hệ thống kiểm tra quyền truy cập giỏ.', 'Hệ thống lấy giá, trạng thái và tồn hiện tại từ catalog.', 'Hệ thống tính thành tiền và tổng tạm tính, đánh dấu dòng không còn hợp lệ.', 'Người dùng xem giỏ và các cảnh báo.', 'Hệ thống hiển thị nút sửa, xóa hoặc tiếp tục thanh toán khi phù hợp.'],
['Mở trang Giỏ hàng','Xác định chủ giỏ','Đọc dòng hàng đang lưu','Kiểm tra quyền trên giỏ','Đọc giá và tồn hiện tại','Tính tạm tính và cảnh báo','Xem giỏ và cảnh báo','Hiển thị thao tác tiếp theo'],4,'Đúng chủ giỏ hiện tại?','BR02, BR03, BR11',
['A1 tại bước 3: giỏ rỗng thì hiển thị tổng bằng 0 và liên kết xem sản phẩm.', 'A2 tại bước 5: PC ngừng bán, bị xóa hoặc thiếu tồn thì giữ cảnh báo và cho phép xóa dòng; không tự coi giỏ hợp lệ để đặt.', 'E1 tại bước 5: đọc catalog thất bại thì không hiển thị giá cũ như giá đã được xác nhận.'],
['Mở giỏ hàng','Xác định chủ giỏ','Đọc các dòng giỏ','Yêu cầu dữ liệu giỏ hiện tại','Đối chiếu catalog và tính tiền','Giỏ, tạm tính và cảnh báo'], 'cart')

uc(9,'Cập nhật số lượng sản phẩm','Guest hoặc Customer','Đổi số lượng của một PC đã nằm trong giỏ.',
'Giỏ hiện tại có dòng sản phẩm cần thay đổi; người dùng có quyền thao tác giỏ.', 'Lưu số lượng mới và cập nhật tạm tính; tồn kho không đổi.',
['Người dùng mở giỏ và chọn dòng sản phẩm.', 'Hệ thống hiển thị số lượng và phiên bản hiện tại.', 'Người dùng nhập số lượng mới rồi chọn Cập nhật.', 'Hệ thống kiểm tra số nguyên trong khoảng 1 đến 99.', 'Hệ thống đọc trạng thái PC và lượng còn có thể bán.', 'Hệ thống kiểm tra chủ giỏ và phiên bản trước khi ghi.', 'Hệ thống thay số lượng của dòng trong giỏ.', 'Hệ thống trả giỏ mới và tính lại thành tiền cùng tổng tạm tính.'],
['Chọn dòng trong giỏ','Hiển thị lượng và phiên bản','Nhập lượng mới và cập nhật','Kiểm tra số nguyên 1 đến 99','Đối chiếu tồn khả dụng','Kiểm tra chủ giỏ và phiên bản','Thay số lượng trong giỏ','Tính lại và hiển thị giỏ'],6,'Số lượng và phiên bản hợp lệ?','BR03, BR11, BR12',
['A1 tại bước 4: số lượng bằng 0, âm, thập phân hoặc vượt 99 thì báo lỗi; muốn bỏ hàng dùng chức năng xóa.', 'A2 tại bước 5: lượng mới lớn hơn khả dụng hoặc PC không còn bán thì từ chối cập nhật.', 'A3 tại bước 6: phiên bản đã thay đổi thì trả xung đột và yêu cầu tải lại giỏ.', 'E1 tại bước 7: lỗi lưu thì giữ số lượng đã cam kết trước đó.'],
['Chọn dòng cần sửa','Xác định giỏ và dòng hàng','Đọc giỏ và sản phẩm','Gửi số lượng mới, phiên bản','Kiểm tra tồn và cập nhật dòng','Giỏ mới hoặc lỗi số lượng'], 'cart')

uc(10,'Cập nhật trạng thái PC','Admin','Thay đổi việc công bố hoặc ngừng kinh doanh PC.',
'Admin ACTIVE có quyền quản lý sản phẩm; PC tồn tại.', 'Lưu trạng thái hợp lệ; không sửa tồn và không sửa snapshot đơn cũ.',
['Admin mở danh sách quản lý PC.', 'Hệ thống kiểm tra quyền và hiển thị PC.', 'Admin chọn PC cần cập nhật.', 'Hệ thống đọc thông tin và trạng thái kinh doanh hiện tại.', 'Admin chọn ACTIVE, INACTIVE hoặc DISCONTINUED và xác nhận.', 'Hệ thống kiểm tra quyền, sản phẩm và giá trị trạng thái mới.', 'Hệ thống cập nhật trạng thái kinh doanh trong giao dịch.', 'Hệ thống hiển thị trạng thái mới và thông báo thành công.'],
['Mở quản lý PC','Kiểm tra quyền và hiển thị PC','Chọn PC cần cập nhật','Đọc trạng thái hiện tại','Chọn trạng thái và xác nhận','Kiểm tra trạng thái mới','Lưu trạng thái kinh doanh','Thông báo cập nhật thành công'],6,'Trạng thái mới hợp lệ?','BR01, BR04, BR06',
['A1 tại bước 6: trạng thái ngoài ba giá trị cho phép thì báo lỗi và giữ trạng thái cũ.', 'A2 tại bước 6: PC không tồn tại thì báo không tìm thấy.', 'E1 tại bước 7: lỗi ghi dữ liệu thì rollback và cho tải lại thông tin.', 'Ghi chú: Còn hàng/Hết hàng được suy ra từ stock_on_hand và reserved_quantity; không dùng thay cho trạng thái kinh doanh.'],
['Mở PC cần đổi trạng thái','Kiểm tra quyền quản trị','Đọc PC hiện tại','Gửi trạng thái kinh doanh mới','Kiểm tra enum và lưu thay đổi','Trạng thái mới hoặc lỗi dữ liệu'], 'catalog')

uc(11,'Tìm kiếm sản phẩm','Guest hoặc Customer','Tìm PC theo từ khóa tên hoặc mã SKU.',
'Người dùng truy cập chức năng tìm kiếm công khai.', 'Hiển thị danh sách PC phù hợp và được phép công bố; không thay đổi catalog.',
['Người dùng nhập từ khóa và gửi tìm kiếm.', 'Hệ thống chuẩn hóa khoảng trắng, độ dài và tham số phân trang.', 'Hệ thống kiểm tra từ khóa phù hợp quy định.', 'Hệ thống tạo điều kiện tìm kiếm có tham số theo tên hoặc SKU.', 'Hệ thống truy vấn các PC ACTIVE thỏa điều kiện.', 'Hệ thống tổng hợp kết quả, số lượng và thông tin cơ bản.', 'Người dùng xem kết quả hoặc nhập từ khóa khác.', 'Hệ thống cho phép chọn sản phẩm để xem chi tiết.'],
['Nhập và gửi từ khóa','Chuẩn hóa từ khóa và trang','Kiểm tra độ dài từ khóa','Tạo điều kiện truy vấn an toàn','Tìm PC ACTIVE theo tên hoặc SKU','Tổng hợp danh sách kết quả','Xem hoặc đổi từ khóa','Cho phép mở chi tiết PC'],4,'Từ khóa hợp lệ?','BR06, BR09, BR10',
['A1 tại bước 3: từ khóa trống thì đưa về danh mục mặc định theo chính sách giao diện.', 'A2 tại bước 5: không có kết quả thì hiển thị trạng thái rỗng và gợi ý đổi từ khóa.', 'E1 tại bước 4: dùng truy vấn có tham số; không nối trực tiếp chuỗi người dùng vào SQL.', 'Mở rộng: tìm kiếm ngữ nghĩa/tư vấn AI là luồng bổ sung, cần kiểm tra lại giá và tồn trước khi đề xuất.'],
['Gửi từ khóa tìm PC','Chuẩn hóa và kiểm tra từ khóa','Tìm PC theo điều kiện có tham số','Đổi từ khóa hoặc trang','Truy vấn lại kết quả phù hợp','Kết quả hoặc thông báo không có PC'], 'catalog')

uc(12,'Lọc sản phẩm','Guest hoặc Customer','Thu hẹp danh mục bằng tiêu chí ngân sách và cấu hình.',
'Trang danh mục hoạt động; các tiêu chí được giao diện hỗ trợ.', 'Trả PC thỏa đồng thời các điều kiện lọc hợp lệ và giữ tiêu chí trên giao diện.',
['Người dùng mở khu vực bộ lọc.', 'Hệ thống hiển thị tiêu chí loại, hãng, giá và cấu hình được hỗ trợ.', 'Người dùng chọn tiêu chí và áp dụng.', 'Hệ thống chuẩn hóa giá, RAM, dung lượng và tham số phân trang.', 'Hệ thống kiểm tra khoảng giá và các giá trị lọc.', 'Hệ thống truy vấn PC ACTIVE theo tổ hợp điều kiện.', 'Người dùng xem kết quả hoặc xóa bớt tiêu chí.', 'Hệ thống cập nhật danh sách và hiển thị tiêu chí đang áp dụng.'],
['Mở bộ lọc sản phẩm','Hiển thị tiêu chí được hỗ trợ','Chọn tiêu chí và áp dụng','Chuẩn hóa giá và cấu hình','Kiểm tra khoảng và giá trị lọc','Truy vấn PC theo tổ hợp điều kiện','Xem hoặc xóa bớt tiêu chí','Cập nhật danh sách đã lọc'],5,'Tiêu chí lọc hợp lệ?','BR06, BR09, BR10',
['A1 tại bước 5: giá tối thiểu lớn hơn tối đa hoặc giá trị âm thì báo lỗi và giữ bộ lọc.', 'A2 tại bước 6: không có PC phù hợp thì gợi ý bỏ bớt tiêu chí.', 'A3 tại bước 7: Xóa bộ lọc đưa về danh mục mặc định.', 'Ghi chú: trang công khai chỉ lấy ACTIVE; bộ lọc trạng thái quản trị là chức năng riêng có kiểm tra quyền.'],
['Gửi tiêu chí lọc','Chuẩn hóa khoảng giá và cấu hình','Tìm PC theo điều kiện kết hợp','Thay đổi hoặc xóa bộ lọc','Truy vấn lại danh mục phù hợp','Danh sách và tiêu chí đang áp dụng'], 'catalog')

uc(13,'Hủy đơn hàng','Customer','Hủy đơn của mình khi đơn còn nằm trong trạng thái được phép.',
'Đã đăng nhập; đơn thuộc khách; trạng thái PENDING_PAYMENT hoặc PENDING_CONFIRMATION và đáp ứng điều kiện thanh toán.', 'Đơn chuyển CANCELLED; lượng giữ được giải phóng đúng một lần; lịch sử được lưu.',
['Khách hàng mở chi tiết đơn cần hủy.', 'Hệ thống xác thực và hiển thị quyền thao tác hiện tại.', 'Khách hàng chọn Hủy đơn, nhập lý do và xác nhận.', 'Hệ thống kiểm tra chủ sở hữu và khóa bản ghi đơn.', 'Hệ thống đọc lại trạng thái đơn, thanh toán và lượng giữ.', 'Hệ thống kiểm tra điều kiện hủy tại thời điểm thực hiện.', 'Hệ thống đổi trạng thái, giải phóng lượng giữ và ghi lịch sử trong giao dịch.', 'Hệ thống hiển thị đơn đã hủy và thông báo thành công.'],
['Mở chi tiết đơn','Xác thực và hiển thị quyền hủy','Xác nhận hủy và nhập lý do','Khóa đơn và kiểm tra chủ sở hữu','Đọc trạng thái và lượng giữ','Kiểm tra điều kiện hủy','Đổi CANCELLED và giải phóng giữ','Hiển thị hủy đơn thành công'],6,'Đơn còn được phép hủy?','BR01, BR02, BR03, BR05, BR13',
['A1 tại bước 6: đơn đã được xử lý hoặc không đáp ứng điều kiện thanh toán thì từ chối và hiển thị trạng thái mới.', 'A2 tại bước 6: đơn đã hủy thì trả trạng thái hiện tại; không giải phóng lượng giữ lần hai.', 'E1 tại bước 7: lỗi giao dịch rollback cả trạng thái và lượng giữ.', 'Ghi chú: không cộng stock_on_hand khi chỉ giải phóng hàng đang giữ; không mô tả hoàn tiền tự động nếu chưa có luồng hỗ trợ.'],
['Mở đơn cần hủy','Xác thực và tìm đơn của khách','Đọc đơn theo id và chủ sở hữu','Gửi xác nhận hủy, lý do','Khóa đơn, kiểm trạng thái, hủy','Đơn CANCELLED hoặc lý do từ chối'], 'sales')

uc(14,'Xem chi tiết sản phẩm','Guest hoặc Customer','Xem đầy đủ cấu hình, giá và điều kiện mua một PC.',
'Có mã hoặc slug sản phẩm; PC được phép hiển thị công khai.', 'Hiển thị thông tin hiện tại; chưa giữ hàng và chưa tạo đơn.',
['Người dùng chọn PC từ danh mục hoặc kết quả tìm kiếm.', 'Hệ thống tiếp nhận mã hoặc slug sản phẩm.', 'Hệ thống truy vấn sản phẩm và kiểm tra quyền công bố.', 'Hệ thống kiểm tra PC tồn tại và có trạng thái ACTIVE.', 'Hệ thống đọc cấu hình, hình ảnh, giá, bảo hành và tồn khả dụng.', 'Hệ thống tổng hợp dữ liệu chi tiết và trạng thái nút mua.', 'Người dùng xem thông tin PC.', 'Hệ thống cho phép thêm giỏ khi sản phẩm còn đủ điều kiện.'],
['Chọn PC cần xem','Tiếp nhận mã hoặc slug','Truy vấn thông tin sản phẩm','Kiểm tra trạng thái công bố','Đọc cấu hình, giá và tồn','Tổng hợp dữ liệu chi tiết','Xem cấu hình và bảo hành','Hiển thị nút thêm giỏ phù hợp'],4,'PC tồn tại và ACTIVE?','BR03, BR06, BR09',
['A1 tại bước 4: PC không tồn tại hoặc không còn công bố thì thông báo không khả dụng.', 'A2 tại bước 5: PC hết hàng vẫn có thể hiển thị thông tin nhưng không cho thêm lượng không hợp lệ.', 'A3 tại bước 5: ảnh hoặc một thông số chưa có thì dùng nội dung thay thế rõ ràng, không tự suy diễn cấu hình.', 'E1 tại bước 5: lỗi tải dữ liệu thì thông báo thử lại.'],
['Chọn PC theo slug hoặc mã','Kiểm tra quyền công bố','Đọc sản phẩm và cấu hình','Yêu cầu dữ liệu chi tiết','Đối chiếu giá và khả năng còn hàng','Chi tiết PC hoặc không khả dụng'], 'catalog')

uc(15,'Xóa sản phẩm khỏi giỏ','Guest hoặc Customer','Loại một dòng PC khỏi giỏ và cập nhật tổng tiền.',
'Có quyền trên giỏ hiện tại; xác định được dòng cần xóa.', 'Dòng được loại khỏi giỏ; cập nhật tổng và phiên bản, không thay đổi tồn.',
['Người dùng chọn Xóa tại một dòng giỏ.', 'Hệ thống xác định giỏ và hiển thị xác nhận nếu giao diện yêu cầu.', 'Người dùng xác nhận xóa.', 'Hệ thống kiểm tra chủ giỏ và phiên bản hiện tại.', 'Hệ thống kiểm tra dòng sản phẩm cần xóa.', 'Hệ thống xóa dòng trong giao dịch hoặc phiên tương ứng.', 'Hệ thống tính lại số lượng dòng và tổng tạm tính.', 'Hệ thống hiển thị giỏ mới hoặc trạng thái giỏ rỗng.'],
['Chọn Xóa dòng sản phẩm','Xác định giỏ và yêu cầu xác nhận','Xác nhận xóa dòng','Kiểm tra chủ giỏ và phiên bản','Kiểm tra dòng cần xóa','Xóa dòng khỏi giỏ','Tính lại số lượng và tạm tính','Hiển thị giỏ mới hoặc rỗng'],5,'Dòng và phiên bản hợp lệ?','BR02, BR03, BR11, BR12',
['A1 tại bước 3: người dùng bỏ xác nhận thì giữ nguyên giỏ.', 'A2 tại bước 5: dòng đã bị xóa ở yêu cầu khác thì tải lại giỏ; không làm thay đổi các dòng còn lại.', 'A3 tại bước 4: phiên bản cũ thì trả xung đột và yêu cầu tải lại.', 'E1 tại bước 6: lỗi lưu thì giữ giỏ trước thao tác; xóa khỏi giỏ không giải phóng lượng giữ của đơn đã tạo.'],
['Chọn xóa một dòng giỏ','Xác định chủ giỏ','Đọc dòng hàng và phiên bản','Xác nhận xóa sản phẩm','Kiểm tra phiên bản và xóa dòng','Giỏ mới hoặc trạng thái rỗng'], 'cart')

RULES=[
('BR01','Xác thực và phân quyền','Chỉ tài khoản ACTIVE thực hiện thao tác bảo vệ. Quyền ADMIN được kiểm tra phía máy chủ; không tin vai trò do trình duyệt gửi.'),
('BR02','Quyền sở hữu','Giỏ và đơn được truy vấn theo định danh tài khoản từ phiên xác thực. Biết mã bản ghi không đồng nghĩa có quyền truy cập.'),
('BR03','Tồn kho','Lượng có thể bán = stock_on_hand − reserved_quantity. Xem hoặc sửa giỏ không giữ hàng; đặt đơn mới giữ hàng trong giao dịch.'),
('BR04','Dữ liệu lịch sử','Dòng đơn lưu snapshot tên, SKU, giá và cấu hình cần thiết; sửa catalog hoặc hồ sơ không sửa đơn cũ.'),
('BR05','Giao dịch và chống lặp','Tạo/hủy đơn và thay đổi lượng giữ cùng giao dịch. Cùng khóa chống lặp không tạo thêm đơn hay hoàn lượng giữ lần hai.'),
('BR06','Trạng thái sản phẩm','ACTIVE: công bố; INACTIVE: chưa công bố; DISCONTINUED: ngừng kinh doanh. Còn hàng/hết hàng là trạng thái suy ra từ số lượng.'),
('BR07','Toàn vẹn catalog','SKU và slug duy nhất; danh mục tồn tại; giá, tồn và thời hạn bảo hành không âm. Không nhận reserved_quantity từ biểu mẫu thông thường.'),
('BR08','Nội dung cấu hình','Thông số phải phản ánh dữ liệu đã nhập; không suy diễn CPU/GPU hoặc bảo hành. Tạo sản phẩm và cấu hình liên quan nhất quán.'),
('BR09','Truy vấn công khai','Danh mục, tìm kiếm, lọc và chi tiết chỉ công bố PC phù hợp chính sách ACTIVE. Dữ liệu nhập được chuẩn hóa và truy vấn có tham số.'),
('BR10','Danh sách và phân trang','Tham số trang, kích thước và sắp xếp được giới hạn; trạng thái rỗng được hiển thị rõ; không coi lỗi tải là không có dữ liệu.'),
('BR11','Giới hạn giỏ','Tối đa 20 SKU; mỗi SKU có số nguyên từ 1 đến 99 và không vượt lượng có thể bán. Khách dùng giỏ phiên; tài khoản có giỏ lưu bền.'),
('BR12','Cập nhật đồng thời','Giỏ dùng phiên bản để phát hiện sửa đồng thời; yêu cầu thêm có định danh thao tác khi cần chống cộng trùng. Đọc lại sau xung đột.'),
('BR13','Hủy đơn','Khách chỉ hủy đơn của mình trong trạng thái cho phép; kiểm tra lại khi giữ khóa đơn và lưu người thực hiện, thời điểm, lý do.')]
