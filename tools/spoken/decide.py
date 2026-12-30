import pickle,re
from canon import *; from lists import *; from cand import *
R=pickle.load(open('rowsp.pkl','rb'))
NO={norm(w) for w in NO}; YES={norm(w) for w in YES}
from check import old
OLD=old([r[1] for r in R if r[5]])
BAD=set('পিটার ভিক্টর হেক্টর নিউটন ব্যানানা'.split())
soft=set(); ok={}
no=set(NO)
for i,w,h,sfx,lab,tell,cost,p in R:
    if sfx: continue
    if w in NO: continue
    top=i<40000
    if w in YES: a=True
    elif tell: a=(top and (p>=.2 or cost<=.8)) or (p>=.5 and cost<=1.4) or lab==h
    else: a=(p>=.5 if top else (p>=.75 and cost<=1.0))
    o=OLD.get(w,'').lower()
    if not a and not top and not tell and len(loose(key(w)))>=5 and p>=.12 and cost<=1.2: a=True       # the rest of the list, read by hand on 30 Dec (the Bengali ones are in NO)
    if not a and tell and cost<=1.4 and (len(loose(key(w)))>=4 and p>=.1 or len(loose(key(w)))>=6): a=True
    if not a and tell and o==h: a=True                 # two different matchers agree
    if a: ok[w]=(h,i,p)
    elif p>=.15: soft.add(w); no.add(w)
    else: no.add(w)
sok={}
for i,w,h,sfx,lab,tell,cost,p in R:
    if not sfx: continue
    base=w
    # the stem the same look-up would use
    em=sfx[-1] if sfx[-1] in 'ইও' else ''
    st=w[:-len(norm(sfx))]
    if w in no or st in no: continue
    inlist=st in ok
    o=OLD.get(w,'').lower()
    if inlist or (p>=.5 and len(loose(key(st)))>=5): sok[w]=(h,sfx,i,p,st)
    else:
        no.add(w)
        if p>=.15: soft.add(w)
if __name__=='__main__':
    print(len(ok),len(sok),len(no),len(soft))
    s=sorted(sok.items(),key=lambda x:x[1][2])
    pickle.dump(soft,open('soft.pkl','wb'))
    pickle.dump((ok,sok,no),open('dec.pkl','wb'))
