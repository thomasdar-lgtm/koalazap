from PIL import Image
import numpy as np
D='/home/claude/koalazap/app/src/main/res/drawable-nodpi/'
for a,b in(('S1','salon_allume'),('S0','salon_eteint'),('C1','chambre_allumee'),('C0','chambre_eteinte')): Image.open(a+'.png').convert('RGB').save(D+b+'.webp',quality=88,method=6)
for a,b in(('T','clavier_tele'),('K0','clavier_clim')):
    im=Image.open(a+'.png').convert('RGBA'); h=im.height; y=np.arange(h)/h*340; al=np.clip(np.minimum(y/14,(340-y)/20),0,1); m=(np.repeat(al[:,None],im.width,1)*255).astype('uint8'); im.putalpha(Image.fromarray(m)); im.save(D+b+'.webp',quality=90,method=6)
s=Image.new('RGB',(1640,920))
for i,n in enumerate(('S0','C1','K0','T')): m=Image.open(n+'.png').convert('RGB'); m.thumbnail((400,900)); s.paste(m,(i*410,0))
s.save('p.png')
