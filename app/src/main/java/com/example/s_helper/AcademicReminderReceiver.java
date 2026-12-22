package com.example.s_helper;

import android.Manifest;
import android.app.AlarmManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.net.Uri;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.TimeZone;

/** Schedules the next academic reminder from the confirmed calendar only. */
public class AcademicReminderReceiver extends BroadcastReceiver {
    private static final String TAG = "AcademicReminders";
    private static final String ACTION = "com.example.s_helper.ACADEMIC_REMINDER";
    private static final String CHANNEL = "academic_calendar_reminders";
    private static final String REMINDER_PREFS = "AcademicReminderDataV2";
    private static final String SENT_KEY = "sent_event_ids";
    private static final int ALARM_REQUEST = 73101;
    private static final int OPEN_REQUEST = 73102;
    private static final TimeZone ZONE = TimeZone.getTimeZone("Asia/Kuala_Lumpur");

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (ACTION.equals(action)) {
            // Old alarms and alarms from another signed-in account do nothing.
            if (AssignmentStore.isCurrent(intent.getStringExtra("ownerUid"))) refresh(context);
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action)) {
            refresh(context);
        }
    }

    // Use one alarm for the nearest future event, not a separate alarm for every day.
    // Re-read confirmed data each time; replacing the calendar cancels stale schedules.
    public static synchronized void refresh(Context context) {
        Context app = context.getApplicationContext();
        AlarmManager alarms = (AlarmManager) app.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) return;
        // Reuse the original alarm identity to cancel previously installed schedules.
        String owner = AssignmentStore.uid();
        PendingIntent alarm = PendingIntent.getBroadcast(app, ALARM_REQUEST,
                new Intent(app, AcademicReminderReceiver.class).setAction(ACTION)
                        .putExtra("ownerUid", owner),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        alarms.cancel(alarm);
        if (owner == null) { alarm.cancel(); return; }

        try {
            JSONArray events = new JSONArray(AcademicCalendarStore.preferences(app)
                    .getString(AcademicCalendarStore.EVENTS_KEY, "[]"));
            SharedPreferences prefs = AssignmentStore.userPreferences(app, REMINDER_PREFS);
            Set<String> sent = new HashSet<>(prefs.getStringSet(SENT_KEY, new HashSet<String>()));
            long now = System.currentTimeMillis();
            long next = Long.MAX_VALUE;

            for (int i = 0; i < events.length(); i++) {
                if (!AssignmentStore.isCurrent(owner)) return;
                JSONObject event = events.optJSONObject(i);
                if (event == null || event.optBoolean("needsReview")) continue;
                String title = event.optString("title").trim();
                String original = event.optString("originalActivity");
                String start = event.optString("startDate");
                if (!shouldRemind(title, original)) continue;
                Calendar date = parseDate(start);
                if (date == null) continue;
                String id = event.optString("session") + "|" + title + "|" + start;
                if (sent.contains(id)) continue;

                // Reminder: 9 AM Malaysia time on the day before the event begins.
                Calendar reminder = (Calendar) date.clone();
                reminder.add(Calendar.DAY_OF_MONTH, -1);
                reminder.set(Calendar.HOUR_OF_DAY, 9);
                // Allow a delayed reminder until the end of the event's first day.
                Calendar expiry = (Calendar) date.clone();
                expiry.add(Calendar.DAY_OF_MONTH, 1);
                long due = reminder.getTimeInMillis();
                if (now >= expiry.getTimeInMillis()) continue;
                if (now < due) {
                    next = Math.min(next, due);
                    continue;
                }
                String message = title + (now < date.getTimeInMillis()
                        ? " starts tomorrow" : " starts today") + " (" + displayDate(date.getTime()) + ").";
                // Save the history first so every Android notification has its own history ID.
                // In-app reminders remain available even if system notifications are disabled.
                // Absolute date keeps cloud history meaningful on other devices.
                String historyMessage = title + " starts on " + displayDate(date.getTime()) + ".";
                String historyId = NotificationStore.saveEvent(app, owner, "academic|" + id,
                        "Academic Reminder", historyMessage, "", false, due);
                if (historyId == null) {
                    Log.w(TAG, "Unable to save academic reminder to history");
                    continue;
                }
                sent.add(id);
                if (!prefs.edit().putStringSet(SENT_KEY, new HashSet<>(sent)).commit()) {
                    Log.w(TAG, "Unable to persist sent reminder IDs");
                }
                if (AssignmentStore.isCurrent(owner)) postNotification(app, owner, id, message, historyId);
            }
            // Keep historical delivery IDs to avoid re-alerting after re-uploading a PDF.
            if (next != Long.MAX_VALUE && AssignmentStore.isCurrent(owner)) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, alarm);
                } else {
                    alarms.set(AlarmManager.RTC_WAKEUP, next, alarm);
                }
                Log.d(TAG, "Next academic reminder: " + new Date(next));
            }
        } catch (JSONException | RuntimeException e) {
            Log.e(TAG, "Unable to refresh academic reminders", e);
        }
    }

    private static boolean shouldRemind(String title, String original) {
        if (title.isEmpty()) return false;
        String value = title.toLowerCase(Locale.ROOT);
        return original.startsWith("Public Holiday: ") || value.contains("exam")
                || value.contains("study week") || value.contains("break")
                || value.contains("registration") || value.contains("industrial training");
    }

    private static Calendar parseDate(String value) {
        if (!value.matches("20[0-9]{2}-[0-9]{2}-[0-9]{2}")) return null;
        try {
            SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH);
            format.setTimeZone(ZONE);
            format.setLenient(false);
            Date date = format.parse(value);
            if (date == null || !value.equals(format.format(date))) return null;
            Calendar calendar = Calendar.getInstance(ZONE);
            calendar.setTime(date);
            return calendar;
        } catch (Exception e) {
            return null;
        }
    }

    private static String displayDate(Date date) {
        SimpleDateFormat format = new SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH);
        format.setTimeZone(ZONE);
        return format.format(date);
    }

    private static boolean postNotification(Context app, String owner, String id, String message, String historyId) {
        if (!AssignmentStore.isCurrent(owner)) return false;
        NotificationManager manager = (NotificationManager) app.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return false;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(CHANNEL, "Academic reminders",
                    NotificationManager.IMPORTANCE_DEFAULT);
            channel.setDescription("Exams, study weeks, academic breaks and public holidays");
            manager.createNotificationChannel(channel);
            if (manager.getNotificationChannel(CHANNEL).getImportance() == NotificationManager.IMPORTANCE_NONE)
                return false;
        }
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(app,
                Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false;
        if (!NotificationManagerCompat.from(app).areNotificationsEnabled()) return false;

        // NotificationActivity marks the matching history item as read and opens the calendar.
        // Unique intent data prevents simultaneous reminders from sharing their click extras.
        Intent open = new Intent(app, NotificationActivity.class)
                .setData(Uri.parse("shelper://academic-notification/" + historyId))
                .putExtra("ownerUid", owner)
                .putExtra("fromSystemNotification", true)
                .putExtra("notificationHistoryId", historyId)
                .putExtra("notificationTitle", "Academic Reminder")
                .putExtra("assignmentId", "")
                .putExtra("overdue", false)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent click = PendingIntent.getActivity(app, OPEN_REQUEST, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(app, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle("Academic Reminder")
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setContentIntent(click)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true);
        try {
            // Unique tag per event means several events on the same date do not overwrite each other.
            if (!AssignmentStore.isCurrent(owner)) return false;
            manager.notify("academic:" + id, 73103, builder.build());
            return true;
        } catch (SecurityException e) {
            Log.w(TAG, "Notification permission unavailable", e);
            return false;
        }
    }
}
