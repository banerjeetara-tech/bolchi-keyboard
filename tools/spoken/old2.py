
import pickle
from cand import *; from vocab import *; from check import old; from build import VULGAR
from lists import NO
v,m=pickle.load(open('clf.pkl','rb')); ok,sok,no=pickle.load(open('dec.pkl','rb')); soft=pickle.load(open('soft.pkl','rb')); NOs={norm(w) for w in NO}
B,_=bnwords(); tell=lambda w: any(c in w for c in 'টডফ') or '্যা' in w or w.endswith('শন') or 'ক্স' in w
C=[w for w in B if tell(w) and w not in ok and w not in sok and w not in NOs and len(w)>=5]
O=old(C); C=[w for w in C if len(O[w])>=6 and O[w] in low and O[w] in rk and O[w] not in VULGAR and w[-2:]!='ের']
P=m.predict_proba(v.transform(['^'+w+'$' for w in C]))[:,1]
import gen
from build import opts
def lev(a,b):
    q=list(range(len(b)+1))
    for i,x in enumerate(a,1):
        n=[i]
        for j,y in enumerate(b,1): n.append(min(n[-1]+1,q[j]+1,q[j-1]+(x!=y)))
        q=n
    return q[-1]
r={}
for w,p in zip(C,P):
    if p<.4: continue
    b=opts(O[w])
    if not b: continue
    k=loose(key(w)); 
    if len(k)<6: continue
    d=min((lev(k,loose(g))+c*.5 for g,c in gen.keys(b,2.0,40).items()),default=9)
    if d<=(1.3 if len(k)<9 else 1.8 if len(k)<12 else 2.6): r[w]=O[w]
pickle.dump(r,open('old2.pkl','wb')); print(len(C),len(r)); import random; random.seed(1); print(random.sample(list(r.items()),250))
