import bpy, math, numpy as np, sys, time
from mathutils import Vector
def neuf(w,h,spp,expo=0.0):
    bpy.ops.wm.read_factory_settings(use_empty=True); s=bpy.context.scene
    s.render.engine='CYCLES'; s.cycles.device='CPU'; s.cycles.samples=spp; s.cycles.use_adaptive_sampling=True; s.cycles.adaptive_threshold=.03
    s.cycles.use_denoising=True
    try: s.cycles.denoiser='OPENIMAGEDENOISE'
    except Exception as e: print(e)
    s.cycles.max_bounces=6; s.cycles.diffuse_bounces=3; s.cycles.glossy_bounces=3; s.cycles.sample_clamp_indirect=4; s.cycles.caustics_reflective=False; s.cycles.caustics_refractive=False
    s.render.resolution_x=w; s.render.resolution_y=h; s.render.resolution_percentage=100; s.render.image_settings.file_format='PNG'
    s.view_settings.view_transform='AgX'; s.view_settings.exposure=expo
    try: s.view_settings.look='AgX - Medium High Contrast'
    except Exception: pass
    s.world=bpy.data.worlds.new('w'); s.world.use_nodes=True; return s
def monde(c,f): b=bpy.context.scene.world.node_tree.nodes['Background']; b.inputs[0].default_value=(*c,1); b.inputs[1].default_value=f
def hexa(h): h=h.lstrip('#'); return tuple((lambda v:v/12.92 if v<=.04045 else ((v+.055)/1.055)**2.4)(int(h[i:i+2],16)/255) for i in(0,2,4))
def mat(n,c,r=.5,m=0,em=None,ef=0,bump=None,coat=0,var=None,sheen=0):
    M=bpy.data.materials.new(n); M.use_nodes=True; T=M.node_tree; b=T.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value=(*hexa(c),1); b.inputs['Roughness'].default_value=r; b.inputs['Metallic'].default_value=m; b.inputs['Coat Weight'].default_value=coat; b.inputs['Sheen Weight'].default_value=sheen
    if em: b.inputs['Emission Color'].default_value=(*hexa(em),1); b.inputs['Emission Strength'].default_value=ef
    tc=T.nodes.new('ShaderNodeTexCoord'); mp=T.nodes.new('ShaderNodeMapping'); T.links.new(tc.outputs['Object'],mp.inputs[0])
    if bump:
        ech,force,etire=bump; mp.inputs['Scale'].default_value=etire; z=T.nodes.new('ShaderNodeTexNoise'); z.inputs['Scale'].default_value=ech; z.inputs['Detail'].default_value=6; T.links.new(mp.outputs[0],z.inputs['Vector'])
        B=T.nodes.new('ShaderNodeBump'); B.inputs['Strength'].default_value=force; B.inputs['Distance'].default_value=.01; T.links.new(z.outputs[0],B.inputs['Height']); T.links.new(B.outputs[0],b.inputs['Normal'])
        if var:
            R=T.nodes.new('ShaderNodeValToRGB'); R.color_ramp.elements[0].color=(*hexa(c),1); R.color_ramp.elements[1].color=(*hexa(var),1); R.color_ramp.elements[0].position=.35; R.color_ramp.elements[1].position=.68; T.links.new(z.outputs[0],R.inputs[0]); T.links.new(R.outputs[0],b.inputs['Base Color'])
    return M
def obj(me,m,n='o',lisse=True):
    o=bpy.data.objects.new(n,me); bpy.context.collection.objects.link(o); 
    if m: me.materials.append(m)
    if lisse: me.shade_smooth()
    return o
def boite(c,d,m,b=.01,seg=3,rot=(0,0,0)):
    x,y,z=[v/2 for v in d]; v=[(i*x,j*y,k*z) for i in(-1,1) for j in(-1,1) for k in(-1,1)]
    me=bpy.data.meshes.new('b'); me.from_pydata(v,[],[(0,1,3,2),(4,6,7,5),(0,4,5,1),(2,3,7,6),(0,2,6,4),(1,5,7,3)]); o=obj(me,m,lisse=b>0); o.location=c; o.rotation_euler=rot
    if b>0:
        B=o.modifiers.new('b','BEVEL'); B.width=min(b,min(d)*.49); B.segments=seg; B.harden_normals=True
    return o
def rect(w,h,r,n=14):
    p=[]
    for cx,cy,a0 in((w/2-r,h/2-r,0),(-w/2+r,h/2-r,90),(-w/2+r,-h/2+r,180),(w/2-r,-h/2+r,270)):
        for i in range(n+1): a=math.radians(a0+90*i/n); p.append((cx+r*math.cos(a),cy+r*math.sin(a)))
    return p
def anneaux(cercles,m,n='a',fermer=True):
    """Relie des contours successifs [(points2D,z)]"""
    N=len(cercles[0][0]); v=[(x,y,z) for c,z in cercles for x,y in c]; f=[]
    for k in range(len(cercles)-1):
        for i in range(N): j=(i+1)%N; f.append((k*N+i,k*N+j,(k+1)*N+j,(k+1)*N+i))
    if fermer: f.append(tuple((len(cercles)-1)*N+i for i in range(N)))
    me=bpy.data.meshes.new(n); me.from_pydata(v,[],f); me.update(); return obj(me,m,n)
def tour(profil,m,n=256,dents=0,prof=0,z0=None):
    L=[]
    for r,z,*d in profil:
        k=d[0] if d else 0; L.append(([( (r+k*prof*math.cos(dents*2*math.pi*i/n))*math.cos(2*math.pi*i/n),(r+k*prof*math.cos(dents*2*math.pi*i/n))*math.sin(2*math.pi*i/n)) for i in range(n)],z))
    return anneaux(L,m,'t')
def aire(p,vers,t,f,c='#ffffff',ty=None,visible=False):
    l=bpy.data.lights.new('l','AREA'); l.energy=f; l.color=hexa(c); l.size=t
    if ty: l.shape='RECTANGLE'; l.size_y=ty
    o=bpy.data.objects.new('l',l); bpy.context.collection.objects.link(o); o.location=p; o.rotation_euler=(Vector(vers)-Vector(p)).to_track_quat('-Z','Y').to_euler(); o.visible_camera=visible; return o
def camera(p,vers,foc=35,ortho=None,f=None):
    c=bpy.data.cameras.new('c'); o=bpy.data.objects.new('c',c); bpy.context.collection.objects.link(o); o.location=p; o.rotation_euler=(Vector(vers)-Vector(p)).to_track_quat('-Z','Y').to_euler(); c.lens=foc
    if ortho: c.type='ORTHO'; c.ortho_scale=ortho
    if f: c.dof.use_dof=True; c.dof.aperture_fstop=f[0]; c.dof.focus_distance=f[1]
    bpy.context.scene.camera=o; return o
def ecran(c,w,h,img,force,rot=(0,0,0)):
    me=bpy.data.meshes.new('e'); me.from_pydata([(-w/2,0,-h/2),(w/2,0,-h/2),(w/2,0,h/2),(-w/2,0,h/2)],[],[(0,1,2,3)]); u=me.uv_layers.new(); 
    for i,q in enumerate(((0,0),(1,0),(1,1),(0,1))): u.data[i].uv=q
    M=bpy.data.materials.new('e'); M.use_nodes=True; T=M.node_tree; b=T.nodes['Principled BSDF']; b.inputs['Base Color'].default_value=(0.002,.002,.003,1); b.inputs['Roughness'].default_value=.12
    if img: t=T.nodes.new('ShaderNodeTexImage'); t.image=bpy.data.images.load(img); T.links.new(t.outputs[0],b.inputs['Emission Color']); b.inputs['Emission Strength'].default_value=force
    o=obj(me,M,lisse=False); o.location=c; o.rotation_euler=rot; return o
def rendre(f): t=time.time(); bpy.context.scene.render.filepath=f; bpy.ops.render.render(write_still=True); print(f,round(time.time()-t),'s',flush=True)
def clim(x,z,led='#7fe0a0'):
    bl=mat('cl','#dfe3e8',.35,coat=.3); boite((x,-.105,z),(.90,.21,.29),bl,.045,8); boite((x,-.205,z-.118),(.80,.03,.035),mat('fe','#20242b',.6),.008)
    boite((x,-.214,z-.095),(.80,.006,.028),bl,.003,rot=(math.radians(28),0,0)); boite((x+.36,-.2112,z-.03),(.022,.004,.004),mat('led',led,em=led,ef=14),.001)
