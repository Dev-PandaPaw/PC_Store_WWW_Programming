from PIL import Image, ImageDraw, ImageFont
from pathlib import Path
import xml.etree.ElementTree as E
import math
p=Path('docs/architecture/diagrams/ACT-Dat-hang.svg')
im=Image.new('RGB',(1400,1800),'white'); d=ImageDraw.Draw(im)
for e in E.parse(p).getroot():
    tag=e.tag.split('}')[-1]; a=e.attrib
    def n(k): return float(a.get(k,0))
    fill=a.get('fill'); fill=None if fill in ('none',None) else fill
    if tag=='rect':
        box=(n('x'),n('y'),n('x')+n('width'),n('y')+n('height'))
        d.rounded_rectangle(box,radius=n('rx'),fill=fill,outline=a.get('stroke'),width=2)
    elif tag=='circle':
        x,y,r=n('cx'),n('cy'),n('r'); d.ellipse((x-r,y-r,x+r,y+r),fill=fill,outline=a.get('stroke'),width=2)
    elif tag in ('polygon','polyline'):
        pts=[tuple(map(float,v.split(','))) for v in a['points'].split()]
        if tag=='polygon':d.polygon(pts,fill=fill,outline=a.get('stroke'))
        else:
            d.line(pts,fill='#222222',width=2)
            x,y=pts[-1]; px,py=pts[-2]; ang=math.atan2(y-py,x-px)
            d.polygon([(x,y),(x-10*math.cos(ang)+4*math.sin(ang),y-10*math.sin(ang)-4*math.cos(ang)),(x-10*math.cos(ang)-4*math.sin(ang),y-10*math.sin(ang)+4*math.cos(ang))],fill='#222222')
    elif tag=='path' and 'stroke' in a:
        parts=a['d'].replace('M','').replace('H',' ').split();x,y,end=map(float,parts);d.line((x,y,end,y),fill='#222222',width=2)
    elif tag=='text':
        font=ImageFont.truetype('C:/Windows/Fonts/'+('arialbd.ttf' if a.get('font-weight')=='bold' else 'arial.ttf'),int(n('font-size')))
        d.text((n('x'),n('y')),e.text or '',font=font,fill='#222222',anchor='ms',stroke_width=2 if a.get('stroke') else 0,stroke_fill='white')
im.save(p.with_suffix('.png'))
print(p.with_suffix('.png').resolve())
