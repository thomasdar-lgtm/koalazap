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
        r.append((g('text'),g('class'),((b[0]+b[2])//2,(b[1]+b[3])//2)))
    return r
def touche(t,i=0,tours=12):
    for _ in range(tours):
        l=[p for x,_,p in noeuds() if x==t]
        if len(l)>i: sh(f'input tap {l[i][0]} {l[i][1]}'); time.sleep(1.2); return True
        time.sleep(2)
    log('  introuvable :',t,'ecran :',[x for x,*_ in noeuds() if x]); photo('introuvable'); return False
textes=lambda:[x for x,*_ in noeuds() if x]
P='com.koala.zap'
log(subprocess.run(['adb','install','-r','zap.apk'],capture_output=True,text=True).stdout.strip()); subprocess.run(['adb','root']); time.sleep(4)
# 1er contact : la box ferme au nez, mais l'identite est creee ; on la donne a la fausse box
muet=subprocess.Popen([sys.executable,'-c',"import socket,time\ns=socket.create_server(('127.0.0.1',6466))\nwhile 1: s.accept()[0].close()"])
sh(f'am start -n {P}/.MainActivity'); time.sleep(6); photo('depart'); touche('Chercher mes appareils'); time.sleep(45); photo('trouves'); log('trouves :',textes())
touche('Tester'); time.sleep(8); photo('box-absente'); log('box muette :',textes()); muet.kill(); touche('Revenir')
subprocess.run(['adb','pull',f'/data/data/{P}/files/identite.p12','i.p12'],capture_output=True)
r=subprocess.run('openssl pkcs12 -in i.p12 -nokeys -passin pass:zap -legacy -out /tmp/client.pem || openssl pkcs12 -in i.p12 -nokeys -passin pass:zap -out /tmp/client.pem',shell=True,capture_output=True,text=True); log('identite :',os.path.getsize('/tmp/client.pem') if os.path.exists('/tmp/client.pem') else r.stderr)
F=open('rapport/faux.txt','w'); faux=subprocess.Popen([sys.executable,'essai-local/faux.py','.'],stdout=F,stderr=F,env={**os.environ,'VRAIS_PORTS':'1'}); time.sleep(4)
log('BOX'); touche('Tester'); time.sleep(5); photo('code'); log(textes())
c=open('/tmp/code').read(); ch=[p for x,k,p in noeuds() if 'EditText' in k]
if ch: sh(f'input tap {ch[0][0]} {ch[0][1]}'); sh('input text 000000'); touche('Valider'); time.sleep(3); log('mauvais code :',textes()); touche('Réessayer'); time.sleep(5)
c=open('/tmp/code').read(); ch=[p for x,k,p in noeuds() if 'EditText' in k]
if ch: sh(f'input tap {ch[0][0]} {ch[0][1]}'); sh(f'input text {c}'); touche('Valider'); time.sleep(6)
photo('box-fleches'); log(textes())
for t in('↑','OK'): touche(t)
log(textes()[-12:]); touche('Oui'); touche('Ouvrir KoalaTV',1 if textes().count('Ouvrir KoalaTV')>1 else 0); time.sleep(3); log([t for t in textes() if 'Envoy' in t or 'chec' in t]); touche('Oui'); touche('Oui'); photo('box-fin'); log(textes())
touche('Tester un autre appareil'); photo('accueil-2'); faux.kill(); time.sleep(1)
log('LG'); G=open('rapport/faux-lg.txt','w'); faux=subprocess.Popen([sys.executable,'essai-local/faux.py','.'],stdout=G,stderr=G,env={**os.environ,'VRAIS_PORTS':'1','SANS_BOX':'1'}); time.sleep(4)
touche('Chercher encore'); time.sleep(45); photo('lg-trouvee'); log(textes())
for t in('Tester','Refaire'):
    if t in textes(): touche(t); break
time.sleep(5); photo('lg-son'); log(textes()); touche('Son +'); time.sleep(1); log([t for t in textes() if 'olume' in t]); touche('Non'); touche('Son +'); time.sleep(1); touche('Oui'); touche('OK'); touche('Oui'); touche('Lire'); time.sleep(1); photo('lg-source'); log(textes()); touche('Oui'); touche('Allumer'); time.sleep(2); log(textes()); touche('Oui'); photo('lg-fin'); log(textes())
log('journal LG :'); log(open('rapport/faux-lg.txt').read()[-2500:])
log('journal faux :'); F.flush(); log(open('rapport/faux.txt').read()[-1500:]); log('plantages :',sh('logcat -d -b crash')[-3000:].strip() or 'aucun'); faux.kill()
