"""Makes assets/banglish.txt: Bengali words the way people write them in English letters (nijer, matha, jor), so auto-correct leaves them alone.
usage: WORDFREQ=.../wordfreq/data build.py words.tsv lexicon_dir assets_dir 10 1e-6     (words.tsv: Bengali word, Bolchi's own Banglish spelling, the English word if it is one; from Dump.java)
Spellings: the Dakshina Bengali lexicon (real people's spellings, CC BY-SA 4.0) and Bolchi's own converter. How usual a word is: wordfreq (CC BY-SA 4.0).
A spelling is left out when it is more likely a slip of the finger in a usual English word ("tge", "abd"): see typo().
"""
import sys,re,glob,collections
import gzip,msgpack
def cb(p):
    r={}
    for i,b in enumerate(msgpack.load(gzip.open(p),raw=False)[1:]):
        for w in b: r[w]=10**(-i/100)
    return r
WF=__import__('os').environ['WORDFREQ']          # the data folder of the Python package wordfreq
bn=cb(WF+'/large_bn.msgpack.gz'); en=cb(WF+'/large_en.msgpack.gz')
W,LEX,ASSET=sys.argv[1:4]
norm=lambda s:s.replace('\u09a1\u09bc','\u09dc').replace('\u09a2\u09bc','\u09dd').replace('\u09af\u09bc','\u09df')
rank={w.strip():i for i,w in enumerate(open(ASSET+'/words.txt',encoding='utf8'))}
freq=collections.Counter()
for w,f in bn.items(): freq[norm(w)]+=f
score=collections.Counter(); seen=set(); english=set()
rows=[l.rstrip('\n').split('\t') for l in open(W,encoding='utf8')]
for w,b,e in rows:
    if e: english.add(norm(w))
lex=collections.defaultdict(collections.Counter)
for p in glob.glob(LEX+'/*.tsv'):
    for l in open(p,encoding='utf8'):
        a=l.rstrip('\n').split('\t')
        if len(a)==3: lex[norm(a[0])][a[1].lower()]+=int(a[2])
ok=re.compile(r'[a-z]{3,16}$')
def add(b,f):
    if ok.match(b): score[b]+=f
for w,c in lex.items():
    if w in english: continue
    t=sum(c.values()); f=max(freq.get(w,0),1e-8)
    for b,n in c.items(): add(b,f*n/t)
for w,b,e in rows:
    if e: continue
    f=freq[norm(w)]
    if f<3e-7: continue
    add(b,f*.5)
    if '\u099b' in w and 'ch' in b and 'chh' not in b: add(b.replace('ch','chh'),f*.2)      # asche / aschhe
    if b.endswith('oy'): add(b[:-1]+'i',f*.05)
    if re.search('[\u09b6\u09b7\u09b8]',w):                                         # hasi / hashi, sobai / shobai
        for m in re.finditer('s(?!h)',b): add(b[:m.start()]+'sh'+b[m.end():],f*.2)
    if '\u09ad' in w and 'bh' in b: add(b.replace('bh','v'),f*.15)                    # bhitore / vitore
    if b[:1]=='e': add('a'+b[1:],f*.08)                                               # ekhon / akhon
# --- how likely the same letters are a slip in an English word
R=["qwertyuiop","asdfghjkl","zxcvbnm"]; off=[0,.5,1.5]
pos={c:(i+off[r],r) for r in range(3) for i,c in enumerate(R[r])}
near={c:[d for d in pos if d!=c and abs(pos[c][1]-pos[d][1])<=1 and abs(pos[c][0]-pos[d][0])<=1.1] for c in pos}
SLIP=.004
AZ='abcdefghijklmnopqrstuvwxyz'
def typo(w):
    p=0
    def E(x):
        r=rank.get(x); return en.get(x,0) if r is not None and r<15000 else 0
    n=len(w)
    for i in range(n):
        for d in near[w[i]]: p+=E(w[:i]+d+w[i+1:])
        if i+1<n and w[i]!=w[i+1]: p+=E(w[:i]+w[i+1]+w[i]+w[i+2:])
        x=w[:i]+w[i+1:]
        if i and (w[i]==w[i-1] or w[i] in near[w[i-1]]): p+=.4*E(x)
    for i in range(1,n+1):
        for d in AZ: p+=.7*E(w[:i]+d+w[i:])
    return p*SLIP
# everyday spellings the two sources miss
HAND='pouna sowa adhai saare shaare pone hazar hazaar hajaar agey jachi jachhi hoyeni hoina janio pathalam pathachi peyecho suru sobsomoy vitore lagbena hochhe ederer tokhuni officeer schoole bazare trene bosbo boschi haslam kadchi poisa bechbo'.split()
if __name__=='__main__':
    K=float(sys.argv[4]) if len(sys.argv)>4 else 1.0; MIN=float(sys.argv[5]) if len(sys.argv)>5 else 3e-7
    out=[]; drop=[]
    for w,s in score.items():
        if s<MIN or rank.get(w,99999)<24000: continue
        t=typo(w)
        if s>K*t: out.append(w)
        else: drop.append((s,w,t))
    out=sorted(set(out)|{w for w in HAND if rank.get(w,99999)>=24000}); open(ASSET+'/banglish.txt','w').write('\n'.join(out)+'\n')
    print(len(out),'words; left out as more likely slips:',len(drop),[w for s,w,t in sorted(drop,reverse=True)[:120]])
