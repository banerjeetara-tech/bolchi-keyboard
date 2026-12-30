import pickle,re
from canon import *; from lexeval import *; from vocab import *
from wordfreq import top_n_list
S,Lo,over=pickle.load(open('map.pkl','rb'))
ENDS=[("ে","e"),("ের","er"),("র","r"),("কে","ke"),("তে","te"),("েরা","era"),("রা","ra"),("দের","der"),("টা","ta"),("টি","ti"),("টার","tar"),("টায়","tay"),("টাকে","take"),("দেরকে","derke"),("গুলো","gulo"),("গুলি","guli"),("গুলোর","gulor"),("গুলোকে","guloke")]
def look(w):
    k=key(w)
    if not k or len(loose(k))<2: return None
    h=over.get(k) or Lo.get(loose(k)); return h
from lists import NO as _NO
_NO={norm(x) for x in _NO}
def full(w):
    w=norm(w); h=look(w)
    if h: return h[0],'',h[2]
    for base,em in ((w,''),(w[:-1],w[-1:]) if w[-1:] in 'ইও' else (None,None)):
        if base is None: continue
        if em:
            h=look(base)
            if h: return h[0],em,h[2]
        for e,_ in ENDS:
            if base.endswith(norm(e)) and len(base)>len(e)+1:
                st=base[:-len(norm(e))]
                if st[-1]=='্' or st in _NO or len(loose(key(st) or ''))<3: continue
                h=look(st)
                if h: return h[0],e+em,h[2]
    return None
def bnwords():
    out=[];seen=set()
    for w in top_n_list('bn',300000):
        w=norm(w)
        if re.fullmatch('[\u0980-\u09e3]+',w) and w not in seen: seen.add(w); out.append(w)
    return out,seen
if __name__=='__main__':
    B,seen=bnwords(); import os; L=lex(('train',) if os.environ.get('HOLD') else ('train','test','dev')); print(len(B))
    tell=lambda w: any(c in w for c in 'টডফ') or '্যা' in w or w.endswith('শন') or 'ক্স' in w
    rows=[]
    for i,w in enumerate(B):
        h=full(w)
        if not h: continue
        lab=L.get(w); t=lab.most_common(1)[0][0] if lab else None
        rows.append((i,w,h[0],h[1],t,tell(w),h[2]))
    pickle.dump(rows,open('rows.pkl','wb'))
    import collections
    print(len(rows),collections.Counter((r[5],r[3]!='',r[4] is None,r[4]==r[2]) for r in rows))
