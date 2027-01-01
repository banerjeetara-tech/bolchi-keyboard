package trial;
import android.app.*; import android.accessibilityservice.AccessibilityServiceInfo; import android.graphics.*; import android.os.*; import android.view.*; import android.view.accessibility.*;
import java.io.*; import java.nio.file.*; import java.util.*;
/**
 * Types on Bolchi's real keys with real touches, as a person does, and writes down what stands above the keys and in the box.
 * Script: /data/local/tmp/trial.txt, one step a line, words separated by tabs:
 *   #id  name          a new case (what follows belongs to it)
 *   open app [extra]   chat | notes | search | duet...: opens a fresh box (am start arguments after it)
 *   tab  Bangla        taps the chip Bangla / Hindi / English (only when it is not the chosen one is up to the script)
 *   type text          types it key by key; {space} {del} {enter}
 *   key  label         taps the key, chip or line that shows this text
 *   say  a|b           what the listener hears, then Speak is tapped, and Stop after it
 *   wait ms / see note / pic note / shell command
 */
public class Trial extends Instrumentation {
  UiAutomation ui; File out; int w, h; String id = ""; PrintStream log; int hold = 60, gap = 90;
  @Override public void onCreate(Bundle b) { super.onCreate(b); start(); }
  @Override public void onStart() {
    Bundle r = new Bundle();
    try {
      ui = getUiAutomation(); out = new File("/data/local/tmp/trialout"); 
      AccessibilityServiceInfo i = ui.getServiceInfo(); i.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS | AccessibilityServiceInfo.FLAG_INCLUDE_NOT_IMPORTANT_VIEWS | AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS; ui.setServiceInfo(i);
      log = new PrintStream(new FileOutputStream(new File(out, "log.txt"), true), true, "UTF-8");
      for (String l : new String(sh("cat /data/local/tmp/trial.txt"), "UTF-8").split("\n")) { if (l.trim().isEmpty() || l.startsWith("//")) continue; String[] p = l.split("\t", 2); try { step(p[0].trim(), p.length > 1 ? p[1] : ""); } catch (Throwable t) { put("PROBLEM", p[0] + " " + (p.length > 1 ? p[1] : "") + ": " + t); pic("problem"); } }
    } catch (Throwable t) { r.putString("stream", "\nTRIAL BROKE " + android.util.Log.getStackTraceString(t)); }
    finish(Activity.RESULT_OK, r);
  }
  void put(String k, String v) { log.println(id + "\t" + k + "\t" + v.replace("\n", "\\n").replace("\t", " ")); }
  byte[] sh(String c) throws IOException { try (InputStream in = new ParcelFileDescriptor.AutoCloseInputStream(ui.executeShellCommand(c))) { ByteArrayOutputStream b = new ByteArrayOutputStream(); byte[] x = new byte[8192]; for (int n; (n = in.read(x)) > 0; ) b.write(x, 0, n); return b.toByteArray(); } }
  void step(String k, String v) throws Exception {
    if (k.startsWith("#")) { id = k.substring(1); put("CASE", v); return; }
    switch (k) {
      case "open": { String[] a = v.split(" ", 2); String x = a.length > 1 ? " " + a[1].replace(' ', '\u00a0').replace("\u00a0--es\u00a0copy\u00a0", " --es copy ").replace("\u00a0--ei\u00a0type\u00a0", " --ei type ") : ""; if (x.startsWith(" --ei\u00a0type\u00a0")) x = x.replace('\u00a0', ' ');  if (x.startsWith(" --es\u00a0copy\u00a0")) x = " --es copy " + x.substring(" --es\u00a0copy\u00a0".length()); sh("input keyevent 3"); SystemClock.sleep(700);
        String pk = a[0].equals("chat") ? "com.whatsapp" : a[0].equals("notes") ? "com.tara.notesbox" : a[0];
        sh("am force-stop " + pk); sh("am start -n " + pk + "/box.BoxActivity" + x); for (int i = 0; i < 6 && !(steady(5000) && ours()); i++) { if (!ours()) { sh("ime enable com.tara.bolchi/.BolchiIME"); sh("ime set com.tara.bolchi/.BolchiIME"); SystemClock.sleep(1500); } AccessibilityNodeInfo e = box(); if (e != null) { Rect q = at(e); touch(q.centerX(), q.centerY(), 60); } } SystemClock.sleep(500); if (!steady(3000)) { put("PROBLEM", "the keyboard did not come up"); pic("nokeys"); } break; }
      case "shell": put("SHELL", new String(sh(v), "UTF-8").trim()); break;
      case "wait": SystemClock.sleep(Long.parseLong(v.trim())); break;
      case "speed": { String[] a = v.trim().split(" "); hold = Integer.parseInt(a[0]); gap = Integer.parseInt(a[1]); break; }
      case "shake": shake = v.trim().equals("1"); break;
      case "type": type(v); break;
      case "tab": case "key": tapText(v); SystemClock.sleep(700); break;
      case "longkey": { Rect r = find(v); if (r == null) throw new Exception("not there: " + v); touch(r.centerX(), r.centerY(), 900); SystemClock.sleep(500); break; }
      case "tapword": { AccessibilityNodeInfo e = box(); Bundle b = new Bundle(); String t = String.valueOf(e.getText()); int at = t.indexOf(v); b.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_START_INDEX, at + v.length() / 2); b.putInt(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_ARG_LENGTH, 1); e.refreshWithExtraData(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY, b);
        Parcelable[] p = e.getExtras().getParcelableArray(AccessibilityNodeInfo.EXTRA_DATA_TEXT_CHARACTER_LOCATION_KEY); RectF f = (RectF) p[0]; touch((int) f.centerX(), (int) f.centerY(), 60); SystemClock.sleep(900); break; }
      case "say": Ear.SAY.clear(); Ear.SAY.addAll(Arrays.asList(v.split("\\|"))); tapText("Speak"); SystemClock.sleep(2300 * (v.split("\\|").length) + 900); see("while speaking"); if (find("Stop") != null) tapText("Stop"); SystemClock.sleep(1500); break;
      case "see": SystemClock.sleep(1900); see(v); break;
      case "pic": SystemClock.sleep(1900); see(v); pic(v); break;
      case "scrollto": { for (int i = 0; i < 14 && find(v) == null; i++) { swipe(w() / 2, h() * 3 / 4, w() / 2, h() / 3); SystemClock.sleep(700); } if (find(v) == null) throw new Exception("not there: " + v); break; }
      case "scrollime": { for (int i = 0; i < 8; i++) { Rect r = find(v); AccessibilityNodeInfo m = ime(); Rect kb = at(m); if (r != null && r.height() > 30 && r.bottom < kb.bottom - 380) break; swipe(kb.centerX(), kb.top + 420, kb.centerX(), kb.top + 120); SystemClock.sleep(600); } break; }
      case "page": { List<AccessibilityNodeInfo> l = new ArrayList<>(); ui.clearCache(); walk(app(), l); StringBuilder b = new StringBuilder(); for (AccessibilityNodeInfo n : l) if (n.getText() != null && n.getText().length() > 0) b.append(" | ").append(n.getText()); else if (n.getContentDescription() != null) b.append(" | <").append(n.getContentDescription()).append(">"); put("PAGE " + v, b.toString()); pic(v); break; }
      case "contact": { String[] a = v.split("\\|"); ArrayList<android.content.ContentProviderOperation> o = new ArrayList<>(); android.net.Uri d = android.provider.ContactsContract.Data.CONTENT_URI;
        o.add(android.content.ContentProviderOperation.newInsert(android.provider.ContactsContract.RawContacts.CONTENT_URI).withValue("account_type", null).withValue("account_name", null).build());
        o.add(android.content.ContentProviderOperation.newInsert(d).withValueBackReference("raw_contact_id", 0).withValue("mimetype", "vnd.android.cursor.item/name").withValue("data1", a[0]).build());
        o.add(android.content.ContentProviderOperation.newInsert(d).withValueBackReference("raw_contact_id", 0).withValue("mimetype", "vnd.android.cursor.item/phone_v2").withValue("data1", a[1]).withValue("data2", 2).build());
        getContext().getContentResolver().applyBatch("com.android.contacts", o); break; }
      case "people": { String[] f = "Rahul Priya Amit Sourav Debashish Samar Rina Mita Ankit Neha Sunita Rajesh Arnab Tanmoy Kaushik Moumita Poulomi Subrata Indrani Partha".split(" "), s = "Sen Das Roy Ghosh Banerjee Khan Saha Dutta Bose Paul Mondal Singh Gupta Sharma Agarwal".split(" ");
        ArrayList<android.content.ContentProviderOperation> o = new ArrayList<>(); android.net.Uri d = android.provider.ContactsContract.Data.CONTENT_URI; int n = Integer.parseInt(v.trim());
        for (int i = 0; i < n; i++) { int at = o.size(); o.add(android.content.ContentProviderOperation.newInsert(android.provider.ContactsContract.RawContacts.CONTENT_URI).withValue("account_type", null).withValue("account_name", null).build());
          o.add(android.content.ContentProviderOperation.newInsert(d).withValueBackReference("raw_contact_id", at).withValue("mimetype", "vnd.android.cursor.item/name").withValue("data1", f[i % 20] + " " + s[(i / 20) % 15] + (i < 300 ? "" : " " + (char) ('A' + i / 300) + "kash")).build());
          o.add(android.content.ContentProviderOperation.newInsert(d).withValueBackReference("raw_contact_id", at).withValue("mimetype", "vnd.android.cursor.item/phone_v2").withValue("data1", "98" + (30000000 + i)).withValue("data2", 2).build());
          if (o.size() >= 300 || i == n - 1) { getContext().getContentResolver().applyBatch("com.android.contacts", o); o.clear(); } } break; }
      case "clear": { AccessibilityNodeInfo e = box(); Bundle b = new Bundle(); b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, ""); if (e != null) e.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b); break; }
      case "ear": Ear.SAY.clear(); Ear.SAY.addAll(Arrays.asList(v.split("\\|"))); break;
      case "appkey": { List<AccessibilityNodeInfo> l = new ArrayList<>(); ui.clearCache(); walk(app(), l); Rect r = null; for (int p = 0; p < 3 && r == null; p++) for (AccessibilityNodeInfo n : l) if (hit(n, v, p)) { r = at(n); break; } if (r == null) throw new Exception("not in the app: " + v); touch(r.centerX(), r.centerY(), 60); SystemClock.sleep(700); break; }
      case "tree": tree(); break;
      default: throw new Exception("unknown step");
    }
  }
  AccessibilityNodeInfo ime() { try { ui.clearCache(); } catch (Throwable t) { } for (AccessibilityWindowInfo x : ui.getWindows()) if (x.getType() == AccessibilityWindowInfo.TYPE_INPUT_METHOD && x.getRoot() != null) return x.getRoot(); return null; }
  AccessibilityNodeInfo app() { for (AccessibilityWindowInfo x : ui.getWindows()) if (x.getType() == AccessibilityWindowInfo.TYPE_APPLICATION && x.isActive() && x.getRoot() != null) return x.getRoot(); return ui.getRootInActiveWindow(); }
  AccessibilityNodeInfo box() { AccessibilityNodeInfo r = app(); AccessibilityNodeInfo f = r == null ? null : r.findFocus(AccessibilityNodeInfo.FOCUS_INPUT); if (f != null) return f; return null; }
  void walk(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> l) { if (n == null) return; if (n.isVisibleToUser()) l.add(n); for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), l); }
  Rect find(String s) { List<AccessibilityNodeInfo> l = new ArrayList<>(); walk(ime(), l); for (int pass = 0; pass < 3; pass++) { for (AccessibilityNodeInfo n : l) if (hit(n, s, pass)) return at(n); }
    l.clear(); walk(app(), l); for (int pass = 0; pass < 3; pass++) for (AccessibilityNodeInfo n : l) if (hit(n, s, pass)) return at(n); return null; }
  boolean hit(AccessibilityNodeInfo n, String s, int pass) { CharSequence t = n.getText(); if (t == null || t.length() == 0) t = n.getContentDescription(); if (t == null) return false; String x = t.toString().trim(); return pass == 0 ? x.equals(s) : pass == 1 ? x.equalsIgnoreCase(s) : s.length() > 2 && x.toLowerCase().contains(s.toLowerCase()); }
  Rect at(AccessibilityNodeInfo n) { Rect r = new Rect(); n.getBoundsInScreen(r); return r; }
  void tapText(String s) throws Exception { Rect r = find(s); if (r == null) throw new Exception("not there: " + s); touch(r.centerX(), r.centerY(), 60); }
  int w() { Rect r = new Rect(); app().getBoundsInScreen(r); return r.right; }
  int h() { Rect r = new Rect(); app().getBoundsInScreen(r); return r.bottom; }
  void swipe(int x, int y, int x2, int y2) { long d = SystemClock.uptimeMillis(); ui.injectInputEvent(ev(d, MotionEvent.ACTION_DOWN, x, y), true); for (int i = 1; i <= 12; i++) { SystemClock.sleep(16); ui.injectInputEvent(ev(d, MotionEvent.ACTION_MOVE, x + (x2 - x) * i / 12, y + (y2 - y) * i / 12), true); } SystemClock.sleep(120); ui.injectInputEvent(ev(d, MotionEvent.ACTION_UP, x2, y2), true); }
  boolean shake;        // a real finger never stands quite still: a few moves of 1 or 2 points while it is down
  void touch(int x, int y, int ms) { long d = SystemClock.uptimeMillis(); ui.injectInputEvent(ev(d, MotionEvent.ACTION_DOWN, x, y), true); if (!shake) SystemClock.sleep(ms); else for (int i = 1; i <= 4; i++) { SystemClock.sleep(ms / 4); ui.injectInputEvent(ev(d, MotionEvent.ACTION_MOVE, x + i % 2 * 2, y + i % 2), true); } ui.injectInputEvent(ev(d, MotionEvent.ACTION_UP, x, y), true); }
  MotionEvent ev(long d, int a, int x, int y) { MotionEvent e = MotionEvent.obtain(d, SystemClock.uptimeMillis(), a, x, y, 0); e.setSource(InputDevice.SOURCE_TOUCHSCREEN); return e; }
  // ---- typing
  Map<String, Rect> keys = new HashMap<>();
  void scan() { keys.clear(); List<AccessibilityNodeInfo> l = new ArrayList<>(); walk(ime(), l); for (AccessibilityNodeInfo n : l) { CharSequence t = n.getText(); if (t == null) continue; String x = t.toString(); Rect r = at(n); if (x.length() == 1) { String k = x.toLowerCase(); Rect o = keys.get(k); if (o == null || r.top > o.top) keys.put(k, r); } else if (!x.isEmpty() && !keys.containsKey(x)) keys.put(x, r); }
    // the space bar has a changing name: the widest thing in the row of the full stop
    Rect dot = keys.get("."); if (dot != null) { Rect best = null; for (AccessibilityNodeInfo n : l) { Rect r = at(n); if (n.getChildCount() == 0 && Math.abs(r.centerY() - dot.centerY()) < 20 && (best == null || r.width() > best.width())) best = r; } keys.put(" ", best); } }
  /** The phone sometimes goes back to its own keyboard while it settles. */
  boolean ours() { AccessibilityNodeInfo r = ime(); return r != null && "com.tara.bolchi".contentEquals(String.valueOf(r.getPackageName())); }
  /** True when the keys stand still: the same places in two looks, 250 ms apart. */
  boolean steady(long max) { long end = SystemClock.uptimeMillis() + max; String was = ""; while (SystemClock.uptimeMillis() < end) { scan(); String now = new TreeMap<>(keys).toString(); if (keys.size() > 20 && keys.get(" ") != null && now.equals(was)) return true; was = now; SystemClock.sleep(250); } return false; }
  /** Taps a key that turns the page and waits until the page has really turned. */
  void page(String by, String want) { press(by); long end = SystemClock.uptimeMillis() + 4000; while (SystemClock.uptimeMillis() < end) { SystemClock.sleep(150); scan(); if (keys.containsKey(want) && !(keys.containsKey(by))) break; } steady(1500); }
  void press(String k) { Rect r = keys.get(k); touch(r.centerX(), r.centerY() + r.height() / 10, hold); SystemClock.sleep(gap); }
  void type(String s) throws Exception { if (!steady(8000)) put("PROBLEM", "the keys never stood still");
    for (int i = 0; i < s.length(); i++) { String c = String.valueOf(s.charAt(i));
      if (c.equals("{")) { int e = s.indexOf('}', i); String n = s.substring(i + 1, e); i = e; c = n.equals("space") ? " " : n.equals("del") ? "\u232B" : n; if (c.equals("enter")) { sh("input keyevent 66"); continue; } }
      String k = c.toLowerCase(); boolean letters = keys.containsKey("q") && keys.containsKey("m");
      if (!letters && c.equals(" ") && keys.containsKey("ABC")) { press(" "); SystemClock.sleep(300); steady(3000); continue; }
      if (!keys.containsKey(k)) { if (keys.containsKey("ABC") && Character.isLetter(k.charAt(0))) page("ABC", k); else if (keys.containsKey("!#1")) { page("!#1", k); if (!keys.containsKey(k) && keys.containsKey("1/2")) page("1/2", k); } }
      if (!keys.containsKey(k)) { put("PROBLEM", "no key for " + c + " among " + keys.size()); continue; }
      press(k); } }
  /** What stands above the letters in the keyboard, and the text of the box. */
  void see(String note) { AccessibilityNodeInfo r = ime(); String row = "(no keyboard)"; if (r != null) { List<AccessibilityNodeInfo> l = new ArrayList<>(); walk(r, l); int top = Integer.MAX_VALUE; for (AccessibilityNodeInfo n : l) { String t = String.valueOf(n.getText()); if (t.equals("1") || t.equalsIgnoreCase("q") || t.equals("+")) top = Math.min(top, at(n).top); }
      StringBuilder b = new StringBuilder(); int lastY = -1; for (AccessibilityNodeInfo n : l) { CharSequence t = n.getText(); if (t == null || t.toString().trim().isEmpty()) continue; Rect q = at(n); if (q.top >= top || q.width() <= 0) continue; b.append(lastY >= 0 && Math.abs(q.top - lastY) > 30 ? " || " : " | ").append(t); lastY = q.top; } row = b.toString(); }
    AccessibilityNodeInfo e = box(); put("SEE " + note, "ROW" + row + "  BOX[" + (e == null ? "?" : String.valueOf(e.getText())) + "]"); }
  int pics;
  void pic(String note) { try { Bitmap b = ui.takeScreenshot(); if (b == null) return; Bitmap s = b.copy(Bitmap.Config.ARGB_8888, false); float f = 540f / s.getWidth(); s = Bitmap.createScaledBitmap(s, 540, (int) (s.getHeight() * f), true); String n = String.format("%03d-%s-%s", ++pics, id, note.replaceAll("[^A-Za-z0-9]+", "_")); try (OutputStream o = new FileOutputStream(new File(out, n + ".webp"))) { s.compress(Bitmap.CompressFormat.WEBP_LOSSY, 55, o); } put("PIC", n); } catch (Throwable t) { put("PROBLEM", "picture " + t); } }
  void tree() { List<AccessibilityNodeInfo> l = new ArrayList<>(); walk(ime(), l); for (AccessibilityNodeInfo n : l) put("TREE", at(n).toShortString() + " " + n.getClassName() + " [" + n.getText() + "] " + n.getContentDescription()); }
}
