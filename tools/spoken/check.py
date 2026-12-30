import subprocess,random,re
from canon import *; from cand import bnwords; from lexeval import lex; from vocab import rk,low,up
def run(words,mode=''):
    p=subprocess.run(['bash','/home/claude/bench/run.sh']+([mode] if mode else []),input='\n'.join(words)+'\n',capture_output=True,text=True); print(p.stderr.strip().replace('\n',' | ')); return [l.split('\t') for l in p.stdout.rstrip('\n').split('\n')]
def old(words):
    p=subprocess.run('unset JAVA_TOOL_OPTIONS; java -Dfile.encoding=UTF-8 -cp /home/claude/bench/old/out com.tara.bolchi.T0',shell=True,input='\n'.join(words)+'\n',capture_output=True,text=True); return {a:b for a,b in (l.split('\t') for l in p.stdout.rstrip('\n').split('\n'))}
if __name__=='__main__':
    B,_=bnwords()
    bad=[r for r in run(B,'key') if (key(r[0]) or 'null')!=r[1]]; print('key differs',len(bad),bad[:5])
    L=lex(('test','dev')); ws=[w for w in L if re.fullmatch('[\u0980-\u09e3]+',w)]
    N={r[0]:r for r in run(ws)}; O=old(ws)
    ok=okold=miss=0; wrong=[];ms=[]; harm=[]
    for w in ws:
        c=L[w]; t,n=c.most_common(1)[0]; new=N[w][1].lower(); mix=N[w][2]; o=O[w].lower()
        if t in low and t in rk and rk[t]<20000 and n>=3 and len(t)>=4 and re.sub('[^a-z]','',new)!='' :
            isl = not any(ch in w for ch in 'ঁঃখঘঝঠঢধছণষৎঋৃতদ')
            if isl:
                if new==t: ok+=1
                elif mix!=w: wrong.append((w,t,new))
                else: ms.append((w,t,new))
                okold+= o==t
        if mix!=w and mix.lower()!=t and not any(re.sub(' .*','',mix).lower()==x for x in c): harm.append((w,mix,t))
    print('loans',ok+len(wrong)+len(ms),'new right',ok,'old right',okold,'other English',len(wrong),'left',len(ms))
    print(wrong[:60]); print(ms[:90]); print('changed though no annotator wrote it so',len(harm),'of',len(ws)); print(' '.join(f'{a}={b}/{t}' for a,b,t in harm))
