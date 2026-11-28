package io.github.esesemdi.allmetar;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;

/** Weather watch notifications: sent when a new forecast meets one of a location's targets. */
final class Alerts {
    private static final String CHANNEL = "watch";

    private Alerts() {
    }

    /** False when the user has not allowed notifications (asked for from Android 13 on). */
    static boolean allowed(Context c) {
        return Build.VERSION.SDK_INT < 33
                || c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    /** Asks once a watch is switched on; without the permission the watch still colours the reports. */
    static void request(Activity a) {
        if (!allowed(a)) {
            a.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
    }

    static void post(Context c, String id, String text) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || !allowed(c)) {
            return;
        }
        if (nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Weather watch",
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("A forecast meets one of your watch targets");
            nm.createNotificationChannel(channel);
        }
        Intent open = new Intent(c, DetailActivity.class)
                .putExtra(DetailActivity.EXTRA_ID, id)
                .putExtra(DetailActivity.EXTRA_TAB, 1)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent tap = PendingIntent.getActivity(c, id.hashCode(), open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_notify)
                .setContentTitle(id + " weather watch")
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(tap)
                .setAutoCancel(true)
                .setShowWhen(true)
                .build();
        try {
            nm.notify(id.hashCode(), n);
        } catch (SecurityException ignored) {
            // permission withdrawn in between
        }
    }
}
