/*
 * Smart Island (2026)
 * © Animesh Gupta — github.com/agupta07505
 * Licensed under the GNU GPL v3 License
 */

package com.agupta07505.smartisland.data;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Posts and removes synthetic notifications from the test APK's own package identity. */
public final class QaNotificationReceiver extends BroadcastReceiver {
    public static final String EXTRA_MARKER = "marker";
    public static final String ACTION_POST = "com.dav.isla.test.action.POST_QA_NOTIFICATIONS";
    public static final String ACTION_CANCEL = "com.dav.isla.test.action.CANCEL_QA_NOTIFICATIONS";

    @Override
    public void onReceive(Context context, Intent intent) {
        String marker = intent.getStringExtra(EXTRA_MARKER);
        if (marker == null) return;

        NotificationManager manager = context.getSystemService(NotificationManager.class);
        String silentChannel = marker + "-channel-silent";
        String vibratingChannel = marker + "-channel-vibrating";
        String silentTag = marker + "-silent";
        String vibratingTag = marker + "-vibrating";

        if (ACTION_POST.equals(intent.getAction())) {
            NotificationChannel silent = new NotificationChannel(
                silentChannel, silentChannel, NotificationManager.IMPORTANCE_LOW
            );
            silent.setSound(null, null);
            silent.enableVibration(false);
            manager.createNotificationChannel(silent);

            NotificationChannel vibrating = new NotificationChannel(
                vibratingChannel, vibratingChannel, NotificationManager.IMPORTANCE_DEFAULT
            );
            vibrating.setSound(null, null);
            vibrating.enableVibration(true);
            vibrating.setVibrationPattern(new long[] { 0, 80, 80, 80 });
            manager.createNotificationChannel(vibrating);

            manager.notify(silentTag, 1, notification(context, silentChannel, marker + " silent"));
            manager.notify(vibratingTag, 2, notification(context, vibratingChannel, marker + " vibrating"));
        } else if (ACTION_CANCEL.equals(intent.getAction())) {
            manager.cancel(silentTag, 1);
            manager.cancel(vibratingTag, 2);
            manager.deleteNotificationChannel(silentChannel);
            manager.deleteNotificationChannel(vibratingChannel);
        }
    }

    private static Notification notification(Context context, String channelId, String title) {
        return new Notification.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText("Synthetic Island QA notification")
            .setCategory(Notification.CATEGORY_MESSAGE)
            .build();
    }
}
