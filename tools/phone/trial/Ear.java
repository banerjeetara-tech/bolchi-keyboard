package trial;
import android.content.Intent; import android.os.*; import android.speech.*; import java.util.*;
/** A listener that "hears" the sentence that Trial puts in SAY: the pretend phone has no microphone. Everything after the listener is Bolchi's own work. */
public class Ear extends RecognitionService {
  static final List<String> SAY = Collections.synchronizedList(new ArrayList<>());
  final Handler h = new Handler(Looper.getMainLooper());
  @Override protected void onStartListening(Intent i, Callback c) {
    // a listener that uses no microphone tells the phone whose sound it is by itself; without this the phone stops it at once
    try { createContext(new android.content.ContextParams.Builder().setNextAttributionSource(c.getCallingAttributionSource()).build()); } catch (Throwable t) { android.util.Log.e("TRIAL", "ear context", t); }
    final String s = !SAY.isEmpty() ? SAY.remove(0) : "";
    android.util.Log.i("TRIAL", "ear: lang " + i.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE) + " says " + s);
    try { c.readyForSpeech(new Bundle()); c.beginningOfSpeech(); } catch (Throwable t) { android.util.Log.e("TRIAL", "ear start", t); }
    h.postDelayed(() -> { try {
      if (s.isEmpty()) { c.error(SpeechRecognizer.ERROR_NO_MATCH); return; }
      Bundle p = new Bundle(); p.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(Collections.singletonList(s.substring(0, Math.max(1, s.length() / 2))))); c.partialResults(p);
      h.postDelayed(() -> { try { c.endOfSpeech(); Bundle r = new Bundle(); r.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(Collections.singletonList(s))); r.putFloatArray(SpeechRecognizer.CONFIDENCE_SCORES, new float[]{0.9f}); c.results(r); } catch (Throwable t) { android.util.Log.e("TRIAL", "ear result", t); } }, 700);
    } catch (Throwable t) { android.util.Log.e("TRIAL", "ear", t); } }, 700);
  }
  @Override protected void onCancel(Callback c) { android.util.Log.i("TRIAL", "ear: cancelled"); h.removeCallbacksAndMessages(null); }
  @Override protected void onStopListening(Callback c) { android.util.Log.i("TRIAL", "ear: asked to stop"); }
}
