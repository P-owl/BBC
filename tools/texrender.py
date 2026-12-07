"""제7성전 모델을 텍스처째 그려 보는 미리보기 (MC Cuboid UV 규칙 그대로). 사용: texrender.py 출력.png 모습 [yaw pitch] ..."""
import importlib.util, sys, math
from PIL import Image, ImageDraw
sp=importlib.util.spec_from_file_location('g',__import__('os').path.join(__import__('os').path.dirname(__import__('os').path.abspath(__file__)),'gen_scripture.py'));g=importlib.util.module_from_spec(sp);sp.loader.exec_module(g)
P=g.parts(); TEX=Image.open(g.PNG).convert('RGBA').load()
def corners(x0,y0,z0,sx,sy,sz,rot,piv):
    X=(x0,x0+sx);Y=(y0,y0+sy);Z=(z0,z0+sz)
    v=[None,(X[0],Y[0],Z[0]),(X[1],Y[0],Z[0]),(X[1],Y[1],Z[0]),(X[0],Y[1],Z[0]),(X[0],Y[0],Z[1]),(X[1],Y[0],Z[1]),(X[1],Y[1],Z[1]),(X[0],Y[1],Z[1])]
    if rot:
        v=[None]+[tuple(a+b for a,b in zip(g._rot(*rot,q),piv)) for q in v[1:]]
    return v
def quads(u,v,sx,sy,sz,V):
    k=u;l=u+sz;m=u+sz+sx;n=u+sz+sx+sx;o=u+sz+sx+sz;p=u+2*sz+2*sx;r=v;s=v+sz;t=v+sz+sy
    return [((V[6],V[5],V[1],V[2]),l,r,m,s),((V[3],V[4],V[8],V[7]),m,s,n,r),((V[1],V[5],V[8],V[4]),k,s,l,t),
            ((V[2],V[1],V[4],V[3]),l,s,m,t),((V[6],V[2],V[3],V[7]),m,s,o,t),((V[5],V[6],V[7],V[8]),o,s,p,t)]
def render(form,yaw,pit,W=900,H=560,S=None):
    cy,sy_,cp,sp_=math.cos(math.radians(yaw)),math.sin(math.radians(yaw)),math.cos(math.radians(pit)),math.sin(math.radians(pit))
    polys=[]
    pts_all=[]
    for f,name,mat,u,v,x0,y0,z0,sx,sy,sz,rot,piv in P:
        if f!=form: continue
        V=corners(x0,y0,z0,sx,sy,sz,rot,piv)
        for (A,B,C,D),u1,v1,u2,v2 in quads(u,v,sx,sy,sz,V):
            # 꼭짓점: A=(u2,v1) B=(u1,v1) C=(u1,v2) D=(u2,v2)
            nu=max(1,int(round(abs(u2-u1)))); nv=max(1,int(round(abs(v2-v1))))
            for a in range(nu):
                for b in range(nv):
                    tu=min(u1,u2)+a; tv=min(v1,v2)+b
                    col=TEX[int(tu),int(tv)] if 0<=tu<g.TW and 0<=tv<g.TH else (0,0,0,0)
                    if col[3]<128: continue
                    def P3(fa,fb):   # fa: 0..1 from u1→u2, fb: 0..1 from v1→v2
                        return tuple(B[i]*(1-fa)*(1-fb)+A[i]*fa*(1-fb)+C[i]*(1-fa)*fb+D[i]*fa*fb for i in range(3))
                    fa0=(tu-u1)/(u2-u1) if u2!=u1 else 0; fa1=(tu+1-u1)/(u2-u1) if u2!=u1 else 1
                    fb0=(tv-v1)/(v2-v1) if v2!=v1 else 0; fb1=(tv+1-v1)/(v2-v1) if v2!=v1 else 1
                    q=[P3(fa0,fb0),P3(fa1,fb0),P3(fa1,fb1),P3(fa0,fb1)]
                    polys.append((q,col[:3]))
                    pts_all+=q
    def proj(p):
        x,y,z=p
        # 화면 가로 = y (무기 길이), 세로 = z (아래 +), x 깊이
        X=y*cy+x*sy_; Dp=-y*sy_+x*cy
        Y=z*cp+Dp*sp_; D2=-z*sp_+Dp*cp
        return X,Y,D2
    pr=[proj(p) for p in pts_all]
    mnx=min(a for a,_,_ in pr);mxx=max(a for a,_,_ in pr);mny=min(b for _,b,_ in pr);mxy=max(b for _,b,_ in pr)
    S=S or min((W-40)/(mxx-mnx),(H-40)/(mxy-mny))
    im=Image.new('RGB',(W,H),(214,220,228)); d=ImageDraw.Draw(im)
    out=[]
    for q,col in polys:
        pq=[proj(p) for p in q]
        out.append((sum(p[2] for p in pq)/4,[(20+(p[0]-mnx)*S,20+(p[1]-mny)*S) for p in pq],col))
    for _,pts,col in sorted(out,key=lambda t:-t[0]): d.polygon(pts,fill=col)
    return im
args=sys.argv[2:]
ims=[]
i=0
while i<len(args):
    form=args[i]; yaw=float(args[i+1]); pit=float(args[i+2]); i+=3
    ims.append(render(form,yaw,pit))
S=Image.new('RGB',(900*min(2,len(ims)),560*((len(ims)+1)//2)))
for k,im in enumerate(ims): S.paste(im,((k%2)*900,(k//2)*560))
S.save(sys.argv[1])
