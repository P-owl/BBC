"""제7성전 모습마다 렌더러용 면 목록 (팔 좌표, 주먹 기준 · 뒤집기 전, MC Cuboid UV 그대로) + 텍스처 → renderer/scr.json"""
import importlib.util, json, math, base64, sys
sp=importlib.util.spec_from_file_location('g',__import__('os').path.join(__import__('os').path.dirname(__import__('os').path.abspath(__file__)),'gen_scripture.py'));g=importlib.util.module_from_spec(sp);sp.loader.exec_module(g)
P=g.parts()
def corners(x0,y0,z0,sx,sy,sz,rot,piv):
    X=(x0,x0+sx);Y=(y0,y0+sy);Z=(z0,z0+sz)
    v=[None,(X[0],Y[0],Z[0]),(X[1],Y[0],Z[0]),(X[1],Y[1],Z[0]),(X[0],Y[1],Z[0]),(X[0],Y[0],Z[1]),(X[1],Y[0],Z[1]),(X[1],Y[1],Z[1]),(X[0],Y[1],Z[1])]
    if rot: v=[None]+[tuple(a+b for a,b in zip(g._rot(*rot,q),piv)) for q in v[1:]]
    return v
def quads(u,v,sx,sy,sz,V):
    k=u;l=u+sz;m=u+sz+sx;n=u+sz+sx+sx;o=u+sz+sx+sz;p=u+2*sz+2*sx;r=v;s=v+sz;t=v+sz+sy
    return [((V[6],V[5],V[1],V[2]),l,r,m,s),((V[3],V[4],V[8],V[7]),m,s,n,r),((V[1],V[5],V[8],V[4]),k,s,l,t),
            ((V[2],V[1],V[4],V[3]),l,s,m,t),((V[6],V[2],V[3],V[7]),m,s,o,t),((V[5],V[6],V[7],V[8]),o,s,p,t)]
out={}
for f in g.FORMS:
    S=g.FSCALE[f]; OY=g.OY[f]; Q=[]
    for form,name,mat,u,v,x0,y0,z0,sx,sy,sz,rot,piv in P:
        if form!=f: continue
        V=corners(x0,y0,z0,sx,sy,sz,rot,piv)
        for (A,B,C,D),u1,v1,u2,v2 in quads(u,v,sx,sy,sz,V):
            pts=[]; uvs=[]
            for vert,(uu,vv) in ((A,(u2,v1)),(B,(u1,v1)),(C,(u1,v2)),(D,(u2,v2))):
                pts.append([round(vert[0]*S,4),round((vert[1]+OY)*S,4),round(vert[2]*S,4)]); uvs.append([uu/g.TW,1-vv/g.TH])
            Q.append([pts,uvs])
    out[f]={'flip':g.FLIP[f],'ox':g.OX,'quads':Q}
out['_tex']='data:image/png;base64,'+base64.b64encode(open(g.PNG,'rb').read()).decode()
json.dump(out,open(sys.argv[1] if len(sys.argv)>1 else '/home/claude/work/renderer/scr.json','w'))
print({f:len(out[f]['quads']) for f in g.FORMS})
