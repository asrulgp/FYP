
package com.example.s_helper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {

        // Check whether the phone has finished restarting

        if (Intent.ACTION_BOOT_COMPLETED.equals(
                intent.getAction())) {

            // Create notification channel

            NotificationHelper.createNotificationChannel(
                    context);

            // Restore all eligible assignment reminders

            ReminderScheduler.scheduleAllReminders(
                    context);

            Log.d(
                    "BootReceiver",
                    "Assignment reminders restored");
        }
    }
}
