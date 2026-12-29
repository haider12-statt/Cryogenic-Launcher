"""poltrona sem textura embutida (a imagem vai em sofa.webp, o app põe no material de neve) + partículas de neve na superfície dela"""
import sys, io, struct, numpy as np, pygltflib as G
from PIL import Image
A='/home/claude/cryogenic-launcher/CryogenicLauncher/src/main/assets/companion/'; O='/home/claude/snow/out/'
import os; os.makedirs(O,exist_ok=True)
SRC='/home/claude/snow/sofa_prev.glb'
g=G.GLTF2().load(SRC); blob=g.binary_blob()
def acc(i):
    a=g.accessors[i]; bv=g.bufferViews[a.bufferView]; n={'SCALAR':1,'VEC2':2,'VEC3':3}[a.type]; dt={5126:np.float32,5125:np.uint32,5123:np.uint16}[a.componentType]
    return np.frombuffer(blob,dt,a.count*n,(bv.byteOffset or 0)+(a.byteOffset or 0)).reshape(a.count,n)
pr=g.meshes[0].primitives[0]; P=acc(pr.attributes.POSITION); UV=acc(pr.attributes.TEXCOORD_0); N=acc(pr.attributes.NORMAL); F=acc(pr.indices).reshape(-1,3)
# ---- textura separada ----
src=G.GLTF2().load('/home/claude/hyoka2/sofa_new.glb'); b=src.binary_blob(); m=src.materials[src.meshes[0].primitives[0].material]; im=src.images[src.textures[m.pbrMetallicRoughness.baseColorTexture.index].source]; bv=src.bufferViews[im.bufferView]
tex=Image.open(io.BytesIO(b[bv.byteOffset:bv.byteOffset+bv.byteLength])).convert('RGB').resize((2048,2048),Image.LANCZOS); tex.save(O+'sofa.webp',quality=90,method=6)
# ---- neve ----
FR0,FR1,DUR=-0.48,1.22,1.85          # iguais aos do CompanionSnow.kt
def front(t): u=np.clip(t/DUR,0,1); return FR0+(FR1-FR0)*(0.35*u+0.65*u*u*(3-2*u))
tt=np.linspace(0,DUR,4000); ff=front(tt); when=lambda f: np.interp(f,ff,tt)
rng=np.random.default_rng(7); T=P[F]; n=np.cross(T[:,1]-T[:,0],T[:,2]-T[:,0]); ar=np.linalg.norm(n,axis=1)/2; n/=np.maximum(ar*2,1e-9)[:,None]
w=ar*np.where(n[:,2]<-0.3,0.25,1)*np.where(n[:,1]<-0.5,0.15,1)
def sample(k):
    f=rng.choice(len(F),k,p=w/w.sum()); r=rng.random((k,2)); r1=np.sqrt(r[:,0]); q=np.c_[1-r1,r1*(1-r[:,1]),r1*r[:,1]]; return np.einsum('ki,kij->kj',q,T[f]),n[f]
rows=[]
for kind,k,size,life in ((0,1300,(0.0045,0.011),(0.9,1.7)),(1,130,(0.009,0.026),(1.1,2.0)),(2,34,(0.12,0.22),(1.0,1.6))):
    p,nn=sample(k); order=0.80*(1-p[:,1]/0.92)+0.20*np.abs(p[:,0])/0.504
    t0=when(order+rng.uniform(-0.13,0.13,k))-0.02; r=lambda a,b:rng.uniform(a,b,k)
    out=np.c_[p[:,0]*1.0,np.zeros(k),p[:,2]*0.6+0.12]; out/=np.maximum(np.linalg.norm(out,axis=1),0.15)[:,None]
    v=nn*r(0.05,0.22)[:,None]+out*r(0.02,0.20)[:,None]+np.c_[np.zeros(k),r(0.05,0.34),np.zeros(k)]
    fly=rng.random(k)<0.16; v[fly,1]+=r(0.35,0.95)[fly]; v[fly,2]+=r(0.0,0.25)[fly]        # algumas sobem até a altura do rosto
    if kind==2: v*=0.45
    rows.append(np.c_[p+nn*0.006,v,t0,size[0]+(size[1]-size[0])*rng.random(k)**1.8,r(*life),rng.random(k),np.full(k,kind)])
R=np.concatenate(rows).astype('<f4'); R=R[np.argsort(R[:,2])]     # de trás para a frente
open(O+'snow.bin','wb').write(struct.pack('<I',len(R))+R.tobytes()); print('particulas',len(R),'nasc',R[:,6].min(),R[:,6].max(),'fim',(R[:,6]+R[:,8]).max())
# ---- glb só com a malha (textura de enfeite 8x8 para o material padrão, usado se o de neve não abrir) ----
out=bytearray(); bvs=[]; accs=[]
def add(arr,ct,ty,target,mm=False):
    while len(out)%4: out.append(0)
    o=len(out); d=np.ascontiguousarray(arr).tobytes(); out.extend(d); bvs.append(G.BufferView(buffer=0,byteOffset=o,byteLength=len(d),target=target)); a=G.Accessor(bufferView=len(bvs)-1,componentType=ct,count=len(arr),type=ty)
    if mm: a.min=[float(x) for x in arr.min(0)]; a.max=[float(x) for x in arr.max(0)]
    accs.append(a); return len(accs)-1
at=G.Attributes(POSITION=add(P,5126,'VEC3',34962,True),NORMAL=add(N,5126,'VEC3',34962),TEXCOORD_0=add(UV,5126,'VEC2',34962)); ii=add(F.astype(np.uint16).ravel() if len(P)<65536 else F.ravel(),5123 if len(P)<65536 else 5125,'SCALAR',34963)
b8=io.BytesIO(); Image.new('RGB',(8,8),(20,28,52)).save(b8,'JPEG'); tj=b8.getvalue()
while len(out)%4: out.append(0)
o=len(out); out.extend(tj); bvs.append(G.BufferView(buffer=0,byteOffset=o,byteLength=len(tj)))
gl=G.GLTF2(asset=G.Asset(version='2.0',generator='Cryogenic Hyoka'),scene=0,scenes=[G.Scene(nodes=[0])],nodes=[G.Node(name='Sofa',mesh=0)],meshes=[G.Mesh(name='Sofa',primitives=[G.Primitive(attributes=at,indices=ii,material=0)])],
    materials=[G.Material(name='Sofa',pbrMetallicRoughness=G.PbrMetallicRoughness(baseColorTexture=G.TextureInfo(index=0),metallicFactor=0.0,roughnessFactor=1.0),doubleSided=True,alphaMode='BLEND',extensions={'KHR_materials_unlit':{}})],
    textures=[G.Texture(source=0,sampler=0)],images=[G.Image(bufferView=len(bvs)-1,mimeType='image/jpeg')],samplers=[G.Sampler(magFilter=9729,minFilter=9987,wrapS=10497,wrapT=10497)],accessors=accs,bufferViews=bvs,buffers=[G.Buffer(byteLength=len(out))],extensionsUsed=['KHR_materials_unlit'])
gl.set_binary_blob(bytes(out)); gl.save_binary(O+'sofa.glb')
for l in range(6): tex.convert('RGBA').resize((2048>>l,2048>>l),Image.LANCZOS if l==0 else Image.BOX).tofile if False else open(f'/home/claude/snow/desk/tex{l}.raw','wb').write(tex.convert('RGBA').resize((2048>>l,2048>>l),Image.BOX).tobytes())
print({f:os.path.getsize(O+f) for f in os.listdir(O)}, 'uv',UV.min(0),UV.max(0))
