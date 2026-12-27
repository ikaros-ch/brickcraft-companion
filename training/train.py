"""From a .brick to the files the app recognises its parts with. See README.md.

  python training/train.py bundle.brick                  learn a new version of the bundle with the model the app has (2 minutes)
  python training/train.py bundle.brick --train          train the model again on the bundle's 3D models first (about 40 minutes)
  ... --photos photos                                    also measure it on photos: photos/<part number>/*.jpg
  ... --install                                          put the result into the app; without it the app isn't changed
"""
import argparse,glob,os,re,shutil,subprocess,sys,time,zipfile
HERE=os.path.dirname(os.path.abspath(__file__)); ROOT=os.path.dirname(HERE); ASSETS=os.path.join(ROOT,'app/src/main/assets/recog')
p=argparse.ArgumentParser(description=__doc__,formatter_class=argparse.RawDescriptionHelpFormatter); A=p.add_argument
A('brick'); A('--train',action='store_true'); A('--photos'); A('--install',action='store_true')
A('--work',default=os.path.join(ROOT,'training/work')); A('--steps',type=int,default=1500); A('--batch',type=int,default=128); A('--only',nargs='*',default=[],help='train on these parts only, for a quick try')
A('--blender',default=(sorted(glob.glob('C:/Program Files/Blender Foundation/*/blender.exe')) or ['blender'])[-1]); A('--colours',default='C:/Program Files/Studio 2.0/ldraw/LDConfig.ldr')
a=p.parse_args(); work=os.path.abspath(a.work); new=os.path.join(work,'new'); os.makedirs(new,exist_ok=True); brick=os.path.abspath(a.brick); t0=time.time()
def say(*x): print(f'[{time.time()-t0:4.0f}s]',*x,flush=True)
def gradle(find,**env):
    e=dict(os.environ,BRICK=brick,**env); cmd=[os.path.join(ROOT,'gradlew.bat' if os.name=='nt' else 'gradlew'),'testDebugUnitTest','--tests','*RecogniseTest','--console=plain','-q']
    r=subprocess.run(cmd,cwd=ROOT,env=e,capture_output=True,text=True)
    if r.returncode: sys.exit('Gradle failed:\n'+r.stdout[-3000:]+r.stderr[-3000:])
    x=open(glob.glob(os.path.join(ROOT,'app/build/test-results/testDebugUnitTest/*RecogniseTest.xml'))[0],encoding='utf8').read()
    got=[re.sub(r'<[^>]*>|<!\[CDATA\[|\]\]>','',l.replace('<![CDATA[','')).strip() for l in x.splitlines() if find in l]
    if not got: sys.exit(f'the app\'s code did not say "{find}"')
    return got

if a.train:
    import numpy as np,torch
    from PIL import Image
    from concurrent.futures import ThreadPoolExecutor
    parts=os.path.join(work,'parts'); draw=os.path.join(work,'drawings'); shutil.rmtree(parts,ignore_errors=True); os.makedirs(parts)
    with zipfile.ZipFile(brick) as z:
        for n in z.namelist():
            q=n.replace('\\','/').split('/')
            if len(q)>1 and q[-2]=='parts' and q[-1].lower().endswith('.dat'):
                f=os.path.basename(q[-1]); d=z.read(n); open(os.path.join(parts,f),'wb').write(d)
                old=os.path.join(draw,f[:-4],'size.txt') # drawn again when the 3D model changed
                if os.path.exists(old) and open(old).read()!=str(z.getinfo(n).CRC): shutil.rmtree(os.path.dirname(old))
                os.makedirs(os.path.dirname(old),exist_ok=True); open(old,'w').write(str(z.getinfo(n).CRC))
    names=sorted(a.only or [f[:-4] for f in os.listdir(parts)]); say('drawing',len(names),'parts with Blender')
    run=[subprocess.Popen([a.blender,'-b','--factory-startup','-P',os.path.join(HERE,'draw.py'),'--',parts,a.colours,draw,'80',str(i),'3',*names[i::3]],stdout=open(os.path.join(work,f'draw{i}.log'),'w'),stderr=subprocess.STDOUT) for i in range(3) if names[i::3]]
    if any([r.wait() for r in run]): sys.exit(f'Blender failed, see {work}/draw*.log')
    names=[n for n in names if len(glob.glob(os.path.join(draw,n,'*.webp')))==80]; say(len(names),'parts drawn')
    if len(names)<2: sys.exit('nothing to train on')
    f=lambda x: np.asarray(Image.open(x).convert('RGBA').resize((224,224),Image.LANCZOS))
    with ThreadPoolExecutor(12) as ex: R=torch.from_numpy(np.stack(list(ex.map(f,[os.path.join(draw,n,f'{i:03d}.webp') for n in names for i in range(80)]))))
    sys.path.insert(0,HERE); import model as M, export
    torch.manual_seed(0); net=M.train('vit_small_patch14_reg4_dinov2.lvd142m',names,R,list(range(len(names))),a.steps,bs=a.batch,every=max(1,a.steps//10)); torch.save(net.state_dict(),os.path.join(work,'model.pt')); say('trained')
    export.save(net,R,new); say('made smaller for the phone:',round(os.path.getsize(new+'/model.onnx')/1e6),'MB')
else:
    for n in('model.onnx','areas.bin'): shutil.copy(os.path.join(ASSETS,n),new)
say(*gradle('learned ',RECOG=new,LEARN_TO=os.path.join(new,'known.bin')))
if a.photos:
    from PIL import Image,ImageOps
    out=os.path.join(work,'photos'); shutil.rmtree(out,ignore_errors=True); os.makedirs(out); rows=[]
    for f in sorted(glob.glob(os.path.join(a.photos,'*','*'))):
        if f.lower().endswith(('.jpg','.jpeg','.png','.webp')):
            im=ImageOps.exif_transpose(Image.open(f)).convert('RGB'); im.thumbnail((1024,1024)); o=os.path.join(out,f'{len(rows)}.ppm'); im.save(o); rows.append(f'photos\t{os.path.basename(os.path.dirname(f))}\t{o}')
    if not rows: sys.exit('no photos: they go in '+a.photos+'/<part number>/')
    open(work+'/photos.tsv','w',encoding='utf8').write('\n'.join(rows)); say('new:',*gradle('SCORE ',RECOG=new,PHOTOS=work+'/photos.tsv'))
    if a.train and os.path.exists(ASSETS+'/known.bin'): say('now in the app:',*gradle('SCORE ',PHOTOS=work+'/photos.tsv'))
if a.install:
    for n in('model.onnx','areas.bin','known.bin'): shutil.copy(os.path.join(new,n),ASSETS)
    say('Installed into the app.'+(' The model changed: add 1 to LEARNED_WITH in Known.kt and run this again, so that phones learn their other bundles again.' if a.train else ''))
else: say('Ready in',new+'. Add --install to put it into the app.')
