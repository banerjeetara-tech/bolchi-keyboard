import collections,glob,random
from canon import *; from vocab import rk,low
def lex(parts=('train','test','dev')):
    L=collections.defaultdict(collections.Counter)
    for p in parts:
        for l in open(glob.glob(f'/home/claude/data/dak/*/bn/lexicons/*{p}.tsv')[0],errors='ignore'):
            a=l.rstrip('\n').split('\t')
            if len(a)==3: L[norm(a[0])][a[1]]+=int(a[2])
    return L
def find(b,Lo,over):
    k=key(b)
    if not k: return None
    h=over.get(k) or Lo.get(loose(k)); return h and h[0]
def ev(Lo,over,parts,show=60):
    L=lex(parts);ok=bad=none=0;ex=[];nn=[]
    for b,c in L.items():
        t,n=c.most_common(1)[0]
        if t not in low or t not in rk or rk[t]>20000 or n<3 or len(t)<4: continue
        h=find(b,Lo,over)
        if h is None: none+=1; nn.append((b,key(b),t))
        elif h==t: ok+=1
        else: bad+=1; ex.append((b,t,h))
    print(parts,ok,bad,none); random.seed(3)
    print(random.sample(ex,min(show,len(ex)))); print(random.sample(nn,min(show,len(nn))))
