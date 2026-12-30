import pickle,re,numpy as np
from sklearn.feature_extraction.text import TfidfVectorizer
from sklearn.linear_model import LogisticRegression
from lexeval import *; from vocab import *
rows=pickle.load(open('rows.pkl','rb')); import os; L=lex(('train',) if os.environ.get('HOLD') else ('train','test','dev'))
X=[];y=[]
allen=low|up
for b,c in L.items():
    if not re.fullmatch('[\u0980-\u09e3]+',b): continue
    t,n=c.most_common(1)[0]
    if n<2: continue
    en=t in allen and len(t)>3
    # drop unclear ones
    if en and any(ch in b for ch in 'ঁঃখঘঝঠঢধছণষৎঋৃঈঐঔঞ'): en=False
    X.append('^'+b+'$'); y.append(en)
v=TfidfVectorizer(analyzer='char',ngram_range=(1,4),min_df=2,sublinear_tf=True); A=v.fit_transform(X)
m=LogisticRegression(C=20,max_iter=2000,class_weight='balanced')
import warnings; warnings.filterwarnings('ignore')
from sklearn.model_selection import cross_val_predict
p=cross_val_predict(m,A,y,cv=3,method='predict_proba')[:,1]; y=np.array(y)
for t in(.3,.5,.7,.85): print(t,'prec',(y[p>t]).mean().round(3),'rec',((p>t)&y).sum()/y.sum())
m.fit(A,y)
P=m.predict_proba(v.transform(['^'+r[1]+'$' for r in rows]))[:,1]
pickle.dump([r+(float(q),) for r,q in zip(rows,P)],open('rowsp.pkl','wb')); pickle.dump((v,m),open('clf.pkl','wb'))
