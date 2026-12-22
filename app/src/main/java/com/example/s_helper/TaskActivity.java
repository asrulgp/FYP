package com.example.s_helper;

import android.os.Bundle;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.View;
import android.widget.Button;
import android.widget.TextView;
import android.widget.ListView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;

public class TaskActivity extends AppCompatActivity {

    Button btnAddAssignment, btnBack;

    Button btnAll, btnOverdue;
    Button btnInProgress, btnCompleted;

    TextView tvTotalTasks, tvCompletedTasks;
    TextView tvInProgressTasks, tvTaskHeading;
    TextView tvNoAssignments, tvOverdueTasks;
    ListView lvAssignments;

    SharedPreferences preferences;
    private String ownerUid;
    private final java.util.Set<String> pendingStatus = new java.util.HashSet<>();
    private final SharedPreferences.OnSharedPreferenceChangeListener assignmentListener =
            (prefs, key) -> {
                if (AssignmentStore.KEY.equals(key) || AssignmentStore.SYNC_STATUS.equals(key)) {
                    if (AssignmentStore.isCurrent(ownerUid)) refreshAssignments();
                }
            };

    ArrayList<AssignmentClass> allAssignments =
            new ArrayList<>();

    String selectedFilter = "All";

    Button[] filterButtons;

    String[] filters = {
            "All",
            "Completed",
            "In Progress",
            "Overdue"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(
                getWindow(), false);

        setContentView(R.layout.activity_task);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main), (v, insets) -> {

                    Insets systemBars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(
                            systemBars.left,
                            systemBars.top,
                            systemBars.right,
                            systemBars.bottom
                    );

                    return insets;
                });

        // Connect XML components

        btnAddAssignment =
                findViewById(R.id.btnAddAssignment);

        btnBack =
                findViewById(R.id.btnBack);

        btnAll =
                findViewById(R.id.btnAll);

        btnOverdue =
                findViewById(R.id.btnOverdue);

        btnInProgress =
                findViewById(R.id.btnInProgress);

        btnCompleted =
                findViewById(R.id.btnCompleted);

        tvTotalTasks =
                findViewById(R.id.tvTotalTasks);

        tvCompletedTasks =
                findViewById(R.id.tvCompletedTasks);

        tvInProgressTasks =
                findViewById(R.id.tvInProgressTasks);

        tvOverdueTasks =
                findViewById(R.id.tvOverdueTasks);

        tvTaskHeading =
                findViewById(R.id.tvTaskHeading);

        tvNoAssignments =
                findViewById(R.id.tvNoAssignments);

        lvAssignments =
                findViewById(R.id.lvAssignments);

        // Connect local assignment storage

        ownerUid = AssignmentStore.uid();
        if (ownerUid == null) {
            Toast.makeText(this, "Please log in again", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        AssignmentStore.start(this);
        preferences = AssignmentStore.preferences(this);

        // Add assignment button

        btnAddAssignment.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        Intent intent = new Intent(
                                TaskActivity.this,
                                AssignmentActivity.class);

                        startActivity(intent);
                    }
                });

        // Back to Home

        btnBack.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        finish();
                    }
                });

        // Connect filter buttons

        filterButtons = new Button[]{
                btnAll,
                btnCompleted,
                btnInProgress,
                btnOverdue
        };

        for (int i = 0; i < filterButtons.length; i++) {

            final int filterIndex = i;

            filterButtons[i].setOnClickListener(
                    new View.OnClickListener() {

                        @Override
                        public void onClick(View v) {

                            selectedFilter =
                                    filters[filterIndex];

                            displayAssignments();
                        }
                    });
        }
    }


    // Refresh assignments when returning to Tasks

    @Override
    protected void onResume() {

        super.onResume();
        if (!AssignmentStore.isCurrent(ownerUid) || preferences == null) {
            finish();
            return;
        }
        AssignmentStore.start(this);
        preferences.registerOnSharedPreferenceChangeListener(assignmentListener);
        refreshAssignments();
    }

    @Override
    protected void onPause() {
        if (preferences != null) preferences.unregisterOnSharedPreferenceChangeListener(assignmentListener);
        super.onPause();
    }

    private void refreshAssignments() {
        loadAssignments();
        updateSummary();
        displayAssignments();
    }


    // Retrieve saved assignments

    private void loadAssignments() {

        allAssignments.clear();

        String savedAssignments =
                preferences.getString(
                        "assignments", "[]");

        try {

            JSONArray assignmentList =
                    new JSONArray(savedAssignments);
            for (int i = 0;
                 i < assignmentList.length();
                 i++) {

                JSONObject object =
                        assignmentList.getJSONObject(i);

                AssignmentClass assignment =
                        new AssignmentClass(

                                object.optString("id"),

                                object.optString("subject"),

                                object.optString("courseCode"),

                                object.optString("type"),

                                object.optString("title"),

                                object.optString("dueDate"),

                                object.optString("dueTime"),

                                object.optLong("deadlineMillis"),

                                object.optString("notes"),

                                object.optBoolean("reminder"),

                                object.optString(
                                        "status", "In Progress")
                        );

                allAssignments.add(assignment);
            }

            // Sort assignments by nearest deadline

            Collections.sort(
                    allAssignments,

                    new Comparator<AssignmentClass>() {

                        @Override
                        public int compare(
                                AssignmentClass first,
                                AssignmentClass second) {

                            return Long.compare(
                                    first.deadlineMillis,
                                    second.deadlineMillis);
                        }
                    });

        } catch (JSONException e) {

            allAssignments.clear();

            Toast.makeText(
                    this,
                    "Unable to retrieve assignments",
                    Toast.LENGTH_SHORT).show();
        }
    }


    // Calculate actual assignment summary


// Calculate actual assignment summary

    private void updateSummary() {

        int total = allAssignments.size();

        int completed = 0;
        int inProgress = 0;
        int overdue = 0;

        long currentTime = System.currentTimeMillis();

        for (AssignmentClass assignment : allAssignments) {

            if ("Completed".equals(assignment.status)) {

                completed++;

            } else if (assignment.deadlineMillis <= currentTime) {

                overdue++;

            } else {

                inProgress++;
            }
        }

        tvTotalTasks.setText(String.valueOf(total));

        tvCompletedTasks.setText(String.valueOf(completed));

        tvInProgressTasks.setText(String.valueOf(inProgress));

        tvOverdueTasks.setText(String.valueOf(overdue));
    }



    // Display assignments according to selected filter

    private void displayAssignments() {

        ArrayList<AssignmentClass> filteredAssignments =
                new ArrayList<>();

        long currentTime = System.currentTimeMillis();

        for (AssignmentClass assignment : allAssignments) {

            boolean completed =
                    "Completed".equals(assignment.status);

            boolean overdue =
                    !completed &&
                            assignment.deadlineMillis <= currentTime;

            boolean inProgress =
                    !completed && !overdue;

            if (selectedFilter.equals("All")) {

                filteredAssignments.add(assignment);

            } else if (selectedFilter.equals("Completed")
                    && completed) {

                filteredAssignments.add(assignment);

            } else if (selectedFilter.equals("In Progress")
                    && inProgress) {

                filteredAssignments.add(assignment);

            } else if (selectedFilter.equals("Overdue")
                    && overdue) {

                filteredAssignments.add(assignment);
            }
        }

        // Update list heading

        tvTaskHeading.setText(
                selectedFilter
                        + " Assignments ("
                        + filteredAssignments.size()
                        + ")" + (AssignmentStore.SYNCED.equals(AssignmentStore.syncStatus(this))
                        ? "" : " · Cached"));

        // Update selected filter button colour

        updateFilterColours();

        // Display empty message

        if (filteredAssignments.isEmpty()) {

            lvAssignments.setVisibility(View.GONE);

            tvNoAssignments.setVisibility(View.VISIBLE);

            if (allAssignments.isEmpty()) {

                String state = AssignmentStore.syncStatus(this);
                if (AssignmentStore.ERROR.equals(state)) {
                    tvNoAssignments.setText("Unable to sync assignments. Check your connection and reopen Tasks.");
                } else if (!AssignmentStore.hasSnapshot(this)) {
                    tvNoAssignments.setText("Waiting for Firebase. Connect to the internet to load assignments.");
                } else {
                    tvNoAssignments.setText("No assignments yet.\nAdd your first assignment.");
                }

            } else {

                tvNoAssignments.setText(
                        "No " + selectedFilter.toLowerCase()
                                + " assignments.");
            }

            return;
        }

        // Display assignment list

        lvAssignments.setVisibility(View.VISIBLE);

        tvNoAssignments.setVisibility(View.GONE);

        AssignmentAdapter adapter =
                new AssignmentAdapter(

                        TaskActivity.this,

                        filteredAssignments,

                        new AssignmentAdapter
                                .OnAssignmentListener() {

                            // Edit assignment

                            @Override
                            public void onEditClick(
                                    AssignmentClass assignment) {

                                showAssignmentDetails(
                                        assignment);
                            }

                            // Update assignment status

                            @Override
                            public void onStatusChanged(
                                    AssignmentClass assignment,
                                    String newStatus) {

                                saveAssignmentStatus(assignment, newStatus);
                            }
                        });

        adapter.setPendingIds(pendingStatus);
        lvAssignments.setAdapter(adapter);
    }


    // Update filter button colours

    private void updateFilterColours() {

        for (int i = 0;
             i < filterButtons.length;
             i++) {

            if (filters[i].equals(selectedFilter)) {

                filterButtons[i].setBackgroundTintList(
                        ColorStateList.valueOf(
                                Color.parseColor("#0866DC")));

                filterButtons[i].setTextColor(
                        Color.WHITE);

            } else {

                filterButtons[i].setBackgroundTintList(
                        ColorStateList.valueOf(
                                Color.WHITE));

                filterButtons[i].setTextColor(
                        Color.parseColor("#0866DC"));
            }
        }
    }


    // Save assignment progress status

    private void saveAssignmentStatus(AssignmentClass assignment, String newStatus) {
        if (!AssignmentStore.isCurrent(ownerUid) || !pendingStatus.add(assignment.id)) return;
        AssignmentStore.updateStatus(ownerUid, assignment.id, newStatus)
                .addOnCompleteListener(task -> {
                    pendingStatus.remove(assignment.id);
                    if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) return;
                    if (task.isSuccessful()) {
                        Toast.makeText(this, "Status synced", Toast.LENGTH_SHORT).show();
                    } else {
                        android.util.Log.e("TaskActivity", "Status sync failed", task.getException());
                        Toast.makeText(this, "Unable to sync status. Check your internet connection.",
                                Toast.LENGTH_LONG).show();
                    }
                    refreshAssignments();
                });
    }


    // Open existing assignment for editing

    private void showAssignmentDetails(
            AssignmentClass assignment) {

        Intent intent = new Intent(
                TaskActivity.this,
                AssignmentActivity.class);

        intent.putExtra(
                "assignmentId", assignment.id);

        startActivity(intent);
    }
}
