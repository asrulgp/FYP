package com.example.s_helper;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;

public class NotificationActivity extends AppCompatActivity {

    TextView btnBack;
    TextView btnMarkAllRead;
    ListView lvNotifications;
    LinearLayout layoutEmptyNotifications;
    ArrayList<NotificationClass> notificationList;
    NotificationAdapter notificationAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_notification);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main), (v, insets) -> {
                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());
                    v.setPadding(systemBars.left, systemBars.top,
                            systemBars.right, systemBars.bottom);
                    return insets;
                });

        btnBack = findViewById(R.id.btnBack);
        btnMarkAllRead = findViewById(R.id.btnMarkAllRead);
        lvNotifications = findViewById(R.id.lvNotifications);
        layoutEmptyNotifications = findViewById(R.id.layoutEmptyNotifications);

        notificationList = new ArrayList<>();
        notificationAdapter = new NotificationAdapter(this, notificationList);
        lvNotifications.setAdapter(notificationAdapter);
        lvNotifications.setEmptyView(layoutEmptyNotifications);

        // Mark the notification as read, then open the correct module.
        lvNotifications.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= notificationList.size()) return;
            NotificationClass notification = notificationList.get(position);
            NotificationStore.markAsRead(this, notification.id);
            notification.read = true;
            notificationAdapter.notifyDataSetChanged();
            openNotificationDestination(notification.title,
                    notification.assignmentId, notification.overdue);
        });

        btnMarkAllRead.setOnClickListener(v -> {
            if (NotificationStore.getUnreadCount(this) == 0) {
                Toast.makeText(this, "No unread notifications", Toast.LENGTH_SHORT).show();
                return;
            }
            NotificationStore.markAllAsRead(this);
            loadNotifications();
            Toast.makeText(this, "All notifications marked as read", Toast.LENGTH_SHORT).show();
        });

        btnBack.setOnClickListener(v -> finish());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadNotifications();
        handleSystemNotification();
    }

    private void loadNotifications() {
        ArrayList<NotificationClass> savedNotifications = NotificationStore.getNotifications(this);
        notificationList.clear();
        notificationList.addAll(savedNotifications);
        notificationAdapter.notifyDataSetChanged();
    }

    private void handleSystemNotification() {
        Intent receivedIntent = getIntent();
        if (receivedIntent == null || !receivedIntent.getBooleanExtra(
                "fromSystemNotification", false)) return;

        String historyId = receivedIntent.getStringExtra("notificationHistoryId");
        String assignmentId = receivedIntent.getStringExtra("assignmentId");
        boolean overdue = receivedIntent.getBooleanExtra("overdue", false);
        String title = receivedIntent.getStringExtra("notificationTitle");

        // Recover the notification type from saved history when available.
        if (historyId != null && !historyId.isEmpty()) {
            for (NotificationClass notification : notificationList) {
                if (historyId.equals(notification.id)) {
                    title = notification.title;
                    assignmentId = notification.assignmentId;
                    overdue = notification.overdue;
                    break;
                }
            }
        }

        // Consume the intent to prevent reopening the destination on return.
        receivedIntent.removeExtra("fromSystemNotification");
        receivedIntent.removeExtra("notificationHistoryId");
        receivedIntent.removeExtra("assignmentId");
        receivedIntent.removeExtra("overdue");
        receivedIntent.removeExtra("notificationTitle");

        if (historyId != null && !historyId.isEmpty()) {
            NotificationStore.markAsRead(this, historyId);
        }
        loadNotifications();
        openNotificationDestination(title, assignmentId, overdue);
    }

    private void openNotificationDestination(String title, String assignmentId, boolean overdue) {
        Intent intent;

        // Academic reminders have the title used by AcademicReminderReceiver.
        // Check this before the assignment fallback so they open the calendar.
        if ("Academic Reminder".equalsIgnoreCase(title == null ? "" : title.trim())) {
            intent = new Intent(this, AcademicCalendarActivity.class);
        } else if (overdue) {
            intent = new Intent(this, TaskActivity.class);
        } else if (assignmentId != null && !assignmentId.isEmpty()
                && assignmentExists(assignmentId)) {
            intent = new Intent(this, AssignmentActivity.class);
            intent.putExtra("assignmentId", assignmentId);
        } else {
            intent = new Intent(this, TaskActivity.class);
            if (assignmentId != null && !assignmentId.isEmpty()) {
                Toast.makeText(this, "Assignment no longer exists", Toast.LENGTH_SHORT).show();
            }
        }
        startActivity(intent);
    }

    private boolean assignmentExists(String assignmentId) {
        SharedPreferences preferences = getSharedPreferences("AssignmentData", MODE_PRIVATE);
        try {
            JSONArray assignmentList = new JSONArray(preferences.getString("assignments", "[]"));
            for (int i = 0; i < assignmentList.length(); i++) {
                JSONObject assignment = assignmentList.getJSONObject(i);
                if (assignmentId.equals(assignment.optString("id"))) return true;
            }
        } catch (JSONException e) {
            Log.e("NotificationActivity", "Unable to check assignment", e);
        }
        return false;
    }
}
