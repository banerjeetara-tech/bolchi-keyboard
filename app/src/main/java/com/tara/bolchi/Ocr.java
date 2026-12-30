package com.tara.bolchi;

import android.content.Context;
import android.net.Uri;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.concurrent.TimeUnit;

/** Reads English letters and numbers in a picture ON the phone (Google's ML Kit, built into the app: no internet, no key). It does not know Bengali letters. Never call from the main thread. */
final class Ocr {
    private Ocr() { }

    static String read(Context c, Uri picture) throws Exception {
        TextRecognizer r = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            Text t = Tasks.await(r.process(InputImage.fromFilePath(c, picture)), 30, TimeUnit.SECONDS);
            return t.getText().trim();
        } finally { r.close(); }
    }
}
