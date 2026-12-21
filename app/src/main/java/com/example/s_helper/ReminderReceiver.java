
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

        // Retrieve assignment ID

        String assignmentId =
                intent.getStringExtra("assignmentId");

        if (assignmentId == null
                || assignmentId.isEmpty()) {

            return;
        }

        // Retrieve saved assignments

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

                // Find the correct assignment

                if (!assignmentId.equals(
                        assignment.optString("id"))) {

                    continue;
                }

                // Retrieve assignment information

                String status =
                        assignment.optString(
                                "status", "In Progress");


                long deadline =
                        assignment.optLong("deadlineMillis");

                long currentTime =
                        System.currentTimeMillis();

                // Do not notify completed assignments

                if ("Completed".equals(status)) {

                    return;
                }


                // Do not notify overdue assignments

                if (deadline <= currentTime) {

                    return;
                }

                // Check whether deadline is within 24 hours

                long oneDay =
                        24L * 60 * 60 * 1000;

                if (deadline - currentTime > oneDay) {

                    return;
                }

                // Prevent duplicate reminders

                SharedPreferences reminderPreferences =
                        context.getSharedPreferences(
                                "ReminderData",
                                Context.MODE_PRIVATE);

                String reminderKey =
                        assignmentId + "_" + deadline;

                if (reminderPreferences.getBoolean(
                        reminderKey, false)) {

                    return;
                }

                // Retrieve assignment details

                String title =
                        assignment.optString("title");

                String subject =
                        assignment.optString("subject");

                String dueDate =
                        assignment.optString("dueDate");

                String dueTime =
                        assignment.optString("dueTime");

                // Create notification message

                String message =
                        title + " - " + subject

                                + "\nSubmission: "

                                + dueDate + " | " + dueTime;

                // Send notification

                boolean sent =
                        NotificationHelper.showNotification(
                                context,
                                assignmentId.hashCode(),
                                "Assignment Deadline Reminder",
                                message,
                                assignmentId);

                // Record successfully posted reminder

                if (sent) {

                    reminderPreferences.edit()

                            .putBoolean(
                                    reminderKey, true)

                            .apply();
                }

                return;
            }

        } catch (JSONException e) {

            Log.e(
                    "ReminderReceiver",
                    "Unable to retrieve assignment",
                    e);
        }
    }
}
