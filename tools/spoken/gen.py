# How English words sound when a Bengali speaker says them: CMU phones + the spelling -> sound keys (see canon.py).
import cmudict,re,sys,heapq,math
CMU=cmudict.dict()
# phone -> possible letters (for lining up spelling and sound)
G={'AA':['a','o','ah','ea','au','aw','ho','e'],'AE':['a','ai','au','i'],'AH':['u','o','a','e','i','ou','oo','y','ia','io','ea','eo','iou','ai','oe','ei','ah'],'AO':['o','a','au','aw','ou','oa','augh','ough','oo'],
'AW':['ow','ou','au','ough','o'],'AY':['i','y','ie','igh','ai','eye','ye','uy','eigh','ei','ay','is','ui','oi'],'EH':['e','a','ea','ai','ei','ie','ae','u','eo','ay'],'ER':['er','or','ar','ir','ur','ear','re','our','r','eur','yr','oor','ere','ure','err','orr','urr','irr','ier','ro'],
'EY':['a','ay','ai','ey','ei','ea','eigh','e','aigh','et','ee','ae'],'IH':['i','e','y','a','ui','u','ee','ea','ie','ei','o','ai','ia'],'IY':['ee','ea','y','i','e','ie','ey','ei','eo','oe','ay','ae'],'OW':['o','ow','oa','ough','oe','ou','ew','eau','au','oo','owe'],
'OY':['oy','oi','uoy'],'UH':['oo','u','ou','o','eu'],'UW':['oo','u','ew','ue','o','ou','ui','ough','eu','oe','wo','ieu','oup'],
'B':['b','bb','pb'],'CH':['ch','tch','t','c','ti'],'D':['d','dd','ed','ld'],'DH':['th'],'F':['f','ff','ph','gh','lf'],'G':['g','gg','gh','gu','x'],'HH':['h','wh','j'],'JH':['j','g','dg','dge','d','gg','ge','di'],
'K':['k','c','ck','ch','cc','q','x','qu','cq','kh','lk','cqu'],'L':['l','ll','le'],'M':['m','mm','mb','mn','lm'],'N':['n','nn','kn','gn','pn','ne'],'NG':['ng','n','ngue'],'P':['p','pp','ph'],'R':['r','rr','wr','rh','re'],
'S':['s','ss','c','sc','ce','st','ps','x','z','sw','se'],'SH':['sh','ti','ci','ch','ssi','si','s','ss','sch','sci','ce','xi','t','sc'],'T':['t','tt','ed','bt','pt','ght','th','te','cht','d'],'TH':['th','h'],'V':['v','ve','f','lv'],
'W':['w','wh','u','o'],'Y':['y','i','u','e','j'],'Z':['z','s','zz','es','ss','x','se','sc'],'ZH':['s','si','g','ge','z','ti']}
def align(word,ph):
    """letters of each phone (None when it cannot be lined up)"""
    P=[p.rstrip('012') for p in ph]; n,m=len(P),len(word)
    INF=99; best=[[INF]*(m+1) for _ in range(n+1)]; bk=[[None]*(m+1) for _ in range(n+1)]; best[0][0]=0
    for i in range(n+1):
        for j in range(m+1):
            b=best[i][j]
            if b>=INF: continue
            if j<m and b+1.0<best[i][j+1]: best[i][j+1]=b+1.0; bk[i][j+1]=(i,j,'')
            if i<n:
                for g in G[P[i]]:
                    if word.startswith(g,j):
                        c=b+(0 if len(g)>1 else 0.05)
                        if c<best[i+1][j+len(g)]: best[i+1][j+len(g)]=c; bk[i+1][j+len(g)]=(i,j,g)
                c=b+(0.3 if P[i] in('K','S','G','Z','W','Y','AH') else 3)
                if c<best[i+1][j]: best[i+1][j]=c; bk[i+1][j]=(i,j,'-')
    if best[n][m]>=6: return None
    L=['']*n;i,j=n,m
    while (i,j)!=(0,0):
        a,b,g=bk[i][j]
        if a<i: L[a]=g
        i,j=a,b
    return L
def options(P,L,i):
    p=P[i];b=p.rstrip('012');s=p[-1] if p[-1].isdigit() else '';l=L[i];n=len(P)
    nxt=P[i+1].rstrip('012') if i+1<n else ''; prv=P[i-1].rstrip('012') if i else ''
    first=i==0; last=i==n-1
    O='O' if first else '.'       # অ: written at the start, unwritten inside
    if b=='AA':
        if l in('au','aw'): return [(O,0),('o',.7),('a',1)]
        if 'a' in l and 'o' not in l: return [('a',0)]+([('A',.5),(O,.6)] if first else [])
        return [(O,0),('a',1.2),('o',1)]
    if b=='AE': return [('A',0),('a',1),('e',1)]
    if b=='AH':
        if s in '12' and s:
            if 'o' in l and 'u' not in l: return [('a',0),('o',.7),(O,.6)]
            return [('a',0),(O,1.5)]
        if first and l=='a': return [('A',0),('e',.4),('a',.6),('O',1.2)]
        if l=='a': return [('a',.1),('A',1 if nxt!='L' else 1),(O,.6),('e',.9),('i',1.5)] if not last else [('a',0)]
        if l=='e': return [('e',0),(O,.4),('i',.6),('a',.9),('A',1.3)]
        if l in('i','y','ai','ei'): return [('i',0),('e',.7),(O,1),('ai',.4 if nxt=='Z' else 1)]
        if l=='io' and prv in('JH','G') : return [(O,0),('io',.5)]
        if l=='io' or l=='eo' or l=='ia' or l=='iou' or l=='ea': return [(O,0),('e',.8),('a',.9),('ia',.8),('A',1.3)]
        if 'o' in l: return [(O,0),('a',.7),('o',.4),('u',.8),('e',.9),('A',1.5)]
        if l=='u' and nxt=='T' and prv=='N': return [('i',0),('a',.5),('e',.6)]
        if l=='u': return [('u',0),('a',.6),(O,.7)] if prv=='Y' else [('a',0),('u',.6),(O,.7)]
        return [(O,0),('e',.6),('i',.6),('a',1)]
    if b=='AO':
        if nxt=='R': return [(O,0),('o',.2),('ua',1.3) if l=='a' else ('oa',1.2)]
        return [(O,0),('o',.7),('a',1.2)]
    if b=='AW': return [('au',0),('ao',.5)]
    if b=='AY': return [('ai',0),('i',1.2)] if nxt!='ER' and nxt!='AH' else [('ai',0),('a',.3)]
    if b=='EH':
        r=[('e',0),('A',.9)]
        if nxt=='R': r+=[('ea',.1),('eA',.5),('ia',1.3)]
        if l=='a': r+=[('a',1.2)]
        return r
    if b=='ER':
        r=[('ar',0),('r',.7)]
        if 'o' in l: r=[('r',.1),('ar',0),('or',.8)]
        if 'e' in l: r+=[('er',1)]
        if 'ear' in l: r+=[('iar',1.6)]
        if 'i' in l: r+=[('ir',1.2)]
        if 'ure' in l or 'ur' in l: r+=[('iur',1.3),('ur',1)]
        if 'ar' in l and not last: r+=[('Ar',.6)]
        if last: r=[x for x in r if x[0]!='er']+[('a',1.8)]
        return r
    if b=='EY':
        r=[('e',0),('ei',.2)]
        if l in('a',) : r+=[('a',1.5),('A',1.5)]
        if nxt in('AH','ER','IY','OW'): r+=[('ei',0)]
        return r
    if b=='IH':
        if l=='a': return [('e',0),('i',.3)]
        if l=='e': return [('i',0),('e',.2)]+([('ia',.3)] if nxt=='R' else [])
        if nxt=='R': return [('ia',.1),('i',0)]
        if l=='o': return [('i',0),('e',1)]
        return [('i',0),('e',1)]+([('ai',.4 if nxt=='Z' else 1)] if l in('i','y') else [])
    if b=='IY':
        if nxt=='R': return [('ia',0),('i',.3)]
        return [('i',0)]+([('e',.8)] if l=='e' else [])
    if b=='OW': return [('o',0),(O,.7)]+([('oi',2)] if 0 else [])
    if b=='OY': return [(O+'y' if O!='O' else 'Oy',0),(O+'i',.2),('.ye',.4),('oy',.8),('oi',.5)]
    if b=='UH':
        if nxt=='R' : return [('u',0),('ua',.2),('iua',.8),('iu',.6)]
        return [('u',0)]
    if b=='UW':
        r=[('u',0)]
        if prv in('N','D','T','S','R','L','Z','JH') and l in('u','ue','ew','ui','eu','ou'): r+=[('iu',.05 if prv in 'NDT' else 1)]
        return r
    if b=='TH': return [('Q',0),('t',1.5)]
    if b=='DH': return [('x',0),('d',1.5)]
    if b=='T': return [('t',0)]
    if b=='JH' and 'd' in l and 'g' not in l: return [('j',.2),('d',0)]
    if b=='K' and prv=='NG' and nxt in('SH','T','S'): return [('k',0),('',.1)]
    if b=='S':
        r=[('s',0)]
        if nxt in('T','IY','IH') or last: r+=[('S',1.2)]
        return r
    if b=='SH': return [('S',0),('s',1)]
    if b=='Z':
        if last and 's' in l: return [('s',0),('j',.4)]
        return [('j',0),('s',.7)]
    if b=='ZH': return [('j',0),('S',.4),('s',1.2)]
    if b=='V': return [('v',0),('b',1.6)]
    if b=='W': return [('u',0),('hu',.1)] if l=='wh' else [('u',0),('o',1)]
    if b=='Y': return [('i',0)]+([('',.2)] if not first and nxt in('AH','UW','UH','ER') else [])
    if b=='NG': return [('N',0)] if nxt in('K',) else [('N',0),('Ng',.6)] if nxt!='G' else [('N',0)]
    if b=='N' and nxt in('K','G'): return [('N',0),('n',.3)]
    if b=='R':
        r=[('r',0)]
        return r
    if b=='M' and l=='mb' : return [('m',0),('mb',.3)]
    if b=='F': return [('f',0),('p',2.2)]
    if b=='P': return [('p',0)]
    if b=='HH': return [('h',0)]
    return [({'B':'b','CH':'c','D':'d','G':'g','JH':'j','K':'k','L':'l','M':'m'}[b] if b!='N' else 'n',0)]
def tidy(k):
    # the same merging that writing does: a doubled consonant once, "ng"+g
    k=re.sub(r'\.+(?=\.|$)','',k)
    return k.replace('ii','i').replace('uu','u').replace('N.','N')
def keys(word,maxcost=2.4,cap=60):
    res={}
    for pi,ph in enumerate(CMU.get(word,[])):
        L=align(word,ph)
        if L is None: continue
        beam=[('',0.0)]
        for i in range(len(ph)):
            opt=options(ph,L,i); nb={}
            for a,c in beam:
                for o,oc in opt:
                    t=c+oc
                    if t<=maxcost:
                        k=a+o
                        if t<nb.get(k,99): nb[k]=t
            beam=sorted(nb.items(),key=lambda x:x[1])[:cap*3]
        for k,c in beam[:cap]:
            k=tidy(k); c+=0.15*pi
            if c<res.get(k,99): res[k]=c
        # a last t / d after another consonant is often swallowed ("ডাইরেক")
        if len(ph)>=6 and ph[-1] in('T','D') and ph[-2] in('K','S','N','P'):
            for k,c in beam[:12]:
                k=tidy(k[:-1]); 
                if c+1.5<res.get(k,99): res[k]=c+1.5
    return res
if __name__=='__main__':
    for w in sys.argv[1:]: print(w,CMU.get(w),align(w,CMU[w][0]),sorted(keys(w).items(),key=lambda x:x[1])[:14])
