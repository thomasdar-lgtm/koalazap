from base import *
Q=float(sys.argv[1]); s=neuf(int(1080*Q),int(1140*Q),int(sys.argv[2]),.8); monde(hexa('#16224c'),.5)
mur=mat('mur','#3a435c',.92,bump=(9,.25,(1,1,1)),var='#434d69'); boite((0,.05,1.5),(9,.1,3.4),mur,0); boite((0,-3,2.95),(9,7,.1),mat('pl','#232b3d',.9),0)
sol=mat('sol','#5d432f',.35,bump=(3,.2,(1,12,12)),var='#45301f',coat=.2); boite((0,-3,0),(9,7,.04),sol,0)
bois=mat('bois','#9a6b45',.45,bump=(3,.3,(.8,14,14)),var='#75492c',coat=.1); lin=mat('lin','#6f7a96',.95,bump=(140,.5,(1,1,1)),sheen=.5); noir=mat('noir','#0a0b0f',.25,.3); alu=mat('alu','#a9aeb8',.3,1)
# soubassement en bois et tasseau
boite((0,-.012,.55),(9,.024,1.1),mat('soub','#2a3349',.8),0); boite((0,-.02,1.105),(9,.04,.022),bois,.004)
# commode
boite((.05,-.27,.40),(1.75,.46,.60),bois,.014)
for x in(-.385,.485):
    for z in(.265,.55): boite((x,-.505,z),(.84,.018,.27),bois,.006); boite((x,-.522,z+.06),(.16,.016,.012),mat('p','#d8b26a',.3,1),.005)
# tele LG plus ancienne : cadre argente, pied en arc
zt=1.145; boite((-.05,-.22,zt),(1.10,.05,.645),alu,.012); boite((-.05,-.247,zt),(1.085,.004,.63),noir,.002); ecran((-.05,-.2495,zt+.004),1.06,.597,sys.argv[4] if len(sys.argv)>4 else None,2.2)
P=[((i/20-.5)*.72,-.27-.075*math.sin(math.pi*i/20)) for i in range(21)]
for (a,b),(c,d) in zip(P,P[1:]): boite(((a+c)/2-.05,(b+d)/2,.715),(math.hypot(c-a,d-b)+.004,.02,.016),alu,.004,rot=(0,0,math.atan2(d-b,c-a)))
boite((-.05,-.2,.78),(.16,.04,.16),alu,.01)
# box
boite((.66,-.33,.711),(.10,.10,.02),mat('box','#15171c',.35,coat=.4),.009,5); boite((.66,-.3815,.711),(.006,.002,.003),mat('lb','#ffffff',em='#ffffff',ef=14),0)
# lampe
pl=tour([(.001,0),(.055,0),(.055,.012),(.012,.02),(.012,.10),(.001,.10)],mat('lt','#d8b26a',.28,1),64); pl.location=(-.74,-.3,.702)
bpy.ops.mesh.primitive_uv_sphere_add(radius=.085,segments=64,ring_count=32,location=(-.74,-.3,.885)); g=bpy.context.object; g.data.materials.append(mat('gl','#fff1da',.4,em='#ffbe7a',ef=3.2)); bpy.ops.object.shade_smooth(); g.visible_shadow=False; L=bpy.data.lights.new('pt','POINT'); L.energy=17; L.color=hexa('#ffb36b'); L.shadow_soft_size=.085; lo=bpy.data.objects.new('pt',L); bpy.context.collection.objects.link(lo); lo.location=(-.74,-.3,.885)
clim(.50,2.14)
# fenetre, lune, rideaux
bl=mat('fen','#c9ced8',.5); X=-1.42
ecr=bpy.data.images.new('nuit',8,256); import numpy as np
t=np.linspace(0,1,256)[:,None,None]*np.ones((1,8,1)); col=np.concatenate([.03+.12*(1-t),.07+.2*(1-t),.2+.42*(1-t),np.ones_like(t)],2); ecr.pixels=col.ravel().tolist(); ecr.filepath_raw='/tmp/nuit.png'; ecr.file_format='PNG'; ecr.save(); ecran((X,-.004,1.75),.80,1.5,'/tmp/nuit.png',1.6)
bpy.ops.mesh.primitive_uv_sphere_add(radius=.05,location=(X+.17,-.012,2.02)); bpy.context.object.scale=(1,.1,1); bpy.context.object.data.materials.append(mat('lune','#ffffff',em='#fff6e0',ef=7))
for d,c in(((.84,.05,.04),(X,-.03,2.5)),((.84,.07,.05),(X,-.04,1.0)),((.04,.05,1.5),(X-.41,-.03,1.75)),((.04,.05,1.5),(X+.41,-.03,1.75)),((.022,.04,1.5),(X,-.025,1.75)),((.8,.04,.022),(X,-.025,1.75))): boite(c,d,bl,.005)
rid=mat('rid','#4b5f94',.9,bump=(120,.4,(1,1,1)),sheen=.6)
def rideau(x0,x1):
    N=220; v=[]; f=[]
    for k,z in enumerate(np.linspace(.06,2.66,14)):
        for i in range(N+1): u=i/N; am=.028+.012*(1-k/13); v.append((x0+(x1-x0)*u+.006*math.sin(k*1.1+u*9),-.12+am*math.sin(u*2*math.pi*8+.25*math.sin(k*.5)),float(z)))
    for k in range(13):
        for i in range(N): a=k*(N+1)+i; f.append((a,a+1,a+N+2,a+N+1))
    me=bpy.data.meshes.new('r'); me.from_pydata(v,[],f); obj(me,rid)
rideau(X-.72,X-.30); rideau(X+.34,X+.60)
boite((X,-.12,2.69),(1.6,.02,.02),mat('tr','#d8b26a',.3,1),.008)
# lit au premier plan : couette plissee
rng=np.random.default_rng(5); N=260; xs=np.linspace(-1.0,1.5,N); ys=np.linspace(-1.05,-2.7,N); Xg,Yg=np.meshgrid(xs,ys); Z=np.full_like(Xg,.54)
for _ in range(46): a=rng.uniform(-.5,.5)+(math.pi/2 if rng.random()<.6 else 0); k=rng.uniform(9,30); Z+=rng.uniform(.0015,.006)*np.sin(k*(Xg*math.cos(a)+Yg*math.sin(a))+rng.uniform(0,6.3))*np.sin(2*Xg+rng.uniform(0,6))
bord=np.minimum(np.minimum(Xg-xs[0],xs[-1]-Xg),ys[0]-Yg); Z-=.30*np.exp(-bord/.045)
v=list(zip(Xg.ravel().tolist(),Yg.ravel().tolist(),Z.ravel().tolist())); f=[(j*N+i,j*N+i+1,(j+1)*N+i+1,(j+1)*N+i) for j in range(N-1) for i in range(N-1)]
me=bpy.data.meshes.new('c'); me.from_pydata(v,[],f); obj(me,lin); boite((.07,-2.2,.22),(2.25,1.9,.4),mat('som','#2c3346',.9),.03)
aire((X,-.35,1.8),(.2,-2.2,.5),.8,34,'#9fc0ff',1.4); aire((2.5,-2.8,2.4),(0,-.3,1),1.4,48,'#9db4ff'); aire((.5,-.75,2.7),(.5,0,2.14),.5,5,'#cfdcff')
aire((1.9,-1.4,1.7),(.2,-1.8,.5),.7,9,'#ffc48c')
camera((.42,-3.75,1.40),(-.18,0,1.45),43)
rendre(sys.argv[3])
