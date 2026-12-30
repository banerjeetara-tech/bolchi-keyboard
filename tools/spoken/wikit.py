import re,collections,pickle
from check import run
S=[l.strip() for l in open('wiki.txt') if l.strip()][:20000]
R=run(S)
ok,sok,no=pickle.load(open('dec.pkl','rb'))
c=collections.Counter(); m={}; tot=0
pat=re.compile('[\u0980-\u09e3]+')
for r in R:
    a=pat.findall(r[0]); tot+=len(a)
words=sorted({w for r in R for w in pat.findall(r[0])}); cnt=collections.Counter(w for r in R for w in pat.findall(r[0]))
X={r[0]:r[2] for r in run(words)}
ch=[(cnt[w],w,X[w]) for w in words if X[w]!=w]; ch.sort(reverse=True)
print(tot,len(words),len(ch),sum(x[0] for x in ch))
tell=lambda w: any(q in w for q in 'টডফ') or '্যা' in w or w.endswith('শন') or 'ক্স' in w
nt=[x for x in ch if not tell(x[1])]; print(len(nt)); print(' '.join(f'{b}={d}' for a,b,d in nt[:900]))
print('=====tell'); print(' '.join(f'{b}={d}' for a,b,d in ch if tell(b))[:12000])
