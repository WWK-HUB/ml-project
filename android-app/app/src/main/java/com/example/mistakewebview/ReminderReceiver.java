package com.example.mistakewebview;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (!ReminderScheduler.isEnabled(context) || !ReminderScheduler.canPostNotifications(context)) {
            return;
        }

        ReminderScheduler.createNotificationChannel(context);
        PendingIntent contentIntent = PendingIntent.getActivity(
                context,
                ReminderScheduler.NOTIFICATION_ID,
                ReminderScheduler.reviewLaunchIntent(context),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        NotificationCompat.Builder builder = new NotificationCompat.Builder(
                context,
                ReminderScheduler.CHANNEL_ID
        )
                .setSmallIcon(R.drawable.ic_launcher)
                .setContentTitle("今日错题复习提醒")
                .setContentText("该复习今天的推荐错题啦")
                .setContentIntent(contentIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT);

        try {
            NotificationManagerCompat.from(context).notify(
                    ReminderScheduler.NOTIFICATION_ID,
                    builder.build()
            );
        } catch (SecurityException ignored) {
            // Android 13+ may revoke notification permission after scheduling.
        }
    }
}
