from pathlib import Path
from zipfile import ZipFile
from docx import Document
from PIL import Image, ImageOps, ImageDraw
import json, hashlib

base=Path(__file__).parent
src=Path('E:/WWW_PC_Store_Lan1.docx')
d=Document(src)
imgs=[]
with ZipFile(src) as z:
    for n in z.namelist():
        if n.startswith('word/media/'):
            p=base/Path(n).name;p.write_bytes(z.read(n))
            im=Image.open(p).convert('RGB'); im.thumbnail((700,650))
            tile=Image.new('RGB',(740,700),'#ddd');tile.paste(im,((740-im.width)//2,35))
            ImageDraw.Draw(tile).text((10,10),f'{p.name} {Image.open(p).size}',fill='black');imgs.append(tile)
    inventory={n:hashlib.sha256(z.read(n)).hexdigest() for n in z.namelist()}
(base/'parts.json').write_text(json.dumps(inventory,indent=2))
for i in range(0,len(imgs),4):
    sheet=Image.new('RGB',(1480,1400),'white')
    for j,im in enumerate(imgs[i:i+4]): sheet.paste(im,((j%2)*740,(j//2)*700))
    sheet.save(base/f'images-{i//4}.png')
info={'sections':[{'width':s.page_width/914400,'height':s.page_height/914400,'left':s.left_margin/914400,'right':s.right_margin/914400,'top':s.top_margin/914400,'bottom':s.bottom_margin/914400} for s in d.sections], 'styles':{},'paras':[]}
for s in d.styles:
    if s.type==1: info['styles'][s.name]={'font':s.font.name,'size':s.font.size.pt if s.font.size else None}
for i,p in enumerate(d.paragraphs):
    if p.text.strip(): info['paras'].append({'i':i,'text':p.text[:180],'style':p.style.name,'font':[(r.font.name,r.font.size.pt if r.font.size else None) for r in p.runs[:2]]})
(base/'reference-info.json').write_text(json.dumps(info,ensure_ascii=False,indent=2),encoding='utf8')
print('sections',info['sections']);print('styles',info['styles']);print('images',len(imgs))
