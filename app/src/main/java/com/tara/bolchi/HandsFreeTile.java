package com.tara.bolchi;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** The switch in the phone's quick panel: one tap on, one tap off (Tara, 31 Dec: "I want to choose when i want to use handsfree not always", then "Add the switch"). */
public class HandsFreeTile extends TileService {
    static final String START = "start", ADDED = "handsTile";

    @Override public void onTileAdded() { getSharedPreferences("bolchi", MODE_PRIVATE).edit().putBoolean(ADDED, true).apply(); show(); }
    @Override public void onTileRemoved() { getSharedPreferences("bolchi", MODE_PRIVATE).edit().putBoolean(ADDED, false).apply(); }
    @Override public void onStartListening() { show(); }

    @Override
    public void onClick() {
        HandsFreeRun r = HandsFreeRun.now;
        if (r != null) { r.off(); show(); return; }                     // also on a locked phone: off is always allowed
        if (isLocked()) unlockAndRun(new Runnable() { @Override public void run() { begin(); } }); else begin();
    }

    /** Android lets the microphone be used later only when a page of the app started it: the page opens, starts it and closes itself. Without her permission it stays open and shows what is missing. */
    private void begin() {
        Intent i = new Intent(this, HandsFreeActivity.class).putExtra(START, true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 3, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        else startActivityAndCollapse(i);
    }

    private void show() {
        Tile t = getQsTile();
        if (t == null) return;
        boolean on = HandsFreeRun.now != null;
        t.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        t.setLabel("Hands free");
        if (Build.VERSION.SDK_INT >= 29) t.setSubtitle(on ? "On" : "Off");
        t.updateTile();
    }
}
