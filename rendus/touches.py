from base import *
# 1 unite = 100 dp, camera de dessus : les zones tactiles tombent juste
Q=float(sys.argv[1]); q=sys.argv[4]; LA,HA=3.6,3.4; s=neuf(int(1080*Q),int(1080*Q*HA/LA),int(sys.argv[2]),.15); monde(hexa('#31406b'),.55)
plaque=mat('plaque','#0e1420',.6,.15,bump=(400,.12,(1,1,1))); boite((0,0,-.06),(12,12,.1),plaque,0)
met=mat('met','#3a4252',.36,.55,bump=(500,.1,(1,1,1))); fonce=mat('fonce','#1e232e',.42,.45,bump=(500,.1,(1,1,1))); creux=mat('creux','#05070b',.7); clair=mat('clair','#c3cad6',.27,.95,bump=(500,.05,(1,1,1))); jaune=mat('j','#ffc72e',em='#ffb91e',ef=3.2); bleu=mat('b','#4aa8ff',em='#4aa8ff',ef=3)
def bouton(x,y,w,h,r,m=met,ep=.11,cuv=.03):
    g=[(rect(w+.07,h+.07,r+.035),-.012),(rect(w+.02,h+.02,r+.01),-.03)]; o=anneaux(g,creux,fermer=False); o.location=(x,y,.0)
    A=[(0,0),(.0,ep-.035),(.006,ep-.016),(.016,ep-.005),(.03,ep),(.05,ep-.002),(.07,ep-cuv*.3),(.10,ep-cuv*.42)]
    o=anneaux([(rect(w-2*a,h-2*a,max(r-a,.004)),z) for a,z in A],m); o.location=(x,y,0); return o
if q=='tele':
    c=(0,.70)
    t=tour([(1.02,-.012),(1.0,-.03),(.985,-.03)],creux); t.location=(*c,0)
    t=tour([(.98,0),(.98,.10),(.965,.125),(.94,.135),(.90,.13),(.74,.085),(.58,.07),(.50,.085),(.475,.10),(.462,.10),(.456,.09),(.456,0)],met,512); t.location=(*c,0)
    t=tour([(.4455,.0),(.4455,.075),(.424,.075),(.424,0)],fonce,512); t.location=(*c,0)
    t=tour([(.412,0),(.412,.12),(.402,.14),(.382,.148),(.35,.145),(.2,.118),(.001,.11)],clair,512); t.location=(*c,0)
    bouton(-1.40,.70,.56,1.90,.262); bouton(1.40,.70,.56,1.90,.262)
    for i in range(4): bouton(-1.26+i*.84,-.645,.74,.50,.16)
    for i in range(4): bouton(-1.26+i*.84,-1.285,.74,.62,.16,fonce,.08,.012)
else:
    c=(0,.50); K=.935
    t=tour([(1.29*K,-.012),(1.27*K,-.03),(1.16*K,-.03),(1.15*K,-.012)],creux); t.location=(*c,0)
    n=41; chaud=mat('ch','#ff8a2a',em='#ff8124',ef=3.4)
    for X in(-1.5,1.5): bouton(X,-.57,.44,.44,.203)
    for i in range(n):
        a=math.radians(225-270*i/(n-1)); on=i<=int(sys.argv[5]); m=chaud if on else fonce
        boite((c[0]+1.215*K*math.cos(a),c[1]+1.215*K*math.sin(a),-.006),(.085,.022,.03),m,.008,rot=(0,0,a))
    t=tour([(r*K,z,*d) for r,z,*d in((1.07,0,1),(1.06,.10,1),(1.0,.20,.75),(.955,.235,0),(.93,.245),(.90,.24),(.86,.215),(.84,.205),(.83,.19),(.83,0))],clair,1440,120,.010); t.location=(*c,0)
    t=tour([(r*K,z) for r,z in((.825,0),(.825,.16),(.81,.175),(.79,.178),(.5,.172),(.001,.168))],mat('verre','#06080d',.12,coat=1)); t.location=(*c,0)
    bouton(-.86,-1.225,1.56,.66,.19); bouton(.86,-1.225,1.56,.66,.19)
aire((-1.2,3.4,3.2),(0,0,0),2.2,120,'#ffffff',1.0); aire((0,4.6,1.1),(0,.4,0),4.5,60,'#8fb4ff',.5); aire((3.4,-1,1.2),(0,0,0),1.2,26,'#ffcf9a'); aire((-3.4,-.5,1.2),(0,0,0),1.2,26,'#7fa8ff')
aire((0,2.6,7.5),(0,.3,0),5,150,'#dfe8ff',2.6)
camera((0,0,8),(0,0,0),ortho=max(LA,HA)); rendre(sys.argv[3])
