from base import *
OFF=len(sys.argv)>4
Q=float(sys.argv[1]); s=neuf(int(1080*Q),int(1140*Q),int(sys.argv[2]),.75); monde(hexa('#1a2a5a'),.55)
mur=mat('mur','#2b3346',.9,bump=(9,.25,(1,1,1)),var='#323b50'); boite((0,.05,1.5),(9,.1,3.4),mur,0); boite((0,-3,2.95),(9,7,.1),mat('pl','#1c2231',.9),0)
boite((-3.2,-3,1.5),(.1,7,3.4),mur,0)
bois=mat('bois','#8d6346',.45,bump=(3.5,.35,(14,14,.8)),var='#674530',coat=.1); sol=mat('sol','#4a3323',.28,bump=(3,.2,(1,12,12)),var='#33221a',coat=.3)
for i in range(-9,10): boite((i*.42,-3.2,0),(.414,7,.04),sol,.004)
for i in range(46): boite((-1.13+i*.05,-.018,1.5),(.028,.036,3.0),bois,.005)
boite((0,-.004,1.5),(2.34,.008,3.0),mat('fond','#0c0e13',.9),0)
noir=mat('noir','#08090c',.3,.4); alu=mat('alu','#8d939d',.28,1)
zt=1.40; [boite((dx,-.030,zt+dz),d,mat('hal%d'%k,'#ffffff',em=c,ef=0 if OFF else 16),0) for k,(dx,dz,d,c) in enumerate(((0,.335,(1.1,.006,.02),'#7f9dff'),(0,-.335,(1.1,.006,.02),'#ff9d8a'),(-.59,0,(.02,.006,.6),'#b78cff'),(.59,0,(.02,.006,.6),'#b78cff')))]; boite((0,-.055,zt),(1.232,.032,.712),alu,.006); boite((0,-.0715,zt),(1.228,.003,.708),noir,.002); ecran((0,-.0735,zt),1.214,.694,None if OFF else 'paysage.png',2.6)
boite((0,-.24,.50),(2.05,.42,.26),mat('lq','#171b25',.22,coat=.5),.012); boite((0,-.24,.635),(2.07,.44,.022),bois,.005)
for x in(-.5,0,.5): boite((x,-.4515,.5),(.003,.004,.25),noir,0)
tis=mat('tis','#23272f',.8,bump=(260,.5,(1,1,1))); boite((0,-.32,.675),(.89,.085,.057),tis,.014,5); boite((0,-.3635,.675),(.05,.002,.006),mat('a','#ffffff',em='#ffffff',ef=2),0)
boite((1.28,-.26,.2),(.17,.31,.39),tis,.02,5)
boite((0,-.40,.362),(1.95,.012,.008),mat('led','#ffffff',em='#ffb066',ef=34),0)
clim(.62,2.20)
cer=mat('cer','#c9c2b6',.55,bump=(30,.15,(1,1,1))); fe=mat('feu','#3f7a4c',.4,var='#86a85c',bump=(8,.2,(1,1,.3)))
p=tour([(.001,0),(.075,0),(.10,.06),(.105,.14),(.09,.2),(.082,.2),(.078,.17),(.001,.17)],cer,64); p.location=(-.80,-.25,.646)
rng=np.random.default_rng(3)
for i in range(15):
    a=rng.uniform(0,6.28); L=rng.uniform(.26,.52); inc=rng.uniform(.05,.3); w=.021; v=[];f=[]
    for k in range(13):
        t=k/12; r=.03+inc*L*t**1.7; ww=w*math.sin(math.pi*min(1,.28+.72*t))**.7*(1 if t<.97 else .2); cx,cy=r*math.cos(a),r*math.sin(a); v+=[(cx-ww*math.sin(a),cy+ww*math.cos(a),L*t),(cx-.006*math.cos(a),cy-.006*math.sin(a),L*t),(cx+ww*math.sin(a),cy-ww*math.cos(a),L*t)]
        if k: b=3*k; f+=[(b-3,b-2,b+1,b),(b-2,b-1,b+2,b+1)]
    me=bpy.data.meshes.new('f'); me.from_pydata(v,[],f); o=obj(me,fe); o.location=(-.80,-.25,.81)
for h,(dx,c) in enumerate(((0,'#8a5a3c'),(.01,'#c8b48c'),(-.008,'#39506e'))): boite((.80+dx,-.25,.66+h*.027),(.24,.17,.025),mat('l',c,.7),.003)
v=tour([(.001,0),(.04,0),(.055,.05),(.045,.12),(.02,.17),(.024,.2),(.018,.2),(.001,.16)],mat('v','#ffc72e',.25,coat=.5),64); v.location=(.80,-.25,.727)
tap=mat('tap','#39425a',1,bump=(160,.8,(1,1,1)),sheen=.4); boite((0,-1.75,.03),(2.9,1.7,.03),tap,.012)
aire((-2.6,-2.6,2.5),(0,0,1.2),1.5,75,'#9dbbff'); aire((.62,-.75,2.75),(.62,0,2.2),.5,6,'#cfdcff'); aire((2.6,-2.2,1.4),(.8,-.3,.6),.7,42,'#ffbd85')
camera((-.62,-3.55,1.46),(.05,0,1.56),46)
rendre(sys.argv[3])
