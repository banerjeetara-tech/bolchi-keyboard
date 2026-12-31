package com.tara.bolchi;

import android.Manifest;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.widget.TextView;

/** The page of "Hands free": what it does, the phone's permission, on and off. */
public class HandsFreeActivity extends Sheet {
    private TextView state, allow, blocked, go, tile, tileSays;
    private boolean begin, fromTile, closing;             // opened by the switch in the quick panel: starts at once and closes itself
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable look = new Runnable() { @Override public void run() { paint(); handler.postDelayed(this, 1000); } };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        col.addView(text("Hands free WhatsApp", 22, INK));
        if (off(Smart.HANDS)) { col.addView(text("This is switched off in the Bolchi app.", 15, MUTED)); return; }
        col.addView(text("Bolchi reads the WhatsApp messages that wait in your notifications, then each new one, and asks for your answer. Say it, hear it back, and say \u201Chaan\u201D or \u201Cyes\u201D: only then it is sent. Groups are left out.", 15, INK));
        col.addView(text("Say \u201Cna\u201D to skip, \u201Cabar\u201D to hear it again, \u201Cbondho koro\u201D to stop.", 15, MUTED));
        state = text("", 15, ACCENT);
        col.addView(state);
        allow = button("1. Allow Bolchi to see notifications", true, new View.OnClickListener() { @Override public void onClick(View v) {
            try { startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)); } catch (Exception e) { state.setText("Phone Settings, search \u201Cnotification access\u201D, switch Bolchi on"); }
        } });
        col.addView(allow);
        blocked = button("Phone says \u201Crestricted setting\u201D? Tap here, then \u22EE, then Allow restricted settings", false, new View.OnClickListener() { @Override public void onClick(View v) {
            try { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))); } catch (Exception e) { state.setText("Phone Settings, Apps, Bolchi, \u22EE"); }
        } });
        col.addView(blocked);
        go = button("", true, new View.OnClickListener() { @Override public void onClick(View v) { toggle(); } });
        col.addView(go);
        tile = button("Put a Hands free switch in the quick panel", false, new View.OnClickListener() { @Override public void onClick(View v) { askTile(); } });
        col.addView(tile);
        tileSays = text("", 14, MUTED);
        tileSays.setVisibility(View.GONE);
        col.addView(tileSays);
        begin = b == null && getIntent().getBooleanExtra(HandsFreeTile.START, false);
        col.addView(text("The phone lets an app that may see notifications see all of them. Bolchi looks only at WhatsApp, only while this is on, and keeps nothing. It switches itself off after two hours. Banglish messages and your answers go to Google to be read in Bengali, and what you say goes to your phone's voice service. In a phone call it keeps still.", 13, MUTED));
    }

    static boolean allowed(android.content.Context c) {
        String on = Settings.Secure.getString(c.getContentResolver(), "enabled_notification_listeners");
        return on != null && on.contains(new ComponentName(c, HandsFreeEar.class).flattenToString());
    }

    private static final String BY_HAND = "Swipe down from the top twice, open the edit view (the pencil), and drag Hands free into the panel.";

    /** Android 13 and later asks her itself; older phones and a phone that does not ask: by hand. */
    private void askTile() {
        if (Build.VERSION.SDK_INT < 33) { tell(BY_HAND); return; }
        try {
            ((android.app.StatusBarManager) getSystemService(android.app.StatusBarManager.class)).requestAddTileService(new ComponentName(this, HandsFreeTile.class), "Hands free",
                    android.graphics.drawable.Icon.createWithResource(this, R.drawable.ic_hands), getMainExecutor(), new java.util.function.Consumer<Integer>() { @Override public void accept(Integer r) {
                        if (r == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED || r == android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                            getSharedPreferences("bolchi", MODE_PRIVATE).edit().putBoolean(HandsFreeTile.ADDED, true).apply();
                            tell("The switch is in the quick panel: swipe down from the top and tap Hands free.");
                        } else if (r != android.app.StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED) tell(BY_HAND);
                    } });
        } catch (Throwable t) { tell(BY_HAND); }
    }

    private void tell(String s) { tileSays.setText(s); tileSays.setVisibility(View.VISIBLE); }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); setIntent(i); closing = fromTile = false; begin = i.getBooleanExtra(HandsFreeTile.START, false); }

    private void toggle() {
        if (HandsFreeRun.now != null) { startService(new Intent(this, HandsFreeRun.class).setAction("stop")); handler.postDelayed(new Runnable() { @Override public void run() { paint(); } }, 300); return; }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) { requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1); return; }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED && !getSharedPreferences("bolchi", MODE_PRIVATE).getBoolean("askedNote", false)) {
            getSharedPreferences("bolchi", MODE_PRIVATE).edit().putBoolean("askedNote", true).apply();
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2);        // for the "Stop" in the notification; it works without
            return;
        }
        Intent i = new Intent(this, HandsFreeRun.class);
        try { if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i); } catch (Exception e) { state.setText("Android did not let it start"); return; }
        handler.postDelayed(new Runnable() { @Override public void run() { paint(); } }, 400);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        super.onRequestPermissionsResult(code, p, r);
        if (code == 1 && (r.length == 0 || r[0] != PackageManager.PERMISSION_GRANTED)) { state.setText("It needs the microphone to hear your answer"); return; }
        toggle();
    }

    private void paint() {
        if (go == null) return;
        boolean ok = allowed(this), on = HandsFreeRun.now != null;
        allow.setVisibility(ok ? View.GONE : View.VISIBLE);
        blocked.setVisibility(ok || Build.VERSION.SDK_INT < 33 ? View.GONE : View.VISIBLE);
        go.setText(on ? "Switch off" : ok ? "Switch on" : "2. Switch on");
        tile.setVisibility(ok && !getSharedPreferences("bolchi", MODE_PRIVATE).getBoolean(HandsFreeTile.ADDED, false) ? View.VISIBLE : View.GONE);
        go.setAlpha(ok || on ? 1f : 0.45f);
        go.setEnabled(ok || on);
        state.setText(on ? "ON. " + HandsFreeRun.last : ok ? "Off" + (HandsFreeRun.last.isEmpty() || HandsFreeRun.last.equals("Off") ? "" : ". " + HandsFreeRun.last) : "Needs your permission first");
        if (on && fromTile) leave();
    }

    @Override protected void onResume() {
        super.onResume();
        handler.post(look);
        if (!begin || go == null) return;
        begin = false;                          // once: a no to the microphone is not asked again and again
        fromTile = allowed(this);
        if (fromTile && HandsFreeRun.now == null) toggle();
    }

    /** Started from the quick panel: she goes back to what she was doing. */
    private void leave() {
        if (closing) return;
        closing = true;
        handler.postDelayed(new Runnable() { @Override public void run() { if (HandsFreeRun.now != null) finish(); } }, 2500);
    }

    @Override protected void onPause() { super.onPause(); handler.removeCallbacks(look); }
}
