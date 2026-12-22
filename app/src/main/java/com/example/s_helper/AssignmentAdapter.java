package com.example.s_helper;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.Spinner;
import android.widget.TextView;

import java.util.ArrayList;

public class AssignmentAdapter
        extends ArrayAdapter<AssignmentClass> {

    Context context;

    OnAssignmentListener listener;
    private java.util.Set<String> pendingIds = java.util.Collections.emptySet();

    public void setPendingIds(java.util.Set<String> ids) {
        pendingIds = ids;
    }

    String[] statuses = {
            "In Progress",
            "Completed"
    };

    // Interface for editing and updating assignments

    public interface OnAssignmentListener {

        void onEditClick(AssignmentClass assignment);

        void onStatusChanged(
                AssignmentClass assignment,
                String newStatus);
    }

    // Constructor

    public AssignmentAdapter(
            Context context,
            ArrayList<AssignmentClass> assignmentList,
            OnAssignmentListener listener) {

        super(context, 0, assignmentList);

        this.context = context;
        this.listener = listener;
    }

    @Override
    public View getView(
            int position,
            View convertView,
            ViewGroup parent) {

        // Load assignment card layout

        if (convertView == null) {

            convertView = LayoutInflater.from(context)
                    .inflate(
                            R.layout.item_assignment,
                            parent,
                            false);
        }

        AssignmentClass assignment = getItem(position);

        // Connect XML components

        View viewIndicator =
                convertView.findViewById(
                        R.id.viewAssignmentIndicator);

        TextView tvTitle =
                convertView.findViewById(
                        R.id.tvAssignmentTitle);

        TextView tvSubject =
                convertView.findViewById(
                        R.id.tvAssignmentSubject);

        TextView tvCourseCode =
                convertView.findViewById(
                        R.id.tvAssignmentCourseCode);

        TextView tvType =
                convertView.findViewById(
                        R.id.tvAssignmentType);

        TextView tvDeadline =
                convertView.findViewById(
                        R.id.tvAssignmentDeadline);

        TextView tvRemainingTime =
                convertView.findViewById(
                        R.id.tvRemainingTime);

        TextView tvNotes =
                convertView.findViewById(
                        R.id.tvAssignmentNotes);

        TextView tvReminder =
                convertView.findViewById(
                        R.id.tvAssignmentReminder);

        ImageButton btnEdit =
                convertView.findViewById(
                        R.id.btnEditAssignment);

        Spinner spinnerStatus =
                convertView.findViewById(
                        R.id.spinnerTaskStatus);

        if (assignment == null) {

            return convertView;
        }

        // Display assignment information

        tvTitle.setText(assignment.title);

        tvSubject.setText(assignment.subject);

        tvCourseCode.setText(assignment.courseCode);

        tvType.setText(assignment.type);

        tvDeadline.setText(
                assignment.dueDate + " | "
                        + assignment.dueTime);

        // Display notes only when available

        if (assignment.notes == null
                || assignment.notes.trim().isEmpty()) {

            tvNotes.setVisibility(View.GONE);

        } else {

            tvNotes.setVisibility(View.VISIBLE);

            tvNotes.setText(
                    "Notes: " + assignment.notes);
        }

        // Display reminder preference

        if (assignment.reminder) {

            tvReminder.setText("Reminder requested");

        } else {

            tvReminder.setText("Reminder disabled");
        }

        // Set colour according to status

        updateStatusColour(
                assignment,
                viewIndicator,
                tvRemainingTime);

        // Edit assignment button

        btnEdit.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        if (listener != null) {

                            listener.onEditClick(
                                    assignment);
                        }
                    }
                });

        // Remove previous listener before reusing card

        spinnerStatus.setOnItemSelectedListener(null);

        // Load status dropdown

        ArrayAdapter<String> statusAdapter =
                new ArrayAdapter<>(
                        context,
                        android.R.layout.simple_spinner_item,
                        statuses);

        statusAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerStatus.setAdapter(statusAdapter);

        // Display current assignment status

        int selectedPosition = 0;

        for (int i = 0; i < statuses.length; i++) {

            if (statuses[i].equals(assignment.status)) {

                selectedPosition = i;

                break;
            }
        }

        spinnerStatus.setSelection(selectedPosition);
        spinnerStatus.setEnabled(!pendingIds.contains(assignment.id));

        // Detect status changes

        spinnerStatus.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        String newStatus =
                                statuses[position];

                        // Ignore unchanged status

                        if (newStatus.equals(
                                assignment.status)) {

                            return;
                        }

                        if (pendingIds.contains(assignment.id)) return;
                        spinnerStatus.setEnabled(false);

                        if (listener != null) {

                            listener.onStatusChanged(
                                    assignment,
                                    newStatus);
                        }
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                });

        return convertView;
    }


    // Update assignment status colour

    private void updateStatusColour(
            AssignmentClass assignment,
            View indicator,
            TextView tvRemainingTime) {

        long currentTime =
                System.currentTimeMillis();

        long remainingTime =
                assignment.deadlineMillis - currentTime;

        int colour;

        // Completed assignment

        if ("Completed".equals(assignment.status)) {

            colour = Color.parseColor("#26965D");

            tvRemainingTime.setText(
                    "Assignment completed");

            // Overdue assignment

        } else if (remainingTime <= 0) {

            colour = Color.parseColor("#D32F2F");

            tvRemainingTime.setText(
                    "Overdue");

            // Assignment in progress

        } else if ("In Progress".equals(
                assignment.status)) {

            colour = Color.parseColor("#0866DC");

            tvRemainingTime.setText(
                    getRemainingTime(remainingTime));

            // Pending assignment

        } else {

            colour = Color.parseColor("#0866DC");

            tvRemainingTime.setText(
                    getRemainingTime(remainingTime));
        }

        indicator.setBackgroundColor(colour);

        tvRemainingTime.setTextColor(colour);
    }


    // Calculate remaining submission time

    private String getRemainingTime(long milliseconds) {

        long totalMinutes =
                milliseconds / (1000 * 60);

        long days =
                totalMinutes / (60 * 24);

        long hours =
                (totalMinutes / 60) % 24;

        long minutes =
                totalMinutes % 60;

        if (days > 0) {

            return days + "d "
                    + hours + "h remaining";

        } else if (hours > 0) {

            return hours + "h "
                    + minutes + "m remaining";

        } else if (minutes > 0) {

            return minutes + " minutes remaining";

        } else {

            return "Less than 1 minute remaining";
        }
    }
}
