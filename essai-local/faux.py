"""Fausse box Android TV (vrais messages protobuf) et fausse LG webOS, pour verifier Koalazap sans materiel."""
import os, asyncio, ssl, sys, json, hashlib, datetime, struct
sys.path.insert(0, sys.argv[1])
from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import rsa
from cryptography.x509.oid import NameOID
from androidtvremote2.polo_pb2 import OuterMessage, Options
from androidtvremote2.remotemessage_pb2 import RemoteMessage, RemoteKeyCode, RemoteDirection
import websockets
k=rsa.generate_private_key(65537,2048); n=x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,'faux')]); t=datetime.datetime(2025,1,1)
cert=x509.CertificateBuilder().subject_name(n).issuer_name(n).public_key(k.public_key()).serial_number(5).not_valid_before(t).not_valid_after(t+datetime.timedelta(9999)).sign(k,hashes.SHA256())
open('/tmp/f.pem','wb').write(k.private_bytes(serialization.Encoding.PEM,serialization.PrivateFormat.PKCS8,serialization.NoEncryption())+cert.public_bytes(serialization.Encoding.PEM))
def log(*a): print(*a,flush=True)
async def lire(r):
    l=d=0
    while True:
        b=(await r.readexactly(1))[0]; l|=(b&127)<<d; d+=7
        if b<128: break
    return await r.readexactly(l)
def ecrire(w,m):
    b=m.SerializeToString(); l=len(b); o=b''
    while l>127: o+=bytes([l&127|128]); l>>=7
    w.write(o+bytes([l])+b)
def nums(c): p=c.public_key().public_numbers(); f=lambda v:v.to_bytes((v.bit_length()+7)//8,'big'); return f(p.n)+f(p.e)
D=0 if os.environ.get('VRAIS_PORTS') else 10000; HOTE='10.0.2.2' if D==0 else '127.0.0.1'
connus=set()
def client(w): return x509.load_der_x509_certificate(w.get_extra_info('ssl_object').getpeercert(True))
async def pair(r,w):
    c=client(w); z=bytes.fromhex('A1B2'); h=hashlib.sha256(nums(c)+nums(cert)+z).digest()
    open('/tmp/code','w').write((h[:1]+z).hex().upper())
    while True:
        try: m=OuterMessage.FromString(await lire(r))
        except (asyncio.IncompleteReadError,ssl.SSLError,OSError): return
        assert m.protocol_version==2 and m.status==200
        o=OuterMessage(protocol_version=2,status=200)
        if m.HasField('pairing_request'): assert m.pairing_request.service_name=='atvremote'; log('box: demande de',m.pairing_request.client_name); o.pairing_request_ack.server_name='x'
        elif m.HasField('options'): assert m.options.input_encodings[0].symbol_length==6 and m.options.preferred_role==1; o.options.preferred_role=2
        elif m.HasField('configuration'): assert m.configuration.client_role==1 and m.configuration.encoding.type==3; o.configuration_ack.SetInParent()
        elif m.HasField('secret'):
            if m.secret.secret==h: connus.add(c.serial_number); log('box: appairee'); o.secret_ack.secret=h
            else: o.status=402
        ecrire(w,o); await w.drain()
async def remote(r,w):
    if client(w).serial_number not in connus: log('box: inconnu refuse'); w.close(); return
    m=RemoteMessage(); m.remote_configure.code1=639; m.remote_configure.device_info.model='MiTV'; m.remote_configure.device_info.vendor='Xiaomi'; ecrire(w,m)
    try:
        while True:
            m=RemoteMessage.FromString(await lire(r)); o=RemoteMessage()
            if m.HasField('remote_configure'): log('box: fonctions',m.remote_configure.code1,m.remote_configure.device_info.package_name); o.remote_set_active.SetInParent(); ecrire(w,o)
            elif m.HasField('remote_set_active'):
                o.remote_start.started=True; ecrire(w,o); o=RemoteMessage(); o.remote_ime_key_inject.app_info.app_package='com.google.launcher'; ecrire(w,o); o=RemoteMessage(); o.remote_ping_request.val1=300; ecrire(w,o)
            elif m.HasField('remote_ping_response'): log('box: pong',m.remote_ping_response.val1)
            elif m.HasField('remote_key_inject'): log('box: touche',RemoteKeyCode.Name(m.remote_key_inject.key_code),RemoteDirection.Name(m.remote_key_inject.direction))
            elif m.HasField('remote_app_link_launch_request'): log('box: lien',m.remote_app_link_launch_request.app_link); o.remote_ime_key_inject.app_info.app_package='com.koala.tv'; ecrire(w,o)
    except (asyncio.IncompleteReadError,ssl.SSLError,OSError): pass
SON=12; APPLI='com.webos.app.home'; SUIVIS={}
async def lg(ws):
    global SON,APPLI
    if ws.request.path=='/pointeur':
        async for m in ws:
            log('lg: pointeur',repr(m)); n=m.split('name:')[-1].strip()
            if os.environ.get('SOURDE'): continue
            if n=='VOLUMEUP': SON+=1
            if n=='VOLUMEDOWN': SON-=1
            if n=='HOME': APPLI='com.webos.app.home'
        return
    async for m in ws:
        m=json.loads(m); rep=lambda p,t='response':ws.send(json.dumps({'type':t,'id':m['id'],'payload':p}))
        if m['type']=='register':
            f=m['payload']['manifest']
            if 'signed' in f or 'signatures' in f: log('lg: signature refusee'); await ws.send(json.dumps({'type':'error','id':m['id'],'error':'403 Pairing rejected: blacklisted certificate detected','payload':{}})); await ws.close(); return
            SUIVIS.clear()
            assert 'CONTROL_MOUSE_AND_KEYBOARD' in f['permissions'] and 'CONTROL_AUDIO' in f['permissions']
            if m['payload'].get('client-key')!='CLE': await rep({'pairingType':'PROMPT','returnValue':True}); await asyncio.sleep(.5)
            await rep({'client-key':'CLE'},'registered'); continue
        u=m['uri'][7:]; log('lg:',u)
        R={'com.webos.service.networkinput/getPointerInputSocket':{'socketPath':f'wss://{HOTE}:{3001+D}/pointeur'},'com.webos.applicationManager/getForegroundAppInfo':{'appId':APPLI},'audio/getVolume':{'volumeStatus':{'volume':SON,'muteStatus':False}},'com.webos.service.tvpower/power/getPowerState':{'state':'Active'},'com.webos.applicationManager/listLaunchPoints':{'launchPoints':[{'id':'com.koala.tv','title':'KoalaTV','icon':''},{'id':'a.b','title':'Navigateur','icon':''}]},'com.webos.service.apiadapter/audio/getSoundOutput':{'soundOutput':'external_optical'},'com.webos.service.connectionmanager/getinfo':{'wiredInfo':{'macAddress':'AA:BB:CC:00:11:22'},'wifiInfo':{'macAddress':'AA:BB:CC:00:11:23'}},'tv/getExternalInputList':{'devices':[{'appId':'com.webos.app.hdmi1','label':'Box'}]}}
        if m['type']=='subscribe': SUIVIS[u]=m['id']
        async def pousser(k,p):
            if k in SUIVIS: await ws.send(json.dumps({'type':'response','id':SUIVIS[k],'payload':{'returnValue':True,**p}}))
        if u=='audio/volumeUp': SON+=1; await pousser('audio/getVolume',{'volumeStatus':{'volume':SON}})
        if u=='system.launcher/launch': APPLI=m['payload']['id']; log('lg: ouvre',APPLI); await pousser('com.webos.applicationManager/getForegroundAppInfo',{'appId':APPLI})
        if u=='system/turnOff': await ws.close(); return
        if u=='audio/volumeDown': await ws.send(json.dumps({'type':'error','id':m['id'],'error':'404 no such service','payload':{}}))
        else: await rep({'returnValue':True,**R.get(u,{})})
async def main():
    c=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); c.load_cert_chain('/tmp/f.pem')
    b=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER); b.load_cert_chain('/tmp/f.pem'); b.verify_mode=ssl.CERT_OPTIONAL
    if os.environ.get('SANS_BOX'): open('/tmp/client.pem','w').write(open('/tmp/f.pem').read())
    # accepte n'importe quel certificat client, comme une vraie box : il est transmis via le fichier partage
    b.load_verify_locations('/tmp/client.pem')
    if not os.environ.get('SANS_BOX'):
        await asyncio.start_server(pair,'127.0.0.1',6467+D,ssl=b); await asyncio.start_server(remote,'127.0.0.1',6466+D,ssl=b)
    async with websockets.serve(lg,'127.0.0.1',3001+D,ssl=c):
        log('pret'); await asyncio.sleep(600)
asyncio.run(main())
