import math,collections,glob,pickle,sys,re
from canon import *; import gen
from vocab import W,rk,low,up,desi,KEEPUP
US={'colour':'color','favourite':'favorite','behaviour':'behavior','honour':'honor','labour':'labor','neighbour':'neighbor','neighbours':'neighbors','colours':'colors','organisation':'organization','organise':'organize','organised':'organized','programme':'program','realise':'realize','realised':'realized','centre':'center','theatre':'theater','travelling':'traveling','cancelled':'canceled','jewellery':'jewelry','cheque':'check','licence':'license','favour':'favor'}
DROP=set('color colors favorite behavior honor labor neighbor neighbors programme theater traveling canceled jewelry favor cheque'.split())
VULGAR=set('fuck fucking fucked fucker fucks shit shitty bullshit dick dicks cock cocks semen porn porno nude nudes rape raped tits tit pussy cunt whore whores slut sluts bitch bitches ass asses asshole boob boobs penis vagina anal cum horny nigger nigga fag faggot piss pissed sperm orgasm erotic sexy sexually hooker jew jews chink poop butt damn crap bastard turd nazi nazis negro homo dildo nipple nipples breasts condom condoms'.split())
MORE=set('pic pics remix cyber gameplay iconic indie cafe micro mega mindset superhero passcode timesheet timesheets payslip payslips onboarding offboarding deliverable deliverables backend frontend upskill stakeholder stakeholders annexure fundraising mic messaging photoshop analytics sustainability storyline turbo retro ebook spotify reddit storytelling cellphone forex gamers linkedin crypto repost fundraiser telecom entrepreneurship wellness attendees onboard whatsapp downside reboot lockdown wellbeing delusional makeover breakout changer curated hotline showtime standalone macbook pharma headquartered superheroes bro prepone preponed'.split())
STOP=set('ii iii iv vi vii ll ve re de la el le un et al en der di da du ne te si se ki ka ke na mi ya ha ho mo lo ta ma pa ye ah aw eh hey oh ooh uh um ay er em es ex fa ti ow pi nu mu lea wee yea nay sue bah ma\'am thou thee thy ere oft tho tis nun ode sod sow hew ugh usher burr rye jaw mare pun bum pup curb crow essay hawk rogue vie jig rad'.split())
CONTR=set("don't can't won't didn't doesn't isn't wasn't i'm it's that's what's let's i'll i've you're couldn't wouldn't shouldn't haven't hasn't aren't weren't they're we're".split())
VOC=[w for w in W[:20000] if w in CONTR or w.isalpha() and len(w)>1 and (w in low or w in KEEPUP or w in MORE) and w not in DROP|VULGAR|STOP and (w not in desi or rk[w]<1500)]
# homophones: the word she is likelier to mean inside a Bengali sentence
PICK={l.split()[0]:l.split()[1:] for l in '''main men mane
late let
fail fell
gate get
rice rise
steel still
police foolish
sale sell cell sail
piece peace
see sea
meet meat
fair fare
cash cache
pack pac
fees fizz
role roll
route root
for fore four
four fore
check czech
leave live
time thyme
plan plane
hole whole
hall haul
male mail
sad said
sure shore
board bored
course coarse
tour tore
due dew
air heir
plus plush
fresh phrase
shift sift
cross crass
science signs
process prowess
release realize
sheet seat
seat sit
cheap chip
trip tripe
class clause
fact facts
pool pull
full fool
copy copies
step steppe
judge jaws
melon million
laser lesser
matrix metrics
mate met
jeep zip
audition edition
mummy mommy
gates gets
lash lush
farm firm
litre litter
counselling counseling
app ape
apps apes
bag beg
sir sire
bed bade
bread bred
sports supports'''.split('\n')}
for _w in 'america europe china chinese japanese french german russian'.split():
    if _w in VOC: VOC.remove(_w)
for _w in ('sim','india','indian'):
    if _w not in VOC: VOC.append(_w)
def opts(w): return w if w in gen.CMU else US.get(w) if US.get(w) in gen.CMU else None
EXTRA_PRON={'payslip':['P','EY1','S','L','IH0','P'],'payslips':['P','EY1','S','L','IH0','P','S'],'timesheet':['T','AY1','M','SH','IY0','T'],'timesheets':['T','AY1','M','SH','IY0','T','S'],'onboarding':['AA1','N','B','AO1','R','D','IH0','NG'],'offboarding':['AO1','F','B','AO1','R','D','IH0','NG'],
'whatsapp':['HH','W','AA1','T','S','AE1','P'],'annexure':['AH0','N','EH1','K','S','CH','ER0'],'upskill':['AH1','P','S','K','IH1','L'],'prepone':['P','R','IY0','P','OW1','N'],'preponed':['P','R','IY0','P','OW1','N','D'],'passcode':['P','AE1','S','K','OW2','D'],'backend':['B','AE1','K','EH1','N','D'],'frontend':['F','R','AH1','N','T','EH1','N','D'],
'stakeholder':['S','T','EY1','K','HH','OW1','L','D','ER0'],'stakeholders':['S','T','EY1','K','HH','OW1','L','D','ER0','Z'],'deliverable':['D','IH0','L','IH1','V','ER0','AH0','B','AH0','L'],'deliverables':['D','IH0','L','IH1','V','ER0','AH0','B','AH0','L','Z']}
gen.CMU.update({k:[v] for k,v in EXTRA_PRON.items() if not gen.CMU.get(k)})
from lists import EXACT
for _w in EXACT.values():
    if _w not in VOC and _w in rk: VOC.append(_w)
def score(w,c): return c+0.27*math.log2((rk[w]+60)/60)
def build(maxcost=2.3,cap=64):
    loser={}
    for a,bs in PICK.items():
        for b in bs: loser.setdefault(b,set()).add(a)
    S={};Lo={}
    def put(M,k,w,c):
        s=score(w,c); o=M.get(k)
        if o is None: M[k]=(w,s,c); return
        if o[0]==w:
            if s<o[1]: M[k]=(w,s,c)
            return
        if o[0] in loser.get(w,()) and o[2]<=c+.8: return
        if w in loser.get(o[0],()) and c<=o[2]+.8: M[k]=(w,s,c); return
        if s<o[1]: M[k]=(w,s,c)
    miss=[]
    for w in VOC:
        p=opts(w)
        if not p: miss.append(w); continue
        lim=maxcost-0.07*max(0,math.log2((rk[w]+1)/2000))
        for k,c in gen.keys(p,lim,cap).items():
            if len(loose(k))<2: continue
            put(S,k,w,c); put(Lo,loose(k),w,c)
    BYL=collections.defaultdict(list)
    for q in S: BYL[loose(q)].append(q)
    for k,w in EXACT.items():
        if '.' not in k:
            for q in BYL.get(k,()): S.pop(q,None)
    for k,w in EXACT.items(): S[k]=Lo[loose(k)]=(w,0,0)
    return S,Lo,miss
if __name__=='__main__':
    S,Lo,miss=build(); print(len(VOC),len(S),len(Lo),len(miss),miss[:60])
    over={k:v for k,v in S.items() if Lo[loose(k)][0]!=v[0]}
    print('overrides',len(over)); pickle.dump((S,Lo,over),open('map.pkl','wb'))
    from lexeval import ev; ev(Lo,over,('train',))
