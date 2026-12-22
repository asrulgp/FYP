package com.example.s_helper;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

public class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        String owner = intent.getStringExtra("ownerUid");
        String id = intent.getStringExtra("assignmentId");
        // Reject pre-Firebase alarms and alarms belonging to a different student.
        if (!AssignmentStore.isCurrent(owner) || id == null || id.isEmpty()) return;

        try {
            JSONArray list = new JSONArray(AssignmentStore.preferences(context)
                    .getString(AssignmentStore.KEY, "[]"));
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null || !id.equals(item.optString("id"))) continue;

                long deadline = item.optLong("deadlineMillis");
                long now = System.currentTimeMillis();
                if ("Completed".equals(item.optString("status"))
                        || !item.optBoolean("reminder", true)
                        || deadline <= now || deadline - now > 24L * 60 * 60 * 1000) return;

                SharedPreferences sent = AssignmentStore.userPreferences(context, "ReminderDataV2");
                String key = id + "_" + deadline;
                if (sent.getBoolean(key, false)) return;

                String message = item.optString("title") + " - " + item.optString("subject")
                        + "\nSubmission: " + item.optString("dueDate") + " | " + item.optString("dueTime");
                if (NotificationHelper.showNotification(context,
                        AssignmentStore.notificationId(owner, id),
                        "Assignment Deadline Reminder", message, id, owner, key,
                        deadline - 24L * 60 * 60 * 1000)) {
                    sent.edit().putBoolean(key, true).apply();
                }
                return;
            }
        } catch (JSONException e) {
            Log.e("ReminderReceiver", "Unable to retrieve assignment", e);
        }
    }
}
