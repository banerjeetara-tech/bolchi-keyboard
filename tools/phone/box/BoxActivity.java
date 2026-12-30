package box;
import android.app.*; import android.content.*; import android.os.*; import android.text.InputType; import android.view.*; import android.widget.*;
/** A plain text box in an app of any name: stands in for a chat (package com.whatsapp) or a notes app, because the real WhatsApp cannot be set up on a pretend phone. */
public class BoxActivity extends Activity {
  EditText e;
  @Override public void onCreate(Bundle b) { super.onCreate(b); show(getIntent()); }
  @Override public void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); show(i); }
  void show(Intent i) {
    boolean chat = getPackageName().equals("com.whatsapp");
    LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); l.setPadding(30, 160, 30, 30);
    TextView t = new TextView(this); t.setText(chat ? "Test chat (not WhatsApp)" : "Test notes"); l.addView(t);
    e = new EditText(this); e.setId(0x7f0a0011); e.setHint(chat ? "Message" : "Write here"); e.setTextSize(20);
    int type = i.getIntExtra("type", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
    e.setInputType(type);
    if (i.getData() != null) { t.setText("Opened chat " + i.getData().getPath() + " " + i.getData().getQueryParameter("phone")); String x = i.getData().getQueryParameter("text"); if (x != null) { e.setText(x); e.setSelection(e.length()); } }
    if (i.hasExtra("text")) { e.setText(i.getStringExtra("text")); e.setSelection(e.length()); }
    l.addView(e, new LinearLayout.LayoutParams(-1, -2));
    Button send = new Button(this); send.setText("Send"); send.setOnClickListener(v -> e.setText("")); l.addView(send, new LinearLayout.LayoutParams(-2, -2));
    setContentView(l); e.requestFocus();
    if (i.hasExtra("copy")) e.postDelayed(() -> ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("", i.getStringExtra("copy").replace('\u00a0', ' '))), 700);
    e.postDelayed(() -> getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(e, 0), 400);
  }
}
