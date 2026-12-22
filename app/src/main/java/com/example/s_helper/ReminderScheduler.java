package com.example.s_helper;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

public class ReminderScheduler {
    private static final long ONE_DAY = 24L * 60 * 60 * 1000;

    public static void scheduleReminder(Context context, JSONObject assignment) {
        String owner = AssignmentStore.uid();
        if (owner == null) return;
        String id = assignment.optString("id");
        if (id.isEmpty()) return;

        long deadline = assignment.optLong("deadlineMillis");
        long now = System.currentTimeMillis();
        if ("Completed".equals(assignment.optString("status"))
                || deadline <= now || !assignment.optBoolean("reminder", true)) {
            cancelReminderForOwner(context, owner, id);
            return;
        }

        SharedPreferences sent = AssignmentStore.userPreferences(context, "ReminderDataV2");
        if (sent.getBoolean(id + "_" + deadline, false)) {
            cancelReminderForOwner(context, owner, id);
            return;
        }

        Intent intent = createReminderIntent(context, owner, id);
        long reminderTime = deadline - ONE_DAY;
        if (reminderTime <= now) {
            cancelReminderForOwner(context, owner, id);
            context.sendBroadcast(intent);
            return;
        }

        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (manager == null) return;
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminderTime, pending);
        } else {
            manager.set(AlarmManager.RTC_WAKEUP, reminderTime, pending);
        }
    }

    private static Intent createReminderIntent(Context context, String owner, String id) {
        Intent intent = new Intent(context, ReminderReceiver.class);
        intent.setData(Uri.parse("shelper://reminder/v2/" + Uri.encode(owner) + "/" + Uri.encode(id)));
        intent.putExtra("ownerUid", owner);
        intent.putExtra("assignmentId", id);
        return intent;
    }

    public static void cancelReminder(Context context, String assignmentId) {
        String owner = AssignmentStore.uid();
        if (owner != null) cancelReminderForOwner(context, owner, assignmentId);
    }

    public static void cancelReminderForOwner(Context context, String owner, String assignmentId) {
        if (owner == null || assignmentId == null || assignmentId.isEmpty()) return;
        AlarmManager manager = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        PendingIntent pending = PendingIntent.getBroadcast(context, 0,
                createReminderIntent(context, owner, assignmentId),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            if (manager != null) manager.cancel(pending);
            pending.cancel();
        }
    }

    public static void scheduleAllReminders(Context context) {
        if (AssignmentStore.uid() == null) return;
        try {
            JSONArray list = new JSONArray(AssignmentStore.preferences(context)
                    .getString(AssignmentStore.KEY, "[]"));
            for (int i = 0; i < list.length(); i++) {
                JSONObject assignment = list.optJSONObject(i);
                if (assignment != null) scheduleReminder(context, assignment);
            }
        } catch (JSONException e) {
            Log.e("ReminderScheduler", "Unable to schedule reminders", e);
        }
    }
}
