import re
W=[l.strip() for l in open('/home/claude/bolchi-keyboard/app/src/main/assets/words.txt')]
rk={w:i for i,w in enumerate(W)}
low=set();up=set()
for f in ('american-english','british-english'):
    for l in open('/usr/share/dict/'+f,encoding='utf8'):
        w=l.strip()
        if "'" in w: continue
        (low if w==w.lower() else up).add(w.lower())
proper=up-low
KEEPUP=set('monday tuesday wednesday thursday friday saturday sunday january february march april may june july august september october november december english india indian christmas google facebook youtube internet american america european europe chinese china japanese british french german bengali hindi excel'.split())
desi=set(re.findall(r"[a-z']+",' '.join(re.findall(r'"([^"]*)"',open('/home/claude/bolchi-keyboard/app/src/main/java/com/tara/bolchi/Words.java').read().split('DESI = new HashSet')[1].split('));')[0]))))
if __name__=='__main__':
    un=[w for w in W[:20000] if w not in low and w not in up and w.isalpha()]
    pr=[w for w in W[:20000] if w in proper]
    print(len(un),len(pr),len(desi)); print(un[:700]); print(pr[:200])
