# Run by train.py inside Blender: draws every part (.dat) of a folder from many sides, with changing light, on nothing.
# blender -b --factory-startup -P draw.py -- <parts folder> <LDConfig.ldr> <out> <views> <shard> <shards> [names]
import bpy, sys, os, re, math, random, time
from mathutils import Vector
a=sys.argv[sys.argv.index('--')+1:]; SRC,COLOURS,OUT,VIEWS,SH,N=a[0]+'/',a[1],a[2],int(a[3]),int(a[4]),int(a[5]); only=a[6:]
def lin(h): return tuple((lambda c:c/12.92 if c<=.04045 else ((c+.055)/1.055)**2.4)(int(h[i:i+2],16)/255) for i in(0,2,4))
COL={}
for l in open(COLOURS,encoding='utf8',errors='replace'):
    m=re.search(r'!COLOUR\s+(\S+)\s+CODE\s+(\d+)\s+VALUE\s+#(\w{6})(.*)',l)
    if m: COL[int(m[2])]=(m[3],m[4])
COL[16]=('9BA3A8','')
def mat(code):
    n='c'+code
    if n in bpy.data.materials: return bpy.data.materials[n]
    if code.lower().startswith('0x'): h,x=code[-6:],''
    else: h,x=COL.get(int(code),('9BA3A8',''))
    m=bpy.data.materials.new(n); m.use_nodes=True; b=m.node_tree.nodes['Principled BSDF']
    b.inputs['Base Color'].default_value=(*lin(h),1)
    metal='CHROME' in x or 'METAL' in x or 'PEARL' in x
    b.inputs['Roughness'].default_value=.8 if 'RUBBER' in x else .3 if metal else .4
    b.inputs['Metallic'].default_value=.8 if metal else 0
    if 'ALPHA' in x: b.inputs['Alpha'].default_value=.6
    return m
sc=bpy.context.scene
for o in list(bpy.data.objects): bpy.data.objects.remove(o)
engines=[e.identifier for e in bpy.types.RenderSettings.bl_rna.properties['engine'].enum_items]
sc.render.engine=next((e for e in('BLENDER_EEVEE_NEXT','BLENDER_EEVEE') if e in engines),'BLENDER_EEVEE')
sc.eevee.taa_render_samples=12
sc.render.resolution_x=sc.render.resolution_y=288; sc.render.film_transparent=True
sc.render.image_settings.file_format='WEBP'; sc.render.image_settings.color_mode='RGBA'; sc.render.image_settings.quality=90
sc.view_settings.view_transform='Standard'
w=bpy.data.worlds.new('w'); sc.world=w; w.use_nodes=True; bg=w.node_tree.nodes['Background']
cam=bpy.data.objects.new('cam',bpy.data.cameras.new('cam')); sc.collection.objects.link(cam); sc.camera=cam
suns=[]
for i in range(2):
    s=bpy.data.objects.new('s%d'%i,bpy.data.lights.new('s%d'%i,'SUN')); sc.collection.objects.link(s); suns.append(s)
def aim(o,d): o.rotation_euler=(-d).to_track_quat('-Z','Y').to_euler()
def ball(r,lo,hi):
    z=r.uniform(math.sin(math.radians(lo)),math.sin(math.radians(hi))); t=r.uniform(0,2*math.pi); q=math.sqrt(1-z*z); return Vector((q*math.cos(t),q*math.sin(t),z))
names=only or sorted(f[:-4] for f in os.listdir(SRC) if f.endswith('.dat'))[SH::N]
for name in names:
    if os.path.exists(f'{OUT}/{name}/{VIEWS-1:03d}.webp'): continue
    t0=time.time(); V=[];F=[];M=[];slots={}
    for l in open(SRC+name+'.dat',encoding='utf8',errors='replace'):
        if l[:2] in('3 ','4 '):
            p=l.split(); n=int(p[0]); i=len(V)
            for k in range(n): x,y,z=map(float,p[2+3*k:5+3*k]); V.append((x,z,-y))
            F.append(tuple(range(i,i+n))); M.append(slots.setdefault(p[1],len(slots)))
    if not F: print('EMPTY',name); continue
    lo=Vector([min(v[i] for v in V) for i in range(3)]); hi=Vector([max(v[i] for v in V) for i in range(3)]); c=(lo+hi)/2; k=2/max((hi-lo).length,1e-6)
    me=bpy.data.meshes.new(name); me.from_pydata([((v[0]-c.x)*k,(v[1]-c.y)*k,(v[2]-c.z)*k) for v in V],[],F)
    for code in slots: me.materials.append(mat(code))
    me.polygons.foreach_set('material_index',M); me.update()
    ob=bpy.data.objects.new(name,me); sc.collection.objects.link(ob); t1=time.time()
    r=random.Random(name); os.makedirs(f'{OUT}/{name}',exist_ok=True)
    for v in range(VIEWS):
        d=ball(r,12,90) if r.random()<.82 else ball(r,-90,12)
        fov=math.radians(r.uniform(22,52)); cam.data.angle=fov; cam.location=d*(1.03/math.sin(fov/2)); aim(cam,d)
        bg.inputs['Color'].default_value=(1,r.uniform(.88,1),r.uniform(.78,1),1); bg.inputs['Strength'].default_value=r.uniform(.35,1.1)
        for s,e in zip(suns,(r.uniform(1,3.5),r.uniform(0,1.5))): aim(s,ball(r,15,90) if d.z>0 else ball(r,-90,20)); s.data.energy=e; s.data.angle=r.uniform(.02,.6)
        sc.render.filepath=f'{OUT}/{name}/{v:03d}.webp'; bpy.ops.render.render(write_still=True)
    bpy.data.objects.remove(ob); bpy.data.meshes.remove(me)
    print(f'DONE {name} tris {len(F)} load {t1-t0:.1f}s draw {time.time()-t1:.1f}s',flush=True)
