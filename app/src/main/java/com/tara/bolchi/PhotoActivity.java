package com.tara.bolchi;

import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.View;
import android.widget.EditText;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** "Words from a photo": the phone's own camera or picture chooser, so Bolchi needs no camera or gallery permission. English is read on the phone; Bengali or Hindi only by her AI service, after a tap that says so. */
public class PhotoActivity extends Sheet {
    private static final int SHOT = 1, PICK = 2;
    private TextView note, ai, use;
    private EditText out;
    private Uri picture;
    private int job;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (b == null) try { ShotProvider.file(this).delete(); } catch (Throwable ignored) { /* a picture an earlier visit left behind */ }
        col.addView(text("Words from a photo", 22, INK));
        if (off(Smart.PHOTO)) { col.addView(text("This is switched off in the Bolchi app.", 15, MUTED)); return; }
        col.addView(button("\uD83D\uDCF7  Take a picture", true, new View.OnClickListener() { @Override public void onClick(View v) { shoot(); } }));
        col.addView(button("\uD83D\uDDBC  Choose a picture", false, new View.OnClickListener() { @Override public void onClick(View v) { pick(); } }));
        note = text("English is read on your phone. The picture goes nowhere.", 14, MUTED);
        col.addView(note);
        out = field();
        out.setVisibility(View.GONE);
        col.addView(out);
        use = button("Put these words in my message", true, new View.OnClickListener() { @Override public void onClick(View v) {
            String t = out.getText().toString().trim();
            if (t.isEmpty()) return;
            Handoff.put("From your photo:", t);
            finish();
        } });
        use.setVisibility(View.GONE);
        col.addView(use);
        ai = button("Bengali or Hindi? Send this picture to Google's AI", false, new View.OnClickListener() { @Override public void onClick(View v) { askAi(); } });
        ai.setVisibility(View.GONE);
        col.addView(ai);
    }

    private void shoot() {
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
        i.putExtra(MediaStore.EXTRA_OUTPUT, ShotProvider.SHOT);
        i.setClipData(ClipData.newRawUri("", ShotProvider.SHOT));
        i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try { startActivityForResult(i, SHOT); } catch (Exception e) { note.setText("No camera app opened. Choose a picture instead."); }
    }

    private void pick() {
        Intent i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        try { startActivityForResult(i, PICK); } catch (Exception e) { note.setText("No picture app opened."); }
    }

    @Override
    protected void onActivityResult(int what, int result, Intent data) {
        super.onActivityResult(what, result, data);
        if (result != RESULT_OK || note == null) return;
        picture = what == SHOT ? ShotProvider.SHOT : data == null ? null : data.getData();
        if (picture == null) return;
        read();
    }

    private void read() {
        final int j = ++job;
        final Uri p = picture;
        note.setText("Reading\u2026");
        ai.setVisibility(View.VISIBLE);
        new Thread(new Runnable() { @Override public void run() {
            String t, bad = null;
            try { t = Ocr.read(PhotoActivity.this, p); } catch (Throwable e) { t = ""; bad = "The phone could not read this picture (" + e.getClass().getSimpleName() + ")."; }
            final String r = t, why = bad;
            runOnUiThread(new Runnable() { @Override public void run() {
                if (j != job || isFinishing()) return;
                show(r, r.isEmpty() ? (why != null ? why : "No English words found.") : "Check the words and numbers before you use them.");
            } });
        } }).start();
    }

    private void show(String t, String say) {
        note.setText(say);
        out.setText(t);
        out.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE);
        use.setVisibility(t.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void askAi() {
        final String key = pref("aikey");
        if (key.trim().isEmpty()) { note.setText("This needs a Google AI key: save one in the Bolchi app first."); return; }
        final int j = ++job;
        final Uri p = picture;
        note.setText("Google's AI is reading the picture\u2026");
        new Thread(new Runnable() { @Override public void run() {
            String t = "", bad = null;
            try { t = AiHelp.readPicture(small(p), key); } catch (Throwable e) { bad = AiHelp.why(e); }
            final String r = t, why = bad;
            runOnUiThread(new Runnable() { @Override public void run() {
                if (j != job || isFinishing()) return;
                if (why != null) note.setText(why); else show(r, "Read by Google's AI. Check the words and numbers before you use them.");
            } });
        } }).start();
    }

    /** The picture the right way up and at most 1600 dots long: enough to read, quick to send. */
    private byte[] small(Uri p) throws Exception {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        try (InputStream in = getContentResolver().openInputStream(p)) { BitmapFactory.decodeStream(in, null, o); }
        int big = Math.max(o.outWidth, o.outHeight);
        if (big <= 0) throw new Converter.UserMessage("This picture cannot be opened");
        o = new BitmapFactory.Options();
        o.inSampleSize = 1;
        while (big / (o.inSampleSize * 2) >= 1600) o.inSampleSize *= 2;
        Bitmap b;
        try (InputStream in = getContentResolver().openInputStream(p)) { b = BitmapFactory.decodeStream(in, null, o); }
        if (b == null) throw new Converter.UserMessage("This picture cannot be opened");
        int turn = 0;
        try (InputStream in = getContentResolver().openInputStream(p)) {
            int e = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            turn = e == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : e == ExifInterface.ORIENTATION_ROTATE_180 ? 180 : e == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (Throwable ignored) { /* no turning mark in the picture */ }
        float f = Math.min(1f, 1600f / Math.max(b.getWidth(), b.getHeight()));
        if (f < 1f || turn != 0) {
            Matrix m = new Matrix();
            m.postScale(f, f);
            m.postRotate(turn);
            b = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        }
        ByteArrayOutputStream s = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 85, s);
        return s.toByteArray();
    }

    @Override
    protected void onDestroy() {
        if (isFinishing()) try { ShotProvider.file(this).delete(); } catch (Throwable ignored) { /* the phone clears its cache itself */ }
        super.onDestroy();
    }
}
