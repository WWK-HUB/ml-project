package com.example.mistakewebview;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

import java.util.Calendar;
import java.util.Locale;

final class ReminderScheduler {
    static final String EXTRA_OPEN_REVIEW_RECOMMENDATIONS = "open_review_recommendations";
    static final String CHANNEL_ID = "review_reminder_channel";
    static final int NOTIFICATION_ID = 3001;

    private static final String PREFS_NAME = "review_reminder";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_HOUR = "hour";
    private static final String KEY_MINUTE = "minute";
    private static final int DEFAULT_HOUR = 20;
    private static final int DEFAULT_MINUTE = 0;
    private static final int ALARM_REQUEST_CODE = 3001;

    private ReminderScheduler() {
    }

    static boolean isEnabled(Context context) {
        return preferences(context).getBoolean(KEY_ENABLED, false);
    }

    static int getHour(Context context) {
        return preferences(context).getInt(KEY_HOUR, DEFAULT_HOUR);
    }

    static int getMinute(Context context) {
        return preferences(context).getInt(KEY_MINUTE, DEFAULT_MINUTE);
    }

    static void saveSettings(Context context, boolean enabled, int hour, int minute) {
        preferences(context)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putInt(KEY_HOUR, hour)
                .putInt(KEY_MINUTE, minute)
                .apply();
    }

    static void applySavedSchedule(Context context) {
        if (isEnabled(context)) {
            scheduleDailyReminder(context);
        } else {
            cancelReminder(context);
        }
    }

    static void scheduleDailyReminder(Context context) {
        createNotificationChannel(context);
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            return;
        }

        Calendar triggerTime = Calendar.getInstance();
        triggerTime.set(Calendar.HOUR_OF_DAY, getHour(context));
        triggerTime.set(Calendar.MINUTE, getMinute(context));
        triggerTime.set(Calendar.SECOND, 0);
        triggerTime.set(Calendar.MILLISECOND, 0);
        if (triggerTime.getTimeInMillis() <= System.currentTimeMillis()) {
            triggerTime.add(Calendar.DAY_OF_YEAR, 1);
        }

        alarmManager.setInexactRepeating(
                AlarmManager.RTC_WAKEUP,
                triggerTime.getTimeInMillis(),
                AlarmManager.INTERVAL_DAY,
                reminderPendingIntent(context)
        );
    }

    static void cancelReminder(Context context) {
        AlarmManager alarmManager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager != null) {
            alarmManager.cancel(reminderPendingIntent(context));
        }
    }

    static boolean canPostNotifications(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return true;
        }
        return context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    static void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }

        NotificationManager manager = (NotificationManager) context.getSystemService(
                Context.NOTIFICATION_SERVICE
        );
        if (manager == null) {
            return;
        }

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                "复习提醒",
                NotificationManager.IMPORTANCE_DEFAULT
        );
        channel.setDescription("每日错题复习提醒");
        manager.createNotificationChannel(channel);
    }

    static String formatTime(int hour, int minute) {
        return String.format(Locale.CHINA, "%02d:%02d", hour, minute);
    }

    static Intent reviewLaunchIntent(Context context) {
        Intent intent = new Intent(context, MainActivity.class);
        intent.putExtra(EXTRA_OPEN_REVIEW_RECOMMENDATIONS, true);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return intent;
    }

    private static PendingIntent reminderPendingIntent(Context context) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        return PendingIntent.getBroadcast(
                context,
                ALARM_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }
}
