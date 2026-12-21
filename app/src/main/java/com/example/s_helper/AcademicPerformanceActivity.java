package com.example.s_helper;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Locale;

public class AcademicPerformanceActivity extends AppCompatActivity {
    private TextView tvLatestGPA, tvOverallCGPA, tvLatestSemester, tvPerformanceAnalysis;
    private PerformanceTrendView performanceTrend;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_academic_performance);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        tvLatestGPA = findViewById(R.id.tvLatestGPA);
        tvOverallCGPA = findViewById(R.id.tvOverallCGPA);
        tvLatestSemester = findViewById(R.id.tvLatestSemester);
        tvPerformanceAnalysis = findViewById(R.id.tvPerformanceAnalysis);
        performanceTrend = findViewById(R.id.performanceTrend);
        findViewById(R.id.btnBack).setOnClickListener(v -> finish());
        findViewById(R.id.btnUploadResults).setOnClickListener(v ->
                startActivity(new Intent(this, CourseworkOCRActivity.class)));
        findViewById(R.id.btnTargetPlanner).setOnClickListener(v ->
                startActivity(new Intent(this, SemesterTargetActivity.class)));
        findViewById(R.id.btnCalculator).setOnClickListener(v ->
                startActivity(new Intent(this, FinalResultActivity.class)));
        findViewById(R.id.btnSemesterHistory).setOnClickListener(v ->
                startActivity(new Intent(this, SemesterHistoryActivity.class)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAcademicResults();
    }

    private void loadAcademicResults() {
        try {
            ArrayList<JSONObject> results = SemesterHistoryActivity.loadResults(this);
            performanceTrend.setResults(results);
            if (results.isEmpty()) {
                showEmpty("No results yet", "Upload a final result PDF to track your progress.", "#65758B");
                return;
            }
            JSONObject latest = results.get(0);
            // Display the official PNM and HPNM from the latest confirmed slip.
            // Do not calculate CGPA by averaging the uploaded GPA values.
            tvLatestGPA.setText(format(latest.getDouble("gpa")));
            tvOverallCGPA.setText(format(latest.getDouble("cgpa")));
            tvLatestSemester.setText("Semester " + latest.getInt("semester"));
            if (results.size() < 2) {
                tvPerformanceAnalysis.setText("Add another semester to compare your performance.");
                tvPerformanceAnalysis.setTextColor(Color.parseColor("#65758B"));
                return;
            }
            JSONObject previous = results.get(1);
            double difference = latest.getDouble("gpa") - previous.getDouble("gpa");
            String comparison = "\nSemester " + previous.getInt("semester") + " → Semester " + latest.getInt("semester");
            if (difference > 0.001) {
                tvPerformanceAnalysis.setText("↑ GPA improved by " + format(difference) + comparison);
                tvPerformanceAnalysis.setTextColor(Color.parseColor("#26965D"));
            } else if (difference < -0.001) {
                tvPerformanceAnalysis.setText("↓ GPA decreased by " + format(Math.abs(difference)) + comparison);
                tvPerformanceAnalysis.setTextColor(Color.parseColor("#D32F2F"));
            } else {
                tvPerformanceAnalysis.setText("Your GPA remains unchanged." + comparison);
                tvPerformanceAnalysis.setTextColor(Color.parseColor("#0866DC"));
            }
        } catch (JSONException e) {
            showEmpty("Results unavailable", "Unable to load saved results.", "#D32F2F");
        }
    }

    private void showEmpty(String semester, String message, String color) {
        performanceTrend.setResults(new ArrayList<JSONObject>());
        tvLatestGPA.setText("--");
        tvOverallCGPA.setText("--");
        tvLatestSemester.setText(semester);
        tvPerformanceAnalysis.setText(message);
        tvPerformanceAnalysis.setTextColor(Color.parseColor(color));
    }

    private static String format(double value) {
        return String.format(Locale.ENGLISH, "%.2f", value);
    }
}
