package com.tara.bolchi;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileNotFoundException;

/** One file only: the phone's camera app writes the picture for "Words from a photo" here. It is deleted when that screen closes. */
public class ShotProvider extends ContentProvider {
    static final Uri SHOT = Uri.parse("content://com.tara.bolchi.shot/shot.jpg");

    static File file(Context c) { return new File(c.getCacheDir(), "shot.jpg"); }

    @Override public boolean onCreate() { return true; }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (getContext() == null || !"shot.jpg".equals(uri.getLastPathSegment())) throw new FileNotFoundException();
        boolean write = mode.contains("w");
        if (!write && !file(getContext()).exists()) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file(getContext()), write ? ParcelFileDescriptor.MODE_READ_WRITE | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE : ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "image/jpeg"; }
    @Override public Cursor query(Uri u, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
