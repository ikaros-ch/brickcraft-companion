# This card has faulty memory cells. Take all of its memory in 256 MB blocks, test them, keep hold of the bad ones, and give PyTorch only the good.
import torch,time
HELD=[]
def reserve(keep=1.8,rounds=3):
    D='cuda'; n=64<<20; idx=torch.arange(n,dtype=torch.int32,device=D); B=[]
    while torch.cuda.mem_get_info()[0]>keep*2**30: B.append(torch.empty(n,dtype=torch.int32,device=D))
    bad=set()
    for r in range(rounds):
        for pat in (0,-1,0x55555555,-0x55555556,None):
            for i,b in enumerate(B): b.copy_(idx*(-1640531527)+i) if pat is None else b.fill_(pat)
            for i,b in enumerate(B):
                if bool(((b^(idx*(-1640531527)+i)) if pat is None else (b^pat)).any()): bad.add(i)
    HELD.extend(B[i] for i in bad); good=len(B)-len(bad); b=None; B.clear()
    # nothing new may be taken from the card: only the good blocks that are now in PyTorch's own pool
    torch.cuda.set_per_process_memory_fraction(min(1.,torch.cuda.memory_reserved()/torch.cuda.get_device_properties(0).total_memory))
    print(f'graphics memory: {good} good blocks, {len(bad)} bad ones locked away',flush=True)
