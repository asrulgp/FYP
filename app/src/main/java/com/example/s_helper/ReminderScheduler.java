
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

    // 24 hours in milliseconds

    private static final long ONE_DAY =
            24L * 60 * 60 * 1000;


    // Schedule assignment reminder

    public static void scheduleReminder(
            Context context,
            JSONObject assignment) {

        String assignmentId =
                assignment.optString("id");

        long deadline =
                assignment.optLong("deadlineMillis");

        String status =
                assignment.optString(
                        "status", "In Progress");

        long currentTime =
                System.currentTimeMillis();

        if (assignmentId.isEmpty()) {

            return;
        }

        // Cancel reminder if assignment is completed,
        // overdue or reminder is disabled

        if ("Completed".equals(status)
                || deadline <= currentTime) {

            cancelReminder(context, assignmentId);

            return;
        }

        // Check whether reminder was already sent

        SharedPreferences reminderPreferences =
                context.getSharedPreferences(
                        "ReminderData",
                        Context.MODE_PRIVATE);

        String reminderKey =
                assignmentId + "_" + deadline;

        if (reminderPreferences.getBoolean(
                reminderKey, false)) {

            cancelReminder(context, assignmentId);

            return;
        }

        // Calculate reminder time

        long reminderTime =
                deadline - ONE_DAY;

        // If deadline is less than 24 hours away,
        // request reminder as soon as possible

        // Send reminder immediately if within 24 hours

        if (reminderTime <= currentTime) {

            cancelReminder(context, assignmentId);

            Intent immediateIntent =
                    createReminderIntent(
                            context, assignmentId);

            context.sendBroadcast(immediateIntent);

            return;
        }

        // Connect Android AlarmManager

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE);

        if (alarmManager == null) {

            return;
        }

        // Create unique reminder

        Intent intent =
                createReminderIntent(
                        context, assignmentId);

        PendingIntent pendingIntent =
                PendingIntent.getBroadcast(
                        context,
                        0,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE);

        // Schedule background reminder

        if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.M) {

            alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminderTime,
                    pendingIntent);

        } else {

            alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    reminderTime,
                    pendingIntent);
        }

        Log.d(
                "ReminderScheduler",
                "Reminder scheduled: " + assignmentId);
    }


    // Create unique Intent for each assignment

    private static Intent createReminderIntent(
            Context context,
            String assignmentId) {

        Intent intent = new Intent(
                context,
                ReminderReceiver.class);

        intent.setData(
                Uri.parse(
                        "shelper://reminder/"
                                + Uri.encode(assignmentId)));

        intent.putExtra(
                "assignmentId",
                assignmentId);

        return intent;
    }


    // Cancel existing assignment reminder

    public static void cancelReminder(
            Context context,
            String assignmentId) {

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE);

        Intent intent =
                createReminderIntent(
                        context, assignmentId);

        PendingIntent pendingIntent =
                PendingIntent.getBroadcast(
                        context,
                        0,
                        intent,
                        PendingIntent.FLAG_NO_CREATE
                                | PendingIntent.FLAG_IMMUTABLE);

        if (pendingIntent != null) {

            if (alarmManager != null) {

                alarmManager.cancel(pendingIntent);
            }

            pendingIntent.cancel();
        }
    }


    // Schedule all existing saved assignments

    public static void scheduleAllReminders(
            Context context) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        "AssignmentData",
                        Context.MODE_PRIVATE);

        String savedAssignments =
                preferences.getString(
                        "assignments", "[]");

        try {

            JSONArray assignmentList =
                    new JSONArray(savedAssignments);

            for (int i = 0;
                 i < assignmentList.length();
                 i++) {

                JSONObject assignment =
                        assignmentList.getJSONObject(i);

                scheduleReminder(
                        context,
                        assignment);
            }

        } catch (JSONException e) {

            Log.e(
                    "ReminderScheduler",
                    "Unable to schedule reminders",
                    e);
        }
    }
}
