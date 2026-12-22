package com.example.s_helper;

import android.os.Bundle;
import android.os.Build;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.util.Log;
import androidx.core.app.NotificationCompat;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ListView;
import android.widget.AdapterView;
import android.widget.LinearLayout;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.TimeZone;
import java.util.Locale;

public class HomeActivity extends AppCompatActivity {

    // Bottom navigation

    TextView navHome, navTimetable, navTasks;
    TextView navCalendar, navProfile;

    // Student information

    TextView tvGreeting, tvStudentName;
    TextView tvTodayDate;

    // Assignment summary

    TextView tvTotal, tvCompleted;
    TextView tvInProgress, tvOverdue;

    // Assignment reminder

    LinearLayout layoutUrgentAssignment;

    TextView tvUrgentStatus;
    TextView tvUrgentTitle;
    TextView tvUrgentSubject;
    TextView tvUrgentDeadline;

    String urgentAssignmentId = null;

    // Buttons

    Button btnViewAssignment, btnAddAssignment;

    ImageButton btnNotification;
    private TextView tvNotificationBadge;
    private SharedPreferences notificationPreferences;
    private String homeOwnerUid;
    private SharedPreferences assignmentPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener assignmentListener =
            (prefs, key) -> {
                if (AssignmentStore.KEY.equals(key) || AssignmentStore.SYNC_STATUS.equals(key)) {
                    if (!AssignmentStore.isCurrent(homeOwnerUid)) return;
                    updateAssignmentDashboard();
                    if (AssignmentStore.SYNCED.equals(AssignmentStore.syncStatus(this))) checkOverdueAssignments();
                }
            };
    private final SharedPreferences.OnSharedPreferenceChangeListener notificationListener =
            (preferences, key) -> {
                if (NotificationStore.KEY.equals(key) && AssignmentStore.isCurrent(homeOwnerUid))
                    updateNotificationBadge();
            };

    ListView lvTodayClasses;

    private HomeLiveTimetable homeLiveTimetable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(
                getWindow(), false);

        setContentView(R.layout.activity_home);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main), (v, insets) -> {

                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom);

                    return insets;
                });

        // Connect bottom navigation

        navHome = findViewById(R.id.navHome);

        navTimetable = findViewById(R.id.navTimetable);

        navTasks = findViewById(R.id.navTasks);

        navCalendar = findViewById(R.id.navCalendar);

        navProfile = findViewById(R.id.navProfile);

        // Connect student information

        tvGreeting = findViewById(R.id.tvGreeting);

        tvStudentName = findViewById(R.id.tvStudentName);

        tvTodayDate = findViewById(R.id.tvTodayDate);

        // Connect assignment summary

        tvTotal = findViewById(R.id.tvTotal);

        tvCompleted = findViewById(R.id.tvCompleted);

        tvInProgress = findViewById(R.id.tvInProgress);

        tvOverdue = findViewById(R.id.tvOverdue);

        // Connect assignment reminder

        layoutUrgentAssignment =
                findViewById(R.id.layoutUrgentAssignment);

        tvUrgentStatus =
                findViewById(R.id.tvUrgentStatus);

        tvUrgentTitle =
                findViewById(R.id.tvUrgentTitle);

        tvUrgentSubject =
                findViewById(R.id.tvUrgentSubject);

        tvUrgentDeadline =
                findViewById(R.id.tvUrgentDeadline);

        // Connect buttons

        btnViewAssignment =
                findViewById(R.id.btnViewAssignment);

        btnAddAssignment =
                findViewById(R.id.btnAddAssignment);

        btnNotification =
                findViewById(R.id.btnNotification);
        // Optional lookup keeps compatibility with older activity_home layouts.
        int badgeId = getResources().getIdentifier("tvNotificationBadge", "id", getPackageName());
        if (badgeId != 0) tvNotificationBadge = findViewById(badgeId);
        // Account-specific preferences are connected in onResume().

        // Connect timetable ListView

        lvTodayClasses =
                findViewById(R.id.lvTodayClasses);

        // Home navigation

        navHome.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        refreshHome();
                    }
                });

        // Open Timetable page

        navTimetable.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        Intent intent = new Intent(
                                HomeActivity.this,
                                TimetableActivity.class);

                        startActivity(intent);
                    }
                });

        // Open Add Assignment page

        btnAddAssignment.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        Intent intent = new Intent(
                                HomeActivity.this,
                                AssignmentActivity.class);

                        startActivity(intent);
                    }
                });

        // Open TaskActivity

        navTasks.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        Intent intent = new Intent(
                                HomeActivity.this,
                                TaskActivity.class);

                        startActivity(intent);
                    }
                });

        // Calendar navigation

        navCalendar.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        startActivity(new Intent(HomeActivity.this, AcademicCalendarActivity.class));
                    }
                });

        // Profile navigation

        navProfile.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        openProfile();
                    }
                });

        // View urgent assignment

        btnViewAssignment.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        if (urgentAssignmentId != null) {

                            Intent intent = new Intent(
                                    HomeActivity.this,
                                    AssignmentActivity.class);

                            intent.putExtra(
                                    "assignmentId",
                                    urgentAssignmentId);

                            startActivity(intent);
                        }
                    }
                });

        // Notification button

        btnNotification.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        startActivity(new Intent(HomeActivity.this, NotificationActivity.class));
                    }
                });

        // Open full timetable when a class is selected

        lvTodayClasses.setOnItemClickListener(
                new AdapterView.OnItemClickListener() {

                    @Override
                    public void onItemClick(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        Intent intent = new Intent(
                                HomeActivity.this,
                                TimetableActivity.class);

                        startActivity(intent);
                    }
                });
    }


    // Automatically refresh Home Dashboard

    @Override
    protected void onResume() {

        super.onResume();

        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            returnToLogin();
            return;
        }

        homeOwnerUid = AssignmentStore.uid();
        NotificationStore.start(this);
        AssignmentStore.start(this);
        AcademicCalendarStore.start(this);
        assignmentPreferences = AssignmentStore.preferences(this);
        assignmentPreferences.registerOnSharedPreferenceChangeListener(assignmentListener);
        notificationPreferences = NotificationStore.preferences(this);
        notificationPreferences.registerOnSharedPreferenceChangeListener(notificationListener);
        refreshHome();
        checkOverdueAssignments();
        ReminderScheduler.scheduleAllReminders(this);
        updateNotificationBadge();
    }


    // Refresh all Home information

    private void refreshHome() {

        updateGreeting();
        loadStudentName();

        displayTodayTimetable();

        updateAssignmentDashboard();
        updateNotificationBadge();
    }


    // Update greeting according to current time

    private void updateGreeting() {

        Calendar calendar = Calendar.getInstance(
                TimeZone.getTimeZone("Asia/Kuala_Lumpur"));

        int hour = calendar.get(Calendar.HOUR_OF_DAY);

        if (hour < 12) {

            tvGreeting.setText("Good morning,");

        } else if (hour < 18) {

            tvGreeting.setText("Good afternoon,");

        } else {

            tvGreeting.setText("Good evening,");
        }
    }


    // Retrieve today's timetable

    private void displayTodayTimetable() {
        if (homeLiveTimetable == null) {
            homeLiveTimetable = new HomeLiveTimetable(
                    this, lvTodayClasses, tvTodayDate);
        }
        homeLiveTimetable.start();
    }


    // Retrieve actual assignment data

    private void updateAssignmentDashboard() {

        SharedPreferences preferences = AssignmentStore.preferences(this);
        if (!AssignmentStore.hasSnapshot(this)) {
            tvTotal.setText("—");
            tvCompleted.setText("—");
            tvInProgress.setText("—");
            tvOverdue.setText("—");
            urgentAssignmentId = null;
            tvUrgentStatus.setText("Assignment Reminder");
            tvUrgentTitle.setText(AssignmentStore.ERROR.equals(AssignmentStore.syncStatus(this))
                    ? "Unable to sync assignments" : "Loading assignments...");
            tvUrgentSubject.setVisibility(View.GONE);
            tvUrgentDeadline.setVisibility(View.GONE);
            btnViewAssignment.setVisibility(View.GONE);
            return;
        }

        String savedAssignments =
                preferences.getString(
                        "assignments", "[]");

        int total = 0;
        int completed = 0;
        int inProgress = 0;
        int overdue = 0;

        long currentTime =
                System.currentTimeMillis();

        JSONObject urgentAssignment = null;

        long earliestDeadline = Long.MAX_VALUE;

        try {

            JSONArray assignmentList =
                    new JSONArray(savedAssignments);

            total = assignmentList.length();

            for (int i = 0;
                 i < assignmentList.length();
                 i++) {

                JSONObject assignment =
                        assignmentList.getJSONObject(i);

                String status =
                        assignment.optString(
                                "status", "In Progress");

                long deadline =
                        assignment.optLong("deadlineMillis");

                // Completed assignments

                if ("Completed".equals(status)) {

                    completed++;

                } else {

                    // Overdue assignments

                    if (deadline <= currentTime) {

                        overdue++;

                    } else {

                        // Unfinished assignments

                        inProgress++;
                    }

                    // Find earliest unfinished assignment

                    if (deadline < earliestDeadline) {

                        earliestDeadline = deadline;

                        urgentAssignment = assignment;
                    }
                }
            }

            // Display actual summary numbers

            tvTotal.setText(
                    String.valueOf(total));

            tvCompleted.setText(
                    String.valueOf(completed));

            tvInProgress.setText(
                    String.valueOf(inProgress));

            tvOverdue.setText(
                    String.valueOf(overdue));

            // Display urgent assignment card

            displayUrgentAssignment(
                    urgentAssignment, total);

        } catch (JSONException e) {

            tvTotal.setText("-");
            tvCompleted.setText("-");
            tvInProgress.setText("-");
            tvOverdue.setText("-");

            urgentAssignmentId = null;

            layoutUrgentAssignment.setBackgroundColor(
                    Color.parseColor("#FFE5E5"));

            tvUrgentStatus.setText("Assignment Reminder");

            tvUrgentStatus.setTextColor(
                    Color.parseColor("#D32F2F"));

            tvUrgentTitle.setText(
                    "Unable to load assignments");

            tvUrgentSubject.setVisibility(View.GONE);

            tvUrgentDeadline.setVisibility(View.GONE);

            btnViewAssignment.setVisibility(View.GONE);

            Toast.makeText(
                    this,
                    "Unable to retrieve assignments",
                    Toast.LENGTH_SHORT).show();
        }
    }


    // Display the earliest unfinished assignment

    private void displayUrgentAssignment(
            JSONObject assignment,
            int totalAssignments) {

        // No unfinished assignments

        if (assignment == null) {

            urgentAssignmentId = null;

            layoutUrgentAssignment.setBackgroundColor(
                    Color.parseColor("#E7F6EC"));

            tvUrgentStatus.setTextColor(
                    Color.parseColor("#26965D"));

            tvUrgentStatus.setText(
                    "Assignment Reminder");

            if (totalAssignments == 0) {

                tvUrgentTitle.setText(
                        "No assignments yet");

            } else {

                tvUrgentTitle.setText(
                        "All assignments completed!");
            }

            tvUrgentSubject.setVisibility(View.GONE);

            tvUrgentDeadline.setVisibility(View.GONE);

            btnViewAssignment.setVisibility(View.GONE);

            return;
        }

        // Retrieve assignment information

        urgentAssignmentId =
                assignment.optString("id");

        String title =
                assignment.optString("title");

        String subject =
                assignment.optString("subject");

        String dueDate =
                assignment.optString("dueDate");

        String dueTime =
                assignment.optString("dueTime");

        long deadline =
                assignment.optLong("deadlineMillis");

        long currentTime =
                System.currentTimeMillis();

        String reminderStatus;

        int backgroundColour;

        int textColour;

        // Overdue assignment

        if (deadline <= currentTime) {

            reminderStatus = "Overdue Assignment";

            backgroundColour =
                    Color.parseColor("#FFE5E5");

            textColour =
                    Color.parseColor("#D32F2F");

        } else {

            // Compare calendar dates

            Calendar today = Calendar.getInstance(
                    TimeZone.getTimeZone(
                            "Asia/Kuala_Lumpur"));

            Calendar tomorrow =
                    (Calendar) today.clone();

            tomorrow.add(Calendar.DAY_OF_YEAR, 1);

            Calendar assignmentDate =
                    Calendar.getInstance(
                            TimeZone.getTimeZone(
                                    "Asia/Kuala_Lumpur"));

            assignmentDate.setTimeInMillis(deadline);

            if (isSameDay(today, assignmentDate)) {

                reminderStatus = "Due Today";

                backgroundColour =
                        Color.parseColor("#FFE5E5");

                textColour =
                        Color.parseColor("#D32F2F");

            } else if (isSameDay(
                    tomorrow, assignmentDate)) {

                reminderStatus = "Due Tomorrow";

                backgroundColour =
                        Color.parseColor("#FFF0D9");

                textColour =
                        Color.parseColor("#D89024");

            } else {

                reminderStatus = "Next Assignment";

                backgroundColour =
                        Color.parseColor("#E0EDFF");

                textColour =
                        Color.parseColor("#0866DC");
            }
        }

        // Update assignment reminder card

        layoutUrgentAssignment.setBackgroundColor(
                backgroundColour);

        tvUrgentStatus.setText(reminderStatus);

        tvUrgentStatus.setTextColor(textColour);

        tvUrgentTitle.setText(title);

        tvUrgentSubject.setText(subject);

        tvUrgentDeadline.setText(
                "Due: " + dueDate + ", " + dueTime);

        tvUrgentDeadline.setTextColor(textColour);

        tvUrgentSubject.setVisibility(View.VISIBLE);

        tvUrgentDeadline.setVisibility(View.VISIBLE);

        btnViewAssignment.setVisibility(View.VISIBLE);
    }


    // Check whether two dates are on the same day

    private boolean isSameDay(
            Calendar first,
            Calendar second) {

        return first.get(Calendar.YEAR)
                == second.get(Calendar.YEAR)

                && first.get(Calendar.DAY_OF_YEAR)
                == second.get(Calendar.DAY_OF_YEAR);
    }


    @Override
    protected void onPause() {
        super.onPause();
        if (assignmentPreferences != null) {
            assignmentPreferences.unregisterOnSharedPreferenceChangeListener(assignmentListener);
        }
        if (notificationPreferences != null) {
            notificationPreferences.unregisterOnSharedPreferenceChangeListener(notificationListener);
        }

        if (homeLiveTimetable != null) {
            homeLiveTimetable.stop();
        }
    }

    private void updateNotificationBadge() {
        if (tvNotificationBadge == null) return;
        int count = NotificationStore.getUnreadCount(this);
        tvNotificationBadge.setText(count > 99 ? "99+" : String.valueOf(count));
        tvNotificationBadge.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
    }

    private void openProfile() {
        startActivity(new Intent(this, ProfileActivity.class));
    }

    // Retrieve the name of the student currently signed in.
    private void loadStudentName() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();

        if (user == null) {
            returnToLogin();
            return;
        }

        String uid = user.getUid();
        tvStudentName.setText("Student");

        FirebaseFirestore.getInstance().collection("users")
                .document(uid)
                .get()
                .addOnSuccessListener(this, document -> {
                    FirebaseUser current = FirebaseAuth.getInstance().getCurrentUser();
                    if (current == null || !uid.equals(current.getUid())) return;

                    String name = document.getString("fullName");
                    if (name != null && !name.trim().isEmpty()) {
                        tvStudentName.setText(name);
                    }
                })
                .addOnFailureListener(this, e ->
                        Log.e("HomeActivity", "Unable to load student name", e));
    }

    private void returnToLogin() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    // Reconstructed aggregate overdue alert, using the existing notification history.
    private void checkOverdueAssignments() {
        final String owner = homeOwnerUid;
        if (!AssignmentStore.isCurrent(owner)
                || !AssignmentStore.SYNCED.equals(AssignmentStore.syncStatus(this))) return;
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        int count = 0;
        ArrayList<String> keys = new ArrayList<>();
        try {
            JSONArray list = new JSONArray(AssignmentStore.preferences(this)
                    .getString("assignments", "[]"));
            long now = System.currentTimeMillis();
            for (int i = 0; i < list.length(); i++) {
                JSONObject item = list.optJSONObject(i);
                if (item == null || "Completed".equalsIgnoreCase(item.optString("status"))) continue;
                long due = item.optLong("deadlineMillis", 0);
                if (due > 0 && due <= now) {
                    count++;
                    keys.add(item.optString("id") + ":" + due);
                }
            }
        } catch (JSONException e) {
            Log.e("HomeActivity", "Unable to check overdue assignments", e);
            return;
        }
        SharedPreferences state = AssignmentStore.userPreferences(this, "HomeOverdueStateV2");
        if (count == 0) {
            if (manager != null) manager.cancel(1002);
            state.edit().remove("signature").apply();
            return;
        }
        java.util.Collections.sort(keys);
        String signature = android.text.TextUtils.join("|", keys);
        if (signature.equals(state.getString("signature", ""))) return;
        String title = "Overdue Assignment";
        String message = count == 1 ? "You have 1 overdue assignment."
                : "You have " + count + " overdue assignments.";
        String historyId = NotificationStore.saveEvent(this, owner, "overdue|" + signature,
                title, message, "", true, System.currentTimeMillis());
        if (historyId == null || !AssignmentStore.isCurrent(owner)) return;
        state.edit().putString("signature", signature).apply();
        if (manager == null) return;
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) return;
        String channelId = "shelper_overdue_assignments";
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(new NotificationChannel(channelId,
                    "Overdue assignments", NotificationManager.IMPORTANCE_DEFAULT));
        }
        Intent open = new Intent(this, NotificationActivity.class);
        open.setData(Uri.parse("shelper://overdue/" + Uri.encode(historyId)));
        open.putExtra("fromSystemNotification", true);
        open.putExtra("ownerUid", owner);
        open.putExtra("notificationHistoryId", historyId);
        open.putExtra("assignmentId", "");
        open.putExtra("overdue", true);
        open.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent click = PendingIntent.getActivity(this, 1002, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        manager.notify(1002, new NotificationCompat.Builder(this, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(message)
                .setContentIntent(click)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build());
    }
}
