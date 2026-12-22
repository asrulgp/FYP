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
    private SharedPreferences notificationsPreferences;
    private String ownerUid;
    private final SharedPreferences.OnSharedPreferenceChangeListener notificationsListener =
            (prefs, key) -> {
                if (!AssignmentStore.isCurrent(ownerUid) || isFinishing() || isDestroyed()) return;
                if (NotificationStore.KEY.equals(key)) loadNotifications();
                if (NotificationStore.SYNC_STATUS.equals(key)) {
                    updateSyncLabel();
                    if (NotificationStore.ERROR.equals(NotificationStore.syncStatus(this)))
                        Toast.makeText(this, "Notification sync failed. Reopen after checking Internet.",
                                Toast.LENGTH_LONG).show();
                }
            };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ownerUid = AssignmentStore.uid();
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
            if (!AssignmentStore.isCurrent(ownerUid) || position < 0 || position >= notificationList.size()) return;
            NotificationClass notification = notificationList.get(position);
            if (!NotificationStore.markAsRead(this, notification.id)) {
                Toast.makeText(this, "Unable to save read status", Toast.LENGTH_SHORT).show();
                return;
            }
            loadNotifications();
            openNotificationDestination(notification.title,
                    notification.assignmentId, notification.overdue);
        });

        btnMarkAllRead.setOnClickListener(v -> {
            if (!AssignmentStore.isCurrent(ownerUid)) return;
            if (NotificationStore.getUnreadCount(this) == 0) {
                Toast.makeText(this, "No unread notifications", Toast.LENGTH_SHORT).show();
                return;
            }
            if (!NotificationStore.markAllAsRead(this)) {
                Toast.makeText(this, "Unable to save read status", Toast.LENGTH_SHORT).show();
                return;
            }
            loadNotifications();
            Toast.makeText(this, NotificationStore.hasPending(this)
                    ? "Marked as read. Sync pending."
                    : "All notifications marked as read", Toast.LENGTH_SHORT).show();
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
        if (!AssignmentStore.isCurrent(ownerUid)) {
            Intent login = new Intent(this, MainActivity.class);
            login.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(login);
            finish();
            return;
        }
        AssignmentStore.start(this);
        NotificationStore.start(this);
        notificationsPreferences = NotificationStore.preferences(this);
        notificationsPreferences.registerOnSharedPreferenceChangeListener(notificationsListener);
        loadNotifications();
        updateSyncLabel();
        handleSystemNotification();
    }

    @Override
    protected void onPause() {
        if (notificationsPreferences != null)
            notificationsPreferences.unregisterOnSharedPreferenceChangeListener(notificationsListener);
        super.onPause();
    }

    private void updateSyncLabel() {
        if (btnMarkAllRead == null || !AssignmentStore.isCurrent(ownerUid)) return;
        String status = NotificationStore.syncStatus(this);
        // Reuse the existing action label without altering layout/resources.
        // Keep the action available during offline/pending synchronization.
        if (NotificationStore.ERROR.equals(status)) btnMarkAllRead.setContentDescription("Mark all read. Sync error; reopen after checking Internet.");
        else if (NotificationStore.hasPending(this)) btnMarkAllRead.setContentDescription("Mark all read. Changes waiting to sync.");
        else btnMarkAllRead.setContentDescription("Mark all read");
    }

    private void loadNotifications() {
        if (!AssignmentStore.isCurrent(ownerUid)) return;
        ArrayList<NotificationClass> savedNotifications = NotificationStore.getNotifications(this);
        notificationList.clear();
        notificationList.addAll(savedNotifications);
        notificationAdapter.notifyDataSetChanged();
    }

    private void handleSystemNotification() {
        Intent receivedIntent = getIntent();
        if (receivedIntent == null || !receivedIntent.getBooleanExtra(
                "fromSystemNotification", false)) return;

        String ownerUid = receivedIntent.getStringExtra("ownerUid");
        String historyId = receivedIntent.getStringExtra("notificationHistoryId");
        boolean ownedHistory = false;
        String assignmentId = receivedIntent.getStringExtra("assignmentId");
        boolean overdue = receivedIntent.getBooleanExtra("overdue", false);
        String title = receivedIntent.getStringExtra("notificationTitle");

        // The full cache also contains earlier overdue summaries, which
        // are hidden in the list but can still be opened using their OS alert.
        if (historyId != null && !historyId.isEmpty()) {
            NotificationClass notification = NotificationStore.findNotification(this, historyId);
            if (notification != null) {
                ownedHistory = true;
                title = notification.title;
                assignmentId = notification.assignmentId;
                overdue = notification.overdue;
            }
        }

        // Consume the intent to prevent reopening the destination on return.
        receivedIntent.removeExtra("fromSystemNotification");
        receivedIntent.removeExtra("notificationHistoryId");
        receivedIntent.removeExtra("assignmentId");
        receivedIntent.removeExtra("overdue");
        receivedIntent.removeExtra("notificationTitle");
        receivedIntent.removeExtra("ownerUid");

        // Older academic reminder intents may not include ownerUid, but they
        // must still have a history record belonging to the current student.
        if (!AssignmentStore.isCurrent(this.ownerUid) || !ownedHistory
                || (ownerUid != null && !AssignmentStore.isCurrent(ownerUid))) {
            Toast.makeText(this, "Notification is no longer available", Toast.LENGTH_SHORT).show();
            return;
        }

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
        SharedPreferences preferences = AssignmentStore.preferences(this);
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
