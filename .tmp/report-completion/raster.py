from pathlib import Path
from pdf2image import convert_from_path
from PIL import Image,ImageDraw
import sys
p=Path(sys.argv[1]);out=Path(sys.argv[2]);out.mkdir(exist_ok=True,parents=True)
images=convert_from_path(str(p),dpi=110,poppler_path='C:/Users/ASUS/.cache/codex-runtimes/codex-primary-runtime/dependencies/native/poppler/Library/bin',output_folder=str(out),fmt='png',paths_only=True,thread_count=4)
for i in range(0,len(images),12):
    sheet=Image.new('RGB',(1200,1240),'#ccc')
    for j,path in enumerate(images[i:i+12]):
        im=Image.open(path);im.thumbnail((290,380));x=(j%4)*300;y=(j//4)*413
        sheet.paste(im,(x,y+24));ImageDraw.Draw(sheet).text((x+8,y+4),str(i+j+1),fill='black')
    sheet.save(out/f'contact-{i//12+1}.jpg')
(out/'pages.txt').write_text('\n'.join(map(str,images)),encoding='utf8')
print(len(images),'pages')
