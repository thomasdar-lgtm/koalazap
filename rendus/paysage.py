import numpy as np
from PIL import Image,ImageFilter
W,H=1600,900; rng=np.random.default_rng(7); y=np.linspace(0,1,H)[:,None]; x=np.linspace(0,1,W)[None,:]
def mix(a,b,t): return a+(b-a)*t[...,None]
h=lambda s:np.array([int(s[i:i+2],16) for i in(0,2,4)],float)
t=np.repeat(np.clip(y/.62,0,1),W,1); im=mix(h('14214f'),h('d2708a'),t**1.6); im=mix(im,h('ffb45e'),np.clip((t-.62)/.38,0,1)**1.4)
d=np.hypot((x-.63)*1.78,(y-.53)); im+=np.array([255,190,110])*np.exp(-(d/.16)**2)[...,None]*.75; im=np.where((d<.034)[...,None],[255,244,214],im)
def bruit(n,a): 
    r=np.zeros(W)
    for o in range(n): k=2**(o+1); p=rng.random(k+2); r+=np.interp(np.linspace(0,k,W),np.arange(k+2),p)*a/1.9**o
    return r
for base,amp,c,n in((.50,.16,'a9688f',7),(.58,.17,'6d4a80',8),(.67,.16,'3c3263',8),(.78,.15,'1b1c40',9)):
    cr=base-(bruit(n,amp)-amp); m=y>cr[None,:]; br=np.clip((y-cr[None,:])/.16,0,1); col=mix(h(c),h(c)*.72+np.array([38,20,22]),br); im=np.where(m[...,None],col,im)
Image.fromarray(np.clip(im,0,255).astype('uint8')).filter(ImageFilter.GaussianBlur(.8)).save('paysage.png')
