# Sound key of a word in Bengali letters. The same rules as SpokenEnglish.key() in the app (kept in step by a test).
import re
V={'ই':'i','ঈ':'i','উ':'u','ঊ':'u','এ':'e','ও':'o','আ':'a','ঐ':'oi','ঔ':'ou','ঋ':'ri'}
S={'ি':'i','ী':'i','ু':'u','ূ':'u','ে':'e','ো':'o','া':'a','ৈ':'oi','ৌ':'ou','ৃ':'ri'}
C={'ক':'k','খ':'K','গ':'g','ঘ':'G','ঙ':'N','চ':'c','ছ':'C','জ':'j','য':'j','ঝ':'J','ঞ':'n','ট':'t','ঠ':'T','ড':'d','ঢ':'D','ণ':'n','ত':'q','ৎ':'q','থ':'Q','দ':'x','ধ':'X','ন':'n',
   'প':'p','ফ':'f','ব':'b','ভ':'v','ম':'m','র':'r','ল':'l','শ':'S','ষ':'S','স':'s','হ':'h','\u09dc':'R','\u09dd':'R','ং':'N'}
HAS='্'; YY='\u09df'
def norm(s):
    s=s.replace('\u09a1\u09bc','\u09dc').replace('\u09a2\u09bc','\u09dd').replace('\u09af\u09bc','\u09df').replace('\u09c7\u09be','\u09cb').replace('\u09c7\u09d7','\u09cc')
    return ''.join(c for c in s if not ('\u200b'<=c<='\u200d' or c=='\ufeff'))
def loose(k): return None if k is None else re.sub(r'\.(?![aeiouAy])','',k)
def key(w):
    """strict sound key: '.' = the unwritten vowel between two letters that are not joined"""
    out=[];n=len(w);i=0
    bare=False   # the letter before is a consonant with no written vowel
    while i<n:
        c=w[i]
        if c in 'ঁঃ': i+=1; continue
        if c in 'অএ' and w[i+1:i+3]==HAS+'য':
            out.append('A'); i+=3
            if i<n and w[i]=='া': i+=1
            bare=False; continue
        if c=='অ':
            if not out: out.append('O')
            i+=1; bare=True; continue
        if c in V:
            if bare and out and c!='অ' and out[-1]!='O': out.append('.')
            out.append(V[c]); i+=1; bare=False; continue
        if c in S: out.append(S[c]); i+=1; bare=False; continue
        if c==HAS:
            if w[i+1:i+2]=='য' :
                i+=2
                if w[i:i+1] in ('া',''): out.append('A'); i+=1
                elif w[i:i+1] in S: out.append('i')
                else: out.append('A')
                bare=False
            else: i+=1
            continue
        if c==YY:
            nx=w[i+1:i+2]; ya=nx==HAS and w[i+2:i+3]=='য'
            if nx in S and nx or ya:
                if out and out[-1][-1]=='o' and not bare: out[-1]=out[-1][:-1]+'u'
                elif bare or not out: out.append('.y' if bare and out!=['O'] else 'y')
            else: out.append(('.y' if out!=['O'] else 'y') if bare else 'i')
            i+=1; bare=False; continue
        if c in C:
            k=C[c]
            joined=i>0 and w[i-1]==HAS
            if joined and out and out[-1]==k: pass                       # a doubled letter
            else:
                if bare and not joined and k!='N' and out and out[-1]!='O': out.append('.')
                out.append(k)
            i+=1; bare=True; continue
        return None
    return ''.join(out)
if __name__=='__main__':
    for w in 'ডাইরেক্ট ডায়রেক্ট ডাইরেকট অ্যাপ্রুভ এ্যাপ পয়েন্ট পেন্ট হোয়াটসঅ্যাপ সফটওয়্যার উইথ ওয়ার্ক কোয়ালিটি দ্য শেয়ার ইয়ার বয়'.split(): print(w,key(norm(w)))
