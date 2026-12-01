from pathlib import Path
s=Path('.tmp/create_order_sequence_sample.py').read_text(encoding='utf-8')
s=s.replace('W,H=2090,2660','W,H=2090,3560')
s=s.replace("('boundary','Trang chủ')","('boundary','UI_ĐăngNhập')")
s=s.replace("('system','Hệ thống xác thực')","('control','Ctrl_XácThực')")
s=s.replace('(x,2570)', '(x,3470)')
insert='''
# Kiểm tra phiên trước khi đọc dữ liệu đặt hàng / hiển thị form.
frame('session-alt','alt','[Chưa đăng nhập hoặc phiên hết hạn]',340,1040,800,'[Phiên đăng nhập hợp lệ]',x=30,w=2040)
activation('session-check','auth',240,70)
activation('login-check','auth',550,80)
msg(1,'actor','ui',180,'1: Mở thanh toán')
msg('s1','ui','auth',240,'1.1: kiểmTraPhiênĐăngNhập()')
msg('s2','auth','ui',300,'1.1.1: trạng thái phiên / tài khoản hiện tại',True)
msg('s3','ui','home',410,'1.1.2: chuyểnTrangĐăngNhập()')
msg('s4','actor','home',480,'1.1.3: Nhập tài khoản và mật khẩu')
msg('s5','home','auth',550,'1.1.3.1: đăngNhập(tàiKhoản, mậtKhẩu)')
msg('s6','auth','home',620,'1.1.3.2: đăng nhập thành công',True)
msg('s7','home','ui',690,'1.1.4: quayLạiĐặtHàng()')
label('session-valid-note','Tiếp tục luồng đặt hàng bằng phiên hiện tại',250,875,700,45,17)
label('session-note','Control xác thực nằm trong backend; nhánh đăng nhập tiếp tục khi đăng nhập thành công.',250,965,1500,40,16)
_frame=frame
def frame(i,kind,condition,y,bottom,divider=None,second=None,x=30,w=2070):
    return _frame(i,kind,condition,y+900,bottom+900,divider+900 if divider else None,second,x,w)
_activation=activation
def activation(i,key,y,h): return _activation(i,key,y+900,h)
_msg=msg
def msg(i,a,b,y,s,ret=False): return _msg(i,a,b,y+900,s,ret)
'''
s=s.replace("frame('stock-alt'",insert+"\nframe('stock-alt'",1)
s=s.replace("msg(1,'actor','home',180,'1: Nhấn nút mua hàng')",'')
s=s.replace("msg(2,'home','controller',230,'1.1: kiểmTraGiỏHàng()')","msg(2,'ui','controller',230,'1.2: yêuCầuThôngTinĐặtHàng()')")
s=s.replace('2.1.1.1: kiểmTraPhiênVàTàiKhoản()', '2.1.1.1: kiểmTraTàiKhoảnHoạtĐộng()')
s=s.replace('2.1.1.2: kết quả xác thực', '2.1.1.2: trạng thái tài khoản')
s=s.replace('Boundary: Trang chủ, UI_ĐặtHàng | Control: Ctrl_ĐặtHàng, ĐặtHàngService', 'Boundary: UI_ĐăngNhập, UI_ĐặtHàng | Control: Ctrl_XácThực, Ctrl_ĐặtHàng, ĐặtHàngService')
s=s.replace('20,2590,W-40,65,16','20,3490,W-40,65,16')
s=s.replace("activation('home-active','home',180,95)",'')
import re
def fix_numbering(match):
    line=match.group(0)
    return line.replace("'1.1", "'1.2") if int(match.group(1))>=3 else line
s=re.sub(r'msg\((\d+),[^\n]+',fix_numbering,s)
exec(compile(s,'.tmp/create_order_sequence_sample.py','exec'))
