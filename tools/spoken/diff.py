from check import *
B,_=bnwords(); N={r[0]:r for r in run(B)}; O=old(B)
bnl=[ (w,O[w],N[w][1]) for w in B if O[w]!=N[w][1] and N[w][2]==w]
print('old changed but now left Bengali',len(bnl)); 
en=[x for x in bnl if re.sub(' .*','',x[1]).lower() in low and re.sub(' .*','',x[1]).lower() in rk]
print(len(en),' '.join(f'{a}={b}>{c}' for a,b,c in en[:450]))
