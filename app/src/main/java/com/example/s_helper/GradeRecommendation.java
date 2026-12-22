package com.example.s_helper;

import android.app.Activity;
import com.google.android.gms.tasks.Task;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;

import org.json.JSONObject;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Locale;

public class GradeRecommendation {

    // Available target grades

    private static final String[] GRADES = {
            "A+ (4.00)",
            "A (4.00)",
            "A- (3.67)",
            "B+ (3.33)",
            "B (3.00)",
            "B- (2.67)",
            "C+ (2.33)",
            "C (2.00)",
            "C- (1.67)",
            "D+ (1.33)",
            "D (1.00)"
    };

    // Minimum marks for each grade

    private static final double[] GRADE_MARKS = {
            90, 80, 75, 70, 65,
            60, 55, 50, 47, 44, 40
    };

    // Grade points multiplied by 100

    private static final int[] GRADE_POINTS = {
            400, 400, 367, 333, 300,
            267, 233, 200, 167, 133, 100
    };

    // Subject recommendation information

    private static class SubjectPlan {

        JSONObject originalTarget;

        String subjectName;

        int creditHours;

        double pbMarks;

        double pbWeight;

        int originalGrade;

        int recommendedGrade;
    }

    // Find grade position

    private static int findGrade(String grade) {

        for (int i = 0; i < GRADES.length; i++) {

            if (GRADES[i].equals(grade)) {

                return i;
            }
        }

        return -1;
    }

    // Calculate required examination marks

    private static double calculateRequiredExam(
            SubjectPlan subject,
            int gradePosition) {

        // Coursework passing requirement

        if (subject.pbMarks < 40) {

            return Double.POSITIVE_INFINITY;
        }

        double desiredMarks =
                GRADE_MARKS[gradePosition];

        // Handle 100% coursework subjects

        if (subject.pbWeight == 100) {

            if (subject.pbMarks >= desiredMarks) {

                return 0;
            }

            return Double.POSITIVE_INFINITY;
        }

        double finalWeight =
                100 - subject.pbWeight;

        double pbContribution =
                subject.pbMarks
                        * (subject.pbWeight / 100.0);

        double requiredExam =
                (desiredMarks - pbContribution)
                        / (finalWeight / 100.0);

        // Minimum written examination marks

        requiredExam =
                Math.max(20, requiredExam);

        // Round upwards to two decimal places

        return Math.ceil(
                requiredExam * 100 - 0.0000001)
                / 100.0;
    }

    // Find the next achievable higher grade

    private static int findNextGrade(
            SubjectPlan subject) {

        int currentGrade =
                subject.recommendedGrade;

        for (int i = currentGrade - 1;
             i >= 0;
             i--) {

            // Skip grades with identical grade points

            if (GRADE_POINTS[i]
                    <= GRADE_POINTS[currentGrade]) {

                continue;
            }

            double requiredExam =
                    calculateRequiredExam(subject, i);

            if (requiredExam <= 100) {

                return i;
            }
        }

        return -1;
    }

    // Calculate projected GPA

    private static double calculateGPA(
            ArrayList<SubjectPlan> subjects) {

        int totalCredits = 0;

        long totalPoints = 0;

        for (SubjectPlan subject : subjects) {

            totalCredits +=
                    subject.creditHours;

            totalPoints +=
                    (long) subject.creditHours
                            * GRADE_POINTS[
                            subject.recommendedGrade];
        }

        if (totalCredits == 0) {

            return 0;
        }

        return Math.round(
                (double) totalPoints / totalCredits)
                / 100.0;
    }

    // Display examination requirement

    private static String formatExam(
            SubjectPlan subject,
            int gradePosition) {

        if (subject.pbWeight == 100) {

            return "No Exam";
        }

        return String.format(
                Locale.ENGLISH,
                "%.2f%%",
                calculateRequiredExam(
                        subject,
                        gradePosition));
    }

    // Main recommendation method

    public static void showRecommendations(
            Context context,
            ArrayList<JSONObject> savedTargets,
            double desiredGPA,
            Runnable onApplied) {

        // Check whether subjects exist

        if (savedTargets.isEmpty()) {

            Toast.makeText(
                    context,
                    "Add subject targets first",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        final String ownerUid = AssignmentStore.uid();
        if (!AssignmentStore.isCurrent(ownerUid) || !TargetStore.ready(context)) {
            Toast.makeText(context, "Wait for Firebase to sync.", Toast.LENGTH_LONG).show();
            return;
        }
        final int semester = savedTargets.get(0).optInt("semester");
        final String expectedRevision = TargetStore.revision(context, semester);

        ArrayList<SubjectPlan> subjects =
                new ArrayList<>();

        // Retrieve saved subject information

        for (JSONObject target : savedTargets) {

            SubjectPlan subject =
                    new SubjectPlan();

            subject.originalTarget = target;

            subject.subjectName =
                    target.optString("subjectName");

            subject.creditHours =
                    target.optInt("creditHours");

            subject.pbMarks =
                    target.optDouble("pbMarks");

            subject.pbWeight =
                    target.optDouble("pbWeight");

            subject.originalGrade =
                    findGrade(
                            target.optString("targetGrade"));

            subject.recommendedGrade =
                    subject.originalGrade;

            // Validate saved information

            if (subject.creditHours <= 0
                    || subject.originalGrade < 0
                    || Double.isNaN(subject.pbMarks)
                    || Double.isNaN(subject.pbWeight)
                    || subject.pbMarks < 40
                    || subject.pbMarks > 100
                    || subject.pbWeight <= 0
                    || subject.pbWeight > 100) {

                Toast.makeText(
                        context,
                        "Check saved target: "
                                + subject.subjectName,
                        Toast.LENGTH_LONG).show();

                return;
            }

            // Validate current target feasibility

            if (calculateRequiredExam(
                    subject,
                    subject.originalGrade) > 100) {

                Toast.makeText(
                        context,
                        "Invalid saved target: "
                                + subject.subjectName,
                        Toast.LENGTH_LONG).show();

                return;
            }

            subjects.add(subject);
        }

        // Calculate existing GPA

        double currentGPA =
                calculateGPA(subjects);

        // Check whether GPA goal is already reached

        if (currentGPA >= desiredGPA) {

            showGoalReachedDialog(context, desiredGPA, currentGPA);

            return;
        }

        // Search for suitable grade improvements

        while (calculateGPA(subjects) < desiredGPA) {

            SubjectPlan bestSubject = null;

            int bestGrade = -1;

            double bestScore =
                    Double.POSITIVE_INFINITY;

            for (SubjectPlan subject : subjects) {

                int nextGrade =
                        findNextGrade(subject);

                if (nextGrade == -1) {

                    continue;
                }

                double currentExam =
                        calculateRequiredExam(
                                subject,
                                subject.recommendedGrade);

                double newExam =
                        calculateRequiredExam(
                                subject,
                                nextGrade);

                // Additional examination marks needed

                double extraExamMarks =
                        Math.max(
                                0,
                                newExam - currentExam);

                // Additional credit points earned

                double additionalCreditPoints =
                        subject.creditHours
                                * (GRADE_POINTS[nextGrade]
                                - GRADE_POINTS[
                                subject.recommendedGrade])
                                / 100.0;

                if (additionalCreditPoints <= 0) {

                    continue;
                }

                // Prefer lower exam increases with
                // greater GPA improvement

                double score =
                        extraExamMarks
                                / additionalCreditPoints;

                if (score < bestScore) {

                    bestScore = score;

                    bestSubject = subject;

                    bestGrade = nextGrade;
                }
            }

            // No further improvements are possible

            if (bestSubject == null) {

                break;
            }

            // Apply improvement to temporary plan

            bestSubject.recommendedGrade =
                    bestGrade;
        }

        // Calculate recommended GPA

        double recommendedGPA =
                calculateGPA(subjects);

        // Check if desired GPA is achievable

        if (recommendedGPA < desiredGPA) {

            showGoalNotAchievableDialog(context, desiredGPA,
                    currentGPA, recommendedGPA);

            return;
        }

        // Prepare updated records. Changes are saved only on Apply.

        ArrayList<JSONObject> updatedTargets =
                new ArrayList<>();

        try {

            for (SubjectPlan subject : subjects) {

                // Only update subjects that need changes

                if (subject.originalGrade
                        == subject.recommendedGrade) {

                    continue;
                }

                // Copy original saved record

                JSONObject updatedTarget =
                        new JSONObject(
                                subject.originalTarget.toString());

                double newGradePoint =
                        GRADE_POINTS[
                                subject.recommendedGrade]
                                / 100.0;

                double newRequiredExam =
                        calculateRequiredExam(
                                subject,
                                subject.recommendedGrade);

                // Update grade information

                updatedTarget.put(
                        "targetGrade",
                        GRADES[subject.recommendedGrade]);

                updatedTarget.put(
                        "gradePoint",
                        newGradePoint);

                updatedTarget.put(
                        "creditPoints",
                        subject.creditHours
                                * newGradePoint);

                updatedTarget.put(
                        "requiredExamMarks",
                        newRequiredExam);

                updatedTarget.put(
                        "timestamp",
                        System.currentTimeMillis());

                updatedTargets.add(updatedTarget);
            }

        } catch (JSONException e) {

            Toast.makeText(
                    context,
                    "Unable to prepare recommendations",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        showRecommendationDialog(context, subjects, desiredGPA,
                currentGPA, recommendedGPA, updatedTargets, onApplied, ownerUid, expectedRevision);
    }

    // =========================================
    // CUSTOM DIALOG UI
    // =========================================

    private static final int BLUE = Color.parseColor("#0866DC");
    private static final int GREEN = Color.parseColor("#197A48");
    private static final int AMBER = Color.parseColor("#A65B00");
    private static final int INK = Color.parseColor("#172B45");
    private static final int MUTED = Color.parseColor("#65758B");
    private static final int LIGHT_BLUE = Color.parseColor("#EAF3FF");
    private static final int LIGHT_GREEN = Color.parseColor("#E5F5EC");
    private static final int LIGHT_AMBER = Color.parseColor("#FFF2DD");
    private static final int LIGHT_GRAY = Color.parseColor("#F2F5F9");

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources()
                .getDisplayMetrics().density);
    }

    private static GradientDrawable rounded(Context context,
                                            int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(context, radius));
        return background;
    }

    private static LinearLayout column(Context context) {
        LinearLayout layout = new LinearLayout(context);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private static TextView text(Context context, String value,
                                 int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private static void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(parent.getContext(), top);
        parent.addView(child, params);
    }

    private static void centerText(LinearLayout parent, String value,
                                   int size, int color, boolean bold, int top) {
        TextView view = text(parent.getContext(), value, size, color, bold);
        view.setGravity(Gravity.CENTER);
        add(parent, view, top);
    }

    private static String gpa(double value) {
        return String.format(Locale.ENGLISH, "%.2f", value);
    }

    private static void header(LinearLayout body, String symbol,
                               String title, int accent, int tint) {
        Context context = body.getContext();
        TextView icon = text(context, symbol, 26, accent, true);
        icon.setGravity(Gravity.CENTER);
        icon.setBackground(rounded(context, tint, 30));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                dp(context, 54), dp(context, 54));
        params.gravity = Gravity.CENTER_HORIZONTAL;
        body.addView(icon, params);
        centerText(body, title, 19, INK, true, 10);
    }

    private static void metrics(LinearLayout body, String[] labels,
                                double[] values, int[] colors, int[] tints) {
        Context context = body.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        for (int i = 0; i < labels.length; i++) {
            LinearLayout card = column(context);
            card.setGravity(Gravity.CENTER);
            card.setPadding(dp(context, 5), dp(context, 12),
                    dp(context, 5), dp(context, 12));
            card.setBackground(rounded(context, tints[i], 12));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
            if (i > 0) params.leftMargin = dp(context, 8);
            row.addView(card, params);
            centerText(card, labels[i], 12, colors[i], false, 0);
            centerText(card, gpa(values[i]), 25, colors[i], true, 4);
        }
        add(body, row, 18);
    }

    private static void status(LinearLayout body, String value,
                               int accent, int tint) {
        Context context = body.getContext();
        TextView view = text(context, value, 14, accent, true);
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(context, 8), dp(context, 10),
                dp(context, 8), dp(context, 10));
        view.setBackground(rounded(context, tint, 10));
        add(body, view, 12);
    }

    private static void showGoalReachedDialog(Context context,
                                              double desiredGPA,
                                              double currentGPA) {
        LinearLayout body = column(context);
        header(body, "✓", "GPA Goal Reached", GREEN, LIGHT_GREEN);
        metrics(body,
                new String[]{"Target GPA", "Projected GPA"},
                new double[]{desiredGPA, currentGPA},
                new int[]{BLUE, GREEN},
                new int[]{LIGHT_BLUE, LIGHT_GREEN});
        double difference = currentGPA - desiredGPA;
        String message = difference < 0.005 ? "Target matched"
                : "+" + gpa(difference) + " Above Target";
        status(body, message, GREEN, LIGHT_GREEN);
        centerText(body, "Saved targets only", 11, MUTED, false, 10);
        showDialog(context, body, "Done", BLUE, null, null, null);
    }

    private static void showGoalNotAchievableDialog(Context context,
                                                    double desiredGPA,
                                                    double currentGPA,
                                                    double recommendedGPA) {
        LinearLayout body = column(context);
        header(body, "!", "GPA Goal Not Achievable", AMBER, LIGHT_AMBER);
        metrics(body,
                new String[]{"Target GPA", "Current GPA", "Max GPA"},
                new double[]{desiredGPA, currentGPA, recommendedGPA},
                new int[]{BLUE, MUTED, AMBER},
                new int[]{LIGHT_BLUE, LIGHT_GRAY, LIGHT_AMBER});
        status(body, "Short by " + gpa(desiredGPA - recommendedGPA),
                AMBER, LIGHT_AMBER);
        centerText(body, "Based on saved targets and current PB marks.\n"
                + "No targets changed.", 12, MUTED, false, 12);
        showDialog(context, body, "Done", BLUE, null, null, null);
    }

    private static String shortGrade(int position) {
        return GRADES[position].split(" ")[0];
    }

    private static void comparison(LinearLayout card, String label,
                                   String oldValue, String newValue, int top) {
        Context context = card.getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView caption = text(context, label, 12, MUTED, false);
        row.addView(caption, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout values = new LinearLayout(context);
        values.setOrientation(LinearLayout.HORIZONTAL);
        values.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        TextView previous = text(context, oldValue, 13, MUTED, false);
        TextView arrow = text(context, "  →  ", 13, MUTED, false);
        TextView next = text(context, newValue, 14, GREEN, true);
        values.addView(previous);
        values.addView(arrow);
        values.addView(next);
        row.addView(values);
        add(card, row, top);
    }

    private static void showRecommendationDialog(Context context,
                                                 ArrayList<SubjectPlan> subjects,
                                                 double desiredGPA,
                                                 double currentGPA,
                                                 double recommendedGPA,
                                                 ArrayList<JSONObject> updatedTargets,
                                                 Runnable onApplied,
                                                 String ownerUid,
                                                 String expectedRevision) {
        LinearLayout body = column(context);
        header(body, "↑", "Grade Recommendations", AMBER, LIGHT_AMBER);
        metrics(body,
                new String[]{"Target GPA", "Current GPA", "New GPA"},
                new double[]{desiredGPA, currentGPA, recommendedGPA},
                new int[]{BLUE, AMBER, GREEN},
                new int[]{LIGHT_BLUE, LIGHT_AMBER, LIGHT_GREEN});
        status(body, "+" + gpa(recommendedGPA - currentGPA)
                + " Projected Improvement", GREEN, LIGHT_GREEN);
        add(body, text(context, "Recommended Improvements", 14, INK, true), 18);

        for (SubjectPlan subject : subjects) {
            if (subject.originalGrade == subject.recommendedGrade) continue;
            LinearLayout card = column(context);
            card.setPadding(dp(context, 12), dp(context, 12),
                    dp(context, 12), dp(context, 12));
            card.setBackground(rounded(context, LIGHT_GRAY, 12));
            add(card, text(context, subject.subjectName, 13, INK, true), 0);
            comparison(card, "Target grade", shortGrade(subject.originalGrade),
                    shortGrade(subject.recommendedGrade), 10);
            comparison(card, "Required exam", formatExam(subject, subject.originalGrade),
                    formatExam(subject, subject.recommendedGrade), 6);
            add(body, card, 8);
        }
        centerText(body, "Saved targets only. Apply to update your plan.",
                11, MUTED, false, 12);

        // Apply all graded changes together and report success only after
        // the revision-checked Firebase transaction is acknowledged.
        showDialog(context, body, "Apply", GREEN,
                () -> TargetStore.updateRecommendedTargets(context, ownerUid, updatedTargets, expectedRevision),
                onApplied, ownerUid);
    }

    private interface CloudApply { Task<String> run(); }

    private static Button actionButton(Context context, String label,
                                       int background, int foreground) {
        Button button = new Button(context);
        button.setText(label);
        button.setAllCaps(false);
        button.setTextSize(14);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setTextColor(foreground);
        button.setBackgroundTintList(null);
        button.setBackground(rounded(context, background, 24));
        button.setPadding(dp(context, 12), 0, dp(context, 12), 0);
        button.setMinHeight(dp(context, 48));
        return button;
    }

    private static void showDialog(Context context, LinearLayout body,
                                   String primaryLabel, int accent, CloudApply onApply,
                                   Runnable onApplied, String ownerUid) {
        LinearLayout root = column(context);
        root.setPadding(dp(context, 18), dp(context, 18),
                dp(context, 18), dp(context, 18));
        root.setBackground(rounded(context, Color.WHITE, 20));

        // Bound the scroll area so the action buttons remain accessible
        // even when there are many subjects or the screen is small.
        ScrollView scroll = new ScrollView(context) {
            @Override
            protected void onMeasure(int widthSpec, int heightSpec) {
                int cap = (int) (context.getResources().getDisplayMetrics().heightPixels * 0.65);
                int mode = View.MeasureSpec.getMode(heightSpec);
                int requested = View.MeasureSpec.getSize(heightSpec);
                if (mode != View.MeasureSpec.UNSPECIFIED) cap = Math.min(cap, requested);
                super.onMeasure(widthSpec,
                        View.MeasureSpec.makeMeasureSpec(cap, View.MeasureSpec.AT_MOST));
            }
        };
        scroll.setFillViewport(false);
        scroll.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        add(root, scroll, 0);

        LinearLayout actions = new LinearLayout(context);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        AlertDialog dialog = new AlertDialog.Builder(context).setView(root).create();

        final Button cancel = onApply == null ? null : actionButton(context, "Cancel", LIGHT_GRAY, INK);
        if (cancel != null) {
            actions.addView(cancel, new LinearLayout.LayoutParams(0, dp(context, 48), 1f));
            cancel.setOnClickListener(v -> dialog.dismiss());
        }

        Button primary = actionButton(context, primaryLabel, accent, Color.WHITE);
        LinearLayout.LayoutParams primaryParams = new LinearLayout.LayoutParams(
                0, dp(context, 48), 1f);
        if (onApply != null) primaryParams.leftMargin = dp(context, 8);
        actions.addView(primary, primaryParams);
        primary.setOnClickListener(v -> {
            if (onApply == null) { dialog.dismiss(); return; }
            if (!AssignmentStore.isCurrent(ownerUid)) return;
            primary.setEnabled(false);
            primary.setText("Saving...");
            if (cancel != null) cancel.setEnabled(false);
            dialog.setCancelable(false);
            onApply.run().addOnCompleteListener(task -> {
                if (!AssignmentStore.isCurrent(ownerUid)) return;
                if (context instanceof Activity
                        && (((Activity) context).isFinishing() || ((Activity) context).isDestroyed())) return;
                if (!dialog.isShowing()) return;
                primary.setEnabled(true);
                primary.setText(primaryLabel);
                if (cancel != null) cancel.setEnabled(true);
                dialog.setCancelable(true);
                if (task.isSuccessful()) {
                    dialog.dismiss();
                    Toast.makeText(context, "Recommendations applied and synced", Toast.LENGTH_SHORT).show();
                    if (onApplied != null) onApplied.run();
                } else {
                    Toast.makeText(context, TargetStore.errorMessage(task.getException()), Toast.LENGTH_LONG).show();
                }
            });
        });
        add(root, actions, 16);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int screenWidth = context.getResources().getDisplayMetrics().widthPixels;
            int width = Math.min(dp(context, 400), screenWidth - dp(context, 32));
            window.setLayout(Math.max(1, width), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }
}
