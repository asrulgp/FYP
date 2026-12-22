package com.example.s_helper;

import android.content.Context;
import android.content.DialogInterface;
import android.app.Activity;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Locale;

public class CGPATargetPlanner {

    // Interface for applying the calculated GPA goal

    public interface OnGoalSelected {

        void onGoalSelected(double requiredGPA);
    }

    // Convert dp to pixels

    private static int dp(Context context, int value) {

        return (int) (
                value * context.getResources()
                        .getDisplayMetrics().density + 0.5f);
    }

    // Show CGPA target calculator

    public static void showPlanner(
            Context context,
            int selectedSemester,
            ArrayList<JSONObject> savedTargets,
            OnGoalSelected listener) {

        // Retrieve actual academic results

        AcademicDataStore.start(context, AcademicDataStore.Kind.ESTIMATE);
        final String ownerUid = AssignmentStore.uid();
        if (ownerUid == null) return;
        TargetStore.start(context);
        if (!TargetStore.ready(context)) {
            Toast.makeText(context, "Wait for the planner to sync.", Toast.LENGTH_LONG).show();
            return;
        }
        final String goalRevision = TargetStore.revision(context, selectedSemester);
        if (!AcademicDataStore.hasSnapshot(context, AcademicDataStore.Kind.ESTIMATE)
                && selectedSemester > 1) {
            Toast.makeText(context, "Waiting for academic results to sync. Try again shortly.", Toast.LENGTH_LONG).show();
            return;
        }
        JSONArray results;
        try {
            results = AcademicDataStore.allSubjects(context, AcademicDataStore.Kind.ESTIMATE);
        } catch (JSONException e) {

            Toast.makeText(
                    context,
                    "Unable to retrieve academic results",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        int previousCredits = 0;

        double previousCreditPoints = 0.0;

        boolean[] semesterAvailable =
                new boolean[7];

        // Calculate results from previous semesters

        for (int i = 0; i < results.length(); i++) {

            JSONObject subject =
                    results.optJSONObject(i);

            if (subject == null) {

                continue;
            }

            int semester =
                    subject.optInt("semester");

            int credits =
                    subject.optInt("creditHours");

            double gradePoint =
                    subject.optDouble("gradePoint", -1);

            // Only include previous semesters

            if (semester < 1
                    || semester >= selectedSemester) {

                continue;
            }

            // Validate academic information

            if (credits <= 0
                    || Double.isNaN(gradePoint)
                    || Double.isInfinite(gradePoint)
                    || gradePoint < 0
                    || gradePoint > 4.00) {

                Toast.makeText(
                        context,
                        "Check your previous academic results",
                        Toast.LENGTH_LONG).show();

                return;
            }

            previousCredits += credits;

            previousCreditPoints +=
                    credits * gradePoint;

            semesterAvailable[semester] = true;
        }

        // Check for missing previous semesters

        StringBuilder missingSemesters =
                new StringBuilder();

        for (int semester = 1;
             semester < selectedSemester;
             semester++) {

            if (!semesterAvailable[semester]) {

                missingSemesters.append(
                        "Semester " + semester + "\n");
            }
        }

        if (missingSemesters.length() > 0) {

            new AlertDialog.Builder(context)

                    .setTitle("Missing Academic Results")

                    .setMessage(
                            "Please add your previous semester "
                                    + "results in the GPA & CGPA "
                                    + "Calculator first.\n\n"
                                    + missingSemesters
                                    + "\nThe CGPA projection "
                                    + "requires complete previous "
                                    + "academic results.")

                    .setPositiveButton("OK", null)

                    .show();

            return;
        }

        // Calculate previous CGPA

        double previousCGPA = 0.0;

        if (previousCredits > 0) {

            previousCGPA =
                    previousCreditPoints / previousCredits;
        }

        // Retrieve current saved target credits

        int savedTargetCredits = 0;

        for (JSONObject target : savedTargets) {

            if (target.optInt("semester")
                    == selectedSemester) {

                savedTargetCredits +=
                        target.optInt("creditHours");
            }
        }

        // Preserve values for calculation

        final int completedCredits =
                previousCredits;

        final double completedCreditPoints =
                previousCreditPoints;

        final double completedCGPA =
                previousCGPA;

        // Retrieve previously saved CGPA goal

        double savedCGPAGoal = TargetStore.cgpaGoal(context, selectedSemester, 350) / 100.0;

        // Create dialog layout

        LinearLayout layout =
                new LinearLayout(context);

        layout.setOrientation(
                LinearLayout.VERTICAL);

        layout.setPadding(
                dp(context, 24),
                dp(context, 12),
                dp(context, 24),
                dp(context, 8));

        // Previous academic information

        TextView tvPreviousResults =
                new TextView(context);

        String previousSummary;

        if (completedCredits == 0) {

            previousSummary =
                    "Semester " + selectedSemester
                            + "\n\nNo previous semester results";

        } else {

            previousSummary =
                    String.format(
                            Locale.ENGLISH,

                            "Semester %d"
                                    + "\n\nPrevious CGPA: %.2f"
                                    + "\nCompleted Credits: %d",

                            selectedSemester,
                            completedCGPA,
                            completedCredits);
        }

        tvPreviousResults.setText(previousSummary);

        tvPreviousResults.setTextSize(15);

        layout.addView(tvPreviousResults);

        // Current semester credit hours label

        TextView creditLabel =
                new TextView(context);

        creditLabel.setText(
                "Current Semester Credits");

        creditLabel.setTextSize(14);

        creditLabel.setPadding(
                0,
                dp(context, 18),
                0,
                0);

        layout.addView(creditLabel);

        // Current semester credit hours input

        EditText etCurrentCredits =
                new EditText(context);

        etCurrentCredits.setInputType(
                InputType.TYPE_CLASS_NUMBER);

        etCurrentCredits.setSingleLine(true);

        etCurrentCredits.setHint(
                "Enter total semester credits");

        if (savedTargetCredits > 0) {

            etCurrentCredits.setText(
                    String.valueOf(savedTargetCredits));
        }

        layout.addView(etCurrentCredits);

        // Credit hours information

        TextView creditInfo =
                new TextView(context);

        creditInfo.setText(
                "Enter the total credits for all "
                        + "GPA-counted subjects this semester.");

        creditInfo.setTextSize(11);

        layout.addView(creditInfo);

        // Desired CGPA label

        TextView cgpaLabel =
                new TextView(context);

        cgpaLabel.setText(
                "Desired Overall CGPA");

        cgpaLabel.setTextSize(14);

        cgpaLabel.setPadding(
                0,
                dp(context, 16),
                0,
                0);

        layout.addView(cgpaLabel);

        // Desired CGPA input

        EditText etDesiredCGPA =
                new EditText(context);

        etDesiredCGPA.setInputType(
                InputType.TYPE_CLASS_NUMBER
                        | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        etDesiredCGPA.setSingleLine(true);

        etDesiredCGPA.setHint("Example: 3.50");

        etDesiredCGPA.setText(
                String.format(
                        Locale.ENGLISH,
                        "%.2f",
                        savedCGPAGoal));

        layout.addView(etDesiredCGPA);

        // Create calculator dialog

        AlertDialog dialog =
                new AlertDialog.Builder(context)

                        .setTitle("Custom CGPA Target")

                        .setView(layout)

                        .setNegativeButton("Cancel", null)

                        .setPositiveButton("Calculate", null)

                        .create();

        dialog.show();

        // Calculate button listener

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)

                .setOnClickListener(
                        new View.OnClickListener() {

                            @Override
                            public void onClick(View v) {

                                int currentCredits;

                                double desiredCGPA;

                                // Validate credit hours

                                try {

                                    currentCredits =
                                            Integer.parseInt(
                                                    etCurrentCredits
                                                            .getText()
                                                            .toString()
                                                            .trim());

                                } catch (NumberFormatException e) {

                                    etCurrentCredits.setError(
                                            "Enter valid credit hours");

                                    return;
                                }

                                if (currentCredits <= 0
                                        || currentCredits > 99) {

                                    etCurrentCredits.setError(
                                            "Enter credits from 1 to 99");

                                    return;
                                }

                                // Validate desired CGPA

                                String cgpaInput =
                                        etDesiredCGPA.getText()
                                                .toString().trim();

                                try {

                                    desiredCGPA =
                                            Double.parseDouble(
                                                    cgpaInput);

                                } catch (NumberFormatException e) {

                                    etDesiredCGPA.setError(
                                            "Enter valid CGPA");

                                    return;
                                }

                                if (Double.isNaN(desiredCGPA)
                                        || Double.isInfinite(desiredCGPA)
                                        || desiredCGPA < 0
                                        || desiredCGPA > 4.00) {

                                    etDesiredCGPA.setError(
                                            "CGPA must be between 0 and 4.00");

                                    return;
                                }

                                if (!cgpaInput.matches(
                                        "\\d+(\\.\\d{1,2})?")) {

                                    etDesiredCGPA.setError(
                                            "Use up to two decimal places");

                                    return;
                                }

                                if (!AssignmentStore.isCurrent(ownerUid)) return;
                                final int credits = currentCredits;
                                final double desired = desiredCGPA;
                                dialog.setCancelable(false);
                                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
                                TargetStore.saveCgpaGoal(context, ownerUid, selectedSemester,
                                        (int) Math.round(desired * 100), goalRevision)
                                        .addOnCompleteListener(task -> {
                                            if (!AssignmentStore.isCurrent(ownerUid)) return;
                                            if (context instanceof Activity
                                                    && (((Activity) context).isFinishing() || ((Activity) context).isDestroyed())) return;
                                            if (!dialog.isShowing()) return;
                                            dialog.setCancelable(true);
                                            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                                            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                                            if (!task.isSuccessful()) {
                                                Toast.makeText(context, TargetStore.errorMessage(task.getException()),
                                                        Toast.LENGTH_LONG).show();
                                                return;
                                            }
                                            dialog.dismiss();
                                            Toast.makeText(context, "CGPA goal saved and synced", Toast.LENGTH_SHORT).show();
                                            calculateTarget(context, completedCredits, completedCreditPoints,
                                                    completedCGPA, credits, desired, listener,
                                                    ownerUid, selectedSemester, task.getResult());
                                        });
                            }
                        });
    }

    // Calculate required semester GPA

    private static void calculateTarget(
            Context context,
            int previousCredits,
            double previousCreditPoints,
            double previousCGPA,
            int currentCredits,
            double desiredCGPA,
            OnGoalSelected listener,
            String ownerUid, int selectedSemester, String expectedRevision) {

        int totalCredits =
                previousCredits + currentCredits;

        // Required total credit points

        double requiredTotalPoints =
                desiredCGPA * totalCredits;

        // Required current semester credit points

        double requiredSemesterPoints =
                requiredTotalPoints
                        - previousCreditPoints;

        // Required semester GPA

        double requiredGPA =
                requiredSemesterPoints / currentCredits;

        // Minimum possible GPA

        requiredGPA =
                Math.max(0, requiredGPA);

        // Round upwards to two decimal places

        final double roundedRequiredGPA =
                Math.ceil(
                        requiredGPA * 100 - 0.0000001)
                        / 100.0;

        // Calculate maximum possible CGPA

        double maximumCGPA =
                (previousCreditPoints
                        + currentCredits * 4.00)
                        / totalCredits;

        // Check target feasibility

        boolean achievable =
                roundedRequiredGPA <= 4.00;

        // Prepare result message

        StringBuilder message =
                new StringBuilder();

        if (previousCredits > 0) {

            message.append(
                    String.format(
                            Locale.ENGLISH,
                            "Previous CGPA: %.2f\n",
                            previousCGPA));
        }

        message.append(
                String.format(
                        Locale.ENGLISH,

                        "Previous Credits: %d"
                                + "\nCurrent Semester Credits: %d"
                                + "\nDesired CGPA: %.2f"
                                + "\n\nRequired Semester GPA: %.2f"
                                + "\n\nMaximum Possible CGPA: %.2f",

                        previousCredits,
                        currentCredits,
                        desiredCGPA,
                        roundedRequiredGPA,
                        maximumCGPA));

        // Check whether CGPA goal is possible

        if (achievable) {

            message.append(
                    "\n\nCGPA target is mathematically "
                            + "achievable.");

            message.append(
                    "\n\nApply the required GPA as your "
                            + "semester GPA goal?");

            message.append(
                    "\n\nUse Recommend Grades to check "
                            + "your coursework-based targets.");

            new AlertDialog.Builder(context)

                    .setTitle("CGPA Target Result")

                    .setMessage(message.toString())

                    .setNegativeButton("Cancel", null)

                    .setPositiveButton(
                            "Apply GPA Goal",

                            new DialogInterface.OnClickListener() {

                                @Override
                                public void onClick(
                                        DialogInterface dialog,
                                        int which) {

                                    if (!AssignmentStore.isCurrent(ownerUid)) return;
                                    if (!java.util.Objects.equals(expectedRevision,
                                            TargetStore.revision(context, selectedSemester))) {
                                        Toast.makeText(context, "The semester changed. Reopen CGPA Target and try again.",
                                                Toast.LENGTH_LONG).show();
                                        return;
                                    }
                                    if (listener != null) {

                                        listener.onGoalSelected(
                                                roundedRequiredGPA);
                                    }
                                }
                            })

                    .show();

        } else {

            message.append(
                    "\n\nCGPA target is not achievable "
                            + "within this semester.");

            message.append(
                    "\n\nThe required semester GPA "
                            + "exceeds the maximum GPA "
                            + "of 4.00.");

            message.append(
                    "\n\nTry setting a lower CGPA goal.");

            new AlertDialog.Builder(context)

                    .setTitle("CGPA Target Not Achievable")

                    .setMessage(message.toString())

                    .setPositiveButton("OK", null)

                    .show();
        }
    }
}