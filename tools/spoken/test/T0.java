package com.tara.bolchi;
import java.io.*; import java.nio.charset.StandardCharsets;
public class T0 { public static void main(String[] a) throws Exception { Words.load(new FileInputStream("/home/claude/bolchi-keyboard/app/src/main/assets/words.txt"));
 BufferedReader r=new BufferedReader(new InputStreamReader(System.in,StandardCharsets.UTF_8)); PrintStream o=new PrintStream(new BufferedOutputStream(System.out,1<<16),false,"UTF-8"); String l; while((l=r.readLine())!=null) o.println(l+"\t"+Translit.toBanglish(l)); o.flush(); } }
