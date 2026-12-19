
package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.UUID;

public class NotificationStore {

    private static final String PREF_NAME =
            "NotificationData";

    private static final String KEY =
            "notifications";


    // Save notification history


    public static synchronized String saveNotification(
            Context context,
            String title,
            String message,
            String assignmentId,
            boolean overdue) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE);

        try {

            JSONArray oldList = new JSONArray(
                    preferences.getString(KEY, "[]"));

            JSONArray updatedList = new JSONArray();

            // Prevent duplicate overdue notifications

            for (int i = 0; i < oldList.length(); i++) {

                JSONObject object =
                        oldList.getJSONObject(i);

                if (overdue
                        && object.optBoolean("overdue")) {

                    if (message.equals(
                            object.optString("message"))) {

                        return object.optString("id");
                    }

                    continue;
                }

                updatedList.put(object);
            }


            // Generate unique notification ID

            String notificationId =
                    UUID.randomUUID().toString();

            JSONObject notification =
                    new JSONObject();

            notification.put("id", notificationId);

            notification.put("title", title);

            notification.put("message", message);

            notification.put(
                    "assignmentId",
                    assignmentId == null
                            ? "" : assignmentId);

            notification.put(
                    "timestamp",
                    System.currentTimeMillis());

            notification.put("overdue", overdue);

            notification.put("read", false);

            updatedList.put(notification);


            // Save notification history

            preferences.edit()
                    .putString(
                            KEY,
                            updatedList.toString())
                    .apply();

            return notificationId;

        } catch (JSONException e) {

            Log.e(
                    "NotificationStore",
                    "Unable to save notification",
                    e);
        }

        return null;
    }



    // Retrieve saved notification history

    public static synchronized
    ArrayList<NotificationClass> getNotifications(
            Context context) {

        ArrayList<NotificationClass> notifications =
                new ArrayList<>();

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE);

        try {

            JSONArray notificationList =
                    new JSONArray(
                            preferences.getString(
                                    KEY, "[]"));

            for (int i = 0;
                 i < notificationList.length();
                 i++) {

                JSONObject object =
                        notificationList.getJSONObject(i);

                NotificationClass notification =
                        new NotificationClass(

                                object.optString("id"),

                                object.optString("title"),

                                object.optString("message"),

                                object.optString("assignmentId"),

                                object.optLong("timestamp"),

                                object.optBoolean("overdue"),

                                object.optBoolean("read"));

                notifications.add(notification);
            }


            // Display newest notifications first

            Collections.sort(
                    notifications,

                    new Comparator<NotificationClass>() {

                        @Override
                        public int compare(
                                NotificationClass first,
                                NotificationClass second) {

                            return Long.compare(
                                    second.timestamp,
                                    first.timestamp);
                        }
                    });

        } catch (JSONException e) {

            Log.e(
                    "NotificationStore",
                    "Unable to retrieve notifications",
                    e);
        }

        return notifications;
    }

// Mark individual notification as read

    public static synchronized void markAsRead(
            Context context,
            String notificationId) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE);

        try {

            JSONArray notificationList =
                    new JSONArray(
                            preferences.getString(KEY, "[]"));

            for (int i = 0;
                 i < notificationList.length();
                 i++) {

                JSONObject object =
                        notificationList.getJSONObject(i);

                if (notificationId.equals(
                        object.optString("id"))) {

                    object.put("read", true);

                    break;
                }
            }

            preferences.edit()
                    .putString(
                            KEY,
                            notificationList.toString())
                    .apply();

        } catch (JSONException e) {

            Log.e(
                    "NotificationStore",
                    "Unable to mark notification as read",
                    e);
        }
    }


// Count unread notifications

    public static int getUnreadCount(Context context) {

        ArrayList<NotificationClass> notifications =
                getNotifications(context);

        int count = 0;

        for (NotificationClass notification : notifications) {

            if (!notification.read) {

                count++;
            }
        }

        return count;
    }

// Mark all notifications as read

    public static synchronized void markAllAsRead(
            Context context) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE);

        try {

            JSONArray notificationList =
                    new JSONArray(
                            preferences.getString(
                                    KEY, "[]"));

            for (int i = 0;
                 i < notificationList.length();
                 i++) {

                JSONObject object =
                        notificationList.getJSONObject(i);

                object.put("read", true);
            }

            preferences.edit()
                    .putString(
                            KEY,
                            notificationList.toString())
                    .apply();

        } catch (JSONException e) {

            Log.e(
                    "NotificationStore",
                    "Unable to mark all notifications as read",
                    e);
        }
    }

}
