package com.tara.bolchi;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.inputmethodservice.InputMethodService;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.TextUtils;
import android.util.SparseArray;
import android.util.Size;
import android.view.inputmethod.InlineSuggestion;
import android.view.inputmethod.InlineSuggestionsRequest;
import android.view.inputmethod.InlineSuggestionsResponse;
import android.widget.inline.InlinePresentationSpec;
import android.widget.inline.InlineContentView;
import android.os.Build;
import android.content.ClipDescription;
import android.graphics.Bitmap;
import android.view.inputmethod.InputContentInfo;
import android.widget.ImageView;
import android.net.Uri;
import android.database.Cursor;
import android.provider.ContactsContract;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.InputMethodManager;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.PrintWriter;
import java.io.File;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;

/**
 * One keyboard for everything: type on the keys, or tap Speak and talk in
 * Bangla (types Banglish), Hindi (types Hinglish) or English.
 */
public class BolchiIME extends InputMethodService implements RecognitionListener {

    private static final int MODE_BN = 0, MODE_HI = 1, MODE_EN = 2;
    /** Chat apps where the keyboard starts on Bangla (Banglish speaking, Bangla typing keys); every other app starts on English. */
    private static final java.util.Set<String> CHAT_APPS = new java.util.HashSet<>(java.util.Arrays.asList(
            "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web", "org.thoughtcrime.securesms",
            "com.facebook.orca", "com.facebook.mlite", "com.facebook.katana", "com.facebook.lite", "com.instagram.android", "com.instagram.lite", "com.instagram.barcelona", "com.snapchat.android", "com.google.android.apps.messaging",
            "com.samsung.android.messaging", "com.android.mms", "com.viber.voip", "jp.naver.line.android", "com.imo.android.imoim", "com.truecaller"));
    private static final String[] MODE_LABEL = {"Bangla", "Hindi", "English"};
    private static final String[] MODE_LANG = {"bn-IN", "hi-IN", "en-IN"};

    private static final int PAGE_ABC = 0, PAGE_SYM1 = 1, PAGE_SYM2 = 2, PAGE_EMOJI = 3, PAGE_CONVERT = 4, PAGE_THEMES = 5;
    private static final String[] CONV_NAMES = {"Translate to English", "To Bangla script", "To English letters", "Units and currency", "Fix my grammar", "Rewrite it better", "To Hindi script", "Translate to Hindi", "Bold", "Italic", "Bold italic", "Font style", "Change tone", "Translate to Bengali"};

    private static final String NUMBERS = "1 2 3 4 5 6 7 8 9 0";
    private static final String[] LETTERS = {"q w e r t y u i o p", "a s d f g h j k l", "z x c v b n m"};
    private static final String[] SYM1 = {"+ × ÷ = / _ < > [ ]", "! @ # ₹ % ^ & * ( )", "- ' \" : ; , ?"};
    private static final String[] SYM2 = {"` ~ \\ | { } € £ ¥ $",
            "° • ○ ● □ ■ ♤ ♡ ◇ ♧",
            "☆ ▪ ¤ 《 》 ¡ ¿"};

    private static final int KEY_H = 46;     // dp
    private static final float GAP = 1.5f;   // dp between keys

    // every timed / posted job runs through this handler: an error inside one is written to the problem report instead of closing the keyboard
    // (a crash makes Android drop the keyboard window until she taps the box again: Tara's video of 29 Nov showed it vanishing for about a second)
    private final Handler handler = new Handler(Looper.getMainLooper()) {
        @Override public void dispatchMessage(android.os.Message msg) {
            try { super.dispatchMessage(msg); } catch (Throwable t) { saveProblem(t); }
        }
    };
    private SpeechRecognizer recognizer;
    private boolean listening;
    private int failRounds;
    private boolean composing;
    private String roundLead = "";
    private final StringBuilder spokenAll = new StringBuilder();   // everything written in this Speak session
    private String lastPartial = "";
    private int tidyJob;
    private boolean tidyBusy;
    private long tidyFailedAt;                 // when the AI last failed to clean the speech: it is tried again after 12 s (it used to stop for the whole dictation)
    private boolean aiTidy;   // off unless she turns it on by holding Speak
    private String tidyPendSaid, tidyPendOut, tidyDone = "";

    private int mode = MODE_BN;
    private int theme = 0;
    private int page = PAGE_ABC;
    private int emojiTab = 1;
    private static final String[] LAYOUT_KEY = {"EN", "ab\u2192\u09ac\u09be\u0982", "ab\u2192\u0939\u093f\u0902", "\u09ac\u09be\u0982", "\u0939\u093f\u0902"};
    private static final String[] LAYOUT_NAME = {"English", "Bangla: type English, get \u0986\u09ae\u09bf",
            "Hindi: type English, get \u092e\u0948\u0902", "Bangla letter keys", "Hindi letter keys"};
    private int layout = 0;
    private boolean scriptShift;
    private final StringBuilder phon = new StringBuilder();
    private List<String> cands = new ArrayList<>();
    private String candFor = "";
    private int candJob = 0;
    private LinearLayout candRow;
    private final boolean[] voiceScript = new boolean[2];
    private final List<TextView> vowelKeys = new ArrayList<>();
    private boolean vowelRowFull;
    private int convOption = 0;
    private final StringBuilder deletedBuf = new StringBuilder();   // what backspace just removed: "Undo" in the word row puts it back
    private final boolean[] slotUndo = new boolean[3];
    private View delKeyView;                 // the backspace key on the letter pages: hold it and slide left to delete whole words
    private int delId = -1, delSteps;
    private float delX;
    private boolean emoSearch;               // emoji search: the letters she types go to the search, not into the text
    private final StringBuilder emoQuery = new StringBuilder();
    private List<String> aiReplies;          // ready answers to the message she copied
    private ClipboardManager.OnPrimaryClipChangedListener clipWatch;
    private static final int TAB_CLIPS = Emojis.SETS.length, TAB_REPLIES = Emojis.SETS.length + 1, TAB_TOOLS = Emojis.SETS.length + 2;
    private int toneStyle = 0;   // the tone chosen under "Change tone" (Converter.TONES)
    private String justEnded = "";  // the word that was just finished: its emoji and GIFs stay until she types on
    private long justEndedAt;
    private boolean uriBox;             // a web address / browser search bar: words are suggested and corrections offered, never swapped in by themselves
    private long lastTypeAt;            // when she last typed or deleted (to tell her own typing from a cursor moved by hand)
    private final java.util.HashSet<String> undoneOnce = new java.util.HashSet<>();
    private boolean pickedSpace;        // a suggestion she tapped already put a space after the word: the next space key adds no second one
    private boolean spaceEnd;           // the word is being ended by a space (not by a dot or other mark)

    /** In a browser address bar: true when she is typing search words (a space, and no dot, slash or colon in the piece), not a web address. */
    private boolean searchWords() {
        return spaceEnd && token.indexOf(".") < 0 && token.indexOf("/") < 0 && token.indexOf(":") < 0 && token.indexOf("@") < 0;
    }
    private boolean plainBox;           // search, address, email, password boxes: real letters only

    /** The font stays on in every app (Tara), but never in boxes that need real letters (search, folder names, emails...). */
    private boolean fontOn() { return typeStyle >= 0 && typeStyle != 20 && !plainBox; }

    private int typeStyle = -1;   // a font chosen in the converter: new English typing comes out in it (-1 = normal)
    private int fontStyle = 3;   // the style chosen under "Font style" (starts on Script)
    private int convJob = 0;
    private String convResult = null;
    // A converter answer that starts with CONV_WARN is an error message, not a result (shown in the box, "Try again" button).
    private static final String CONV_WARN = "\u26A0";
    private boolean convFailed() { return convResult != null && convResult.startsWith(CONV_WARN); }
    /** In front of a result that is not new: her message stands as it is (never shown). */
    private static final String CONV_SAME = "\uE000";
    private boolean convSame() { return convResult != null && convResult.startsWith(CONV_SAME); }
    private String convFor = null;                // the text the shown result was made from
    private volatile String convNote = null;       // a few words next to "Result": where the answer came from
    private TextView convBtn;
    private TextView convResBox;
    private long convStarted;
    private boolean shift, capsLock;
    private boolean shiftAuto;      // the capital was switched on by the keyboard (start of a sentence), not by her
    private boolean wordAutoCap;    // the word being typed got its capital that way, so it is not a name
    private int desiRecent;         // she is writing Banglish/Hinglish just now: corrections are only offered, not made
    private long lastShiftTap;

    // word being typed on the English keys: suggestions and auto-correct
    private final StringBuilder word = new StringBuilder();
    private LinearLayout sugRow;
    private final TextView[] sug = new TextView[3];
    private final String[] sugVal = {"", "", ""};
    private final boolean[] slotEmoji = new boolean[3];   // this suggestion slot holds an emoji for the typed word
    private boolean sugKeepsTyped;
    private String[] myWords = new String[0];   // her own entries (email, name) from the Bolchi app
    private boolean autoFix = true;
    private boolean noFix;        // password box: no suggestions at all
    private boolean privateBox;   // the app asked the keyboard not to learn here (incognito tab, secret chat)
    private boolean plainField;   // email / web address / number box: only her own saved words are offered
    private final StringBuilder token = new StringBuilder();   // everything typed since the last space (to spot an email)
    private String fixTyped, fixDone;
    private float letterDp = 32;

    // all key touches are handled in one place, so two thumbs and near-misses work
    private final List<View> keyViews = new ArrayList<>();
    private final SparseArray<View> heldKeys = new SparseArray<>();
    private boolean directTouch;

    /**
     * The key area hands every finger to the nearest key itself. Android's normal delivery drops the
     * second thumb when the first finger rests on an empty spot, and ignores taps that land between keys.
     */
    private class KeyArea extends LinearLayout {
        KeyArea(Context c) { super(c); setWillNotDraw(false); }

        @Override
        protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (!swiping || swN < 2) return;
            swPaint.setColor(cAcc);
            swPaint.setAlpha(170);
            swPaint.setStyle(Paint.Style.STROKE);
            swPaint.setStrokeWidth(dp(7));
            swPaint.setStrokeCap(Paint.Cap.ROUND);
            swPaint.setStrokeJoin(Paint.Join.ROUND);
            swPaint.setAntiAlias(true);
            swPath.rewind();
            int from = Math.max(0, swN - 60);
            swPath.moveTo(swX[from], swY[from] + getHeight());
            for (int i = from + 1; i < swN; i++) swPath.lineTo(swX[i], swY[i] + getHeight());
            canvas.drawPath(swPath, swPaint);
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent ev) {
            if (!directTouch) return super.dispatchTouchEvent(ev);
            try {
                int a = ev.getActionMasked();
                int idx = ev.getActionIndex();
                int id = ev.getPointerId(idx);
                // Version 168: the word row leaves this area when an offer takes its place, and comes back 25 ms after the next letter, with the finger still down. The keys stay where they are on the
                // screen, but the area's top moves by a row, so a finger that stood still seemed to slide 40 dp: taken for a swipe, and another word was written ("kal 11 tay re eport"; since version 161).
                // Places that are compared later are therefore counted from the BOTTOM of the area, which never moves.
                final int floor = getHeight();
                if (a == MotionEvent.ACTION_DOWN) heldKeys.clear();
                if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_POINTER_DOWN) {
                    if (spaceHeld) {                          // the space comes first, also for judging which letter was meant: a new word begins here
                        View p0 = keyAt(ev.getX(idx), ev.getY(idx));
                        if (p0 != null && p0 != spaceKey) finishHeldSpace();
                    }
                    View k = keyUnderThumb(ev.getX(idx), ev.getY(idx));
                    if (swId != -1) { swId = -1; swiping = false; invalidate(); }   // a second finger: plain typing
                    else if (a == MotionEvent.ACTION_DOWN && k != null && wordsOn() && !emoSearch && letterKeys.contains(k)
                            && (word.length() == 0 || swAfterDel || android.os.SystemClock.uptimeMillis() - lastKeyAt > 700)) {
                        // in the middle of a word being typed quickly a small slide is a slip, never a swipe ("ty pop ing"); after a pause it must be a long slide
                        swNeed = word.length() == 0 || swAfterDel ? 0.75f : 1.5f;
                        swId = id; swN = 0; swiping = false; swKeyW = k.getWidth();
                        swFirst = ((TextView) k).getText().toString();
                        swAdd(ev.getX(idx), ev.getY(idx) - floor);
                    }
                    slipId = swId == -1 && k != null && word.length() > 0 && letterKeys.contains(k) ? id : -1;
                    slipX = ev.getX(idx); slipY = ev.getY(idx) - floor;
                    if (k != null) swAfterDel = k == delKeyView;
                    if (k != null && k != spaceKey) finishHeldSpace();      // fast typing: the next key goes down before the thumb leaves the space bar: the space comes first
                    if (k != null) { heldKeys.put(id, k); sendTo(k, MotionEvent.ACTION_DOWN, ev); }
                    if (k != null && k == delKeyView) { delId = id; delX = ev.getX(idx); delSteps = 0; }
                } else if (a == MotionEvent.ACTION_MOVE) {
                    int di = delId == -1 ? -1 : ev.findPointerIndex(delId);
                    if (di >= 0) {
                        // finger held on backspace and slid left: one whole word goes for every bit of the way
                        int steps = (int) ((delX - ev.getX(di)) / dp(28));
                        while (delSteps < steps) {
                            if (delSteps == 0) handler.removeCallbacks(repeatDelete);
                            deleteWord();
                            delSteps++;
                        }
                    }
                    int pi = swId == -1 ? -1 : ev.findPointerIndex(swId);
                    if (pi >= 0) {
                        for (int h = 0; h < ev.getHistorySize(); h++) swAdd(ev.getHistoricalX(pi, h), ev.getHistoricalY(pi, h) - floor);
                        swAdd(ev.getX(pi), ev.getY(pi) - floor);
                        if (!swiping && Math.hypot(ev.getX(pi) - swX[0], ev.getY(pi) - floor - swY[0]) > swKeyW * swNeed) swiping = true;
                        if (swiping) invalidate();
                    }
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_POINTER_UP) {
                    View k = heldKeys.get(id);
                    heldKeys.remove(id);
                    if (k != null) sendTo(k, MotionEvent.ACTION_UP, ev);
                    if (id == delId) delId = -1;
                    if (id == slipId) { slipId = -1; if (k != null && Math.hypot(ev.getX(idx) - slipX, ev.getY(idx) - floor - slipY) > k.getWidth() * 0.75f) slideN++; }
                    if (id == swId) {
                        boolean was = swiping;
                        swId = -1; swiping = false; invalidate();
                        if (was) finishSwipe();
                    }
                } else if (a == MotionEvent.ACTION_CANCEL) {
                    swId = -1; swiping = false; invalidate();
                    delId = -1;
                    for (int i = 0; i < heldKeys.size(); i++) sendTo(heldKeys.valueAt(i), MotionEvent.ACTION_CANCEL, ev);
                    heldKeys.clear();
                }
            } catch (Exception ex) { saveProblem(ex); }
            return true;
        }
    }

    private int overlapN, slideN;      // for the diary: how often the two faults put right in version 159 would have happened
    private boolean spaceHeld;         // the thumb is on the space bar and its space is not written yet
    private Runnable spaceHold;        // opens the keyboard picker when the space bar is held

    private void finishHeldSpace() {
        if (!spaceHeld) return;
        overlapN++;
        spaceHeld = false;
        if (spaceHold != null) handler.removeCallbacks(spaceHold);
        typeSpaceTimed();
    }

    private void typeSpaceTimed() {
        long s0 = android.os.SystemClock.uptimeMillis();
        try { typeSpace(); refreshVowelRow(); } catch (Exception ex) { saveProblem(ex); }
        long sp = android.os.SystemClock.uptimeMillis() - s0;
        spaceN++; spaceSum += sp; if (sp > spaceMax) spaceMax = sp;
    }

    // ---------- gesture typing: slide over the letters of a word ----------
    private final float[] swX = new float[600], swY = new float[600];      // swY: from the bottom of the key area (so below 0), see dispatchTouchEvent
    private int swN, swId = -1;
    private boolean swiping;
    private int slipId = -1;
    private float slipX, slipY;
    private float swKeyW, swNeed = 0.75f;      // how far a slide must go (in key widths) to count as a swiped word
    private boolean swAfterDel;                // the last key was backspace: a swipe may start on the reopened word
    private String swFirst = "";
    private String swipeDone;          // the word (with its space) the last slide wrote
    private boolean sugSwipe;
    private final Paint swPaint = new Paint();
    private final Path swPath = new Path();

    private void swAdd(float x, float y) {
        if (swN > 0 && Math.hypot(x - swX[swN - 1], y - swY[swN - 1]) < dp(3)) return;
        if (swN < swX.length) { swX[swN] = x; swY[swN] = y; swN++; }
    }

    private void finishSwipe() {
        flushSugs();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || !Words.ready || letterKeys.size() < 26) return;
        float[] cx = new float[26], cy = new float[26];
        for (TextView t : letterKeys) {
            String s = t.getText().toString().toLowerCase();
            if (s.length() != 1 || s.charAt(0) < 'a' || s.charAt(0) > 'z' || !(t.getParent() instanceof View)) continue;
            View row = (View) t.getParent();
            cx[s.charAt(0) - 'a'] = row.getLeft() + t.getLeft() + t.getWidth() / 2f;
            cy[s.charAt(0) - 'a'] = row.getTop() + t.getTop() + t.getHeight() / 2f - keysBox.getHeight();
        }
        List<String> got = Swipe.decode(swX, swY, swN, cx, cy, swKeyW, 3);
        if (got.isEmpty()) return;                       // nothing fits: the first letter stays
        String w = Words.matchCase(swFirst, got.get(0));
        ic.beginBatchEdit();
        ic.deleteSurroundingText(fontOn() ? FontStyles.apply(typeStyle, swFirst).length() : 1, 0);   // the letter typed when the finger touched down
        CharSequence b = ic.getTextBeforeCursor(1, 0);
        boolean glue = b == null || b.length() == 0 || Character.isWhitespace(b.charAt(0)) || "([{\"'".indexOf(b.charAt(0)) >= 0;
        ic.commitText((glue ? "" : " ") + (fontOn() ? FontStyles.apply(typeStyle, w) : w) + " ", 1);
        ic.endBatchEdit();
        word.setLength(0);
        fixTyped = null;
        pickedSpace = true;
        swipeDone = w + " ";
        if (sugRow != null) {
            sugKeepsTyped = false;
            sugSwipe = true;
            slotEmoji[0] = slotEmoji[1] = slotEmoji[2] = false;
            String[] v = {got.size() > 2 ? Words.matchCase(swFirst, got.get(2)) : "", "", got.size() > 1 ? Words.matchCase(swFirst, got.get(1)) : ""};
            v[1] = v[2]; v[2] = v[0]; v[0] = "";
            for (int i = 0; i < 3; i++) { sugVal[i] = v[i]; sug[i].setText(v[i]); sug[i].setTypeface(Typeface.DEFAULT); }
        }
        autoShift();
    }

    /** Backspace or another choice right after a slide works on the whole word. */
    private boolean swipeWordIsThere(InputConnection ic) {
        if (swipeDone == null) return false;
        CharSequence b = ic.getTextBeforeCursor(swipeDone.length(), 0);
        return b != null && b.toString().equals(swipeDone);
    }

    private void sendTo(View k, int action, MotionEvent from) {
        MotionEvent e = MotionEvent.obtain(from.getDownTime(), from.getEventTime(), action, 1f, 1f, 0);
        try { k.dispatchTouchEvent(e); } finally { e.recycle(); }
    }

    /**
     * A thumb presses lower than the spot it aims at, so a tap meant for a letter often lands in the row below. The tap is moved UP a little
     * (the keys themselves stay the same size; the amount is set in the Bolchi app, pref `touchUp`, dp). The shift is not used in the bottom row,
     * and never moves a tap from a typing row into the word row or the Bangla / Hindi candidate row (that would pick a word by accident).
     */
    private View keyUnderThumb(float x, float y) {
        View plain = keyAt(x, y);
        learnTouch(plain, x, y);
        float lift = dp(liftDp());
        if (keysBox == null || keysBox.getChildCount() == 0) return plain;
        View lastRow = keysBox.getChildAt(keysBox.getChildCount() - 1);
        if (y >= lastRow.getTop()) return plain;                     // the bottom row (space bar and its neighbours) is hit as it is
        x -= dp(sideDp(x));                                          // version 152: each thumb's measured sideways drift (Auto only)
        View moved = keyAt(x, y);                                    // the key at the place she aimed at, sideways
        if (moved != null && moved.getParent() != sugRow && moved.getParent() != candRow) plain = moved;
        View base = plain;
        if (lift > 0) {
            View lifted = keyAt(x, y - lift);
            if (lifted != null && !(plain != null && lifted.getParent() != plain.getParent()
                    && (lifted.getParent() == sugRow || lifted.getParent() == candRow))) base = lifted;
            if (base != plain && plain != null) {
                if (!wordGuides()) {
                    // nothing typed yet to tell which row she meant: only half the lift
                    View half = keyAt(x, y - lift / 2f);
                    base = half != null && half.getParent() != sugRow && half.getParent() != candRow ? half : plain;
                    lift = lift / 2f;
                } else if (letterKeys.contains(plain) && !letterKeys.contains(base)) {
                    base = plain;               // inside a word a digit never wins over the letter under the finger (Tara, 4 Dec: "coming" came out "c9mijg")
                    lift = 0;
                }
            }
        } else {
            lift = 0;
        }
        base = noDigitInside(base, x, y - lift);
        tapX = x;
        tapY = y - lift - keysBox.getHeight();             // from the bottom: the top of the area moves when the word row comes and goes
        return betweenKeys(base, x, y - lift);
    }

    /** "hocch3", "r7nning": inside a word a tap on the very bottom edge of a number key was meant for the letter under it, when that letter goes on with a word (version 168).
     * Only after three letters that are no word yet: "a4", "t20", "class6", "team3" stay as they are. */
    private View noDigitInside(View k, float x, float y) {
        if (!(k instanceof TextView) || letterKeys.contains(k) || !wordGuides() || !autoFix || uriBox || plainField || word.length() < 3 || !(k.getParent() instanceof View)) return k;
        CharSequence t = ((TextView) k).getText();
        if (t.length() != 1 || !Character.isDigit(t.charAt(0))) return k;
        View row = (View) k.getParent();
        if (y < row.getTop() + k.getTop() + k.getHeight() * 0.8f) return k;
        String had = word.toString().toLowerCase(java.util.Locale.ROOT);
        if (Words.known(had) || Words.isDesi(had)) return k;
        View under = keyAt(x, row.getTop() + k.getBottom() + k.getHeight() * 0.3f);
        if (under == null || !letterKeys.contains(under)) return k;
        return Words.anyWordStarts(had + ((TextView) under).getText().toString().toLowerCase(java.util.Locale.ROOT)) ? under : k;
    }

    // ---------- version 168: where the finger landed for every letter of the word being typed, to read the word she meant when a letter beside the right one was hit ----------
    private float tapX = Float.NaN, tapY;                       // the last tap, with the measured drift taken off
    private final float[] tapsX = new float[24], tapsY = new float[24];
    private final char[] tapsC = new char[24];

    /** The letter that has just been added to the word was this tap. */
    private void keepTap() {
        int i = word.length() - 1;
        if (i < 0 || i >= tapsC.length) return;
        tapsC[i] = Float.isNaN(tapX) ? 0 : word.charAt(i);
        tapsX[i] = tapX;
        tapsY[i] = tapY;
        tapX = Float.NaN;
    }

    /** The word the taps meant ("tymi" with the y hit at its edge: "tumi"), or null. */
    private String tapWord(String w) {
        int n = w.length();
        final boolean desi = desiRecent > 0;
        double odd = n < 2 || n > 16 ? 0 : Words.odd(w, desi);
        if (odd == 0 || undoneOnce.contains(w.toLowerCase(java.util.Locale.ROOT)) || letterKeys.size() < 26 || Character.isUpperCase(w.charAt(0)) && !wordAutoCap || !w.substring(1).equals(w.substring(1).toLowerCase(java.util.Locale.ROOT))) return null;
        List<Taps.Tap> taps = new ArrayList<>();
        int known = 0;
        for (int i = 0; i < n; i++) {
            Taps.Tap t = null;
            if (tapsC[i] == w.charAt(i)) {
                char c = Character.toLowerCase(w.charAt(i));
                double own = 0;
                char[] o = new char[26];
                double[] l = new double[26];
                int m = 0;
                for (TextView k : letterKeys) {
                    if (!(k.getParent() instanceof View) || ((View) k.getParent()).getParent() != keysBox || k.getText().length() != 1) continue;
                    char x = Character.toLowerCase(k.getText().charAt(0));
                    if (x < 'a' || x > 'z' || m >= 26) continue;
                    double far = -Math.log(Math.max(1e-9, closeness(k, tapsX[i], tapsY[i] + keysBox.getHeight())));
                    if (x == c) own = far; else if (far < 9) { o[m] = x; l[m++] = far; }
                }
                char[] o2 = new char[m];
                double[] l2 = new double[m];
                int q = 0;
                for (int k = 0; k < m; k++) if (own - l[k] > -4.2) { o2[q] = o[k]; l2[q++] = Math.min(0.3, own - l[k]); }
                t = new Taps.Tap(c, java.util.Arrays.copyOf(o2, q), java.util.Arrays.copyOf(l2, q));
                known++;
            }
            taps.add(t);
        }
        if (known < n - 1) return null;
        String r = Taps.read(w.toLowerCase(java.util.Locale.ROOT), taps, new Taps.Lexicon() { @Override public double rare(String x) { return Words.rare(x, desi); } }, odd > 90 ? n == 2 ? TAP_NEED + 1.5 : TAP_NEED : TAP_RARE - odd, TAP_LEAD);
        if (r == null) return null;
        String whole = Words.knownSlip(r) || !Words.isDesi(r) ? Words.fix(r, true) : null;        // "cant" is written "can't", "monday" with its capital
        return Words.matchCase(w, whole != null && whole.replace("'", "").equalsIgnoreCase(r) ? whole : r);
    }
    private static final double TAP_NEED = -11, TAP_LEAD = 0.7, TAP_RARE = 2.5;     // tried on 900 real spellings, 900 rare English words and 589 words of chat, with her own drift

    /**
     * Version 152: sideways drift of each thumb (left half / right half of the keys), measured like the up / down one. Used only in Auto,
     * after 200 taps on that side, when it is 1.5 dp or more, and at most 6 dp. Returns how far (dp) taps land to the RIGHT of the key's middle.
     */
    private float sideDp(float x) {
        if (prefs().getInt("touchUp", -1) != -1 || keysBox == null) return 0f;
        boolean left = x < keysBox.getWidth() / 2f;
        int n = left ? touchNXL : touchNXR;
        Taps.Drift d = left ? driftL : driftR;
        float b = d.n >= 200 && !letterKeys.isEmpty() ? (float) d.off() * keyPitch() : Math.max(-6f, Math.min(6f, left ? touchBiasXL : touchBiasXR));       // until the new measure (version 168) knows enough: the old one
        if (n < 200 || Math.abs(b) < 1.5f) return 0f;
        return Math.max(-12f, Math.min(12f, b));
    }

    private Taps.Drift driftL = new Taps.Drift(), driftR = new Taps.Drift();

    /** The width of one letter key with its gap, in dp. */
    private float keyPitch() { return (keysBox == null ? 0 : keysBox.getWidth()) / 10f / getResources().getDisplayMetrics().density; }

    /** True when a word is being typed on the English letter keys, so the letters typed so far can tell which key a doubtful tap meant. */
    private boolean wordGuides() {
        return layout == 0 && page == PAGE_ABC && wordsOn() && !emoSearch && Words.ready && word.length() > 0;
    }

    /**
     * Version 151 (Tara, 16 Dec: "always it comes wrong letter even if I try pressing the correct one"): the key under the finger wins.
     * Versions 148-150 let the word overrule it in a quarter of every key's width, which on a PC test changed about 1 in 70 CORRECT taps into the
     * neighbour. Now another letter is taken only when (1) the letter under the finger makes no word with the letters before it, (2) the other
     * letter does, and (3) the tap is almost as close to the other key as to its own (scored by distance from each key's middle).
     */
    private View betweenKeys(View k, float x, float y) {
        try {
            if (k == null || !letterKeys.contains(k) || !wordGuides() || !(k.getParent() instanceof View)) return k;
            String w = word.toString().toLowerCase(java.util.Locale.ROOT);
            String kl = ((TextView) k).getText().toString().toLowerCase(java.util.Locale.ROOT);
            if (kl.length() != 1 || Words.anyWordStarts(w + kl)) return k;      // the usual case: one quick lookup and the key stands
            View best = k;
            double bestScore = closeness(k, x, y) * 0.3;                         // her key still counts, a little less because it makes no word
            for (TextView o : letterKeys) {
                if (o == k || !(o.getParent() instanceof View) || ((View) o.getParent()).getParent() != keysBox) continue;
                View row = (View) o.getParent();
                float cx = row.getLeft() + o.getLeft() + o.getWidth() / 2f, cy = row.getTop() + o.getTop() + o.getHeight() / 2f;
                if (Math.abs(cx - x) > o.getWidth() * 1.5f || Math.abs(cy - y) > o.getHeight() * 1.5f) continue;
                double sc = closeness(o, x, y);
                if (sc <= bestScore) continue;
                String ol = o.getText().toString().toLowerCase(java.util.Locale.ROOT);
                if (ol.length() == 1 && Words.anyWordStarts(w + ol)) { best = o; bestScore = sc; }
            }
            return best;
        } catch (Throwable t) { return k; }
    }

    /** How well a tap fits a key: 1 at its middle, falling off with distance (about a third of the key's width / height counts as one step). */
    private double closeness(View k, float x, float y) {
        View row = (View) k.getParent();
        float cx = row.getLeft() + k.getLeft() + k.getWidth() / 2f, cy = row.getTop() + k.getTop() + k.getHeight() / 2f;
        double dx = (x - cx) / Math.max(1f, k.getWidth() * 0.32f), dy = (y - cy) / Math.max(1f, k.getHeight() * 0.30f);
        return Math.exp(-0.5 * (dx * dx + dy * dy));
    }

    /**
     * How far (dp) taps are moved up: a fixed amount she chose in the Bolchi app, or (default, -1) what the keyboard has measured:
     * where her taps land inside a letter key, on average, from the middle of the key. Until 30 taps are known it uses 5 dp.
     */
    private float liftDp() {
        int set = prefs().getInt("touchUp", -1);
        if (set >= 0) return set;
        if (touchN < 30) return 5f;
        return Math.max(0f, Math.min(14f, touchBias));
    }

    private float touchBias;        // dp: + = taps land BELOW the middle of the key, - = above (running average, kept in prefs)
    private int touchN;
    private boolean touchLoaded;

    /** Measures where a tap lands inside the letter key it hit (the position inside a key repeats every row, so this works even when some taps hit a neighbour). */
    private void learnTouch(View k, float x, float y) {
        if (!touchLoaded) {
            touchLoaded = true;
            SharedPreferences p = prefs();
            touchBias = p.getFloat("touchBias", 0f);
            touchN = p.getInt("touchN", 0);
            touchBiasXL = p.getFloat("touchBiasXL", 0f);
            touchBiasXR = p.getFloat("touchBiasXR", 0f);
            touchNXL = p.getInt("touchNXL", 0);
            touchNXR = p.getInt("touchNXR", 0);
            String[] d = p.getString("tapDrift", "").split("\\|");
            if (d.length == 2) { driftL = Taps.Drift.read(d[0]); driftR = Taps.Drift.read(d[1]); }
        }
        if (k == null || !(k instanceof TextView) || !letterKeys.contains(k) || !(k.getParent() instanceof View)) return;
        View row = (View) k.getParent();
        float dens = getResources().getDisplayMetrics().density;
        float centre = row.getTop() + k.getTop() + k.getHeight() / 2f;
        float dy = (y - centre) / dens;
        dy = Math.max(-25f, Math.min(25f, dy));
        touchN++;
        touchBias += (dy - touchBias) / Math.min(touchN, 150);
        float cx = row.getLeft() + k.getLeft() + k.getWidth() / 2f;
        float dx = Math.max(-20f, Math.min(20f, (x - cx) / dens));
        if (keysBox != null && cx < keysBox.getWidth() / 2f) { touchNXL++; touchBiasXL += (dx - touchBiasXL) / Math.min(touchNXL, 300); }
        else { touchNXR++; touchBiasXR += (dx - touchBiasXR) / Math.min(touchNXR, 300); }
        if (keysBox != null && keyPitch() > 10) (cx < keysBox.getWidth() / 2f ? driftL : driftR).add((x - cx) / dens / keyPitch());
        if (touchN % 15 == 0) prefs().edit().putString("tapDrift", driftL + "|" + driftR).putFloat("touchBias", touchBias).putInt("touchN", touchN)
                .putFloat("touchBiasXL", touchBiasXL).putFloat("touchBiasXR", touchBiasXR)
                .putInt("touchNXL", touchNXL).putInt("touchNXR", touchNXR).apply();
    }
    private float touchBiasXL, touchBiasXR;     // dp: + = this thumb's taps land RIGHT of the key's middle
    private int touchNXL, touchNXR;

    // ---------- version 152: a diary of wrong letters she fixed herself (letter, backspace, a different neighbour letter) ----------
    private TextView slipKey;          // the last letter key typed
    private long slipAt;
    private TextView slipFrom;         // the letter just taken back with backspace
    private long slipFromAt;
    private int slipLetters, slipCount, slipUp, slipDown, slipLeft, slipRight;
    private String slipLast = "";
    private boolean slipLoaded;

    private void slipLoad() {
        if (slipLoaded) return;
        slipLoaded = true;
        String s = prefs().getString("slipStats", "");
        String[] a = s.split("\t");
        try {
            if (a.length >= 6) {
                slipLetters = Integer.parseInt(a[0]); slipCount = Integer.parseInt(a[1]);
                slipUp = Integer.parseInt(a[2]); slipDown = Integer.parseInt(a[3]);
                slipLeft = Integer.parseInt(a[4]); slipRight = Integer.parseInt(a[5]);
            }
            if (a.length >= 7) slipLast = a[6];
        } catch (NumberFormatException ignored) { /* start afresh */ }
    }

    /** A letter key was typed: if the letter before it was just deleted and was a NEIGHBOUR key, that was a wrong letter she put right. */
    private void slipLetterTyped(TextView k) {
        try {
            slipLoad();
            long now = System.currentTimeMillis();
            slipLetters++;
            if (slipFrom != null && now - slipFromAt < 3000 && slipFrom != k
                    && slipFrom.getParent() instanceof View && k.getParent() instanceof View) {
                View rf = (View) slipFrom.getParent(), rk = (View) k.getParent();
                float fx = rf.getLeft() + slipFrom.getLeft() + slipFrom.getWidth() / 2f, fy = rf.getTop() + slipFrom.getTop() + slipFrom.getHeight() / 2f;
                float kx = rk.getLeft() + k.getLeft() + k.getWidth() / 2f, ky = rk.getTop() + k.getTop() + k.getHeight() / 2f;
                float dx = (kx - fx) / Math.max(1, k.getWidth()), dy = (ky - fy) / Math.max(1, k.getHeight());
                if (Math.abs(dx) <= 1.6f && Math.abs(dy) <= 1.2f) {         // a neighbour key: a finger slip, not a change of spelling
                    slipCount++;
                    if (dy < -0.5f) slipUp++; else if (dy > 0.5f) slipDown++;
                    if (dx < -0.5f) slipLeft++; else if (dx > 0.5f) slipRight++;
                    String pair = slipFrom.getText() + "\u2192" + k.getText();
                    slipLast = (pair + " " + slipLast).trim();
                    if (slipLast.length() > 60) slipLast = slipLast.substring(0, slipLast.lastIndexOf(' ', 60) > 0 ? slipLast.lastIndexOf(' ', 60) : 60);
                }
            }
            slipFrom = null;
            slipKey = k;
            slipAt = now;
            if (slipLetters % 40 == 0) slipSave();
        } catch (Throwable ignored) { /* a help only */ }
    }

    /** Backspace: the letter typed just before may have been a wrong one. A second backspace in a row is a change of mind, not a slip. */
    private void slipDeleted() {
        long now = System.currentTimeMillis();
        if (slipKey != null && now - slipAt < 2500) { slipFrom = slipKey; slipFromAt = now; }
        else slipFrom = null;
        slipKey = null;
    }

    private void slipSave() {
        if (!slipLoaded) return;
        prefs().edit().putString("slipStats", slipLetters + "\t" + slipCount + "\t" + slipUp + "\t" + slipDown + "\t" + slipLeft + "\t" + slipRight
                + "\t" + slipLast.replace('\t', ' ')).apply();
    }

    /** The key under the finger, or the closest one when the finger lands just beside a key. */
    private View keyAt(float x, float y) {
        View best = null;
        float bestD = dp(34) * (float) dp(34);
        for (int i = keyViews.size() - 1; i >= 0; i--) {
            View v = keyViews.get(i);
            if (!(v.getParent() instanceof View)) { keyViews.remove(i); continue; }
            View row = (View) v.getParent();
            if (row.getParent() != keysBox) continue;
            float l = row.getLeft() + v.getLeft(), t = row.getTop() + v.getTop();
            float dx = Math.max(0, Math.max(l - x, x - (l + v.getWidth())));
            float dy = Math.max(0, Math.max(t - y, y - (t + v.getHeight())));
            float d = dx * dx + dy * dy;
            if (d < bestD) { bestD = d; best = v; if (d == 0) break; }
        }
        return best;
    }


    private int cBg, cKey, cFn, cInk, cMuted, cAcc, cOnAcc;

    private LinearLayout keysBox;
    private TextView mic;
    private TextView spaceKey;
    private TextView shiftKey;
    private final List<TextView> chips = new ArrayList<>();
    private final List<TextView> letterKeys = new ArrayList<>();
    private String spaceText = null;

    private final Runnable nextRound = new Runnable() {
        @Override public void run() { if (listening) beginRound(); }
    };
    private final Runnable repeatDelete = new Runnable() {
        @Override public void run() { deleteOne(); handler.postDelayed(this, 55); }
    };
    private final Runnable clearSpace = new Runnable() {
        @Override public void run() { spaceText = null; paintSpace(); }
    };

    // ---------- helpers ----------
    private int dp(float v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable box(int fill, float radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(fill);
        g.setCornerRadius(dp(radiusDp));
        return g;
    }

    private SharedPreferences prefs() {
        return getSharedPreferences("bolchi", Context.MODE_PRIVATE);
    }

    private SharedPreferences usagePrefs() {
        return getSharedPreferences("bolchi_usage", Context.MODE_PRIVATE);
    }

    private void tick(View v) {
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
    }

    private void loadColors() {
        cBg = Themes.color(theme, Themes.BG);
        cKey = Themes.color(theme, Themes.KEY);
        cFn = Themes.color(theme, Themes.FN);
        cInk = Themes.color(theme, Themes.INK);
        cMuted = Themes.color(theme, Themes.MUTED);
        cAcc = Themes.color(theme, Themes.ACCENT);
        cOnAcc = Themes.onAccent(theme);
        keyFill = cKey;
    }
    private int keyFill;      // the colour the next letter / number keys are made in

    /** Key face drawn inset, so the touch area covers the gaps between keys too. */
    private Drawable keyFace(int fill) {
        return new InsetDrawable(box(fill, 7), dp(GAP), dp(2), dp(GAP), dp(2));
    }

    /** Changes a key's colour without rebuilding its background. */
    private void face(View v, int fill) {
        Object g = v.getTag();
        if (g instanceof GradientDrawable) ((GradientDrawable) g).setColor(fill);
        else v.setBackground(keyFace(fill));
    }

    private TextView makeKey(String label, float weight, int fill, int textColor, float textSp) {
        TextView t = new TextView(this);
        t.setText(label);
        t.setTextColor(textColor);
        t.setTextSize(textSp);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setIncludeFontPadding(false);
        GradientDrawable g = box(fill, 7);
        t.setTag(g);
        keyViews.add(t);
        t.setBackground(new InsetDrawable(g, dp(GAP), dp(2), dp(GAP), dp(2)));
        t.setLayoutParams(new LinearLayout.LayoutParams(0, dp(KEY_H + 4), weight));
        return t;
    }

    /** Pressed colour: a little darker (or lighter on dark themes) than the key. */
    private int pressedOf(int fill) {
        int r = (fill >> 16) & 0xFF, g = (fill >> 8) & 0xFF, b = fill & 0xFF;
        boolean dark = (0.299 * r + 0.587 * g + 0.114 * b) < 100;
        float f = dark ? 1.6f : 0.85f;
        int add = dark ? 30 : 0;
        return Color.rgb(Math.min(255, (int) (r * f) + add), Math.min(255, (int) (g * f) + add), Math.min(255, (int) (b * f) + add));
    }

    /** Runs the action the instant the finger touches the key, with a press highlight. */
    private void onPress(final TextView t, final int fill, final Runnable action) {
        t.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    lastKeyAt = android.os.SystemClock.uptimeMillis();
                    // the key lights up and buzzes FIRST, then the letter goes in (Tara, 4 Dec: "keys pressing seems slow")
                    face(v, pressedOf(fill));
                    tick(v);
                    long t0 = android.os.SystemClock.uptimeMillis();
                    try {
                        if (!letterKeys.contains(v)) flushSugs();      // a space, mark, Enter... reads the word row: bring it up to date first
                        action.run();
                    } catch (Throwable ex) { saveProblem(ex); }
                    noteSpeed(t0 - e.getEventTime(), android.os.SystemClock.uptimeMillis() - t0);
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    face(v, fill);
                    if (v == shiftKey) updateShift();
                }
                return true;
            }
        });
    }

    private View spacer(float weight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(0, dp(1), weight));
        return v;
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setBaselineAligned(false);   // keep every key level, whatever its text size
        r.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return r;
    }

    // ---------- layout ----------
    @Override
    public View onCreateInputView() {
        SharedPreferences p = prefs();
        mode = p.getInt("mode", MODE_BN);
        if (mode < 0 || mode > 2) mode = MODE_BN;
        layout = p.getInt("layout", 0);
        if (layout < 0 || layout > 4) layout = 0;
        if (!p.getBoolean("scriptReset132", false)) {          // once: a second tap on the Hindi tab had switched Speak to Devanagari letters by accident
            p.edit().putBoolean("bnScript", false).putBoolean("hiScript", false).putBoolean("scriptReset132", true).apply();
        }
        voiceScript[0] = p.getBoolean("bnScript", false);
        voiceScript[1] = p.getBoolean("hiScript", false);
        autoFix = p.getBoolean("autoFix", true);
        if (!p.getBoolean("autoOn82", false)) {          // once: the switch sat beside the word row and a stray tap could turn auto-correct off for good
            autoFix = true;
            p.edit().putBoolean("autoFix", true).putBoolean("autoOn82", true).apply();
        }
        aiTidy = p.getBoolean("aiFix", true);
        if (!p.getBoolean("aiFixOn160", false)) {        // once: a long press on Speak turns the correction off for good, without a trace; she asked for it to come by itself (30 Dec)
            aiTidy = true;
            p.edit().putBoolean("aiFix", true).putBoolean("aiFixOn160", true).apply();
        }
        theme = p.getInt("theme", 0);
        // find the theme she picked by its name, so removing the dark themes does not change it
        String tn = p.getString("themeName", null);
        if (tn == null && theme >= 0 && theme < Themes.OLD.length) tn = Themes.OLD[theme];
        int at = tn == null ? -1 : Themes.indexOf(tn);
        theme = at >= 0 ? at : tn != null && Themes.indexOf("Mint") >= 0 ? Themes.indexOf("Mint") : 0;      // a theme that was taken out again: a light one, not black
        loadColors();

        // only a see-through theme needs a see-through keyboard window (else the app behind never shows). Version 95-157 made the window
        // see-through for EVERY theme, so the phone had to blend the keyboard with the app on every screen update; a solid theme now gets
        // the window's own solid background back (version 158, Tara: "very slow, every key press")
        try {
            if (getWindow() != null && getWindow().getWindow() != null) {
                android.view.Window w = getWindow().getWindow();
                if (!winBgSaved) { winBgSaved = true; winBg = w.getDecorView().getBackground(); }
                if (Themes.glass(theme)) { w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)); winLook = "see-through (see-through colour)"; }
                else if (winBg != null) { w.setBackgroundDrawable(winBg); winLook = winBg.getOpacity() == android.graphics.PixelFormat.OPAQUE ? "solid" : "phone's own (not solid)"; }
                else winLook = "unchanged (no window colour to put back)";
                watchFrames(w);
            }
        } catch (Exception ignored) { }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(cBg);
        root.setPadding(0, 0, 0, dp(6));

        smsRow = new LinearLayout(this);
        smsRow.setOrientation(LinearLayout.HORIZONTAL);
        smsRow.setPadding(dp(3), dp(4), dp(3), 0);
        smsRow.setVisibility(View.GONE);
        root.addView(smsRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        gifScroll = new HorizontalScrollView(this);
        gifScroll.setHorizontalScrollBarEnabled(false);
        gifScroll.setPadding(dp(3), 0, dp(3), 0);
        gifScroll.setVisibility(View.GONE);
        gifBox = new LinearLayout(this);
        gifBox.setOrientation(LinearLayout.HORIZONTAL);
        gifScroll.addView(gifBox, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(gifScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        contactScroll = new HorizontalScrollView(this);
        contactScroll.setHorizontalScrollBarEnabled(false);
        contactScroll.setPadding(dp(3), 0, dp(3), 0);
        contactScroll.setVisibility(View.GONE);
        contactBox = new LinearLayout(this);
        contactBox.setOrientation(LinearLayout.HORIZONTAL);
        contactScroll.addView(contactBox, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        root.addView(contactScroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        otpRow = new LinearLayout(this);
        otpRow.setOrientation(LinearLayout.HORIZONTAL);
        otpRow.setGravity(Gravity.CENTER_VERTICAL);
        otpRow.setPadding(dp(3), dp(4), dp(3), 0);
        otpRow.setVisibility(View.GONE);
        root.addView(otpRow, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        keysBox = new KeyArea(this);
        keysBox.setOrientation(LinearLayout.VERTICAL);
        keysBox.setPadding(dp(3), dp(4), dp(3), 0);
        root.addView(keysBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // bottom bar: palette, language chips, speak
        LinearLayout bar = row();
        ((LinearLayout.LayoutParams) bar.getLayoutParams()).setMargins(dp(3), dp(4), dp(3), 0);
        TextView pal = new TextView(this);
        pal.setText("🎨");
        pal.setTextSize(17);
        pal.setGravity(Gravity.CENTER);
        pal.setBackground(box(cFn, 20));
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(dp(46), dp(40));
        plp.setMargins(dp(GAP), 0, dp(GAP), 0);
        pal.setLayoutParams(plp);
        pal.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                tick(v);
                if (listening) stopListening(null);
                page = page == PAGE_THEMES ? PAGE_ABC : PAGE_THEMES;     // tap: all colours as squares
                buildKeysSoon();
            }
        });
        pal.setOnLongClickListener(new View.OnLongClickListener() {      // hold: the next colour
            @Override public boolean onLongClick(View v) { tick(v); nextTheme(); return true; }
        });
        bar.addView(pal);

        convBtn = new TextView(this);
        convBtn.setText("\u21C4");
        convBtn.setTextSize(19);
        convBtn.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(dp(46), dp(40));
        clp.setMargins(dp(GAP), 0, dp(GAP), 0);
        convBtn.setLayoutParams(clp);
        convBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                tick(v);
                if (listening) stopListening(null);
                page = page == PAGE_CONVERT ? PAGE_ABC : PAGE_CONVERT;
                convResult = null;
                buildKeysSoon();
            }
        });
        // hold the converter button: straight to "Fix my grammar"
        convBtn.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                tick(v);
                if (listening) stopListening(null);
                convOption = 4;
                page = PAGE_CONVERT;
                convResult = null;
                buildKeysSoon();
                return true;
            }
        });
        bar.addView(convBtn);

        chips.clear();
        for (int i = 0; i < 3; i++) {
            final int m = i;
            TextView c = new TextView(this);
            c.setText(MODE_LABEL[i]);
            c.setTextSize(14);
            c.setGravity(Gravity.CENTER);
            c.setSingleLine(true);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(40), 1f);
            lp.setMargins(dp(GAP), 0, dp(GAP), 0);
            c.setLayoutParams(lp);
            c.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tick(v);
                    if (m == mode && m != MODE_EN) toggleVoiceScript();
                    else if (m == mode) fixMessageTap();          // English tapped again: fix the message (spelling in English sentences + the end mark)
                    else {
                        setMode(m);
                        if (m != MODE_EN) flashSpace(m == MODE_BN ? (voiceScript[0] ? "Speak writes \u09ac\u09be\u0982\u09b2\u09be letters. Tap again for Banglish" : "Speak writes Banglish. Tap Bangla again for \u09ac\u09be\u0982\u09b2\u09be letters")
                                : (voiceScript[1] ? "Speak writes \u0939\u093f\u0902\u0926\u0940 letters. Tap again for Hinglish" : "Speak writes Hinglish. Tap Hindi again for \u0939\u093f\u0902\u0926\u0940 letters"));
                    }
                }
            });
            chips.add(c);
            bar.addView(c);
        }
        mic = new TextView(this);
        mic.setTextSize(15);
        mic.setTypeface(Typeface.DEFAULT_BOLD);
        mic.setGravity(Gravity.CENTER);
        mic.setSingleLine(true);
        LinearLayout.LayoutParams mlp = new LinearLayout.LayoutParams(0, dp(40), 1.4f);
        mlp.setMargins(dp(GAP), 0, dp(GAP), 0);
        mic.setLayoutParams(mlp);
        mic.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                tick(v);
                if (listening) stopListening(null); else startListening();
            }
        });
        mic.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                tick(v);
                aiTidy = !aiTidy;
                prefs().edit().putBoolean("aiFix", aiTidy).apply();
                flashSpace(aiTidy ? "Correction ON (hold Speak to turn off)" : "Correction OFF (hold Speak to turn on)");
                return true;
            }
        });
        bar.addView(mic);
        root.addView(bar);

        paintChips();
        paintMic();
        buildKeys();
        return root;
    }

    /** Rebuild after the current touch finishes (never remove a view while it is being touched). */
    private void buildKeysSoon() {
        handler.post(new Runnable() { @Override public void run() {
            try { buildKeys(); } catch (Exception ex) { saveProblem(ex); }
        } });
    }

    /** Saves what went wrong so the Bolchi app can show it. */
    void saveProblem(Throwable t) {
        try {
            StringWriter w = new StringWriter();
            t.printStackTrace(new PrintWriter(w));
            String txt = "Bolchi " + BuildConfigInfo.version(this) + "\n" + w.toString();
            if (txt.length() > 6000) txt = txt.substring(0, 6000);
            prefs().edit().putString("problem", txt).putLong("problemAt", System.currentTimeMillis()).commit();
            String first = String.valueOf(t);
            StackTraceElement[] st = t.getStackTrace();
            for (StackTraceElement e : st) if (e.getClassName().startsWith("com.tara.bolchi")) { first += " at " + e.getMethodName() + ":" + e.getLineNumber(); break; }
            noteEvent("error caught: " + (first.length() > 160 ? first.substring(0, 160) : first));
            flushNotes(true);          // written at once: after an uncaught error the keyboard is about to close
        } catch (Throwable ignored) { /* nothing more we can do */ }
    }

    // ---------- a short diary for the Bolchi app screen: when the keyboard started, was hidden, caught an error, and why Android stopped it ----------
    private final java.util.ArrayList<String> events = new java.util.ArrayList<>();
    private boolean eventsLoaded;
    private boolean notesDirty;
    private long notesWrittenAt;

    private synchronized void noteEvent(String what) {
        if (!eventsLoaded) {
            eventsLoaded = true;
            for (String l : prefs().getString("kbEvents", "").split("\n")) if (!l.isEmpty()) events.add(l);
        }
        events.add(new java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.ENGLISH).format(new java.util.Date()) + " " + what);
        while (events.size() > 16) events.remove(0);
        notesDirty = true;
    }

    /** Small notes (diary, next-word note, learned words) are written at most every 5 s, and when the box closes: every write rewrites the whole settings file. */
    private void maybeFlushNotes() {
        if (System.currentTimeMillis() - notesWrittenAt > 5000) flushNotes();
        else notesDirty = true;
    }

    private void flushNotes() { flushNotes(false); }

    private synchronized void flushNotes(boolean now) {
        try {
            if (!notesDirty && pendingNextWhy == null && pendingLearnLog == null) return;
            SharedPreferences.Editor ed = prefs().edit();
            if (eventsLoaded) {
                StringBuilder b = new StringBuilder();
                for (String l : events) { if (b.length() > 0) b.append('\n'); b.append(l); }
                ed.putString("kbEvents", b.toString());
            }
            if (pendingNextWhy != null) ed.putString("nextWhy", pendingNextWhy + " | memory: " + Words.memoryStats());
            if (pendingLearnLog != null) ed.putString("learnLog", pendingLearnLog);
            if (now) ed.commit(); else ed.apply();
            pendingNextWhy = null;
            pendingLearnLog = null;
            notesDirty = false;
            notesWrittenAt = System.currentTimeMillis();
        } catch (Throwable ignored) { /* a help only */ }
    }
    private String pendingNextWhy, pendingLearnLog;

    /** Android 11+: why the keyboard's last runs ended (crash, low memory, killed...). Written once per new ending into the diary. */
    private void noteExitReasons() {
        if (Build.VERSION.SDK_INT < 30) return;
        try {
            android.app.ActivityManager am = (android.app.ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
            if (am == null) return;
            long seen = prefs().getLong("exitSeen", 0), newest = seen;
            java.util.List<android.app.ApplicationExitInfo> list = am.getHistoricalProcessExitReasons(getPackageName(), 0, 5);
            for (int i = list.size() - 1; i >= 0; i--) {
                android.app.ApplicationExitInfo x = list.get(i);
                if (x.getTimestamp() <= seen) continue;
                newest = Math.max(newest, x.getTimestamp());
                String why;
                switch (x.getReason()) {
                    case android.app.ApplicationExitInfo.REASON_CRASH: why = "CRASH (Java)"; break;
                    case android.app.ApplicationExitInfo.REASON_CRASH_NATIVE: why = "CRASH (native)"; break;
                    case android.app.ApplicationExitInfo.REASON_ANR: why = "NOT RESPONDING"; break;
                    case android.app.ApplicationExitInfo.REASON_LOW_MEMORY: why = "LOW MEMORY"; break;
                    case android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE: why = "too much battery / CPU"; break;
                    case android.app.ApplicationExitInfo.REASON_SIGNALED: why = "killed by the phone (signal " + x.getStatus() + ")"; break;
                    case android.app.ApplicationExitInfo.REASON_USER_REQUESTED: why = "stopped (force stop / update)"; break;
                    case android.app.ApplicationExitInfo.REASON_PACKAGE_UPDATED: why = "app updated"; break;
                    case android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED: why = "a helper died"; break;
                    case android.app.ApplicationExitInfo.REASON_OTHER: why = "other"; break;
                    default: why = "reason " + x.getReason();
                }
                String d = x.getDescription();
                String when = new java.text.SimpleDateFormat("dd MMM HH:mm:ss", java.util.Locale.ENGLISH).format(new java.util.Date(x.getTimestamp()));
                noteEvent("STOPPED at " + when + ": " + why + (d == null || d.isEmpty() ? "" : " - " + (d.length() > 120 ? d.substring(0, 120) : d))
                        + ", memory " + (x.getPss() / 1024) + " MB");
            }
            if (newest > seen) prefs().edit().putLong("exitSeen", newest).apply();
        } catch (Throwable ignored) { /* a help only */ }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        try {
            final ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            clipWatch = new ClipboardManager.OnPrimaryClipChangedListener() {
                @Override public void onPrimaryClipChanged() { try { if (!(isInputViewShown() && (privateBox || noFix))) noteClip(cm); } catch (Throwable t) { /* clipboard not readable just now */ } }
            };
            if (cm != null) cm.addPrimaryClipChangedListener(clipWatch);
        } catch (Throwable t) { /* no clipboard list on this phone */ }
        final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override public void uncaughtException(Thread th, Throwable ex) {
                saveProblem(ex);
                if (prev != null) prev.uncaughtException(th, ex);
            }
        });
        for (String w : prefs().getString("ownWords", "").split(" ")) Words.addOwn(w);
        noteEvent("keyboard started");
        noteExitReasons();
        flushNotes();
        // her word memory lives in its own small settings file: in the main file every little note rewrote ~300 KB on each word (slow typing)
        String usage = usagePrefs().getString("usage", null);
        if (usage == null) {
            usage = prefs().getString("usage", "");
            usagePrefs().edit().putString("usage", usage).apply();
            prefs().edit().remove("usage").apply();
        }
        Words.importUsage(usage);
        if (!prefs().contains("keptWords")) {                      // first run of this version: the words she already kept stay kept
            for (String w : prefs().getString("ownWords", "").split(" ")) Words.addKept(w);
            prefs().edit().putString("keptWords", Words.keptAsText()).apply();
        } else {
            for (String w : prefs().getString("keptWords", "").split(" ")) Words.addKept(w);
        }
        smsWatch = new SharedPreferences.OnSharedPreferenceChangeListener() {
            @Override public void onSharedPreferenceChanged(SharedPreferences sp, String key) {
                if ("smsCode".equals(key)) handler.post(new Runnable() { @Override public void run() {
                    showSmsCode(isInputViewShown());
                } });
            }
        };
        prefs().registerOnSharedPreferenceChangeListener(smsWatch);
        // the translator on the phone: fetch the missing languages by itself on Wi-Fi (at most every 12 hours), so she never has to remember the button
        if (System.currentTimeMillis() - prefs().getLong("offlineTry", 0) > 12 * 3600 * 1000L) {
            prefs().edit().putLong("offlineTry", System.currentTimeMillis()).apply();
            new Thread(new Runnable() { @Override public void run() { Offline.autoDownload(); } }).start();
        }
        if (!Words.ready || !mendReady || !SpokenEnglish.ready()) new Thread(new Runnable() { @Override public void run() {
            if (!mendReady) try { mend.load(usagePrefs().getString("mend", "")); mendReady = true; } catch (Throwable t) { saveProblem(t); }
            if (!Words.ready) loadTypingWords();
            try { if (!SpokenEnglish.ready()) SpokenEnglish.load(getAssets().open("spoken.txt")); } catch (Throwable t) { saveProblem(t); }     // English words inside Bengali speech (the biggest file: after what typing needs)
        } }).start();
    }

    private void loadTypingWords() {
            try { if (!Words.banglishReady()) Words.loadBanglish(getAssets().open("banglish.txt")); } catch (Throwable t) { saveProblem(t); }     // before the word list: no Banglish word is ever changed for want of it
            try { Words.load(getAssets().open("words.txt")); } catch (Throwable t) { saveProblem(t); }
            try {
                // once: forget the typos that older versions had saved as "her words" (they blocked auto-correct for good)
                if (!prefs().getBoolean("keptCleaned81", false)) {
                    Words.cleanKept();
                    prefs().edit().putString("keptWords", Words.keptAsText()).putString("ownWords", Words.ownAsText())
                            .putBoolean("keptCleaned81", true).apply();
                    usagePrefs().edit().putString("usage", Words.exportUsage()).apply();
                }
            } catch (Throwable t) { saveProblem(t); }
            try { EmojiHints.load(getAssets().open("emoji.txt")); } catch (Throwable t) { saveProblem(t); }
            try { if (!Meaning.ready()) Meaning.load(getAssets().open("meanings.txt")); } catch (Throwable t) { saveProblem(t); }
    }

    private void buildKeys() {
        hideGifs();
        keysBox.removeAllViews();
        keyViews.clear();
        directTouch = page != PAGE_EMOJI && page != PAGE_CONVERT && page != PAGE_THEMES;
        letterKeys.clear();
        shiftKey = null;
        spaceKey = null;
        sugRow = null;
        float keyW = getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density / 10f;
        letterDp = Math.max(22f, Math.min(26f, keyW * 0.6f));
        if (convBtn != null) {
            boolean on = page == PAGE_CONVERT;
            convBtn.setBackground(box(on ? cInk : cFn, 20));
            convBtn.setTextColor(on ? cKey : cInk);
        }
        if (page != PAGE_ABC && emoSearch) emoSearch = false;
        if (page == PAGE_EMOJI) { buildEmoji(); return; }
        if (page == PAGE_CONVERT) { buildConverter(); return; }
        if (page == PAGE_THEMES) { buildThemes(); return; }

        candRow = null;
        if (page == PAGE_ABC && layout >= 3) { buildScriptKeys(); return; }
        String[] rows = page == PAGE_ABC ? LETTERS : page == PAGE_SYM1 ? SYM1 : SYM2;

        if (page == PAGE_ABC && (layout == 1 || layout == 2)) {
            candRow = row();
            candRow.setLayoutParams(new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(KEY_H + 4)));
            keysBox.addView(candRow);
            paintCands();
        } else {
            if (wordsOn() || numberStrip() || (layout == 0 && page != PAGE_ABC && !noFix && !plainField)) buildSugRow();
            LinearLayout nums = row();
            keyFill = Themes.numberRow(theme);          // a four-colour theme gives the number row its own colour
            for (String k : NUMBERS.split(" ")) nums.addView(charKey(k));
            keyFill = cKey;
            keysBox.addView(nums);
        }

        LinearLayout r1 = row();
        for (String k : rows[0].split(" ")) r1.addView(charKey(k));
        keysBox.addView(r1);

        LinearLayout r2 = row();
        if (page == PAGE_ABC) r2.addView(spacer(0.5f));
        for (String k : rows[1].split(" ")) r2.addView(charKey(k));
        if (page == PAGE_ABC) r2.addView(spacer(0.5f));
        keysBox.addView(r2);

        LinearLayout r3 = row();
        if (page == PAGE_ABC) {
            shiftKey = makeKey("⇧", 1.5f, cFn, cInk, 20);
            onPress(shiftKey, cFn, new Runnable() { @Override public void run() { onShift(); } });
            r3.addView(shiftKey);
        } else {
            TextView pg = makeKey(page == PAGE_SYM1 ? "1/2" : "2/2", 1.5f, cFn, cInk, 15);
            onPress(pg, cFn, new Runnable() { @Override public void run() {
                page = page == PAGE_SYM1 ? PAGE_SYM2 : PAGE_SYM1; buildKeysSoon(); } });
            r3.addView(pg);
        }
        for (String k : rows[2].split(" ")) r3.addView(charKey(k));
        r3.addView(deleteKey(1.5f));
        keysBox.addView(r3);

        LinearLayout r4 = row();
        TextView pageKey = makeKey(page == PAGE_ABC ? "!#1" : "ABC", 1.5f, cFn, cInk, 15);
        onPress(pageKey, cFn, new Runnable() { @Override public void run() {
            page = page == PAGE_ABC ? PAGE_SYM1 : PAGE_ABC; buildKeysSoon(); } });
        r4.addView(pageKey);
        bottomRowRest(r4, page == PAGE_ABC);
        keysBox.addView(r4);
        paintSpace();
        updateShift();
    }

    // ---------- suggestions and auto-correct (English keys) ----------
    private boolean wordsOn() { return layout == 0 && page == PAGE_ABC && !noFix; }

    private void setAutoFix(boolean on, TextView auto) {
        autoFix = on;
        prefs().edit().putBoolean("autoFix", on).apply();
        auto.setText(on ? "Auto \u2713" : "Auto OFF");
        auto.setTextColor(on ? cInk : 0xFFD32F2F);
        flashSpace(on ? "Auto-correct on" : "Auto-correct off");
        paintSugs();
    }

    private void buildSugRow() {
        sugRow = row();
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            TextView t = makeKey("", 1f, cBg, cInk, 18);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, dp(40), 1f));
            t.setEllipsize(TextUtils.TruncateAt.END);
            onPress(t, cBg, new Runnable() { @Override public void run() { pickSug(idx); } });
            sug[i] = t;
            sugRow.addView(t);
        }
        final TextView auto = makeKey(autoFix ? "Auto \u2713" : "Auto OFF", 0.7f, cFn, autoFix ? cInk : 0xFFD32F2F, 13);
        auto.setLayoutParams(new LinearLayout.LayoutParams(0, dp(40), 0.7f));
        // A tap can only switch auto-correct ON. Switching it OFF needs a hold, so a stray thumb next to the word row cannot turn it off for good.
        auto.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) {
            tick(v);
            if (autoFix) { flashSpace("Auto-correct is on (hold to turn off)"); return; }
            setAutoFix(true, auto);
        } });
        auto.setOnLongClickListener(new View.OnLongClickListener() { @Override public boolean onLongClick(View v) {
            tick(v);
            setAutoFix(!autoFix, auto);
            return true;
        } });
        sugRow.addView(auto);
        sugRow.addView(starKey());
        keysBox.addView(sugRow);
        paintSugs();
    }

    /** Shows the full phone book names that match the word being typed, as a row she can scroll. */
    private void paintContacts(String w) {
        if (contactScroll == null) return;
        contactBox.removeAllViews();
        List<String> names = (layout == 0 && wordsOn() && !plainField && nameLike(w))
                ? Words.contactNamesFor(w, 10) : new ArrayList<String>();
        if (names.isEmpty()) {
            contactScroll.setVisibility(View.GONE);
            if (sugRow != null && (gifScroll == null || gifScroll.getVisibility() != View.VISIBLE)) sugRow.setVisibility(View.VISIBLE);
            return;
        }
        for (final String n : names) {
            TextView t = new TextView(this);
            t.setText(n);
            t.setTextColor(cInk);
            t.setTextSize(15);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setEllipsize(TextUtils.TruncateAt.END);
            t.setMaxWidth(dp(250));
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setBackground(box(cKey, 12));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { tick(v); pickContact(n); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
            lp.setMargins(0, 0, dp(4), 0);
            contactBox.addView(t, lp);
        }
        contactScroll.scrollTo(0, 0);
        contactScroll.setVisibility(View.VISIBLE);
        if (sugRow != null) sugRow.setVisibility(View.GONE);   // the names take the place of the word row: the keyboard keeps its height
    }

    /**
     * The phone book names take over the word row only when English predictions have nothing to offer:
     * no dictionary word starts with the letters, or the word has a capital letter in the middle of a sentence (a name).
     */
    private boolean nameLike(String w) {
        if (w.length() < 3) return false;
        if (!Words.hasDictionaryStart(w)) return true;
        if (!Character.isUpperCase(w.charAt(0))) return false;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        CharSequence b = ic.getTextBeforeCursor(w.length() + 3, 0);
        if (b == null || b.length() <= w.length()) return false;
        String before = b.subSequence(0, b.length() - w.length()).toString().trim();
        return !before.isEmpty() && ".!?\n".indexOf(before.charAt(before.length() - 1)) < 0;
    }

    /**
     * A phone book name was tapped: the row now offers what to write for that person: only the name she was typing ("Rituparna"),
     * the full name ("Emami Rituparna"), and the full name with the phone number. One tap on a choice writes it.
     */
    private void pickContact(String name) {
        String w = word.toString();
        String one = name;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[A-Za-z]+").matcher(name);
        while (m.find()) { if (m.group().toLowerCase().startsWith(w.toLowerCase())) { one = m.group(); break; } }
        final List<String> choices = new ArrayList<>();
        choices.add(one);
        if (!name.equals(one)) choices.add(name);
        List<String> nums = contactNums.get(name);
        if (nums != null) for (String n : nums) if (choices.size() < 5) choices.add(name + " " + n);
        if (choices.size() == 1 || contactBox == null) { writeContact(one); return; }
        contactBox.removeAllViews();
        for (int i = 0; i < choices.size(); i++) {
            final String c = choices.get(i);
            TextView t = new TextView(this);
            t.setText(c);
            t.setTextColor(cInk);
            t.setTextSize(15);
            if (i == 0) t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setBackground(box(i == 0 ? cFn : cKey, 12));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { tick(v); writeContact(c); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
            lp.setMargins(0, 0, dp(4), 0);
            contactBox.addView(t, lp);
        }
        contactScroll.scrollTo(0, 0);
    }

    /** Writes the chosen name (or name and number) in place of the letters she typed. */
    private void writeContact(String pick) {
        InputConnection ic = getCurrentInputConnection();
        String w = word.toString();
        if (ic != null && !w.isEmpty() && wordIsThere(ic, w)) {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(shown(w).length(), 0);
            ic.commitText(shown(pick + " "), 1);
            ic.endBatchEdit();
            pickedSpace = true;
        }
        fixTyped = null;
        word.setLength(0);
        paintSugs();
        autoShift();
    }

    // ---------- typing speed: the word row is worked out just AFTER a letter, so the letter and the key's light come at once ----------
    private boolean sugsPending;
    private final Runnable sugJob = new Runnable() { @Override public void run() { if (sugsPending) paintSugs(); } };

    // She stops typing for a moment: a sum, a date, a reminder that ends in a word ("gratuity 45000 7 years", "3 pm London time") is offered without a space (Tara, 31 Dec, on 163: "I tested all the new
    // features, but it is not working"; the offers waited for a space that no guide mentioned). Nothing is looked up at a key: only this one look, half a second after the last one.
    private long restedAt;
    private final Runnable restJob = new Runnable() { @Override public void run() {
        restedAt = lastTypeAt;
        handler.removeCallbacks(restMore);
        if (layout == 0 && word.length() > 1 && !wholeWord(word.toString())) handler.postDelayed(restMore, 900);
        if (layout == 0 && page != PAGE_EMOJI && sugRow != null) paintSugs();
        else if (layout != 0 && page != PAGE_EMOJI && phon.length() == 0) paintCands();       // "Rs 25" on the Bangla keys
    } };
    /** The last word is not in any list ("... report ta pathate"): after a longer pause it counts as finished all the same. */
    private long settledAt;
    private final Runnable restMore = new Runnable() { @Override public void run() { if (!resting()) return; settledAt = lastTypeAt; if (layout == 0 && page != PAGE_EMOJI && sugRow != null) paintSugs(); } };
    private boolean resting() { return restedAt != 0 && restedAt == lastTypeAt; }

    /** Is the word at the cursor a whole one? "3 pm Lond" waits. */
    private static boolean wholeWord(String w) {
        String l = w.toLowerCase(java.util.Locale.ROOT);
        return isUnit(w) || l.matches("[a-z]*\\d[a-z0-9]*") || Words.ready && Words.known(l) || l.matches("lpa|pa|pm|am|yrs?|mins?|hrs?|jan|feb|mar|apr|may|june?|july?|aug|sept?|oct|nov|dec|ist|gmt|utc|est|pst|cet");
    }

    private void paintSugsSoon() {
        sugsPending = true;
        handler.removeCallbacks(sugJob);
        handler.postDelayed(sugJob, 25);          // the next screen frame shows the key and letter first; quick taps share one repaint
    }

    /** Anything that reads the word row (space, marks, a tap on a word) first brings it up to date. */
    private void flushSugs() {
        if (sugsPending) paintSugs();
    }

    private long keyN, lagSum, lagMax, workSum, workMax, rowN, rowSum, rowMax, spaceN, spaceSum, spaceMax;

    // ---------- version 158: what the diary did not see before (Tara, 28 Dec: "very slow, every key press", while key work was 1-3 ms):
    // drawing the keyboard on screen, the app taking each letter, and the word memory save ----------
    private boolean winBgSaved;
    private Drawable winBg;                 // the keyboard window's own background, put back for solid themes
    private String winLook = "";
    private android.view.Window framesWin;
    private long lastKeyAt;                 // uptime of the last key touch: only frames drawn while she types are counted
    private long frameN, frameSum, frameMax, frameSlow;
    private long commitAt, appN, appSum, appMax;
    private long memN, memSum, memMax;

    /** Times every frame the keyboard draws (the phone's own frame report, graphics work included). */
    private void watchFrames(android.view.Window w) {
        if (w == null || w == framesWin) return;
        framesWin = w;
        w.addOnFrameMetricsAvailableListener(new android.view.Window.OnFrameMetricsAvailableListener() {
            @Override public void onFrameMetricsAvailable(android.view.Window win, android.view.FrameMetrics m, int dropped) {
                if (android.os.SystemClock.uptimeMillis() - lastKeyAt > 1000) return;
                long ms = m.getMetric(android.view.FrameMetrics.TOTAL_DURATION) / 1000000L;
                frameN++; frameSum += ms; if (ms > frameMax) frameMax = ms;
                if (ms > 16) frameSlow++;
                frameSlow += dropped;
            }
        }, handler);
    }

    /** The app reported the new cursor: the time since the letter was handed to it is how long the app took to take it. */
    private void noteAppTook() {
        if (commitAt == 0) return;
        long d = android.os.SystemClock.uptimeMillis() - commitAt;
        commitAt = 0;
        if (d < 0 || d > 5000) return;
        appN++; appSum += d; if (d > appMax) appMax = d;
    }

    private synchronized void noteMemorySave(long ms) {
        memN++; memSum += ms; if (ms > memMax) memMax = ms;
    }

    /** Key timings for the Bolchi app's diary: how long a touch waited before the keyboard saw it, and how long the key's work took. */
    private void noteSpeed(long lag, long work) {
        if (lag < 0 || lag > 5000) return;
        keyN++; lagSum += lag; workSum += work;
        if (lag > lagMax) lagMax = lag;
        if (work > workMax) workMax = work;
    }

    private void noteSpeedReport() {
        if (keyN < 15) return;
        noteEvent("typing in " + curApp + ": " + keyN + " keys; touch reached keyboard after " + (lagSum / keyN) + " ms (worst " + lagMax
                + "), key work " + (workSum / keyN) + " ms (worst " + workMax + ")"
                + (rowN > 0 ? ", word row " + (rowSum / rowN) + " ms (worst " + rowMax + ")" : "")
                + (spaceN > 0 ? ", space " + (spaceSum / spaceN) + " ms (worst " + spaceMax + ")" : "")
                + (frameN > 0 ? ", drawing " + (frameSum / frameN) + " ms a frame (worst " + frameMax + ", slow " + frameSlow + " of " + frameN + ")" : "")
                + (appN > 0 ? ", app took the letter after " + (appSum / appN) + " ms (worst " + appMax + ")" : "")
                + (overlapN > 0 ? ", " + overlapN + " spaces pressed together with the next key" : "")
                + (slideN > 0 ? ", " + slideN + " small slides ignored" : "")
                + memoryLine()
                + (winLook.isEmpty() ? "" : ", window " + winLook));
        keyN = lagSum = lagMax = workSum = workMax = rowN = rowSum = rowMax = spaceN = spaceSum = spaceMax = 0;
        overlapN = slideN = 0;
        frameN = frameSum = frameMax = frameSlow = appN = appSum = appMax = commitAt = 0;
        slipSave();
    }

    private synchronized String memoryLine() {
        String l = memN > 0 ? ", word memory saved in " + (memSum / memN) + " ms (worst " + memMax + ")" : "";
        memN = memSum = memMax = 0;
        return l;
    }

    private void paintSugs() {
        long r0 = android.os.SystemClock.uptimeMillis();
        if (!resting()) { handler.removeCallbacks(restJob); handler.postDelayed(restJob, 500); }
        try { paintSugs0(); } finally {
            long r = android.os.SystemClock.uptimeMillis() - r0;
            rowN++; rowSum += r; if (r > rowMax) rowMax = r;
        }
    }

    private void paintSugs0() {
        sugsPending = false;
        handler.removeCallbacks(sugJob);
        if (sugRow == null) { if (contactScroll != null) contactScroll.setVisibility(View.GONE); return; }
        if (emoSearch) { paintEmojiSearch(); return; }
        String w = word.toString();
        paintContacts(w);
        String[] v = {"", "", ""};
        boolean bold = false;
        sugKeepsTyped = false;
        sugSwipe = false;
        slotEmoji[0] = slotEmoji[1] = slotEmoji[2] = false;
        slotNext[0] = slotNext[1] = slotNext[2] = false;
        slotFix[0] = slotFix[1] = slotFix[2] = false;
        slotNum[0] = slotNum[1] = slotNum[2] = false;
        slotCalc[0] = slotCalc[1] = slotCalc[2] = false;
        slotUndo[0] = slotUndo[1] = slotUndo[2] = false;
        slotDate[0] = slotDate[1] = slotDate[2] = false;
        slotNumFill[0] = slotNumFill[1] = slotNumFill[2] = false;
        boolean[] ownSlot = new boolean[3];
        if (w.isEmpty() && fixShownTyped != null && !plainField && layout == 0) {
            // a word was just corrected: show what she typed and what it became (in bold), so she can see which is which
            v[0] = fixShownTyped; v[1] = fixShownDone;
            slotFix[0] = true; slotFix[1] = true;
            bold = true;
            // a correction that is only OFFERED used to hide her usual next word: the right-hand place keeps it
            List<String> cwf = Words.ready ? nextContext() : new ArrayList<String>();
            if (!cwf.isEmpty()) {
                List<String> nxf = Words.nextAfterCtx(cwf, 1);
                if (!nxf.isEmpty() && !nxf.get(0).equalsIgnoreCase(v[0]) && !nxf.get(0).equalsIgnoreCase(v[1])) { v[2] = nxf.get(0); slotNext[2] = true; }
            }
            noteNextWhy("a correction is showing: " + v[0] + " / " + v[1] + (slotNext[2] ? ", next word " + v[2] + " on the right" : ", no next word known after \u201C" + lastWord + "\u201D"));
        } else if (w.isEmpty() && !plainField && layout == 0 && Words.ready) {
            // after a space: the words she usually writes next
            List<String> cw = nextContext();
            List<String> nx = cw.isEmpty() ? new ArrayList<String>() : Words.nextAfterCtx(cw, 3);
            int[] order = {1, 0, 2};
            for (int k = 0; k < nx.size() && k < 3; k++) { v[order[k]] = nx.get(k); slotNext[order[k]] = true; }
            // "good", "shubho", "happy" at the start of a message: the word that fits the clock and the day comes first (version 161)
            String greet = cw.size() == 1 && Smart.on(smartOff, Smart.GREET) ? KnowsDay.next(cw.get(0), java.util.Calendar.getInstance()) : null;
            if (greet != null) {
                nx = new ArrayList<>(nx);
                nx.remove(greet);
                nx.add(0, greet);
                for (int k = 0; k < 3; k++) { v[k] = ""; slotNext[k] = false; }
                for (int k = 0; k < nx.size() && k < 3; k++) { v[order[k]] = nx.get(k); slotNext[order[k]] = true; }
            }
            String tail = cw.size() > 3 ? "\u2026 " + join3(cw) : join3(cw);
            noteNextWhy(cw.isEmpty() ? "no word before the cursor is known" : "after \u201C" + tail + "\u201D " + (nx.isEmpty() ? "nothing seen twice yet" : "offered " + nx));
        } else if (w.isEmpty()) {
            noteNextWhy(plainField ? "this box has no word row (email / number / search box)" : layout != 0 ? "typing layout is not the English keys" : !Words.ready ? "word list not loaded" : "a correction is showing instead");
        }
        if (w.length() > 0 && Words.ready && !plainField) {
            // BOLD in the middle = the keyboard's own correction or prediction.
            // Normal on the left / right = HER word: what she typed, or a word from her own memory.
            String fx = Words.fix(w, wordAutoCap);
            List<String> dict = Words.dictCompletions(w, 3);
            List<String> mem = Words.memoryMatches(w, 2);
            // she is writing Banglish / Hinglish just now: a slip is measured against those words, not English ones
            String df = desiRecent > 0 && !Words.known(w) ? Words.desiFix(w) : null;
            if (df != null) fx = df;
            if (fx != null) {
                v[0] = w; sugKeepsTyped = true;                     // her word, exactly as typed
                v[1] = fx;                                          // the corrected word
                for (String x : mem) if (!x.equals(fx) && !x.equals(w)) { v[2] = x; break; }
                if (v[2].isEmpty()) for (String x : dict) if (!x.equals(fx)) { v[2] = x; break; }
            } else {
                if (!dict.isEmpty()) v[1] = dict.get(0);            // the predicted word
                if (!mem.isEmpty()) v[0] = mem.get(0);              // her word from memory
                else if (dict.size() > 1) v[0] = dict.get(1);
                if (mem.size() > 1) v[2] = mem.get(1);
                else if (dict.size() > 2) v[2] = dict.get(2);
                if (desiRecent > 0 || dict.isEmpty()) {
                    // Banglish / Hinglish words that start with these letters take the bold middle place
                    List<String> dc = Words.desiCompletions(w, 2);
                    if (!dc.isEmpty()) {
                        String eng = v[1];
                        v[1] = Words.matchCase(w, dc.get(0));
                        if (dc.size() > 1 && mem.size() < 2) v[2] = Words.matchCase(w, dc.get(1));
                        else if (v[2].isEmpty()) v[2] = eng;
                    }
                }
            }
            bold = !v[1].isEmpty();
        }
        if (w.length() >= 2) {
            String lw = w.toLowerCase();
            int[] slot = plainField || !sugKeepsTyped ? new int[]{2, 0, 1} : new int[]{2};
            if (plainField) slot = new int[]{1, 0, 2};
            int used = 0;
            for (String m : myWords) {
                if (used >= slot.length) break;
                if (m.length() > w.length() && m.toLowerCase().startsWith(lw)) { ownSlot[slot[used]] = true; v[slot[used++]] = m; }
            }
        }
        // she is typing digits and they begin one of her numbers: offer the whole number
        if (numTyped.length() >= 2) {
            List<String> nums = numbersStartingWith(numTyped.toString());
            int[] order = {1, 0, 2};
            for (int k = 0; k < nums.size() && k < 3; k++) { v[order[k]] = nums.get(k); slotNumFill[order[k]] = true; ownSlot[order[k]] = true; }
        }
        // she typed "phone", "mobile", "number"...: offer her own phone numbers
        if (!plainField && !sugKeepsTyped && NUM_WORDS.contains(w.toLowerCase())) {
            List<String> nums = allMyNumbers();
            int[] order = {2, 0, 1};
            for (int k = 0; k < nums.size() && k < 3; k++) { v[order[k]] = nums.get(k); slotNum[order[k]] = true; ownSlot[order[k]] = true; }
        }
        // backspace just removed a stretch of text: the left place offers to put it back
        if (deletedBuf.length() >= 4 && !plainField) { v[0] = gifHeld != null && deletedBuf.toString().equals(gifHeld) ? "\u21B6 My text" : "\u21B6 Undo"; slotUndo[0] = true; ownSlot[0] = true; slotFix[0] = false; sugKeepsTyped = false; }
        // "today", "tomorrow", "now", "date", "time": offer the real date or time
        if (!plainField && !sugKeepsTyped && w.length() >= 3) {
            String dt = dateFor(w.toLowerCase());
            if (dt != null) { v[2] = dt; slotDate[2] = true; ownSlot[2] = true; }
        }
        // a sum typed without spaces ("250*12", "45x3="): the answer in the middle
        if (!plainField) {
            String sum = token.length() >= 3 ? token.toString() : null;
            String ans = sum == null ? null : Calc.eval(sum);
            if (ans == null && w.isEmpty() && !spaceEnd) {
                // not typed just now (pasted, or she came back to it): look at the sum that sits right before the cursor
                // (not while a space is being typed: a word just ended there, and asking the app costs time on every space)
                InputConnection sc = getCurrentInputConnection();
                sum = sc == null ? null : Calc.tail(sc.getTextBeforeCursor(400, 0));
                ans = sum == null ? null : Calc.eval(sum);
            }
            if (ans != null && sum.matches("\\d{1,2}/(?:1[0-2]|[1-9])")) {       // "tuesday 13/1" is a date, not a sum
                InputConnection dc = getCurrentInputConnection();
                CharSequence db = sum.endsWith("/1") || dc == null ? null : dc.getTextBeforeCursor(sum.length() + 12, 0);
                if (sum.endsWith("/1") || db != null && db.toString().toLowerCase(java.util.Locale.ENGLISH).matches("(?s).*\\b(?:mon|tues?|wed|thu|thurs|fri|sat|sun|(?:mon|tues|wednes|thurs|fri|satur|sun)day|on)\\s+" + sum)) ans = null;
            }
            if (ans != null) { v[1] = "= " + ans; slotCalc[1] = true; ownSlot[1] = true; bold = true; calcHasEq = sum.trim().endsWith("="); }
        }
        // a word that has emojis (being typed, or just finished with a space): offer them, never over her saved words
        final String ew = w.isEmpty() ? justEnded : w;
        if (!plainField && !uriBox && !sugKeepsTyped && ew.length() >= 2) {
            String[] em = EmojiHints.get(ew);
            if (em != null) {
                int[] order = {2, 0};
                for (int k = 0; k < order.length && k < em.length; k++) {
                    if (ownSlot[order[k]] || slotFix[order[k]]) continue;
                    slotNext[order[k]] = false;
                    v[order[k]] = em[k];
                    slotEmoji[order[k]] = true;
                }
            }
        }
        // the cursor stands in a word with other possible words (the phone's other guesses, English words that sound alike): a row of choices, one tap repairs it
        if (w.isEmpty() && !repairList.isEmpty() && (repairAutoWord != null || (v[0].isEmpty() && v[1].isEmpty() && v[2].isEmpty())) && !plainField && contactScroll != null) {
            contactBox.removeAllViews();
            if (repairAutoWord != null) {
                TextView lab = new TextView(this);
                lab.setText(repairAutoWord + " ?");
                lab.setTextColor(cMuted);
                lab.setTextSize(15);
                lab.setGravity(Gravity.CENTER);
                lab.setPadding(dp(8), 0, dp(10), 0);
                contactBox.addView(lab, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
            }
            for (final String c : repairList) {
                TextView t = new TextView(this);
                t.setText(c);
                t.setTextColor(cInk);
                t.setTextSize(17);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                t.setGravity(Gravity.CENTER);
                t.setSingleLine(true);
                t.setPadding(dp(16), 0, dp(16), 0);
                t.setBackground(box(cFn, 12));
                t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { tick(v); applyRepair(c); } });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                lp.setMargins(0, 0, dp(4), 0);
                contactBox.addView(t, lp);
            }
            if (repairAutoWord != null) {
                TextView skip = new TextView(this);
                skip.setText("\u2713 keep");
                skip.setTextColor(cInk);
                skip.setTextSize(15);
                skip.setGravity(Gravity.CENTER);
                skip.setPadding(dp(14), 0, dp(14), 0);
                skip.setBackground(box(cKey, 12));
                skip.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { tick(v); keepSuspect(); } });
                contactBox.addView(skip, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
            }
            contactScroll.scrollTo(0, 0);
            contactScroll.setVisibility(View.VISIBLE);
            sugRow.setVisibility(View.GONE);
        }
        // an amount of money typed in one piece ("10rs", "$20", "50usd"): the same amount in other money, with signs. Tap one to swap it in.
        slotMoney = false;
        if (!plainField && !uriBox && token.length() >= 2 && Converter.isMoney(token.toString())) {
            String[] mv = Converter.money(token.toString(), Converter.ratesNow());
            // "5lakh", "2.5cr": the digits come first in the row, before the other currencies (version 161)
            Amounts.Help full = Smart.on(smartOff, Smart.AMOUNT) && token.toString().matches("(?i)[\\d.,]+(lakhs?|lacs?|crores?|crs?)") ? Amounts.find(token.toString(), false, false) : null;
            if (full != null) {
                String[] more = new String[(mv == null ? 0 : mv.length) + 1];
                more[0] = full.choices.get(0)[0];
                if (mv == null) fetchRatesSoon(); else System.arraycopy(mv, 0, more, 1, mv.length);
                mv = more;
            }
            if (mv == null) fetchRatesSoon();
            else if (contactScroll != null) {
                // every currency as a chip in a row that scrolls sideways, in the place of the word row (same height, the keys do not move)
                slotMoney = true;
                sugKeepsTyped = false;
                contactBox.removeAllViews();
                for (int i = 0; i < mv.length; i++) {
                    final String c = mv[i];
                    TextView t = new TextView(this);
                    t.setText(c);
                    t.setTextColor(cInk);
                    t.setTextSize(16);
                    if (i == 0) t.setTypeface(Typeface.DEFAULT_BOLD);
                    t.setGravity(Gravity.CENTER);
                    t.setSingleLine(true);
                    t.setPadding(dp(14), 0, dp(14), 0);
                    t.setBackground(box(i == 0 ? cFn : cKey, 12));
                    t.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) { tick(v); pickMoney(c); }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                    lp.setMargins(0, 0, dp(4), 0);
                    contactBox.addView(t, lp);
                }
                if (!token.toString().equals(moneyFor)) { moneyFor = token.toString(); contactScroll.scrollTo(0, 0); }
                contactScroll.setVisibility(View.VISIBLE);
                sugRow.setVisibility(View.GONE);
            }
        }
        // version 161: one smart offer (a sum, an amount, a reminder ...) in the word row's own place, only when nothing above it is showing
        boolean smart = false;
        if (meaningOffer != null && w.isEmpty() && contactScroll != null && contactScroll.getVisibility() != View.VISIBLE) { showOffer(meaningOffer); smart = true; }
        else if ((w.isEmpty() || resting() && (wholeWord(w) || glued(w) || settledAt == lastTypeAt)) && !plainField && !uriBox && layout == 0 && !fontOn() && (!slotFix[1] || resting() && !fixPrompt) && !slotUndo[0] && !slotCalc[1] && !slotMoney
                && !slotNumFill[0] && !slotNumFill[1] && !slotNumFill[2] && contactScroll != null && contactScroll.getVisibility() != View.VISIBLE) {
            if (textSeen == null && !w.isEmpty()) { InputConnection ic = getCurrentInputConnection(); CharSequence b = ic == null ? null : ic.getTextBeforeCursor(160, 0); textSeen = b == null ? null : b.toString(); }
            Smart.Offer o = smartFor(textSeen);
            if (o != null) { showOffer(o); smart = true; }
        } else if (plainField && amountBox && fieldClass == EditorInfo.TYPE_CLASS_NUMBER && numTyped.length() >= 5 && !slotNumFill[1] && contactScroll != null && Smart.on(smartOff, Smart.AMOUNT)) {
            Amounts.Help nh = Amounts.find(numTyped.toString(), amountBox, true);      // a box for digits only: the size of the number, to read
            if (nh != null) { showOffer(new Smart.Offer(Smart.AMOUNT, "").read(nh.read)); smart = true; }
        }
        // "1 lakh" shows its number as soon as the word is complete, not only after a space (Tara, 31 Dec: "I just typed 1 lakh but it is not showing me the number")
        if (!smart && !plainField && !uriBox && !slotMoney && contactScroll != null && contactScroll.getVisibility() != View.VISIBLE && Smart.on(smartOff, Smart.AMOUNT) && layout == 0 && isUnit(w)) {
            Smart.Offer o = amountOffer();
            if (o != null) { showOffer(o); smart = true; }
        }
        textSeen = null;
        for (int i = 0; i < 3; i++) {
            sugVal[i] = v[i];
            String show = i == 0 && (sugKeepsTyped || slotFix[0]) && !slotUndo[0] ? "\u201C" + v[i] + "\u201D" : v[i];
            sug[i].setText(show);
            sug[i].setTypeface(i == 1 && bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
        // a date, the time or a sum is showing in the word row: GIFs must not cover it
        // (after an auto-correct the GIF row carries the two choices itself: her word and the corrected word come first in it)
        refreshGifChips();
        boolean otherRow = smart || contactScroll != null && contactScroll.getVisibility() == View.VISIBLE;      // phone book names, money, repair choices use the word row's place: GIFs must not cover them
        maybeGifs(otherRow || slotMoney || slotDate[2] || slotCalc[1] || uriBox || sugKeepsTyped || slotUndo[0] ? "" : ew);
    }

    private static String join3(List<String> w) {
        StringBuilder b = new StringBuilder();
        for (int i = Math.max(0, w.size() - 3); i < w.size(); i++) { if (b.length() > 0) b.append(' '); b.append(w.get(i)); }
        return b.toString();
    }

    private String nextWhyLast = "";

    /** Why the next-word guesses showed or not, for the Bolchi app screen (written only when it changes). */
    private void noteNextWhy(String why) {
        try {
            boolean plainNote = why.startsWith("this box has no word row") || why.startsWith("no word before");
            if (plainNote && !prefs().getString("nextWhy", "").isEmpty()) return;        // an empty box / the Bolchi app's own boxes must not hide what happened while she typed words
            String t = "[" + (curApp == null || curApp.isEmpty() ? "?" : curApp) + " " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date()) + "] "
                    + why;
            if (t.equals(nextWhyLast)) return;
            nextWhyLast = t;
            pendingNextWhy = t;
            maybeFlushNotes();
        } catch (Throwable ignored) { /* a help only */ }
    }

    /** One tap on a next-word choice: the word and a space go in, and the memory counts it. */
    private void writeNextWord(String val) {
        lastTypeAt = System.currentTimeMillis();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || val == null || val.isEmpty()) return;
        String out = (shift || capsLock) ? Character.toUpperCase(val.charAt(0)) + val.substring(1) : val;
        if (val.equals("i")) out = "I";
        ic.commitText(shown(out + " "), 1);
        pickedSpace = true;
        learnFinished(ic, val);
        lastWord = val;
        if (++usageEdits >= 25) saveUsage();
        if (shift && !capsLock) { shift = false; updateShift(); }
        paintSugs();
        autoShift();
    }

    private static final String[] DATE_WORDS = {"today", "tomorrow", "yesterday", "date", "now", "time"};

    /** The real date or time for "today", "tomorrow", "yesterday", "date", "now", "time"; null for any other word. */
    private static String dateFor(String w) {
        int k = -1;
        for (int i = 0; i < DATE_WORDS.length; i++) if (DATE_WORDS[i].equals(w)) k = i;
        if (k < 0) return null;
        java.util.Calendar c = java.util.Calendar.getInstance();
        if (k >= 4) return new java.text.SimpleDateFormat("h:mm a", java.util.Locale.ENGLISH).format(c.getTime());
        if (k == 1) c.add(java.util.Calendar.DAY_OF_MONTH, 1);
        if (k == 2) c.add(java.util.Calendar.DAY_OF_MONTH, -1);
        return new java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale.ENGLISH).format(c.getTime());
    }

    private void resetWord() {
        fixTyped = null;
        justEnded = "";
        if (word.length() == 0) return;
        word.setLength(0);
        paintSugs();
    }

    /** She kept her own spelling on purpose: never flag this word again. */
    private void keep(String w) {
        if (privateBox) { Words.keepForNow(w); return; }        // left alone until the keyboard restarts, written nowhere
        Words.addKept(w);
        Words.addOwn(w);
        prefs().edit().putString("keptWords", Words.keptAsText()).putString("ownWords", Words.ownAsText()).apply();
    }

    private void learn(String w) {
        if (privateBox) return;
        Words.addOwn(w);
        prefs().edit().putString("ownWords", Words.ownAsText()).apply();
    }

    /** How a word is written in the text: in the chosen font when font mode is on (letters are tracked plain, the text is styled). */
    private String shown(String raw) {
        return fontOn() ? FontStyles.apply(typeStyle, raw) : raw;
    }

    /** True when the text just before the cursor is exactly the word we tracked. */
    private boolean wordIsThere(InputConnection ic, String w) {
        String sw = shown(w);
        CharSequence b = ic.getTextBeforeCursor(sw.length() + 1, 0);
        if (b == null) return false;
        String bs = b.toString();
        return bs.endsWith(sw) && (bs.length() == sw.length() || !Character.isLetter(bs.charAt(0)));
    }

    /**
     * The words that stand right before the cursor in the SAME sentence (lower case, oldest first, at most 6), read from the text of the box itself. This is what the phrase memory
     * learns from and looks up, so it does not depend on what the keyboard remembers about "the last word" (that is reset by cursor moves, a new box, taps...).
     */
    private List<String> contextWords(InputConnection ic) {
        List<String> out = new ArrayList<>();
        try {
            if (ic == null) return out;
            CharSequence b = ic.getTextBeforeCursor(160, 0);
            if (b == null) return out;
            String t = b.toString();
            textSeen = t;
            int cut = Math.max(Math.max(t.lastIndexOf('.'), t.lastIndexOf('!')), Math.max(t.lastIndexOf('?'), t.lastIndexOf('\n')));
            if (cut >= 0) t = t.substring(cut + 1);
            for (String x : t.split("[^\\p{L}\\p{M}']+")) {
                String y = x.replaceAll("^'+|'+$", "");
                if (!y.isEmpty()) out.add(y.toLowerCase(java.util.Locale.ROOT));
            }
            while (out.size() > 6) out.remove(0);
        } catch (Throwable ignored) { /* a help only */ }
        return out;
    }

    /** The context for the next-word guesses: the words in the text before the cursor when they can be read, else the word the keyboard remembers. */
    private List<String> nextContext() {
        List<String> c = ctxOnce != null ? new ArrayList<String>(ctxOnce) : fontOn() ? new ArrayList<String>() : contextWords(getCurrentInputConnection());
        if (c.isEmpty() && !lastWord.isEmpty()) c.add(lastWord);
        return c;
    }

    private final java.util.ArrayList<String> learnedLately = new java.util.ArrayList<>();

    // Version 151 (speed): every question to the app ("what text is before the cursor?") makes the keyboard wait for the app's answer.
    // A space used to ask the same thing three times; the words read for learning are now reused for the next-word row (same moment, same text).
    private List<String> ctxLast, ctxOnce;

    /** For the Bolchi app screen: the last few words learned, each with the words before it that the keyboard read from the text ("ami cheye > cheye"). */
    private void noteLearned(List<String> t, String last) {
        try {
            String before = t.size() > 1 ? join3(t.subList(0, t.size() - 1)) : "(nothing before)";
            learnedLately.add(before + " > " + last);
            while (learnedLately.size() > 8) learnedLately.remove(0);
            StringBuilder b = new StringBuilder();
            for (String x : learnedLately) { if (b.length() > 0) b.append('\n'); b.append(x); }
            pendingLearnLog = b.toString();
            maybeFlushNotes();
        } catch (Throwable ignored) { /* a help only */ }
    }

    /** `finalWord` (one word, or two after a split like "thankyou") has just been written before the cursor: learn it with the words before it, read from the text. */
    private void learnFinished(InputConnection ic, String finalWord) {
        if (privateBox) return;
        try {
            String[] parts = finalWord.trim().split(" ");
            String last = parts[parts.length - 1].toLowerCase(java.util.Locale.ROOT);
            List<String> t = fontOn() ? new ArrayList<String>() : contextWords(ic);
            ctxLast = new ArrayList<String>(t);
            noteLearned(t, last);
            if (t.size() >= parts.length && t.get(t.size() - 1).equals(last)) {
                for (int i = t.size() - parts.length; i < t.size(); i++) {
                    List<String> before = new ArrayList<>(t.subList(Math.max(0, i - 5), i));
                    Words.learnPhrase(before, t.get(i));
                }
            } else {
                String prev = lastWord;
                for (String part : parts) { if (part.isEmpty()) continue; Words.record(prev, part); prev = part.toLowerCase(java.util.Locale.ROOT); }       // the text could not be read: the old way
            }
            lastWord = last;
        } catch (Throwable ignored) { /* a help only */ }
    }

    /**
     * The message was sent with the APP's own Send button (no space, no full stop): the last word never reached `endWord`, so it was never remembered and the phrase
     * stopped one word short. It is counted now, as typed, unless it looks like a typing slip.
     */
    private void notePendingWord() {
        try {
            String w = word.toString();
            if (privateBox || w.length() < 2 || !Words.ready || layout != 0 || noFix || plainField || uriBox) return;
            if (Words.fix(w, wordAutoCap) != null && !Words.isDesi(w) && !Words.known(w)) return;      // a likely slip: not remembered
            Words.record(lastWord, w);
            lastWord = w.toLowerCase();
            if (++usageEdits >= 25) saveUsage();
        } catch (Throwable ignored) { /* a help only */ }
    }

    private void pickSug(int i) {
        flushSugs();
        lastTypeAt = System.currentTimeMillis();       // the cursor move that follows this tap is hers, not a jump (a jump forgets the word before: the phrase would break)
        String val = sugVal[i];
        String w = word.toString();
        InputConnection ic = getCurrentInputConnection();
        if (slotUndo[i]) {
            gifHeld = null;
            if (ic != null && deletedBuf.length() > 0) ic.commitText(deletedBuf.toString(), 1);
            deletedBuf.setLength(0);
            fixShownTyped = fixShownDone = null;
            word.setLength(0);
            paintSugs();
            return;
        }
        if (slotFix[i] && ic != null && fixShownDone != null) {
            String done = fixShownDone, typed = fixShownTyped;
            if (fixPrompt) {
                if (i == 0) keep(typed);     // she means her spelling: never flag it again
                else {                       // she wants the right word: swap it in
                    String st = shown(typed), sd = shown(done), sp = shown(" ");
                    CharSequence b = ic.getTextBeforeCursor(st.length() + sp.length(), 0);
                    String bs = b == null ? "" : b.toString();
                    if (bs.endsWith(st + sp)) { ic.deleteSurroundingText(st.length() + sp.length(), 0); ic.commitText(sd + sp, 1); }
                    else if (bs.endsWith(st)) { ic.deleteSurroundingText(st.length(), 0); ic.commitText(sd, 1); }
                }
            } else if (i == 0) {             // tap her original word: put it back and remember it
                String st = shown(typed), sd = shown(done), sp = shown(" ");
                CharSequence b = ic.getTextBeforeCursor(sd.length() + sp.length(), 0);
                String bs = b == null ? "" : b.toString();
                if (bs.endsWith(sd + sp)) { ic.deleteSurroundingText(sd.length() + sp.length(), 0); ic.commitText(st + sp, 1); keep(typed); }
                else if (bs.endsWith(sd)) { ic.deleteSurroundingText(sd.length(), 0); ic.commitText(st, 1); keep(typed); }
            }
            fixShownTyped = fixShownDone = null;
            if (i == 0) justEnded = "";      // she kept her own word: the corrected word's emoji and GIFs no longer fit
            hideGifs();                      // the row with the two choices is finished
            paintSugs();
            return;
        }
        if (slotNumFill[i] && !val.isEmpty() && ic != null) {
            String typedDigits = shown(numTyped.toString());              // the digits as they sit in the text (styled in font mode)
            int n = typedDigits.length();
            CharSequence b = ic.getTextBeforeCursor(n, 0);
            boolean numberBox = fieldClass == EditorInfo.TYPE_CLASS_NUMBER || fieldClass == EditorInfo.TYPE_CLASS_PHONE;
            String out = numberBox ? val.replaceAll("[^0-9+]", "") : shown(val);
            if (b != null && b.toString().equals(typedDigits)) {
                ic.beginBatchEdit();
                ic.deleteSurroundingText(n, 0);
                ic.commitText(out, 1);
                ic.endBatchEdit();
            }
            numTyped.setLength(0);
            paintSugs();
            return;
        }
        if (slotCalc[i] && !val.isEmpty() && ic != null) {
            // the answer goes after the sum: "250*12" becomes "250*12=3000"
            String ans = val.substring(2);
            ic.commitText(shown((calcHasEq ? "" : "=") + ans + " "), 1);
            pickedSpace = true;
            token.setLength(0);
            numTyped.setLength(0);
            resetWord();
            paintSugs();
            return;
        }
        if (slotDate[i] && !val.isEmpty() && ic != null) {
            if (wordIsThere(ic, w)) {
                String lw = w.toLowerCase();
                if (lw.equals("date") || lw.equals("now") || lw.equals("time")) {       // the word itself becomes the date / time
                    ic.beginBatchEdit();
                    ic.deleteSurroundingText(shown(w).length(), 0);
                    ic.commitText(shown(val + " "), 1);
                    ic.endBatchEdit();
                } else ic.commitText(shown(" " + val + " "), 1);                          // "tomorrow 15 Nov 2026"
                pickedSpace = true;
            }
            resetWord();
            return;
        }
        if (slotNum[i] && !val.isEmpty() && ic != null) {
            if (wordIsThere(ic, w)) { ic.commitText(" " + val + " ", 1); pickedSpace = true; }
            resetWord();
            return;
        }
        if (slotNext[i] && !val.isEmpty() && ic != null) {
            String out = (shift || capsLock) ? Character.toUpperCase(val.charAt(0)) + val.substring(1) : val;
            if (val.equals("i")) out = "I";
            ic.commitText(shown(out + " "), 1);
            pickedSpace = true;
            learnFinished(ic, val);
            lastWord = val;
            if (++usageEdits >= 25) saveUsage();
            if (shift && !capsLock) { shift = false; updateShift(); }
            paintSugs();
            autoShift();
            return;
        }
        if (slotEmoji[i] && !val.isEmpty() && ic != null) {
            // the emoji goes after the word she typed (after a space the word is already finished)
            pickedSpace = true;
            if (w.isEmpty()) { ic.commitText(val + " ", 1); addRecent(val); return; }
            if (wordIsThere(ic, w)) { ic.commitText(" " + val + " ", 1); addRecent(val); }
            resetWord();
            return;
        }
        if (sugSwipe) {
            // another guess for the word that was just slid
            if (val.isEmpty() || ic == null || !swipeWordIsThere(ic)) return;
            ic.beginBatchEdit();
            ic.deleteSurroundingText(swipeDone.length(), 0);
            ic.commitText(val + " ", 1);
            ic.endBatchEdit();
            pickedSpace = true;
            swipeDone = val + " ";
            sugVal[i] = "";
            sug[i].setText("");
            return;
        }
        if (val.isEmpty() || w.isEmpty() || ic == null) return;
        boolean keep = i == 0 && sugKeepsTyped;
        if (!wordIsThere(ic, w)) { resetWord(); return; }
        ic.beginBatchEdit();
        ic.deleteSurroundingText(shown(w).length(), 0);
        ic.commitText(val.indexOf('@') >= 0 ? val + " " : shown(val + " "), 1);   // an email must stay exactly as saved
        ic.endBatchEdit();
        if (!keep) { learnFinished(ic, val); learnFinished(ic, val); lastWord = val.toLowerCase(); if (++usageEdits >= 25) saveUsage(); }      // a tapped word is meant: it counts double
        if (keep) keep(w);
        resetWord();
        pickedSpace = true;
        autoShift();
    }

    /** The letters are the end of something that is no word: "2nd", "5kg", "me@gamil". They came out as "2and" and "me@tamil" (seen on the test phone, 31 Dec). */
    private boolean glued(String w) {
        int at = token.length() - w.length();
        if (at <= 0 || !token.substring(at).equals(w)) return false;
        char c = token.charAt(at - 1);
        return Character.isDigit(c) || c == '@' || c == '_' || token.lastIndexOf("@", at) >= 0;
    }

    private boolean dotOpen;           // the last mark was a full stop, with no space pressed after it and only letters and digits since

    /** "riya.sen@": the full stop put a space and a capital in the middle of an address; the @ shows what it is and joins it again. */
    private void joinAddress(InputConnection ic) {
        if (!dotOpen || uriBox || plainField || fontOn() || layout != 0) return;
        CharSequence b = ic.getTextBeforeCursor(60, 0);
        if (b == null) return;
        java.util.regex.Matcher m = Rx.of("(?:^|(?<=\\s))([A-Za-z][A-Za-z0-9_]*)\\. ([A-Za-z0-9_]+)$").matcher(b);
        if (!m.find()) return;
        String one = m.group(1), before = b.subSequence(0, m.start()).toString().toLowerCase(java.util.Locale.ROOT);
        if (one.length() > 1 && Words.inDictionary(one.toLowerCase(java.util.Locale.ROOT)) && !one.matches("(?i)hr|info|admin|support|sales|accounts?|payroll") && !before.matches("(?s).*\\b(?:mail|email|id|gmail|address|to|cc|bcc|at)(?: is| ta| id| address| to| at|:|-)* $")
                || m.group(2).toLowerCase(java.util.Locale.ROOT).matches("hr|info|admin|support|contact|sales|care|help|jobs?|careers?|accounts?|payroll|office|team")) return;       // "Call me. tara@": two sentences
        String put = (one + "." + m.group(2)).toLowerCase(java.util.Locale.ROOT);
        ic.beginBatchEdit();
        ic.deleteSurroundingText(b.length() - m.start(), 0);
        ic.commitText(put, 1);
        ic.endBatchEdit();
        token.setLength(0);
        token.append(put);
    }

    /** A word just ended (space or punctuation): fix it if it is a typing mistake. */
    private void endWord(InputConnection ic) {
        ctxLast = null;
        String w = word.toString();
        word.setLength(0);
        fixTyped = null;
        if (w.isEmpty()) return;
        String finalWord = w;
        if (Words.ready && layout == 0 && !noFix && !plainField && !glued(w)) {
            // Auto-correct is OFF: the capital letters still come by themselves (I, I'm, days, months, cities); no other letter is ever changed
            String capFix = !autoFix && !uriBox ? Words.capitalOnly(w) : null;
            boolean capDone = false;
            if (capFix != null && wordIsThere(ic, w)) {
                ic.beginBatchEdit();
                ic.deleteSurroundingText(shown(w).length(), 0);
                ic.commitText(shown(capFix), 1);
                ic.endBatchEdit();
                fixTyped = w;
                fixDone = capFix;
                fixShownTyped = w;
                fixShownDone = capFix;
                fixPrompt = false;
                finalWord = capFix;
                capDone = true;
            }
            String own = capDone || !Smart.on(smartOff, Smart.LEARN) ? null : mend.rightFor(w);      // she has repaired this very word twice by hand: her repair counts more than the dictionary's guess
            String meant = capDone || own != null || !autoFix || uriBox ? null : tapWord(w);      // version 168: no word, but letters right beside her taps make one
            String fx = capDone || own != null ? null : meant != null ? meant : Words.fix(w, wordAutoCap);
            // right after Banglish / Hinglish words a correction is only offered, except a known English slip ("recieve"), which is always put right
            boolean calm = meant != null || desiRecent == 0 || Words.knownSlip(w) || (fx != null && (Words.confidentFix(w, fx) || Words.plainSlip(w, fx)));    // "tof" -> "too" is made even between Banglish words
            if (Words.isDesi(meant != null ? meant : w)) desiRecent = 2;
            else if (desiRecent > 0 && (fx != null || Words.inDictionary(w))) desiRecent--;     // a mistyped English word counts as English too
            String dfx = !capDone && own == null && !calm && !Words.known(w) ? Words.desiFix(w) : null;
            if (dfx != null) {
                // close to a Banglish / Hinglish word: left as typed, the likely word is offered in bold
                fixShownTyped = w;
                fixShownDone = dfx;
                fixPrompt = true;
            } else if (own != null) {
                // offered below: not learned as a word of hers
            } else if (fx == null) {
                // a new word of hers: remember it so it is offered next time
                if (!capDone && w.length() >= 3 && !Words.known(w)) learn(w);
            } else if (autoFix && calm && (!uriBox || searchWords()) && Words.sureFix(w) && wordIsThere(ic, w) && Words.autoReplaceOk(w)) {
                ic.beginBatchEdit();
                ic.deleteSurroundingText(shown(w).length(), 0);
                ic.commitText(shown(fx), 1);
                ic.endBatchEdit();
                fixTyped = w;
                fixDone = fx;
                fixShownTyped = w;
                fixShownDone = fx;
                fixPrompt = false;
                finalWord = fx;
            } else {
                // a wrong word she has used before is left as typed, but the right one is offered in bold
                // why it was not changed is kept for the Bolchi app screen, so a "not working" report can be understood
                String why = !autoFix ? "Auto is switched off" : !calm ? "just after Banglish words"
                        : (uriBox && !searchWords()) ? "web address box" : !Words.sureFix(w) ? "rare real word"
                        : !wordIsThere(ic, w) ? "the app did not show the text to the keyboard (" + curApp + ")" : "typed 5+ times before";
                prefs().edit().putString("fixWhy", "\u201C" + w + "\u201D \u2192 " + fx + ": " + why).apply();
                fixShownTyped = w;
                fixShownDone = fx;
                fixPrompt = true;
            }
            learnOffer = null;
            if (own != null && !own.equals(w)) { learnOffer = own; learnWrong = w; fixShownTyped = fixShownDone = null; mend.offered(w); }
            if (mendReady && !privateBox && !uriBox && mend.finished(finalWord)) saveMend();
            // count the word she wrote (the corrected one if it was fixed) and which word came before it
            learnFinished(ic, finalWord);          // "thankyou" became two words: both are learned, with the words before them read from the text
            if (++usageEdits >= 25) saveUsage();
            // emoji and GIFs go by the RIGHT word, also when the correction was only offered and her text still holds the typed one
            justEnded = fixShownDone != null && w.equals(fixShownTyped) ? fixShownDone : finalWord;
            justEndedAt = System.currentTimeMillis();
            ctxOnce = ctxLast;                 // the next-word row below reads the same text learnFinished just read
        } else {
            lastWord = "";
        }
        try { paintSugs(); } finally { ctxOnce = null; ctxLast = null; }
    }

    /** A space or Enter ended a stretch of typing: if it was an email address, remember it. */
    private void tokenEnd() {
        String t = token.toString().replaceAll("[.,;:!?)]+$", "");
        token.setLength(0);
        if (noFix || privateBox || t.length() > 80 || !t.matches("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")) return;
        for (String m : myWords) if (m.equalsIgnoreCase(t)) return;
        String all = prefs().getString("myWords", "").trim();
        prefs().edit().putString("myWords", all.isEmpty() ? t : all + "\n" + t).apply();
        String[] more = new String[myWords.length + 1];
        System.arraycopy(myWords, 0, more, 0, myWords.length);
        more[myWords.length] = t;
        myWords = more;
        flashSpace("Saved " + t);
    }

    /** Backspace right after an auto-correct puts the typed word back and remembers it. */
    private boolean undoFix(InputConnection ic) {
        if (fixTyped == null) return false;
        String typed = fixTyped, done = fixDone;
        fixTyped = null;
        String sd = shown(done), st = shown(typed);
        CharSequence b = ic.getTextBeforeCursor(sd.length() + 4, 0);
        if (b == null) return false;
        String bs = b.toString();
        int at = bs.lastIndexOf(sd);
        if (at < 0) return false;
        String tail = bs.substring(at + sd.length());
        if (tail.length() > 4) return false;
        ic.beginBatchEdit();
        ic.deleteSurroundingText(bs.length() - at, 0);
        ic.commitText(st + tail, 1);
        ic.endBatchEdit();
        // the first backspace only puts her word back this once; doing it again for the same word means she wants it for good
        if (undoneOnce.contains(typed.toLowerCase())) { keep(typed); flashSpace("Kept \u201C" + typed + "\u201D"); }
        else undoneOnce.add(typed.toLowerCase());
        return true;
    }

    private void paste() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        flushPhon(false);
        resetWord();
        CharSequence txt = null;
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData d = cm == null ? null : cm.getPrimaryClip();
            if (d != null && d.getItemCount() > 0) txt = d.getItemAt(0).coerceToText(this);
        } catch (Exception ignored) { /* fall back to the app's own paste */ }
        ic.finishComposingText();
        composing = false;
        if (txt != null && txt.length() > 0) ic.commitText(txt.toString(), 1);
        else if (!ic.performContextMenuAction(android.R.id.paste)) flashSpace("Nothing copied yet");
    }

    @Override
    public void onUpdateSelection(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd,
                                  int candidatesStart, int candidatesEnd) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd);
        noteAppTook();
        try { selectionMoved(oldSelStart, oldSelEnd, newSelStart, newSelEnd); } catch (Throwable t) { saveProblem(t); }
    }

    private void selectionMoved(int oldSelStart, int oldSelEnd, int newSelStart, int newSelEnd) {
        keepTextSoon();
        boolean hadMeaning = meaningOffer != null;
        meaningOffer = null;
        if (newSelStart == 0 && newSelEnd == 0 && oldSelStart > 0) { notePendingWord(); shiftAfterDelete(); }      // the box was emptied (sent, cleared, all deleted): a new start
        // the cursor was moved by hand: forget the word we were tracking
        // with a font on, one typed letter is two characters long (a styled letter, or a letter plus its line), so the cursor moves by 2 per letter
        int step = fontOn() ? 2 : 1;
        boolean jumped = newSelStart != newSelEnd || Math.abs(newSelStart - oldSelStart) > step;
        // Some apps (browsers, web pages, search bars) report several typed letters as one big cursor move. That is her own typing, not a jump:
        // she typed a moment ago, or the tracked word still sits right before the cursor.
        if (jumped && newSelStart == newSelEnd) {
            if (System.currentTimeMillis() - lastTypeAt < 400) jumped = false;
            else if (word.length() > 0) {
                InputConnection jc = getCurrentInputConnection();
                if (jc != null && wordIsThere(jc, word.toString())) jumped = false;
            }
        }
        if (jumped) mend.forgetNow();
        if (jumped && System.currentTimeMillis() - justEndedAt > 400) justEnded = "";
        if (jumped) { token.setLength(0); lastWord = ""; if (numTyped.length() > 0) { numTyped.setLength(0); paintSugs(); } }
        if (word.length() > 0 && jumped) {
            word.setLength(0);
            computeRepair();
            if (newSelStart == newSelEnd) computeMeaning();             // the tapped word's meaning also comes when her last word had no space after it
            paintSugs();
            paintCands();
        } else if (jumped && newSelStart == newSelEnd) {
            computeRepair();
            computeMeaning();
            if (sugRow != null) paintSugs();        // text was pasted or the cursor moved: a sum before the cursor gets its answer
            paintCands();
        } else if (!repairList.isEmpty() && !jumped && repairAutoWord == null) {
            // the cursor moved one step inside the text: the choices follow the word it stands in now.
            // (The row for a doubtful word of the dictation stays: the dictation's own text update used to wipe it the moment it appeared.
            //  Typing, deleting, a pick or "keep" ends it: see clearRepair.)
            computeRepair();
            if (sugRow != null) paintSugs();
            paintCands();
        } else if (hadMeaning || (jumped && newSelStart != newSelEnd)) {
            if (newSelStart != newSelEnd) computeMeaning();             // one word was marked: its meaning
            if ((hadMeaning || meaningOffer != null) && sugRow != null) paintSugs();
        }
    }

    /** She types or deletes: the offer to repair a word is over. True when there was one. */
    private boolean clearRepair() {
        if (repairList.isEmpty() && repairAutoWord == null && suspectWords.isEmpty()) return false;
        repairList = new ArrayList<>();
        repairAutoWord = null;
        suspectWords.clear();
        suspectChoices.clear();
        return true;
    }

    /**
     * Switches the typing layout. A word being typed in English letters follows the switch, like Gboard:
     * type "ami", tap Bangla and it becomes the Bangla word, tap Hindi for the Hindi word, tap English to keep "ami".
     */
    private void setLayoutTo(int nl) {
        if (nl == layout) return;
        InputConnection ic = getCurrentInputConnection();
        boolean toPhonetic = nl == 1 || nl == 2;
        if (ic != null) {
            if (layout == 0 && toPhonetic) {
                String raw = word.toString();                 // letters typed on the English keys
                if (!raw.isEmpty() && wordIsThere(ic, raw)) {
                    ic.deleteSurroundingText(shown(raw).length(), 0);      // (in a font one letter is two characters long)
                    word.setLength(0);
                    fixTyped = null;
                    phon.append(raw);
                    ic.setComposingText(phon.toString(), 1);
                }
            } else if ((layout == 1 || layout == 2) && nl == 0) {
                String raw = phon.toString();                 // letters waiting to become Bangla/Hindi: keep them as English
                if (!raw.isEmpty()) {
                    phon.setLength(0);
                    candJob++;
                    cands = new ArrayList<>();
                    candFor = "";
                    ic.commitText(raw, 1);
                    word.append(raw);
                }
            } else if (!toPhonetic && phon.length() > 0) {
                flushPhon(false);
            }
        }
        layout = nl;
        scriptShift = false;
        if (nl >= 3) word.setLength(0);
        prefs().edit().putInt("layout", layout).apply();
        if (phon.length() > 0) { candJob++; askSuggestions(); }   // new language: fetch its words for the same letters
        buildKeysSoon();
        flashSpace(LAYOUT_NAME[layout]);
    }

    private TextView layoutKey() {
        TextView k = makeKey(LAYOUT_KEY[layout], 1.4f, cFn, cInk, layout == 0 ? 14 : 15);
        onPress(k, cFn, new Runnable() { @Override public void run() {
            int was = layout;
            setLayoutTo((layout + 1) % LAYOUT_KEY.length);
            if (was != 0 && layout == 0) {                        // version 144: back on the English keys, the English sentences of the message are put right
                boolean wasListening = listening;
                if (wasListening) stopListening(null);            // (the voice text still being shown must be finished first)
                fixMessage(false);
                if (wasListening) startListening();
            }
        } });
        return k;
    }

    /** Emoji, language, comma, space, full stop, enter. */
    private void bottomRowRest(LinearLayout r4, boolean letters) {
        r4.addView(emojiKey());
        r4.addView(layoutKey());
        if (letters) r4.addView(charKey(","));
        spaceKey = makeKey("", letters ? 5f : 6f, cKey, cMuted, 13);
        spaceKey.setEllipsize(TextUtils.TruncateAt.START);
        spaceKey.setOnTouchListener(new View.OnTouchListener() {
            private final Runnable longHold = new Runnable() {
                @Override public void run() { spaceHeld = false; showPicker(); }
            };
            @Override public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    lastKeyAt = android.os.SystemClock.uptimeMillis();
                    spaceHeld = true;
                    spaceHold = longHold;
                    face(v, pressedOf(cKey));
                    tick(v);
                    handler.postDelayed(longHold, 600);
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    handler.removeCallbacks(longHold);
                    face(v, cKey);
                    boolean due = spaceHeld;
                    spaceHeld = false;
                    if (a == MotionEvent.ACTION_UP && due) typeSpaceTimed();
                }
                return true;
            }
        });
        r4.addView(spaceKey);
        r4.addView(charKey("."));
        TextView enter = makeKey("⏎", 1.5f, cAcc, cOnAcc, 20);
        onPress(enter, cAcc, new Runnable() { @Override public void run() { onEnter(); } });
        r4.addView(enter);
        enterKey = enter;
        paintEnter();
    }

    private TextView enterKey;

    // ---------- one-time codes (OTP) offered by Android above the keys ----------
    private LinearLayout otpRow;   // Android's own suggestions; hidden when there are none
    private LinearLayout smsRow;   // the code read from SMS; separate so Android's updates never wipe it
    private SharedPreferences.OnSharedPreferenceChangeListener smsWatch;
    private String curApp = "";   // the app whose box is open now
    private volatile java.util.HashMap<String, List<String>> contactNums = new java.util.HashMap<>();   // phone book name -> numbers, memory only
    private HorizontalScrollView contactScroll;   // full phone book names for the word being typed
    private LinearLayout contactBox;
    private boolean fixPrompt;                                  // the corrected word is only offered, the text was not changed
    private String fixShownTyped, fixShownDone;                 // the last auto-correct, kept in the top row
    private final boolean[] slotFix = new boolean[3];            // slot 0 = her original word, slot 1 = the corrected word
    private String lastWord = "";          // the word before the cursor position (for next-word suggestions)
    private int usageEdits;
    private final boolean[] slotNext = new boolean[3];   // this slot holds a predicted next word

    private void saveUsage() {
        usageEdits = 0;
        // sorting and writing thousands of words and phrases took the keys away for a moment every 25 words: done off the keys now
        new Thread(new Runnable() { @Override public void run() {
            try {
                long m0 = android.os.SystemClock.uptimeMillis();
                usagePrefs().edit().putString("usage", Words.exportUsage()).apply();
                noteMemorySave(android.os.SystemClock.uptimeMillis() - m0);
            } catch (Throwable t) { saveProblem(t); }
        } }).start();
    }

    // her own phone numbers: typed in the Bolchi app, plus the "Me" card of the phone book
    private String[] myNumbers = new String[0];
    private volatile String[] meNumbers = new String[0];
    private boolean calcHasEq;                                 // the sum in the text already ends with "="
    private String moneyFor = "";

    /** "10rs" becomes the amount she tapped, e.g. "$0.11". */
    private void pickMoney(String val) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || val.isEmpty() || token.length() == 0) return;          // a second tap on the same chip
        String typed = shown(token.toString());
        CharSequence b = ic.getTextBeforeCursor(typed.length(), 0);
        int[] cur = new int[1];
        String old = boxText(ic, cur);
        boolean there = b != null && b.toString().equals(typed);
        ic.beginBatchEdit();
        if (there) ic.deleteSurroundingText(typed.length(), 0);
        else ic.commitText(" ", 1);
        ic.commitText(val + " ", 1);
        ic.endBatchEdit();
        pickedSpace = true;
        if (there && old != null && cur[0] >= typed.length()) {             // version 161: backspace right after it brings her own text back
            sfOld = old;
            sfNew = old.substring(0, cur[0] - typed.length()) + val + " " + old.substring(cur[0]);
            sfCursor = cur[0];
            sfCursorNew = cur[0] - typed.length() + val.length() + 1;
            sfAt = System.currentTimeMillis();
            smartDone = sfNew.substring(Math.max(0, sfCursorNew - 160), sfCursorNew).trim();
        }
        token.setLength(0);
        numTyped.setLength(0);
        resetWord();
        paintSugs();
    }

    // ---------- the phone's other guesses for each spoken word ("phone" / "font") ----------
    private long lastVoiceAt;
    private String roundTail = "";
    private static final class Heard { String[] words; List<List<String>> alts = new ArrayList<>(); }
    private final List<Heard> heardRecent = new ArrayList<>();

    private static String bare(String t) { return t.replaceAll("^[^A-Za-z']+|[^A-Za-z']+$", "").toLowerCase(java.util.Locale.ROOT); }

    /** Keeps, for every word of what was just written, the different words the speech engine thought of at the same place (only when the guesses have the same number of words). */
    private void rememberAlternatives(Bundle results, String said) {
        try {
            ArrayList<String> l = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (l == null || l.size() < 2 || said == null) return;
            String[] base = said.trim().split("\\s+");
            Heard h = new Heard();
            h.words = new String[base.length];
            for (int i = 0; i < base.length; i++) { h.words[i] = bare(base[i]); h.alts.add(new ArrayList<String>()); }
            boolean any = false;
            for (int k = 1; k < l.size(); k++) {
                String alt = l.get(k);
                if (alt == null) continue;
                if (mode == MODE_EN) alt = Spoken.fix(alt);
                alt = Spoken.dedupe(alt, mode == MODE_EN);
                String[] t = convert(alt).trim().split("\\s+");
                if (t.length != base.length) continue;
                for (int i = 0; i < t.length; i++) {
                    String w = bare(t[i]);
                    if (w.length() < 2 || w.equals(h.words[i]) || h.alts.get(i).contains(w) || !w.matches("[a-z']+")) continue;
                    h.alts.get(i).add(w);
                    any = true;
                }
            }
            if (!any) return;
            heardRecent.add(h);
            while (heardRecent.size() > 8) heardRecent.remove(0);
        } catch (Throwable ignored) { /* the guesses are a help only */ }
    }

    /** The speech engine's other guesses for this word, newest sentence first. */
    private List<String> heardAlternatives(String w) {
        List<String> out = new ArrayList<>();
        String l = w.toLowerCase(java.util.Locale.ROOT);
        for (int r = heardRecent.size() - 1; r >= 0 && out.size() < 5; r--) {
            Heard h = heardRecent.get(r);
            for (int i = 0; i < h.words.length; i++) {
                if (!h.words[i].equals(l)) continue;
                for (String a : h.alts.get(i)) if (!out.contains(a)) out.add(a);
            }
        }
        return out;
    }

    // ---------- after speaking: the keyboard itself points at a doubtful English word and offers the right ones ----------
    private final List<String> suspectWords = new ArrayList<>();
    private final List<List<String>> suspectChoices = new ArrayList<>();
    private String repairAutoWord;        // set while the row shows choices for a doubtful word of the dictation (no tap into the text needed)

    /** Looks through the sentence just written for English-sounding words that are no English word, and queues them with the choices. */
    private void findSuspects(String said) {
        try {
            suspectWords.clear();
            suspectChoices.clear();
            if (!Words.ready || said == null) return;
            for (String tok : said.trim().split("\\s+")) {
                String w = bare(tok);
                if (w.length() < 4 || !w.matches("[a-z']+") || suspectWords.contains(w)) continue;
                if (Words.inDictionary(w) || Words.known(w) || Words.isDesi(w) || Words.inBanglish(w) || desiWithEnding(w)) continue;
                List<String> c = new ArrayList<>();
                for (String e : heardAlternatives(w)) if (Words.inDictionary(e) && !c.contains(e)) c.add(e);
                // A word is pointed at only with a real sign that it was meant as English: the phone itself also heard an English word there, or the
                // spelling sounds exactly like one English word ("myanejment"). A loose likeness is not enough: on ordinary Bengali it flagged about one
                // word in every sentence ("tarpor ? trooper", "matha ? martha").
                String sure = Words.soundAlike(w);
                if (sure != null && !c.contains(sure)) c.add(0, sure);
                if (c.isEmpty()) continue;
                for (String e : Words.englishFor(w, 4)) {
                    char a = Character.toLowerCase(e.charAt(0)), b = w.charAt(0);
                    boolean sameStart = a == b || (a == 'c' && b == 'k') || (a == 'k' && b == 'c') || (a == 'f' && b == 'p');
                    if (sameStart && !c.contains(e.toLowerCase()) && !e.equalsIgnoreCase(w)) c.add(e);
                }
                if (c.isEmpty()) continue;
                suspectWords.add(w);
                suspectChoices.add(c.size() > 6 ? new ArrayList<>(c.subList(0, 6)) : c);
                if (suspectWords.size() >= 4) break;
            }
            showSuspect();
        } catch (Throwable ignored) { /* a help only */ }
    }

    /** A Bengali / Hindi word with an ending on it ("barir", "bajarer", "ghorte"): the word before the ending is known, so it is no English word. */
    private static boolean desiWithEnding(String w) {
        for (String end : new String[]{"gulo", "der", "er", "te", "ke", "ta", "ti", "ra", "r", "e"}) {
            if (w.length() < end.length() + 3 || !w.endsWith(end)) continue;
            String stem = w.substring(0, w.length() - end.length());
            if (Words.isDesi(stem) || (Words.known(stem) && !Words.inDictionary(stem))) return true;
        }
        return false;
    }

    /** Puts the first queued doubtful word in the row (or clears the row when none is left). */
    private void showSuspect() {
        if (suspectWords.isEmpty()) {
            if (repairAutoWord != null) { repairAutoWord = null; repairList = new ArrayList<>(); }
        } else {
            repairAutoWord = suspectWords.get(0);
            repairList = new ArrayList<>(suspectChoices.get(0));
        }
        handler.post(new Runnable() { @Override public void run() {
            try { paintSugs(); paintCands(); } catch (Exception ex) { saveProblem(ex); }
        } });
    }

    /** "keep": this word is right (Bengali, a name ...): it is remembered as hers and never pointed at again. */
    private void keepSuspect() {
        if (repairAutoWord != null) { try { keep(repairAutoWord); flashSpace("Remembered \u201C" + repairAutoWord + "\u201D"); } catch (Throwable ignored) { } }
        nextSuspect();
    }

    private void nextSuspect() {
        if (!suspectWords.isEmpty()) { suspectWords.remove(0); suspectChoices.remove(0); }
        showSuspect();
    }

    private static int lastWordAt(String text, String word) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(?<![A-Za-z'])" + java.util.regex.Pattern.quote(word) + "(?![A-Za-z'])",
                java.util.regex.Pattern.CASE_INSENSITIVE).matcher(text);
        int at = -1;
        while (m.find()) at = m.start();
        return at;
    }

    /** Replaces the doubtful word wherever it stands in the text before the cursor, then puts the cursor back where it was. */
    private void applyRepairAt(String word, String eng) {
        learnVoiceFix(word, eng);
        InputConnection ic = getCurrentInputConnection();
        if (ic != null && eng != null && !eng.isEmpty()) {
            try {
                android.view.inputmethod.ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
                if (et != null && et.text != null) {
                    String t = et.text.toString();
                    int cur = Math.min(t.length(), et.selectionStart);
                    int idx = lastWordAt(t.substring(0, cur), word);
                    if (idx >= 0) {
                        String was = t.substring(idx, idx + word.length());
                        String put = Words.matchCase(was, eng);
                        int abs = et.startOffset + idx;
                        int back = et.startOffset + cur + put.length() - word.length();
                        ic.beginBatchEdit();
                        ic.setSelection(abs, abs + word.length());
                        ic.commitText(put, 1);
                        ic.setSelection(back, back);
                        ic.endBatchEdit();
                        spokenAll.setLength(0);          // the text was changed by hand: the AI fix leaves it alone
                        stopTail = "";
                    }
                }
            } catch (Throwable ex) { saveProblem(ex); }
        }
        nextSuspect();
    }

    // ---------- tap a word to repair it: the English word an English-sounding spelling was meant to be ("myanejment" -> "management") ----------
    private List<String> repairList = new ArrayList<>();
    private int repairPre, repairSuf;

    /** Looks at the word the cursor stands in (after she tapped into the text or finished speaking) and finds English words it may have been meant to be. */
    private void computeRepair() {
        if (repairAutoWord != null) return;          // the keyboard is already showing choices for a word of the dictation
        repairList = new ArrayList<>();
        try {
            // (while the microphone is on, a tap right after a sentence is still part of the dictation: wait a moment)
            if (!Words.ready || composing || (listening && System.currentTimeMillis() - lastVoiceAt < 1500)
                    || word.length() > 0 || phon.length() > 0 || noFix || fontOn() || System.currentTimeMillis() - lastTypeAt < 700) return;
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            CharSequence tb = ic.getTextBeforeCursor(30, 0), ta = ic.getTextAfterCursor(30, 0);
            String before = tb == null ? "" : tb.toString(), after = ta == null ? "" : ta.toString();
            int pre = 0, suf = 0;
            while (pre < before.length() && isWordChar(before.charAt(before.length() - 1 - pre))) pre++;
            while (suf < after.length() && isWordChar(after.charAt(suf))) suf++;
            if (pre + suf < 2 || pre + suf > 24) return;
            String w = before.substring(before.length() - pre) + after.substring(0, suf);
            if (hasBengali(w) || hasDevanagari(w)) return;     // a word in Bengali / Hindi script has no English choices (saving is the permanent star button)
            List<String> c = new ArrayList<>(heardAlternatives(w));          // what the phone heard instead ("font" for "phone")
            if (!Words.inDictionary(w) && !Words.known(w) && !Words.isDesi(w))
                for (String e : Words.englishFor(w, 4)) if (!c.contains(e) && !e.equalsIgnoreCase(w)) c.add(e);
            if (c.size() > 7) c = new ArrayList<>(c.subList(0, 7));
            if (c.isEmpty()) return;
            repairList = c;
            repairPre = pre;
            repairSuf = suf;
        } catch (Throwable ignored) { repairList = new ArrayList<>(); }
    }

    private static boolean isWordChar(char c) {
        return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || c == '\'' || (c >= '\u0900' && c <= '\u09FF' && c != '\u0964' && c != '\u0965');     // Latin, Devanagari, Bengali
    }

    /** One tap: the word under the cursor becomes the English word. */
    private void applyRepair(String eng) {
        if (repairAutoWord != null) { applyRepairAt(repairAutoWord, eng); return; }
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || eng == null || eng.isEmpty()) return;
        try {
            CharSequence tb = ic.getTextBeforeCursor(repairPre, 0), ta = ic.getTextAfterCursor(repairSuf, 0);
            learnVoiceFix((tb == null ? "" : tb.toString()) + (ta == null ? "" : ta.toString()), eng);
        } catch (Throwable ignored) { /* not remembered */ }
        ic.beginBatchEdit();
        ic.deleteSurroundingText(repairPre, repairSuf);
        ic.commitText(eng, 1);
        ic.endBatchEdit();
        repairList = new ArrayList<>();
        word.setLength(0);
        stopTail = "";
        paintSugs();
        paintCands();
    }

    /** Puts a word into memory: it is hers (never flagged), counts as used often (offered first, and the spelling of it is kept in dictation). */
    private void saveWordToMemory(String w) {
        try {
            boolean bn = hasBengali(w), hi = !bn && hasDevanagari(w);
            if (bn || hi) {
                // a word in Bengali / Hindi script: tied to the Latin letters of its sound, so those letters bring it first (and space writes it)
                String letters = (bn ? Translit.toBanglish(w) : HindiTranslit.toHinglish(w));
                letters = letters == null ? "" : letters.trim().toLowerCase(java.util.Locale.ROOT);
                if (letters.length() >= 2 && letters.matches("[a-z']+")) {
                    rememberPickFor(bn ? 1 : 2, letters, w);
                    Words.ensureUsed(letters, 3);
                    romanOfSaved.put(w, letters);
                    flashSpace("Saved \u201C" + w + "\u201D");
                }
                return;
            }
            keep(w);
            for (int i = 0; i < 3; i++) Words.record("", w);
            usageEdits += 3;
            if (usageEdits >= 25) saveUsage();
            flashSpace("Saved \u201C" + w + "\u201D");
        } catch (Throwable ignored) { /* a help only */ }
    }

    private boolean slotMoney;                                // the word row holds a typed amount of money in other currencies
    private long ratesAskedAt;

    /** Fetches today's currency rates in the background (at most once a minute), then paints the word row again. */
    private void fetchRatesSoon() {
        if (System.currentTimeMillis() - ratesAskedAt < 60 * 1000L) return;
        ratesAskedAt = System.currentTimeMillis();
        new Thread(new Runnable() { @Override public void run() {
            try {
                Converter.usdRates();
                handler.post(new Runnable() { @Override public void run() { try { paintSugs(); } catch (Exception ex) { saveProblem(ex); } } });
            } catch (Throwable ignored) { /* no internet: no money row this time */ }
        } }).start();
    }

    private final boolean[] slotCalc = new boolean[3];        // this slot holds the answer of the sum just typed
    private final boolean[] slotDate = new boolean[3];        // this slot holds today's date / the time
    private final boolean[] slotNum = new boolean[3];
    private final boolean[] slotNumFill = new boolean[3];     // this slot holds one of her numbers that completes the digits just typed
    private final StringBuilder numTyped = new StringBuilder();   // the digits typed in a row
    private int fieldClass;

    private static String digitsOf(String s) { return s.replaceAll("[^0-9]", ""); }

    /** Her numbers that begin with the digits typed (with or without +91), as saved. */
    private List<String> numbersStartingWith(String t) {
        List<String> out = new ArrayList<>();
        if (t.length() < 2) return out;
        for (String n : allMyNumbers()) {
            String d = digitsOf(n);
            String national = d.length() > 10 && d.startsWith("91") ? d.substring(d.length() - 10) : d;
            if ((d.startsWith(t) && d.length() > t.length()) || (national.startsWith(t) && national.length() > t.length())) out.add(n);
        }
        return out;
    }

    /** A strip is shown in number and phone boxes too, when she has saved numbers to offer. */
    private boolean numberStrip() {
        return page == PAGE_SYM1 && !noFix && (fieldClass == EditorInfo.TYPE_CLASS_NUMBER || fieldClass == EditorInfo.TYPE_CLASS_PHONE)
                && (!allMyNumbers().isEmpty() || (amountBox && fieldClass == EditorInfo.TYPE_CLASS_NUMBER && Smart.on(smartOff, Smart.AMOUNT)));       // an amount box: its size in lakh / crore is shown there
    }
    private static final java.util.Set<String> NUM_WORDS = new java.util.HashSet<>(java.util.Arrays.asList(
            "phone", "mobile", "number", "whatsapp", "contact", "mob", "cell", "tel", "num", "aadhaar", "aadhar", "adhar", "aadhaar", "adhaar", "aadhr", "uan", "account"));

    private List<String> allMyNumbers() {
        List<String> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (String n : myNumbers) { String d = n.replaceAll("[^0-9]", ""); if (!d.isEmpty() && seen.add(d)) out.add(n); }
        for (String n : meNumbers) { String d = n.replaceAll("[^0-9]", ""); if (!d.isEmpty() && seen.add(d)) out.add(n); }
        // a long number saved in "My words" (Aadhaar, PAN-like numbers, account numbers) counts too, even with spaces ("1234 5678 9012")
        for (String n : myWords) { String t = n.trim(); String d = t.replaceAll("[^0-9]", ""); if (d.length() >= 8 && t.replaceAll("[0-9 \\-]", "").isEmpty() && seen.add(d)) out.add(t); }
        return out;
    }

    // ---------- version 161: smart offers in the word row's place ----------
    // Tara (30 Dec): "smart features as many as you can pull. But not making the keyboard so clumsy" or slower. So: one offer at a time, no new button, no new row, only after a finished word,
    // a number or a spoken sentence, and nothing changes without her tap. The rules are in Smart.java and the classes it calls (pure Java, tested on a PC).
    private String smartOff = "";                  // the kinds she switched off in the Bolchi app: ",sum,day,"
    private String textSeen;                       // the text before the cursor as contextWords() read it for this very paint: no extra question to the app
    private String smartText;                      // the text the last look was made for, and what it found
    private Smart.Offer smartLast;
    private String smartDone;                      // the text as a tap left it: nothing new is offered for it
    private long smartMinute;
    private String smartWhat;                      // the reminder or wrong day that is showing, and for how many words it has been
    private int smartShows;
    private boolean amountBox;                     // the box says that it wants an amount
    private static final Mend mend = new Mend();           // one for the whole process, like the word lists: Android makes a new keyboard object when she comes back from another keyboard
    private static volatile boolean mendReady;
    private String learnOffer, learnWrong;
    private long offerAt;
    private Smart.Offer spokenOffer;               // "Monday noy Tuesday": waits for her tap
    private Smart.Chip remindKept;                 // a reminder she did not tap before sending: stays for a moment in the empty box
    private String remindText = "";
    private long remindAt;

    private static boolean isUnit(String w) {
        switch (w.toLowerCase(java.util.Locale.ROOT)) { case "lakh": case "lakhs": case "lac": case "lacs": case "crore": case "crores": case "cr": case "koti": case "lokkho": case "hazar": case "hajar": case "thousand": return true; default: return false; }
    }

    private static final java.util.regex.Pattern OWN_UNIT = java.util.regex.Pattern.compile("([0-9\u09E6-\u09EF\u0966-\u096F][0-9\u09E6-\u09EF\u0966-\u096F,]*(?:\\.[0-9\u09E6-\u09EF\u0966-\u096F]+)?) ?(\u09B2\u09BE\u0996|\u09B2\u0995\u09CD\u09B7|\u0995\u09CB\u099F\u09BF|\u09B9\u09BE\u099C\u09BE\u09B0|\u0932\u093E\u0916|\u0915\u0930\u094B\u0921\u093C|\u0915\u0930\u094B\u095C|\u0915\u0930\u094B\u0921|\u0939\u091C\u093E\u0930|\u0939\u091C\u093C\u093E\u0930)?( ?)$");

    private Smart.Offer scriptOffer() {
        InputConnection ic = getCurrentInputConnection();
        CharSequence b = ic == null ? null : ic.getTextBeforeCursor(160, 0);
        if (b == null || b.length() < 3) return null;
        Smart.Offer o = smartFor(b.toString());
        if (o == null && Smart.on(smartOff, Smart.AMOUNT)) o = amountOffer();
        return o != null ? o : asTyped(b.toString());
    }

    /** Bengali or Hindi word -> the English letters she typed for it, so that "10% hike on 45000" is understood on the Bangla keys as well, where it stands as Bengali letters. In memory only. */
    private final java.util.LinkedHashMap<String, String> typedAs = new java.util.LinkedHashMap<String, String>() { @Override protected boolean removeEldestEntry(java.util.Map.Entry<String, String> e) { return size() > 200; } };

    private String typedLine, typedText;
    private Smart.Offer typedOffer;

    /** The offers for the line as she typed it. Only those that add something at the end, or change digits that stand the same in both. */
    private Smart.Offer asTyped(String t) {
        if (typedAs.isEmpty() || t.trim().equals(smartDone)) return null;
        String line = t.substring(t.lastIndexOf('\n') + 1);
        if (!hasBengali(line) && !hasDevanagari(line)) return null;
        StringBuffer b = new StringBuffer();
        java.util.regex.Matcher w = Rx.of("[\\u0900-\\u09FF\\u200C\\u200D]+").matcher(line);
        while (w.find()) { String l = typedAs.get(w.group()); w.appendReplacement(b, java.util.regex.Matcher.quoteReplacement(l == null ? w.group() : l)); }
        w.appendTail(b);
        String read = b.toString();
        if (read.equals(line)) return null;
        if (read.equals(typedLine) && t.equals(typedText)) return typedOffer;
        typedLine = read;
        typedText = t;
        typedOffer = null;
        Smart.Offer o = Smart.find(read, java.util.Calendar.getInstance(), smartOff, amountBox);
        if (o == null || o.base != null) return null;
        Smart.Offer n = new Smart.Offer(o.kind, t).read(o.read);
        n.warn = o.warn;
        for (Smart.Chip c : o.chips) if (c.whole == null && c.cut <= t.length() && c.cut <= read.length() && t.endsWith(read.substring(read.length() - c.cut))) n.add(c);
        if (n.chips.isEmpty() && !o.chips.isEmpty()) return null;                    // nothing left that can be written in the right place
        if (n.kind.equals(Smart.REMIND)) { remindKept = n.chips.get(0); remindText = read.trim(); remindAt = System.currentTimeMillis(); }
        return typedOffer = n;
    }

    /** The amount that ends right at the cursor; also written with Bengali or Hindi letters and digits. */
    private Smart.Offer amountOffer() {
        try {
            InputConnection ic = getCurrentInputConnection();
            CharSequence b = ic == null ? null : ic.getTextBeforeCursor(160, 0);
            if (b == null || b.length() < 3) return null;
            String t = b.toString();
            if (t.trim().equals(smartDone)) return null;
            java.util.regex.Matcher m = OWN_UNIT.matcher(t);
            String read = t;
            if (m.find() && (m.group(2) != null || hasBengali(m.group(1)) || hasDevanagari(m.group(1)))) {
                StringBuilder n = new StringBuilder(t.substring(0, m.start()));
                for (char c : m.group(1).toCharArray()) n.append(Character.isDigit(c) ? (char) ('0' + Character.digit(c, 10)) : c);
                String u = m.group(2);
                if (u != null) n.append(' ').append("\u09B2\u0932".indexOf(u.charAt(0)) >= 0 ? "lakh" : "\u0995\u0915".indexOf(u.charAt(0)) >= 0 ? "crore" : "hajar");
                read = n.append(m.group(3)).toString();
            }
            Amounts.Help h = Amounts.find(read, amountBox, false);
            if (h == null) return null;
            Smart.Offer o = new Smart.Offer(Smart.AMOUNT, t).read(h.read);
            for (String[] c : h.choices) o.add(Smart.Chip.write(c[0], Math.max(0, h.cut + t.length() - read.length()), c[1]));       // the same place in the text as it stands
            return o;
        } catch (Throwable e) { saveProblem(e); return null; }
    }

    private Smart.Offer smartFor(String t) {
        if (t == null) return null;
        try {
            Smart.Offer mine = waitingOffer(t);
            if (mine != null) return mine;
            if (spokenOffer != null) {
                if (lastTypeAt <= offerAt && !t.trim().isEmpty()) return spokenOffer;
                dropSpokenOffer();
            }
            if (learnOffer != null) {
                String own = learnOffer, wrong = learnWrong;
                String e = t.replaceAll("\\s+$", "");              // the row is painted again after the space and once more at rest: the offer stays until she types on (it never showed before, seen 31 Dec)
                if (e.endsWith(wrong) && t.length() - e.length() < 2) return new Smart.Offer(Smart.LEARN, t).read("Learned from you:").add(Smart.Chip.write(own, wrong.length() + t.length() - e.length(), own + " "));
                learnOffer = null;
            }
            if (t.trim().isEmpty()) {
                if (remindKept == null || System.currentTimeMillis() - remindAt > 30000) return null;
                return new Smart.Offer(Smart.REMIND, t).add(remindKept);
            }
            if (t.trim().equals(smartDone)) return null;
            smartDone = null;
            long minute = System.currentTimeMillis() / 60000;
            if (t.equals(smartText) && minute == smartMinute) return smartLast != null && smartLast.warn && smartLast.kind.equals(Smart.CONTACT) && numTyped.length() > 0 && !resting() ? null : smartLast;
            smartText = t;
            smartMinute = minute;
            smartLast = Smart.find(t, java.util.Calendar.getInstance(), smartOff, amountBox);
            if (smartLast != null && smartLast.kind.equals(Smart.REMIND)) { remindKept = smartLast.chips.get(0); remindText = t.trim(); remindAt = System.currentTimeMillis(); }
            else if (remindKept != null && !t.contains(remindText)) remindKept = null;
            if (smartLast != null && (smartLast.kind.equals(Smart.REMIND) || smartLast.kind.equals(Smart.DAY))) {
                // these stay true for the rest of the message: shown for four words, then the word suggestions come back (a reminder shows once more after sending)
                String what = smartLast.kind + (smartLast.kind.equals(Smart.DAY) ? smartLast.read : smartLast.chips.get(0).show);
                if (!what.equals(smartWhat)) { smartWhat = what; smartShows = 0; }
                if (++smartShows > 4) smartLast = null;
            } else if (smartLast == null && smartShows > 0 && t.trim().length() < 4) smartWhat = null;
            if (smartLast != null && smartLast.warn && smartLast.kind.equals(Smart.CONTACT) && numTyped.length() > 0 && !resting()) return null;       // the number is still being typed
            return smartLast;
        } catch (Throwable e) { saveProblem(e); return null; }
    }

    /** What stands after `seen` in the text now ("" or a space or mark typed since); null when the text is another one. Only the last 60 letters are compared. */
    private static String sameEnd(String now, String seen) {
        String s = seen.replaceAll("\\s+$", "");
        if (s.length() > 60) s = s.substring(s.length() - 60);
        for (int k = 0; k <= 3 && k <= now.length(); k++) {
            if (now.substring(0, now.length() - k).endsWith(s)) return now.substring(now.length() - k);
            if (k < now.length() && Character.isLetterOrDigit(now.charAt(now.length() - 1 - k))) return null;
        }
        return null;
    }

    private void showOffer(final Smart.Offer o) {
        contactBox.removeAllViews();
        if (!o.read.isEmpty()) {
            TextView lab = new TextView(this);
            lab.setText(o.read);
            lab.setTextColor(o.warn || o.chips.isEmpty() ? cInk : cMuted);
            lab.setTextSize(15);
            lab.setGravity(Gravity.CENTER);
            lab.setSingleLine(true);
            lab.setPadding(dp(8), 0, dp(10), 0);
            contactBox.addView(lab, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        }
        for (int i = 0; i < o.chips.size(); i++) {
            final Smart.Chip c = o.chips.get(i);
            TextView t = new TextView(this);
            t.setText(c.show);
            t.setTextColor(cInk);
            t.setTextSize(16);
            if (i == 0) t.setTypeface(Typeface.DEFAULT_BOLD);
            t.setGravity(Gravity.CENTER);
            t.setSingleLine(true);
            t.setPadding(dp(14), 0, dp(14), 0);
            t.setBackground(box(i == 0 ? cFn : cKey, 12));
            t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { tick(v); try { takeOffer(o, c); } catch (Throwable e) { saveProblem(e); } } });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
            lp.setMargins(0, 0, dp(4), 0);
            contactBox.addView(t, lp);
        }
        // an amount: what is only to read comes after what can be tapped, so the commas stand first
        if (o.kind.equals(Smart.AMOUNT) && !o.chips.isEmpty() && !o.read.isEmpty()) { View lab = contactBox.getChildAt(0); contactBox.removeViewAt(0); contactBox.addView(lab, 1); }
        contactScroll.scrollTo(0, 0);
        contactScroll.setVisibility(View.VISIBLE);
        if (sugRow != null) sugRow.setVisibility(View.GONE);
    }

    /** She tapped an offer. It is done only while the text it was made for still stands before the cursor; backspace right after it puts the old text back. */
    private void takeOffer(Smart.Offer o, Smart.Chip c) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (c.run != null) { c.run.run(); return; }
        if (c.at != null) { addToCalendar(c.at, remindText); remindKept = null; smartDone = o.seen.trim(); paintSugs(); return; }
        if (o == spokenOffer && c.whole == null) { dropSpokenOffer(); paintSugs(); return; }          // "keep both"
        if (listening && composing) return;                                                              // she is in the middle of the next sentence
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) { flashSpace("Tap beside the marked text first"); return; }
        CharSequence b = ic.getTextBeforeCursor(200, 0);
        if (c.whole != null) { takeSpoken(ic, o); return; }
        String extra = b == null ? null : sameEnd(b.toString(), o.seen);
        if (extra == null) { flashSpace("The text has changed"); smartText = null; paintSugs(); return; }
        if (b.length() > 0 && Character.isLetterOrDigit(b.charAt(b.length() - 1))) {
            CharSequence next = ic.getTextAfterCursor(1, 0);
            if (next != null && next.length() > 0 && Character.isLetterOrDigit(next.charAt(0))) { flashSpace("Put the cursor after the number"); return; }      // in the middle of a number: only its first half was read
        }
        int[] cur = new int[1];
        String old = boxText(ic, cur);
        String neu;
        int at;
        // `cut` was counted on the text as it was seen; a space or mark typed since then stays behind what is written
        int seenSpace = o.seen.length() - o.seen.replaceAll("\\s+$", "").length();
        int cut = Math.max(0, c.cut - seenSpace) + extra.length();
        boolean mark = !extra.trim().isEmpty() || extra.indexOf('\n') >= 0;       // a mark or a new line she typed since stays
        String put = mark ? c.put.replaceAll("\\s+$", "") + extra : c.put.endsWith(" ") ? c.put : c.put + extra;
        ic.beginBatchEdit();
        if (cut > 0) ic.deleteSurroundingText(cut, 0);
        ic.commitText(put, 1);
        ic.endBatchEdit();
        neu = old == null || cur[0] < cut ? null : old.substring(0, cur[0] - cut) + put + old.substring(cur[0]);
        at = cur[0] - cut + put.length();
        if (o.kind.equals(Smart.LEARN)) mend.taken(learnWrong);
        afterOffer(old, neu, cur[0], at);
    }

    /** The offer about a spoken sentence: "Monday noy Tuesday" changes what stood before it, "point one ..." becomes a list. Made from the text as it stands now: marks and corrections may have come since. */
    private void takeSpoken(InputConnection ic, Smart.Offer o) {
        int[] cur = new int[1];
        String old = boxText(ic, cur), neu = null;
        if (old == null || cur[0] != old.length()) { flashSpace("Put the cursor at the end first"); return; }
        String said = o.seen.substring(o.base.length());
        if (old.startsWith(o.base)) {
            String now = old.substring(o.base.length()), tail = "";
            boolean same = plainText(now).equals(plainText(said));
            if (!same && now.toLowerCase(java.util.Locale.ROOT).startsWith(said.toLowerCase(java.util.Locale.ROOT))) { same = true; tail = now.substring(said.length()); }       // an emoji or a pasted text came after it: that stays
            if (o.kind.equals(Smart.EDIT)) { if (same) neu = o.chips.get(0).whole + tail; }
            else {
                String l = SpeakList.find(now.trim());
                if (l == null && same) { l = SpeakList.find(said.trim()); if (l != null) l += tail; }
                if (l != null) {
                    StringBuilder x = new StringBuilder();
                    for (String line : l.split("\n")) x.append(x.length() == 0 ? "" : "\n").append(Words.ready ? SpokenGrammar.fixAll(line) : line);
                    neu = Smart.listed(o.base, x.toString());
                }
            }
        } else if (o.kind.equals(Smart.EDIT)) {
            String end = old.replaceAll("[\\s.?!]+$", "");         // the message before it was corrected in the meantime: the change is made in the corrected text
            if (end.toLowerCase(java.util.Locale.ROOT).endsWith(said.trim().toLowerCase(java.util.Locale.ROOT))) neu = VoiceEdit.apply(end.substring(0, end.length() - said.trim().length()).trim(), said.trim());
        }
        if (neu == null || neu.equals(old)) { flashSpace("The text has changed"); dropSpokenOffer(); paintSugs(); return; }
        ic.beginBatchEdit();
        ic.setSelection(0, old.length());
        ic.commitText(neu, 1);
        ic.endBatchEdit();
        forgetSpoken();                     // what the AI correction still waited to look at is not this text any more
        stopTail = "";
        handler.removeCallbacks(writeStop);
        stopDue = false;
        afterOffer(old, neu, cur[0], neu.length());
    }

    /** Without spaces and closing marks, in small letters: the timer or the correction may have put those in. */
    private static String plainText(String t) { return t.toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s.,?!\u0964\u2019']+", ""); }

    /** The text was changed by a tap: backspace right after it puts the old text back, and nothing new is offered for what was just written. */
    private void afterOffer(String old, String neu, int cursorOld, int cursorNew) {
        sfOld = neu == null ? null : old;
        sfNew = neu;
        sfCursor = cursorOld;
        sfCursorNew = cursorNew;
        sfAt = System.currentTimeMillis();
        dropSpokenOffer();
        clearRepair();
        resetWord();
        token.setLength(0);
        numTyped.setLength(0);
        lastWord = "";
        justEnded = "";
        pickedSpace = neu != null && cursorNew > 0 && cursorNew <= neu.length() && neu.charAt(cursorNew - 1) == ' ';
        lastTypeAt = System.currentTimeMillis();
        smartText = null;
        smartDone = neu == null ? null : neu.substring(Math.max(0, cursorNew - 160), cursorNew).trim();
        paintSugs();
        autoShift();
    }

    private final Runnable offerOver = new Runnable() { @Override public void run() { if (spokenOffer != null) { dropSpokenOffer(); paintSugs(); } } };

    private void dropSpokenOffer() {
        spokenOffer = null;
        handler.removeCallbacks(offerOver);
    }

    /** A sentence was just spoken and written: could it be meant as a change to the message, or as a list? Her words stay as they are until she taps. */
    private void offerSpoken(InputConnection ic, String said) {
        try {
            if (layout != 0 || plainField || uriBox || noFix || sugRow == null || said.length() > 1500) return;
            int[] cur = new int[1];
            String all = boxText(ic, cur);
            if (all == null || cur[0] != all.length() || !all.endsWith(said)) return;
            Smart.Offer o = toldOffer(said);
            if (o == null) o = Smart.spoken(all.substring(0, all.length() - said.length()), said, smartOff);
            if (o == null) return;
            clearRepair();
            spokenOffer = o;
            offerAt = System.currentTimeMillis();
            handler.removeCallbacks(offerOver);
            handler.postDelayed(offerOver, 15000);
            showOffer(o);
        } catch (Throwable e) { saveProblem(e); }
    }

    /** Opens the phone's calendar with the message as the title. Nothing is saved until she presses Save there. */
    private void addToCalendar(java.util.Calendar at, String title) {
        Intent i = new Intent(Intent.ACTION_INSERT, android.provider.CalendarContract.Events.CONTENT_URI);
        i.putExtra(android.provider.CalendarContract.EXTRA_EVENT_BEGIN_TIME, at.getTimeInMillis());
        i.putExtra(android.provider.CalendarContract.EXTRA_EVENT_END_TIME, at.getTimeInMillis() + 30 * 60000L);
        i.putExtra(android.provider.CalendarContract.Events.TITLE, title.length() > 120 ? title.substring(title.length() - 120) : title);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception e) { flashSpace("No calendar app opened"); }
    }

    // ---------- version 161: the smart tools page (a tab of the emoji panel), a lost message, a word's meaning ----------
    // Tara (30 Dec): "Add all starting from number to new with a guide how to use". No key and no row was added for them: the tools live on the page behind the emoji key, and what has to be offered at the
    // right moment uses the word row's place. Text goes to her AI service only after a tap on a line that says so.
    private static final Lost lost = new Lost();
    private static volatile boolean lostReady;
    /** Mail, team chat, AI chat and browsers: one box there serves many people or pages, so a text is only listed on the tools page, never offered by itself (chat apps too). */
    private static final java.util.Set<String> LIST_ONLY = new java.util.HashSet<>(java.util.Arrays.asList("com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider", "com.yahoo.mobile.client.android.mail",
            "com.microsoft.teams", "com.Slack", "com.google.android.apps.dynamite", "com.linkedin.android", "com.discord", "com.skype.raider", "us.zoom.videomeetings", "com.twitter.android", "com.reddit.frontpage", "com.anthropic.claude", "com.openai.chatgpt",
            "com.google.android.apps.bard", "com.google.android.googlequicksearchbox", "com.android.chrome", "com.chrome.beta", "com.sec.android.app.sbrowser", "org.mozilla.firefox", "com.microsoft.emmx", "com.brave.browser", "com.opera.browser",
            "com.opera.mini.native", "com.UCMobile.intl", "com.vivaldi.browser", "com.duckduckgo.mobile.android"));
    private String lostKey = "";                   // app and box a text is kept under; "" = nothing is kept here (password, private, number, search, code boxes)
    private String lostApp = "";
    private Lost.Text lostOffer;
    private boolean keepDue;
    private final Runnable keepText = new Runnable() { @Override public void run() {
        if (System.currentTimeMillis() - lastTypeAt < 900) { handler.postDelayed(this, 900); return; }        // still typing: look once she pauses, never at a key
        keepDue = false;
        keepTextNow();
    } };

    private File lostFile() { return new File(getNoBackupFilesDir(), "lost.json"); }

    private void lostBox(EditorInfo info, boolean restarting, String hint) {
        if (!restarting) { lostOffer = null; lost.newBox(); }
        boolean on = Smart.on(smartOff, Smart.LOST);
        if (!lostReady) {
            lostReady = true;
            try (java.io.InputStream in = new java.io.FileInputStream(lostFile())) { byte[] d = Sheet.bytes(in, 200000); if (d != null) lost.load(new String(d, "UTF-8"), System.currentTimeMillis()); } catch (java.io.FileNotFoundException ignored) { /* nothing kept */ } catch (Throwable t) { saveProblem(t); }
        }
        if (!on && !lost.all(System.currentTimeMillis()).isEmpty()) { lost.clear(); saveLost(); }
        boolean secret = noFix || privateBox || plainBox || hint.matches("(?s).*\\b(otp|pin|password|passcode|cvv|card|account number|account no|a/c|aadhaar|aadhar|pan|upi|search|caption|passphrase|phrase|recovery|code|cvc|secret|seed|licen[cs]e|passport)\\b.*");
        lostApp = curApp;
        lostKey = !on || secret ? "" : info.fieldId + "/" + info.inputType + "/" + hint.trim();
        if (lostKey.isEmpty() || restarting) return;
        if (lost.has(lostApp, lostKey)) keepTextSoon();          // is that text in the box again?
        // a box without a number of its own (web pages), or one for messages to somebody: it may be another page or another person now
        if (CHAT_APPS.contains(curApp) || LIST_ONLY.contains(curApp) || info.fieldId <= 0 || hint.matches("(?s).*\\b(message|chat|reply|comment)\\b.*")) return;
        Lost.Text t = lost.back(lostApp, lostKey, System.currentTimeMillis());
        if (t == null) return;
        InputConnection ic = getCurrentInputConnection();
        CharSequence b = ic == null ? null : ic.getTextBeforeCursor(2, 0), a = ic == null ? null : ic.getTextAfterCursor(2, 0);
        if (b != null && b.length() == 0 && (a == null || a.length() == 0)) lostOffer = t;
        else t.offered = false;
    }

    private void keepTextSoon() {
        if (keepDue || lostKey.isEmpty()) return;
        keepDue = true;
        handler.postDelayed(keepText, 1200);
    }

    private void keepTextNow() {
        if (lostKey.isEmpty()) return;
        try {
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
            String all = et != null && et.text != null && et.startOffset == 0 ? et.text.toString() : "";
            if (all.isEmpty()) {
                CharSequence b = ic.getTextBeforeCursor(Lost.MOST_LETTERS, 0), a = b == null ? null : ic.getTextAfterCursor(Lost.MOST_LETTERS, 0);
                if (b == null || a == null) return;             // the app does not answer (it may have closed): what is kept stays
                all = b.toString() + a;
            }
            if (lost.holds(lostApp, lostKey, all, System.currentTimeMillis())) saveLost();
        } catch (Throwable t) { saveProblem(t); }
    }

    /** She pressed the send key on this keyboard: nothing to bring back. */
    private void textSent() {
        if (!lostKey.isEmpty() && lost.holds(lostApp, lostKey, "", System.currentTimeMillis())) saveLost();
        handler.removeCallbacks(keepText);
        keepDue = false;
    }

    private void saveLost() {
        final String all = lost.save();
        final File f = lostFile();
        lostWriter.execute(new Runnable() { @Override public void run() {
            try {
                if (all.equals("[]")) { f.delete(); return; }
                try (java.io.FileOutputStream o = new java.io.FileOutputStream(f)) { o.write(all.getBytes("UTF-8")); }
            } catch (Throwable t) { saveProblem(t); }
        } });
    }
    private static final java.util.concurrent.ExecutorService lostWriter = java.util.concurrent.Executors.newSingleThreadExecutor();

    // ---------- version 164: "Rahul ke bolo ..." and "mone rakho ..." (Tara, 31 Dec: "1 Tell it whom to message", "7 Bolchi remembers") ----------
    // Both are only offers above the keys: an order to Bolchi can just as well be an ordinary message to somebody, so nothing happens before she taps, and typing on is always right.
    private volatile WhomTo.Book contactBook;         // phone book names that have a number, memory only
    private String toldNo = "";                       // the sentence she said no to
    private Smart.Offer toldNext;                     // the second question ("which number?"), as long as the sentence stands
    private String toldFor = "";
    private int tellJob;

    /** Where the last sentence of a text starts. */
    private static int lastSentence(String t) {
        int e = t.length();
        while (e > 0 && !Character.isLetterOrDigit(t.charAt(e - 1))) e--;
        int s = 0;
        for (int i = 0; i < e; i++) {
            char c = t.charAt(i);
            if (c == '\n' || (c == '.' || c == '?' || c == '!' || c == '\u0964') && i + 1 < e && Character.isWhitespace(t.charAt(i + 1)) && !(c == '.' && i > 1 && i < 200 && t.substring(Math.max(0, i - 3), i).matches("(?i).*\\b(dr|mr|mrs|ms|rs|st|no)"))) s = i + 1;
        }
        while (s < e && Character.isWhitespace(t.charAt(s))) s++;
        return s;
    }

    /** Where an order to write to somebody starts: the last sentence, or one before it on the same line ("Rahul ke bolo kal meeting ache. Report ta niye aste": Speak puts full stops in by itself). -1 = none. */
    private int orderStart(String t) {
        int from = lastSentence(t);
        for (int i = 0; i < 8; i++) {
            String s = t.substring(from).trim();
            if (WhomTo.find(hasBengali(s) || hasDevanagari(s) ? Train.letters(s) : s, contactBook) != null) return from;
            if (from == 0) return -1;
            String b = t.substring(0, from).trim();
            int n = lastSentence(b);
            if (n >= from || t.substring(n, from).indexOf('\n') >= 0) return -1;             // another line is another message
            from = n;
        }
        return -1;
    }

    /** Her text up to the cursor, when the cursor stands at the end of what she writes and nothing is marked; null otherwise: half a sentence is never taken for the whole. */
    private String upToHere() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return null;
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) { flashSpace("Tap beside the marked text first"); return null; }
        int[] cur = new int[1];
        String all = boxText(ic, cur);
        if (all == null) return null;
        int e = all.indexOf('\n', cur[0]);
        if (!all.substring(cur[0], e < 0 ? all.length() : e).trim().isEmpty()) { flashSpace("Put the cursor at the end first"); return null; }
        return all.substring(0, cur[0]);
    }

    private Smart.Offer toldOffer(final String t) {
        if (noFix || privateBox || t.length() < 8) return null;
        boolean whom = contactBook != null && Smart.on(smartOff, Smart.WHOM), keep = Smart.on(smartOff, Smart.KEEP);
        if (!whom && !keep) return null;
        int from = whom ? orderStart(t) : -1;
        final boolean order = from >= 0;
        if (!order) from = lastSentence(t);
        String s = t.substring(from).trim();
        if (s.length() < 6 || !toldNo.isEmpty() && s.startsWith(toldNo)) return null;
        if (toldNext != null) { if (s.equals(toldFor)) return toldNext; toldNext = null; }
        String roman = hasBengali(s) || hasDevanagari(s) ? Train.letters(s) : s;
        if (order) {
            WhomTo.Hit h = WhomTo.find(roman, contactBook);
            if (h != null) return whomOffer(t, s, h);
        }
        return keep ? keepOffer(t, from, s, roman) : null;
    }

    private Smart.Chip toldCross(final String s) { return Smart.Chip.run("\u2715", new Runnable() { @Override public void run() { toldNo = s.replaceAll("[\\s.?!\u0964]+$", ""); toldNext = null; dropSpokenOffer(); paintSugs(); } }); }

    private Smart.Offer whomOffer(String t, final String s, WhomTo.Hit h) {
        final boolean ai = Converter.hasOwn(prefs().getString("aikey", ""));
        int many = h.say.split("[.?!\u0964]+\\s+(?=\\S)").length;
        Smart.Offer o = new Smart.Offer(Smart.WHOM, t).read((h.near ? "Do you mean? " : "") + (many > 1 ? (ai ? "AI writes all " : "Write all ") + many + " sentences to:" : ai ? "AI writes it to:" : "Write it to:"));
        for (final String name : h.names) o.chips.add(Smart.Chip.run(name, new Runnable() { @Override public void run() { whichNumber(name, s, ai); } }));
        if (ai && h.names.size() == 1) o.chips.add(Smart.Chip.run("In my words, no AI", new Runnable() { @Override public void run() { whichNumber(h.names.get(0), s, false); } }));
        o.chips.add(toldCross(s));
        return o;
    }

    private void whichNumber(final String name, final String s, final boolean ai) {
        final List<String> ok = new ArrayList<>();
        List<String> all = contactNums.get(name);
        if (all != null) for (String n : all) { String d = WhomTo.number(n); if (d != null && !ok.contains(d)) ok.add(d); }
        if (ok.size() < 2) { tell(name, ok.isEmpty() ? "" : ok.get(0), s, ai); return; }
        Smart.Offer o = new Smart.Offer(Smart.WHOM, s).read(name + ":");
        for (final String d : ok) o.chips.add(Smart.Chip.run("+" + d, new Runnable() { @Override public void run() { tell(name, d, s, ai); } }));
        o.chips.add(toldCross(s));
        dropSpokenOffer();
        toldNext = o;
        toldFor = s;
        showOffer(o);
    }

    /** The order as it stands in the box now: {where it starts, what is to be said}; null when it is not there any more. */
    private Object[] order(String name) {
        String b = contactBook == null ? null : upToHere();
        int from = b == null ? -1 : orderStart(b);
        if (from < 0) return null;
        String s = b.substring(from).trim();
        WhomTo.Hit h = WhomTo.find(hasBengali(s) || hasDevanagari(s) ? Train.letters(s) : s, contactBook);
        return h == null || !h.names.contains(name) ? null : new Object[]{from, h.say};
    }

    private void tell(final String name, final String number, String s, boolean ai) {
        dropSpokenOffer();
        toldNext = null;
        if (listening) stopListening(null);
        Object[] o = order(name);
        if (o == null) { if (spaceText == null) flashSpace("The text has changed"); paintSugs(); return; }
        final String say = (String) o[1];
        if (!ai) { openChat(name, number, Character.toUpperCase(say.charAt(0)) + say.substring(1)); return; }
        final String key = prefs().getString("aikey", ""), how = Smart.on(smartOff, Smart.LIKE) ? LikeActivity.samples(this) : "";
        final int j = ++tellJob;
        Smart.Offer w = new Smart.Offer(Smart.WHOM, s).read("Writing to " + name + "\u2026");
        toldNext = w;
        toldFor = s;
        showOffer(w);
        new Thread(new Runnable() { @Override public void run() {
            String r = null, bad = null;
            try { r = AiHelp.message(name, say, how, key); } catch (Throwable t) { if (!(t instanceof Converter.UserMessage)) saveProblem(t); bad = AiHelp.why(t); }
            final String out = r, why = bad;
            handler.post(new Runnable() { @Override public void run() {
                if (j != tellJob) return;
                toldNext = null;
                Object[] now = order(name);
                if (now == null || !say.equals(now[1])) { paintSugs(); return; }             // she went on writing, or another box is open
                if (why != null) { flashSpace(why); paintSugs(); return; }
                if (out == null) flashSpace("In your own words: the AI changed them too much");
                openChat(name, number, out != null ? out : Character.toUpperCase(say.charAt(0)) + say.substring(1));
            } });
        } }).start();
    }

    /** Opens the chat with the message in its box. She reads it and taps Send herself; nothing is sent from here. The order goes out of the box it was given in. */
    private void openChat(String name, String number, String message) {
        Object[] o = order(name);
        for (String app : new String[]{"com.whatsapp", "com.whatsapp.w4b"}) {
            try {
                Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/" + number + "?text=" + Uri.encode(message)));      // without a number WhatsApp asks whom to
                i.setPackage(app);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                if (o != null) cutOut((Integer) o[0]);
                return;
            } catch (android.content.ActivityNotFoundException e) { /* the other WhatsApp */ }
        }
        flashSpace("WhatsApp did not open");
        paintSugs();
    }

    /** Takes out what stands from `from` to the cursor; backspace right after brings it back. */
    private void cutOut(int from) {
        InputConnection ic = getCurrentInputConnection();
        int[] cur = new int[1];
        String old = ic == null ? null : boxText(ic, cur);
        if (old == null || from > cur[0]) return;
        ic.deleteSurroundingText(cur[0] - from, 0);
        afterOffer(old, old.substring(0, from) + old.substring(cur[0]), cur[0], from);
    }

    private Smart.Offer keepOffer(final String t, final int from, final String s, String roman) {
        final Facts facts = FactsActivity.facts(this);
        final String f = Facts.asked(roman);
        if (f != null) {
            if (Facts.secret(f)) { Smart.Offer o = new Smart.Offer(Smart.KEEP, t).read("Not kept: this is no safe place for passwords or bank numbers"); o.chips.add(toldCross(s)); return o; }
            Smart.Offer o = new Smart.Offer(Smart.KEEP, t);
            o.chips.add(Smart.Chip.run("Remember \u201C" + start(f, 34) + "\u201D", new Runnable() { @Override public void run() {
                String b = upToHere();
                if (b == null) return;
                int at = lastSentence(b);
                String now = b.substring(at).trim(), fact = now == null ? null : Facts.asked(hasBengali(now) || hasDevanagari(now) ? Train.letters(now) : now);
                if (fact == null || Facts.secret(fact)) { flashSpace("The text has changed"); paintSugs(); return; }
                if (listening) stopListening(null);
                facts.keep(fact, System.currentTimeMillis());
                FactsActivity.save(BolchiIME.this);
                cutOut(at);
                flashSpace("Bolchi remembers it");
            } }));
            o.chips.add(toldCross(s));
            return o;
        }
        final List<String[]> all = facts.answers(roman);
        if (all.isEmpty()) return null;
        final String[] a = all.get(0);
        Smart.Offer o = new Smart.Offer(Smart.KEEP, t).read("You told me:");
        boolean asked = a[2].equals("?");
        for (String[] x : all) o.chips.add(Smart.Chip.write(start(all.size() > 1 ? x[1] : x[0], 40), asked ? t.length() - from : 0, (asked ? "" : " ") + x[0] + " "));
        final java.util.Calendar day = all.size() > 1 ? null : Facts.day(a[0], java.util.Calendar.getInstance());
        if (day != null) o.chips.add(Smart.Chip.run("Remind me", new Runnable() { @Override public void run() { day.set(java.util.Calendar.HOUR_OF_DAY, 9); addToCalendar(day, a[1]); } }));
        o.chips.add(toldCross(s));
        return o;
    }

    /** Offers that wait for the right box: a lost message, words from a photo. */
    private Smart.Offer waitingOffer(String t) {
        Smart.Offer told = toldOffer(t);
        if (told != null) return told;
        final String[] h = Handoff.waiting();
        if (h != null && lastTypeAt < Handoff.since()) {            // once she types it waits on the tools page instead
            Smart.Offer o = new Smart.Offer(Smart.PHOTO, t).read(h[0]);
            o.chips.add(Smart.Chip.run("Put in \u201C" + start(h[1], 18) + "\u201D", new Runnable() { @Override public void run() { if (putIn(h[1])) Handoff.done(); } }));
            o.chips.add(Smart.Chip.run("\u2715", new Runnable() { @Override public void run() { Handoff.done(); paintSugs(); } }));
            return o;
        }
        if (lostOffer == null) return null;
        if (!t.isEmpty()) { lostOffer = null; return null; }
        final Lost.Text l = lostOffer;
        Smart.Offer o = new Smart.Offer(Smart.LOST, t).read("Left here:");
        o.chips.add(Smart.Chip.run("Bring back \u201C" + start(l.text, 24) + "\u201D", new Runnable() { @Override public void run() { if (putIn(l.text)) lostOffer = null; paintSugs(); } }));
        o.chips.add(Smart.Chip.run("\u2715", new Runnable() { @Override public void run() { lostOffer = null; paintSugs(); } }));
        return o;
    }

    private static String start(String t, int most) {
        String s = t.trim().replaceAll("\\s+", " ");
        if (s.length() <= most) return s;
        int cut = s.lastIndexOf(' ', most);
        return s.substring(0, cut > most / 2 ? cut : most).trim() + "\u2026";
    }

    /** Writes a text at the cursor (nothing that stands there is lost); backspace right after it takes it out again. */
    private boolean putIn(String text) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        int[] cur = new int[1];
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) { flashSpace("Tap beside the marked text first"); return false; }
        String old = boxText(ic, cur);
        String put = old != null && cur[0] > 0 && !Character.isWhitespace(old.charAt(cur[0] - 1)) ? " " + text : text;
        if (old != null && cur[0] < old.length() && !Character.isWhitespace(old.charAt(cur[0]))) put += " ";
        ic.commitText(put, 1);
        afterOffer(old, old == null ? null : old.substring(0, cur[0]) + put + old.substring(cur[0]), cur[0], cur[0] + put.length());
        return true;
    }

    // ---- the Bengali meaning of the word she taps ----
    private Smart.Offer meaningOffer;
    private int meanJob;

    private void computeMeaning() {
        meaningOffer = null;
        try {
            if (!Smart.on(smartOff, Smart.MEAN) || !Words.ready || !repairList.isEmpty() || repairAutoWord != null || listening || composing || word.length() > 0 || phon.length() > 0
                    || noFix || plainField || uriBox || layout != 0 || fontOn() || System.currentTimeMillis() - lastTypeAt < 700) return;
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            CharSequence sel = ic.getSelectedText(0);
            String w;
            if (sel != null && sel.length() > 0) w = sel.toString().trim();
            else {
                CharSequence tb = ic.getTextBeforeCursor(24, 0), ta = ic.getTextAfterCursor(24, 0);
                String b = tb == null ? "" : tb.toString(), a = ta == null ? "" : ta.toString();
                int pre = 0, suf = 0;
                while (pre < b.length() && Character.isLetter(b.charAt(b.length() - 1 - pre))) pre++;
                while (suf < a.length() && Character.isLetter(a.charAt(suf))) suf++;
                if (pre == 0 || suf == 0) return;                   // inside a word only: a tap at its end is where she goes on typing
                w = b.substring(b.length() - pre) + a.substring(0, suf);
            }
            if (!w.matches("[A-Za-z]{4,22}")) return;
            String[] m = Meaning.of(w);
            if (m != null) { meaningOffer = new Smart.Offer(Smart.MEAN, "").read((m[0].equals(w.toLowerCase(java.util.Locale.ROOT)) ? w : w + " (" + m[0] + ")") + " = " + m[1]); return; }
            if (w.length() < 6 || Character.isUpperCase(w.charAt(0)) || !Words.uncommon(w)) return;
            final String ask = w;
            meaningOffer = new Smart.Offer(Smart.MEAN, "");
            meaningOffer.chips.add(Smart.Chip.run("Ask AI: \u201C" + w + "\u201D in Bengali?", new Runnable() { @Override public void run() { askMeaning(ask); } }));
        } catch (Throwable t) { saveProblem(t); }
    }

    private void askMeaning(final String w) {
        final int j = ++meanJob;
        meaningOffer = new Smart.Offer(Smart.MEAN, "").read("Looking up " + w + "\u2026");
        paintSugs();
        final String key = prefs().getString("aikey", "");
        new Thread(new Runnable() { @Override public void run() {
            String r;
            try {
                String p = Converter.phoneTranslate(w, "bn");
                r = p != null && hasBengali(p) ? p : Converter.own(key, "Give the everyday Bengali meaning of this English word in Bengali script, at most five words, nothing else.", w);
                r = r != null && hasBengali(r) ? w + " = " + r.trim().replaceAll("[\\s\u0964.]+$", "") : "No meaning found";
            } catch (Throwable t) { r = "\u26A0 " + AiHelp.why(t); }
            final String show = r;
            handler.post(new Runnable() { @Override public void run() {
                if (j != meanJob || meaningOffer == null || !meaningOffer.read.startsWith("Looking up " + w)) return;       // she has gone on
                meaningOffer = new Smart.Offer(Smart.MEAN, "").read(show);
                paintSugs();
            } });
        } }).start();
    }

    // ---- the page itself ----
    private final Speaker speaker = new Speaker();
    private String toolsNote, toolsOut, toolsKind = "";         // a line for her; the answer on show and which tool it came from
    private int toolsJob;

    /** What she copied last, however long; "" when nothing is copied; null when the app marked it as a password. */
    private String copiedText() {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData d = cm == null ? null : cm.getPrimaryClip();
            if (d != null && d.getItemCount() > 0) {
                ClipDescription ds = d.getDescription();
                if (ds != null && Build.VERSION.SDK_INT >= 24 && ds.getExtras() != null && ds.getExtras().getBoolean("android.content.extra.IS_SENSITIVE", false)) return null;
                CharSequence t = d.getItemAt(0).getText();
                if (t != null && !t.toString().trim().isEmpty()) return t.toString().trim();
            }
        } catch (Throwable ignored) { /* nothing copied */ }
        List<String> c = loadList("clips", "");
        return c.isEmpty() ? "" : c.get(0);
    }

    private void toolsSay(String note) { toolsNote = note; if (page == PAGE_EMOJI && emojiTab == TAB_TOOLS) buildKeysSoon(); }

    private void buildTools(LinearLayout into) {
        if (noFix || privateBox) { listHint(into, "Smart tools rest in password and private boxes."); return; }
        if (toolsNote != null && !toolsNote.isEmpty()) listHint(into, toolsNote);
        final String[] h = Handoff.waiting();
        if (h != null) tool(into, "\uD83D\uDCF7", "Put in the words from your photo", start(h[1], 60), new Runnable() { @Override public void run() { if (putIn(h[1])) { Handoff.done(); page = PAGE_ABC; buildKeysSoon(); } else toolsSay("\u26A0 Tap beside the marked text first"); } });
        if (toolsOut != null) {
            toolText(into, toolsOut);
            LinearLayout r = row();
            if (toolsKind.equals(Smart.ASK)) r.addView(listButton("Write it in place of my question", true, new Runnable() { @Override public void run() {
                if (!writeAnswer(toolsOut)) { toolsSay("\u26A0 Your question is not in the box any more. Close this, or put the question back"); return; }
                toolsOut = null; toolsNote = null;
                page = PAGE_ABC;
                buildKeysSoon(); } }));
            r.addView(listButton("Close", false, new Runnable() { @Override public void run() { toolsOut = null; toolsNote = null; buildKeysSoon(); } }));
            into.addView(r);
        }
        final boolean talking = speaker.speaking();
        if (talking) { LinearLayout r = row(); r.addView(listButton("\u25A0  Stop reading", true, new Runnable() { @Override public void run() { speaker.stop(); toolsSay(null); } })); into.addView(r); }
        if (Smart.on(smartOff, Smart.GIST)) tool(into, "\uD83D\uDCC4", "Sum up the message I copied", "Two lines. It goes to your AI service when you tap.", new Runnable() { @Override public void run() { gist(); } });
        if (Smart.on(smartOff, Smart.ASK)) tool(into, "\u2753", "Answer my question", "Type it in the box first. It goes to your AI service when you tap.", new Runnable() { @Override public void run() { ask(); } });
        if (Smart.on(smartOff, Smart.READ) && !talking) tool(into, "\uD83D\uDD0A", "Read aloud", "Your message, or the copied one when the box is empty. Banglish goes to Google first.", new Runnable() { @Override public void run() { aloud(); } });
        if (Smart.on(smartOff, Smart.PHOTO)) tool(into, "\uD83D\uDCF7", "Take words from a photo", "A bill, a notice, a visiting card.", new Runnable() { @Override public void run() { open(PhotoActivity.class); } });
        if (Smart.on(smartOff, Smart.LIKE)) tool(into, "\u270D", "Reply as me", "From a screenshot of the chat. It goes to your AI only when you tap Send there.", new Runnable() { @Override public void run() { open(LikeActivity.class); } });
        if (Smart.on(smartOff, Smart.HANDS)) tool(into, "\uD83D\uDE97", "Hands free WhatsApp", "Reads new messages aloud and sends what you say, after your yes.", new Runnable() { @Override public void run() { open(HandsFreeActivity.class); } });
        if (Smart.on(smartOff, Smart.KEEP)) tool(into, "\uD83D\uDCCC", "What Bolchi remembers", "Your list: read it, add to it, take out.", new Runnable() { @Override public void run() { open(FactsActivity.class); } });
        if (Smart.on(smartOff, Smart.TRAIN)) tool(into, "\uD83C\uDFA4", "Teach Bolchi my voice", "Read 40 short lines aloud, about 5 minutes.", new Runnable() { @Override public void run() { open(TrainActivity.class); } });
        tool(into, "\uD83D\uDCD6", "How to use Bolchi", "Every smart feature with one example.", new Runnable() { @Override public void run() { open(GuideActivity.class); } });
        if (!Smart.on(smartOff, Smart.LOST)) return;
        List<Lost.Text> l = lost.all(System.currentTimeMillis());
        if (l.isEmpty()) return;
        String here = "";
        try { here = currentText(new boolean[1]); } catch (Throwable ignored) { /* the app would not show its text */ }
        for (int i = l.size() - 1; i >= 0; i--) if (here.contains(l.get(i).text)) l.remove(i);              // it stands in the box now
        if (l.isEmpty()) return;
        listHint(into, "Left in a box in the last 6 hours, kept on this phone only \u2014 tap to write");
        for (final Lost.Text x : l) listLine(into, x.text, null, null, new Runnable() { @Override public void run() { if (putIn(x.text)) { page = PAGE_ABC; buildKeysSoon(); } else toolsSay("\u26A0 Tap beside the marked text first"); } }, new Runnable() { @Override public void run() { lost.drop(x); saveLost(); buildKeysSoon(); } }, false);
    }

    /** One tool: a picture, its name and a small line on what it does. */
    private void tool(LinearLayout into, String icon, String name, String what, final Runnable run) {
        LinearLayout r = row();
        r.setBackground(box(cKey, 10));
        r.setGravity(Gravity.CENTER_VERTICAL);
        TextView i = new TextView(this);
        i.setText(icon);
        i.setTextSize(18);
        i.setGravity(Gravity.CENTER);
        r.addView(i, new LinearLayout.LayoutParams(dp(44), dp(50)));
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        TextView a = new TextView(this);
        a.setText(name);
        a.setTextColor(cInk);
        a.setTextSize(15);
        a.setTypeface(Typeface.DEFAULT_BOLD);
        TextView b = new TextView(this);
        b.setText(what);
        b.setTextColor(cMuted);
        b.setTextSize(12);
        c.addView(a);
        c.addView(b);
        c.setPadding(0, dp(6), dp(8), dp(6));
        r.addView(c, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        r.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { tick(v); try { run.run(); } catch (Throwable t) { saveProblem(t); } } });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), dp(2), dp(3), dp(2));
        into.addView(r, lp);
    }

    private void toolText(LinearLayout into, String text) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextColor(cInk);
        t.setTextSize(16);
        t.setPadding(dp(12), dp(10), dp(12), dp(10));
        t.setBackground(box(cKey, 10));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), dp(2), dp(3), dp(2));
        into.addView(t, lp);
    }

    private void open(Class<?> what) {
        Intent i = new Intent(this, what);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try { startActivity(i); } catch (Exception e) { saveProblem(e); toolsSay("\u26A0 It could not be opened"); }
    }

    private interface Ask { String now() throws Exception; }

    private void askAi(final String kind, String waiting, final Ask what, final String after) {
        final int j = ++toolsJob;
        toolsOut = null;
        toolsKind = kind;
        toolsSay(waiting);
        new Thread(new Runnable() { @Override public void run() {
            String r = null, bad = null;
            try { r = what.now(); if (r == null || r.trim().isEmpty()) bad = "No answer came back. Tap again"; } catch (Throwable t) { if (!(t instanceof Converter.UserMessage)) saveProblem(t); bad = AiHelp.why(t); }
            final String out = r, why = bad;
            handler.post(new Runnable() { @Override public void run() {
                if (j != toolsJob) return;
                toolsOut = why == null ? out : null;
                toolsSay(why == null ? after : "\u26A0 " + why);
            } });
        } }).start();
    }

    private void gist() {
        final String got = copiedText();
        if (got == null) { toolsSay("\u26A0 What you copied is marked as a password. It is not read"); return; }
        if (got.length() < 60) { toolsOut = null; toolsSay(got.isEmpty() ? "\u26A0 Copy the long message first, then tap again" : "\u26A0 That is already short: \u201C" + start(got, 50) + "\u201D"); return; }
        if (got.length() > 20000) { toolsOut = null; toolsSay("\u26A0 Too long to sum up (over 20,000 letters)"); return; }
        final String key = prefs().getString("aikey", "");
        askAi(Smart.GIST, "Reading \u201C" + start(got, 40) + "\u201D", new Ask() { @Override public String now() throws Exception { return AiHelp.gist(got, key); } }, "\u201C" + start(got, 40) + "\u201D in two lines, by AI. It can be wrong:");
    }

    private void ask() {
        String q = "";
        try { q = currentText(new boolean[1]).trim(); } catch (Throwable ignored) { /* the app would not show its text */ }
        if (q.length() < 4) { toolsOut = null; toolsSay("\u26A0 Type your question in the box first, then tap again"); return; }
        if (q.length() > 2000) { toolsOut = null; toolsSay("\u26A0 Too long for a question (over 2000 letters)"); return; }
        asked = q;
        final String question = q, key = prefs().getString("aikey", "");
        askAi(Smart.ASK, "Asking: \u201C" + start(q, 40) + "\u201D", new Ask() { @Override public String now() throws Exception { return AiHelp.answer(question, key); } }, "AI answer. It can be wrong, so check anything important:");
    }

    private String asked = "";

    /** The answer takes the place of the question, and of nothing else: only while the question still stands there. Backspace right after it brings the question back. */
    private boolean writeAnswer(String a) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        int[] cur = new int[1];
        String old = boxText(ic, cur);
        if (old == null) return false;
        int at = old.trim().equals(asked) ? 0 : old.indexOf(asked), end = old.trim().equals(asked) ? old.length() : at + asked.length();
        if (at < 0 || asked.isEmpty()) return false;
        ic.beginBatchEdit();
        ic.setSelection(at, end);
        ic.commitText(a, 1);
        ic.endBatchEdit();
        afterOffer(old, old.substring(0, at) + a + old.substring(end), cur[0], at + a.length());
        return true;
    }

    private void aloud() {
        toolsOut = null;
        String t = "";
        try { t = currentText(new boolean[1]).trim(); } catch (Throwable ignored) { /* the app would not show its text */ }
        if (t.isEmpty()) t = copiedText();
        if (t == null) { toolsSay("\u26A0 What you copied is marked as a password. It is not read"); return; }
        if (t.isEmpty()) { toolsSay("\u26A0 Type or copy a message first, then tap again"); return; }
        final String kind = Speaker.letters(t);
        final boolean roman = kind.equals("roman") && Converter.looksBanglishText(t);
        if (t.length() > (roman ? 1500 : 12000)) { toolsSay(roman ? "\u26A0 Too long to read Banglish aloud (over 1,500 letters)" : "\u26A0 Too long to read aloud (over 12,000 letters)"); return; }
        final String text = t;
        final int j = ++toolsJob;
        final Speaker.Say say = new Speaker.Say() { @Override public void now(final String note, boolean over) { handler.post(new Runnable() { @Override public void run() { if (j == toolsJob) toolsSay(note.isEmpty() ? null : note); } }); } };
        if (!roman) { speaker.read(this, t, kind.equals("roman") ? "en" : kind, say); return; }
        toolsSay("Getting it ready\u2026");
        final boolean hindi = mode == MODE_HI;
        new Thread(new Runnable() { @Override public void run() {
            String s = null;
            try { s = Converter.romanToScript(text, hindi); } catch (Throwable e) { /* no internet */ }
            final String script = s;
            handler.post(new Runnable() { @Override public void run() {
                if (j != toolsJob || !(page == PAGE_EMOJI && emojiTab == TAB_TOOLS)) return;
                if (script == null || Speaker.letters(script).equals("roman")) toolsSay("\u26A0 Banglish needs the internet to be read aloud. Check your connection");
                else speaker.read(BolchiIME.this, script, hindi ? "hi" : "bn", say);
            } });
        } }).start();
    }

    private void saveMend() {
        final String m = mend.save();
        new Thread(new Runnable() { @Override public void run() { try { usagePrefs().edit().putString("mend", m).apply(); } catch (Throwable t) { saveProblem(t); } } }).start();
    }

    // ---------- GIFs beside the emoji suggestions (Giphy) ----------
    private HorizontalScrollView gifScroll;
    private LinearLayout gifBox;
    private String gifFor = "";
    private String gifTyped = "";      // the word as she typed it, for which the GIFs on show were found
    private int gifJob;
    private Runnable gifAsk;
    private TextView[] gifChips;     // the word row's three places, repeated at the front of the GIF row

    /** Keeps the three word-row places inside the GIF row in step with the word row (same words, bold middle, quotes round her own word). Emoji have their own chips in the GIF row. */
    private void refreshGifChips() {
        if (gifChips == null || gifScroll == null || gifScroll.getVisibility() != View.VISIBLE) return;
        for (int i = 0; i < 3; i++) {
            TextView c = gifChips[i];
            if (c == null) continue;
            CharSequence t = sug[i].getText();
            boolean show = t != null && t.length() > 0 && !slotEmoji[i];
            c.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) { c.setText(t); c.setTypeface(sug[i].getTypeface()); }
        }
    }

    private void hideGifs() {
        gifJob++;
        gifChips = null;
        gifFor = "";
        if (gifAsk != null) handler.removeCallbacks(gifAsk);
        if (gifScroll != null) {
            gifBox.removeAllViews();
            gifScroll.setVisibility(View.GONE);
            // the word row comes back (unless the phone book names are using its place)
            if (sugRow != null && (contactScroll == null || contactScroll.getVisibility() != View.VISIBLE)) sugRow.setVisibility(View.VISIBLE);
        }
    }

    /** An emoji chip in the GIF row: the emoji goes after the word she typed. */
    private void pickEmoji(String em) {
        InputConnection ic = getCurrentInputConnection();
        String w = word.toString();
        pickedSpace = true;
        if (ic != null && w.isEmpty() && !justEnded.isEmpty()) { ic.commitText(em + " ", 1); addRecent(em); return; }
        if (ic != null && !w.isEmpty() && wordIsThere(ic, w)) { ic.commitText(" " + em + " ", 1); addRecent(em); }
        resetWord();
    }

    /** A word that has emoji also gets GIFs (after a short pause, so typing is never held up). */
    private void maybeGifs(String w) {
        if (gifScroll == null) return;
        final String key = prefs().getString("giphyKey", "").trim();
        String[] em = (!plainField && layout == 0 && wordsOn() && !key.isEmpty() && w.length() >= 2) ? EmojiHints.get(w) : null;
        if (em == null) { if (!gifFor.isEmpty()) hideGifs(); return; }
        final String q = EmojiHints.key(w);          // the plain English word ("cakes" and "bhalobashi" search as "cake" and "love")
        if (q == null) return;
        if (q.equals(gifFor)) return;
        hideGifs();
        gifFor = q;
        gifTyped = w;
        final int job = gifJob;
        gifAsk = new Runnable() { @Override public void run() {
            new Thread(new Runnable() { @Override public void run() {
                List<Gifs.Item> got;
                try { got = Gifs.search(key, q); } catch (Throwable t) { got = null; }
                final List<Gifs.Item> items = got;
                if (items == null || items.isEmpty()) return;
                // show the row at once with empty frames, then every picture fills in the moment it arrives
                handler.post(new Runnable() { @Override public void run() {
                    if (job != gifJob) return;
                    gifBox.removeAllViews();
                    // the GIF row covers the word row, so it starts with the SAME three places (her word, the corrected / predicted word in bold, her memory / next words)
                    // and keeps them in step with every repaint (refreshGifChips); then the emojis, then the GIFs. One row of the same height as the word row it replaces.
                    gifChips = new TextView[3];
                    for (int c = 0; c < 3; c++) {
                        final int which = c;
                        TextView ct = new TextView(BolchiIME.this);
                        ct.setTextColor(cInk);
                        ct.setTextSize(17);
                        ct.setGravity(Gravity.CENTER);
                        ct.setSingleLine(true);
                        ct.setPadding(dp(12), 0, dp(12), 0);
                        ct.setBackground(box(c == 1 ? cFn : cKey, 8));
                        ct.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { tick(v); try { pickSug(which); } catch (Exception ex) { saveProblem(ex); } }
                        });
                        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                        clp.setMargins(0, 0, dp(4), 0);
                        gifBox.addView(ct, clp);
                        gifChips[c] = ct;
                    }
                    String[] ems = EmojiHints.get(q);
                    for (int k = 0; ems != null && k < ems.length && k < 3; k++) {
                        final String em = ems[k];
                        TextView et = new TextView(BolchiIME.this);
                        et.setText(em);
                        et.setTextSize(22);
                        et.setGravity(Gravity.CENTER);
                        et.setPadding(dp(12), 0, dp(12), 0);
                        et.setBackground(box(cKey, 8));
                        et.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { tick(v); pickEmoji(em); }
                        });
                        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                        elp.setMargins(0, 0, dp(4), 0);
                        gifBox.addView(et, elp);
                    }
                    for (int i = 0; i < items.size(); i++) {
                        final Gifs.Item it = items.get(i);
                        final ImageView iv = new ImageView(BolchiIME.this);
                        iv.setAdjustViewBounds(true);
                        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                        iv.setBackground(box(cKey, 8));
                        iv.setOnClickListener(new View.OnClickListener() {
                            @Override public void onClick(View v) { tick(v); sendGif(it); }
                        });
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(56), dp(40));
                        lp.setMargins(0, 0, dp(4), 0);
                        gifBox.addView(iv, lp);
                        new Thread(new Runnable() { @Override public void run() {
                            final Bitmap bm = Gifs.bitmap(it.thumb);
                            if (bm == null) return;
                            handler.post(new Runnable() { @Override public void run() {
                                if (job != gifJob) return;
                                iv.setImageBitmap(bm);
                                iv.getLayoutParams().width = ViewGroup.LayoutParams.WRAP_CONTENT;
                                iv.requestLayout();
                            } });
                        } }).start();
                    }
                    gifScroll.scrollTo(0, 0);
                    gifScroll.setVisibility(View.VISIBLE);
                    refreshGifChips();
                    if (sugRow != null) sugRow.setVisibility(View.GONE);   // same height as the word row: the keys do not move
                } });
            } }).start();
        } };
        // in the middle of a word ("meet" of "meeting", "goo" of "good") GIFs wait until she stops typing: every search used to start pictures loading under her fingers
        handler.postDelayed(gifAsk, word.length() > 0 ? 800 : 150);
    }

    private boolean acceptsGif(EditorInfo ei) {
        try {
            String[] t = (String[]) EditorInfo.class.getField("contentMimeTypes").get(ei);
            if (t == null && ei.extras != null) t = ei.extras.getStringArray("androidx.core.view.inputmethod.EditorInfoCompat.CONTENT_MIME_TYPES");
            if (t == null) return false;
            for (String m : t) if ("image/gif".equals(m) || "image/*".equals(m) || "*/*".equals(m)) return true;
            return false;
        } catch (Throwable ignored) {
            return true;   // cannot tell: try, and fall back to the link
        }
    }

    private void sendGif(final Gifs.Item it) {
        final String gifWord = gifTyped;
        flashSpace("Getting the GIF\u2026");
        new Thread(new Runnable() { @Override public void run() {
            java.io.File f = null;
            try { f = Gifs.download(BolchiIME.this, it.gif); } catch (Throwable ignored) { }
            final java.io.File file = f;
            handler.post(new Runnable() { @Override public void run() {
                InputConnection ic = getCurrentInputConnection();
                if (ic == null) return;
                boolean ok = false;
                EditorInfo ei = getCurrentInputEditorInfo();
                // NO text may go along with a GIF (Tara; WhatsApp turns whatever is in the box into the caption): the box is emptied first.
                // A real message (more than 40 characters) is not lost: it is kept and offered back in the word row ("\u21B6 My text"), one tap.
                String held = null;
                try {
                    CharSequence tb = ic.getTextBeforeCursor(4000, 0), ta = ic.getTextAfterCursor(4000, 0);
                    String before = tb == null ? "" : tb.toString(), after = ta == null ? "" : ta.toString();
                    if (!(before + after).trim().isEmpty()) {
                        ic.finishComposingText();
                        ic.deleteSurroundingText(before.length(), after.length());
                        if ((before + after).trim().length() > 40) held = before + after;
                    }
                    token.setLength(0);
                    lastWord = "";
                } catch (Throwable ignored) { /* the text stays */ }
                justEnded = "";
                fixTyped = null;
                fixShownTyped = fixShownDone = null;
                if (file != null && Build.VERSION.SDK_INT >= 25 && ei != null && acceptsGif(ei)) {
                    try {
                        Uri uri = Uri.parse("content://com.tara.bolchi.gifs/" + file.getName());
                        InputContentInfo info = new InputContentInfo(uri, new ClipDescription("GIF", new String[]{"image/gif"}), Uri.parse(it.gif));
                        ok = ic.commitContent(info, InputConnection.INPUT_CONTENT_GRANT_READ_URI_PERMISSION, null);
                    } catch (Throwable ignored) { ok = false; }
                }
                if (ok) { flashSpace("GIF sent"); }
                else {
                    // this app does not take pictures from the keyboard: the link still shows the GIF in chats
                    ic.commitText(it.gif + " ", 1);
                    flashSpace("This app takes links: GIF link sent");
                }
                word.setLength(0);
                deletedBuf.setLength(0);
                if (held != null) {
                    deletedBuf.append(held);
                    gifHeld = held;
                    gifHeldAt = System.currentTimeMillis();
                    gifHeldApp = curApp;
                }
                paintSugs();
            } });
        } }).start();
    }

    private String gifHeld;          // the message that stood in the box when a GIF was sent: offered back once, in the same app
    private long gifHeldAt;
    private String gifHeldApp = "";

    private long contactsLoadedAt;
    private long gifWarmAt;
    private boolean contactsLoading;

    /** Reads the names from the phone book (if she allowed it) into memory, at most every 10 minutes. */
    private void loadContactsSoon() {
        if (contactsLoading || System.currentTimeMillis() - contactsLoadedAt < 10 * 60 * 1000L) return;
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return;
        contactsLoading = true;
        new Thread(new Runnable() { @Override public void run() {
            Cursor c = null;
            try {
                List<String> names = new ArrayList<>();
                c = getContentResolver().query(ContactsContract.Contacts.CONTENT_URI,
                        new String[]{ContactsContract.Contacts.DISPLAY_NAME_PRIMARY}, null, null, null);
                while (c != null && c.moveToNext()) { String n = c.getString(0); if (n != null) names.add(n); }
                Words.setContacts(names);
                contactsLoadedAt = System.currentTimeMillis();
                // phone numbers per name, kept in memory only (never saved or sent): offered when she picks a name
                Cursor nc = null;
                try {
                    java.util.HashMap<String, List<String>> nm = new java.util.HashMap<>();
                    nc = getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                            new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER}, null, null, null);
                    while (nc != null && nc.moveToNext()) {
                        String n = nc.getString(0), num = nc.getString(1);
                        if (n == null || num == null) continue;
                        n = n.trim(); num = num.trim();
                        if (num.isEmpty()) continue;
                        List<String> l = nm.get(n);
                        if (l == null) { l = new ArrayList<>(); nm.put(n, l); }
                        String digits = num.replaceAll("[^0-9]", "");
                        boolean dup = false;
                        for (String o : l) { String od = o.replaceAll("[^0-9]", ""); if (od.endsWith(digits) || digits.endsWith(od)) dup = true; }
                        if (!dup && l.size() < 3) l.add(num);
                    }
                    contactNums = nm;
                    contactBook = new WhomTo.Book(nm.keySet());
                } catch (Throwable ignored) {
                    // no numbers: the names still work
                } finally {
                    if (nc != null) try { nc.close(); } catch (Throwable ignored) { }
                }
                Cursor pc = null;
                try {
                    List<String> mine = new ArrayList<>();
                    pc = getContentResolver().query(
                            Uri.withAppendedPath(ContactsContract.Profile.CONTENT_URI, ContactsContract.Contacts.Data.CONTENT_DIRECTORY),
                            new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                            ContactsContract.Data.MIMETYPE + "=?",
                            new String[]{ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE}, null);
                    while (pc != null && pc.moveToNext()) { String n = pc.getString(0); if (n != null && !n.trim().isEmpty()) mine.add(n.trim()); }
                    meNumbers = mine.toArray(new String[0]);
                } catch (Throwable ignored) {
                    // no "Me" card or no access: the numbers typed in the Bolchi app still work
                } finally {
                    if (pc != null) try { pc.close(); } catch (Throwable ignored) { }
                }
            } catch (Throwable ignored) {
                // permission taken away or no phone book: carry on without it
            } finally {
                if (c != null) try { c.close(); } catch (Throwable ignored) { }
                contactsLoading = false;
            }
        } }).start();
    }

    /** Shows the newest SMS code (from SmsCodeReceiver) above the keys, for 3 minutes, once. */
    private void showSmsCode(boolean boxIsOpen) {
        if (smsRow == null) return;
        SharedPreferences p = prefs();
        final String code = p.getString("smsCode", "");
        long at = p.getLong("smsCodeAt", 0);
        if (code.isEmpty() || System.currentTimeMillis() - at > 2 * 60 * 1000L) return;
        // the first box opened after the code arrives claims it; other apps never get it
        String target = p.getString("smsCodeApp", "");
        if (target.isEmpty()) {
            if (!boxIsOpen) return;
            target = curApp;
            p.edit().putString("smsCodeApp", curApp).apply();
        }
        if (!target.equals(curApp)) return;
        clearSms();
        TextView t = makeKey("Code " + code + "  (tap to fill)", 1f, cAcc, cOnAcc, 16);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        onPress(t, cAcc, new Runnable() { @Override public void run() {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.commitText(code, 1);
            prefs().edit().remove("smsCode").apply();   // used: do not offer it again
            clearSms();
        } });
        smsRow.addView(t, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(KEY_H + 4)));
        smsRow.setVisibility(View.VISIBLE);
        handler.removeCallbacks(expireSms);
        handler.postDelayed(expireSms, 2 * 60 * 1000L);
    }

    /** Asks Android for code suggestions (Android 11+). Android fills the box when one is tapped. */
    @Override
    public InlineSuggestionsRequest onCreateInlineSuggestionsRequest(Bundle uiExtras) {
        if (Build.VERSION.SDK_INT < 30) return null;
        List<InlinePresentationSpec> specs = new ArrayList<>();
        specs.add(new InlinePresentationSpec.Builder(new Size(dp(90), dp(44)), new Size(dp(260), dp(44))).build());
        return new InlineSuggestionsRequest.Builder(specs).setMaxSuggestionCount(3).build();
    }

    /** Android sent code suggestions: show them above the keys. */
    @Override
    public boolean onInlineSuggestionsResponse(InlineSuggestionsResponse response) {
        if (Build.VERSION.SDK_INT < 30 || response == null || otpRow == null) return false;
        List<InlineSuggestion> items = response.getInlineSuggestions();
        clearOtp();
        if (items == null || items.isEmpty()) return true;
        for (InlineSuggestion item : items) {
            item.inflate(this, new Size(dp(260), dp(44)), getMainExecutor(), new java.util.function.Consumer<InlineContentView>() {
                @Override public void accept(InlineContentView view) {
                    if (view == null || otpRow == null) return;
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(260), dp(44));
                    lp.setMargins(dp(GAP), 0, dp(GAP), 0);
                    otpRow.addView(view, lp);
                    otpRow.setVisibility(View.VISIBLE);
                }
            });
        }
        return true;
    }

    private final Runnable expireSms = new Runnable() {
        @Override public void run() { clearSms(); }
    };

    private void clearSms() {
        handler.removeCallbacks(expireSms);
        if (smsRow != null) { smsRow.removeAllViews(); smsRow.setVisibility(View.GONE); }
    }

    private void clearOtp() {
        // (code shown by showSmsCode is cleared here too)
        if (otpRow != null) { otpRow.removeAllViews(); otpRow.setVisibility(View.GONE); }
    }

    /** The enter key says what it will do in this box: Go, Search, Send, Next or Done. */
    private void paintEnter() {
        if (enterKey == null) return;
        String label = "⏎";
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ei != null) {
            int action = ei.imeOptions & EditorInfo.IME_MASK_ACTION;
            boolean noEnterAction = (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
            boolean multiLine = (ei.inputType & EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
            if (!noEnterAction && !multiLine) {
                if (action == EditorInfo.IME_ACTION_GO) label = "Go";
                else if (action == EditorInfo.IME_ACTION_SEARCH) label = "Search";
                else if (action == EditorInfo.IME_ACTION_SEND) label = "Send";
                else if (action == EditorInfo.IME_ACTION_NEXT) label = "Next";
                else if (action == EditorInfo.IME_ACTION_DONE) label = "Done";
            }
        }
        enterKey.setText(label);
        enterKey.setTextSize(label.length() > 1 ? 14 : 20);
        enterKey.setTypeface(label.length() > 1 ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
    }

    private void buildScriptKeys() {
        boolean hi = layout == 4;
        String[] rows = scriptShift ? (hi ? ScriptKeys.HI_SHIFT : ScriptKeys.BN_SHIFT) : (hi ? ScriptKeys.HI : ScriptKeys.BN);
        vowelKeys.clear();
        InputConnection ic0 = getCurrentInputConnection();
        vowelRowFull = !scriptShift && ScriptKeys.wantsFullVowel(ic0 == null ? null : ic0.getTextBeforeCursor(1, 0));
        for (int i = 0; i < 3; i++) {
            LinearLayout r = row();
            String keys = rows[i];
            if (i == 0 && vowelRowFull) keys = hi ? ScriptKeys.HI_VOWELS : ScriptKeys.BN_VOWELS;
            for (String k : keys.split(" ")) {
                TextView t = scriptKey(k);
                if (i == 0 && !scriptShift) vowelKeys.add(t);
                r.addView(t);
            }
            keysBox.addView(r);
        }
        LinearLayout r3 = row();
        TextView sh = makeKey(scriptShift ? "\u21E7" : "\u21E7", 1.4f, scriptShift ? cKey : cFn, scriptShift ? cAcc : cInk, 20);
        onPress(sh, scriptShift ? cKey : cFn, new Runnable() { @Override public void run() {
            scriptShift = !scriptShift; buildKeysSoon(); } });
        r3.addView(sh);
        for (String k : rows[3].split(" ")) r3.addView(scriptKey(k));
        r3.addView(deleteKey(1.4f));
        keysBox.addView(r3);

        LinearLayout r4 = row();
        TextView pageKey = makeKey("!#1", 1.5f, cFn, cInk, 15);
        onPress(pageKey, cFn, new Runnable() { @Override public void run() { page = PAGE_SYM1; buildKeysSoon(); } });
        r4.addView(pageKey);
        bottomRowRest(r4, false);
        keysBox.addView(r4);
        paintSpace();
    }

    private TextView scriptKey(final String ch0) {
        final TextView t = makeKey(ch0, 1f, cKey, cInk, 28);
        onPress(t, cKey, new Runnable() { @Override public void run() {
            String ch = t.getText().toString();
            if ("।".equals(ch) || ",".equals(ch) || "?".equals(ch) || "!".equals(ch)) typeMark(ch);
            else commit(ch);
            refreshVowelRow();
        } });
        return t;
    }

    /** Full vowels at the start of a syllable, vowel signs after a consonant. */
    private void refreshVowelRow() {
        if (layout < 3 || page != PAGE_ABC || scriptShift || vowelKeys.isEmpty()) return;
        InputConnection ic = getCurrentInputConnection();
        boolean full = ScriptKeys.wantsFullVowel(ic == null ? null : ic.getTextBeforeCursor(1, 0));
        if (full == vowelRowFull) return;
        vowelRowFull = full;
        boolean hi = layout == 4;
        String[] keys = (full ? (hi ? ScriptKeys.HI_VOWELS : ScriptKeys.BN_VOWELS)
                : (hi ? ScriptKeys.HI[0] : ScriptKeys.BN[0])).split(" ");
        for (int i = 0; i < vowelKeys.size() && i < keys.length; i++) vowelKeys.get(i).setText(keys[i]);
    }

    // ---------- type English, get script ----------
    private boolean phonetic() { return page == PAGE_ABC && (layout == 1 || layout == 2); }

    /** Put the word being typed into the text box, using the top suggestion if we have one. */
    private void flushPhon(boolean useSuggestion) {
        if (phon.length() == 0) return;
        InputConnection ic = getCurrentInputConnection();
        String word = phon.toString();
        String out = useSuggestion && word.equals(candFor) && !cands.isEmpty() ? cands.get(0) : word;
        String remembered = useSuggestion ? rememberedPick(word) : null;
        if (remembered != null) out = remembered;                 // the word she picked for these letters last time comes by itself
        if (useSuggestion && Words.ready && Words.clearlyEnglish(word)) out = word;      // "office", "meeting", "please": an English word stays English
        phon.setLength(0);
        cands = new ArrayList<>();
        candFor = "";
        candJob++;
        if (ic != null) ic.commitText(shown(out), 1);      // English letters kept as typed follow the font too
        if (!out.equals(word)) { typedAs.remove(out); typedAs.put(out, word); }
        if (useSuggestion && !out.isEmpty()) noteScriptWord(out);
        paintCands();
    }

    /** A word was written on the ab->Bangla / Hindi keys: remember which word follows which (phrases), and keep it as the word before the next one. */
    private void noteScriptWord(String w) {
        try {
            if (noFix || plainField || privateBox) return;                // not in password / email / address boxes
            Words.recordSeq(lastWord, w);
            lastWord = w.toLowerCase(java.util.Locale.ROOT);
            if (++usageEdits >= 25) saveUsage();
        } catch (Throwable ignored) { /* a help only */ }
    }

    /** She tapped one of the next-word choices on the Bangla / Hindi row. */
    private void pickNextScript(String c) {
        lastTypeAt = System.currentTimeMillis();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.commitText(shown(c + " "), 1);
        noteScriptWord(c);
        pickedSpace = true;
        paintCands();
    }

    // ---------- memory of the words she picks while typing Banglish letters: the same letters bring that word first, and space writes it ----------
    private java.util.HashMap<String, String> phonMem;

    private String phonKey(String letters) { return phonKeyFor(layout, letters); }

    private static String phonKeyFor(int lay, String letters) { return lay + ":" + letters.toLowerCase(java.util.Locale.ROOT); }

    private static boolean hasBengali(String t) { for (int i = 0; i < t.length(); i++) { char c = t.charAt(i); if (c >= '\u0980' && c <= '\u09FF') return true; } return false; }
    private static boolean hasDevanagari(String t) { for (int i = 0; i < t.length(); i++) { char c = t.charAt(i); if (c >= '\u0900' && c <= '\u097F') return true; } return false; }

    /**
     * The words she saved by hand in the Bolchi app ("My words"): English words, Banglish words, Bengali / Hindi words in their own script, or "letters = বাংলা".
     * Every Latin word counts as used often (so dictation writes it her way and it is offered first), and a Bengali / Hindi word is tied to the Latin letters of its sound
     * (or to the letters she wrote before the "="), so typing those letters on the Bangla / Hindi keys brings the word first.
     */
    private void loadSavedWords(String all) {
        try {
            java.util.HashMap<String, String> mem = phonMemMap();
            romanOfSaved.clear();
            for (String line : all.split("\n")) {
                String m = line.trim();
                if (m.isEmpty()) continue;
                String script = m, letters = null;
                int eq = m.indexOf('=');
                if (eq > 0 && eq < m.length() - 1) { letters = m.substring(0, eq).trim(); script = m.substring(eq + 1).trim(); }
                boolean bn = hasBengali(script), hi = !bn && hasDevanagari(script);
                if (bn || hi) {
                    if (letters == null || letters.isEmpty()) letters = bn ? Translit.toBanglish(script) : HindiTranslit.toHinglish(script);
                    letters = letters == null ? "" : letters.trim().toLowerCase(java.util.Locale.ROOT);
                    if (letters.length() >= 2 && letters.matches("[a-z']+")) {
                        String key = phonKeyFor(bn ? 1 : 2, letters);
                        if (!mem.containsKey(key)) mem.put(key, script);
                        romanOfSaved.put(script, letters);
                        Words.ensureUsed(letters, 3);
                    }
                } else {
                    for (String part : m.split("[^A-Za-z']+")) if (part.length() >= 3) Words.ensureUsed(part, 3);
                }
            }
        } catch (Throwable ignored) { /* a help only */ }
    }

    private final java.util.HashMap<String, String> romanOfSaved = new java.util.HashMap<>();   // Bengali / Hindi saved word -> Latin letters of its sound

    private java.util.HashMap<String, String> phonMemMap() {
        if (phonMem == null) {
            phonMem = new java.util.HashMap<>();
            for (String line : prefs().getString("phonPick", "").split("\n")) {
                int e = line.indexOf('=');
                if (e > 0 && e < line.length() - 1) phonMem.put(line.substring(0, e), line.substring(e + 1));
            }
        }
        return phonMem;
    }

    private void rememberPick(String letters, String word) { rememberPickFor(layout, letters, word); }

    private void rememberPickFor(int lay, String letters, String word) {
        try {
            if (letters == null || letters.length() < 2 || word == null || word.isEmpty() || word.equals(letters)) return;
            java.util.HashMap<String, String> m = phonMemMap();
            m.put(phonKeyFor(lay, letters), word);
            StringBuilder b = new StringBuilder();
            int skip = Math.max(0, m.size() - 500);
            for (java.util.Map.Entry<String, String> e : m.entrySet()) { if (skip-- > 0) continue; b.append(e.getKey()).append('=').append(e.getValue()).append('\n'); }
            prefs().edit().putString("phonPick", b.toString()).apply();
        } catch (Throwable ignored) { /* a help only */ }
    }

    private String rememberedPick(String letters) {
        return letters == null || letters.length() < 2 ? null : phonMemMap().get(phonKey(letters));
    }

    private void pickCand(String c) {
        lastTypeAt = System.currentTimeMillis();
        rememberPick(phon.toString(), c);
        InputConnection ic = getCurrentInputConnection();
        // she kept the English letters (a name): remember it so it is offered next time
        if (phon.length() >= 3 && c.equals(phon.toString()) && c.charAt(0) < 128) learn(c);
        phon.setLength(0);
        cands = new ArrayList<>();
        candFor = "";
        candJob++;
        if (ic != null) { ic.commitText(shown(c + " "), 1); pickedSpace = true; }
        noteScriptWord(c);
        paintCands();
    }

    private void typePhon(String letter) {
        phon.append(letter);
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.setComposingText(phon.toString(), 1);
        askSuggestions();
    }

    private void askSuggestions() {
        final int job = ++candJob;
        final String word = phon.toString();
        final boolean hi = layout == 2;
        if (word.isEmpty()) { paintCands(); return; }
        handler.removeCallbacks(candAsk);
        candAsk = new Runnable() { @Override public void run() { fetchSuggestions(job, word, hi); } };
        handler.postDelayed(candAsk, 140);
    }

    private Runnable candAsk;

    private void fetchSuggestions(final int job, final String word, final boolean hi) {
        if (job != candJob) return;
        new Thread(new Runnable() { @Override public void run() {
            List<String> got;
            try { got = Phonetic.suggest(word, hi); } catch (Throwable t) { got = null; }
            final List<String> fin = got;
            handler.post(new Runnable() { @Override public void run() {
                if (job != candJob) return;
                if (fin == null) { flashSpace("No internet: English letters kept"); return; }
                cands = fin;
                candFor = word;
                paintCands();
            } });
        } }).start();
    }

    private void paintCands() {
        paintCands0();
        if (candRow != null) candRow.addView(starKey());          // the save star is always there on the Bangla / Hindi row too
    }

    /** The always-visible "★" button: saves the word being typed, the word just spoken, or the word the cursor stands in. */
    private TextView starKey() {
        TextView star = makeKey("\u2605", 0.5f, cFn, cInk, 18);
        star.setLayoutParams(new LinearLayout.LayoutParams(0, dp(layout == 1 || layout == 2 ? KEY_H + 4 : 40), 0.5f));
        onPress(star, cFn, new Runnable() { @Override public void run() { saveCurrentWord(); } });
        return star;
    }

    /** The word the cursor stands in or touches; right after a space it is the word before. Latin, Bengali or Hindi letters. Null when there is none. */
    private String wordNearCursor() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return null;
        CharSequence tb = ic.getTextBeforeCursor(40, 0), ta = ic.getTextAfterCursor(40, 0);
        String before = tb == null ? "" : tb.toString(), after = ta == null ? "" : ta.toString();
        int pre = 0, suf = 0;
        while (pre < before.length() && isWordChar(before.charAt(before.length() - 1 - pre))) pre++;
        while (suf < after.length() && isWordChar(after.charAt(suf))) suf++;
        if (pre + suf == 0) {
            int end = before.length();
            while (end > 0 && !isWordChar(before.charAt(end - 1))) end--;
            int start = end;
            while (start > 0 && isWordChar(before.charAt(start - 1))) start--;
            if (end - start >= 2) return before.substring(start, end);
            return null;
        }
        String w = before.substring(before.length() - pre) + after.substring(0, suf);
        return w.length() >= 2 ? w : null;
    }

    private void saveCurrentWord() {
        try {
            String target = null;
            if (layout == 1 || layout == 2) {
                String letters = phon.toString();
                if (letters.length() > 0) {
                    // letters typed for a Bengali / Hindi word: save the word space would write for them
                    String out = letters.equals(candFor) && !cands.isEmpty() ? cands.get(0) : letters;
                    String mem = rememberedPick(letters);
                    if (mem != null) out = mem;
                    if (!out.equals(letters)) {
                        rememberPickFor(layout, letters, out);
                        Words.ensureUsed(letters, 3);
                        flashSpace("Saved \u201C" + out + "\u201D");
                        return;
                    }
                    target = letters;
                }
            } else if (word.length() > 0) target = word.toString();
            if (target == null) target = wordNearCursor();
            if (target == null) { flashSpace("Type or tap a word first, then \u2605"); return; }
            saveWordToMemory(target);
        } catch (Throwable t) { saveProblem(t); }
    }

    private void paintCands0() {
        if (candRow == null) return;
        candRow.removeAllViews();
        // the smart offers on the ab -> Bangla / Hindi keys too: before 164 they never showed there
        final Smart.Offer amount = phon.length() == 0 && repairList.isEmpty() && !plainField && !uriBox && !noFix ? scriptOffer() : null;
        if (amount != null) {
            for (int i = 0; i < amount.chips.size() && i < 3; i++) {
                final Smart.Chip c = amount.chips.get(i);
                TextView t = makeKey(c.show, Math.max(1f, Math.min(3f, c.show.length() / 8f)), i == 0 ? cFn : cKey, cInk, c.show.length() > 14 ? 14 : 16);
                t.setMaxLines(2);
                onPress(t, i == 0 ? cFn : cKey, new Runnable() { @Override public void run() { takeOffer(amount, c); paintCands(); } });
                candRow.addView(t);
                if (i > 0 || amount.read.isEmpty() || amount.chips.size() > 2) continue;
                TextView lab = new TextView(this);
                lab.setText(amount.read);
                lab.setTextColor(cMuted);
                lab.setTextSize(13);
                lab.setGravity(Gravity.CENTER);
                candRow.addView(lab, new LinearLayout.LayoutParams(0, dp(KEY_H + 4), Math.max(0.8f, amount.read.length() / 10f)));
            }
            if (amount.chips.isEmpty()) {
                TextView lab = new TextView(this);
                lab.setText(amount.read);
                lab.setTextColor(cInk);
                lab.setTextSize(14);
                lab.setGravity(Gravity.CENTER);
                candRow.addView(lab, new LinearLayout.LayoutParams(0, dp(KEY_H + 4), 4f));
            }
            return;
        }
        if (phon.length() == 0 && !repairList.isEmpty()) {
            TextView lab = new TextView(this);
            lab.setText(repairAutoWord != null ? repairAutoWord + " ?" : "English?");
            lab.setTextColor(cMuted);
            lab.setTextSize(13);
            lab.setGravity(Gravity.CENTER);
            candRow.addView(lab, new LinearLayout.LayoutParams(0, dp(KEY_H + 4), 0.8f));
            List<String> rowChips = new ArrayList<>();
            for (String c0 : repairList) if (rowChips.size() < 3) rowChips.add(c0);
            for (final String c : rowChips) {
                TextView t = makeKey(c, 1f, cFn, cInk, 20);
                t.setTypeface(Typeface.DEFAULT_BOLD);
                onPress(t, cFn, new Runnable() { @Override public void run() { applyRepair(c); } });
                candRow.addView(t);
            }
            if (repairAutoWord != null) {
                TextView skip = makeKey("\u2713 keep", 0.9f, cKey, cInk, 14);
                onPress(skip, cKey, new Runnable() { @Override public void run() { keepSuspect(); } });
                candRow.addView(skip);
            }
            return;
        }
        if (phon.length() == 0 && Words.ready && !lastWord.isEmpty() && !plainField) {
            // after a word: the words she usually writes next (phrases she used twice or more), in Bengali / Hindi letters as she wrote them
            List<String> nx = Words.nextAfter(lastWord, 4);
            if (!nx.isEmpty()) {
                for (final String c : nx) {
                    TextView t = makeKey(c, 1f, cFn, cInk, 20);
                    onPress(t, cFn, new Runnable() { @Override public void run() { pickNextScript(c); } });
                    candRow.addView(t);
                }
                return;
            }
        }
        if (phon.length() == 0) {
            TextView hint = new TextView(this);
            hint.setText(layout == 2 ? "Type in English letters: main \u2192 \u092e\u0948\u0902" : "Type in English letters: ami \u2192 \u0986\u09ae\u09bf");
            hint.setTextColor(cMuted);
            hint.setTextSize(14);
            hint.setGravity(Gravity.CENTER);
            candRow.addView(hint, new LinearLayout.LayoutParams(0, dp(KEY_H + 4), 1f));
            return;
        }
        List<String> show = new ArrayList<>(cands);
        String memPick = rememberedPick(phon.toString());
        if (memPick != null) { show.remove(memPick); show.add(0, memPick); }       // the word she picked for these letters before: first
        if (phon.length() >= 2) {
            // Bengali / Hindi words she saved by hand whose sound begins with the typed letters
            String typedLower = phon.toString().toLowerCase(java.util.Locale.ROOT);
            int put = 0;
            for (java.util.Map.Entry<String, String> sw : romanOfSaved.entrySet()) {
                if (put >= 2) break;
                String word0 = sw.getKey();
                boolean fits = layout == 2 ? hasDevanagari(word0) : hasBengali(word0);
                if (fits && sw.getValue().startsWith(typedLower) && !show.contains(word0)) { show.add(Math.min(1, show.size()), word0); put++; }
            }
        }
        // her own saved names and words that start with what she typed (English letters)
        String lp = phon.toString().toLowerCase();
        int added = 0;
        for (String m : myWords) {
            if (added >= 2) break;
            if (m.length() > lp.length() && m.toLowerCase().startsWith(lp) && !show.contains(m)) { show.add(m); added++; }
        }
        for (String o : Words.contactMatches(lp, 2)) {
            if (added >= 3) break;
            if (!show.contains(o)) { show.add(o); added++; }
        }
        for (String o : Words.usedMatches(lp, 3)) {              // words she uses a lot (typed or spoken): from memory
            if (added >= 4) break;
            if (Words.inDictionary(o)) continue;
            String shown = Words.matchCase(phon.toString(), o);
            if (!show.contains(shown)) { show.add(shown); added++; }
        }
        for (String o : Words.ownMatches(lp, 2)) {
            if (added >= 3) break;
            String shown = Words.matchCase(phon.toString(), o);
            if (!show.contains(shown)) { show.add(shown); added++; }
        }
        // English words for the same letters, right after the first Bangla / Hindi word: the word itself when it is English ("office"),
        // else its corrected spelling ("offce"), and the likeliest longer word ("off" -> "office"). So an English word can be picked without changing tab.
        String raw = phon.toString();
        if (Words.ready && raw.length() >= 2 && !Words.isDesi(raw)) {
            List<String> en = new ArrayList<>();
            if (Words.inDictionary(raw)) en.add(raw);
            else { String fx = Words.fix(raw); if (fx != null) en.add(fx); }
            if (raw.length() >= 3) for (String d : Words.dictCompletions(raw, 1)) { String m = Words.matchCase(raw, d); if (!en.contains(m)) en.add(m); }
            int at = Words.clearlyEnglish(raw) ? 0 : Math.min(1, show.size());      // a clear English word goes first: space writes it
            for (String e : en) if (!show.contains(e)) show.add(at++, e);
            while (show.size() > 6) show.remove(show.size() - 1);       // keep the row readable: the English words stay, extra Bangla / Hindi guesses go
        }
        if (!show.contains(raw)) show.add(raw);
        for (int i = 0; i < show.size(); i++) {
            final String c = show.get(i);
            boolean top = i == 0;
            TextView t = makeKey(c, 1f, top ? cFn : cKey, cInk, 21);
            if (top) t.setTypeface(Typeface.DEFAULT_BOLD);
            onPress(t, top ? cFn : cKey, new Runnable() { @Override public void run() { pickCand(c); } });
            candRow.addView(t);
        }
    }

    private TextView emojiKey() {
        TextView e = makeKey("🙂", 1f, cFn, cInk, 19);
        onPress(e, cFn, new Runnable() { @Override public void run() { page = PAGE_EMOJI; buildKeysSoon(); } });
        return e;
    }

    private TextView deleteKey(float weight) {
        TextView del = makeKey("⌫", weight, cFn, cInk, 20);
        if (page != PAGE_EMOJI) delKeyView = del;
        del.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    face(v, pressedOf(cFn));
                    tick(v);
                    try { deleteOne(); refreshVowelRow(); } catch (Exception ex) { saveProblem(ex); }
                    handler.postDelayed(repeatDelete, 400);
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    face(v, cFn);
                    handler.removeCallbacks(repeatDelete);
                }
                return true;
            }
        });
        return del;
    }

    private TextView charKey(final String ch) {
        final int fill = keyFill;
        final TextView t = makeKey(ch, 1f, fill, cInk, 26);
        final boolean letter = page == PAGE_ABC && ch.length() == 1 && Character.isLetter(ch.charAt(0));
        if (letter) letterKeys.add(t);
        onPress(t, fill, new Runnable() { @Override public void run() {
            String out = t.getText().toString();
            if (".".equals(ch) || ",".equals(ch) || "?".equals(ch) || "!".equals(ch)) typeMark(out);
            else commit(out);
            if (letter) slipLetterTyped(t);
            if (letter && shift && !capsLock) { shift = false; updateShift(); }
        } });
        return t;
    }

    // ---------- emoji panel ----------
    private void buildEmoji() {
        int widthDp = (int) (getResources().getDisplayMetrics().widthPixels / getResources().getDisplayMetrics().density);
        int cols = Math.max(8, Math.min(14, widthDp / 46));

        if (emojiTab >= Emojis.SETS.length) {
            ScrollView sc = new ScrollView(this);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            sc.addView(box);
            if (emojiTab == TAB_CLIPS) buildClips(box); else if (emojiTab == TAB_TOOLS) buildTools(box); else buildReplies(box);
            keysBox.addView(sc, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4 * (KEY_H + 4))));
            buildEmojiTabs();
            return;
        }
        String list = emojiTab == 0 ? prefs().getString("recent", "") : Emojis.SETS[emojiTab];
        String[] items = list.trim().isEmpty() ? new String[0] : list.trim().split(" ");

        ScrollView scroll = new ScrollView(this);
        LinearLayout grid = new LinearLayout(this);
        grid.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(grid);
        if (items.length == 0) {
            TextView none = new TextView(this);
            none.setText("Emojis you use will show here");
            none.setTextColor(cMuted);
            none.setTextSize(14);
            none.setGravity(Gravity.CENTER);
            none.setPadding(0, dp(40), 0, 0);
            grid.addView(none);
        }
        LinearLayout r = null;
        for (int i = 0; i < items.length; i++) {
            if (i % cols == 0) { r = row(); grid.addView(r); }
            final String em = items[i];
            TextView t = new TextView(this);
            t.setText(em);
            t.setTextSize(26);
            t.setGravity(Gravity.CENTER);
            t.setLayoutParams(new LinearLayout.LayoutParams(0, dp(KEY_H + 2), 1f));
            t.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tick(v);
                    try { commit(em); addRecent(em); } catch (Exception ex) { saveProblem(ex); }
                }
            });
            r.addView(t);
        }
        if (r != null) {
            int fill = cols - (items.length % cols);
            if (fill < cols) for (int i = 0; i < fill; i++) r.addView(spacer(1f));
        }
        keysBox.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(4 * (KEY_H + 4))));

        buildEmojiTabs();
    }

    /** Bottom row of the emoji panel: ABC, the emoji groups, clipboard, ready replies, emoji search, backspace. */
    private void buildEmojiTabs() {
        LinearLayout tabs = row();
        TextView abc = makeKey("ABC", 1.4f, cFn, cInk, 15);
        onPress(abc, cFn, new Runnable() { @Override public void run() { page = PAGE_ABC; buildKeysSoon(); } });
        tabs.addView(abc);
        final String[] extra = {"\uD83D\uDCCB", "\uD83D\uDCAC", "\u2728", "\uD83D\uDD0D"};      // clipboard, replies, smart tools, search
        int n = Emojis.TAB_ICONS.length;
        for (int i = 0; i < n + extra.length; i++) {
            final int tab = i;
            final boolean search = i == n + 3;
            TextView t = makeKey(i < n ? Emojis.TAB_ICONS[i] : extra[i - n], 1f, i == emojiTab ? cFn : cKey, cInk, 18);
            final int f = i == emojiTab ? cFn : cKey;
            onPress(t, f, new Runnable() { @Override public void run() {
                if (search) {
                    if (noFix) return;          // a password box has no row to show the search in: the letters would vanish
                    // the letter keys come back; what she types now searches the emojis
                    emoSearch = true;
                    emoQuery.setLength(0);
                    page = PAGE_ABC;
                    emoBackLayout = layout;     // the search needs the English keys; her own layout comes back when it ends
                    if (layout != 0) setLayoutTo(0);
                    buildKeysSoon();
                    return;
                }
                emojiTab = tab; buildKeysSoon(); } });
            tabs.addView(t);
        }
        tabs.addView(deleteKey(1.4f));
        keysBox.addView(tabs);
    }

    // ---------- converter panel ----------
    /** The text to convert: the selection if there is one, otherwise the whole message. */
    private String currentText(boolean[] isSelection) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) { isSelection[0] = true; return sel.toString(); }
        isSelection[0] = false;
        ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
        if (et != null && et.text != null && et.text.length() > 0) return et.text.toString();      // some apps answer with an empty text: then ask for the text around the cursor
        CharSequence b = ic.getTextBeforeCursor(4000, 0);
        CharSequence a = ic.getTextAfterCursor(4000, 0);
        return (b == null ? "" : b.toString()) + (a == null ? "" : a.toString());
    }

    private void replaceText(String result) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        boolean[] isSel = new boolean[1];
        String cur = currentText(isSel);
        ic.beginBatchEdit();
        if (!isSel[0]) {
            ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
            int len = et != null && et.text != null ? et.text.length() : cur.length();
            ic.setSelection(0, len);
        }
        ic.commitText(result, 1);
        ic.endBatchEdit();
    }

    // ---------- version 144: fix the whole message ----------
    // Tara: "correction should only work in total English, while writing or speaking"; "punctuation will also work in English; for Bengali English it will understand the tone
    // and give only the appropriate punctuation"; "when I switch in WhatsApp from Bengali to English the sentence will be autocorrected, manually, speaking or writing".
    // Done when she switches to English (the English tab, the layout key) and when she taps the English tab again. SentenceFix decides what is changed.
    private String sfOld, sfNew;       // the box text before / after the last whole-message fix: backspace right after it puts the old text back
    private int sfCursor, sfCursorNew; // where the cursor stood before / after it
    private long sfAt;

    /** The whole text of the box and the cursor in it; null when it is too long to handle. */
    private String boxText(InputConnection ic, int[] cursor) {
        ExtractedText et = ic.getExtractedText(new ExtractedTextRequest(), 0);
        if (et != null && et.text != null && et.text.length() > 0 && et.startOffset == 0) {
            String t = et.text.toString();
            cursor[0] = Math.max(0, Math.min(et.selectionStart, t.length()));
            return t.length() > 3000 ? null : t;
        }
        CharSequence b = ic.getTextBeforeCursor(4000, 0), a = ic.getTextAfterCursor(4000, 0);      // some apps answer with no text: read around the cursor
        String bs = b == null ? "" : b.toString(), as = a == null ? "" : a.toString();
        if (bs.length() + as.length() > 3000) return null;
        cursor[0] = bs.length();
        return bs + as;
    }

    /**
     * Fixes the message in the box: spelling, short forms and capitals ONLY in sentences that are entirely English (a sentence with a Bangla / Hindi / Banglish word is never touched),
     * and the end mark of the last sentence by its meaning. manual = she tapped the English tab again (always done); otherwise she switched to English (done when Auto-correct is on).
     */
    private void fixMessage(boolean manual) {
        try {
            if (!Words.ready || noFix || plainField || uriBox || fontOn()) { if (manual) flashSpace("Nothing to fix in this box"); return; }
            if (!manual && !autoFix) return;
            InputConnection ic = getCurrentInputConnection();
            if (ic == null) return;
            flushPhon(false);                           // letters waiting to become Bangla / Hindi are written as typed first
            if (composing) { ic.finishComposingText(); composing = false; }
            CharSequence sel = ic.getSelectedText(0);
            boolean isSel = sel != null && sel.length() > 0;
            int[] cur = new int[1];
            String text = isSel ? sel.toString() : boxText(ic, cur);
            if (text == null) { if (manual) flashSpace("Message too long to check"); return; }
            if (isSel) cur[0] = text.length();
            if (text.trim().isEmpty()) return;
            // switching by itself never closes a sentence she may still be writing: the end mark only comes when she taps the English tab (manual);
            // and the word she may still be typing at the cursor is left alone then
            SentenceFix.Result r = SentenceFix.fix(text, cur[0], !isSel && manual, !manual);
            if (!r.changed()) {
                if (manual) flashSpace(r.english == 0 && r.left > 0 ? "Not all English: left as it is" : "No mistakes found ✓");
                return;
            }
            ic.beginBatchEdit();
            if (isSel) {
                ic.commitText(r.text, 1);
                sfOld = sfNew = null;
            } else {
                ic.setSelection(r.from, r.to);          // only the part that changed is replaced; the cursor goes back to where it stood
                ic.commitText(r.insert, 1);
                ic.setSelection(r.cursor, r.cursor);
                sfOld = text;
                sfNew = r.text;
                sfCursor = cur[0];
                sfCursorNew = r.cursor;
                sfAt = System.currentTimeMillis();
            }
            ic.endBatchEdit();
            word.setLength(0);
            fixTyped = null;
            fixShownTyped = fixShownDone = null;
            lastWord = "";
            justEnded = "";
            pickedSpace = false;
            lastTypeAt = System.currentTimeMillis();
            if (clearRepair()) paintCands();
            StringBuilder what = new StringBuilder();
            if (r.fixed > 0) what.append(r.fixed).append(" fixed");
            if (r.marked) what.append(what.length() > 0 ? " + " : "").append(r.mark.equals("।") ? "danda" : r.mark);
            flashSpace("✓ " + what + (isSel ? "" : " · backspace = undo"));
            StringBuilder note = new StringBuilder();
            for (int i = 0; i < r.pairs.size() && i < 6; i++) note.append(i > 0 ? ", " : "").append(r.pairs.get(i));
            prefs().edit().putString("msgFix", "[" + (curApp.isEmpty() ? "?" : curApp) + " " + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date()) + "] "
                    + r.fixed + " fixed" + (note.length() > 0 ? " (" + note + ")" : "") + (r.marked ? ", mark " + r.mark : "") + "; English sentences " + r.english + ", left alone " + r.left).apply();
            paintSugs();
        } catch (Exception ex) { saveProblem(ex); }
    }

    /** Backspace right after a whole-message fix puts the old text back (like backspace after one auto-corrected word). True when it did. */
    private boolean undoMessageFix(InputConnection ic) {
        if (sfOld == null || sfNew == null) return false;
        String old = sfOld, neu = sfNew;
        sfOld = sfNew = null;
        if (System.currentTimeMillis() - sfAt > 60000) return false;
        CharSequence selNow = ic.getSelectedText(0);
        if (selNow != null && selNow.length() > 0) return false;                      // a selection is deleted by backspace, not undone
        int[] cur = new int[1];
        String now = boxText(ic, cur);
        if (now == null || !now.equals(neu) || cur[0] != sfCursorNew) return false;      // she typed or moved on: backspace is an ordinary backspace
        int m = Math.min(old.length(), neu.length()), p = 0, q = 0;
        while (p < m && old.charAt(p) == neu.charAt(p)) p++;
        while (q < m - p && old.charAt(old.length() - 1 - q) == neu.charAt(neu.length() - 1 - q)) q++;
        ic.beginBatchEdit();
        ic.setSelection(p, neu.length() - q);
        ic.commitText(old.substring(p, old.length() - q), 1);
        int c = Math.max(0, Math.min(sfCursor, old.length()));
        ic.setSelection(c, c);
        ic.endBatchEdit();
        word.setLength(0);
        fixShownTyped = fixShownDone = null;
        flashSpace("Undone");
        return true;
    }

    /** The English tab was tapped while English is already on: fix the message now (and carry on listening if she was speaking). */
    private void fixMessageTap() {
        boolean was = listening;
        if (was) stopListening(null);
        fixMessage(true);
        if (was) startListening();
    }

    private TextView panelBox(String label, CharSequence body, boolean strong) {
        TextView t = new TextView(this);
        t.setMovementMethod(new android.text.method.ScrollingMovementMethod());      // a long text scrolls inside the box (drag up / down)
        t.setText(TextUtils.concat(label + "\n", body));
        t.setTextColor(cInk);
        t.setTextSize(15);
        if (strong) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setVerticalScrollBarEnabled(true);
        t.setOnTouchListener(new View.OnTouchListener() { @Override public boolean onTouch(View v, MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN && v.getParent() != null) v.getParent().requestDisallowInterceptTouchEvent(true);
            return false;
        } });
        t.setPadding(dp(10), dp(6), dp(10), dp(6));
        t.setBackground(keyFace(cKey));
        return t;
    }

    /** The tabs that make another text out of hers (not the units, and not the fonts, which are put in at once). */
    private boolean convOfText() { return convOption <= 2 || convOption == 4 || convOption == 5 || convOption == 6 || convOption == 7 || convOption == 12 || convOption == 13; }

    private void buildConverter() {
        boolean[] isSel = new boolean[1];
        final String src = currentText(isSel).trim();
        // the text in the box is another one now (she sent it, typed on in the app, or the marked sentence is no longer marked): the shown answer belongs to the old one
        if (convResult != null && convOfText() && convFor != null && !convFor.equals(src)) { convResult = null; convNote = null; shuffleNext = false; }

        // small tabs, four to a row, in a sensible order (two rows, shorter than before)
        final int[][] ORDER = {{0, 7, 13, 1, 6, 2}, {3, 4, 5, 12}, {8, 9, 10, 11}};   // languages, then help with the message, then fonts
        for (int rIdx = 0; rIdx < 3; rIdx++) {
            LinearLayout r = row();
            for (int c = 0; c < ORDER[rIdx].length; c++) {
                final int idx = ORDER[rIdx][c];
                boolean on = idx == convOption;
                final int fill = on ? cInk : cKey;
                TextView o = makeKey(CONV_NAMES[idx], 1f, fill, on ? cKey : cInk, 12);
                o.setSingleLine(false);
                o.setMaxLines(2);
                o.setPadding(dp(2), 0, dp(2), 0);
                o.setLayoutParams(new LinearLayout.LayoutParams(0, dp(42), 1f));
                if (on) o.setTypeface(Typeface.DEFAULT_BOLD);
                onPress(o, fill, new Runnable() { @Override public void run() {
                    convOption = idx; convResult = null; buildKeysSoon(); } });
                r.addView(o);
            }
            keysBox.addView(r);
        }

        if (convOption == 11) {
            // every font as a chip in its own look: tap one to change the text into it
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout fb = new LinearLayout(this);
            fb.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = -1; i < FontStyles.NAMES.length; i++) {
                final int st = i;
                TextView chip = new TextView(this);
                chip.setText(i < 0 ? "Normal" : FontStyles.apply(i, "Abc 12"));
                chip.setTextSize(17);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(14), 0, dp(14), 0);
                boolean sel = i == (fontStyle);
                chip.setTextColor(sel ? cKey : cInk);
                chip.setBackground(box(sel ? cInk : cKey, 10));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { tick(v); fontStyle = st; convResult = null; buildKeysSoon(); }
                });
                LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                clp2.setMargins(dp(2), dp(2), dp(2), dp(2));
                fb.addView(chip, clp2);
            }
            hs.addView(fb, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            keysBox.addView(hs, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));
        }

        if (convOption == 12) {
            // the tones as chips: tap one and the message is written again that way
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            LinearLayout fb = new LinearLayout(this);
            fb.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < Converter.TONES.length; i++) {
                final int st = i;
                TextView chip = new TextView(this);
                chip.setText(Converter.TONES[i]);
                chip.setTextSize(15);
                chip.setGravity(Gravity.CENTER);
                chip.setPadding(dp(14), 0, dp(14), 0);
                boolean sel = i == toneStyle;
                chip.setTextColor(sel ? cKey : cInk);
                chip.setBackground(box(sel ? cInk : cKey, 10));
                chip.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { tick(v); toneStyle = st; convResult = null; buildKeysSoon(); }
                });
                LinearLayout.LayoutParams clp2 = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
                clp2.setMargins(dp(2), dp(2), dp(2), dp(2));
                fb.addView(chip, clp2);
            }
            hs.addView(fb, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            keysBox.addView(hs, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)));
        }

        if (convOption == 3 && convResult == null && !src.isEmpty() && Converter.hasCurrency(src)) {
            // money in the text: every currency with its country and today's value. A tap writes "= value" into the message.
            ScrollView sc = new ScrollView(this);
            LinearLayout box = new LinearLayout(this);
            box.setOrientation(LinearLayout.VERTICAL);
            sc.addView(box);
            List<String[]> rows = Converter.moneyList(src);
            if (rows == null) {
                listHint(box, "Getting today\u2019s rates\u2026");
                final int job = ++convJob;
                new Thread(new Runnable() { @Override public void run() {
                    String bad = null;
                    try { Converter.usdRates(); if (Converter.moneyList(src) == null) bad = "\u26A0 Couldn\u2019t work out this amount"; }
                    catch (Throwable t) { bad = "\u26A0 Couldn\u2019t get today\u2019s currency rates. Check the internet and try again"; }
                    final String msg = bad;
                    handler.post(new Runnable() { @Override public void run() {
                        if (job != convJob || page != PAGE_CONVERT || convOption != 3) return;
                        convResult = msg;
                        try { buildKeys(); } catch (Exception ex) { saveProblem(ex); }
                    } });
                } }).start();
            } else {
                listHint(box, rows.get(0)[0] + "  (" + rows.get(0)[1].replaceAll("^\\S+\\s+", "") + ")  =  tap one to add it to your message");
                for (int i = 1; i < rows.size(); i++) {
                    final String value = rows.get(i)[1];
                    LinearLayout r = row();
                    r.setBackground(box(cKey, 10));
                    r.setGravity(Gravity.CENTER_VERTICAL);
                    TextView name = new TextView(this);
                    name.setText(rows.get(i)[0]);
                    name.setTextColor(cInk);
                    name.setTextSize(15);
                    name.setSingleLine(true);
                    name.setEllipsize(TextUtils.TruncateAt.END);
                    name.setPadding(dp(12), 0, dp(6), 0);
                    name.setGravity(Gravity.CENTER_VERTICAL);
                    r.addView(name, new LinearLayout.LayoutParams(0, dp(44), 1f));
                    TextView val = new TextView(this);
                    val.setText(value);
                    val.setTextColor(cInk);
                    val.setTextSize(16);
                    val.setTypeface(Typeface.DEFAULT_BOLD);
                    val.setGravity(Gravity.CENTER_VERTICAL | Gravity.END);
                    val.setPadding(dp(6), 0, dp(14), 0);
                    r.addView(val, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(44)));
                    r.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            tick(v);
                            try { commit((src.endsWith(" ") ? "" : " ") + "= " + value + " "); page = PAGE_ABC; buildKeysSoon(); } catch (Exception ex) { saveProblem(ex); }
                        }
                    });
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    lp.setMargins(dp(3), dp(2), dp(3), dp(2));
                    box.addView(r, lp);
                }
            }
            keysBox.addView(sc, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(2 * (KEY_H + 8))));
            LinearLayout act0 = row();
            TextView back0 = makeKey("Back to keys", 1f, cFn, cInk, 14);
            onPress(back0, cFn, new Runnable() { @Override public void run() { page = PAGE_ABC; buildKeysSoon(); } });
            act0.addView(back0);
            keysBox.addView(act0);
            return;
        }

        String label = isSel[0] ? "Selected text" : "Your text";
        // grammar / rewrite / tone: show WHAT changed. New or changed words in the answer are highlighted, words that were taken out of her text are struck through in red.
        CharSequence srcShow = src.isEmpty() ? "Type or speak a message first" : src;
        CharSequence resShow = convSame() ? convResult.substring(CONV_SAME.length()) : convResult != null ? convResult : src.isEmpty() ? "" : "Working\u2026";
        String changeNote = "";
        if ((convOption == 4 || convOption == 5 || convOption == 12) && convResult != null && !convFailed() && !convSame()
                && !src.isEmpty() && FontStyles.detect(src) < 0) {
            try {
                if (RewriteCheck.plain(src).equals(RewriteCheck.plain(convResult))) changeNote = "only marks or capitals changed, highlighted";
                TextDiff d = TextDiff.compare(src, convResult);
                if (d != null) {
                    android.text.SpannableStringBuilder sa = new android.text.SpannableStringBuilder(src);
                    android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(convResult);
                    for (int i = 0; i < d.aChanged.length; i++) if (d.aChanged[i]) {
                        sa.setSpan(new android.text.style.ForegroundColorSpan(0xFFC62828), d.aStart[i], d.aEnd[i], android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sa.setSpan(new android.text.style.StrikethroughSpan(), d.aStart[i], d.aEnd[i], android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    for (int j = 0; j < d.bChanged.length; j++) if (d.bChanged[j]) {
                        sb.setSpan(new android.text.style.BackgroundColorSpan(0xFFFFE082), d.bStart[j], d.bEnd[j], android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new android.text.style.ForegroundColorSpan(0xFF1E1E1E), d.bStart[j], d.bEnd[j], android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                        sb.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), d.bStart[j], d.bEnd[j], android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                    }
                    srcShow = sa; resShow = sb;
                    if (changeNote.isEmpty()) changeNote = (d.added == 0 && d.removed == 0) ? "nothing to change \u2713" : d.added + " new or changed, highlighted";
                    if (d.removed > 0) label = label + "   \u00B7   red struck-out = taken out";
                }
            } catch (Throwable ignored) { /* the plain texts are shown */ }
        }
        TextView srcBox = panelBox(label, srcShow, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(KEY_H + 8));
        keysBox.addView(srcBox, slp);

        String resLabel = "Result" + (convNote == null || convResult == null ? "" : "   \u00B7   " + convNote)
                + (changeNote.isEmpty() ? "" : "   \u00B7   " + changeNote)
                + (convResult != null && convResult.length() > 90 ? "   \u00B7   drag to scroll" : "");
        final TextView resBox = panelBox(resLabel, resShow, true);
        convResBox = resBox;
        keysBox.addView(resBox, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(KEY_H * 2 + 8)));

        LinearLayout act = row();
        TextView back = makeKey("Back to keys", 1f, cFn, cInk, 14);
        onPress(back, cFn, new Runnable() { @Override public void run() { page = PAGE_ABC; buildKeysSoon(); } });
        act.addView(back);
        // reshuffle: a different version of an AI answer (translate, grammar, rewrite, tone), as often as she likes
        boolean aiAnswer = convOption == 0 || convOption == 4 || convOption == 5 || convOption == 7 || convOption == 12 || convOption == 13
                || (convOption == 1 && Converter.hasDevanagari(src));
        if (aiAnswer && convResult != null && !convFailed()) {
            TextView mix = makeKey("\uD83D\uDD00 Another", 1f, cFn, cInk, 14);
            onPress(mix, cFn, new Runnable() { @Override public void run() { shuffleNext = true; convResult = null; convNote = null; buildKeysSoon(); } });
            act.addView(mix);
        }
        final TextView use = makeKey("Replace my text", 1f, cAcc, cOnAcc, 14);
        onPress(use, cAcc, new Runnable() { @Override public void run() {
            if (convResult == null || convResult.isEmpty()) return;
            if (convFailed()) { convResult = null; buildKeysSoon(); return; }
            if (convSame()) { page = PAGE_ABC; buildKeysSoon(); return; }             // nothing new: her text is not touched
            if (convOfText() && convFor != null && !convFor.equals(currentText(new boolean[1]).trim())) { buildKeysSoon(); return; }     // another text by now: never put the old answer over it
            String out = convResult;
            if (convOption == 3) {
                // units: add the answer after the message instead of replacing it
                commit((src.endsWith(" ") ? "" : " ") + "(" + out + ")");
            } else {
                replaceText(out);
            }
            page = PAGE_ABC; buildKeysSoon();
        } });
        if (convOption == 3) use.setText("Add result");
        else if (convOption >= 8 && convOption <= 11) use.setText("Done");
        if (convFailed()) use.setText("Try again");
        else if (convSame()) use.setText("Keep my text");
        act.addView(use);
        keysBox.addView(act);

        if (src.isEmpty() || convResult != null) return;
        runConversion(src, resBox);
    }

    private void showResult(final int job, final String text) {
        handler.post(new Runnable() { @Override public void run() {
            if (job != convJob || page != PAGE_CONVERT) return;
            convResult = text;
            buildKeys();
        } });
    }

    private boolean shuffleNext = false;                           // the shuffle key was tapped: ask the AI for a different version
    private final List<String> convSeen = new ArrayList<>();       // versions already shown for this text and tab
    private String convSeenKey = "";
    private final java.util.HashMap<String, String> convDoubts = new java.util.HashMap<>();   // the "check ..." note of a version, shown again when that version is shown again

    private void runConversion(final String src, TextView resBox) {
        final int job = ++convJob;
        final int opt = convOption, tone = toneStyle;
        Converter.useExtraKeys(prefs());
        convNote = null;
        convFor = src;
        final String seenKey = opt + "|" + toneStyle + "|" + src;
        if (!seenKey.equals(convSeenKey)) { convSeen.clear(); convDoubts.clear(); convSeenKey = seenKey; }
        final boolean again = shuffleNext && !convSeen.isEmpty();
        shuffleNext = false;
        final List<String> seen = again ? new ArrayList<>(convSeen) : new ArrayList<String>();       // this request's own list: another tap must not change it
        final String key = prefs().getString("aikey", "");
        if (opt == 2) { showResult(job, Converter.toEnglishLetters(src)); return; }
        if (opt >= 8 && opt <= 11) {   // fonts work on the phone at once, no internet
            int st = opt == 8 ? FontStyles.BOLD : opt == 9 ? FontStyles.ITALIC : opt == 10 ? FontStyles.BOLD_ITALIC : fontStyle;   // -1 = Normal
            String styled = st < 0 ? FontStyles.plain(src) : FontStyles.apply(st, src);
            typeStyle = st >= 0 && st != 20 ? st : -1;     // new typing follows the chosen font (not upside down: it would have to be written backwards)
            replaceText(styled);            // applied right away: it stays when she leaves the converter
            paintSpace();
            showResult(job, styled);
            return;
        }
        if (opt == 3 && !Converter.hasCurrency(src)) {
            String r = Converter.units(src, null);
            showResult(job, r.isEmpty() ? "\u26A0 No amounts found. Try \"5 kg\" or \"\u20B9500\"" : r);
            return;
        }
        convStarted = System.currentTimeMillis();
        Converter.stage = "starting";
        handler.postDelayed(new Runnable() { @Override public void run() {
            if (job != convJob || convResult != null || page != PAGE_CONVERT || convResBox == null) return;
            long secs = (System.currentTimeMillis() - convStarted) / 1000;
            if (secs >= 30) {
                convJob++;
                Converter.cancel();
                convResult = CONV_WARN + " Took too long while " + Converter.stage + ". Tap Try again";
                buildKeys();
                return;
            }
            convResBox.setText("Result\nWorking\u2026 " + secs + "s (" + Converter.stage + ")");
            handler.postDelayed(this, 1000);
        } }, 1000);
        final String plainSrc = FontStyles.plain(src);                    // the AI and Google get real letters, never the styled look-alikes
        final int found = FontStyles.detect(src);
        final int keepStyle = found >= 0 ? found : (fontOn() ? typeStyle : -1);
        final java.util.concurrent.atomic.AtomicBoolean answered = new java.util.concurrent.atomic.AtomicBoolean(false);
        new Thread(new Runnable() { @Override public void run() {
            String out;
            if (again && opt != 4 && opt != 5 && opt != 12) Converter.wantAnother(seen);
            // translating (version 133): ONE answer, from the AI (fast Groq first). Only when the AI has not answered after 6 s the translator on the phone answers instead
            // (it is the safety net: slightly less accurate), and then the answer is never swapped again.
            final boolean phoneFirst = true;
            if (opt == 0 || opt == 7 || opt == 13 || (opt == 1 && Converter.hasDevanagari(plainSrc))) {
                final String to = opt == 0 ? "en" : opt == 7 ? "hi" : "bn";
                handler.postDelayed(new Runnable() { @Override public void run() {
                    if (answered.get()) return;
                    new Thread(new Runnable() { @Override public void run() {
                        String f = Converter.phoneTranslate(plainSrc, to);
                        if (f != null && answered.compareAndSet(false, true)) { convNote = "on your phone (the AI was slow)"; showResult(job, f); }
                    } }).start();
                } }, 6000);
            }
            try {
                if (opt == 0) out = Converter.translateFree(plainSrc, mode, key, phoneFirst);
                else if (opt == 1) out = Converter.hasDevanagari(plainSrc) ? Converter.translateToBengali(plainSrc, key, phoneFirst) : Converter.romanToScript(plainSrc, false);     // Hindi letters cannot be "converted": they are translated
                else if (opt == 13) out = Converter.translateToBengali(plainSrc, key, phoneFirst);
                else if (opt == 4 || opt == 5 || opt == 12) {
                    out = better(plainSrc, key, opt == 4 ? RewriteCheck.GRAMMAR : opt == 5 ? RewriteCheck.REWRITE : tone, seen, job, keepStyle);    // her font stays
                }
                else if (opt == 6) out = Converter.romanToScript(plainSrc, true);
                else if (opt == 7) out = Converter.translateToHindi(plainSrc, key, phoneFirst);
                else {
                    String r = Converter.units(src, Converter.usdRates());
                    out = r.isEmpty() ? "\u26A0 No amounts found. Try \"5 kg\" or \"\u20B9500\"" : r;
                }
            } catch (Converter.UserMessage um) {
                out = "\u26A0 " + um.getMessage();
            } catch (java.net.SocketTimeoutException to) {
                out = "\u26A0 The AI took too long. Tap Try again";
            } catch (java.net.UnknownHostException uh) {
                out = "\u26A0 No internet. Check your connection";
            } catch (java.io.IOException io) {
                saveProblem(io);
                out = "\u26A0 Connection problem: " + io.getClass().getSimpleName();
            } catch (Throwable e) {
                saveProblem(e);
                out = "\u26A0 Something went wrong (" + e.getClass().getSimpleName() + "). Tap Try again";
            }
            if (!answered.compareAndSet(false, true)) return;          // the phone translator already answered because the AI was slow: keep that answer
            // "Another" brought nothing usable: the version she had stays
            final boolean none = again && out != null && out.startsWith(CONV_WARN);
            final String last = seen.isEmpty() ? null : seen.get(seen.size() - 1);
            final String done = !none ? out : last.equals(src) ? CONV_SAME + "No other version came. Your message is good as it is." : last;
            handler.post(new Runnable() { @Override public void run() {
                if (job != convJob || page != PAGE_CONVERT) return;                 // an answer to a question she has left behind
                if (done != null && !done.startsWith(CONV_WARN)) {
                    if (again && convSeen.contains(done)) convNote = (none ? "no other version came" : "no other version found") + ", this is the last one" + (convDoubts.containsKey(done) ? "   \u00B7   " + convDoubts.get(done) : "");
                    else convSeen.add(done.startsWith(CONV_SAME) ? src : done);
                }
                showResult(job, done);
            } });
        } }).start();
    }

    /** Grammar, rewrite, tone: a checked answer, "already good", or a plain word on why there is none. Off the main thread. */
    private String better(String text, String key, int kind, List<String> seen, final int job, int font) throws Exception {
        List<String> plain = new ArrayList<>();
        for (String s : seen) plain.add(FontStyles.plain(s));
        final Rewriter.Answer a = Rewriter.write(text, key, kind, plain, new Rewriter.Gone() { @Override public boolean now() { return job != convJob || page != PAGE_CONVERT; } });
        if (a.text == null) return CONV_WARN + " No good answer came. The AI tried, but " + a.wrong + ". Bolchi did not use it, your text is unchanged.";
        if (a.same && !a.marksOnly) {
            if (!seen.isEmpty()) return plain.get(plain.size() - 1).equals(text) ? CONV_SAME + "No other version found. Your message is good as it is." : seen.get(seen.size() - 1);
            return CONV_SAME + (kind == RewriteCheck.GRAMMAR ? "\u2713 The AI found no mistake in it."
                    : kind == RewriteCheck.REWRITE ? "\u2713 Already good. Bolchi found no better way to write it."
                    : "\u2713 Already good for \u201C" + Converter.TONES[kind] + "\u201D. Nothing new to show.");
        }
        final String doubt = a.doubt, shown = font >= 0 ? FontStyles.apply(font, a.text) : a.text;
        if (doubt != null) handler.post(new Runnable() { @Override public void run() { if (job == convJob) { convNote = doubt; convDoubts.put(shown, doubt); } } });
        return shown;
    }

    private void addRecent(String em) {
        String cur = prefs().getString("recent", "");
        StringBuilder b = new StringBuilder(em);
        int n = 1;
        for (String s : cur.trim().split(" ")) {
            if (s.isEmpty() || s.equals(em)) continue;
            if (n >= 32) break;
            b.append(' ').append(s);
            n++;
        }
        prefs().edit().putString("recent", b.toString()).apply();
    }

    // ---------- typing ----------
    private void commit(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (commitAt == 0) commitAt = android.os.SystemClock.uptimeMillis();
        lastTypeAt = System.currentTimeMillis();
        if (clearRepair()) paintCands();
        if (pickedSpace) {
            pickedSpace = false;
            if (" ".equals(s)) {
                dotOpen = false;                                                        // she ended the sentence herself
                CharSequence pb = ic.getTextBeforeCursor(1, 0);
                if (pb != null && pb.length() == 1 && pb.charAt(0) == ' ') return;     // the space is already there
            }
        }
        if (emoSearch && page == PAGE_ABC) {
            if (s.length() == 1 && Character.isLetterOrDigit(s.charAt(0)) && s.charAt(0) < 128) {
                if (emoQuery.length() < 20) emoQuery.append(Character.toLowerCase(s.charAt(0)));
                paintEmojiSearch();
                return;
            }
            if (!" ".equals(s) && s.length() <= 2 && s.charAt(0) < 128) { endEmojiSearch(); return; }
            if (" ".equals(s)) { endEmojiSearch(); return; }
            // anything longer is an emoji she picked: it goes into the text and the search stays open
            ic.commitText(s, 1);
            return;
        }
        deletedBuf.setLength(0);
        if (phonetic() && !noFix && s.length() == 1 && Character.isLetter(s.charAt(0)) && s.charAt(0) < 128) {
            typePhon(s); return;
        }
        if (composing) { ic.finishComposingText(); composing = false; }
        swipeDone = null;
        if (fontOn() && layout == 0 && s.length() == 1 && s.charAt(0) < 128
                && (Character.isDigit(s.charAt(0)) || (Character.isLetter(s.charAt(0)) && !wordsOn())
                    || (typeStyle >= 21 && s.charAt(0) == ' '))) {
            // font mode, digits and boxes without suggestions: the character goes in as its styled look-alike
            boolean dig = Character.isDigit(s.charAt(0));
            if (dig) numTyped.append(s); else numTyped.setLength(0);
            if (s.charAt(0) == ' ') { spaceEnd = true; endWord(ic); spaceEnd = false; tokenEnd(); }          // the word just ended: correct it first
            else { resetWord(); lastWord = ""; token.setLength(0); }
            ic.commitText(FontStyles.apply(typeStyle, s), 1);
            if (dig) paintSugs();
            return;
        }
        if (wordsOn() && s.length() == 1 && (Character.isLetter(s.charAt(0)) || (s.charAt(0) == '\'' && word.length() > 0))) {
            if (word.length() == 0) wordAutoCap = shift && shiftAuto && !capsLock;
            justEnded = "";
            ic.commitText(shown(s), 1);        // in font mode the letter is written styled but tracked plain, so suggestions and auto-correct keep working
            word.append(s);
            keepTap();
            token.append(s);
            fixTyped = null;
            fixShownTyped = fixShownDone = null;
            paintSugsSoon();
            return;
        }
        flushPhon(true);
        boolean digit = s.length() == 1 && Character.isDigit(s.charAt(0));
        if (digit) numTyped.append(s); else numTyped.setLength(0);
        if (digit && shift && shiftAuto && !capsLock) { shift = false; if (page == PAGE_ABC) updateShift(); }       // "10% Hike", "3Pm", "1St": the sentence has begun with the digit
        if ("@".equals(s)) joinAddress(ic);
        if (!digit) dotOpen = false;
        if (" ".equals(s)) { spaceEnd = true; endWord(ic); spaceEnd = false; tokenEnd(); }
        else { resetWord(); lastWord = ""; if (s.length() == 1) token.append(s); else token.setLength(0); }
        ic.commitText(s, 1);
        if (digit || (s.length() == 1 && "=+-*/%\u00D7\u00F7".indexOf(s.charAt(0)) >= 0)) paintSugs();
    }

    private void typeSpace() {
        commit(" ");
        autoShift();
    }

    /** Punctuation sits right after the last word, then a space. */
    private void typeMark(String m) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (emoSearch) { endEmojiSearch(); return; }
        clearRepair();
        if ((".".equals(m) || ",".equals(m)) && numTyped.length() > 0 && word.length() == 0 && phon.length() == 0) {
            // right after a digit a dot or comma belongs to the number ("3.5", "10.30", "1,500", "2.5*4"): no space after it.
            // (It used to come out as "3. 5", and a sum with a decimal point could not be typed at all.)
            CharSequence pb = ic.getTextBeforeCursor(1, 0);
            if (fontOn() || (pb != null && pb.length() == 1 && Character.isDigit(pb.charAt(0)))) {
                lastTypeAt = System.currentTimeMillis();
                deletedBuf.setLength(0);
                ic.commitText(m, 1);
                token.append(m);
                numTyped.setLength(0);
                return;
            }
        }
        deletedBuf.setLength(0);
        flushPhon(true);
        ic.finishComposingText();
        composing = false;
        endWord(ic);
        lastWord = "";
        if (".".equals(m) && (plainField || uriBox || token.indexOf("@") >= 0)) {
            // inside an email or web address: a plain dot, no space after it
            ic.commitText(".", 1);
            token.append('.');
            return;
        }
        tokenEnd();
        CharSequence before = ic.getTextBeforeCursor(1, 0);
        if (before != null && before.length() == 1 && before.charAt(0) == ' ') ic.deleteSurroundingText(1, 0);
        ic.commitText(m + " ", 1);
        dotOpen = ".".equals(m);
        pickedSpace = true;                    // the space bar after a mark adds no second space ("lunch 250,  tea 40" on the test phone, 31 Dec)
        // the symbol pages stay open (like Gboard and Samsung) until she taps ABC, so "???" or "!!!" can be typed in a row;
        // before, ? ! , . jumped back to the letters after one mark (Tara, 22 Dec)
        autoShift();
    }

    /** Backspace held and slid left: the whole word before the cursor goes (with the space after it). */
    private void deleteWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || phon.length() > 0 || (emoSearch && page == PAGE_ABC)) return;
        if (composing) { ic.finishComposingText(); composing = false; }
        CharSequence b = ic.getTextBeforeCursor(80, 0);
        int n = b == null ? 0 : b.length();
        if (n == 0) return;
        int i = n;
        while (i > 0 && Character.isWhitespace(b.charAt(i - 1))) i--;
        while (i > 0 && !Character.isWhitespace(b.charAt(i - 1))) i--;
        if (i == n) return;
        if (wordsOn() && deletedBuf.length() < 2000) deletedBuf.insert(0, b.subSequence(i, n));
        ic.deleteSurroundingText(n - i, 0);
        word.setLength(0);
        token.setLength(0);
        numTyped.setLength(0);
        lastWord = "";
        justEnded = "";
        fixTyped = null;
        fixShownTyped = fixShownDone = null;
        swipeDone = null;
        if (delKeyView != null) tick(delKeyView);
        clearRepair();
        paintSugs();
        autoShift();
    }

    // ---------- emoji search ----------
    private int emoBackLayout;     // the typing layout she was on before the emoji search switched to the English keys

    private void endEmojiSearch() {
        emoSearch = false;
        emoQuery.setLength(0);
        hideGifs();
        paintSugs();
        if (emoBackLayout > 0 && layout == 0) setLayoutTo(emoBackLayout);
        emoBackLayout = 0;
    }

    /** The search row (in place of the word row): what she typed, the emojis found, and a cross to leave. */
    private void paintEmojiSearch() {
        if (gifScroll == null || gifBox == null) return;
        gifJob++;
        gifFor = "";
        gifBox.removeAllViews();
        TextView q = new TextView(this);
        q.setText("\uD83D\uDD0D " + (emoQuery.length() == 0 ? "type a word, e.g. love" : emoQuery.toString()) + "\u258F");
        q.setTextColor(emoQuery.length() == 0 ? cMuted : cInk);
        q.setTextSize(16);
        q.setGravity(Gravity.CENTER);
        q.setPadding(dp(10), 0, dp(10), 0);
        q.setBackground(box(cKey, 8));
        LinearLayout.LayoutParams qlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        qlp.setMargins(0, 0, dp(4), 0);
        gifBox.addView(q, qlp);
        for (final String em : EmojiHints.search(emoQuery.toString(), 30)) {
            TextView et = new TextView(this);
            et.setText(em);
            et.setTextSize(22);
            et.setGravity(Gravity.CENTER);
            et.setPadding(dp(10), 0, dp(10), 0);
            et.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tick(v);
                    InputConnection ic = getCurrentInputConnection();
                    if (ic != null) { ic.commitText(em, 1); addRecent(em); }
                }
            });
            gifBox.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        }
        TextView x = new TextView(this);
        x.setText("\u2715");
        x.setTextColor(cMuted);
        x.setTextSize(18);
        x.setGravity(Gravity.CENTER);
        x.setPadding(dp(14), 0, dp(14), 0);
        x.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { tick(v); endEmojiSearch(); } });
        gifBox.addView(x, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(40)));
        gifScroll.scrollTo(0, 0);
        gifScroll.setVisibility(View.VISIBLE);
        if (sugRow != null) sugRow.setVisibility(View.GONE);
        if (contactScroll != null) contactScroll.setVisibility(View.GONE);
    }

    // ---------- clipboard list and ready replies (tabs of the emoji panel) ----------
    private List<String> loadList(String pref, String def) {
        List<String> out = new ArrayList<>();
        String all = prefs().getString(pref, def);
        if (all == null) return out;
        for (String x : all.split("\u0001")) if (!x.trim().isEmpty()) out.add(x);
        return out;
    }

    private void saveList(String pref, List<String> l) {
        StringBuilder b = new StringBuilder();
        for (String x : l) { if (b.length() > 0) b.append('\u0001'); b.append(x); }
        prefs().edit().putString(pref, b.toString()).apply();
    }

    private String repliesNote;               // the answer to "\uFF0B Save my text here", shown in the replies tab
    private long repliesNoteAt;

    private static final String REPLY_DEFAULTS = "I am in a meeting, will call you back.\u0001On my way.\u0001Please call me when you are free."
            + "\u0001Thank you.\u0001Noted, will do.\u0001Ami ektu pore phone korchi.";

    /** Something was copied: keep it in the list (last 10; never anything marked as a password). */
    private void noteClip(ClipboardManager cm) {
        ClipData d = cm == null ? null : cm.getPrimaryClip();
        if (d == null || d.getItemCount() == 0) return;
        ClipDescription ds = d.getDescription();
        if (ds != null && Build.VERSION.SDK_INT >= 24 && ds.getExtras() != null
                && (ds.getExtras().getBoolean("android.content.extra.IS_SENSITIVE", false))) return;
        CharSequence t = d.getItemAt(0).getText();
        if (t == null) return;
        String sTxt = t.toString().trim();
        if (sTxt.isEmpty() || sTxt.length() > 1000 || sTxt.indexOf('\u0001') >= 0) return;
        if (loadList("clipPins", "").contains(sTxt)) return;
        List<String> l = loadList("clips", "");
        l.remove(sTxt);
        l.add(0, sTxt);
        while (l.size() > 10) l.remove(l.size() - 1);
        saveList("clips", l);
    }

    /** One line of a list tab: an optional small button on the left, the text (tap to write it), a cross to remove it. */
    private void listLine(LinearLayout into, final String text, String left, final Runnable onLeft, final Runnable onX, boolean strong) { listLine(into, text, left, onLeft, null, onX, strong); }

    private void listLine(LinearLayout into, final String text, String left, final Runnable onLeft, final Runnable onTap, final Runnable onX, boolean strong) {
        LinearLayout r = row();
        r.setBackground(box(cKey, 10));
        r.setGravity(Gravity.CENTER_VERTICAL);
        if (left != null) {
            TextView l = new TextView(this);
            l.setText(left);
            l.setTextSize(16);
            l.setGravity(Gravity.CENTER);
            if (onLeft != null) l.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { tick(v); onLeft.run(); } });
            r.addView(l, new LinearLayout.LayoutParams(dp(40), dp(44)));
        }
        TextView t = new TextView(this);
        t.setText(text.replace('\n', ' '));
        t.setTextColor(cInk);
        t.setTextSize(15);
        t.setSingleLine(true);
        t.setEllipsize(TextUtils.TruncateAt.END);
        t.setGravity(Gravity.CENTER_VERTICAL);
        t.setPadding(left == null ? dp(12) : 0, 0, dp(6), 0);
        if (strong) t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                tick(v);
                if (onTap != null) { try { onTap.run(); } catch (Throwable ex) { saveProblem(ex); } return; }
                if (text.startsWith("\u26A0") || text.startsWith("Writing replies")) return;      // a note, not a message to send
                try { commit(text); page = PAGE_ABC; buildKeysSoon(); } catch (Exception ex) { saveProblem(ex); }
            }
        });
        r.addView(t, new LinearLayout.LayoutParams(0, dp(44), 1f));
        if (onX != null) {
            TextView x = new TextView(this);
            x.setText("\u2715");
            x.setTextColor(cMuted);
            x.setTextSize(15);
            x.setGravity(Gravity.CENTER);
            x.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { tick(v); onX.run(); } });
            r.addView(x, new LinearLayout.LayoutParams(dp(40), dp(44)));
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(3), dp(2), dp(3), dp(2));
        into.addView(r, lp);
    }

    private void listHint(LinearLayout into, String text) {
        TextView h = new TextView(this);
        h.setText(text);
        h.setTextColor(cMuted);
        h.setTextSize(13);
        h.setPadding(dp(8), dp(6), dp(8), dp(4));
        into.addView(h);
    }

    private TextView listButton(String text, boolean accent, final Runnable run) {
        TextView b = makeKey(text, 1f, accent ? cAcc : cFn, accent ? cOnAcc : cInk, 14);
        b.setLayoutParams(new LinearLayout.LayoutParams(0, dp(42), 1f));
        onPress(b, accent ? cAcc : cFn, run);
        return b;
    }

    /** The clipboard tab: what she copied lately, pinned ones first. */
    private void buildClips(LinearLayout into) {
        final List<String> pins = loadList("clipPins", "");
        final List<String> clips = loadList("clips", "");
        listHint(into, pins.isEmpty() && clips.isEmpty() ? "Text you copy will show here"
                : "Copied text \u2014 tap to paste \u00B7 \uD83D\uDCCC keeps it for good");
        for (final String c : pins) {
            listLine(into, c, "\uD83D\uDCCC", new Runnable() { @Override public void run() {
                pins.remove(c); saveList("clipPins", pins);
                clips.remove(c); clips.add(0, c); saveList("clips", clips); buildKeysSoon(); } },
                new Runnable() { @Override public void run() { pins.remove(c); saveList("clipPins", pins); buildKeysSoon(); } }, true);
        }
        for (final String c : clips) {
            listLine(into, c, "\uD83D\uDCCD", new Runnable() { @Override public void run() {
                clips.remove(c); saveList("clips", clips);
                if (!pins.contains(c)) pins.add(c); saveList("clipPins", pins); buildKeysSoon(); } },
                new Runnable() { @Override public void run() { clips.remove(c); saveList("clips", clips); buildKeysSoon(); } }, false);
        }
        if (!clips.isEmpty()) {
            LinearLayout r = row();
            r.addView(listButton("Clear the list (pinned ones stay)", false, new Runnable() { @Override public void run() {
                saveList("clips", new ArrayList<String>()); buildKeysSoon(); } }));
            into.addView(r);
        }
    }

    /** The replies tab: answers the AI wrote for the copied message, then her own ready messages. */
    private void buildReplies(LinearLayout into) {
        LinearLayout top = row();
        top.addView(listButton("\u2728 Reply to copied message", true, new Runnable() { @Override public void run() { askReplies(); } }));
        top.addView(listButton("\uFF0B Save my text here", false, new Runnable() { @Override public void run() {
            String mine = "";
            try { mine = currentText(new boolean[1]).trim(); } catch (Throwable ignored) { /* the app would not show its text */ }
            // the answer is written INSIDE this tab: the space bar (where flashSpace shows) is hidden while the emoji panel is open
            if (mine.isEmpty()) { repliesNote = "\u26A0 Nothing to save: type the message in the box first, then open this tab and tap \uFF0B"; repliesNoteAt = System.currentTimeMillis(); buildKeysSoon(); return; }
            if (mine.length() > 2000) { repliesNote = "\u26A0 Too long to save (over 2000 letters). Select the part you want, then tap \uFF0B"; repliesNoteAt = System.currentTimeMillis(); buildKeysSoon(); return; }
            List<String> l = loadList("quickReplies", REPLY_DEFAULTS);
            l.remove(mine); l.add(0, mine);
            while (l.size() > 60) l.remove(l.size() - 1);
            saveList("quickReplies", l);
            repliesNote = "\u2713 Saved: tap it below to write it again";
            repliesNoteAt = System.currentTimeMillis();
            buildKeysSoon(); } }));
        into.addView(top);
        if (repliesNote != null && System.currentTimeMillis() - repliesNoteAt < 8000) listHint(into, repliesNote);
        if (aiReplies != null) {
            for (String a : aiReplies) listLine(into, a, "\u2728", null, null, true);
        }
        if (haveRealReplies()) {
            LinearLayout sh = row();
            sh.addView(listButton("\uD83D\uDD00 Show 3 different replies", false, new Runnable() { @Override public void run() { askReplies(); } }));
            into.addView(sh);
        }
        final List<String> mine = loadList("quickReplies", REPLY_DEFAULTS);
        listHint(into, mine.isEmpty() ? "Type a message, open this tab and tap \uFF0B to keep it here" : "My ready messages \u2014 tap to write");
        for (final String m : mine) {
            listLine(into, m, null, null, new Runnable() { @Override public void run() { mine.remove(m); saveList("quickReplies", mine); buildKeysSoon(); } }, false);
        }
    }

    private int repliesJob;
    private String repliesMsg;                                   // the message the shown replies answer
    private final List<String> repliesSeen = new ArrayList<>();    // replies already shown for it (the shuffle asks for different ones)

    private boolean haveRealReplies() {
        if (aiReplies == null || aiReplies.isEmpty()) return false;
        for (String a : aiReplies) if (a.startsWith("\u26A0") || a.startsWith("Writing replies")) return false;
        return true;
    }

    /** Asks the AI for three answers to the message that was copied last. Asking again for the SAME message gives three different ones. */
    private void askReplies() {
        final String key = prefs().getString("aikey", "");
        String got = "";
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData d = cm == null ? null : cm.getPrimaryClip();
            if (d != null && d.getItemCount() > 0) { CharSequence t = d.getItemAt(0).coerceToText(this); if (t != null) got = t.toString().trim(); }
        } catch (Exception ignored) { /* nothing copied */ }
        if (got.isEmpty()) { List<String> c = loadList("clips", ""); if (!c.isEmpty()) got = c.get(0); }
        aiReplies = new ArrayList<>();
        Converter.useExtraKeys(prefs());
        if (!Converter.anyKey(key)) { aiReplies.add("\u26A0 Save an AI key in the Bolchi app first"); buildKeysSoon(); return; }
        if (got.isEmpty()) { aiReplies.add("\u26A0 Copy the message you received first, then tap again"); buildKeysSoon(); return; }
        if (!got.equals(repliesMsg)) repliesSeen.clear();          // a new message starts fresh; the same one again = "show me different ones"
        repliesMsg = got;
        final List<String> avoid = new ArrayList<>(repliesSeen);
        aiReplies.add("Writing replies to: \u201C" + (got.length() > 40 ? got.substring(0, 40) + "\u2026" : got).replace('\n', ' ') + "\u201D");
        buildKeysSoon();
        final int job = ++repliesJob;
        final String msg = got.length() > 1500 ? got.substring(0, 1500) : got;
        new Thread(new Runnable() { @Override public void run() {
            final List<String> out = new ArrayList<>();
            try {
                out.addAll(Rewriter.replies(msg, key, avoid));
                if (out.isEmpty()) out.add("\u26A0 No good reply came back. Tap again");
            } catch (Throwable first) {
                Throwable t = first;
                if (!(first instanceof Converter.UserMessage)) {
                    // a slow first connection is the usual reason: try once more before giving up
                    try { out.addAll(Rewriter.replies(msg, key, avoid)); t = null; } catch (Throwable second) { t = second; }
                }
                if (t != null) {
                    saveProblem(t);
                    out.clear();
                    out.add("\u26A0 " + (t instanceof Converter.UserMessage ? t.getMessage()
                            : "Could not reach the AI (" + t.getClass().getSimpleName() + "). Check the internet and tap again"));
                } else if (out.isEmpty()) out.add("\u26A0 No reply came back. Tap again");
            }
            handler.post(new Runnable() { @Override public void run() {
                if (job != repliesJob) return;                      // another message was copied and asked for meanwhile
                aiReplies = out;
                for (String o : out) if (!o.startsWith("\u26A0") && !repliesSeen.contains(o)) repliesSeen.add(o);
                while (repliesSeen.size() > 15) repliesSeen.remove(0);
                if (page == PAGE_EMOJI && emojiTab == TAB_REPLIES) buildKeys();
            } });
        } }).start();
    }

    private void deleteOne() {
        slipDeleted();
        deleteOne0();
        shiftAfterDelete();
        handler.postDelayed(new Runnable() { @Override public void run() { shiftAfterDelete(); } }, 90);   // the app may show the shorter text a moment later
    }

    /** After deleting, the capital for the start of a message / sentence comes back (it stayed off after "type a letter, delete it, start again"). A capital she switched on by hand is left alone. */
    private void shiftAfterDelete() {
        try { if (!shift || shiftAuto) autoShift(); } catch (Throwable ignored) { /* a help only */ }
    }

    private void deleteOne0() {
        flushSugs();
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        lastTypeAt = System.currentTimeMillis();
        if (clearRepair()) paintCands();
        if (emoSearch && page == PAGE_ABC) {
            if (emoQuery.length() == 0) endEmojiSearch();
            else { emoQuery.setLength(emoQuery.length() - 1); paintEmojiSearch(); }
            return;
        }
        if (phon.length() > 0) {
            phon.setLength(phon.length() - 1);
            ic.setComposingText(phon.toString(), 1);
            if (phon.length() == 0) { ic.finishComposingText(); candJob++; cands = new ArrayList<>(); paintCands(); }
            else askSuggestions();
            return;
        }
        if (composing) { ic.finishComposingText(); composing = false; }
        if (undoMessageFix(ic)) { paintSugs(); return; }      // version 144: right after a whole-message fix, backspace puts the old text back
        if (token.length() > 0) token.setLength(token.length() - 1);
        if (numTyped.length() > 0) numTyped.setLength(numTyped.length() - 1);
        fixShownTyped = fixShownDone = null;
        if (undoFix(ic)) { paintSugs(); return; }      // (the row still showed the two choices of a correction that is undone now)
        if (swipeDone != null) {
            boolean there = swipeWordIsThere(ic);
            int len = swipeDone.length();
            swipeDone = null;
            if (there) { ic.deleteSurroundingText(len, 0); word.setLength(0); paintSugs(); autoShift(); return; }
        }
        CharSequence sel = ic.getSelectedText(0);
        if (sel != null && sel.length() > 0) { if (wordsOn() && sel.length() < 2000) { deletedBuf.setLength(0); deletedBuf.append(sel); } ic.commitText("", 1); resetWord(); paintSugs(); return; }
        CharSequence b = ic.getTextBeforeCursor(26, 0);
        int n = b == null ? 0 : b.length();
        boolean pair = n >= 2 && Character.isSurrogatePair(b.charAt(n - 2), b.charAt(n - 1));
        boolean marked = n >= 2 && (b.charAt(n - 1) == 0x0336 || b.charAt(n - 1) == 0x0332);   // letter + strikethrough/underline mark
        if (n > 0 && wordsOn() && deletedBuf.length() < 2000) deletedBuf.insert(0, b.subSequence(n - (pair || marked ? Math.min(2, n) : 1), n));
        if (n > 0 && wordsOn() && !privateBox && !plainField && !uriBox && !fontOn() && Character.isLetter(b.charAt(n - 1))) {      // version 161: the word being repaired is remembered as it stood
            int from = n;
            while (from > 0 && Character.isLetter(b.charAt(from - 1))) from--;
            if (from > 0 || n < 26) mend.deleting(b.subSequence(from, n).toString());
        }
        if (pair || marked) ic.deleteSurroundingText(2, 0);
        else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
        if (wordsOn()) {
            // keep following the word that is left before the cursor
            int end = Math.max(0, n - (pair || marked ? 2 : 1)), st = end;
            while (st > 0 && (Character.isLetter(b.charAt(st - 1)) || b.charAt(st - 1) == '\'')) st--;
            if (fontOn()) { if (word.length() > 0) word.setLength(word.length() - 1); }   // text is styled: keep the plain letters in step
            else {
                if (word.length() == 0) wordAutoCap = false;   // an older word picked up again: its capital may be a name
                word.setLength(0);
                if (end - st < 25 && st < end) word.append(b, st, end);
            }
            paintSugs();
        } else if (sugRow != null) {
            paintSugs();
        }
    }

    private void onEnter() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        flushPhon(true);
        ic.finishComposingText();
        composing = false;
        endWord(ic);
        tokenEnd();
        lastWord = "";
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ei != null) {
            int action = ei.imeOptions & EditorInfo.IME_MASK_ACTION;
            boolean noEnterAction = (ei.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0;
            boolean multiLine = (ei.inputType & EditorInfo.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
            if (!noEnterAction && !multiLine && action != EditorInfo.IME_ACTION_NONE
                    && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                ic.performEditorAction(action);
                if (action == EditorInfo.IME_ACTION_SEND) textSent();
                return;
            }
        }
        sendKeyChar('\n');
        autoShift();
    }

    private void onShift() {
        long now = System.currentTimeMillis();
        if (capsLock) { capsLock = false; shift = false; }
        else if (shift && now - lastShiftTap < 400) { capsLock = true; }
        else { shift = !shift; }
        shiftAuto = false;
        lastShiftTap = now;
        updateShift();
    }

    /** Capital letter at the start of a message or a new sentence. */
    private void autoShift() {
        if (page != PAGE_ABC || capsLock) return;
        EditorInfo ei = getCurrentInputEditorInfo();
        if (ei == null) return;
        int cls = ei.inputType & EditorInfo.TYPE_MASK_CLASS;
        int var = ei.inputType & EditorInfo.TYPE_MASK_VARIATION;
        if (cls != EditorInfo.TYPE_CLASS_TEXT || var == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
                || var == EditorInfo.TYPE_TEXT_VARIATION_URI || var == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD
                || var == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD) {
            if (shift) { shift = false; updateShift(); }
            return;
        }
        InputConnection ic = getCurrentInputConnection();
        boolean start = false;
        if (ic != null) {
            CharSequence b = ic.getTextBeforeCursor(3, 0);
            if (b == null || b.length() == 0) start = true;
            else {
                String s = b.toString();
                start = s.endsWith("\n") || s.endsWith(". ") && !s.endsWith(".. ") || s.endsWith("? ") || s.endsWith("! ");
            }
        }
        if (shift != start) { shift = start; shiftAuto = start; updateShift(); }
    }

    private void updateShift() {
        boolean up = shift || capsLock;
        for (TextView t : letterKeys) {
            String s = t.getText().toString();
            t.setText(up ? s.toUpperCase() : s.toLowerCase());
            t.setTextSize(TypedValue.COMPLEX_UNIT_DIP, up ? letterDp * 0.9f : letterDp);
        }
        if (shiftKey != null) {
            shiftKey.setText(capsLock ? "⇪" : "⇧");
            face(shiftKey, up ? cKey : cFn);
            shiftKey.setTextColor(up ? cAcc : cInk);
        }
    }

    private void showPicker() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showInputMethodPicker();
    }

    @Override
    public boolean onEvaluateFullscreenMode() {
        return false;
    }

    @Override
    public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        try { startBox(info, restarting); } catch (Throwable t) { saveProblem(t); }
        try { noteBack(); } catch (Throwable ignored) { /* a note only */ }
    }

    private void startBox(EditorInfo info, boolean restarting) {
        spaceHeld = false;                       // a space whose finger never lifted belongs to the last box
        phon.setLength(0);
        cands = new ArrayList<>();
        word.setLength(0);
        fixTyped = null;
        Converter.useExtraKeys(prefs());                                  // free backup AI keys saved in the Bolchi app
        voiceScript[0] = prefs().getBoolean("bnScript", false);          // may have been changed in the Bolchi app
        voiceScript[1] = prefs().getBoolean("hiScript", false);
        paintChips();
        if (!restarting) desiRecent = 0;       // a new box starts fresh: Banglish typed in the last chat must not hold back corrections here
        final String prevApp = curApp;
        curApp = info == null || info.packageName == null ? "" : info.packageName;
        // version 140 (Tara: "make this setting default ... for speaking or writing", then "WhatsApp like this, but apps like Google and email should be English by default"):
        // in a DIFFERENT app than the last one the keyboard starts on Bangla (Banglish speaking, Bangla typing keys) in chat apps like WhatsApp, and on English (English keys, English speaking)
        // everywhere else. Inside the same app her last choice stays, so it does not flip while she chats.
        if (!restarting && !listening && !curApp.equals(prevApp)) {
            boolean chat = CHAT_APPS.contains(curApp);
            int want = chat ? MODE_BN : MODE_EN;   // she asked for it (twice): English chip + English keys in Google, email, websites; Bangla in chat apps
            if (mode != want) { mode = want; prefs().edit().putInt("mode", want).apply(); }
            // chat apps: speaking Bangla / Hindi comes out in English letters (Banglish / Hinglish), English words as English words
            if (chat && voiceScript[0]) { voiceScript[0] = false; prefs().edit().putBoolean("bnScript", false).apply(); }
            if (chat && voiceScript[1]) { voiceScript[1] = false; prefs().edit().putBoolean("hiScript", false).apply(); }
            paintChips();
            emoBackLayout = 0;               // an emoji search left open in the last app must not bring its layout back here: the start rule decides
            setLayoutTo(0);      // English keys everywhere: in chats they type Banglish (English letters); the Bangla keys (layout 1) write Bengali SCRIPT, which she does not want as the start
        }
        if (!restarting && CHAT_APPS.contains(curApp)) {      // chats always speak Banglish / Hinglish (English letters) when a box opens, whatever was switched before
            if (voiceScript[0]) { voiceScript[0] = false; prefs().edit().putBoolean("bnScript", false).apply(); }
            if (voiceScript[1]) { voiceScript[1] = false; prefs().edit().putBoolean("hiScript", false).apply(); }
        }
        lastWord = "";
        justEnded = "";
        if (!restarting) sfOld = sfNew = null;          // the undo of a whole-message fix belongs to the box it was made in
        deletedBuf.setLength(0);
        // a message that was taken out of the box when a GIF was sent is offered back here, once, in the same app
        // (not in the "Add a caption" box of the GIF preview: there it would go along with the GIF after all)
        if (gifHeld != null) {
            String hint = info == null || info.hintText == null ? "" : info.hintText.toString().toLowerCase();
            if (System.currentTimeMillis() - gifHeldAt > 5 * 60 * 1000L || !curApp.equals(gifHeldApp)) gifHeld = null;
            else if (!hint.contains("caption")) deletedBuf.append(gifHeld);
        }
        emoSearch = false;
        emoQuery.setLength(0);
        boolean layoutBack = emoBackLayout > 0 && layout == 0;       // an emoji search was open when the box changed: her typing layout comes back
        if (layoutBack) { layout = emoBackLayout; prefs().edit().putInt("layout", layout).apply(); }
        emoBackLayout = 0;
        pickedSpace = false;
        clearRepair();               // choices offered for a word of the last box mean nothing here
        stopTail = "";
        fixShownTyped = fixShownDone = null;
        clearOtp();
        clearSms();
        loadContactsSoon();
        final String gk = prefs().getString("giphyKey", "").trim();
        if (!gk.isEmpty() && System.currentTimeMillis() - gifWarmAt > 4 * 60 * 1000L) {
            gifWarmAt = System.currentTimeMillis();
            new Thread(new Runnable() { @Override public void run() { Gifs.warmUp(gk); } }).start();
        }
        handler.post(new Runnable() { @Override public void run() { showSmsCode(true); } });
        List<String> mine = new ArrayList<>();
        for (String m : prefs().getString("myWords", "").split("\n")) {
            m = m.trim();
            if (m.isEmpty()) continue;
            String right = m;
            int eq0 = m.indexOf('=');
            if (eq0 > 0 && eq0 < m.length() - 1) right = m.substring(eq0 + 1).trim();
            if (hasBengali(right) || hasDevanagari(right)) continue;       // a Bengali / Hindi word: offered on the Bangla / Hindi keys (loadSavedWords)
            mine.add(m);
            for (String part : m.split("[^A-Za-z]+")) { Words.addOwn(part); Words.addKept(part); }   // her saved names are never flagged
        }
        myWords = mine.toArray(new String[0]);
        loadSavedWords(prefs().getString("myWords", ""));
        List<String> nums = new ArrayList<>();
        for (String n : prefs().getString("myNumbers", "").split("\n")) { n = n.trim(); if (!n.isEmpty()) nums.add(n); }
        myNumbers = nums.toArray(new String[0]);
        int cls = info.inputType & EditorInfo.TYPE_MASK_CLASS;
        fieldClass = cls;
        numTyped.setLength(0);
        smartOff = prefs().getString("smartOff", "");
        meaningOffer = null;
        if (!restarting) { toolsOut = toolsNote = null; toolsJob++; toldNo = ""; toldNext = null; tellJob++; }
        if (!restarting && layout != 0 && Handoff.waiting() != null) flashSpace("Photo words: emoji key, then \u2728");
        if (!restarting) { dropSpokenOffer(); remindKept = null; smartWhat = null; smartShows = 0; smartDone = null; }      // (a restart is the same box: apps do it while she speaks)
        learnOffer = null;
        mend.forgetNow();
        String boxHint = ((info.hintText == null ? "" : info.hintText.toString()) + " " + (info.label == null ? "" : info.label.toString())).toLowerCase(java.util.Locale.ROOT);
        amountBox = boxHint.matches("(?s).*(amount|\\brs\\b|\u20B9|rupee|price|salary|budget|taka).*");
        if (boxHint.matches("(?s).*\\b(otp|pin|password|passcode|cvv|account|a/c|phone|mobile|card)\\b.*") || (info.inputType & 0xfff) == (EditorInfo.TYPE_CLASS_NUMBER | EditorInfo.TYPE_NUMBER_VARIATION_PASSWORD)) amountBox = false;
        int var = info.inputType & EditorInfo.TYPE_MASK_VARIATION;
        boolean wasNoFix = noFix;
        boolean text = cls == EditorInfo.TYPE_CLASS_TEXT;
        noFix = text && (var == EditorInfo.TYPE_TEXT_VARIATION_PASSWORD
                || var == EditorInfo.TYPE_TEXT_VARIATION_WEB_PASSWORD || var == EditorInfo.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        uriBox = text && var == EditorInfo.TYPE_TEXT_VARIATION_URI;
        privateBox = (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
        plainField = !text || var == EditorInfo.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
        int act = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        plainBox = plainField || uriBox || noFix || var == EditorInfo.TYPE_TEXT_VARIATION_FILTER
                || act == EditorInfo.IME_ACTION_SEARCH || act == EditorInfo.IME_ACTION_GO;
        token.setLength(0);
        try { lostBox(info, restarting, boxHint); } catch (Throwable t) { saveProblem(t); }
        if (keysBox == null) return;
        // a new box ends caps lock completely: shift went with it, so autoShift() below decides afresh (and marks its own capital as automatic);
        // before, shift stayed on as if she had pressed it, so the first word counted as a name and was never auto-corrected
        if (capsLock) { capsLock = false; shift = false; shiftAuto = false; updateShift(); }
        int want = (cls == EditorInfo.TYPE_CLASS_NUMBER || cls == EditorInfo.TYPE_CLASS_PHONE) ? PAGE_SYM1 : PAGE_ABC;
        if (page != want || wasNoFix != noFix || layoutBack || (want == PAGE_SYM1 && numberStrip() != (sugRow != null))) { page = want; buildKeys(); }
        paintEnter();
        paintSugs();
        autoShift();
        spaceText = null;
        paintSpace();
    }

    // ---------- look ----------
    private void nextTheme() { applyTheme((theme + 1) % Themes.count()); }

    private void applyTheme(int idx) {
        theme = idx;
        prefs().edit().putInt("theme", theme).putString("themeName", Themes.NAMES[theme]).apply();
        if (listening) stopListening(null);
        page = PAGE_ABC;
        setInputView(onCreateInputView());
        flashSpace(Themes.NAMES[theme]);
    }

    /** Every theme as a small square in a scrolling grid: tap one to use it. */
    private void buildThemes() {
        final int perRow = 6;
        ScrollView sv = new ScrollView(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        // the palette comes in sections (Subtle, Colourful, Bold, See-through); inside each, the newest sets first (Tara, 22 Dec)
        for (int sec = 0; sec < Themes.SECTION_NAMES.length; sec++) {
          java.util.ArrayList<Integer> list = new java.util.ArrayList<>();
          for (int rk = 0; rk < 3; rk++)
              for (int i = 0; i < Themes.count(); i++) if (Themes.section(i) == sec && Themes.rank(i) == rk) list.add(i);
          if (list.isEmpty()) continue;
          TextView head = new TextView(this);
          head.setText(Themes.SECTION_NAMES[sec] + "  (" + list.size() + ")");
          head.setTextColor(cInk);
          head.setTextSize(15);
          head.setTypeface(Typeface.DEFAULT_BOLD);
          head.setPadding(dp(8), dp(sec == 0 ? 4 : 12), dp(8), dp(2));
          col.addView(head);
          for (int i0 = 0; i0 < list.size(); i0 += perRow) {
            LinearLayout r = row();
            for (int c = 0; c < perRow; c++) {
                if (i0 + c >= list.size()) { r.addView(spacer(1f)); continue; }
                final int idx = list.get(i0 + c);
                TextView sw = new TextView(this);
                boolean cur = idx == theme;
                sw.setText(cur ? "\u2713" : Themes.glass(idx) ? "\u25C7" : "Aa");      // a diamond marks the see-through ones
                sw.setTextSize(cur ? 20 : 15);
                sw.setTypeface(Typeface.DEFAULT_BOLD);
                sw.setGravity(Gravity.CENTER);
                sw.setTextColor(Themes.color(idx, Themes.INK));
                GradientDrawable g = new GradientDrawable();
                g.setColor(Themes.color(idx, Themes.BG));
                if (Themes.combo(idx)) {
                    // a colourful combination: the square shows its colours side by side
                    // each colour is a hard-edged stripe (two equal stops per colour)
                    int[] sw2 = Themes.swatch(idx);
                    if (sw2.length == 1) sw2 = new int[]{sw2[0], sw2[0]};
                    int[] stops = new int[sw2.length * 2];
                    for (int k = 0; k < sw2.length; k++) { stops[2 * k] = sw2[k]; stops[2 * k + 1] = sw2[k]; }
                    g.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
                    g.setColors(stops);
                }
                g.setCornerRadius(dp(10));
                g.setStroke(dp(cur ? 4 : 3), cur ? Themes.color(idx, Themes.INK) : Themes.color(idx, Themes.ACCENT));
                sw.setBackground(g);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(46), 1f);
                lp.setMargins(dp(3), dp(3), dp(3), dp(3));
                sw.setLayoutParams(lp);
                sw.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { tick(v); applyTheme(idx); }
                });
                r.addView(sw);
            }
            col.addView(r);
          }
        }
        sv.addView(col, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        // no extra button: tap a colour, or tap the palette button again, to go back to the keys
        keysBox.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(KEY_H * 5 + 14)));
    }

    private void flashSpace(String s) {
        handler.removeCallbacks(clearSpace);
        spaceText = s;
        paintSpace();
        handler.postDelayed(clearSpace, 1500);
    }

    private void paintSpace() {
        if (spaceKey == null) return;
        String s = spaceText != null ? spaceText : listening ? "Listening…" : tidyBusy ? "Correcting…"
                : fontOn() ? FontStyles.apply(typeStyle, FontStyles.NAMES[typeStyle]) + "  (font on)" : "Bolchi";
        spaceKey.setText(s);
    }

    private void toggleVoiceScript() {
        int i = mode == MODE_BN ? 0 : 1;
        voiceScript[i] = !voiceScript[i];
        prefs().edit().putBoolean(i == 0 ? "bnScript" : "hiScript", voiceScript[i]).apply();
        paintChips();
        flashSpace(i == 0 ? (voiceScript[0] ? "Speak \u2192 \u09ac\u09be\u0982\u09b2\u09be script" : "Speak \u2192 Banglish")
                : (voiceScript[1] ? "Speak \u2192 \u0939\u093f\u0902\u0926\u0940 script" : "Speak \u2192 Hinglish"));
    }

    private void paintChips() {
        if (chips.size() == 3) {
            chips.get(0).setText("Bangla");            // the tabs always keep their English names; what Speak writes is shown when a tab is tapped and in the Bolchi app
            chips.get(1).setText("Hindi");
        }
        for (int i = 0; i < chips.size(); i++) {
            TextView c = chips.get(i);
            boolean on = i == mode;
            c.setBackground(box(on ? cInk : cKey, 20));
            c.setTextColor(on ? cKey : cInk);
            c.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        }
    }

    private void paintMic() {
        if (mic == null) return;
        mic.setText(listening ? "● Stop" : "🎤 Speak");
        mic.setBackground(box(listening ? cInk : cAcc, 20));
        mic.setTextColor(listening ? cKey : cOnAcc);
    }

    // ---------- voice ----------
    private void setMode(int m) {
        if (m == mode) return;
        boolean was = listening;
        final int oldMode = mode;
        if (was) stopListening(null);
        mode = m;
        prefs().edit().putInt("mode", m).apply();
        // the tab also sets the typing language (the letter-key layouts she picked stay as they are)
        setLayoutTo(m == MODE_EN ? 0 : m == MODE_BN ? (layout == 3 ? 3 : 1) : (layout == 4 ? 4 : 2));
        paintChips();
        if (m == MODE_EN && oldMode != MODE_EN) fixMessage(false);      // version 144: switching Bangla / Hindi -> English puts the English sentences of the message right
        if (was) startListening();
    }

    private String convert(String heard) {
        String out;
        if (mode == MODE_BN) out = voiceScript[0] ? SpokenEnglish.mixed(heard) : latin(Translit.toBanglish(heard), "Bangla tab");      // Bengali letters: the English words still come out in English
        else if (mode == MODE_HI) out = voiceScript[1] ? heard : latin(HindiTranslit.toHinglish(heard), "Hindi tab");
        else out = latin(heard, "English tab");
        if (Smart.on(smartOff, Smart.TRAIN)) {
            if (!Train.loaded()) Train.load(prefs().getString("trainFix", ""));
            out = Train.apply(out);                   // the words she taught it by reading aloud
        }
        return applyVoiceFix(out);
    }

    private long latinNotedAt;

    /**
     * Speak is set to English letters: whatever brings Bengali or Hindi letters all the same (the phone's listener on the English tab or with mixed listening, the AI clean-up)
     * is written in English letters here. The Bolchi app shows where such letters came from ("Bengali letters came from").
     */
    private String latin(String text, String from) {
        if (text == null || !hasBengali(text) && !hasDevanagari(text.replace("\u0964", "").replace("\u0965", ""))) return text;      // (the danda alone is no letter)
        String out = HindiTranslit.toHinglish(Translit.toBanglish(text));
        try {
            long now = System.currentTimeMillis();
            if (now - latinNotedAt > 10000) {
                latinNotedAt = now;
                prefs().edit().putString("letterWhy", "[" + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date()) + "] " + from).apply();
            }
        } catch (Throwable ignored) { /* a note only */ }
        return out;
    }

    /** The words she speaks go into the same memory as the words she types: used 2+ times they are offered first while typing, and the next word is predicted from them. */
    private void learnFromSpeech(String said) {
        try {
            if (said == null || noFix || privateBox) return;
            String prev = "";
            int n = 0;
            for (String tok : said.trim().split("\\s+")) {
                String sc = tok.replaceAll("^[\\p{Punct}\u0964\u0965]+|[\\p{Punct}\u0964\u0965]+$", "");
                if (hasBengali(sc) || hasDevanagari(sc)) { Words.recordSeq(prev, sc); prev = sc.toLowerCase(java.util.Locale.ROOT); n++; continue; }     // a word spoken as Bengali / Hindi script
                String w = bare(tok);
                if (w.length() < 2 || !w.matches("[a-z']+")) { prev = ""; continue; }
                Words.record(prev, w);
                prev = w;
                n++;
            }
            usageEdits += n;
            if (usageEdits >= 25) saveUsage();
        } catch (Throwable ignored) { /* a help only */ }
    }

    // ---------- memory of her corrections: a word she repaired once is repaired by itself next time ----------
    private java.util.HashMap<String, String> voiceFix;

    private java.util.HashMap<String, String> voiceFixMap() {
        if (voiceFix == null) {
            voiceFix = new java.util.LinkedHashMap<>();      // in the order learned, so the oldest goes first when full
            for (String line : prefs().getString("voiceFix", "").split("\n")) {
                int e = line.indexOf('=');
                if (e > 0 && e < line.length() - 1) voiceFix.put(line.substring(0, e), line.substring(e + 1));
            }
        }
        return voiceFix;
    }

    /** Remembers "wrong -> right" (latest 300). */
    private void learnVoiceFix(String wrong, String right) {
        if (privateBox) return;
        try {
            String w = bare(wrong), r = right == null ? "" : right.trim();
            if (w.length() < 2 || r.isEmpty() || w.equalsIgnoreCase(r)) return;
            java.util.HashMap<String, String> m = voiceFixMap();
            if (!Train.loaded()) Train.load(prefs().getString("trainFix", ""));
            java.util.Map<String, String> taught = Train.all();
            if (taught.remove(w) != null) { prefs().edit().putString("trainFix", Train.save(taught)).apply(); Train.load(Train.save(taught)); }       // what she corrects by hand counts more
            m.remove(w);
            m.put(w, r);
            StringBuilder b = new StringBuilder();
            int skip = Math.max(0, m.size() - 300);
            for (java.util.Map.Entry<String, String> e : m.entrySet()) { if (skip-- > 0) continue; b.append(e.getKey()).append('=').append(e.getValue()).append('\n'); }
            prefs().edit().putString("voiceFix", b.toString()).apply();
        } catch (Throwable ignored) { /* a help only */ }
    }

    private String applyVoiceFix(String text) {
        if (text == null || text.isEmpty()) return text;
        java.util.HashMap<String, String> m = voiceFixMap();
        String[] tok = text.split(" ", -1);
        boolean any = false;
        for (int i = 0; i < tok.length; i++) {
            String w = bare(tok[i]);
            String r = w.isEmpty() ? null : m.get(w);
            if (r == null && w.length() >= 4 && w.matches("[a-z']+")) r = Words.rememberedSpelling(w);     // her own spelling of a word she uses a lot
            if (r == null && w.length() >= 4 && w.matches("[a-z']+")) r = Words.personalEnglish(w);          // an English word she uses herself ("biuti" -> "beauty")
            if (r == null) continue;
            int at = tok[i].toLowerCase(java.util.Locale.ROOT).indexOf(w);
            if (at < 0) continue;
            tok[i] = tok[i].substring(0, at) + Words.matchCase(tok[i].substring(at, at + w.length()), r) + tok[i].substring(at + w.length());
            any = true;
        }
        if (!any) return text;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < tok.length; i++) { if (i > 0) b.append(' '); b.append(tok[i]); }
        return b.toString();
    }

    private void startListening() {
        speaker.stop();                 // the microphone must not hear the phone reading
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            flashSpace("Allow the mic in the Bolchi app");
            try {
                Intent i = new Intent(this, SetupActivity.class);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
            } catch (Exception e) { /* setup screen unavailable */ }
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            flashSpace("Turn on the Google app for voice");
            return;
        }
        flushPhon(true);
        listening = true;
        HandsFreeRun.giveWay(true);
        firstRound = true;
        // Stop and Speak again at once: what she said before the Stop still stands right before the cursor and its correction is not finished. It stays part of this dictation,
        // or its correction would come back to a keyboard that has forgotten it and be thrown away.
        InputConnection ic0 = getCurrentInputConnection();
        CharSequence before0 = ic0 == null || spokenAll.length() == 0 || spokenTab != mode || noMark(spokenAll.toString()).equals(noMark(tidyDone)) ? null : ic0.getTextBeforeCursor(spokenAll.length(), 0);
        if (before0 == null || !before0.toString().equals(spokenAll.toString())) {
            spokenAll.setLength(0);
            tidyPendOut = null;
            tidyDone = "";
            tidyJob++;
        }
        spokenTab = mode;
        lastPartial = "";
        engineMark = "";
        tidyFailedAt = 0;
        tidyTries = 0;
        handler.removeCallbacks(tidyAgain);
        failRounds = 0;
        composing = false;
        paintMic();
        paintSpace();
        if (!aiTidy) flashSpace("Correction is OFF: hold Speak");
        beginRound();
    }

    private void freshRecognizer() {
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception e) { /* already gone */ }
        }
        // Phone's own voice engine, as in build-13 (forcing Google's engine made Bangla worse for Tara).
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(this);
    }

    // The phone's voice engine beeps every time it starts and stops. We restart it after every pause,
    // so it would beep again and again: silence those beeps (only the first start is heard).
    private static final int[] BEEP_STREAMS = {AudioManager.STREAM_MUSIC, AudioManager.STREAM_NOTIFICATION, AudioManager.STREAM_SYSTEM};
    private final boolean[] hushed = new boolean[BEEP_STREAMS.length];
    private boolean firstRound;
    private final Runnable unhush = new Runnable() {
        @Override public void run() {
            AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
            for (int k = 0; k < BEEP_STREAMS.length; k++) {
                if (!hushed[k]) continue;
                hushed[k] = false;
                try { if (am != null) am.adjustStreamVolume(BEEP_STREAMS[k], AudioManager.ADJUST_UNMUTE, 0); } catch (Exception ignored) { }
            }
        }
    };

    private void hushBeep() {
        AudioManager am = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        if (am == null) return;
        for (int k = 0; k < BEEP_STREAMS.length; k++) {
            try {
                if (hushed[k] || am.isStreamMute(BEEP_STREAMS[k])) continue;   // already silent: leave it alone
                am.adjustStreamVolume(BEEP_STREAMS[k], AudioManager.ADJUST_MUTE, 0);
                hushed[k] = true;
            } catch (Exception ignored) { /* not allowed for this stream */ }
        }
        handler.removeCallbacks(unhush);
        handler.postDelayed(unhush, 900);
    }

    private void beginRound() {
        try {
            if (firstRound) firstRound = false; else hushBeep();
            if (recognizer == null) freshRecognizer();
            String lang = MODE_LANG[mode];
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5);       // the other guesses are kept: a tap on a wrong word offers them
            i.putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, getPackageName());
            // a pause of about 2.5 s ends a stretch, so the AI fix arrives soon; listening restarts by itself
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L);
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 2000L);
            i.putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 15000L);
            // Trial, off unless she switches it on in the Bolchi app: Android 14+ can let the engine change between Bengali / Hindi and English
            // inside one sentence. Engines that do not know this simply ignore it.
            if (Build.VERSION.SDK_INT >= 34 && mode != MODE_EN && prefs().getBoolean("langSwitch", false)) {
                i.putExtra(RecognizerIntent.EXTRA_ENABLE_LANGUAGE_SWITCH, RecognizerIntent.LANGUAGE_SWITCH_BALANCED);
                i.putStringArrayListExtra(RecognizerIntent.EXTRA_LANGUAGE_SWITCH_ALLOWED_LANGUAGES,
                        new ArrayList<>(java.util.Arrays.asList(lang, "en-IN")));
            }
            // Android 13+: the phone's listener may put punctuation in by itself. Never asked for before version 160. Not every engine and language can; others ignore it.
            // On the Bangla / Hindi tabs only when she switches it on in the Bolchi app: a change there once made her Bengali listening worse (version 16).
            if (engineMarksOn()) {
                i.putExtra("android.speech.extra.ENABLE_FORMATTING", "quality");
                i.putExtra("android.speech.extra.HIDE_PARTIAL_TRAILING_PUNCTUATION", true);
            }
            // names and words she uses: the engine is told to expect them (Android 13+, only some engines use it): "Claude" came out as "Court" on the English listener
            if (Build.VERSION.SDK_INT >= 33) {
                ArrayList<String> bias = new ArrayList<>(java.util.Arrays.asList("Claude", "Gemini", "ChatGPT", "Gmail", "Outlook", "Bolchi", "WhatsApp", "Google", "OpenAI", "Copilot",
                        "Excel", "PowerPoint", "Teams", "Zoom", "LinkedIn", "Paytm", "PhonePe", "Instagram", "Facebook", "YouTube"));
                try {
                    for (String line : prefs().getString("myWords", "").split("\\n")) {
                        String w = line.trim();
                        if (!w.isEmpty() && w.length() <= 30 && w.matches("[A-Za-z0-9 .'@_-]+") && !bias.contains(w) && bias.size() < 60) bias.add(w);
                    }
                } catch (Throwable ignored) { /* the built-in list is enough */ }
                i.putStringArrayListExtra("android.speech.extra.BIASING_STRINGS", bias);
            }
            recognizer.startListening(i);
        } catch (Exception e) {
            retryLater();
        }
    }

    private boolean engineMarksOn() {
        int want = prefs().getInt("engineMarks", 1);          // 0 = never, 1 = English tab, 2 = every tab
        return Build.VERSION.SDK_INT >= 33 && (want == 2 || want == 1 && mode == MODE_EN);
    }

    /** The mark the phone's own listener put at the end of the last stretch ("?" or "!"), "" when none. It is written only when the sentence is over, like every other mark. */
    private String engineMark = "";

    /** What was heard without a mark at its very end: a pause is not yet the end of a sentence. */
    private static String noMark(String heard) {
        int n = heard.length();
        if (heard.matches("(?is).*\\b([ap]\\.m|rs|dr|mr|mrs|etc)\\.")) return heard;      // "at 5 p.m."
        while (n > 0 && (".?!\u0964\u2026".indexOf(heard.charAt(n - 1)) >= 0 || heard.charAt(n - 1) == ' ')) n--;
        return n == 0 ? heard : heard.substring(0, n);
    }

    /** The listener begins every stretch with a capital when it punctuates: in the middle of a sentence an ordinary word goes back to a small letter. */
    private String midSentence(String said, String before) {
        if (said.length() < 2 || !engineMarksOn() || !Character.isUpperCase(said.charAt(0)) || !Character.isLowerCase(said.charAt(1))) return said;
        String b = before.trim();
        if (b.isEmpty() || !wordEnd(b.charAt(b.length() - 1)) && b.charAt(b.length() - 1) != ',') return said;
        String w = bare(said.split("\\s+")[0]);
        return Words.inDictionary(w) && Words.capitalOnly(w) == null && !w.equals("i") && !w.startsWith("i'") ? Character.toLowerCase(said.charAt(0)) + said.substring(1) : said;
    }

    /** Something went wrong mid-way: start a fresh recogniser and carry on. */
    private void retryLater() {
        failRounds++;
        if (failRounds > 6) { stopListening("Voice stopped. Tap Speak again."); return; }
        try { freshRecognizer(); } catch (Exception e) { /* try again below */ }
        handler.postDelayed(nextRound, 400);
    }

    private void stopListening(String message) {
        boolean was = listening;
        if (was) hushBeep();
        listening = false;
        HandsFreeRun.giveWay(false);
        handler.removeCallbacks(nextRound);
        if (recognizer != null) {
            try { recognizer.cancel(); } catch (Exception e) { /* nothing to cancel */ }
        }
        if (was) {
            InputConnection ic = getCurrentInputConnection();
            if (ic != null) ic.finishComposingText();
            if (composing) { spokenAll.append(lastPartial); stopTail = tailOf(lastPartial); if (ic != null) { finalChoice(ic, lastPartial, null); endSentence(); } }     // Stop pressed while the sentence was still showing: it gets its mark now
            else if (stopDue && ic != null) endSentence();      // Stop pressed: the last sentence gets its full stop now
            autoDot = false;
        }
        handler.removeCallbacks(writeStop);
        stopDue = false;
        composing = false;
        lastPartial = "";
        paintMic();
        if (message != null) flashSpace(message); else paintSpace();
        if (was) { tidyApply(); tidyAsk(); }
    }

    /**
     * While speaking, the AI (if a key is saved) keeps tidying what was said so far: it keeps the
     * corrected version when she changes her mind, drops fumbles and adds punctuation. No need to tap Stop.
     */
    private int tidyTries;                 // how often the AI has failed on the text that waits for its correction
    private final Runnable tidyAgain = new Runnable() {
        @Override public void run() {
            // only while what she said still stands where she said it (not sent, not changed, the same box)
            InputConnection ic = getCurrentInputConnection();
            CharSequence b = ic == null || spokenAll.length() == 0 ? null : ic.getTextBeforeCursor(spokenAll.length(), 0);
            if (b != null && b.toString().equals(spokenAll.toString()) || listening && composing) tidyAsk();
        }
    };
    private static final int[] TIDY_WAIT = {4000, 15000, 65000};

    /** For the Bolchi app screen: what became of the last spoken text ("Last spoken correction"). Never the text itself. */
    private void tidyNote(String what) {
        try {
            prefs().edit().putString("tidyWhy", "[" + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date()) + ", " + MODE_LABEL[mode] + " tab] " + what).apply();
        } catch (Throwable ignored) { /* a note only */ }
    }

    private void tidyAsk() {
        if (privateBox || noFix || tidyBusy) return;            // busy: when the answer comes, whatever was said meanwhile is asked next
        final String said = spokenAll.toString();
        if (said.equals(tidyDone) || !tidyDone.isEmpty() && noMark(said).equals(noMark(tidyDone)) || said.trim().split("\\s+").length < 2) return;      // (only the closing mark is new: nothing to ask)
        if (!aiTidy) { tidyNote("not corrected: the correction is switched off (hold Speak to turn it on)"); return; }
        long wait = tidyFailedAt == 0 ? 0 : tidyFailedAt + TIDY_WAIT[Math.min(tidyTries, TIDY_WAIT.length) - 1] - System.currentTimeMillis();
        if (wait > 0) {                                         // the AI has just failed: asked again by itself, also when she says nothing more
            handler.removeCallbacks(tidyAgain);
            handler.postDelayed(tidyAgain, wait);
            return;
        }
        final String key = prefs().getString("aikey", "");
        if (!Converter.anyKey(key)) {
            tidyNote("only the plain English slips put right on the phone: no AI key is saved");
            tidyLocal(said);
            return;
        }
        tidyBusy = true;
        if (!listening) paintSpace();
        final int job = tidyJob;
        // On the Bangla and English tabs every wrong sentence is corrected, mixed ones too (Tara, 30 Dec). On the Hindi tab only a text that is entirely English: she asked for nothing else there.
        final int tab = mode;
        final boolean correct = tab != MODE_HI || SentenceFix.isTotalEnglish(said);
        final boolean letters = tab == MODE_BN && voiceScript[0] || tab == MODE_HI && voiceScript[1];
        new Thread(new Runnable() { @Override public void run() {
            String got, why = "";
            SpeechGuard.Result g = null;
            try {
                String clean = said.replaceFirst("^[\\s.?!\u0964\u2026]+", "").trim();
                got = Converter.tidy(clean, key, correct);
                // the AI sometimes answers in Bengali letters although it was given English letters: never written that way
                if (got != null && !letters && !hasBengali(said) && !hasDevanagari(said)) got = latin(got, "AI clean-up");
                else if (got != null && tab == MODE_BN) got = SpokenEnglish.mixed(got);
                // her own words stay: only what is a correction of English is taken from the AI
                // (Hindi tab, mixed text: as it was before version 160.)
                if (got != null && correct) { g = SpeechGuard.check(clean, got); got = g.text; }
            } catch (Throwable t) { got = null; why = t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage(); }
            final String out = got, whyNot = why.length() > 160 ? why.substring(0, 160) : why;
            final SpeechGuard.Result res = g;
            handler.post(new Runnable() { @Override public void run() {
                tidyBusy = false;
                if (!listening) paintSpace();
                if (job != tidyJob) { tidyAgain.run(); return; }      // an older dictation: the one of now is asked next (it used to wait for ever when she had already stopped speaking)
                if (out == null || out.isEmpty()) {
                    tidyFailedAt = System.currentTimeMillis();
                    tidyTries++;
                    if (tidyTries <= TIDY_WAIT.length) {
                        tidyNote("the AI did not answer, trying again. " + whyNot);
                        tidyAsk();                              // puts itself on the clock
                    } else {
                        tidyNote("the AI did not answer " + tidyTries + " times, only plain English slips put right on the phone. " + whyNot);
                        flashSpace("AI did not answer. See Bolchi app");
                        tidyTries = TIDY_WAIT.length;
                        tidyLocal(said);
                    }
                    return;
                }
                tidyFailedAt = 0;
                tidyTries = 0;
                tidyPendSaid = said;
                tidyPendOut = out;
                tidyPendNote = "done by " + Converter.lastBy + ": " + (res != null && res.junk ? "its answer had nothing to do with what was said, so your words stand" : res == null || res.taken == 0 ? "no word needed a change" : res.taken + " place" + (res.taken == 1 ? "" : "s") + " corrected")
                        + (res != null && res.kept > 0 ? ", " + res.kept + " change" + (res.kept == 1 ? "" : "s") + " refused (your own words kept)" : "");
                if (!composing) tidyApply();
            } });
        } }).start();
    }
    private String tidyPendNote = "";
    private int spokenTab = -1;            // the tab the waiting text was spoken on

    private void forgetSpoken() {
        spokenAll.setLength(0);
        tidyPendOut = null;
        tidyDone = "";
        tidyJob++;
    }

    /** No AI: the plainest English slips are put right on the phone, in sentences that are entirely English. */
    private void tidyLocal(String said) {
        String clean = said.replaceFirst("^[\\s.?!\u0964\u2026]+", "");
        String out = Words.ready ? SpokenGrammar.fixAll(clean) : clean;
        tidyPendSaid = said;
        tidyPendOut = out;
        tidyPendNote = "";
        if (!composing) tidyApply();
    }

    /**
     * She changed her mind (Tara, 31 Dec: "take the final one, not whatever I have fumbled"), also after a pause: "meeting on Monday" ... "no Tuesday". `part` = the stretch just written, with its space.
     * On the phone, no internet. Returns the stretch as it stands now, null when more than it has changed.
     */
    private String finalChoice(InputConnection ic, String part, String same) {
        if (noFix || part == null || part.isEmpty()) return same;
        try {
            String all = spokenAll.toString();
            boolean more = all.length() == part.length() && FinalChoice.begins(part);      // the wrong word was written before this Speak began
            CharSequence b = ic.getTextBeforeCursor(more ? 240 : all.length(), 0);
            if (b == null || !b.toString().endsWith(all) || !all.endsWith(part)) return same;
            String old = more ? b.toString() : all;
            old = old.substring(old.lastIndexOf('\n') + 1);
            if (old.length() < part.length()) return same;
            int far = old.length() - part.length() - 300;
            if (far > 0) old = old.substring(Math.max(0, old.indexOf(' ', far)));          // only the end of a long dictation is looked at
            String neu = FinalChoice.fix(old, old.length() - part.length());
            if (neu.equals(old)) return same;
            int p = 0;
            while (p < old.length() && p < neu.length() && old.charAt(p) == neu.charAt(p)) p++;
            if (p > 0 && Character.isHighSurrogate(old.charAt(p - 1))) p--;
            ic.beginBatchEdit();
            ic.deleteSurroundingText(old.length() - p, 0);
            ic.commitText(neu.substring(p), 1);
            ic.endBatchEdit();
            if (old.length() <= all.length()) { spokenAll.setLength(all.length() - old.length()); spokenAll.append(neu); }
            else forgetSpoken();                       // typed text is not sent to the AI
            stopTail = tailOf(neu);
            flashSpace("Final one kept \u2713");
        } catch (Throwable t) { saveProblem(t); return same; }
        return null;
    }

    /** Puts the AI's tidy text in place of what was spoken, keeping anything said after it. */
    private void tidyApply() {
        if (tidyPendOut == null) return;
        String said = tidyPendSaid, out = tidyPendOut;
        tidyPendOut = null;
        String all = spokenAll.toString(), aiMark = "";
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (!all.startsWith(said)) { tidyAsk(); return; }          // the text has changed meanwhile (a full stop was taken away again): the text of now is asked
        CharSequence b = ic.getTextBeforeCursor(all.length(), 0);
        if (b == null || !b.toString().equals(all)) {              // she edited by hand, moved the cursor or sent it already: leave it
            spokenAll.setLength(0);
            tidyNote("the correction came too late: the text was already sent or changed");
            return;
        }
        String head = said.substring(0, said.length() - said.replaceFirst("^[\\s.?!\u0964\u2026]+", "").length());     // the space / full stop before the first word stays
        // While she is still speaking, the AI must not close the text with a full stop of its own: the last sentence may not be finished.
        // (Stops inside the text, ? and ! stay. The end gets its stop from the silence timer or the Stop button.)
        if (listening && out.length() > 1 && said.length() > 0 && ".?!\u0964".indexOf(out.charAt(out.length() - 1)) >= 0 && ".?!\u0964".indexOf(said.charAt(said.length() - 1)) < 0) {
            char am = out.charAt(out.length() - 1);
            if (am == '?' || am == '!') aiMark = String.valueOf(am);          // it is kept for the end of the sentence: the AI knows a question by its meaning, also without a question word
            out = out.substring(0, out.length() - 1);
        }
        String clean = head + out;
        String rest = all.substring(said.length());
        if (rest.equals(".") || rest.equals("\u0964")) {              // Stop or the timer closed with a full stop what the AI knows to be a question
            char q = clean.isEmpty() ? 0 : clean.charAt(clean.length() - 1);
            if (q == '?' || q == '!') rest = String.valueOf(q);
        }
        // the silence timer has already closed the sentence with its own mark while the AI was working: not two marks in a row ("acho??")
        if (!rest.isEmpty() && ".?!\u0964".indexOf(rest.charAt(0)) >= 0 && clean.length() > 1 && ".?!\u0964".indexOf(clean.charAt(clean.length() - 1)) >= 0)
            clean = clean.substring(0, clean.length() - 1);
        if (!aiMark.isEmpty() && (rest.equals(".") || rest.equals("\u0964"))) rest = aiMark;          // the timer closed a question with a full stop
        String neu = clean + rest;
        if (!neu.equals(all)) {
            ic.beginBatchEdit();
            ic.deleteSurroundingText(all.length(), 0);
            ic.commitText(neu, 1);
            ic.endBatchEdit();
            if (!stopTail.isEmpty()) stopTail = tailOf(neu);          // the sentence now ends the way the AI wrote it
            if (autoDot) autoDotTail = tailOf(neu);
            if (!listening && !tidyPendNote.isEmpty()) flashSpace("Corrected \u2713");
        }
        if (!tidyPendNote.isEmpty()) tidyNote(tidyPendNote);
        spokenAll.setLength(0);
        if (neu.length() < 1200) spokenAll.append(neu);   // long talk: start a fresh stretch
        tidyDone = clean;
        if (!all.equals(said)) tidyAsk();
        if (listening && !composing && !aiMark.isEmpty() && rest.isEmpty()) {
            engineMark = aiMark;
            if (!stopDue) armStop(ic);
        }
    }

    private static String first(Bundle b) {
        if (b == null) return "";
        ArrayList<String> l = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        if (l == null || l.isEmpty() || l.get(0) == null) return "";
        return l.get(0).trim();
    }

    @Override public void onReadyForSpeech(Bundle params) { }
    @Override public void onBeginningOfSpeech() { }
    @Override public void onRmsChanged(float rmsdB) { }
    @Override public void onBufferReceived(byte[] buffer) { }
    @Override public void onEndOfSpeech() { if (listening) hushBeep(); }
    @Override public void onEvent(int eventType, Bundle params) { }

    /** A space before new speech unless we're at the start or already after a space. */
    private boolean stopDue;      // the sentence just spoken wants a mark (full stop, ? or !) but has none yet
    private boolean armTail;      // a round ended without a final text after a partial: the silence timer is armed for what was shown
    private long roundEndAt;

    /**
     * The full stop of a spoken sentence. It is written by itself when she has stayed silent for about 3.5 seconds (the 2 seconds that end a
     * listening round plus this wait). If she speaks again sooner, the pause was only a pause and no stop is written.
     */
    private final Runnable writeStop = new Runnable() {
        @Override public void run() {
            if (!listening || !stopDue || composing) return;
            stopDue = false;
            try {
                autoDot = endSentence();
                autoDotAt = System.currentTimeMillis();
                InputConnection ic = getCurrentInputConnection();
                CharSequence tb = autoDot && ic != null ? ic.getTextBeforeCursor(12, 0) : null;
                autoDotTail = tb == null ? "" : tb.toString();
            } catch (Exception ex) { saveProblem(ex); }
        }
    };

    private boolean autoDot;      // the timer wrote a full stop by itself: it is taken away again if she carries on speaking soon
    private long autoDotAt;
    private String autoDotTail = "";   // the end of the text right after that full stop was written: it is only taken away again from that very place
    private String stopTail = "";      // the end of the sentence just spoken: its full stop is written only while the cursor still stands right after it

    private static String tailOf(String s) { return s.length() > 12 ? s.substring(s.length() - 12) : s; }

    /** A letter, a digit or a vowel sign: the end of a word in any script (Bangla / Hindi words end in vowel signs). */
    private static boolean wordEnd(char c) {
        int t = Character.getType(c);
        return Character.isLetterOrDigit(c) || t == Character.NON_SPACING_MARK || t == Character.COMBINING_SPACING_MARK;
    }

    /**
     * The mark the sentence just spoken would get now ("" when none): the WHOLE sentence since the last mark is judged (? for a question, ! for a cheer, a full stop otherwise),
     * only while the cursor still stands right after it, never into the middle of a word, and never after she tapped somewhere else.
     */
    private String pendingMark(InputConnection ic) {
        CharSequence b = ic.getTextBeforeCursor(240, 0);
        if (b == null || b.length() == 0) return "";
        String t = b.toString();
        if (!wordEnd(t.charAt(t.length() - 1))) return "";
        // She tapped somewhere else in the text after speaking (for example into a word, to repair it): the mark must not be written there.
        CharSequence aft = ic.getTextAfterCursor(1, 0);
        if (aft != null && aft.length() == 1 && Character.isLetterOrDigit(aft.charAt(0))) return "";
        if (stopTail.isEmpty() || !t.endsWith(stopTail)) return "";
        int from = 0;
        for (int i = t.length() - 1; i >= 0; i--) {
            char c = t.charAt(i);
            if (c == '.' && i + 1 < t.length() && !Character.isWhitespace(t.charAt(i + 1))) continue;       // a dot inside 3.5, 10.30 or an address is not a full stop
            if (c == '.' || c == '?' || c == '!' || c == '\u0964' || c == '\n') { from = i + 1; break; }
        }
        String sentence = t.substring(from);
        // entirely English: full punctuation; Banglish / Hinglish: only the mark the tone asks for (a question word gives ?, a cheer gives !)
        String mark = Spoken.markFor(sentence, SentenceFix.isTotalEnglish(sentence));
        // the phone's listener heard a question or a cheer that the words alone do not show ("you are coming tomorrow?")
        String lastWord1 = sentence.substring(Math.max(sentence.lastIndexOf(' '), sentence.lastIndexOf('\n')) + 1);
        boolean address = lastWord1.indexOf('@') >= 0 || lastWord1.indexOf('/') >= 0 || lastWord1.matches(".*[A-Za-z0-9]\\.[A-Za-z].*");      // no mark glued to an address
        return engineMark.isEmpty() || address || mark.equals("?") || mark.equals("!") ? mark : engineMark;
    }

    /** Writes the mark that fits the sentence just spoken. True when one was written. */
    private boolean endSentence() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return false;
        String mark = pendingMark(ic);
        if (mark.isEmpty()) return false;
        ic.commitText(mark, 1);
        spokenAll.append(mark);
        return true;
    }

    /** Arms the silence timer when the sentence as a whole now wants a mark (judged on the whole sentence, so a short continuation such as "kal" after "ami office jabo" does not cancel it). */
    private void armStop(InputConnection ic) {
        handler.removeCallbacks(writeStop);
        stopDue = ic != null && !pendingMark(ic).isEmpty();
        if (stopDue) handler.postDelayed(writeStop, 3000);
    }

    /** What goes before a new spoken stretch (a space). She is speaking again, so the stretch before it is not closed with a full stop any more. */
    private String newLead() {
        engineMark = "";
        handler.removeCallbacks(writeStop);
        stopDue = false;
        if (autoDot && System.currentTimeMillis() - autoDotAt < 15000) {
            // she carries on speaking: the full stop the timer wrote was only a pause to think, so it goes again
            InputConnection ic = getCurrentInputConnection();
            CharSequence b = ic == null || autoDotTail.isEmpty() ? null : ic.getTextBeforeCursor(autoDotTail.length(), 0);
            // only the mark the timer wrote goes, and only while the cursor still stands right after it (not a full stop somewhere else she moved to)
            if (b != null && b.toString().equals(autoDotTail) && ".?!\u0964".indexOf(b.charAt(b.length() - 1)) >= 0) {
                ic.deleteSurroundingText(1, 0);
                int n = spokenAll.length();
                if (n > 0 && ".?!\u0964".indexOf(spokenAll.charAt(n - 1)) >= 0) spokenAll.setLength(n - 1);
            }
        }
        autoDot = false;
        // she sent the message, or typed or changed something, while Speak stayed on: what is said now is a new text (glued to the old one it was never corrected)
        InputConnection ic1 = spokenAll.length() == 0 ? null : getCurrentInputConnection();
        if (ic1 != null) {
            CharSequence b1 = ic1.getTextBeforeCursor(spokenAll.length(), 0);
            if (b1 == null || !b1.toString().equals(spokenAll.toString())) forgetSpoken();
        }
        return lead();
    }

    private String lead() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return "";
        CharSequence b = ic.getTextBeforeCursor(1, 0);
        if (b == null || b.length() == 0) return "";
        char c = b.charAt(0);
        return (c == ' ' || c == '\n') ? "" : " ";
    }

    @Override
    public void onPartialResults(Bundle partialResults) {
        try { partial(partialResults); } catch (Throwable t) { saveProblem(t); }
    }

    private void partial(Bundle partialResults) {
        if (!listening) return;
        String heard = noMark(first(partialResults));
        if (heard.isEmpty()) return;
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (!composing) {
            roundLead = newLead();
            composing = true;
            dropSpokenOffer();        // she speaks on: the offer was not wanted
            CharSequence tb = ic.getTextBeforeCursor(80, 0);
            roundTail = tb == null ? "" : tb.toString();           // what stood before this sentence began
        }
        // compare what is ON SCREEN (Latin letters after conversion) with what is heard AFTER the same conversion: raw Bengali / Hindi script never equals the Latin text
        // on screen, which is why a repeat after a pause was never removed on the Bangla / Hindi chips (only in English)
        String hp = Spoken.dedupe(convert(Spoken.dedupe(heard, mode == MODE_EN)), mode == MODE_EN);
        String cutp = Spoken.dropRepeat(roundTail, hp, mode == MODE_EN);
        if (!cutp.isEmpty()) hp = cutp;                            // she pauses and says the last words again: not shown twice, not even while speaking
        hp = midSentence(hp, roundTail);
        lastPartial = roundLead + hp;
        lastVoiceAt = System.currentTimeMillis();
        ic.setComposingText(lastPartial, 1);
    }

    @Override
    public void onResults(Bundle results) {
        try { results(results); } catch (Throwable t) { saveProblem(t); }
    }

    private void results(Bundle results) {
        if (!listening) return;
        hushBeep();
        String saidNow = null;
        String full = first(results), heard = noMark(full);
        char lastC = full.isEmpty() ? 0 : full.charAt(full.length() - 1);
        if (mode == MODE_EN) heard = Spoken.fix(heard);   // Bangla/Hindi speech is written exactly as heard
        heard = Spoken.dedupe(heard, mode == MODE_EN);     // "I have I have stopped": what was said twice in a row is written once
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) {
            if (!heard.isEmpty()) {
                if (!composing) roundLead = newLead();
                // she paused and then repeated her last words: they are not written a second time.
                // (Version 90-104 skipped this whenever the sentence had already started to appear on screen: that was the "kota hoy Kota hoy" doubling.)
                String tailStr;
                if (composing) tailStr = roundTail;
                else { CharSequence tail = ic.getTextBeforeCursor(80, 0); tailStr = tail == null ? "" : tail.toString(); }
                String convHeard = Spoken.dedupe(convert(heard), mode == MODE_EN);      // converted FIRST: Bengali script cannot be compared with the Latin text on screen
                String cut = Spoken.dropRepeat(tailStr, convHeard, mode == MODE_EN);
                if (!cut.isEmpty()) convHeard = cut;
                convHeard = midSentence(convHeard, tailStr);
                engineMark = engineMarksOn() && (lastC == '?' || lastC == '!') ? String.valueOf(lastC) : "";
                // ? or ! from how the sentence is built. A full stop is NOT added at every pause (she often pauses to think in the middle of a sentence):
                // it comes only when she stays silent for long before speaking again, or presses Stop.
                String said = noFix ? convHeard : FinalChoice.fix(convHeard);        // "Monday no Tuesday" is written as "Tuesday"
                learnFromSpeech(said);              // no mark at a pause: it may only be a breath in the middle of a sentence (see endSentence)
                rememberAlternatives(results, convHeard);
                findSuspects(said);
                lastVoiceAt = System.currentTimeMillis();
                roundEndAt = System.currentTimeMillis();
                ic.setComposingText(roundLead + said, 1);
                spokenAll.append(roundLead).append(said);
                stopTail = tailOf(roundLead + said);
                saidNow = roundLead + said;
            } else if (composing) {
                spokenAll.append(lastPartial);      // the round ended without a final text: what was shown while she spoke stays, and is counted as written
                stopTail = tailOf(lastPartial);
                armTail = true;
            }
            ic.finishComposingText();
            if (!heard.isEmpty() || armTail) saidNow = finalChoice(ic, saidNow == null ? lastPartial : saidNow, saidNow);
            dropSpokenOffer();
            if (!heard.isEmpty() && saidNow != null) offerSpoken(ic, saidNow);
            if (!heard.isEmpty() || armTail) armStop(ic);       // also a short question / cheer ("tumi kothay", "wow") gets its mark after the silence
        }
        armTail = false;
        composing = false;
        lastPartial = "";
        tidyApply();
        tidyAsk();
        failRounds = 0;
        handler.postDelayed(nextRound, 60);
    }

    @Override
    public void onError(int error) {
        try {
            // for the Bolchi app screen: the last real answer of the phone's voice service (a pause with no speech is normal and not noted)
            if (error != SpeechRecognizer.ERROR_NO_MATCH && error != SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                prefs().edit().putString("voiceWhy", "[" + new java.text.SimpleDateFormat("HH:mm", java.util.Locale.ENGLISH).format(new java.util.Date()) + "] "
                        + voiceErrorName(error) + " (code " + error + "), " + MODE_LABEL[mode] + (listening ? "" : ", not listening")).apply();
        } catch (Throwable ignored) { /* a help only */ }
        if (!listening) return;
        hushBeep();
        InputConnection ic = getCurrentInputConnection();
        if (ic != null) ic.finishComposingText();
        if (composing) {
            spokenAll.append(lastPartial);
            stopTail = tailOf(lastPartial);
            if (ic != null) finalChoice(ic, lastPartial, null);
            if (ic != null) armStop(ic);
        }
        composing = false;
        lastPartial = "";
        tidyApply();
        tidyAsk();
        switch (error) {
            case SpeechRecognizer.ERROR_NO_MATCH:
            case SpeechRecognizer.ERROR_SPEECH_TIMEOUT:
                // just a pause in speech: keep listening
                handler.postDelayed(nextRound, 100);
                break;
            case SpeechRecognizer.ERROR_NETWORK:
            case SpeechRecognizer.ERROR_NETWORK_TIMEOUT:
                stopListening("Voice could not reach Google (code " + error + ")");
                break;
            case SpeechRecognizer.ERROR_SERVER:
                stopListening("Google's voice service had a problem (code " + error + "). Try again");
                break;
            case SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS:
                stopListening("Allow the mic in the Bolchi app");
                break;
            default:
                if (error == 12 || error == 13) {
                    stopListening(MODE_LABEL[mode] + " voice not set up, see Bolchi app");
                } else {
                    retryLater();
                }
        }
    }

    private static String voiceErrorName(int e) {
        switch (e) {
            case 1: return "network timeout";
            case 2: return "network error";
            case 3: return "audio problem";
            case 4: return "Google's voice server error";
            case 5: return "client error";
            case 6: return "no speech heard";
            case 7: return "nothing recognised";
            case 8: return "recogniser busy";
            case 9: return "microphone not allowed";
            case 10: return "too many requests";
            case 11: return "server disconnected";
            case 12: return "language not supported";
            case 13: return "language not available";
            default: return "voice error";
        }
    }

    // ---------- who closed the keyboard: Android does not say it, so the signs around it are written in the diary ----------
    private long backAt, boxLeftAt, hiddenAt;
    private String hiddenApp = "";

    @Override
    public boolean onKeyDown(int code, android.view.KeyEvent ev) {
        if (code == android.view.KeyEvent.KEYCODE_BACK) backAt = android.os.SystemClock.uptimeMillis();
        return super.onKeyDown(code, ev);
    }

    @Override
    public void onFinishInput() {
        boxLeftAt = android.os.SystemClock.uptimeMillis();
        super.onFinishInput();
    }

    private String whyHidden() {
        long now = android.os.SystemClock.uptimeMillis();
        if (backAt != 0 && now - backAt < 1500) return "Back was pressed";
        try {
            android.os.PowerManager pm = (android.os.PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null && !pm.isInteractive()) return "the screen went off";
        } catch (Throwable ignored) { /* the other signs then */ }
        if (boxLeftAt != 0 && now - boxLeftAt < 1500) return "the text box or the app was left";
        return "closed by the app or by Android, the text box was still open";
    }

    /** The keyboard is on the screen again: a quick return means nobody wanted it closed. */
    private void noteBack() {
        if (hiddenAt == 0) return;
        long d = android.os.SystemClock.uptimeMillis() - hiddenAt;
        hiddenAt = 0;
        if (d < 5000 && hiddenApp.equals(curApp)) noteEvent("came back after " + d + " ms");
    }

    @Override
    public void onFinishInputView(boolean finishingInput) {
        if (finishingInput) boxLeftAt = android.os.SystemClock.uptimeMillis();
        try { leaveBox(); } catch (Throwable t) { saveProblem(t); }
        super.onFinishInputView(finishingInput);
    }

    @Override
    public void onWindowHidden() {
        super.onWindowHidden();
        try {
            long since = System.currentTimeMillis() - lastTypeAt;
            noteEvent("hidden in " + curApp + (since < 5000 ? ", " + since + " ms after a key" : "") + ": " + whyHidden());
            hiddenAt = android.os.SystemClock.uptimeMillis();
            hiddenApp = curApp;
            flushNotes();
        } catch (Throwable ignored) { /* a help only */ }
    }

    private void leaveBox() {
        if (keepDue) { handler.removeCallbacks(keepText); keepDue = false; keepTextNow(); }        // what she typed in the last second
        if (lost.left(System.currentTimeMillis())) saveLost();
        meaningOffer = null;
        speaker.stop();
        toolsOut = toolsNote = null;                 // an answer belongs to the box it was asked in
        toolsJob++;
        if (usageEdits > 0) saveUsage();
        noteSpeedReport();
        flushNotes();
        clearOtp();                                   // leaving the box: the code strips go
        clearSms();
        if (contactScroll != null) contactScroll.setVisibility(View.GONE);
        hideGifs();
        prefs().edit().putString("lastApp", curApp).apply();
        if (listening) stopListening(null);
        if (privateBox || noFix) forgetSpoken();       // nothing spoken in a private or password box is kept for a later question to the AI
        handler.removeCallbacks(repeatDelete);
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        speaker.close();
        unhush.run();               // the voice beep was being hushed: the phone's sound comes back now (it stayed muted when she switched keyboards while speaking)
        if (recognizer != null) {
            try { recognizer.destroy(); } catch (Exception e) { /* already gone */ }
            recognizer = null;
        }
        super.onDestroy();
    }
}
