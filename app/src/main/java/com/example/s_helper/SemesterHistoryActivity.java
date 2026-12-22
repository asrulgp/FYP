package com.example.s_helper;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

public class SemesterHistoryActivity extends AppCompatActivity {
    private static final int BLUE = Color.parseColor("#0866DC");
    private static final int GREEN = Color.parseColor("#26965D");
    private static final int DARK = Color.parseColor("#172B45");
    private static final int GREY = Color.parseColor("#65758B");
    private LinearLayout layoutHistory;

    private String ownerUid;
    private SharedPreferences cloudPreferences, targetPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener cloudListener = (p, key) -> {
        if ((AcademicDataStore.SYNC_VERSION.equals(key) || AcademicDataStore.SYNC_STATUS.equals(key))
                && AssignmentStore.isCurrent(ownerUid) && !isFinishing() && !isDestroyed()) showHistory();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ownerUid = AssignmentStore.uid();
        if (ownerUid == null) { finish(); return; }
        AcademicDataStore.start(this, AcademicDataStore.Kind.FINAL);
        cloudPreferences = AcademicDataStore.preferences(this, AcademicDataStore.Kind.FINAL);
        TargetStore.start(this);
        targetPreferences = TargetStore.preferences(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_semester_history);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        layoutHistory = findViewById(R.id.layoutHistoryResults);
        findViewById(R.id.btnHistoryBack).setOnClickListener(v -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (cloudPreferences == null || !AssignmentStore.isCurrent(ownerUid)) { finish(); return; }
        AcademicDataStore.start(this, AcademicDataStore.Kind.FINAL);
        cloudPreferences.registerOnSharedPreferenceChangeListener(cloudListener);
        TargetStore.start(this);
        targetPreferences.registerOnSharedPreferenceChangeListener(cloudListener);
        showHistory();
    }

    @Override protected void onPause() {
        if (cloudPreferences != null) cloudPreferences.unregisterOnSharedPreferenceChangeListener(cloudListener);
        if (targetPreferences != null) targetPreferences.unregisterOnSharedPreferenceChangeListener(cloudListener);
        super.onPause();
    }

    // Read exactly the same confirmed results that FinalResultActivity saves.
    // Never read coursework marks or projected GPA as official results.
    public static ArrayList<JSONObject> loadResults(Context context) throws JSONException {
        JSONObject records = AcademicDataStore.records(context, AcademicDataStore.Kind.FINAL);
        ArrayList<JSONObject> results = new ArrayList<>();
        java.util.Iterator<String> keys = records.keys();
        while (keys.hasNext()) {
            JSONObject r = records.optJSONObject(keys.next());
            if (r == null || r.optInt("semester", 0) <= 0) continue;
            double gpa = r.optDouble("gpa", Double.NaN);
            double cgpa = r.optDouble("cgpa", Double.NaN);
            if (Double.isNaN(gpa) || Double.isNaN(cgpa)
                    || gpa < 0 || gpa > 4 || cgpa < 0 || cgpa > 4) continue;
            results.add(r);
        }
        // Latest semester first, regardless of upload order.
        Collections.sort(results, (a, b) -> Integer.compare(b.optInt("semester"), a.optInt("semester")));
        return results;
    }

    private void showHistory() {
        layoutHistory.removeAllViews();
        ArrayList<JSONObject> results;
        try {
            results = loadResults(this);
        } catch (JSONException e) {
            layoutHistory.addView(text("Unable to load saved results.", 14, GREY, false));
            return;
        }
        if (results.isEmpty()) {
            LinearLayout empty = card();
            if (AcademicDataStore.ERROR.equals(AcademicDataStore.syncStatus(this, AcademicDataStore.Kind.FINAL))) {
                empty.addView(text("Unable to sync results. Reopen after checking your connection.", 14, GREY, false));
                layoutHistory.addView(empty);
                return;
            }
            if (!AcademicDataStore.hasSnapshot(this, AcademicDataStore.Kind.FINAL)) {
                empty.addView(text("Loading results from Firebase...", 14, GREY, false));
                layoutHistory.addView(empty);
                return;
            }
            empty.addView(text("No semester results yet", 17, DARK, true));
            empty.addView(text("Upload and confirm a SPMP PDF to view your history.", 13, GREY, false));
            Button upload = new Button(this);
            upload.setText("Upload Final Result");
            upload.setAllCaps(false);
            upload.setTextColor(Color.WHITE);
            upload.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BLUE));
            upload.setOnClickListener(v -> startActivity(new Intent(this, FinalResultActivity.class)));
            empty.addView(upload);
            layoutHistory.addView(empty);
            return;
        }
        layoutHistory.addView(text("Saved Semesters (" + results.size() + ")", 16, DARK, true));
        for (JSONObject r : results) addSemesterCard(r);
    }

    private void addSemesterCard(JSONObject r) {
        LinearLayout box = card();
        int semester = r.optInt("semester");
        box.addView(text("Semester " + semester, 18, DARK, true));
        box.addView(text("Session " + r.optString("session", "--"), 12, GREY, false));

        LinearLayout metrics = new LinearLayout(this);
        metrics.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(-1, -2);
        mp.topMargin = dp(12);
        mp.bottomMargin = dp(10);
        box.addView(metrics, mp);
        addMetric(metrics, "GPA", format(r.optDouble("gpa")), BLUE, "#E8F1FF", false);
        addMetric(metrics, "CGPA", format(r.optDouble("cgpa")), GREEN, "#E5F5EC", true);

        addTargetComparison(box, semester, r.optDouble("gpa", Double.NaN));

        if (r.optBoolean("akj", false)) {
            TextView award = text("✓ Anugerah Ketua Jabatan", 13, GREEN, true);
            award.setGravity(Gravity.CENTER);
            award.setPadding(dp(8), dp(8), dp(8), dp(8));
            award.setBackground(rounded(Color.parseColor("#E5F5EC"), 8));
            box.addView(award);
        }
        TextView status = text(r.optString("academicStatus", ""), 13, DARK, true);
        status.setPadding(0, dp(10), 0, dp(4));
        if (!r.optString("academicStatus", "").isEmpty()) box.addView(status);
        JSONArray subjects = r.optJSONArray("subjects");
        int count = subjects == null ? 0 : subjects.length();
        box.addView(text(count + " subjects  •  " + number(r.optDouble("semesterCredits", Double.NaN)) + " credits", 12, GREY, false));
        box.addView(text("Accumulated credits: " + number(r.optDouble("accumulatedCredits", Double.NaN))
                + " / " + number(r.optDouble("programmeCredits", Double.NaN)), 12, GREY, false));

        TextView toggle = text("View Subjects  ▾", 14, BLUE, true);
        toggle.setGravity(Gravity.CENTER);
        toggle.setMinHeight(dp(48));
        toggle.setBackground(rounded(Color.parseColor("#E8F1FF"), 8));
        LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(-1, -2);
        tp.topMargin = dp(12);
        box.addView(toggle, tp);
        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setVisibility(View.GONE);
        box.addView(details);
        if (subjects != null) {
            for (int i = 0; i < subjects.length(); i++) {
                JSONObject s = subjects.optJSONObject(i);
                if (s != null) addSubject(details, s);
            }
        }
        if (count == 0) details.addView(text("No subject details saved.", 12, GREY, false));
        toggle.setFocusable(true);
        toggle.setOnClickListener(v -> {
            boolean expand = details.getVisibility() != View.VISIBLE;
            details.setVisibility(expand ? View.VISIBLE : View.GONE);
            toggle.setText(expand ? "Hide Subjects  ▴" : "View Subjects  ▾");
        });
        layoutHistory.addView(box);
    }

    // Compare the official semester GPA with an explicitly saved GPA goal.
    // The planner's unsaved default (3.50) is not treated as a personal goal.
    private void addTargetComparison(LinearLayout parent, int semester, double actualGPA) {
        int targetHundredths = TargetStore.gpaGoal(this, semester, -1);
        if (targetHundredths < 0 || targetHundredths > 400
                || Double.isNaN(actualGPA) || Double.isInfinite(actualGPA)
                || actualGPA < 0 || actualGPA > 4) return;

        // Compare to the displayed two-decimal official GPA without float errors.
        int actualHundredths = (int) Math.round(actualGPA * 100);
        int difference = actualHundredths - targetHundredths;
        int accent = difference >= 0 ? Color.parseColor("#167A4B") : Color.parseColor("#B42318");
        int background = Color.parseColor(difference >= 0 ? "#E5F5EC" : "#FDEBEC");
        String outcome = difference > 0 ? "Target Exceeded"
                : difference == 0 ? "Target Achieved" : "Below Target";

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12), dp(10), dp(12), dp(10));
        panel.setBackground(rounded(background, 10));
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(-1, -2);
        pp.bottomMargin = dp(10);
        parent.addView(panel, pp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        panel.addView(row);

        LinearLayout target = new LinearLayout(this);
        target.setOrientation(LinearLayout.VERTICAL);
        target.addView(text("Target GPA", 11, GREY, false));
        target.addView(text(format(targetHundredths / 100.0), 22, DARK, true));
        row.addView(target, new LinearLayout.LayoutParams(0, -2, 1));

        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        result.setGravity(Gravity.END);
        TextView badge = text((difference >= 0 ? "✓ " : "") + outcome, 13, accent, true);
        badge.setGravity(Gravity.END);
        result.addView(badge);
        TextView delta = text((difference == 0 ? "0.00 GPA" : String.format(Locale.ENGLISH, "%+.2f GPA", difference / 100.0)),
                16, accent, true);
        delta.setGravity(Gravity.END);
        result.addView(delta);
        row.addView(result, new LinearLayout.LayoutParams(0, -2, 1.5f));
    }

    private void addSubject(LinearLayout parent, JSONObject s) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.setBackground(rounded(Color.parseColor("#F2F7FB"), 8));
        LinearLayout info = new LinearLayout(this);
        info.setOrientation(LinearLayout.VERTICAL);
        info.addView(text(s.optString("subjectName", "Unknown subject"), 13, DARK, true));
        String meta = s.optString("courseCode", "") + "  •  " + number(s.optDouble("creditHours", Double.NaN)) + " credits";
        if (!s.optString("status", "").trim().isEmpty()) meta += "  •  " + s.optString("status");
        info.addView(text(meta, 11, GREY, false));
        row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));
        TextView grade = text(s.optString("grade", "--"), 20, BLUE, true);
        grade.setPadding(dp(8), 0, 0, 0);
        row.addView(grade);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(6);
        parent.addView(row, p);
    }

    private void addMetric(LinearLayout parent, String title, String value, int color, String bg, boolean second) {
        LinearLayout metric = new LinearLayout(this);
        metric.setOrientation(LinearLayout.VERTICAL);
        metric.setGravity(Gravity.CENTER);
        metric.setPadding(dp(8), dp(12), dp(8), dp(12));
        metric.setBackground(rounded(Color.parseColor(bg), 10));
        metric.addView(text(title, 12, color, false));
        metric.addView(text(value, 28, color, true));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, -2, 1);
        if (second) p.setMarginStart(dp(8));
        parent.addView(metric, p);
    }

    private LinearLayout card() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(14), dp(14), dp(14));
        box.setBackground(rounded(Color.WHITE, 12));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(10);
        box.setLayoutParams(p);
        return box;
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setText(value);
        tv.setTextSize(size);
        tv.setTextColor(color);
        if (bold) tv.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return tv;
    }

    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(radius));
        return d;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private static String format(double value) {
        return Double.isNaN(value) ? "--" : String.format(Locale.ENGLISH, "%.2f", value);
    }

    private static String number(double value) {
        if (Double.isNaN(value) || value < 0) return "--";
        return value == Math.rint(value) ? String.format(Locale.ENGLISH, "%.0f", value)
                : String.format(Locale.ENGLISH, "%.1f", value);
    }
}
