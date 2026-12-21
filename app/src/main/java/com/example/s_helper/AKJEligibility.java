package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import org.json.JSONObject;

import java.util.List;
import java.util.Locale;

public class AKJEligibility {

    // 18 is the default registered workload, not the AKJ minimum.
    private static final int DEFAULT_REGISTERED_CREDITS = 18;
    private static final int MIN_AKJ_CREDITS = 12; // Full-time students
    private static final double MIN_GPA = 3.50;
    private static final double MIN_COURSE_POINT = 2.00;

    private static final int BLUE = Color.parseColor("#0866DC");
    private static final int GREEN = Color.parseColor("#187A4C");
    private static final int ORANGE = Color.parseColor("#9A5B00");
    private static final int RED = Color.parseColor("#B3261E");
    private static final int INK = Color.parseColor("#172B45");
    private static final int MUTED = Color.parseColor("#65758B");
    private static final int PALE_BLUE = Color.parseColor("#EAF3FF");
    private static final int PALE_GREEN = Color.parseColor("#E5F5EB");
    private static final int PALE_ORANGE = Color.parseColor("#FFF3DE");
    private static final int PALE_RED = Color.parseColor("#FDECEB");
    private static final int PALE_GREY = Color.parseColor("#F2F5F8");

    // Same entry point used by SemesterTargetActivity.
    public static void checkEligibility(Context context,
                                        List<JSONObject> savedTargets,
                                        int semester) {

        SharedPreferences prefs = context.getSharedPreferences(
                "AKJPlannerData", Context.MODE_PRIVATE);
        String key = "registered_credits_semester_" + semester;
        int registered = prefs.getInt(key, DEFAULT_REGISTERED_CREDITS);
        if (registered < 1) registered = DEFAULT_REGISTERED_CREDITS;

        int credits = 0;
        double points = 0;
        boolean allCoursePointsMet = true;
        boolean invalidTarget = false;
        int validCount = 0;

        if (savedTargets != null) {
            for (JSONObject target : savedTargets) {
                if (target == null) {
                    invalidTarget = true;
                    continue;
                }
                // Do not mix different semesters.
                if (target.optInt("semester", semester) != semester) continue;

                int courseCredits = target.optInt("creditHours", 0);
                double gradePoint = target.optDouble("gradePoint", -1);
                if (courseCredits <= 0 || courseCredits > 99
                        || Double.isNaN(gradePoint) || Double.isInfinite(gradePoint)
                        || gradePoint < 0 || gradePoint > 4) {
                    invalidTarget = true;
                    continue;
                }
                credits += courseCredits;
                points += courseCredits * gradePoint;
                validCount++;
                if (gradePoint < MIN_COURSE_POINT) allCoursePointsMet = false;
            }
        }

        boolean hasTargets = validCount > 0;
        double gpa = credits > 0 ? Math.round(points / credits * 100.0) / 100.0 : 0;
        boolean gpaMet = hasTargets && gpa >= MIN_GPA;
        boolean minimumCreditsMet = credits >= MIN_AKJ_CREDITS;
        boolean gradeMet = hasTargets && allCoursePointsMet;
        boolean coverageMet = credits == registered && !invalidTarget;
        boolean academicMet = gpaMet && minimumCreditsMet && gradeMet;

        String titleStatus;
        int statusColor;
        int statusBackground;
        String icon;
        if (!hasTargets || !coverageMet) {
            titleStatus = "Plan Incomplete";
            statusColor = ORANGE;
            statusBackground = PALE_ORANGE;
            icon = "!";
        } else if (academicMet) {
            titleStatus = "Projected Criteria Met";
            statusColor = GREEN;
            statusBackground = PALE_GREEN;
            icon = "✓";
        } else {
            titleStatus = "Criteria Not Met";
            statusColor = RED;
            statusBackground = PALE_RED;
            icon = "!";
        }

        // Custom rounded dialog, matching GradeRecommendation.
        LinearLayout root = column(context);
        root.setPadding(dp(context, 18), dp(context, 18), dp(context, 18), dp(context, 14));
        root.setBackground(rounded(Color.WHITE, dp(context, 20)));

        ScrollView scroll = new ScrollView(context);
        scroll.setFillViewport(false);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, -2, 1f));

        LinearLayout body = column(context);
        scroll.addView(body, new ScrollView.LayoutParams(-1, -2));

        TextView badge = label(context, icon, 24, statusColor, true);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(rounded(statusBackground, dp(context, 30)));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(context, 48), dp(context, 48));
        badgeParams.gravity = Gravity.CENTER_HORIZONTAL;
        body.addView(badge, badgeParams);

        add(body, centered(context, "Dekan (AKJ) Eligibility", 19, INK, true), 10);
        add(body, centered(context, "Semester " + semester, 12, MUTED, false), 4);

        TextView banner = centered(context, titleStatus, 14, statusColor, true);
        banner.setPadding(dp(context, 8), dp(context, 10), dp(context, 8), dp(context, 10));
        banner.setBackground(rounded(statusBackground, dp(context, 10)));
        add(body, banner, 14);

        LinearLayout stats = new LinearLayout(context);
        stats.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        left.rightMargin = dp(context, 4);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, -2, 1);
        right.leftMargin = dp(context, 4);
        stats.addView(metric(context, "Projected GPA", hasTargets ? number(gpa) : "--",
                "Minimum 3.50", BLUE, PALE_BLUE), left);
        stats.addView(metric(context, "Planned Credits", credits + " / " + registered,
                "Registered credits", coverageMet ? GREEN : ORANGE,
                coverageMet ? PALE_GREEN : PALE_ORANGE), right);
        add(body, stats, 12);

        // Edit the actual registered credits, saved separately for each semester.
        TextView edit = centered(context, "Edit Registered Credits", 13, BLUE, true);
        edit.setPadding(0, dp(context, 10), 0, dp(context, 10));
        edit.setBackground(rounded(PALE_BLUE, dp(context, 9)));
        add(body, edit, 8);

        add(body, label(context, "Academic Requirements", 14, INK, true), 16);
        LinearLayout requirements = column(context);
        requirements.setPadding(dp(context, 10), dp(context, 5), dp(context, 10), dp(context, 5));
        requirements.setBackground(rounded(PALE_GREY, dp(context, 12)));
        requirement(requirements, "GPA at least 3.50", gpaMet, hasTargets);
        requirement(requirements, "Minimum 12 credits", minimumCreditsMet, true);
        requirement(requirements, "Each course point at least 2.00", gradeMet, hasTargets);
        add(body, requirements, 8);

        StringBuilder advice = new StringBuilder();
        if (credits < registered) {
            append(advice, "Add remaining " + (registered - credits) + " registered credits.");
        } else if (credits > registered) {
            append(advice, "Check your registered credits or duplicate targets.");
        }
        if (invalidTarget) append(advice, "Review incomplete or invalid subject targets.");
        if (hasTargets && !gpaMet) append(advice, "Improve your target GPA to at least 3.50.");
        if (hasTargets && !gradeMet) append(advice, "Set every course target to at least 2.00.");
        if (registered < MIN_AKJ_CREDITS) append(advice, "Full-time AKJ requires at least 12 credits.");
        if (advice.length() > 0) {
            TextView tip = label(context, advice.toString(), 12, ORANGE, false);
            tip.setPadding(dp(context, 10), dp(context, 10), dp(context, 10), dp(context, 10));
            tip.setBackground(rounded(PALE_ORANGE, dp(context, 10)));
            add(body, tip, 10);
        }

        // Even when the credit totals match, completeness and award conditions
        // must be confirmed by the student/polytechnic, not inferred from targets.
        add(body, centered(context, "Projection only. Official AKJ requires final results and approval.",
                11, MUTED, false), 10);

        TextView done = centered(context, "Done", 14, Color.WHITE, true);
        done.setBackground(rounded(GREEN, dp(context, 24)));
        LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(-1, dp(context, 46));
        doneParams.topMargin = dp(context, 12);
        root.addView(done, doneParams);

        AlertDialog dialog = new AlertDialog.Builder(context).setView(root).create();
        done.setOnClickListener(v -> dialog.dismiss());
        final int currentRegistered = registered;
        edit.setOnClickListener(v -> editCredits(context, prefs, key, currentRegistered,
                () -> {
                    dialog.dismiss();
                    checkEligibility(context, savedTargets, semester);
                }));

        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = Math.min(context.getResources().getDisplayMetrics().widthPixels - dp(context, 32),
                    dp(context, 420));
            window.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private static void editCredits(Context context, SharedPreferences prefs,
                                    String key, int current, Runnable refresh) {
        LinearLayout box = column(context);
        box.setPadding(dp(context, 24), dp(context, 8), dp(context, 24), dp(context, 4));
        EditText input = new EditText(context);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setHint("Enter Registered Credits");
        input.setText(String.valueOf(current));
        input.selectAll();
        box.addView(input, new LinearLayout.LayoutParams(-1, -2));

        AlertDialog editor = new AlertDialog.Builder(context)
                .setTitle("Registered Credits")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null)
                .create();
        editor.setOnShowListener(d -> editor.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    int value;
                    try {
                        value = Integer.parseInt(input.getText().toString().trim());
                    } catch (NumberFormatException e) {
                        input.setError("Enter valid credits");
                        return;
                    }
                    if (value < 1 || value > 99) {
                        input.setError("Enter credits from 1 to 99");
                        return;
                    }
                    prefs.edit().putInt(key, value).apply();
                    editor.dismiss();
                    refresh.run();
                }));
        editor.show();
    }

    private static LinearLayout metric(Context c, String title, String value,
                                       String subtitle, int color, int background) {
        LinearLayout card = column(c);
        card.setGravity(Gravity.CENTER);
        card.setPadding(dp(c, 6), dp(c, 12), dp(c, 6), dp(c, 12));
        card.setBackground(rounded(background, dp(c, 12)));
        add(card, centered(c, title, 11, color, false), 0);
        add(card, centered(c, value, 25, color, true), 4);
        add(card, centered(c, subtitle, 10, MUTED, false), 4);
        return card;
    }

    private static void requirement(LinearLayout parent, String title,
                                    boolean passed, boolean known) {
        Context c = parent.getContext();
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, dp(c, 7), 0, dp(c, 7));
        TextView mark = centered(c, !known ? "–" : passed ? "✓" : "×", 18,
                !known ? MUTED : passed ? GREEN : RED, true);
        row.addView(mark, new LinearLayout.LayoutParams(dp(c, 26), -2));
        TextView text = label(c, title, 13, INK, false);
        row.addView(text, new LinearLayout.LayoutParams(0, -2, 1));
        parent.addView(row, new LinearLayout.LayoutParams(-1, -2));
    }

    private static void append(StringBuilder b, String text) {
        if (b.length() > 0) b.append('\n');
        b.append(text);
    }

    private static String number(double n) {
        return String.format(Locale.ENGLISH, "%.2f", n);
    }

    private static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private static TextView label(Context c, String s, int size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setTypeface(Typeface.DEFAULT, bold ? Typeface.BOLD : Typeface.NORMAL);
        return t;
    }

    private static TextView centered(Context c, String s, int size, int color, boolean bold) {
        TextView t = label(c, s, size, color, bold);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    private static void add(LinearLayout parent, View child, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(parent.getContext(), top);
        parent.addView(child, p);
    }

    private static GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(radius);
        return d;
    }

    private static int dp(Context c, int value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }
}
