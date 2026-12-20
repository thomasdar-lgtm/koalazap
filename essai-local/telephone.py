"""Koalazap complete sur un telephone virtuel, face aux faux appareils (vus a l'adresse 10.0.2.2)."""
import re, subprocess, time, os, sys
os.makedirs('rapport',exist_ok=True); J=open('rapport/journal.txt','w')
def log(*a): t=' '.join(map(str,a)); print(t,flush=True); J.write(t+'\n'); J.flush()
def sh(c): r=subprocess.run(['adb','shell',c],capture_output=True,text=True,timeout=120); return r.stdout+r.stderr
n=0
def photo(x):
    global n; n+=1; open(f'rapport/{n:02d}-{x}.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
def noeuds():
    sh('rm -f /sdcard/u.xml'); sh('uiautomator dump /sdcard/u.xml'); r=[]
    for m in re.finditer(r'<node [^>]*>',sh('cat /sdcard/u.xml')):
        g=lambda k:(re.search(' '+k+r'="([^"]*)"',m[0]) or ['',''])[1]; b=list(map(int,re.findall(r'\d+',g('bounds')))) or [0]*4
        r.append((g('text') or g('content-desc'),g('class'),((b[0]+b[2])//2,(b[1]+b[3])//2)))
    return r
def touche(t,i=0,tours=4):
    for _ in range(tours):
        l=[p for x,_,p in noeuds() if x==t]
        if len(l)>i: sh(f'input tap {l[i][0]} {l[i][1]}'); time.sleep(1.2); return True
        time.sleep(2)
    if tours>1: log('  introuvable :',t,'ecran :',[x for x,*_ in noeuds() if x]); photo('introuvable'); return False
textes=lambda:[x for x,*_ in noeuds() if x]
P='com.koala.zap'
log(subprocess.run(['adb','install','-r','zap.apk'],capture_output=True,text=True).stdout.strip())
G=open('rapport/faux-lg.txt','w'); open('/tmp/client.pem','w').write(open('/tmp/f.pem').read() if os.path.exists('/tmp/f.pem') else '')
def lancer(): return subprocess.Popen([sys.executable,'essai-local/faux.py','.'],stdout=G,stderr=G,env={**os.environ,'VRAIS_PORTS':'1','SANS_BOX':'1'})
faux=lancer(); time.sleep(4)
sh('settings put global hide_error_dialogs 1'); sh('am force-stop com.google.android.apps.nexuslauncher'); time.sleep(15)
for _ in range(4):
    if not touche('Wait',tours=1): break
sh(f'am start -n {P}/.MainActivity'); time.sleep(9); photo('depart'); log(textes())
touche('Chercher la télé'); time.sleep(45); photo('trouvee'); log(textes()); touche('Télé LG'); time.sleep(6); photo('reliee'); log(textes())
for t in('Haut','Bas','Gauche','Droite','OK','Retour','Accueil de la télé','Muet','Lecture ou pause','Chaîne suivante','Son plus'): touche(t)
log('apres touches :',textes()); sh('input keyevent KEYCODE_VOLUME_UP'); time.sleep(1); touche('KoalaTV'); time.sleep(2); photo('koalatv'); log(textes())
touche('Applis'); time.sleep(2); photo('applis'); log(textes()); touche('Navigateur'); time.sleep(2); log(textes()[:8])
touche('Sources'); time.sleep(2); photo('sources'); touche('Box'); time.sleep(2); log(textes()[:8])
touche('Clavier'); time.sleep(2); photo('clavier'); sh('input keyevent KEYCODE_BACK'); time.sleep(1); sh('input keyevent KEYCODE_BACK'); time.sleep(1)
sh(f'am start -n {P}/.MainActivity'); time.sleep(4)
touche('Éteindre la télé'); time.sleep(1); photo('eteinte'); log('eteinte :',textes()[:8]); faux.kill(); time.sleep(12); touche('Allumer la télé'); time.sleep(2); photo('reveil'); log('reveil :',textes()[:8]); faux=lancer(); time.sleep(14); photo('rallumee'); log('rallumee :',textes()[:8])
touche('Clim, À relier'); time.sleep(1); photo('clim'); log(textes()); touche('Chambre'); time.sleep(1); photo('chambre'); log(textes()[:8]); touche('Ambiances'); time.sleep(1); photo('ambiances')
G.flush(); log('journal LG :'); log(open('rapport/faux-lg.txt').read()[-3500:]); log('plantages :',sh('logcat -d -b crash')[-3000:].strip() or 'aucun'); faux.kill()
