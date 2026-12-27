# The trained model as the phone runs it: one-byte weights, and the 64 directions that say most about the areas of a picture.
import torch,timm,os,warnings,numpy as np,torch.nn as nn,torch.nn.functional as F
class Phone(nn.Module):
    def __init__(s,net):
        super().__init__(); s.b=net.b.cpu().float(); s.register_buffer('m',torch.tensor(net.m[0]).view(1,3,1,1)); s.register_buffer('d',torch.tensor(net.m[1]).view(1,3,1,1))
    def forward(s,x):
        t=s.b.forward_features((x-s.m)/s.d); return F.normalize(s.b.forward_head(t),dim=1),F.normalize(t[:,s.b.num_prefix_tokens:],dim=2)
def save(net,R,to):
    from onnxruntime.quantization import quantize_dynamic,QuantType
    import onnxruntime as o
    for m in net.modules():
        if hasattr(m,'fused_attn'): m.fused_attn=False
    n=Phone(net).eval(); x=torch.rand(2,3,224,224); big=os.path.join(to,'big.onnx'); small=os.path.join(to,'model.onnx')
    with warnings.catch_warnings():
        warnings.simplefilter('ignore'); torch.onnx.export(n,x,big,input_names=['image'],output_names=['whole','areas'],dynamic_axes={k:{0:'n'} for k in('image','whole','areas')},opset_version=17,dynamo=False)
    quantize_dynamic(big,small,weight_type=QuantType.QUInt8,per_channel=False,op_types_to_quantize=['MatMul']); os.remove(big)
    s=o.InferenceSession(small,providers=['CPUExecutionProvider']); got=s.run(None,{'image':x.numpy()})[0]; same=float((got*n(x)[0].detach().numpy()).sum(1).min())
    assert same>.8,f'the small model is too different from the trained one ({same:.2f})'
    T=[]
    for i in range(0,len(R),40): # two drawings of each part
        r=R[i:i+1].float()/255; al=r[...,3:]; t=s.run(None,{'image':(r[...,:3]*al+.5*(1-al)).permute(0,3,1,2).numpy()})[1][0]
        T.append(t[al.reshape(16,14,16,14).mean((1,3)).reshape(256).numpy()>.4])
    z=np.concatenate(T); mu=z.mean(0); V=np.linalg.svd(z-mu,full_matrices=False)[2][:64]; np.concatenate([mu[None],V]).astype('<f4').tofile(os.path.join(to,'areas.bin'))
