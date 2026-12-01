from pathlib import Path
import xml.etree.ElementTree as E
from PIL import Image, ImageDraw, ImageFont

OUT=Path('docs/architecture/diagrams'); OUT.mkdir(parents=True,exist_ok=True)
W,H=2130,3370
mx=E.Element('mxfile',host='app.diagrams.net',type='device')
page=E.SubElement(mx,'diagram',id='sequence-order-bce',name='Sequence Đặt hàng - BCE')
model=E.SubElement(page,'mxGraphModel',grid='1',gridSize='10',guides='1',tooltips='1',connect='1',arrows='1',fold='1',page='1',pageScale='1',pageWidth=str(W),pageHeight=str(H),math='0',shadow='0')
root=E.SubElement(model,'root');E.SubElement(root,'mxCell',id='0');E.SubElement(root,'mxCell',id='1',parent='0')
im=Image.new('RGB',(W,H),'white');d=ImageDraw.Draw(im)
def font(sz=17,bold=False):return ImageFont.truetype('C:/Windows/Fonts/'+('arialbd.ttf' if bold else 'arial.ttf'),sz)
def text_at(x,y,s,sz=17,bold=False,anchor='mm',bg=False):
    f=font(sz,bold); bbox=d.multiline_textbbox((x,y),s,font=f,anchor=anchor,align='center',spacing=3)
    if bg:d.rectangle((bbox[0]-4,bbox[1]-2,bbox[2]+4,bbox[3]+2),fill='white')
    d.multiline_text((x,y),s,font=f,fill='#222222',anchor=anchor,align='center',spacing=3)
def cell(i,label,x,y,w,h,style):
    c=E.SubElement(root,'mxCell',id=i,value=label,style=style,vertex='1',parent='1')
    E.SubElement(c,'mxGeometry',x=str(x),y=str(y),width=str(w),height=str(h),attrib={'as':'geometry'})
    return c
def label(i,s,x,y,w,h=35,sz=17,bold=False):
    cell(i,s,x,y,w,h,f'text;html=0;whiteSpace=wrap;align=center;verticalAlign=middle;strokeColor=none;fillColor=none;fontFamily=Arial;fontSize={sz};fontStyle={1 if bold else 0};')
    text_at(x+w/2,y+h/2,s,sz,bold)
label('title','SEQUENCE ĐẶT HÀNG — ACTOR / BOUNDARY / CONTROL / ENTITY',20,12,W-40,45,25,True)
label('subtitle','Tương ứng activity: mở thanh toán → kiểm tra thông tin → xác nhận → tạo đơn → cập nhật giỏ → hiển thị kết quả',20,60,W-40,35,17)
xs={'actor':100,'checkout':340,'login':570,'auth':800,'control':1030,'customer':1260,'cart':1490,'product':1720,'order':1950}
names={'checkout':'«boundary»\nmanHinhDatHang\n: CheckoutPage','login':'«boundary»\nmanHinhDangNhap\n: LoginPage','auth':'«control»\nxacThuc\n: AuthController','control':'«control»\ndatHang\n: OrderController','customer':'«entity»\nkhachHang : User','cart':'«entity»\ngioHang : Cart','product':'«entity»\nsanPham : Product','order':'«entity»\ndonHang : Order\n(bao gồm chi tiết đơn)'}
colors={'boundary':'#eaf3ff','control':'#fff2cc','entity':'#e8f3e5'}
for key,x in xs.items():
    if key=='actor':
        cell('actor','Khách hàng',x-40,112,80,100,'shape=umlActor;verticalLabelPosition=bottom;verticalAlign=top;html=0;fillColor=#ffffff;strokeColor=#222222;fontSize=18;fontFamily=Arial;')
        d.ellipse((x-12,112,x+12,136),outline='#222222',width=2);d.line((x,136,x,170),fill='#222222',width=2);d.line((x-25,149,x+25,149),fill='#222222',width=2);d.line((x,170,x-22,195),fill='#222222',width=2);d.line((x,170,x+22,195),fill='#222222',width=2)
        text_at(x,218,'Khách hàng',18)
    else:
        kind='boundary' if key in ('checkout','login') else 'control' if key in ('auth','control') else 'entity'
        cell(key,names[key],x-100,115,200,110,f'rounded=0;whiteSpace=wrap;html=0;fillColor={colors[kind]};strokeColor=#222222;fontSize=17;fontFamily=Arial;')
        d.rectangle((x-100,115,x+100,225),fill=colors[kind],outline='#222222',width=2);text_at(x,170,names[key],17)
    c=E.SubElement(root,'mxCell',id='lifeline-'+key,style='endArrow=none;startArrow=none;dashed=1;dashPattern=5 5;strokeColor=#888888;',edge='1',parent='1')
    g=E.SubElement(c,'mxGeometry',relative='1',attrib={'as':'geometry'})
    E.SubElement(g,'mxPoint',x=str(x),y='240',attrib={'as':'sourcePoint'});E.SubElement(g,'mxPoint',x=str(x),y='3210',attrib={'as':'targetPoint'})
    for yy in range(240,3210,14):d.line((x,yy,x,yy+7),fill='#aaaaaa')

def frame(i,kind,condition,y,bottom,divider=None,second=None,x=30,w=2070):
    cell(i,'',x,y,w,bottom-y,'rounded=0;fillColor=none;strokeColor=#555555;pointerEvents=0;')
    d.rectangle((x,y,x+w,bottom),outline='#555555',width=2)
    cell(i+'-tab',kind,x,y,65,32,'shape=umlFrame;whiteSpace=wrap;html=0;fillColor=#ffffff;strokeColor=#555555;fontStyle=1;fontSize=17;')
    d.rectangle((x,y,x+65,y+32),fill='white',outline='#555555');text_at(x+32,y+16,kind,17,True)
    label(i+'-condition',condition,x+75,y+3,min(w-85,1000),30,16,True)
    if divider:
        c=E.SubElement(root,'mxCell',id=i+'-divider',style='endArrow=none;dashed=1;strokeColor=#555555;',edge='1',parent='1')
        g=E.SubElement(c,'mxGeometry',relative='1',attrib={'as':'geometry'})
        E.SubElement(g,'mxPoint',x=str(x),y=str(divider),attrib={'as':'sourcePoint'});E.SubElement(g,'mxPoint',x=str(x+w),y=str(divider),attrib={'as':'targetPoint'})
        for xx in range(x,x+w,14):d.line((xx,divider,min(xx+7,x+w),divider),fill='#555555')
        label(i+'-second',second,x+75,divider+3,min(w-85,1000),30,16,True)

frame('login-opt','opt','[Chưa đăng nhập — bước 2.1 và 2.2]',310,770)
frame('validation-alt','alt','[Thông tin đặt hàng không hợp lệ]',1690,2065,1900,'[Thông tin hợp lệ]')
frame('recheck-alt','alt','[Kiểm tra lại không hợp lệ: giá / tồn / phiên / yêu cầu xác nhận]',2530,3200,2700,'[Kiểm tra lại hợp lệ]')
frame('transaction','critical','[Giao dịch tạo đơn: lỗi thì hoàn tác toàn bộ]',2750,3060,x=990,w=1080)

def activation(i,key,y,h):
    x=xs[key];cell(i,'',x-6,y,12,h,'rounded=0;fillColor=#ffffff;strokeColor=#777777;')
    d.rectangle((x-6,y,x+6,y+h),fill='white',outline='#777777')
activation('auth-active','auth',470,150)
activation('validate-active','control',1180,470)
activation('place-active','control',2160,950)

messages=[]
def msg(i,a,b,y,s,ret=False):
    x1,x2=xs[a],xs[b];messages.append((i,a,b,y,s))
    style='endArrow=open;endFill=0;' if ret else 'endArrow=block;endFill=1;'
    style+=f'html=0;strokeColor=#222222;dashed={1 if ret else 0};fontSize=16;fontFamily=Arial;'
    c=E.SubElement(root,'mxCell',id='message-'+str(i),value='',style=style,edge='1',parent='1')
    g=E.SubElement(c,'mxGeometry',relative='1',attrib={'as':'geometry'})
    E.SubElement(g,'mxPoint',x=str(x1),y=str(y),attrib={'as':'sourcePoint'});E.SubElement(g,'mxPoint',x=str(x2),y=str(y),attrib={'as':'targetPoint'})
    if ret:
        lo,hi=sorted((x1,x2))
        for xx in range(lo,hi,12):d.line((xx,y,min(xx+6,hi),y),fill='#222222',width=2)
    else:d.line((x1,y,x2,y),fill='#222222',width=2)
    direction=1 if x2>x1 else -1
    arrow=[(x2-10*direction,y-5),(x2,y),(x2-10*direction,y+5)]
    if ret:d.line(arrow,fill='#222222',width=2)
    else:d.polygon(arrow,fill='#222222')
    width=max(abs(x2-x1)-16,200)
    wrapped=[]; current=''
    for word in s.split():
        candidate=(current+' '+word).strip()
        if current and d.textlength(candidate,font=font(15))>width:
            wrapped.append(current);current=word
        else:current=candidate
    if current:wrapped.append(current)
    text='\n'.join(wrapped);height=max(25,len(wrapped)*19)
    label('message-label-'+str(i),text,(x1+x2)/2-width/2,y-height-5,width,height,15)

msg(1,'actor','checkout',280,'1. Mở thanh toán')
msg(2,'checkout','login',375,'2.1. Hiển thị trang đăng nhập')
msg(3,'actor','login',445,'2.2. Nhập thông tin đăng nhập')
msg(4,'login','auth',515,'Đăng nhập(tài khoản, mật khẩu)')
msg(5,'auth','customer',575,'Kiểm tra thông tin tài khoản')
msg(6,'customer','auth',635,'Kết quả xác thực',True)
msg(7,'auth','login',695,'Đăng nhập thành công',True)
msg(8,'login','checkout',750,'Quay lại trang đặt hàng')
msg(9,'checkout','control',835,'2. Yêu cầu form đặt hàng')
msg(10,'control','cart',905,'Đọc các sản phẩm đã chọn')
msg(11,'cart','control',975,'Danh sách sản phẩm và số lượng',True)
msg(12,'control','checkout',1045,'Dữ liệu form đặt hàng',True)
msg(13,'actor','checkout',1115,'3. Nhập thông tin, chọn giao hàng / thanh toán; nhấn “Xác nhận”')
msg(14,'checkout','control',1185,'4. Kiểm tra và tính tổng đơn hàng')
msg(15,'control','customer',1255,'Kiểm tra tài khoản / liên hệ')
msg(16,'customer','control',1305,'Thông tin khách hàng',True)
msg(17,'control','cart',1375,'Đọc giỏ và sản phẩm đã chọn')
msg(18,'cart','control',1425,'Giỏ hiện tại',True)
msg(19,'control','product',1495,'Kiểm tra giá, tồn kho, trạng thái sản phẩm')
msg(20,'product','control',1565,'Giá và số lượng khả dụng',True)
msg(21,'control','checkout',1760,'5.1. Trả lỗi theo trường / sản phẩm',True)
msg(22,'checkout','actor',1825,'Hiển thị lỗi tương ứng',True)
msg(23,'actor','checkout',1880,'5.2. Điều chỉnh thông tin phù hợp')
msg(24,'control','checkout',1970,'5. Trả thông tin xác nhận và tổng tiền',True)
msg(25,'checkout','actor',2040,'Hiển thị thông tin đặt hàng',True)
msg(26,'actor','checkout',2110,'6. Kiểm tra và nhấn “Xác nhận đặt hàng”')
msg(27,'checkout','control',2180,'7. Gửi yêu cầu tạo đơn và khóa chống trùng')
msg(28,'control','customer',2250,'Kiểm tra lại tài khoản đang hoạt động')
msg(29,'customer','control',2290,'Kết quả kiểm tra',True)
msg(30,'control','cart',2350,'Khóa và kiểm tra phiên bản giỏ')
msg(31,'cart','control',2390,'Giỏ hợp lệ',True)
msg(32,'control','product',2450,'Khóa và kiểm tra lại giá / tồn kho')
msg(33,'product','control',2495,'Kết quả kiểm tra sản phẩm',True)
msg(34,'control','checkout',2600,'Thông báo lỗi; không tạo đơn dở dang',True)
msg(35,'checkout','actor',2670,'Yêu cầu kiểm tra và xác nhận lại',True)
msg(36,'control','product',2810,'8. Giữ số lượng hàng cho đơn')
msg(37,'product','control',2850,'Đã giữ hàng',True)
msg(38,'control','order',2910,'8. Tạo đơn, chi tiết và lịch sử')
msg(39,'order','control',2950,'Đơn đã tạo: mã đơn, trạng thái',True)
msg(40,'control','cart',3010,'9. Trừ số lượng đã mua khỏi giỏ')
msg(41,'control','checkout',3100,'10. Trả mã đơn và trạng thái tương ứng',True)
msg(42,'checkout','actor',3155,'Hiển thị kết quả đặt hàng',True)

label('legend','Boundary = màn hình giao tiếp | Control = điều phối xử lý nghiệp vụ | Entity = thực thể dữ liệu\nMũi tên liền: lời gọi / thao tác; mũi tên đứt: phản hồi. Thứ tự thời gian từ trên xuống.',30,3230,W-60,60,17)
label('scope','COD: Chờ xác nhận. VNPAY: Chờ thanh toán; chuyển cổng thanh toán thuộc luồng thanh toán tiếp theo.\nSơ đồ phân tích BCE: các bước service và persistence được gom dưới Control; Entity không đại diện cho màn hình hay máy chủ cơ sở dữ liệu.',30,3295,W-60,60,16)
E.indent(mx);target=OUT/'SEQ-Dat-hang-BCE.drawio'
E.ElementTree(mx).write(target,encoding='utf-8',xml_declaration=True)
im.save(target.with_suffix('.png'))
parsed=E.parse(target);ids=[c.get('id') for c in parsed.iter('mxCell')]
assert len(ids)==len(set(ids))
assert all(messages[i][3]<messages[i+1][3] for i in range(len(messages)-1))
print('Created editable BCE sequence:',len(messages),'messages;',len(xs),'lifelines.')
