package com.tara.bolchi;

import android.app.Notification;
import android.app.RemoteInput;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

/** Sees new notifications, but only after she allowed it in the phone's settings, and hands WhatsApp messages on only while Hands free is running. Everything else is not looked at, nothing is kept. */
public class HandsFreeEar extends NotificationListenerService {
    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            HandsFreeRun run = HandsFreeRun.now;
            if (run == null || sbn == null || !("com.whatsapp".equals(sbn.getPackageName()) || "com.whatsapp.w4b".equals(sbn.getPackageName()))) return;
            Long last = run.newest.get(sbn.getKey());
            long[] at = {last == null ? 0 : last};
            HandsFree.Msg m = message(sbn.getNotification(), sbn.getKey(), at);
            if (at[0] > 0) run.newest.put(sbn.getKey(), at[0]);
            if (m != null) run.arrived(sbn.getKey(), sbn.getNotification().when, m);
        } catch (Throwable ignored) { /* a strange notification: not read */ }
    }

    /** What one person wrote and can be answered from the notification; null for groups, calls, summaries, her own answers and WhatsApp's own notes. `at[0]` = time of the newest message read of this chat; only later ones are read. */
    static HandsFree.Msg message(Notification n, String chat, long[] at) {
        if (n == null || (n.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT)) != 0) return null;
        Bundle x = n.extras;
        if (x == null) return null;
        if (x.containsKey("android.isGroupConversation") ? x.getBoolean("android.isGroupConversation") : x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) != null) return null;
        Notification.Action a = answer(n);
        CharSequence who = x.getCharSequence(Notification.EXTRA_TITLE), text = x.getCharSequence(Notification.EXTRA_TEXT);
        android.os.Parcelable[] all = x.getParcelableArray("android.messages");           // the messages of this chat, newest last
        if (all != null && all.length > 0 && all[all.length - 1] instanceof Bundle) {
            if (own((Bundle) all[all.length - 1])) return null;                             // her own answer
            StringBuilder t = new StringBuilder();
            long newest = at[0];
            for (int i = 0; i < all.length; i++) {
                if (!(all[i] instanceof Bundle)) continue;
                Bundle b = (Bundle) all[i];
                long time = b.getLong("time", 0);
                newest = Math.max(newest, time);
                if (own(b) || b.getCharSequence("text") == null || at[0] > 0 && time <= at[0] || at[0] == 0 && i < all.length - 1) continue;        // the first time only the newest: the others were there before
                t.append(t.length() > 0 ? ". " : "").append(b.getCharSequence("text"));
            }
            at[0] = newest;
            if (t.length() == 0) return null;
            text = t;
        }
        if (a == null || who == null || text == null || text.toString().trim().isEmpty()) return null;
        return new HandsFree.Msg(who.toString().replaceAll("\\s*\\(\\d+ .*\\)\\s*$", "").trim(), text.toString().trim(), a, chat);
    }

    private static boolean own(Bundle b) { return b.getCharSequence("sender") == null && b.get("sender_person") == null; }

    /** The notification's own "Reply" button. */
    static Notification.Action answer(Notification n) {
        if (n.actions == null) return null;
        for (Notification.Action a : n.actions) if (a != null && a.actionIntent != null && a.getRemoteInputs() != null) for (RemoteInput r : a.getRemoteInputs()) if (r.getAllowFreeFormInput()) return a;
        return null;
    }
}
