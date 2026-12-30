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
            HandsFree.Msg m = message(sbn.getNotification());
            if (m != null) run.arrived(sbn.getKey(), sbn.getNotification().when, m);
        } catch (Throwable ignored) { /* a strange notification: not read */ }
    }

    /** A message of one person that can be answered from the notification; null for groups, calls, summaries and WhatsApp's own notes. */
    static HandsFree.Msg message(Notification n) {
        if (n == null || (n.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT)) != 0) return null;
        Bundle x = n.extras;
        if (x == null || x.getBoolean("android.isGroupConversation", false) || x.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE) != null) return null;
        Notification.Action a = answer(n);
        CharSequence who = x.getCharSequence(Notification.EXTRA_TITLE), text = x.getCharSequence(Notification.EXTRA_TEXT);
        android.os.Parcelable[] all = x.getParcelableArray("android.messages");           // the messages of this chat, newest last
        if (all != null && all.length > 0 && all[all.length - 1] instanceof Bundle) {
            Bundle b = (Bundle) all[all.length - 1];
            if (b.getCharSequence("sender") == null && b.get("sender_person") == null) return null;       // her own answer
            if (b.getCharSequence("text") != null) text = b.getCharSequence("text");
        }
        if (a == null || who == null || text == null || text.toString().trim().isEmpty()) return null;
        String name = who.toString().replaceAll("\\s*\\(\\d+ .*\\)\\s*$", "").trim();
        return new HandsFree.Msg(name, text.toString().trim(), a);
    }

    /** The notification's own "Reply" button. */
    static Notification.Action answer(Notification n) {
        if (n.actions == null) return null;
        for (Notification.Action a : n.actions) if (a != null && a.actionIntent != null && a.getRemoteInputs() != null) for (RemoteInput r : a.getRemoteInputs()) if (r.getAllowFreeFormInput()) return a;
        return null;
    }
}
