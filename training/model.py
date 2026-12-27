# The image model: makes drawings look like photos and trains on them. Used by train.py.
import torch,timm,math,time,torch.nn as nn,torch.nn.functional as F
import goodmem
D='cuda'; S=224; VIEWS=80
goodmem.reserve()
def norm(x,m): a,b=m; return (x-torch.tensor(a,device=x.device).view(1,3,1,1))/torch.tensor(b,device=x.device).view(1,3,1,1)
def U(n,a,b): return torch.rand(n,1,1,1,device=D)*(b-a)+a
def warp(x,n,smin,smax,shift,rot=True,persp=.25):
    a=(torch.rand(n,device=D)*2-1)*(math.pi if rot else .2); s=torch.rand(n,device=D)*(smax-smin)+smin; asp=torch.exp((torch.rand(n,device=D)-.5)*.24)
    c,d=torch.cos(a)/s,torch.sin(a)/s; t=(torch.rand(n,2,device=D)*2-1)*shift/s[:,None]
    y,z=torch.meshgrid(torch.linspace(-1,1,S,device=D),torch.linspace(-1,1,S,device=D),indexing='ij'); g=torch.stack([z,y],-1)[None].expand(n,-1,-1,-1)
    p=(torch.rand(n,2,device=D)*2-1)*persp; w=1+g[...,0]*p[:,0,None,None]+g[...,1]*p[:,1,None,None]; X,Y=g[...,0]/w*asp[:,None,None],g[...,1]/w
    q=torch.stack([X*c[:,None,None]-Y*d[:,None,None]+t[:,0,None,None],X*d[:,None,None]+Y*c[:,None,None]+t[:,1,None,None]],-1)
    return F.grid_sample(x,q,align_corners=False)
def background(n,pool):
    base=torch.rand(n,3,1,1,device=D)*U(n,.1,1); base=torch.where(U(n,0,1)<.45,U(n,0,1).expand(-1,3,-1,-1),base)
    x=base.expand(-1,-1,S,S).clone()
    for k in (2,5,14,56): x=x+F.interpolate(torch.randn(n,3 if k<14 else 1,k,k,device=D),(S,S),mode='bicubic')*U(n,0,.09)*(U(n,0,1)<.35)
    st=F.interpolate(torch.randn(n,1,1,40,device=D),(S,S),mode='bicubic')*U(n,0,.15)*(U(n,0,1)<.25); x=x+st # wood-like grain
    if pool is not None: # other parts at the edge of the picture
        o=warp(pool[torch.randint(len(pool),(n,),device='cpu')].to(D).permute(0,3,1,2).float()/255,n,.4,.8,.9); al=o[:,3:]*(U(n,0,1)<.25); x=x*(1-al)+o[:,:3]*al
    return x.clamp(0,1)
def photo(r,pool=None,hard=True):
    'r: uint8 n,S,S,4 renders -> pictures that look like photos'
    n=len(r); x=r.to(D).permute(0,3,1,2).float()/255; x=torch.cat([x[:,:3]*x[:,3:],x[:,3:]],1)
    x=warp(x,n,.72,1.2,.14) if hard else warp(x,n,.95,1.05,.02,persp=.02); al=x[:,3:].clamp(0,1); fg=x[:,:3]/al.clamp(min=1e-3)
    if hard:
        fg=fg**U(n,.6,1.7)*U(n,.55,1.35); g=fg.mean(1,True); fg=g+(fg-g)*U(n,.5,1.4); fg=fg+(1-fg)*U(n,0,.12)
        bg=background(n,pool); sh=F.avg_pool2d(F.pad(torch.roll(al,(6,5),(2,3)),(8,)*4,mode='replicate'),17,1)*U(n,0,.6); bg=bg*(1-sh)
    else: bg=U(n,.05,1)
    x=(fg*al+bg*(1-al)).clamp(0,1)
    if hard:
        x=x*(1+(torch.rand(n,3,1,1,device=D)-.5)*.3)*(1+F.interpolate((torch.rand(n,1,3,3,device=D)-.5)*.6,(S,S),mode='bicubic'))
        m=torch.rand(n,device=D)<.35; k=max(1,int(torch.randint(1,4,(1,))))*2+1; x=torch.where(m[:,None,None,None],F.avg_pool2d(F.pad(x,(k//2,)*4,mode='replicate'),k,1),x)
        x=x+torch.randn_like(x)*U(n,0,.06)
        c=torch.rand(n,2,device=D)*S; h=torch.rand(n,2,device=D)*60*(torch.rand(n,1,device=D)<.3); y,z=torch.arange(S,device=D)[None,:,None],torch.arange(S,device=D)[None,None,:]
        cut=((y-c[:,0,None,None]).abs()<h[:,0,None,None])&((z-c[:,1,None,None]).abs()<h[:,1,None,None]); x=torch.where(cut[:,None],torch.rand(n,3,1,1,device=D),x)
    return x.clamp(0,1)
class Net(nn.Module):
    def __init__(s,name,dim=256):
        super().__init__(); kw={'img_size':S} if 'vit' in name else {}
        s.b=timm.create_model(name,pretrained=True,num_classes=0,**kw); s.vit='vit' in name
        with torch.no_grad(): f=s.b.eval()(torch.zeros(1,3,S,S)).shape[1]
        s.h=nn.Linear(f,dim) if dim else None; c=s.b.pretrained_cfg; s.m=(c['mean'],c['std'])
    def forward(s,x): z=s.b(norm(x,s.m)); return F.normalize(s.h(z) if s.h is not None else z,dim=1)
def train(name,names,R,ids,steps,bs=128,lr=None,dim=0,every=300):
    net=Net(name,dim).to(D); lr=lr or (2e-5 if net.vit else 3e-4); ids_t=torch.tensor(ids)
    with torch.no_grad(): # class weights start where the untrained model puts each part
        net.eval(); w=[]
        for i in ids:
            with torch.autocast('cuda',torch.bfloat16): w.append(net(photo(R[i*80:i*80+80:2],R)).float().mean(0))
    w=torch.stack(w); W=nn.Parameter(F.normalize(F.normalize(w,dim=1)-F.normalize(w,dim=1).mean(0),dim=1).clone())
    o=torch.optim.AdamW([{'params':net.parameters(),'lr':lr,'weight_decay':.05},{'params':[W],'lr':1e-3,'weight_decay':0}])
    sc=torch.optim.lr_scheduler.OneCycleLR(o,[g['lr'] for g in o.param_groups],total_steps=steps,pct_start=.15); t=time.time(); L=A=0
    for s in range(steps):
        net.train(); c=torch.randint(len(ids),(bs//2,)).repeat(2); r=R[ids_t[c]*80+torch.randint(80,(bs,))]
        with torch.no_grad(): x=photo(r,R)
        with torch.autocast('cuda',torch.bfloat16): z=net(x)
        z=z.float(); c=c.to(D); cos=z@F.normalize(W,dim=1).T; m=.2*min(1,s/(steps*.3)); loss=F.cross_entropy(20*(cos-m*F.one_hot(c,len(ids))),c,label_smoothing=.05)
        assert loss.isfinite(),f'loss is not a number at step {s}'
        o.zero_grad(); loss.backward(); g=nn.utils.clip_grad_norm_(list(net.parameters())+[W],1.)
        if g.isfinite(): o.step()
        else: print('skipped a bad step',s,flush=True)
        sc.step(); L+=loss.item(); A+=(cos.argmax(1)==c).float().mean().item()
        if (s+1)%every==0 or s+1 in (50,150): 
            n=every if (s+1)%every==0 and s+1>every else (50 if s==49 else 100 if s==149 else every-150); print(f'{s+1} loss {L/n:.2f} acc {A/n:.2f} {time.time()-t:.0f}s',flush=True); L=A=0
    return net

