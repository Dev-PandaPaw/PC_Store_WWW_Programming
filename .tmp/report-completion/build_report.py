from pathlib import Path
from zipfile import ZipFile
from copy import deepcopy
import hashlib,json,math,re
from PIL import Image,ImageDraw,ImageFont
from docx import Document
from docx.shared import Inches,Pt,RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT,WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from report_data import U,RULES

B=Path(__file__).parent;FIG=B/'figures';FIG.mkdir(exist_ok=True)
SRC=Path('E:/WWW_PC_Store_Lan1.docx')
OUT=Path('E:/PC_Store_WWW_Programming/docs/reports/WWW_PC_Store_Hoan_chinh.docx')
FONT='C:/Windows/Fonts/arial.ttf';BOLD='C:/Windows/Fonts/arialbd.ttf'
def f(s=28,b=False):return ImageFont.truetype(BOLD if b else FONT,s)
BLUE='#91d5ee';BLACK='#202020'
def wrap(t,width,font):
    out=[]
    for line in str(t).split('\n'):
        cur=''
        for w in line.split():
            cand=(cur+' '+w).strip()
            if font.getlength(cand)>width and cur:out.append(cur);cur=w
            else:cur=cand
        out.append(cur)
    return out
def label(dr,xy,t,width=350,size=28,b=False):
    ff=f(size,b);lines=wrap(t,width,ff);h=size*1.2
    x,y=xy
    for j,line in enumerate(lines):dr.text((x,y+(j-(len(lines)-1)/2)*h),line,font=ff,fill=BLACK,anchor='mm')
def arrow(dr,points,dash=False,color=BLACK):
    if dash:
        for (x1,y1),(x2,y2) in zip(points,points[1:]):
            length=math.hypot(x2-x1,y2-y1)
            for k in range(0,int(length),15):
                a=k/max(length,1);b=min(k+8,length)/max(length,1)
                dr.line((x1+(x2-x1)*a,y1+(y2-y1)*a,x1+(x2-x1)*b,y1+(y2-y1)*b),fill=color,width=2)
    else:dr.line(points,fill=color,width=3)
    x,y=points[-1];px,py=points[-2];a=math.atan2(y-py,x-px)
    dr.polygon([(x,y),(x-14*math.cos(a-.43),y-14*math.sin(a-.43)),(x-14*math.cos(a+.43),y-14*math.sin(a+.43))],fill=color)
def end(dr,x,y):
    dr.ellipse((x-17,y-17,x+17,y+17),outline=BLACK,width=3);dr.ellipse((x-10,y-10,x+10,y+10),fill=BLACK)
def activity(u):
    im=Image.new('RGB',(1500,1440),'white');dr=ImageDraw.Draw(im)
    dr.rectangle((12,12,1488,1425),outline=BLACK,width=3);dr.line((500,12,500,1425),fill=BLACK,width=3);dr.line((12,75,1488,75),fill=BLACK,width=3)
    actor='Admin' if u['actor']=='Admin' else 'Khách hàng' if u['actor']=='Customer' else 'Người dùng'
    label(dr,(250,43),actor,size=32,b=True);label(dr,(995,43),'Hệ thống',size=32,b=True)
    dr.ellipse((237,98,263,124),fill=BLACK)
    prev=(250,124);y=185
    for i,(full,short) in enumerate(zip(u['flow'],u['short'])):
        if i==u['decision']:
            x=900
            arrow(dr,[prev,(prev[0],y),(x,y-35)])
            dr.polygon([(x,y-35),(x+48,y),(x,y+35),(x-48,y)],fill=BLUE,outline=BLACK,width=2)
            label(dr,(x-150,y-3),u['error'],width=220,size=25)
            arrow(dr,[(x+48,y),(1260,y),(1260,y+42)])
            label(dr,(1080,y-18),'Không',size=24)
            dr.rounded_rectangle((1120,y+42,1440,y+132),radius=18,fill='white',outline=BLACK,width=2)
            label(dr,(1280,y+87),'Thông báo lỗi\nKhông ghi thay đổi',width=300,size=25)
            arrow(dr,[(1280,y+132),(1280,y+165)]);end(dr,1280,y+184)
            prev=(x,y+35);label(dr,(x+35,y+53),'Có',size=24);y+=125
        isactor=full.startswith(('Khách hàng','Người dùng','Admin'))
        x=250 if isactor else 900
        top=y-42;bottom=y+42
        if prev[0]==x:arrow(dr,[prev,(x,top)])
        else:arrow(dr,[prev,(prev[0],top-16),(x,top-16),(x,top)])
        dr.rounded_rectangle((x-215,top,x+215,bottom),radius=20,fill=BLUE,outline=BLACK,width=2)
        label(dr,(x,y),f'{i+1}. {short}',width=402,size=28)
        prev=(x,bottom);y+=132
    arrow(dr,[prev,(prev[0],y-30)]);end(dr,prev[0],y-12)
    path=FIG/f'{u["id"]}-Activity.png';im.save(path);return path

def sequence(u):
    im=Image.new('RGB',(1600,1370),'white');dr=ImageDraw.Draw(im)
    names=[('Admin' if u['actor']=='Admin' else 'Người dùng'),'Giao diện',{'sales':'OrderController','catalog':'CatalogController','cart':'CartController'}[u['group']],{'sales':'OrderService','catalog':'CatalogService','cart':'CartService'}[u['group']],{'sales':'OrderRepository','catalog':'CatalogRepository','cart':'CartStorage'}[u['group']]]
    xs=[100,390,715,1040,1425]
    for j,(x,n) in enumerate(zip(xs,names)):
        if j==0:
            dr.ellipse((x-14,20,x+14,48),outline=BLACK,width=2);dr.line((x,48,x,88),fill=BLACK,width=2);dr.line((x-23,61,x+23,61),fill=BLACK,width=2);dr.line((x,88,x-20,112),fill=BLACK,width=2);dr.line((x,88,x+20,112),fill=BLACK,width=2)
            label(dr,(x,143),n,width=190,size=27)
        else:
            dr.rounded_rectangle((x-132,40,x+132,115),radius=10,fill=BLUE,outline=BLACK,width=2);label(dr,(x,78),n,width=250,size=26)
            label(dr,(x,140),['','«boundary»','«control»','«service»','«data access»'][j],size=24)
        for y in range(175,1335,18):dr.line((x,y,x,y+9),fill='#777',width=2)
        if j>0:dr.rectangle((x-7,205,x+7,1270),fill='#c8edfb',outline='#447383',width=2)
    s=u['seq'];messages=[(0,1,'1. '+s[3],False),(1,2,'2. Gửi yêu cầu và tham số',False),(2,3,'3. '+s[1],False),(3,4,'4. '+s[2],False),(4,3,'5. Dữ liệu hiện tại',True)]
    y=260
    for a,b,t,d in messages:
        width=abs(xs[a]-xs[b])-20;lines=wrap(t,width,f(25));cy=y-15-len(lines)*30/2
        arrow(dr,[(xs[a],y),(xs[b],y)],d);label(dr,((xs[a]+xs[b])/2,cy),t,width=width,size=25);y+=100
    dr.rectangle((25,700,1570,1320),outline=BLACK,width=2);dr.rectangle((25,700,100,740),fill='#eee',outline=BLACK,width=2);label(dr,(62,720),'alt',size=24,b=True)
    label(dr,(510,723),'[Yêu cầu hợp lệ]',width=380,size=25)
    tail=[(3,4,'6. '+s[4],False,810),(4,3,'7. Kết quả dữ liệu',True,910),(3,2,'8. Kết quả nghiệp vụ',True,990),(2,1,'9. Trả phản hồi',True,1065),(1,0,'10. Hiển thị kết quả',True,1135)]
    for a,b,t,d,y in tail:
        width=abs(xs[a]-xs[b])-20;lines=wrap(t,width,f(25));cy=y-15-len(lines)*30/2
        arrow(dr,[(xs[a],y),(xs[b],y)],d);label(dr,((xs[a]+xs[b])/2,cy),t,width=width,size=25)
    dr.line((25,1160,1570,1160),fill=BLACK,width=2)
    label(dr,(510,1185),'[Yêu cầu không hợp lệ]',width=430,size=25)
    arrow(dr,[(xs[3],1235),(xs[2],1235)],True);label(dr,((xs[3]+xs[2])/2,1207),'11. Lỗi nghiệp vụ',width=300,size=25)
    arrow(dr,[(xs[2],1300),(xs[1],1300)],True);label(dr,((xs[2]+xs[1])/2,1270),'12. Phản hồi lỗi',width=300,size=25)
    path=FIG/f'{u["id"]}-Sequence.png';im.save(path);return path

def overview():
    im=Image.new('RGB',(1700,1560),'white');dr=ImageDraw.Draw(im)
    dr.rectangle((280,35,1665,1530),outline=BLACK,width=3);label(dr,(980,70),'PC STORE',size=34,b=True)
    actors=[('Người truy cập',130,400),('Customer',130,915),('Admin',130,1320)]
    for n,x,y in actors:
        dr.ellipse((x-20,y-75,x+20,y-35),outline=BLACK,width=3);dr.line((x,y-35,x,y+25),fill=BLACK,width=3);dr.line((x-35,y-12,x+35,y-12),fill=BLACK,width=3);dr.line((x,y+25,x-35,y+75),fill=BLACK,width=3);dr.line((x,y+25,x+35,y+75),fill=BLACK,width=3);label(dr,(x,y+110),n,width=235,size=28,b=True)
    groups=[[u for u in U if u['actor']=='Guest hoặc Customer'],[u for u in U if u['actor']=='Customer'],[u for u in U if u['actor']=='Admin']]
    ellipses=[]
    for g,(n,ax,ay) in zip(groups,actors):
        idx=actors.index((n,ax,ay));start=[165,830,1240][idx]
        for k,u in enumerate(g):
            col=k%2;row=k//2;x=650+col*680;y=start+row*145
            if col==0:
                dr.line((ax+40,ay,x-250,y),fill='#666',width=2)
            else:
                dr.line([(ax+40,ay),(310,ay),(310,y-75),(1045,y-75),(1045,y),(x-250,y)],fill='#666',width=2)
            ellipses.append((x,y,u))
    for x,y,u in ellipses:
        dr.ellipse((x-250,y-57,x+250,y+57),fill='white',outline=BLACK,width=2)
        label(dr,(x,y),u['id']+'\n'+u['name'],width=450,size=29)
    im.save(FIG/'UseCase.png')

def erd():
    im=Image.new('RGB',(1600,1650),'white');dr=ImageDraw.Draw(im)
    boxes={'users':(30,60,['PK id','email UNIQUE','status, role']), 'carts':(580,60,['PK id','FK user_id UNIQUE','version']), 'cart_items':(1130,60,['PK cart_id, product_id','FK cart_id → carts','FK product_id → products','quantity']), 'categories':(30,630,['PK id','name, slug']), 'products':(580,600,['PK id','FK category_id','sku UNIQUE, slug UNIQUE','price, status','stock_on_hand','reserved_quantity']), 'product_specs':(1130,630,['PK FK product_id','cpu, gpu, ram_gb','storage_gb']), 'orders':(30,1150,['PK id','FK customer_id → users','order_code UNIQUE','status, payment_status','recipient, total_amount']), 'order_items':(580,1150,['PK id','FK order_id → orders','FK product_id → products','unit_price, quantity','snapshot sản phẩm']), 'order_status_history':(1130,1150,['PK id','FK order_id → orders','from_status, to_status','actor, created_at'])}
    edges=[([(460,155),(580,155)],'1 : 0..1'), ([(1010,155),(1130,155)],'1 : 0..*'), ([(1345,335),(1345,470),(800,470),(800,600)],'0..* : 1'), ([(460,730),(580,730)],'1 : 0..*'), ([(1010,730),(1130,730)],'1 : 0..1'), ([(120,290),(120,350),(15,350),(15,1100),(120,1100),(120,1150)],'1 : 0..*'), ([(460,1300),(580,1300)],'1 : 1..*'), ([(800,1150),(800,965)],'0..* : 1'), ([(250,1470),(250,1580),(1345,1580),(1345,1425)],'1 : 0..*')]
    for pts,t in edges:
        dr.line(pts,fill=BLACK,width=3)
        a,b=pts[0],pts[1];label(dr,((a[0]+b[0])/2,(a[1]+b[1])/2-22),t,width=200,size=24)
    for name,(x,y,rows) in boxes.items():
        h=95+len(rows)*45;dr.rectangle((x,y,x+430,y+h),fill='white',outline=BLACK,width=3);dr.rectangle((x,y,x+430,y+65),fill=BLUE,outline=BLACK,width=2);label(dr,(x+215,y+33),name,width=410,size=29,b=True)
        for k,t in enumerate(rows):dr.text((x+15,y+85+k*45),t,font=f(25),fill=BLACK)
    im.save(FIG/'ERD-core.png')

for u in U: activity(u);sequence(u)
overview();erd()
d=Document(SRC)
# The original cover and its native shapes, university logo, border and student table are retained.
body=d._element.body;cut=False
for e in list(body):
    if e.tag==qn('w:sectPr'):continue
    text=''.join(e.itertext())
    if 'MỤC LỤC' in text:cut=True
    if cut:body.remove(e)

for name in ['normal','Heading 1','Heading 2','Heading 3','Title']:
    st=d.styles[name];st.font.name='Times New Roman';st.font.color.rgb=RGBColor(0,0,0)
    st.font.size=Pt(13 if name in ['normal','Heading 2','Heading 3'] else 16)
    st.paragraph_format.space_after=Pt(6)
    if name.startswith('Heading'):st.paragraph_format.keep_with_next=True
normal=d.styles['normal'];normal.paragraph_format.line_spacing=1.15

def p(t='',bold=False,size=None,center=False):
    pp=d.add_paragraph(style='normal');pp.alignment=WD_ALIGN_PARAGRAPH.CENTER if center else WD_ALIGN_PARAGRAPH.JUSTIFY
    rr=pp.add_run(t);rr.bold=bold
    if size:rr.font.size=Pt(size)
    return pp
def h(t,level=1,new=False):
    pp=d.add_paragraph(t,style=f'Heading {level}');pp.paragraph_format.page_break_before=new;return pp
def cap(t):
    pp=p(t,size=11,center=True);pp.runs[0].italic=True;return pp
def table(headers,rows,widths=None):
    t=d.add_table(rows=1,cols=len(headers));t.alignment=WD_TABLE_ALIGNMENT.CENTER;t.autofit=False
    if widths:
        for col,w in zip(t.columns,widths):col.width=Inches(w)
    for c,txt in zip(t.rows[0].cells,headers):c.text=txt
    for row in rows:
        for c,txt in zip(t.add_row().cells,row):c.text=str(txt)
    borders=OxmlElement('w:tblBorders')
    for side in ['top','left','bottom','right','insideH','insideV']:
        x=OxmlElement('w:'+side);x.set(qn('w:val'),'single');x.set(qn('w:sz'),'5');x.set(qn('w:color'),'B5B5B5');borders.append(x)
    t._tbl.tblPr.append(borders)
    repeat=OxmlElement('w:tblHeader');t.rows[0]._tr.get_or_add_trPr().append(repeat)
    for j,row in enumerate(t.rows):
        no=OxmlElement('w:cantSplit');row._tr.get_or_add_trPr().append(no)
        for k,c in enumerate(row.cells):
            if widths:c.width=Inches(widths[k])
            c.vertical_alignment=WD_CELL_VERTICAL_ALIGNMENT.CENTER
            mar=OxmlElement('w:tcMar')
            for side in ['top','left','bottom','right']:
                e=OxmlElement('w:'+side);e.set(qn('w:w'),'75');e.set(qn('w:type'),'dxa');mar.append(e)
            c._tc.get_or_add_tcPr().append(mar)
            if j==0:
                sh=OxmlElement('w:shd');sh.set(qn('w:fill'),'E8E8E8');c._tc.get_or_add_tcPr().append(sh)
            for pp in c.paragraphs:
                pp.paragraph_format.space_after=Pt(2);pp.paragraph_format.line_spacing=1.05
                for rr in pp.runs:rr.font.name='Times New Roman';rr.font.size=Pt(11);rr.bold=(j==0)
    p('').paragraph_format.space_after=Pt(0)
    return t
def pic(path,w=6.3):
    pp=p(center=True);pp.paragraph_format.space_after=Pt(2);pp.add_run().add_picture(str(path),width=Inches(w));return pp
def page():d.add_page_break()

# Avoid retaining the source's blank trailing cover paragraph as a second page break.
last=body[-2] if len(body)>1 else None
if last is not None:
    # Cover is followed by the original explicit page-break paragraph; use it.
    hasbreak=bool(last.xpath('.//w:br[@w:type="page"]'))
else:hasbreak=False
if not hasbreak:page()
toc_title=d.add_paragraph('MỤC LỤC',style='Title');toc_title.alignment=WD_ALIGN_PARAGRAPH.CENTER
pp=p();pp.paragraph_format.space_after=Pt(0);pp.paragraph_format.line_spacing=Pt(1)
fld=OxmlElement('w:fldSimple');fld.set(qn('w:instr'),'TOC \\o "1-2" \\h \\z \\u');pp._p.append(fld)
h('LỜI MỞ ĐẦU',new=True)
p('PC Store được xây dựng nhằm hỗ trợ khách hàng tìm hiểu và đặt mua máy tính trực tuyến, đồng thời giúp cửa hàng quản lý thống nhất thông tin sản phẩm, giỏ hàng và đơn hàng. Đặc điểm của sản phẩm PC là có nhiều thông số kỹ thuật và giá trị giao dịch tương đối lớn; vì vậy, dữ liệu cấu hình, giá bán, khả năng cung ứng và thông tin nhận hàng cần được kiểm tra rõ ràng trước khi xác nhận mua.')
p('Báo cáo trình bày bài toán, yêu cầu, đặc tả chức năng và thiết kế cho website giới thiệu, bán máy PC trực tuyến. Phần phân tích tập trung vào 15 use case của danh mục, giỏ hàng và đơn hàng. Mỗi use case được mô tả bằng mục tiêu, tiền điều kiện, hậu điều kiện, luồng chính, luồng thay thế, sơ đồ Activity và sơ đồ Sequence. Phần thiết kế làm rõ kiến trúc, quan hệ dữ liệu và cách bảo đảm tính nhất quán giữa tồn kho và đơn hàng.')
p('Qua quá trình thực hiện, nhóm vận dụng kiến thức về Java, Spring MVC, quản lý phiên, phân quyền và xử lý dữ liệu giao dịch. Các phần mở rộng như tư vấn AI, thanh toán trực tuyến và hậu mãi được đặt trong mối liên hệ với luồng mua hàng. Kế hoạch kiểm thử đưa ra điều kiện nghiệm thu cụ thể; kết quả chạy kiểm thử cần được ghi nhận bằng bằng chứng riêng khi nghiệm thu hệ thống.')
p('Nhóm thực hiện cảm ơn giảng viên hướng dẫn ThS. Đặng Thị Thu Hà đã hỗ trợ trong quá trình học tập và thực hiện đề tài. Nhóm mong nhận được góp ý để tiếp tục hoàn thiện thiết kế và chất lượng ứng dụng.')

h('CHƯƠNG 1 GIỚI THIỆU',new=True)
h('1.1 Tổng quan',2)
p('Khách hàng mua PC thường cần đối chiếu cấu hình, giá và mục đích sử dụng trước khi lựa chọn. Cửa hàng cần quản lý sản phẩm, số lượng có thể bán và tiến trình đơn hàng để hạn chế sai lệch giữa thông tin công bố và dữ liệu thực tế. PC Store tổ chức các nghiệp vụ này thành một luồng từ duyệt catalog, chọn PC, quản lý giỏ đến xác nhận và theo dõi đơn.')
p('Ứng dụng có ba vai trò: Guest sử dụng các chức năng công khai; Customer mua và theo dõi đơn của mình; Admin quản lý catalog và nghiệp vụ được cấp quyền. Mã nguồn hiện tổ chức backend Java/Spring Boot và giao diện React. Báo cáo dùng mô hình phân lớp để diễn đạt trách nhiệm, đồng thời phân biệt yêu cầu thiết kế với kết quả kiểm thử triển khai.')
h('1.2 Mục tiêu đề tài',2)
for t in ['Cung cấp thông tin PC rõ ràng về tên, SKU, cấu hình, hình ảnh, giá và bảo hành; hỗ trợ tìm kiếm, lọc và xem chi tiết.', 'Cho phép thêm, sửa và xóa sản phẩm trong giỏ; tính tạm tính bằng giá hiện tại và cảnh báo khi PC không còn khả dụng.', 'Tạo đơn có dữ liệu lịch sử ổn định, kiểm tra lại tồn trước khi đặt và tránh tạo đơn lặp khi gửi lại yêu cầu.', 'Giúp khách hàng theo dõi và hủy đơn đúng điều kiện; quản trị viên cập nhật catalog theo phân quyền.', 'Vận dụng kiến trúc MVC và quản lý giao dịch để xây dựng ứng dụng có thể kiểm thử, bảo trì và mở rộng.']:p(t)
h('1.3 Phạm vi đề tài',2)
p('Phần phân tích chi tiết bao gồm 15 use case UC001 đến UC015 trong chương 2. Đối tượng mua chính là các sản phẩm PC đã được mô tả bằng cấu hình catalog. Mô hình nghiệp vụ xét một cửa hàng, một nguồn tồn kho và đơn vị tiền tệ VND. Việc xử lý linh kiện rời, cấu hình tự lắp và các tiện ích bổ sung có thể được triển khai ở những luồng mở rộng riêng.')
p('Tài khoản và xác thực là điều kiện nền cho các chức năng bảo vệ. Giỏ khách gắn với phiên; giỏ tài khoản được lưu bền và có cơ chế gộp khi đăng nhập. Luồng đặt hàng chính trong đặc tả dùng COD. VNPAY sandbox, tư vấn AI, bảo hành, quản lý serial, vận đơn và đối soát là các phần mở rộng; báo cáo không coi việc nêu thiết kế của các phần này là bằng chứng đã vận hành hoàn chỉnh.')
p('Ứng dụng không thay thế hệ thống kế toán, quản trị đa chi nhánh hoặc nền tảng logistics. Kế hoạch kiểm thử không tạo ra cam kết hiệu năng nếu chưa có phép đo trên môi trường xác định.')
h('1.4 Mô tả yêu cầu chức năng',2)
table(['Nhóm','Yêu cầu'],[
('Tra cứu PC','Xem danh sách và chi tiết; tìm theo tên/SKU; lọc theo danh mục, hãng, khoảng giá và thông số được hỗ trợ.'),('Quản trị PC','Thêm sản phẩm; cập nhật thông tin và cấu hình; thay đổi ACTIVE, INACTIVE, DISCONTINUED.'),('Giỏ hàng','Thêm PC, xem giỏ, cập nhật lượng, xóa dòng; đối chiếu giá và tồn hiện tại; không giữ hàng chỉ vì đã thêm giỏ.'),('Đơn hàng','Lập báo giá, xác nhận COD, tạo snapshot và giữ lượng; xem danh sách, chi tiết và hủy đơn khi đủ điều kiện.'),('Nền tảng và mở rộng','Xác thực, phân quyền, gộp giỏ; tư vấn AI và các tích hợp được mô tả tách khỏi 15 luồng cốt lõi.')],[1.3,5.2])
h('1.5 Mô tả yêu cầu phi chức năng',2,new=True)
for title,t in [('Tính đúng đắn','Giá trị tiền được xử lý bằng kiểu số thập phân chính xác. Tổng tiền và lượng giữ được tính phía máy chủ. Dữ liệu nhập không làm thay đổi quyền hoặc dữ liệu chủ sở hữu.'),('Bảo mật','Mật khẩu được băm; yêu cầu ghi dùng cookie cần CSRF theo cấu hình hệ thống. Kiểm tra quyền ở máy chủ, bảo vệ session và không trả stack trace hay thông tin bí mật ra giao diện.'),('Độ tin cậy','Tạo/hủy đơn có giao dịch nguyên tử; khóa bản ghi phù hợp và dùng khóa chống lặp. Ghi nhật ký nghiệp vụ có mã truy vết nhưng không ghi mật khẩu, token hoặc OTP.'),('Khả năng sử dụng','Giao diện tiếng Việt, thích ứng màn hình; có trạng thái tải, rỗng, lỗi và thành công. Biểu mẫu giữ nội dung hợp lệ khi có lỗi và hiển thị rõ giá, phí cùng tổng tiền.'),('Hiệu năng và khả năng bảo trì','Danh sách có phân trang và giới hạn kích thước. Chỉ mục theo truy vấn thực tế; đánh giá tốc độ bằng đo kiểm. Controller xử lý HTTP, service xử lý nghiệp vụ và repository truy cập dữ liệu.')]:
    p(title,bold=True);p(t)

h('CHƯƠNG 2 PHÂN TÍCH',new=True)
h('2.1 Mô hình Use case',2)
p('Sơ đồ dưới đây thể hiện đúng 15 mục tiêu thuộc phạm vi phân tích. Người truy cập đại diện cho khả năng dùng chung của Guest và Customer; các chức năng bảo vệ vẫn kiểm tra phiên và quyền riêng. Đăng nhập được mô tả bằng tiền điều kiện để tránh biến mọi thao tác thành quan hệ include với chức năng đăng nhập.')
pic(FIG/'UseCase.png',6.2);cap('Hình 1 Sơ đồ Use case của 15 chức năng cốt lõi')
h('2.2 Danh sách các tác nhân và mô tả',2,new=True)
table(['Tác nhân','Vai trò và quyền'],[('Guest','Chưa đăng nhập; xem, tìm, lọc PC và thao tác giỏ phiên.'),('Customer','Sử dụng chức năng công khai; đặt, xem và hủy các đơn thuộc tài khoản của mình.'),('Admin','Quản lý thông tin và trạng thái PC theo quyền quản trị. Quyền khách hàng chỉ áp dụng khi luồng cho phép.'),('Dịch vụ ngoài','Chỉ tham gia các luồng mở rộng như AI hoặc cổng thanh toán; không phải tác nhân của mọi use case.')],[1.2,5.3])
h('2.3 Danh sách Use case và mô tả',2)
cap('Bảng 1 Danh sách 15 use case')
table(['Mã','Tên use case','Tác nhân'],[(u['id'],u['name'],u['actor']) for u in U],[.75,3.8,1.95])
h('2.4 Quy tắc nghiệp vụ dùng chung',2,new=True)
p('Các mã BR được tham chiếu trong bảng đặc tả để bảo đảm phần chữ và sơ đồ sử dụng cùng quy tắc. Trạng thái và số lượng được phân biệt rõ để tránh hiểu rằng chỉ đổi nhãn hiển thị là đã thay đổi tồn kho.')
table(['Mã','Quy tắc','Nội dung'],RULES,[.65,1.35,4.5])
h('2.5 Đặc tả các yêu cầu chức năng',2,new=True)
p('Mỗi use case gồm một trang đặc tả, một sơ đồ Activity và một sơ đồ Sequence. Số bước trong Activity liên kết với luồng chính của bảng đặc tả. Sequence thể hiện tương tác ở mức thiết kế; tên thành phần biểu thị trách nhiệm và có thể được ánh xạ sang lớp cụ thể khi triển khai.')
p('Trong Activity, nhánh Không dẫn đến phản hồi lỗi và kết thúc lần thực hiện không thành công; người dùng có thể sửa dữ liệu và khởi tạo lại theo luồng thay thế. Trong Sequence, mũi tên liền là lời gọi, nét đứt là phản hồi; khung alt phân biệt yêu cầu hợp lệ và không hợp lệ. Các lỗi quyền và dữ liệu luôn được kiểm tra trước tác động ghi tương ứng.')
fig=2
for k,u in enumerate(U,1):
    h(f'2.5.{k} {u["id"]} {u["name"]}',3,new=True)
    cap(f'Bảng {k+1} Đặc tả {u["id"]}')
    table(['Thuộc tính','Nội dung'],[('Tên use case',u['name']),('Mục tiêu',u['goal']),('Tác nhân',u['actor']),('Tiền điều kiện',u['pre']),('Hậu điều kiện',u['post']),('Quy tắc liên quan',u['rules'])],[1.2,5.3])
    p('Luồng sự kiện chính',bold=True,size=12)
    for i,t in enumerate(u['flow'],1):p(f'{i}. {t}',size=11).paragraph_format.space_after=Pt(3)
    p('Luồng thay thế và ngoại lệ',bold=True,size=12)
    for t in u['alt']:p(t,size=11).paragraph_format.space_after=Pt(3)
    h(f'{u["id"]} Sơ đồ Activity',3,new=True)
    pic(FIG/f'{u["id"]}-Activity.png',6.25);cap(f'Hình {fig} Activity {u["name"]}');fig+=1
    p('Các bước thành công được đọc từ trên xuống. Nhánh kiểm tra hợp lệ tách phản hồi lỗi trước khi thực hiện phần ghi hoặc công bố kết quả tương ứng.',size=11)
    h(f'{u["id"]} Sơ đồ Sequence',3,new=True)
    pic(FIG/f'{u["id"]}-Sequence.png',6.35);cap(f'Hình {fig} Sequence {u["name"]}');fig+=1
    p('Giao diện tiếp nhận thao tác và hiển thị kết quả; controller tiếp nhận yêu cầu, service áp dụng quy tắc, lớp truy cập dữ liệu đọc hoặc lưu trạng thái. CartStorage đại diện cho lưu phiên của Guest hoặc kho dữ liệu giỏ tài khoản. Lỗi nghiệp vụ được chuyển về giao diện mà không công bố chi tiết kỹ thuật.',size=11)

h('CHƯƠNG 3 THIẾT KẾ HỆ THỐNG',new=True)
h('3.1 Kiến trúc và phân chia trách nhiệm',2)
p('Hệ thống được tổ chức theo các module nghiệp vụ trong một backend Spring Boot. Giao diện React gọi các API qua HTTP; Spring MVC định tuyến đến controller. Service kiểm tra nghiệp vụ và xác định ranh giới giao dịch. Repository dùng JPA hoặc SQL có tham số để truy cập PostgreSQL. Thiết kế này cho phép tách trách nhiệm mà vẫn xử lý đơn và lượng giữ trong cùng cơ sở dữ liệu.')
table(['Thành phần','Trách nhiệm','Liên hệ use case'],[('Identity','Xác thực, phiên, phân quyền và định danh tài khoản.','Tiền điều kiện các chức năng bảo vệ'),('Catalog','Thông tin PC, cấu hình, danh mục và trạng thái công bố.','UC004, UC005, UC006, UC010, UC011, UC012, UC014'),('Cart','Giỏ khách, giỏ tài khoản, số lượng, phiên bản và gộp giỏ.','UC007, UC008, UC009, UC015'),('Sales','Báo giá, đơn hàng, snapshot, giữ lượng và lịch sử.','UC001, UC002, UC003, UC013'),('AI và tích hợp','Tìm kiếm ngữ nghĩa, tư vấn; tích hợp thanh toán và hậu mãi theo phạm vi mở rộng.','Bổ trợ ngoài 15 use case cốt lõi')],[1.05,3.4,2.05])
h('3.2 Thiết kế dữ liệu cốt lõi',2)
p('Mô hình sau là thiết kế logic phục vụ các use case đã đặc tả, không phải bản liệt kê toàn bộ bảng vật lý của hệ thống. users, catalog, giỏ và đơn là các nhóm dữ liệu chính. Dòng giỏ tham chiếu PC hiện tại; dòng đơn giữ dữ liệu mua hàng lịch sử. Sơ đồ dùng nhãn bội số 1, 0..1, 0..* và 1..*; PK là khóa chính, FK là khóa ngoại.')
page();pic(FIG/'ERD-core.png',6.35);cap(f'Hình {fig} Quan hệ dữ liệu cốt lõi của catalog giỏ và đơn hàng');fig+=1
p('Một tài khoản có tối đa một giỏ lưu bền và có thể có nhiều đơn. Mỗi đơn thành công có ít nhất một dòng hàng. Một PC có thể xuất hiện trong nhiều dòng giỏ và dòng đơn. Trường hợp Guest không tạo bản ghi users cho mỗi phiên; giỏ Guest được lưu qua cơ chế phiên. Nhật ký trạng thái đơn giữ thứ tự các chuyển trạng thái đã cam kết.',size=11)
h('3.3 Từ điển dữ liệu rút gọn',2,new=True)
p('Các trường dưới đây mô tả ý nghĩa logic và ràng buộc cần bảo vệ. Kiểu vật lý, tên cột bổ sung và chiến lược migration phải thống nhất với schema triển khai; không tự suy ra có thể dựng database mới từ mọi migration cũ.')
table(['Nhóm dữ liệu','Trường chính','Ràng buộc và ý nghĩa'],[
('users','id; email; password_hash; status; role','PK định danh; email duy nhất khi có; chỉ lưu mật khẩu đã băm; tài khoản ACTIVE mới thực hiện luồng bảo vệ.'),
('categories','id; name; slug','PK; slug duy nhất; một loại có nhiều sản phẩm.'),
('products','id; category_id; sku; slug; name; price; status','PK; FK danh mục; SKU/slug duy nhất; giá không âm; trạng thái thuộc tập cho phép.'),
('products tồn kho','stock_on_hand; reserved_quantity; version','Số nguyên không âm; reserved_quantity không vượt stock_on_hand; phiên bản phát hiện xung đột khi dùng optimistic locking.'),
('product_specs','product_id; cpu; gpu; ram_gb; storage_gb; motherboard; psu','Quan hệ tối đa một cấu hình trên PC; đơn vị RAM và lưu trữ thống nhất; không tự bổ sung thông số chưa có.'),
('carts','id; user_id; version; created_at; updated_at','Một giỏ lưu bền trên mỗi user; phiên bản tăng sau thay đổi có hiệu lực.'),
('cart_items','cart_id; product_id; quantity','FK giỏ và PC; một dòng cho mỗi PC trong giỏ; số lượng nguyên 1 đến 99.'),
('orders','id; order_code; customer_id; status; payment_status; total_amount','Mã đơn duy nhất; FK khách; địa chỉ và người nhận lưu theo thời điểm đặt; tổng tiền do máy chủ tính.'),
('order_items','id; order_id; product_id; unit_price; quantity; snapshot','FK đơn và sản phẩm; lượng dương; snapshot bảo toàn tên, SKU, giá và cấu hình cần thiết của giao dịch.'),
('order_status_history','id; order_id; from_status; to_status; actor; created_at','Lưu chuyển trạng thái, người thực hiện, thời điểm và lý do; không thay bằng một nhãn trạng thái duy nhất trên giao diện.')],[1.2,2.3,3])
h('3.4 Thiết kế giao dịch và vòng đời đơn',2,new=True)
p('Bước xem giỏ chỉ đọc giá và lượng có thể bán. Bước lập báo giá kiểm tra dữ liệu nhận hàng và tính phí nhưng chưa thay cho quyết định đặt hàng cuối cùng. Khi xác nhận, hệ thống kiểm tra chủ sở hữu, phiên bản giỏ, hạn báo giá và khóa chống lặp, sau đó khóa các PC theo thứ tự ổn định. Nếu bất kỳ dòng nào không hợp lệ, toàn bộ thao tác bị từ chối để người dùng xác nhận lại.')
p('Trong giao dịch tạo đơn, hệ thống lưu đơn, snapshot các dòng, cập nhật reserved_quantity và ghi lịch sử. Mã đơn và kết quả chống lặp phải gắn với người dùng hiện tại. Phản hồi bị mất sau khi commit không được làm phát sinh một đơn mới nếu khách gửi lại cùng yêu cầu hợp lệ.')
table(['Trạng thái','Ý nghĩa','Chuyển tiếp chính'],[('PENDING_CONFIRMATION','Đơn COD chờ quản trị viên tiếp nhận.','CONFIRMED hoặc CANCELLED'),('CONFIRMED','Đơn đã được xác nhận.','PROCESSING hoặc SHIPPING theo luật quản trị'),('PROCESSING','Đang chuẩn bị đơn.','SHIPPING; hủy quản trị nếu chính sách cho phép'),('SHIPPING','Đang giao hàng.','DELIVERED hoặc COMPLETED theo luồng hiện tại'),('DELIVERED / COMPLETED','Đã giao hoặc hoàn tất nghiệp vụ.','Không cho khách hủy qua UC013'),('CANCELLED / EXPIRED','Đã hủy hoặc hết hiệu lực theo luồng tương ứng.','Không giải phóng lượng giữ thêm lần nữa')],[1.65,2.3,2.55])
p('PENDING_PAYMENT thuộc luồng thanh toán trực tuyến mở rộng. Khi hủy đơn đang giữ hàng, hệ thống giảm lượng giữ trong cùng giao dịch với thay đổi trạng thái. Việc tiêu thụ hàng khi hoàn tất giao cần thống nhất với chuyển trạng thái thực tế của service; không dùng thao tác sửa giỏ để điều chỉnh tồn của đơn đã tạo.')
h('3.5 Thiết kế giao diện và xử lý lỗi',2,new=True)
p('Các màn hình chính gồm catalog, chi tiết PC, giỏ hàng, checkout, danh sách đơn, chi tiết đơn và các biểu mẫu quản trị PC. Mỗi màn hình có nhãn dữ liệu, trạng thái tải và thông báo hành động rõ ràng. Form quản trị phân biệt trạng thái kinh doanh với số lượng tồn; màn hình checkout công bố giá, phí và tổng tiền trước nút xác nhận.')
p('Lỗi nhập liệu được gắn với trường cần sửa. Xung đột phiên bản yêu cầu tải lại dữ liệu hiện tại. Truy cập trái quyền bị chặn trước khi đọc chi tiết nhạy cảm hoặc ghi dữ liệu. Lỗi hệ thống trả thông điệp ngắn kèm mã truy vết; log nội bộ có thể dùng để điều tra mà không chứa thông tin bí mật.')

h('CHƯƠNG 4 KẾ HOẠCH KIỂM THỬ VÀ NGHIỆM THU',new=True)
h('4.1 Phạm vi và phương pháp',2)
p('Kiểm thử tập trung vào các quy tắc ảnh hưởng đến tiền, tồn, quyền sở hữu và tính chống lặp. Kiểm thử đơn vị áp dụng cho tính tạm tính, kiểm tra giới hạn và chuyển trạng thái. Kiểm thử tích hợp dùng database thử nghiệm riêng để kiểm tra rollback, khóa và lưu giỏ. Kiểm thử giao diện xác nhận thao tác, cảnh báo và trạng thái rỗng.')
p('Các trường hợp dưới đây là kế hoạch nghiệm thu và kết quả mong đợi, không phải kết quả đã chạy. Khi thực hiện cần lưu phiên bản mã nguồn, môi trường, dữ liệu đầu vào, thời điểm, trạng thái thực tế và bằng chứng. Không sử dụng database ứng dụng có dữ liệu thật để chạy bài kiểm thử phá vỡ hoặc thay đổi tồn.')
h('4.2 Ca kiểm thử theo use case',2)
tests=[('TC01','UC001','Đặt COD với giỏ, địa chỉ và báo giá hợp lệ.','Một đơn được tạo; snapshot đúng; lượng giữ tăng đúng lượng.'),('TC02','UC001','Gửi lại cùng khóa sau khi đơn đã commit.','Trả đơn cũ, không nhân đôi đơn hoặc lượng giữ.'),('TC03','UC002','Lọc và phân trang danh sách đơn.','Chỉ có đơn của tài khoản hiện tại; trang và bộ lọc hợp lệ.'),('TC04','UC003','Sửa URL sang mã đơn tài khoản khác.','Không trả chi tiết đơn trái quyền.'),('TC05','UC004','Tạo PC mới và thử trùng SKU/slug.','Dữ liệu hợp lệ được lưu; dữ liệu trùng bị từ chối.'),('TC06','UC005','Sửa giá PC đã xuất hiện trong đơn.','Catalog đổi; giá snapshot của đơn cũ giữ nguyên.'),('TC07','UC006','Mở catalog và thử trang không có dữ liệu.','Chỉ PC được công bố; có trạng thái rỗng hợp lệ.'),('TC08','UC007','Thêm cùng PC rồi thử vượt 99 hoặc quá tồn.','Cộng lượng đúng một lần; vượt giới hạn bị từ chối.'),('TC09','UC008','Mở giỏ sau khi PC ngừng bán hoặc giá đổi.','Đọc lại giá và hiển thị cảnh báo; không giữ hàng.'),('TC10','UC009','Nhập 0, số âm, số thập phân và phiên bản cũ.','Từ chối dữ liệu sai; xung đột không ghi đè giỏ mới.'),('TC11','UC010','Đổi trạng thái hợp lệ và gửi giá trị ngoài enum.','Lưu giá trị hợp lệ; lỗi giữ dữ liệu trước đó.'),('TC12','UC011','Tìm tên/SKU có và không có kết quả.','Kết quả đúng điều kiện; trạng thái rỗng rõ ràng.'),('TC13','UC012','Lọc kết hợp và nhập min lớn hơn max.','Kết quả thỏa tiêu chí; khoảng sai có thông báo.'),('TC14','UC013','Hủy đơn chờ xử lý, rồi gửi lại yêu cầu hủy.','CANCELLED; giải phóng lượng giữ đúng một lần.'),('TC15','UC014','Mở PC ACTIVE, hết hàng và không tồn tại.','Chi tiết phù hợp; chặn mua không hợp lệ; xử lý không tìm thấy.'),('TC16','UC015','Xóa dòng cuối trong giỏ.','Giỏ rỗng, tổng bằng 0; tồn không thay đổi.'),('TC17','UC001/013','Gây lỗi ghi giữa transaction hoặc gửi hai yêu cầu đồng thời.','Không có đơn/giữ hàng một phần; tổng lượng giữ nhất quán.'),('TC18','Các UC Admin','Gọi API quản trị bằng Guest/Customer.','Bị chặn ở máy chủ; không có thay đổi catalog.')]
table(['Mã','Liên quan','Tình huống','Kết quả mong đợi'],tests,[.55,.85,2.6,2.5])
h('4.3 Tiêu chí nghiệm thu',2)
p('Tất cả luồng chính của 15 use case có bằng chứng thực hiện; các nhánh sai dữ liệu, trái quyền, hết hàng và sửa đồng thời được kiểm tra. Dữ liệu sản phẩm, giỏ và đơn khớp giữa giao diện với database sau commit. Không còn lỗi nghiêm trọng gây lộ dữ liệu khách, tạo đơn trùng hoặc lệch lượng giữ. Các mục chưa đáp ứng phải có mô tả lỗi và kế hoạch xử lý trước khi xác nhận hoàn tất.')

h('CHƯƠNG 5 KẾT LUẬN VÀ HƯỚNG PHÁT TRIỂN',new=True)
h('5.1 Kết luận',2)
p('Thiết kế PC Store đã xác định được các tác nhân, ranh giới chức năng và dữ liệu cốt lõi cho website giới thiệu, bán PC trực tuyến. Mười lăm use case được liên kết với bảng đặc tả, Activity và Sequence để làm rõ thao tác người dùng, xử lý của hệ thống và trách nhiệm của từng lớp. Các quy tắc quan trọng gồm phân quyền, quyền sở hữu, dữ liệu lịch sử, kiểm tra tồn tại thời điểm đặt và xử lý yêu cầu lặp.')
p('Mô hình phân lớp cùng các giao dịch tạo/hủy đơn tạo cơ sở để hiện thực và kiểm tra tính nhất quán. Bộ ca nghiệm thu giúp đối chiếu hành vi mong đợi với hệ thống chạy thực tế. Kết luận về mức hoàn thành triển khai cần dựa trên kết quả chạy các ca kiểm thử và bằng chứng được ghi nhận.')
h('5.2 Hạn chế và hướng phát triển',2)
p('Các tích hợp thanh toán trực tuyến, tư vấn AI và hậu mãi cần đặc tả sâu hơn về tình huống lỗi, dữ liệu và kiểm thử. Các migration lịch sử cần được rà soát để có baseline nhất quán cho môi trường mới. Chỉ mục, bộ nhớ đệm và giới hạn truy vấn cần được điều chỉnh sau khi có dữ liệu đo tải đại diện.')
p('Các bước phát triển tiếp theo gồm hoàn thiện tìm kiếm theo nhu cầu với giải thích có căn cứ; kiểm tra giá và tồn trước mỗi đề xuất mua; bổ sung luồng thanh toán sandbox có xác thực callback; nâng độ phủ kiểm thử giao dịch và xung đột; chuẩn hóa theo dõi bảo hành theo phạm vi nhóm lựa chọn. Mỗi phần mở rộng cần duy trì các nguyên tắc quyền sở hữu và bảo toàn dữ liệu lịch sử đã xác định.')
h('TÀI LIỆU THAM KHẢO',new=True)
for t in ['[1] Nhóm 16. WWW PC Store Lần 1. Tài liệu báo cáo và phong cách sơ đồ được cung cấp.', '[2] Nhóm 16. Mã nguồn PC Store. Các module catalog, cart, identity, sales và giao diện frontend trong repository của đồ án.', '[3] Nhóm 16. docs/reports/ORDER_FEATURE_IMPLEMENTATION.md. Mô tả luồng đặt hàng và điều kiện kiểm thử.', '[4] Nhóm 16. docs/reports/CART_FEATURE_IMPLEMENTATION.md. Mô tả giỏ khách, giỏ tài khoản và kiểm tra giới hạn.', '[5] Nhóm 16. docs/requirements/FUNCTIONAL_SPECIFICATION.md và BUSINESS_RULES.md. Tài liệu phân tích tham chiếu; đối chiếu với phạm vi 15 use case trong báo cáo này.', '[6] Nhóm 16. docs/AI.md. Cấu hình tìm kiếm và tư vấn AI của dự án.']:p(t,size=12)

settings=d.settings.element;up=OxmlElement('w:updateFields');up.set(qn('w:val'),'true');settings.append(up)
# Add unobtrusive page numbers; this is required by the expanded TOC.
footer=d.sections[0].footer.paragraphs[0];footer.alignment=WD_ALIGN_PARAGRAPH.CENTER
rr=footer.add_run();fld=OxmlElement('w:fldSimple');fld.set(qn('w:instr'),'PAGE');rr._r.addnext(fld)
d.save(OUT)
with ZipFile(SRC) as a,ZipFile(OUT) as b:
    preserved=[n for n in a.namelist() if n in b.namelist() and a.read(n)==b.read(n)]
    lost=[n for n in a.namelist() if n not in b.namelist()]
audit={'source_sha256':hashlib.sha256(SRC.read_bytes()).hexdigest(),'output':str(OUT),'usecases':len(U),'figures':32,'preserved_parts':preserved,'missing_parts':lost}
(B/'build-audit.json').write_text(json.dumps(audit,ensure_ascii=False,indent=2),encoding='utf8')
print(json.dumps(audit,ensure_ascii=False))
