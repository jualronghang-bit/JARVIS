package com.jual.jarvis;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

public class NotifyService extends NotificationListenerService {

    static class Msg {
        final String sender, text;
        final Notification.Action action;

        Msg(String sender, String text, Notification.Action action) {
            this.sender = sender;
            this.text = text;
            this.action = action;
        }
    }

    static Msg last;

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        String pkg = sbn.getPackageName();
        if (!pkg.equals("com.whatsapp") && !pkg.equals("com.whatsapp.w4b")) return;
        Notification n = sbn.getNotification();
        if (n.actions == null) return;
        for (Notification.Action action : n.actions) {
            if (action.getRemoteInputs() == null) continue;
            CharSequence title = n.extras.getCharSequence(Notification.EXTRA_TITLE);
            CharSequence text = n.extras.getCharSequence(Notification.EXTRA_TEXT);
            if (title != null && text != null) {
                last = new Msg(title.toString(), text.toString(), action);
            }
        }
    }

    static boolean reply(Context context, Msg msg, String text) {
        Bundle data = new Bundle();
        for (RemoteInput input : msg.action.getRemoteInputs()) {
            data.putCharSequence(input.getResultKey(), text);
        }
        Intent intent = new Intent();
        RemoteInput.addResultsToIntent(msg.action.getRemoteInputs(), intent, data);
        try {
            msg.action.actionIntent.send(context, 0, intent);
            return true;
        } catch (PendingIntent.CanceledException e) {
            return false;
        }
    }
}
