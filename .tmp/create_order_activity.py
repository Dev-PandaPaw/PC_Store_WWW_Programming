from pathlib import Path
import xml.etree.ElementTree as E
from html import escape

out = Path('docs/architecture/diagrams')
out.mkdir(parents=True, exist_ok=True)
mx = E.Element('mxfile', host='app.diagrams.net', type='device')
page = E.SubElement(mx, 'diagram', id='order-activity', name='Activity Đặt hàng')
model = E.SubElement(page, 'mxGraphModel', dx='1400', dy='1800', grid='1', gridSize='10', guides='1', tooltips='1', connect='1', arrows='1', fold='1', page='1', pageScale='1', pageWidth='1400', pageHeight='1800', math='0', shadow='0')
root = E.SubElement(model, 'root')
E.SubElement(root, 'mxCell', id='0')
E.SubElement(root, 'mxCell', id='1', parent='0')
svg = ['<svg xmlns="http://www.w3.org/2000/svg" width="1400" height="1800" viewBox="0 0 1400 1800"><defs><marker id="arrow" markerWidth="10" markerHeight="8" refX="9" refY="4" orient="auto"><path d="M0 0 L10 4 L0 8 Z" fill="#222"/></marker></defs><rect width="1400" height="1800" fill="white"/>']
nodes = {}
def vertex(i, text, x, y, w, h, shape='box', parent='1'):
    styles = {
      'box':'rounded=1;arcSize=18;whiteSpace=wrap;html=0;fillColor=#92d5e8;strokeColor=#222222;fontSize=18;fontFamily=Arial;',
      'error':'rounded=1;arcSize=18;whiteSpace=wrap;html=0;fillColor=#ffffff;strokeColor=#222222;fontSize=17;fontFamily=Arial;',
      'decision':'rhombus;whiteSpace=wrap;html=0;fillColor=#92d5e8;strokeColor=#222222;fontSize=17;fontFamily=Arial;',
      'start':'ellipse;fillColor=#222222;strokeColor=#222222;',
      'end':'ellipse;shape=doubleEllipse;fillColor=#222222;strokeColor=#222222;',
      'lane':'swimlane;horizontal=1;startSize=55;fillColor=#ffffff;swimlaneFillColor=#ffffff;strokeColor=#222222;fontStyle=1;fontSize=24;fontFamily=Arial;collapsible=0;'
    }
    cell=E.SubElement(root,'mxCell',id=i,value=text,style=styles[shape],vertex='1',parent=parent)
    E.SubElement(cell,'mxGeometry',x=str(x),y=str(y),width=str(w),height=str(h),attrib={'as':'geometry'})
    nodes[i]=(x,y,w,h)
    if shape=='lane':
        svg.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" fill="none" stroke="#222" stroke-width="2"/><path d="M{x} {y+55} H{x+w}" stroke="#222"/>')
        svg.append(f'<text x="{x+w/2}" y="{y+36}" font-family="Arial" font-size="24" font-weight="bold" text-anchor="middle">{escape(text)}</text>')
        return
    fill='#fff' if shape=='error' else '#92d5e8'
    if shape in ('start','end'):
        cx,cy=x+w/2,y+h/2
        svg.append(f'<circle cx="{cx}" cy="{cy}" r="{w/2}" fill="white" stroke="#222" stroke-width="2"/>' if shape=='end' else '')
        svg.append(f'<circle cx="{cx}" cy="{cy}" r="{w/2-4 if shape=="end" else w/2}" fill="#222"/>')
    elif shape=='decision':
        svg.append(f'<polygon points="{x+w/2},{y} {x+w},{y+h/2} {x+w/2},{y+h} {x},{y+h/2}" fill="{fill}" stroke="#222"/>')
    else:
        svg.append(f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="13" fill="{fill}" stroke="#222"/>')
    lines=text.split('\n')
    for n,line in enumerate(lines):
        svg.append(f'<text x="{x+w/2}" y="{y+h/2+(n-(len(lines)-1)/2)*23+6}" font-family="Arial" font-size="{17 if shape in ("error","decision") else 18}" text-anchor="middle">{escape(line)}</text>')

vertex('customer','Khách hàng',10,10,440,1770,'lane')
vertex('system','Hệ thống',450,10,940,1770,'lane')
vertex('start','',220,80,20,20,'start')
vertex('open','1. Chọn sản phẩm trong giỏ\nvà mở thanh toán',60,125,340,65)
vertex('auth','Đã đăng\nnhập?',710,215,180,100,'decision')
vertex('login','Đăng nhập thành công',60,235,340,60)
vertex('form','2. Hiển thị sản phẩm đã chọn\nvà form nhận hàng',620,355,360,65)
vertex('input','3. Nhập thông tin nhận hàng;\nchọn giao hàng, mã giảm giá\nvà COD hoặc VNPAY',50,475,360,90)
vertex('check','4. Kiểm tra thông tin, giá,\ntồn kho và mã giảm giá',620,595,360,65)
vertex('valid','Thông tin\nhợp lệ?',710,700,180,100,'decision')
vertex('invalid','Thông báo lỗi; giữ dữ liệu\nđể khách chỉnh sửa',1060,720,290,65,'error')
vertex('summary','5. Tính và hiển thị tiền hàng,\nphí giao, giảm giá, tổng tiền',620,845,360,65)
vertex('confirm','6. Kiểm tra lại thông tin\nvà xác nhận đặt hàng',60,950,340,65)
vertex('recheck','7. Kiểm tra lại quyền, hiệu lực\nxác nhận, giá và tồn kho;\nkiểm tra yêu cầu lặp',620,1060,360,85)
vertex('ready','Đủ điều kiện\ntạo đơn mới?',710,1185,180,100,'decision')
vertex('failure','Thông báo lỗi; không tạo đơn\nKhông ghi thay đổi dở dang',1060,1200,290,65,'error')
vertex('errorend','',1193,1310,24,24,'end')
vertex('create','8. Tạo đơn, chi tiết và giữ hàng\ntrong cùng giao dịch',620,1330,360,65)
vertex('cart','9. Trừ số lượng đã mua khỏi giỏ;\ngiữ các sản phẩm chưa mua',620,1435,360,65)
vertex('method','Phương thức\nthanh toán?',710,1540,180,100,'decision')
vertex('cod','10a. Hiển thị mã đơn thành công\nTrạng thái: Chờ xác nhận',480,1680,400,65)
vertex('vnpay','10b. Chuyển đến VNPAY sandbox\nTrạng thái: Chờ thanh toán',950,1680,400,65)
vertex('endcod','',668,1750,24,24,'end')
vertex('endvn','',1138,1750,24,24,'end')

def edge(i, source, target, pts, label='', entry=(.5,0), exit=(.5,1), labelpos=None):
    style=f'edgeStyle=orthogonalEdgeStyle;rounded=0;html=0;endArrow=block;endFill=1;strokeColor=#222222;fontSize=16;fontFamily=Arial;labelBackgroundColor=#ffffff;exitX={exit[0]};exitY={exit[1]};exitDx=0;exitDy=0;entryX={entry[0]};entryY={entry[1]};entryDx=0;entryDy=0;'
    cell=E.SubElement(root,'mxCell',id=i,value=label,style=style,edge='1',parent='1',source=source,target=target)
    geo=E.SubElement(cell,'mxGeometry',relative='1',attrib={'as':'geometry'})
    if len(pts)>2:
        arr=E.SubElement(geo,'Array',attrib={'as':'points'})
        for x,y in pts[1:-1]: E.SubElement(arr,'mxPoint',x=str(x),y=str(y))
    svg.append('<polyline points="'+' '.join(f'{x},{y}' for x,y in pts)+'" fill="none" stroke="#222" stroke-width="1.7" marker-end="url(#arrow)"/>')
    if label:
        x,y=labelpos or pts[len(pts)//2]
        svg.append(f'<text x="{x}" y="{y-8}" font-family="Arial" font-size="16" text-anchor="middle" stroke="white" stroke-width="5" paint-order="stroke">{escape(label)}</text>')

edge('e1','start','open',[(230,100),(230,125)])
edge('e2','open','auth',[(230,190),(230,205),(800,205),(800,215)])
edge('e3','auth','form',[(800,315),(800,355)],'Có',labelpos=(825,342))
edge('e4','auth','login',[(710,265),(400,265)],'Không',exit=(0,.5),entry=(1,.5),labelpos=(550,265))
edge('e5','login','form',[(230,295),(230,330),(800,330),(800,355)])
edge('e6','form','input',[(800,420),(800,450),(230,450),(230,475)])
edge('e7','input','check',[(230,565),(230,580),(800,580),(800,595)])
edge('e8','check','valid',[(800,660),(800,700)])
edge('e9','valid','invalid',[(890,750),(1060,750)],'Không',exit=(1,.5),entry=(0,.5),labelpos=(975,750))
edge('e10','invalid','input',[(1205,720),(1205,450),(230,450),(230,475)],entry=(.5,0),exit=(.5,0))
edge('e11','valid','summary',[(800,800),(800,845)],'Có',labelpos=(825,830))
edge('e12','summary','confirm',[(800,910),(800,930),(230,930),(230,950)])
edge('e13','confirm','recheck',[(230,1015),(230,1040),(800,1040),(800,1060)])
edge('e14','recheck','ready',[(800,1145),(800,1185)])
edge('e15','ready','failure',[(890,1235),(1060,1235)],'Không',exit=(1,.5),entry=(0,.5),labelpos=(975,1235))
edge('e16','failure','errorend',[(1205,1265),(1205,1310)])
edge('e17','ready','create',[(800,1285),(800,1330)],'Có',labelpos=(825,1315))
edge('e18','create','cart',[(800,1395),(800,1435)])
edge('e19','cart','method',[(800,1500),(800,1540)])
edge('e20','method','cod',[(710,1590),(680,1590),(680,1680)],'COD',exit=(0,.5),labelpos=(655,1630))
edge('e21','method','vnpay',[(890,1590),(1150,1590),(1150,1680)],'VNPAY',exit=(1,.5),labelpos=(1120,1590))
edge('e22','cod','endcod',[(680,1745),(680,1750)])
edge('e23','vnpay','endvn',[(1150,1745),(1150,1750)])
E.indent(mx)
E.ElementTree(mx).write(out/'ACT-Dat-hang.drawio',encoding='utf-8',xml_declaration=True)
svg.append('</svg>')
(out/'ACT-Dat-hang.svg').write_text('\n'.join(svg),encoding='utf-8')
parsed=E.parse(out/'ACT-Dat-hang.drawio')
ids={c.get('id') for c in parsed.iter('mxCell')}
for c in parsed.iter('mxCell'):
    if c.get('edge')=='1': assert c.get('source') in ids and c.get('target') in ids
print('Created editable drawio and SVG; validated',len(ids),'cells.')

