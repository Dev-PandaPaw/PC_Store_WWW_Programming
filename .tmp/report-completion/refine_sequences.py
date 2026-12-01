from pathlib import Path
from zipfile import ZipFile
from lxml import etree
import json
from report_data import U

B=Path(__file__).parent
U[0]['seq'][1]='Kiểm tra người đặt và báo giá'
U[0]['seq'][2]='Khóa và đọc giỏ, báo giá, sản phẩm'
U[12]['seq'][2]='Khóa và đọc đơn của khách'
reads_or_writes=['Tạo đơn, giữ hàng và snapshot','Truy vấn trang đơn mới','Đọc dòng hàng và lịch sử','Lưu PC và cấu hình','Cập nhật PC và cấu hình','Truy vấn PC theo trang','Lưu dòng và phiên bản giỏ','Đọc giá và tồn từ catalog','Ghi số lượng và phiên bản','Lưu trạng thái PC','Truy vấn danh sách PC phù hợp','Truy vấn PC theo bộ lọc','Đổi trạng thái và giải phóng giữ','Đọc giá và tồn khả dụng','Xóa dòng và ghi phiên bản']
for u,operation in zip(U,reads_or_writes):u['seq'][4]=operation
# Reuse the deterministic drawing functions without reauthoring the Word body.
source=(B/'build_report.py').read_text(encoding='utf8').split('for u in U: activity(u);sequence(u)')[0]
ns={'__file__':str(B/'build_report.py')}
exec(compile(source,'drawing_functions','exec'),ns)
for u in U:ns['sequence'](u)

out=Path('E:/PC_Store_WWW_Programming/docs/reports/WWW_PC_Store_Hoan_chinh.docx')
with ZipFile(out) as z:
    parts={n:z.read(n) for n in z.namelist()}
root=etree.fromstring(parts['word/document.xml'])
rels=etree.fromstring(parts['word/_rels/document.xml.rels'])
targets={e.get('Id'):e.get('Target') for e in rels}
N={'pic':'http://schemas.openxmlformats.org/drawingml/2006/picture','a':'http://schemas.openxmlformats.org/drawingml/2006/main','r':'http://schemas.openxmlformats.org/officeDocument/2006/relationships'}
patched=[]
for pic in root.findall('.//pic:pic',N):
    prop=pic.find('.//pic:cNvPr',N)
    if prop is None:continue
    name=prop.get('name','')
    if not name.endswith('-Sequence.png'):continue
    blip=pic.find('.//a:blip',N)
    rid=blip.get('{'+N['r']+'}embed')
    target='word/'+targets[rid]
    parts[target]=(B/'figures'/name).read_bytes();patched.append(name)
assert len(patched)==15,patched
temp=B/'refined.docx'
with ZipFile(temp,'w',compression=8) as z:
    for name,data in parts.items():z.writestr(name,data)
temp.replace(out)
(B/'sequence-refinement.json').write_text(json.dumps(patched,ensure_ascii=False,indent=2),encoding='utf8')
print('Replaced 15 sequence figures; Word text, styles, TOC and geometry unchanged')
