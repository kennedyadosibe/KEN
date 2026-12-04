package com.ken.assistant;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;

final class ReminderScheduler {
    private ReminderScheduler() {
    }

    static boolean schedule(Context context, String message, long triggerAtMillis) {
        AlarmManager alarmManager = context.getSystemService(AlarmManager.class);
        if (alarmManager == null) {
            return false;
        }

        int requestCode = (int) (triggerAtMillis ^ message.hashCode());
        Intent reminderIntent = new Intent(context, ReminderReceiver.class)
                .setData(Uri.parse("ken://reminder/" + triggerAtMillis + "/" + requestCode))
                .putExtra(ReminderReceiver.EXTRA_MESSAGE, message);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                requestCode,
                reminderIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarmManager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent);
        return true;
    }
}
