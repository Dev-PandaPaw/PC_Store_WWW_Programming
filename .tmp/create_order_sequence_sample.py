from pathlib import Path
import xml.etree.ElementTree as E
source=Path('.tmp/create_order_sequence.py').read_text(encoding='utf-8')
exec(source[:source.index("label('title'")].replace('W,H=2130,3370','W,H=2090,2660'))
exec(source[source.index('def frame('):source.index("frame('login-opt'")].replace('min(w-85,1000)','min(w-85,440)'))
exec(source[source.index('def activation('):source.index("activation('auth-active'")])
exec(source[source.index('messages=[]'):source.index("msg(1,'actor'")])
xs={'actor':80,'home':260,'ui':470,'controller':720,'service':970,'cart':1220,'product':1460,'order':1700,'auth':1950}
def segment(i,pts,dashed=False,arrow=False):
    style=f'endArrow={"open" if arrow else "none"};endFill=0;strokeColor=#333333;dashed={1 if dashed else 0};'
    c=E.SubElement(root,'mxCell',id=i,style=style,edge='1',parent='1')
    g=E.SubElement(c,'mxGeometry',relative='1',attrib={'as':'geometry'})
    E.SubElement(g,'mxPoint',x=str(pts[0][0]),y=str(pts[0][1]),attrib={'as':'sourcePoint'})
    E.SubElement(g,'mxPoint',x=str(pts[-1][0]),y=str(pts[-1][1]),attrib={'as':'targetPoint'})
    if len(pts)>2:
        arr=E.SubElement(g,'Array',attrib={'as':'points'})
        for x,y in pts[1:-1]:E.SubElement(arr,'mxPoint',x=str(x),y=str(y))
    if dashed:
        x,y=pts[0];end=pts[-1][1]
        for yy in range(int(y),int(end),12):d.line((x,yy,x,min(yy+6,end)),fill='#888888')
    else:d.line(pts,fill='#333333',width=2)
    if arrow:
        x,y=pts[-1];d.line([(x-7,y-4),(x,y),(x-7,y+4)],fill='#333333',width=2)

names={'home':('boundary','Trang chủ'),'ui':('boundary','UI_ĐặtHàng'),'controller':('control','Ctrl_ĐặtHàng'),'service':('control','ĐặtHàngService'),'cart':('entity','Giỏ hàng'),'product':('entity','Sản phẩm'),'order':('entity','Đơn hàng'),'auth':('system','Hệ thống xác thực')}
for key,x in xs.items():
    if key=='actor':
        cell('actor','',x-25,25,50,70,'shape=umlActor;fillColor=#ffffff;strokeColor=#333333;')
        d.ellipse((x-9,25,x+9,43),outline='#333333',width=2)
        for p in [[(x,43),(x,68)],[(x-17,53),(x+17,53)],[(x,68),(x-17,90)],[(x,68),(x+17,90)]]:d.line(p,fill='#333333',width=2)
        label('actor-label','Khách hàng',x-70,99,140,30,16)
    else:
        kind,name=names[key]
        if kind=='system':
            cell(key,'«system»\n'+name,x-95,35,190,60,'rounded=0;html=0;whiteSpace=wrap;fillColor=#ffffff;strokeColor=#333333;fontSize=16;fontFamily=Arial;')
            d.rectangle((x-95,35,x+95,95),outline='#333333',width=2);text_at(x,65,'«system»\n'+name,16)
        else:
            cell(key,'',x-20,35,40,40,'ellipse;fillColor=#ffffff;strokeColor=#333333;')
            d.ellipse((x-20,35,x+20,75),outline='#333333',width=2)
            if kind=='boundary':
                segment(key+'-stem',[(x-40,28),(x-40,82)])
                segment(key+'-link',[(x-40,55),(x-20,55)])
            elif kind=='entity':segment(key+'-base',[(x-32,83),(x+32,83)])
            else:
                # Arrow above the circle is the standard visual cue for a control object.
                cell(key+'-arrow','',x-11,27,11,12,'triangle;direction=west;fillColor=#ffffff;strokeColor=#333333;')
                d.polygon([(x,27),(x-11,33),(x,39)],fill='white',outline='#333333')
            label(key+'-label',name,x-100,98,200,30,16)
    segment('lifeline-'+key,[(x,135),(x,2570)],dashed=True)

frame('stock-alt','alt','[Không đủ số lượng]',520,2570,680,'[Đủ số lượng]',x=170,w=1900)
frame('info-alt','alt','[Thông tin không hợp lệ]',1260,1610,1470,'[Thông tin hợp lệ]',x=180,w=1880)
frame('final-alt','alt','[Giá / tồn / thông tin xác nhận không còn hợp lệ]',1940,2550,2100,'[Hợp lệ]',x=180,w=1880)
activation('home-active','home',180,95)
activation('controller-initial','controller',230,570)
activation('service-initial','service',280,470)
activation('ui-active','ui',790,1740)
activation('controller-details','controller',910,695)
activation('service-details','service',970,630)
activation('controller-create','controller',1730,730)
activation('service-create','service',1790,610)
for name,key,y,h in [('cart-read','cart',330,55),('product-read','product',430,55),('account-read','auth',1030,65),('product-check','product',1150,65),('product-final','product',1850,55),('order-create','order',2170,65),('cart-update','cart',2290,45)]:activation(name,key,y,h)

msg(1,'actor','home',180,'1: Nhấn nút mua hàng')
msg(2,'home','controller',230,'1.1: kiểmTraGiỏHàng()')
msg(3,'controller','service',280,'1.1.1: lấySảnPhẩmĐãChọn()')
msg(4,'service','cart',330,'1.1.1.1: lấyDanhSách()')
msg(5,'cart','service',380,'1.1.1.2: danh sách và số lượng',True)
msg(6,'service','product',430,'1.1.2: kiểmTraTồnKho()')
msg(7,'product','service',480,'1.1.2.1: số lượng khả dụng',True)
msg(8,'service','controller',590,'1.1.3: lỗi không đủ số lượng',True)
msg(9,'controller','ui',650,'1.1.3.1: thôngBáoLỗi()')
msg(10,'service','controller',735,'1.1.4: thông tin sản phẩm',True)
msg(11,'controller','ui',795,'1.1.4.1: hiểnThịFormĐặtHàng()')
msg(12,'actor','ui',850,'2: Nhập thông tin mua hàng và nhấn “Xác nhận”')
msg(13,'ui','controller',910,'2.1: kiểmTraThôngTin()')
msg(14,'controller','service',970,'2.1.1: lậpThôngTinXácNhận()')
msg(15,'service','auth',1030,'2.1.1.1: kiểmTraPhiênVàTàiKhoản()')
msg(16,'auth','service',1090,'2.1.1.2: kết quả xác thực',True)
msg(17,'service','product',1150,'2.1.2: đọcGiáVàTồnHiệnTại()')
msg(18,'product','service',1210,'2.1.2.1: thông tin sản phẩm',True)
msg(19,'service','controller',1320,'2.1.3: lỗi thông tin',True)
msg(20,'controller','ui',1380,'2.1.3.1: hiểnThịLỗiTươngỨng()')
msg(21,'actor','ui',1440,'2.2: Điều chỉnh thông tin phù hợp')
msg(22,'service','controller',1520,'2.1.4: thông tin và tổng thanh toán',True)
msg(23,'controller','ui',1580,'2.1.4.1: hiểnThịThôngTinĐặtHàng()')
msg(24,'actor','ui',1670,'3: Kiểm tra và nhấn “Xác nhận đặt hàng”')
msg(25,'ui','controller',1730,'3.1: tạoĐơnHàng()')
msg(26,'controller','service',1790,'3.1.1: đặtHàng(khóaChốngTrùng)')
msg(27,'service','product',1850,'3.1.1.1: khóaKiểmTraVàGiữHàng()')
msg(28,'product','service',1900,'3.1.1.2: kết quả kiểm tra / giữ hàng',True)
msg(29,'service','controller',2000,'3.1.2: lỗi kiểm tra lại',True)
msg(30,'controller','ui',2060,'3.1.2.1: thôngBáoLỗiKhôngTạoĐơn()')
msg(31,'service','order',2170,'3.1.3: tạoĐơnVàChiTiết()')
msg(32,'order','service',2230,'3.1.3.1: mã đơn và trạng thái',True)
msg(33,'service','cart',2290,'3.1.4: trừSốLượngĐãMua()')
msg(34,'cart','service',2330,'3.1.4.1: cập nhật thành công',True)
msg(35,'service','controller',2390,'3.1.5: kết quả đặt hàng',True)
msg(36,'controller','ui',2450,'3.1.5.1: hiểnThịTrạngTháiĐơn()')
msg(37,'ui','actor',2510,'3.2: Thông báo kết quả đặt hàng',True)
label('footnote','Boundary: Trang chủ, UI_ĐặtHàng | Control: Ctrl_ĐặtHàng, ĐặtHàngService | Entity: Giỏ hàng, Sản phẩm, Đơn hàng\nGiữ hàng và tạo đơn trong cùng giao dịch; lỗi thì hoàn tác. COD: Chờ xác nhận. VNPAY: Chờ thanh toán.',20,2590,W-40,65,16)
page.set('name','Sequence Đặt hàng - Theo mẫu');E.indent(mx)
target=OUT/'SEQ-Dat-hang-Theo-mau.drawio'
E.ElementTree(mx).write(target,encoding='utf-8',xml_declaration=True)
im.save(target.with_suffix('.png'))
parsed=E.parse(target); ids=[c.get('id') for c in parsed.iter('mxCell')]
assert len(ids)==len(set(ids))
assert all(messages[i][3]<messages[i+1][3] for i in range(len(messages)-1))
print('Created and validated:',target, '; messages:',len(messages))
