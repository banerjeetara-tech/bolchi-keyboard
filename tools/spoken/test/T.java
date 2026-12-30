package com.tara.bolchi;
import java.io.*; import java.nio.charset.StandardCharsets;
public class T { public static void main(String[] a) throws Exception {
 String as="/home/claude/bolchi-keyboard/app/src/main/assets/";
 Words.load(new FileInputStream(as+"words.txt")); long t0=System.nanoTime(); SpokenEnglish.load(new FileInputStream(as+"spoken.txt")); System.err.println("load ms "+(System.nanoTime()-t0)/1e6);
 BufferedReader r=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8)); PrintStream o=new PrintStream(new BufferedOutputStream(System.out,1<<16),false,"UTF-8"); String l; int n=0; t0=System.nanoTime();
 while((l=r.readLine())!=null){ n++; if(a.length>0&&a[0].equals("key")) o.println(l+"\t"+SpokenEnglish.key(SpokenEnglish.norm(l))+"\t"+""); else o.println(l+"\t"+Translit.toBanglish(l)+"\t"+SpokenEnglish.mixed(l)); } o.flush(); System.err.println(n+" lines, us each "+(System.nanoTime()-t0)/1e3/n);} }
