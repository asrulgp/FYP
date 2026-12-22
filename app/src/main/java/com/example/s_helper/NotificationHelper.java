package com.example.s_helper;

import android.Manifest;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.ActivityCompat;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

public class NotificationHelper {

    public static final String CHANNEL_ID =
            "assignment_reminders";


    // Create notification channel

    public static void createNotificationChannel(
            Context context) {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {

            NotificationChannel channel =
                    new NotificationChannel(
                            CHANNEL_ID,
                            "Assignment Reminders",
                            NotificationManager.IMPORTANCE_HIGH);

            channel.setDescription(
                    "Reminders for upcoming assignment deadlines");

            NotificationManager manager =
                    context.getSystemService(
                            NotificationManager.class);

            if (manager != null) {

                manager.createNotificationChannel(channel);
            }
        }
    }


    // General notification

    public static boolean showNotification(
            Context context,
            int notificationId,
            String title,
            String message) {

        return showNotification(
                context,
                notificationId,
                title,
                message,
                null);
    }


    // Notification with assignment ID

    public static boolean showNotification(
            Context context,
            int notificationId,
            String title,
            String message,
            String assignmentId) {

        String ownerUid = AssignmentStore.uid();
        return showNotification(context, notificationId, title, message, assignmentId,
                ownerUid, "generic|" + java.util.UUID.randomUUID(), System.currentTimeMillis());
    }

    // Persist the in-app event even while offline or with OS alerts disabled.
    public static boolean showNotification(Context context, int notificationId,
            String title, String message, String assignmentId, String ownerUid,
            String eventKey, long scheduledTime) {
        if (!AssignmentStore.isCurrent(ownerUid)) return false;
        boolean overdue = notificationId == 1002 && assignmentId == null;
        String historyId = NotificationStore.saveEvent(context, ownerUid,
                "assignment|" + eventKey, title, message, assignmentId, overdue, scheduledTime);
        if (historyId == null || !AssignmentStore.isCurrent(ownerUid)) return false;
        createNotificationChannel(context);

        // Permission controls the Android alert, not the saved in-app history.

        if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.TIRAMISU) {

            if (ActivityCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED) {

                return true; // In-app history was successfully persisted.
            }
        }

        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return true;
        if (!AssignmentStore.isCurrent(ownerUid)) return false;

        // Open NotificationActivity first

        Intent intent = new Intent(
                context,
                NotificationActivity.class);

        intent.putExtra("ownerUid", ownerUid);
        intent.putExtra(
                "fromSystemNotification", true);

        intent.putExtra(
                "notificationHistoryId", historyId);

        intent.putExtra(
                "assignmentId", assignmentId);

        intent.putExtra(
                "overdue", overdue);

        intent.setData(
                Uri.parse(
                        "shelper://notification/"
                                + Uri.encode(ownerUid) + "/" + notificationId));

        intent.setFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);


        // Create clickable notification

        PendingIntent pendingIntent =
                PendingIntent.getActivity(
                        context,
                        notificationId,
                        intent,
                        PendingIntent.FLAG_UPDATE_CURRENT
                                | PendingIntent.FLAG_IMMUTABLE);


        // Build Android notification

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(
                        context,
                        CHANNEL_ID)

                        .setSmallIcon(
                                R.drawable.ic_notification)

                        .setContentTitle(title)

                        .setContentText(message)

                        .setStyle(
                                new NotificationCompat.BigTextStyle()
                                        .bigText(message))

                        .setPriority(
                                NotificationCompat.PRIORITY_HIGH)

                        .setCategory(
                                 NotificationCompat.CATEGORY_REMINDER)

                        .setContentIntent(pendingIntent)

                        .setAutoCancel(true);


        // Display notification

        try {
            if (AssignmentStore.isCurrent(ownerUid))
                NotificationManagerCompat.from(context).notify(notificationId, builder.build());
        } catch (SecurityException error) {
            android.util.Log.w("NotificationHelper", "Android notification disabled", error);
        }
        return true; // Durable local event exists even if the OS alert could not be posted.
    }
}
