import pickle
from canon import *; from vocab import rk
S,Lo,over=pickle.load(open('map.pkl','rb')); ok,sok,no=pickle.load(open('dec.pkl','rb'))
need=set()
for w in list(ok)+[v[4] for v in sok.values()]: need.add(loose(key(w)))
CAP={}
from vocab import low
names='monday tuesday wednesday thursday friday saturday sunday january february march april june july august september october november december english india indian christmas google facebook youtube internet american british bengali hindi excel whatsapp spotify reddit photoshop skype xerox america'.split()
def cap(w):
    if w in ('internet','xerox','march','may'): return 'March' if w=='march' else w
    if w in('youtube','whatsapp'): return {'youtube':'YouTube','whatsapp':'WhatsApp'}[w]
    if w in names: return w.capitalize()
    if w.startswith("i'"): return 'I'+w[1:]
    return w
def lim(w): return 1.15 if rk[w]<4000 else .9 if rk[w]<10000 else .65
keep={k:v for k,v in Lo.items() if k in need or v[2]<=lim(v[0])}
lines=[f'{k} {cap(v[0])}' for k,v in keep.items()]
o={k:v for k,v in over.items() if loose(k) in keep}
lines+=[f'={k} {cap(v[0])}' for k,v in o.items()]
from extra import X
lines+=[f'{a} {b}' for a,b in X.items()]
tell=lambda w: any(c in w for c in 'টডফ') or '্যা' in w or w.endswith('শন') or 'ক্স' in w
V=('লেন','বেন','তেন','ছেন','লাম','ছিল')
lines+=[f'{w} {cap(v[0])}' for w,v in ok.items() if w not in X and (not tell(w) and len(loose(key(w)))<5 or w.endswith(V))]
soft=pickle.load(open('soft.pkl','rb'))
import os
O2=pickle.load(open('old2.pkl','rb')) if os.path.exists('old2.pkl') else {}
lines+=[f'{w} {cap(v)}' for w,v in O2.items() if w not in X and w not in ok]
lines+=[w+(' ?' if w in soft else '') for w in no if w not in X and w not in O2]
# words that would embarrass her if a sound were misheard: never written, the Bengali stays
RUDE={'arse','pee','prick','fart','hose','stripper'}
bn=lambda w:'\u0980'<=w[0]<='\u09ff'
lines=[(l.split()[0] if bn(l) else '') if len(l.split())>1 and l.split()[1] in RUDE else l for l in lines]; lines=[l for l in lines if l]
b=sorted((l.encode() for l in set(lines)),key=lambda l:l.split(b' ')[0])
data=b'\n'.join(b)+b'\n'
open('/home/claude/bolchi-keyboard/app/src/main/assets/spoken.txt','wb').write(data)
import gzip; print(len(keep),len(o),len(no),len(data),len(gzip.compress(data)))
