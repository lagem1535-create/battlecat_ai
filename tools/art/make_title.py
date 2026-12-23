"""픽셀 제목 그림을 만듦. 글꼴은 Jua(OFL). 실행: python3 make_title.py jua.ttf"""
import sys, numpy as np
from PIL import Image, ImageDraw, ImageFont
from scipy import ndimage as nd
K=8
INK=(27,20,24); WHITE=(255,255,255)
def glyph(ch,size,tilt,fat):
    f=ImageFont.truetype(sys.argv[1],size*K); m=Image.new('L',(size*K*2,size*K*2)); ImageDraw.Draw(m).text((size*K,size*K),ch,255,font=f,anchor='mm')
    m=m.rotate(tilt,Image.BICUBIC); m=np.asarray(m)/255.
    # 획 굵기를 글자마다 맞춤
    m=m>.5; n=int(abs(K*fat)); g=nd.generate_binary_structure(2,1)
    if n: m=(nd.binary_dilation if fat>0 else nd.binary_erosion)(m,structure=g,iterations=n)
    h=m.shape[0]//K*K; a=m[:h,:h].reshape(h//K,K,h//K,K).mean((1,3)); return a>.5
def disk(r):
    y,x=np.mgrid[-r:r+1,-r:r+1]; return x*x+y*y<=r*r+r*.8
def grow(m,r): return nd.binary_dilation(m,structure=disk(r))
def word(cv,chars,pal):
    H,W=cv.shape[:2]; ms=[]
    for ch,x,y,size,tilt,fat in chars:
        g=glyph(ch,size,tilt,fat); m=np.zeros((H,W),bool); h,w=g.shape; y0,x0=y-h//2,x-w//2
        ys,xs=np.nonzero(g); ok=(ys+y0>=0)&(ys+y0<H)&(xs+x0>=0)&(xs+x0<W); m[ys[ok]+y0,xs[ok]+x0]=1; ms.append((m,y,size))
    al=np.any([m for m,_,_ in ms],0)
    out=grow(al,6); sh=np.zeros_like(out); sh[3:]=out[:-3]
    def put(m,c): cv[m]=(*c,255)
    put(sh|out,INK); put(grow(al,4),WHITE)
    line,top,mid,low,hi=pal
    d=grow(al,2); dn=np.zeros_like(d); dn[2:]=al[:-2]; put(d,line); put(dn&~al,tuple(int(v*.72) for v in line))
    for m,y,size in ms:
        yy=np.arange(H)[:,None]*np.ones((1,W))
        put(m,mid); put(m&(yy<y-size*.12),top)
        # 경계는 바둑판 디더링
        b=(np.abs(yy-(y-size*.12))<1.5)&((np.indices((H,W)).sum(0)%2)==0); put(m&b,top)
        put(m&(yy>y+size*.22),low); b=(np.abs(yy-(y+size*.22))<1.5)&((np.indices((H,W)).sum(0)%2)==0); put(m&b,low)
        up=np.zeros_like(m); up[1:]=m[:-1]; put(m&~up&(yy<y),hi)
def pad(cv,cx,cy):
    H,W=cv.shape[:2]; y,x=np.mgrid[:H,:W]
    b=((np.abs(x-cx)<=11)&(np.abs(y-cy)<=7))|((x-cx+11)**2+(y-cy)**2<=62)|((x-cx-11)**2+(y-cy)**2<=62)
    for s in (-1,1):   # 고양이 귀
        for k in range(8): b|=(y==cy-7-k)&(np.abs(x-(cx+s*10))<=(7-k)*.75)
    def put(m,c): cv[m]=(*c,255)
    o=grow(b,5); sh=np.zeros_like(o); sh[3:]=o[:-3]; put(o|sh,INK); put(grow(b,3),WHITE); put(grow(b,1),INK); put(b,(255,120,150)); put(b&(y>cy+3),(222,80,118)); up=np.zeros_like(b); up[1:]=b[:-1]; put(b&~up,(255,176,194))
    put((np.abs(x-cx+10)<=1)&(np.abs(y-cy)<=4)|(np.abs(x-cx+10)<=4)&(np.abs(y-cy)<=1),WHITE)
    put((x-cx-7)**2+(y-cy-2)**2<=5,(255,226,92)); put((x-cx-13)**2+(y-cy+2)**2<=5,(110,226,245))
def cut(cv):
    a=cv[...,3]>0; ys,xs=np.nonzero(a); return Image.fromarray(cv[ys.min():ys.max()+1,xs.min():xs.max()+1])
RED=((196,38,44),(255,246,176),(255,214,64),(255,170,40),(255,255,232))
BLUE=((24,66,150),(222,252,255),(112,224,244),(58,178,226),(255,255,255))
W,H=230,134; cv=np.zeros((H,W,4),np.uint8)
word(cv,[('냥',34,38,48,5,.2),('시',80,36,47,2,.35),('뮬',126,38,54,0,-.3)],RED)
word(cv,[('패',132,93,50,0,-.15),('드',181,91,48,4,.2)],BLUE)
pad(cv,74,95)
cut(cv).save('title.png')
# 앱 아이콘: 108칸짜리 적응형 아이콘의 앞 그림
cv=np.zeros((76,76,4),np.uint8); pad(cv,38,40); Image.fromarray(cv).save('icon.png')
bg=np.zeros((76,76,3),np.uint8); y,x=np.mgrid[:76,:76]; r=(np.floor((np.arctan2(y-40,x-38)/(2*np.pi)+1)*24)%2)==0
bg[:]=(255,170,52); bg[r]=(255,196,84); Image.fromarray(bg).save('icon_bg.png')
