package com.tara.bolchi;

import java.util.HashMap;
import java.util.Map;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Bengali script to everyday "Banglish" (Bengali written in English letters). */
public final class Translit {
    private Translit() {}

    private static final Map<Character, String> CONS = new HashMap<>();
    private static final Map<Character, String> VOW = new HashMap<>();
    private static final Map<Character, String> SIGN = new HashMap<>();
    private static final Map<String, String> DICT = new HashMap<>();
    private static final java.util.Set<String> LOAN = new java.util.HashSet<>();
    private static final java.util.Set<String> ENGLISH = new java.util.HashSet<>();     // the spellings of DICT that are English words
    private static final char HAS = '্';
    private static final char YY = 'য়';
    private static final Pattern BN = Pattern.compile("[ঀ-৿]+");

    private static void put(Map<Character, String> m, String... kv) {
        for (int i = 0; i + 1 < kv.length; i += 2) m.put(kv[i].charAt(0), kv[i + 1]);
    }

    static {
        put(CONS, "ক","k","খ","kh","গ","g","ঘ","gh","ঙ","ng","চ","ch","ছ","ch","জ","j","ঝ","jh","ঞ","n",
                "ট","t","ঠ","th","ড","d","ঢ","dh","ণ","n","ত","t","থ","th","দ","d","ধ","dh","ন","n",
                "প","p","ফ","f","ব","b","ভ","bh","ম","m","য","j","র","r","ল","l","শ","sh","ষ","sh","স","s","হ","h",
                "ড়","r","ঢ়","rh","য়","y","ৎ","t");
        put(VOW, "অ","o","আ","a","ই","i","ঈ","i","উ","u","ঊ","u","ঋ","ri","এ","e","ঐ","oi","ও","o","ঔ","ou");
        put(SIGN, "া","a","ি","i","ী","i","ু","u","ূ","u","ৃ","ri","ে","e","ৈ","oi","ো","o","ৌ","ou");
        String[] d = {
            "সব","sob","খুব","khub","ভাব","bhab","অভাব","obhab","জবাব","jobab","হিসাব","hisab","সাহেব","saheb","গরিব","gorib","স্বভাব","sobhab","প্রভাব","probhab","কিতাব","kitab","ডাব","dab",
            "গাছ","gach","মাছ","mach","কাছ","kach",
            "কেন","keno","যেন","jeno","ভাল","bhalo","বড়","boro","ছোট","choto","শুভ","shubho","গত","goto","মত","moto","কত","koto","এত","eto","তত","toto","যত","joto","শত","shoto",
            "করল","korlo","বলল","bollo","গেল","gelo","এল","elo","হল","holo","দিল","dilo","নিল","nilo","ছিল","chilo","খেল","khelo","পেল","pelo","চলল","chollo","থাকল","thaklo","দেখল","dekhlo","জানল","janlo","পারল","parlo","লাগল","laglo","বসল","boslo","উঠল","uthlo","পড়ল","porlo","রইল","roilo",
            "করত","korto","হত","hoto","যেত","jeto","বলত","bolto","থাকত","thakto","পারত","parto","আসত","asto","দিত","dito","নিত","nito","খেত","kheto","চাইত","chaito",
            "হ্যাঁ","hyan","দুঃখ","dukkho","দুঃখিত","dukkhito","গতকাল","gotokal","ভালবাসা","bhalobasa","ভালবাসি","bhalobasi","সরাসরি","sorasori","কতটা","kotota","এতটা","etota","জনগণ","jonogon","সহ্য","sojjho",
            "অফিস","office","মিটিং","meeting","ফোন","phone","ক্লাস","class","স্কুল","school","কলেজ","college","রিপোর্ট","report","মেসেজ","message","ম্যাসেজ","message","কল","call","টাইম","time","প্লিজ","please","সরি","sorry","ওকে","ok","হ্যালো","hello","মেইল","mail","ইমেইল","email","ফাইল","file","লিংক","link","গ্রুপ","group","ভিডিও","video","ফটো","photo","ট্রেন","train","টিকিট","ticket","হোয়াটসঅ্যাপ","WhatsApp","গুড","good","মর্নিং","morning","নাইট","night","বাই","bye","লাঞ্চ","lunch","ডিনার","dinner","পার্টি","party","প্ল্যান","plan","প্রবলেম","problem","টেনশন","tension","স্যার","sir","ম্যাডাম","madam","ম্যাম","maam","ব্যাংক","bank","ব্যাঙ্ক","bank","থ্যাংক","thank","ইউ","you","স্মার্ট","smart","মোবাইল","mobile","নাম্বার","number","নম্বর","number","পেমেন্ট","payment","অনলাইন","online","অ্যাপ","app","ডকুমেন্ট","document","লেট","late","ফ্রি","free","বিজি","busy","শিওর","sure","থ্যাংকস","thanks","উইকেন্ড","weekend","অর্ডার","order","ডেলিভারি","delivery","ড্রাইভার","driver","ডাক্তার","daktar","হসপিটাল","hospital","সিনেমা","cinema","রেডি","ready","চেক","check","সেন্ড","send","শেয়ার","share","আপডেট","update","কনফার্ম","confirm","ক্যান্সেল","cancel","বুকিং","booking","লোকেশন","location","পিকআপ","pickup","ড্রপ","drop"
        };
        boolean english = false;                      // from "অফিস" on, the pairs of this list are English words
        for (int i = 0; i + 1 < d.length; i += 2) {
            String k = norm(d[i]);
            DICT.put(k, d[i + 1]);
            if (d[i].equals("অফিস")) english = true;
            if (english && !d[i + 1].equals("daktar") && !d[i].equals("ওকে")) ENGLISH.add(k);
        }
        // English words as the Bengali speech engine writes them. With these the word comes out in English spelling, also with a Bengali ending
        // on it ("অফিসের" -> "office er", "মিটিংটা" -> "meeting ta").
        String[] e = {
            "ইমেল","email","মেল","mail","প্রেজেন্টেশন","presentation","প্রজেক্ট","project","ম্যানেজার","manager","টিম","team","ক্লায়েন্ট","client","কাস্টমার","customer","ডেডলাইন","deadline","টার্গেট","target","বাজেট","budget","স্যালারি","salary","বোনাস","bonus","ইনভয়েস","invoice",
            "বিল","bill","অ্যাকাউন্ট","account","অ্যাকাউন্টস","accounts","ফিনান্স","finance","অডিট","audit","ট্যাক্স","tax","এক্সেল","Excel","শিট","sheet","ডেটা","data","ডাটা","data","সিস্টেম","system","সফটওয়্যার","software","কম্পিউটার","computer","ল্যাপটপ","laptop",
            "প্রিন্ট","print","প্রিন্টার","printer","স্ক্যান","scan","কপি","copy","পেস্ট","paste","ডাউনলোড","download","আপলোড","upload","ইনস্টল","install","লগইন","login","পাসওয়ার্ড","password","ইন্টারনেট","internet","নেটওয়ার্ক","network","ওয়াইফাই","WiFi","সার্ভার","server",
            "ওয়েবসাইট","website","পেজ","page","স্ক্রিন","screen","স্ক্রিনশট","screenshot","কিবোর্ড","keyboard","বাটন","button","অপশন","option","সেটিং","setting","সেটিংস","settings","ভার্সন","version","ফিচার","feature","এরর","error","ইস্যু","issue","সাপোর্ট","support",
            "সার্ভিস","service","রিকোয়েস্ট","request","অ্যাপ্রুভ","approve","অ্যাপ্রুভাল","approval","রিজেক্ট","reject","সাবমিট","submit","পেন্ডিং","pending","কমপ্লিট","complete","স্ট্যাটাস","status","রিমাইন্ডার","reminder","শিডিউল","schedule","ক্যালেন্ডার","calendar","ডেট","date","টুডে","today",
            "টুমরো","tomorrow","উইক","week","মান্থ","month","ইয়ার","year","মিনিট","minute","আওয়ার","hour","সেকেন্ড","second","ব্রেক","break","লিভ","leave","হলিডে","holiday","জুম","Zoom","টিমস","Teams","গুগল","Google","ইউটিউব","YouTube",
            "ফেসবুক","Facebook","ইনস্টাগ্রাম","Instagram","মেসেঞ্জার","Messenger","চ্যাট","chat","রিপ্লাই","reply","ফরওয়ার্ড","forward","ডিলিট","delete","সেভ","save","এডিট","edit","ওপেন","open","ক্লোজ","close","স্টার্ট","start","স্টপ","stop","ট্রাই","try",
            "টেস্ট","test","রেজাল্ট","result","নোট","note","নোটস","notes","লিস্ট","list","ফর্ম","form","ফরম্যাট","format","কোড","code","ওটিপি","OTP","কার্ড","card","ক্যাশ","cash","লোন","loan","রিচার্জ","recharge","ব্যালেন্স","balance",
            "ট্রান্সফার","transfer","রিফান্ড","refund","ডিসকাউন্ট","discount","অফার","offer","প্রাইস","price","রেট","rate","কস্ট","cost","টোটাল","total","পার্সেন্ট","percent","কোম্পানি","company","কলিগ","colleague","স্টাফ","staff","এইচআর","HR",
            "ইন্টারভিউ","interview","জব","job","ডিউটি","duty","শিফট","shift","ট্রেনিং","training","ডিপার্টমেন্ট","department","ব্রাঞ্চ","branch","ডিরেক্টর","director","ট্যাক্সি","taxi","ক্যাব","cab","বাস","bus","মেট্রো","metro","ফ্লাইট","flight","এয়ারপোর্ট","airport",
            "স্টেশন","station","হোটেল","hotel","রুম","room","ফ্ল্যাট","flat","গেট","gate","লিফট","lift","পার্কিং","parking","ট্রাফিক","traffic","জ্যাম","jam","মার্কেট","market","শপিং","shopping","রেস্টুরেন্ট","restaurant","কফি","coffee","ব্রেকফাস্ট","breakfast",
            "কেক","cake","পিৎজা","pizza","বার্গার","burger","চকলেট","chocolate","মেডিসিন","medicine","ডক্টর","doctor","নার্স","nurse","ফিভার","fever","জিম","gym","ড্রেস","dress","শার্ট","shirt","কালার","colour","ডিজাইন","design","সাইজ","size",
            "স্টাইল","style","গিফট","gift","বার্থডে","birthday","হ্যাপি","happy","ওয়েলকাম","welcome","নাইস","nice","বিউটিফুল","beautiful","গ্রেট","great","সুপার","super","পারফেক্ট","perfect","ফাইন","fine","ইয়েস","yes","অ্যাকচুয়ালি","actually","বেসিক্যালি","basically",
            "ডেফিনিটলি","definitely","এক্স্যাক্টলি","exactly","অবভিয়াসলি","obviously","সিরিয়াসলি","seriously","মেবি","maybe","অলরেডি","already","অলওয়েজ","always","এগেইন","again","জাস্ট","just","অনলি","only","ভেরি","very","বাট","but","অ্যান্ড","and","বিকজ","because",
            "লাইক","like","থিংক","think","ফিল","feel","ওয়েট","wait","হেল্প","help","ইউজ","use","নিড","need","ডিসকাস","discuss","ডিসিশন","decision","ডিসাইড","decide","চেঞ্জ","change","অ্যাড","add","রিমুভ","remove","ফিক্স","fix",
            "ওয়ার্ক","work","ওয়ার্কিং","working","ইম্পর্ট্যান্ট","important","আর্জেন্ট","urgent","সিরিয়াস","serious","ইজি","easy","ডিফিকাল্ট","difficult","সিম্পল","simple","পসিবল","possible","ইম্পসিবল","impossible","ডিফারেন্ট","different","সেম","same","নিউ","new","ওল্ড","old",
            "নেক্সট","next","লাস্ট","last","ফার্স্ট","first","ফাইনাল","final","এক্সট্রা","extra","হাফ","half","পার্ট","part","পয়েন্ট","point","টপিক","topic","আইডিয়া","idea","ইনফরমেশন","information","ডিটেলস","details","ডিটেইলস","details",
            "এক্সাম্পল","example","কোয়েশ্চেন","question","আনসার","answer","রিজন","reason","মিসটেক","mistake","চান্স","chance","রিস্ক","risk","সেফ","safe","সিকিউরিটি","security","কোয়ালিটি","quality","লেভেল","level","টাইপ","type","টাইপিং","typing","স্পিকিং","speaking",
            "ইংলিশ","English","ইংরেজি","English","বেঙ্গলি","Bengali","হিন্দি","Hindi","ল্যাঙ্গুয়েজ","language","ওয়ার্ড","word","সেন্টেন্স","sentence","কারেকশন","correction","অটো","auto","কারেক্ট","correct","রাইট","right","লেফট","left","ডাউন","down","ব্যাক","back",
            "ফ্রন্ট","front","সাইড","side","সেন্টার","center","ফ্যামিলি","family","ফ্রেন্ড","friend","ফ্রেন্ডস","friends","আঙ্কেল","uncle","আন্টি","aunty","হাজব্যান্ড","husband","ওয়াইফ","wife","বেবি","baby","লাইফ","life","মিস","miss",
            "ফান","fun","মুভি","movie","গেম","game","মিউজিক","music","নিউজ","news","চ্যানেল","channel","টিভি","TV","এসি","AC","লাইট","light","সুইচ","switch","চার্জ","charge","চার্জার","charger","ব্যাটারি","battery","ক্যামেরা","camera",
            "পিকচার","picture","ইমেজ","image","পজ","pause","পস","pause","স্পেস","space","ফন্ট","font","থিম","theme","ইমোজি","emoji","স্টিকার","sticker","কনভার্ট","convert","কনভার্টার","converter","কারেন্সি","currency","ডলার","dollar","সাজেশন","suggestion",
            "প্রেডিকশন","prediction","ট্রান্সপারেন্ট","transparent","কম্বিনেশন","combination","ভয়েস","voice","টেক্সট","text","মেনশন","mention","সাবসিডিয়ারি","subsidiary","কনট্যাক্ট","contact","কন্টাক্ট","contact","অ্যাড্রেস","address","অ্যাটাচ","attach","অ্যাটাচমেন্ট","attachment","ড্রাফট","draft","সাবজেক্ট","subject",
            "সিগনেচার","signature","পটি","potty","পজ","pause","পস","pause","পোজ","pause","কেটলি","kettle","ডায়মন্ড","diamond","উইথড্র","withdraw","ভাউচার","voucher","রিভিউ","review","পেরোল","payroll","টেবিল","table","অপরচুনিটি","opportunity","ইনক্রিমেন্ট","increment","ফরওয়ার্ডিং","forwarding","অফিস","office","মিটিং","meeting","ফোন","phone","ক্লাস","class","স্কুল","school","কলেজ","college","রিপোর্ট","report","মেসেজ","message","কল","call","টাইম","time","মেইল","mail","ইমেইল","email","ফাইল","file",
            "লিংক","link","গ্রুপ","group","ভিডিও","video","ফটো","photo","ট্রেন","train","টিকিট","ticket","লাঞ্চ","lunch","ডিনার","dinner","পার্টি","party","প্ল্যান","plan","প্রবলেম","problem","টেনশন","tension","ব্যাংক","bank","ব্যাঙ্ক","bank",
            "মোবাইল","mobile","নাম্বার","number","নম্বর","number","পেমেন্ট","payment","অ্যাপ","app","ডকুমেন্ট","document","অর্ডার","order","ডেলিভারি","delivery","হসপিটাল","hospital","সিনেমা","cinema","বুকিং","booking","লোকেশন","location","আপডেট","update",
            // English words that end in -v / -ve (spoken Bengali writes the v as ভ): they came out as "imprubh", "remubh"
            "ইম্প্রুভ","improve","ইমপ্রুভ","improve","ইম্প্রুভস","improves","ইম্প্রুভিং","improving","ইম্প্রুভড","improved","ইমপ্রুভড","improved","ইম্প্রুভমেন্ট","improvement","ইমপ্রুভমেন্ট","improvement",
            "অ্যাপ্রুভ","approve","এপ্রুভ","approve","অ্যাপ্রুভড","approved","এপ্রুভড","approved","অ্যাপ্রুভাল","approval","এপ্রুভাল","approval","রিমুভ","remove","রিমুভড","removed","মুভ","move","মুভড","moved",
            "রিসিভ","receive","রিসিভড","received","রিসিভিং","receiving","রিজার্ভ","reserve","রিজার্ভেশন","reservation","প্রুভ","prove","প্রুভড","proved","সলভ","solve","সলভড","solved","রিভাইজ","revise","রিভাইজড","revised",
            // names she says: the Bangla listener writes them by sound ("ক্লড" came out as "cloud" instead of Claude)
            "ক্লড","Claude","ক্লোড","Claude","ক্লদ","Claude","জেমিনি","Gemini","জেমিনী","Gemini","জেমিনাই","Gemini","চ্যাটজিপিটি","ChatGPT","জিপিটি","GPT","জিমেইল","Gmail","জীমেইল","Gmail","আউটলুক","Outlook",
            "ওপেনএআই","OpenAI","কোপাইলট","Copilot","এআই","AI","পেটিএম","Paytm","ফোনপে","PhonePe","লিংকডইন","LinkedIn","লিঙ্কডইন","LinkedIn","টেলিগ্রাম","Telegram","অ্যামাজন","Amazon","আমাজন","Amazon",
            "ফ্লিপকার্ট","Flipkart","সুইগি","Swiggy","জোম্যাটো","Zomato","উবার","Uber","নেটফ্লিক্স","Netflix","স্পটিফাই","Spotify","পাওয়ারপয়েন্ট","PowerPoint","এক্সেল","Excel","ওয়ার্ড","Word"
        };
        for (int i = 0; i + 1 < e.length; i += 2) { String k = norm(e[i]); if (!DICT.containsKey(k)) DICT.put(k, e[i + 1]); LOAN.add(k); ENGLISH.add(k); }
    }

    /** Bengali endings that are put on English words too, longest first, with how they are written in Banglish. */
    private static final String[][] ENDS = {{"গুলোকে", "guloke"}, {"গুলোর", "gulor"}, {"গুলো", "gulo"}, {"গুলি", "guli"}, {"টাকে", "take"}, {"টার", "tar"}, {"টায়", "tay"},
            {"টা", "ta"}, {"টি", "ti"}, {"ের", "er"}, {"কে", "ke"}, {"তে", "te"}, {"ে", "e"}, {"র", "r"}};

    private static final class U {
        boolean isC;
        String cl = "";
        String sign = null;
        boolean ex;
        String mods = "";
        String v = "";
        String r = "";
        char raw;
        boolean conj;
    }

    private static final class Cl {
        String r;
        boolean ya, dbl;
        int real;
    }

    private static String norm(String s) {
        return s.replace("ড়", "ড়").replace("ঢ়", "ঢ়").replace("য়", "য়")
                .replaceAll("[​-‍﻿]", "");
    }

    private static List<U> parse(String w) {
        List<U> u = new ArrayList<>();
        int i = 0, n = w.length();
        while (i < n) {
            char c = w.charAt(i);
            if (VOW.containsKey(c)) {
                U x = new U(); x.v = VOW.get(c); x.raw = c; u.add(x); i++;
            } else if (CONS.containsKey(c)) {
                U x = new U(); x.isC = true;
                StringBuilder cl = new StringBuilder().append(c);
                boolean ex = false;
                i++;
                while (i < n && w.charAt(i) == HAS) {
                    if (i + 1 < n && CONS.containsKey(w.charAt(i + 1))) { cl.append(w.charAt(i + 1)); i += 2; }
                    else { ex = true; i++; break; }
                }
                if (i < n && SIGN.containsKey(w.charAt(i))) { x.sign = SIGN.get(w.charAt(i)); i++; }
                x.cl = cl.toString();
                x.ex = ex || c == 'ৎ';
                u.add(x);
            } else if (c == 'ং' || c == 'ঃ' || c == 'ঁ') {
                if (!u.isEmpty()) u.get(u.size() - 1).mods += c;
                i++;
            } else if (SIGN.containsKey(c)) {
                U x = new U(); x.v = SIGN.get(c); x.raw = c; u.add(x); i++;
            } else {
                i++;
            }
        }
        return u;
    }

    private static Cl cluster(String cl, boolean initial, boolean noDouble) {
        List<String> parts = new ArrayList<>();
        Cl o = new Cl();
        int len = cl.length();
        for (int k = 0; k < len; k++) {
            char c = cl.charAt(k);
            char p = k > 0 ? cl.charAt(k - 1) : 0;
            char nx = k + 1 < len ? cl.charAt(k + 1) : 0;
            if (c == 'ক' && nx == 'ষ') { parts.add(initial && k == 0 ? "kh" : "kkh"); k++; o.real += 2; continue; }
            if (c == 'জ' && nx == 'ঞ') { parts.add(initial && k == 0 ? "gy" : "gg"); k++; o.real += 2; continue; }
            if (c == 'চ' && (nx == 'ছ' || nx == 'চ')) { parts.add("cch"); k++; o.real += 2; continue; }
            if (c == 'ঙ' && nx == 'গ') { parts.add("ng"); k++; o.real += 2; continue; }
            if (c == 'ঙ' && nx == 'ক') { parts.add("nk"); k++; o.real += 2; continue; }
            if (k > 0 && c == 'য' && k == len - 1 && p != 'র') { o.ya = true; continue; }
            if (k > 0 && c == 'ব' && "দসশতধজহষথগটক".indexOf(p) >= 0) { o.dbl = true; continue; }
            if (k > 0 && c == 'ম' && "তদষ".indexOf(p) >= 0) { o.dbl = true; continue; }
            parts.add(CONS.get(c));
            o.real++;
        }
        if ((o.ya || o.dbl) && !initial && !noDouble && o.real == 1 && parts.size() == 1) {
            String s = parts.get(0);
            parts.set(0, s.charAt(0) + s);
        }
        StringBuilder sb = new StringBuilder();
        for (String s : parts) sb.append(s);
        o.r = sb.toString();
        return o;
    }

    private static boolean loanEnd(String cl) {
        int len = cl.length();
        if (len < 2) return false;
        char a = cl.charAt(len - 2), b = cl.charAt(len - 1);
        if ((b == 'ট' || b == 'ড') && a != 'ষ' && a != 'ণ') return true;
        String ab = "" + a + b;
        String[] loans = {"রক","কস","মপ","লফ","লম","সক","নস","রস","রজ","ঞজ","রচ","ঞচ","রন","রল","রভ"};
        for (String l : loans) if (l.equals(ab)) return true;
        return false;
    }

    private static void resolve(List<U> u) {
        int n = u.size();
        for (int i = n - 1; i >= 0; i--) {
            U x = u.get(i);
            if (!x.isC) continue;
            boolean init = i == 0;
            U prev = i > 0 ? u.get(i - 1) : null;
            U next = i + 1 < n ? u.get(i + 1) : null;
            Cl cr = cluster(x.cl, init, prev != null && prev.mods.indexOf('ং') >= 0);
            x.r = cr.r;
            x.conj = cr.real >= 2 || cr.ya || cr.dbl;
            char last = x.cl.charAt(x.cl.length() - 1);
            if (cr.ya) {
                if ("a".equals(x.sign)) x.v = init ? "ya" : "a";
                else if (x.sign != null) x.v = x.sign;
                else x.v = init ? "e" : "o";
                continue;
            }
            if (x.sign != null) { x.v = x.sign; continue; }
            if (x.ex) { x.v = ""; continue; }
            if (!x.mods.isEmpty()) { x.v = "o"; continue; }
            if (next == null) {
                if (n == 1) x.v = "o";
                else if (cr.real >= 2 || cr.dbl) x.v = loanEnd(x.cl) ? "" : "o";
                else if (last == 'হ' || last == 'ছ' || last == 'ব') x.v = "o";
                else if (last == YY) x.v = (prev != null && prev.isC && "i".equals(prev.sign)) ? "o" : "";
                else x.v = "";
                continue;
            }
            if (!next.isC) { x.v = "o"; continue; }
            if (init || x.conj || next.conj) { x.v = "o"; continue; }
            if (i == 1 && !prev.isC && prev.raw == 'অ') { x.v = "o"; continue; }
            if (prev.isC && prev.ex) { x.v = "o"; continue; }
            x.v = next.v.isEmpty() ? "o" : "";
        }
        for (int i = 0; i < n - 1; i++) {
            U x = u.get(i), next = u.get(i + 1);
            if (!x.isC && x.raw == 'ও' && next.isC && next.cl.length() == 1 && next.cl.charAt(0) == YY && next.sign != null) {
                x.v = "";
                next.r = "w";
            }
        }
    }

    /** Bengali words that are English only before "do" or "be" ("বুক করেছি" = booked, but "বুক" = chest; "ডান দিকে" = right side, "ডান হয়ে গেছে" = done). */
    private static final String[][] BEFORE_DO = {{"বুক", "book"}, {"ডান", "done"}, {"কাট", "cut"}, {"পে", "pay"}, {"মিট", "meet"}};
    private static final Pattern DO = Pattern.compile("^[ ]+(কর(?!ে (কাঁপ|কেঁপ|উঠ|ধুক|জ্বল))|হয়|হবে|হচ্ছে|হলো|হল[ ।.]|হল$)".replace("\u09AF\u09BC", "\u09DF"));
    private static final Pattern OK = Pattern.compile("^([ ,।.!?]*$|[ ,।.!]+(আমি|আমরা|তাহলে|ঠিক|স্যার|ম্যাম|ম্যাডাম|থ্যাংক|বাই|গুড|চলো|চলুন|তবে|নো|ফাইন|ওকে|আসছি|বুঝলাম|বুঝেছি|দেন|তো|হবে)(?![\u0980-\u09E3]))");
    private static boolean wordAt(String after) { for (int i = 0; i < after.length(); i++) if (after.charAt(i) >= '\u0980') return true; return false; }
    private static final Pattern MY = Pattern.compile("(আমার|আমাদের|তোমার|তোমাদের|ওর|ওদের|নতুন|পুরনো)[ ]+$");
    private static final Pattern BOSS = Pattern.compile("^[ ]+(বলে|বলল|বলছ|বলেছ|বললেন|বলেন|ডেকে|ডাকছ|ডাকল|আসে|আসব|আসছ|এসে|এলে|রাগ|ছুটি|জিজ্ঞ|মেল|মেইল|ফোন|অ্যাপ্রুভ)");
    /**
     * Words that sound the same in Bengali and in English: {Bengali letters, what is written, what stands after it, what stands before it}; the first line that fits the place decides
     * ("" = anything). What fits no line is judged as before. "=" in the second place: the Bengali word. (Tara, 30 Dec: "car means KAR"; she wants "car" for the car and "kar" for whose.)
     */
    private static final String[][] PLACE = {
            // কার = whose; কার নিয়ে কথা বলছ = whom are you talking about
            {"কার", "car", "^[ ]+(পার্ক|লোন|সার্ভিস|ওয়াশ|রেন্ট|ইন্স|চালিয়ে|চালাই|চালাত|চালাব|চালাচ্ছ|চালানো শিখ|কিনে[ছএন]|কিনব|কিনবে|বুক কর|ড্রাইভ|স্টার্ট|গ্যারেজ|রিপেয়ার|টায়ার|পুল|শোরুম|ইএমআই)", "(?<!((টা|টি|গুলো|গুলি)[ ]{1,2}|কার[ ]{1,2}))$"},
            {"কার", "car", "^[ ]+(নিয়ে|করে)[ ]+(?!কথা|আলোচনা|ভাব|চিন্তা|টেনশন|গল্প|মজা|ঝামেলা|ঝগড়া|লিখ|বল|পড়|এত|এমন)([^ ]+[ ]+){0,3}(যাব|যাচ্ছ|যাও|যাই|যেতে|যাস|আসব|আসছ|আসি|এসো|এসেছ|এলাম|গেছ|গেল|গিয়েছ|ফির|পৌঁছ|বেরো|বেরি|ঘুর|চলে|চলো)", "(?<!((টা|টি|গুলো|গুলি)[ ]{1,2}|কার[ ]{1,2}))$"},
            {"কার", "car", "^[ ]+(আছে|খারাপ (হ|আছে)|নষ্ট|বিক্রি|ধু|সার্ভিসিং|চালা|চালি|কিন|রঙ|পুরনো|নতুন|বদলা|বদলে|বদল কর)", "(আমার|আমাদের|তোমার|তোমাদের|নতুন|পুরনো|পুরোনো|বাবার|দাদার|অফিসের|কোম্পানির|সেকেন্ড হ্যান্ড)[ ]+$"},
            {"কার", "car", "^[ ]+কোথায় (পার্ক|রাখ)", ""},
            {"কারটা", "car ta", "^[ ]+(নিয়ে|পার্ক|খারাপ|স্টার্ট|ওয়াশ|সার্ভিস|কোথায়|চালা|কিন|বিক্রি|ধু)", ""},
            {"কারের", "car er", "", ""}, {"কারগুলো", "car gulo", "", ""},
            {"কারে", "car e", "^[ ]+(করে|উঠ|বস|চড়)", ""},
            {"লাভ", "love", "^[ ]+(ইউ|লেটার|স্টোরি|ম্যারেজ)(?![\u0980-\u09E3])", ""}, {"আই", "I", "^[ ]+লাভ[ ]+ইউ", ""},
            {"বাই", "by", "^[ ]+(পোস্ট|হ্যান্ড|এয়ার|ট্রেন|রোড|বাস|মিস্টেক|মেল|মেইল|কুরিয়ার|ডিফল্ট|টুমরো|টুডে|নেক্সট|ইভিনিং|মর্নিং|ওয়ান|সোমবার|মানডে|ফ্রাইডে|দ্য|দি)", ""},
            {"হাই", "high", "^[ ]+(প্রেশার|প্রেসার|স্পিড|লেভেল|কোর্ট|স্কুল|কোয়ালিটি|রিস্ক|ভলিউম|ভোল্টেজ|রেট|প্রায়োরিটি|ডিমান্ড|সুগার|ফিভার|স্যালারি|ভ্যালু)", ""},
            {"হাই", "high", "^(?![ ]+তু)", "(খুব|অনেক|একটু|বেশ|এত|প্রেশার|প্রেসার|সুগার|রেট|প্রাইস|স্যালারি|ফিভার)[ ]+$"}, {"হাই", "hi", "^[ ]+(বলো|বলে|বলল|বলতে|বললাম|লিখ)", ""},
            {"হাই", "hi", "^([ ]+(স্যার|ম্যাম|ম্যাডাম|দিদি|দাদা|আমি|গুড|এভরিওয়ান|অল|ডিয়ার|কেমন|তুমি|তোমরা|সবাই)|[ ]*[,!])", "^[ ]*$"},
            {"পার", "per", "^[ ]+(ডে|পারসন|পার্সন|মান্থ|ইয়ার|আওয়ার|উইক|হেড|পিস|কিলো|কেজি|ক্যাপিটা|অ্যানাম|এমপ্লয়ি|ইউনিট|মিনিট|সেন্ট)(?![\u0980-\u09E3])", ""},
            {"হল", "hall", "", "(সিনেমা|ব্যাংকোয়েট|ব্যাঙ্কোয়েট|টাউন|ডাইনিং|ম্যারেজ|পরীক্ষার)[ ]+$"},
            {"বাস", "bas", "^[ ]+(করি|করছ|করত|করেন|করা|করবে|করব)", ""}, {"বাস", "bas", "^[ ]+করে", "(এখানে|সেখানে|ওখানে|বাড়িতে|বাড়ীতে|গ্রামে|শহরে|দেশে)[ ]+$"},
            {"বাস", "bas", "^[ ]+করে[ ]*([.,!?]|$)", ""},
            {"কল", "kol", "^[ ]+(থেকে[ ]+জল|খুলে|দিয়ে[ ]+জল|লিক)", ""}, {"কল", "kol", "", "(রান্নাঘরের|বাথরুমের|জলের|উঠোনের)[ ]+$"}, {"কলে", "kole", "^[ ]+জল", ""}, {"কলের", "koler", "^[ ]+জল", ""},
            {"পে", "pay", "^[ ]+(স্লিপ|স্কেল|রোল|কমিশন|ব্যাক|ব্যান্ড|গ্রেড|টিএম)", ""},
            {"কাট", "cut", "^[ ]+(পেস্ট|অফ|কপি)", ""},
            {"ডান", "done", "^[ ]*([.,!?]|$)", "(কাজ|কাজটা|সব|অল|পেমেন্ট|অর্ডার|ডিল)[ ]+$"},
            {"ফুল", "full", "^[ ]+হয়ে (গেছে|গেল)(?![ ]+(গাছ|বাগান))", "(?<!(গাছে|বাগানে|ডালে)[ ]{1,2})$"},
            {"অফ", "of", "", "(বেস্ট|আউট|কাইন্ড|লিস্ট|এন্ড|হেড|ওয়ান|পার্ট|অ্যাজ|টাইপ|কস্ট|মান্থ|ডেট|কপি|কোড|টার্মস|বোর্ড)[ ]+$"}, {"অফ", "of", "^[ ]+(দ্য|দি|দা)[ ]", ""}, {"দ্য", "the", "", ""}, {"ওয়ে", "way", "", "দ্য[ ]+$"}, {"এন্ড", "end", "^[ ]+অফ", ""},
            {"সেল", "cell", "^[ ]+(ফোন|নাম্বার|নম্বর)", ""},
            {"আপ", "up", "", "(টপ|ফলো|সাইন|ব্যাক|সেট|পিক|স্টার্ট|ওয়েক|ওয়ার্ম|চেক|গেট|ক্লিন|মেক|ব্রেক)[ ]+$"}, {"আপ", "up", "^[ ]+(টু[ ]+(ডেট|দ্য)|ট্রেন)", ""},
            {"কম", "com", "", "ডট[ ]+$"},
            {"পাওয়ার", "power", "", "(ম্যান|হর্স|উইল|সুপার)[ ]+$"}, {"পাওয়ার", "power", "^[ ]+(ব্যাংক|ব্যাঙ্ক|কাট|অফ|পয়েন্ট|সাপ্লাই|বাটন|প্লান্ট)", ""},
            {"আইকার্ড", "I card", "", ""}};
    private static final Pattern[][] PLACES = new Pattern[PLACE.length][];
    static {
        for (int i = 0; i < PLACE.length; i++) {
            PLACE[i][0] = norm(PLACE[i][0]);
            PLACES[i] = new Pattern[]{Pattern.compile(norm(PLACE[i][2])), Pattern.compile(norm(PLACE[i][3]))};
        }
    }

    /** The line of PLACE that fits, or null. */
    private static String place(String w, String text, int from, int to) {
        String after = null, before = null;
        for (int i = 0; i < PLACE.length; i++) {
            if (!w.equals(PLACE[i][0])) continue;
            if (after == null) { after = norm(text.substring(to, Math.min(text.length(), to + 48))); before = norm(text.substring(Math.max(0, from - 20), from)); }
            if (PLACES[i][0].matcher(after).find() && PLACES[i][1].matcher(before).find()) return PLACE[i][1];
        }
        return null;
    }
    /** Bengali results of PLACE: they are not English words. */
    private static boolean bengaliPlace(String r) { return r.equals("bas") || r.startsWith("kol"); }
    private static final String[][] BESIDE = {{"আই", "I", ">"}, {"ইট", "it", ">"}, {"মেনি", "many", ">"}, {"মি", "me", "<"}};
    private static final Pattern NEXT = Pattern.compile("^[ ]+([\u0980-\u09E3]+)"), LAST = Pattern.compile("([\u0980-\u09E3]+)[ ]+$");
    /** "ফুল" is a flower, but full before these. */
    private static final Pattern FULL = Pattern.compile("^[ ]+(টাইম|পেমেন্ট|সাইজ|চার্জ|ভার্সন|স্পিড|স্ক্রিন|নেম|ডিটেল|ডে(?![\u0980-\u09E3])|স্লিভ|ফর্ম|টিম|ব্যাটারি|ফাইনাল|স্টপ|মার্কস|ফ্যামিলি|বডি|সেট|নাইট)");

    /**
     * The English word this Bengali-letter word stands for at this place of the text: {word} or {word, ending in Banglish, ending in Bengali letters};
     * null when it is a Bengali word. Used by both ways Speak writes (Banglish and Bengali letters).
     */
    static String[] english(String word, String text, int from, int to) {
        String w = norm(word);
        String pl = place(w, text, from, to);
        if (pl != null) {
            if (bengaliPlace(pl)) return null;
            if (!pl.startsWith("car ")) return new String[]{pl};
            String end = pl.substring(4);
            return new String[]{"car", end, end.equals("ta") ? "টা" : end.equals("er") ? "এর" : end.equals("gulo") ? "গুলো" : "এ"};
        }
        String after = norm(text.substring(to, Math.min(text.length(), to + 24)));
        for (String[] b : BEFORE_DO) if (w.equals(b[0])) return DO.matcher(after).find() ? new String[]{b[1]} : null;
        if (w.equals("ফুল")) return FULL.matcher(after).find() ? new String[]{"full"} : null;
        // "ওকে" is also "him / her": ok only alone, or before a word that begins an answer. (Never because it is the first word: every pause starts a new text.)
        if (w.equals("ওকে") && text.substring(0, from).trim().isEmpty() && after.matches("(?s)[,!?].*")) return new String[]{"ok"};      // "ওকে, কাল দেখা হবে"
        if (w.equals("ওকে")) return OK.matcher(after).find() && (after.trim().length() > 0 && wordAt(after) || text.substring(0, from).trim().isEmpty()) ? new String[]{"ok"} : null;
        // "বস" is also "sit": the boss only with "my / our" before it or when the boss says or does something
        if (w.equals("বস")) return MY.matcher(text.substring(Math.max(0, from - 16), from)).find() || BOSS.matcher(after).find() ? new String[]{"boss"} : null;
        if (w.equals("বসকে") || w.equals("বসের")) return new String[]{"boss", w.endsWith("র") ? "er" : "ke", w.endsWith("র") ? "এর" : "কে"};
        if (w.equals("কার")) return null;                    // whose
        if (ENGLISH.contains(w)) return new String[]{DICT.get(w)};
        // "আই উইল", "মেনি থ্যাংকস", "কল মি": small words that are English only beside an English word
        for (String[] b : BESIDE) if (w.equals(b[0])) {
            Matcher n = b[2].equals("<") ? LAST.matcher(text.substring(Math.max(0, from - 24), from)) : NEXT.matcher(after);
            return n.find() && !w.equals(norm(n.group(1))) && english(n.group(1), n.group(1), 0, n.group(1).length()) != null ? new String[]{b[1]} : null;
        }
        if (DICT.containsKey(w)) return null;                 // a Bengali word of the list ("গত", "এত")
        String[] e = SpokenEnglish.of(w);
        if (e != null) return e;
        if (SpokenEnglish.isBengali(w)) return null;
        for (String[] en : ENDS) {
            if (w.length() > en[0].length() + 1 && w.endsWith(norm(en[0]))) {
                String stem = w.substring(0, w.length() - norm(en[0]).length());
                if (LOAN.contains(stem)) return new String[]{DICT.get(stem), en[1], own(en[0])};
            }
        }
        return null;
    }

    /** A Bengali ending written as a word of its own: the vowel sign becomes its letter ("ের" -> "এর"). */
    private static String own(String end) { return end.charAt(0) == 'ে' ? "এ" + end.substring(1) : end; }

    private static String word(String w, String text, int from, int to) {
        String[] e = english(w, text, from, to);
        if (e != null) return e.length == 1 ? e[0] : e[0] + " " + e[1];
        String pl = place(norm(w), text, from, to);
        if (pl != null && bengaliPlace(pl)) return pl;
        return word(w);
    }

    private static String word(String w) {
        if (w.equals("ওকে")) return "oke";
        String hit = DICT.get(w);
        if (hit != null) return hit;
        boolean bengali = SpokenEnglish.isBengali(w);
        if (!bengali) for (String[] en : ENDS) {
            if (w.length() > en[0].length() + 1 && w.endsWith(en[0])) {
                String stem = w.substring(0, w.length() - en[0].length());
                if (LOAN.contains(stem)) return DICT.get(stem) + " " + en[1];
            }
        }
        // an English word the speech engine wrote in Bengali letters ("ম্যানেজমেন্ট"): give its real English spelling when the sound matches one clearly
        if (!bengali && looksLoan(w) && !endingOnly(w)) {
            String en = Words.soundAlike(plain(w));
            if (en != null) return en;
            for (String[] end : ENDS) {
                if (w.length() > end[0].length() + 3 && w.endsWith(end[0])) {
                    String stem = w.substring(0, w.length() - end[0].length());
                    if (!looksLoan(stem)) continue;               // "দরজাটা": the ট is only the ending, the word before it is Bengali
                    String sr = plain(stem);
                    if (sr.length() < 6) continue;                // a short word with an ending is too easily a Bengali verb form ("মিটলে")
                    en = Words.soundAlike(sr);
                    if (en != null) return en + " " + end[1];
                }
            }
        }
        w = w.replace("অ্যা", "আ").replace("এ্যা", "আ");
        List<U> u = parse(w);
        if (u.isEmpty()) return "";
        resolve(u);
        if (w.endsWith("ছিল")) u.get(u.size() - 1).v = "o";
        StringBuilder out = new StringBuilder();
        for (U x : u) {
            if (x.isC) out.append(x.r);
            out.append(x.v);
            if (x.mods.indexOf('ং') >= 0) out.append("ng");
        }
        return out.toString();
    }

    /** Letters and signs that English words written in Bengali never use: a word with one of them is a Bengali word. */
    private static final String NATIVE_ONLY = "খঘঝঠঢথধছণষৎঋঃঁঞঈঊঐঔৃতদ";      // English t and d are always written ট and ড, never ত and দ

    /**
     * True when a Bengali-script word looks like an English word written by sound: only the letters such words use, and at least one
     * tell-tale of them (ট, ড, ফ, the "্যা" vowel, a "শন" ending, "ক্স").
     */
    private static boolean looksLoan(String w) {
        if (w.length() < 4) return false;
        // Bengali verb forms ("কাটলেন", "ডাকবেন", "টানলাম") are never English words
        for (String v : new String[]{"লেন", "বেন", "তেন", "লাম", "ছেন", "ছিল"}) if (w.endsWith(v)) return false;
        if (w.indexOf('\u09DC') >= 0 || w.indexOf('\u09DD') >= 0 || w.indexOf('\u09BC') >= 0) return false;      // ড় ঢ় and the dot below: Bengali words
        for (int i = 0; i < w.length(); i++) if (NATIVE_ONLY.indexOf(w.charAt(i)) >= 0) return false;
        return hasTell(w);
    }

    private static boolean hasTell(String w) {
        return w.indexOf('ট') >= 0 || w.indexOf('ড') >= 0 || w.indexOf('ফ') >= 0 || w.contains("্যা") || w.endsWith("শন") || w.contains("ক্স") || w.contains("ন্স");
    }

    /**
     * "কাজটা", "বইটি", "লোকটাকে": a short word whose only English-looking letter is the ট of the Bengali ending -টা / -টি, with a plain Bengali word
     * before it. Such a word is not matched against English by sound ("কাজটা" was coming out as "costa"). Long words ("ইউনিভার্সিটি"), words
     * where the ট is part of a joined letter ("মাস্টার", "পার্টি") and the ending -টার ("লেটার", "কম্পিউটার") are still matched.
     */
    private static boolean endingOnly(String w) {
        for (String e : new String[]{"টাকে", "টা", "টি"}) {
            if (w.length() > e.length() + 1 && w.endsWith(e)) {
                String stem = w.substring(0, w.length() - e.length());
                return stem.charAt(stem.length() - 1) != '\u09CD' && !hasTell(stem) && plain(w).length() <= 6;
            }
        }
        return false;
    }

    /** The word by the ordinary letter rules (no word list). */
    private static String plain(String w) {
        w = w.replace("অ্যা", "আ").replace("এ্যা", "আ");
        List<U> u = parse(w);
        if (u.isEmpty()) return "";
        resolve(u);
        StringBuilder out = new StringBuilder();
        for (U x : u) {
            if (x.isC) out.append(x.r);
            out.append(x.v);
            if (x.mods.indexOf('ং') >= 0) out.append("ng");
        }
        return out.toString();
    }

    public static String toBanglish(String text) {
        if (text == null) return "";
        String s = norm(text);
        StringBuilder t = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '০' && c <= '৯') t.append((char) ('0' + (c - '০')));
            else if (c == '।') t.append('.');
            else if (c == '৳') t.append("Rs ");
            else t.append(c);
        }
        Matcher m = BN.matcher(t);
        StringBuffer out = new StringBuffer();
        String all = t.toString();
        while (m.find()) m.appendReplacement(out, Matcher.quoteReplacement(word(m.group(), all, m.start(), m.end())));
        m.appendTail(out);
        return out.toString();
    }
}
