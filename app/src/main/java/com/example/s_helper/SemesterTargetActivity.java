package com.example.s_helper;

import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

public class SemesterTargetActivity extends AppCompatActivity {

    TextView btnSemesterTargetBack;

    TextView tvSemesterTargetGPA;
    TextView tvProjectedGPA;
    TextView tvSemesterTargetStatus;
    TextView tvTargetTotalSubjects;
    TextView tvTargetTotalCredits;

    LinearLayout btnChangeGPAGoal;

    Spinner spinnerTargetSemester;

    ListView lvSavedTargets;

    LinearLayout layoutEmptyTargets;

    Button btnAddSemesterTarget;
    Button btnRecommendGrades;
    TextView btnCheckAKJ;
    ArrayList<JSONObject> targetList;

    SavedTargetAdapter targetAdapter;

    int selectedSemester = 1;

    double targetGPA = 3.50;

    String[] semesters = {
            "Semester 1",
            "Semester 2",
            "Semester 3",
            "Semester 4",
            "Semester 5",
            "Semester 6"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(
                getWindow(), false);

        setContentView(R.layout.activity_semester_target);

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

        // Connect XML components

        btnSemesterTargetBack =
                findViewById(R.id.btnSemesterTargetBack);

        tvSemesterTargetGPA =
                findViewById(R.id.tvSemesterTargetGPA);

        tvProjectedGPA =
                findViewById(R.id.tvProjectedGPA);

        tvSemesterTargetStatus =
                findViewById(R.id.tvSemesterTargetStatus);

        tvTargetTotalSubjects =
                findViewById(R.id.tvTargetTotalSubjects);

        tvTargetTotalCredits =
                findViewById(R.id.tvTargetTotalCredits);

        btnChangeGPAGoal =
                findViewById(R.id.btnChangeGPAGoal);

        spinnerTargetSemester =
                findViewById(R.id.spinnerTargetSemester);

        lvSavedTargets =
                findViewById(R.id.lvSavedTargets);

        layoutEmptyTargets =
                findViewById(R.id.layoutEmptyTargets);

        btnAddSemesterTarget =
                findViewById(R.id.btnAddSemesterTarget);

        btnRecommendGrades =
                findViewById(R.id.btnRecommendGrades);
        btnCheckAKJ =
                findViewById(R.id.btnCheckAKJ);


        // Create semester spinner

        ArrayAdapter<String> semesterAdapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        semesters);

        semesterAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerTargetSemester.setAdapter(semesterAdapter);

        // Create saved target list

        targetList = new ArrayList<>();

        targetAdapter = new SavedTargetAdapter(
                this,
                targetList,

                new SavedTargetAdapter.OnTargetManageListener() {

                    @Override
                    public void onManageTarget(
                            JSONObject target) {

                        showManageTargetDialog(target);
                    }
                });

        lvSavedTargets.setAdapter(targetAdapter);

        lvSavedTargets.setEmptyView(layoutEmptyTargets);

        // Automatically select latest saved semester

        selectedSemester = getLatestTargetSemester();

        if (savedInstanceState != null) {

            selectedSemester =
                    savedInstanceState.getInt(
                            "selectedSemester",
                            selectedSemester);
        }

        spinnerTargetSemester.setSelection(
                selectedSemester - 1);

        // Load saved GPA goal

        loadGPAGoal();

        // Semester selection

        spinnerTargetSemester.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        selectedSemester = position + 1;

                        loadGPAGoal();

                        loadSavedTargets();
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {

                    }
                });

        // Change GPA goal button

        btnChangeGPAGoal.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        showGPAGoalDialog();
                    }
                });

        // Add Target button

        btnAddSemesterTarget.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        Intent intent = new Intent(
                                SemesterTargetActivity.this,
                                TargetPlannerActivity.class);

                        intent.putExtra(
                                "targetSemester",
                                selectedSemester);

                        startActivity(intent);
                    }
                });
        // Recommend Grades button

        btnRecommendGrades.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        GradeRecommendation.showRecommendations(

                                SemesterTargetActivity.this,

                                targetList,

                                targetGPA,

                                new Runnable() {

                                    @Override
                                    public void run() {

                                        loadSavedTargets();
                                    }
                                });
                    }
                });

        // Check AKJ eligibility button

        btnCheckAKJ.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        AKJEligibility.checkEligibility(
                                SemesterTargetActivity.this,
                                targetList,
                                selectedSemester);
                    }
                });
        // Back button

        btnSemesterTargetBack.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        finish();
                    }
                });

        loadSavedTargets();
    }

    // Preserve selected semester

    @Override
    protected void onSaveInstanceState(Bundle outState) {

        outState.putInt(
                "selectedSemester",
                selectedSemester);

        super.onSaveInstanceState(outState);
    }

    // Refresh when returning to this page

    @Override
    protected void onResume() {

        super.onResume();

        loadGPAGoal();

        loadSavedTargets();
    }

    // Load saved GPA goal for selected semester

    private void loadGPAGoal() {

        SharedPreferences preferences =
                getSharedPreferences(
                        "GPAGoalData",
                        MODE_PRIVATE);

        targetGPA =
                preferences.getInt(
                        "semester_" + selectedSemester,
                        350) / 100.0;
    }

    // Save GPA goal for selected semester

    private void saveGPAGoal(double goal) {

        SharedPreferences preferences =
                getSharedPreferences(
                        "GPAGoalData",
                        MODE_PRIVATE);

        int goalValue =
                (int) Math.round(goal * 100);

        preferences.edit()

                .putInt(
                        "semester_" + selectedSemester,
                        goalValue)

                .apply();

        targetGPA = goalValue / 100.0;

        calculateProjectedGPA();

        Toast.makeText(
                this,
                "GPA goal updated",
                Toast.LENGTH_SHORT).show();
    }

    // Display GPA goal selection

    // Display GPA and CGPA goal selection

    private void showGPAGoalDialog() {

        String[] options = {
                "Dekan GPA Target (3.50)",
                "Perfect GPA (4.00)",
                "Custom GPA",
                "Custom CGPA Target"
        };

        new AlertDialog.Builder(this)

                .setTitle("Choose GPA Goal")

                .setItems(
                        options,

                        new DialogInterface.OnClickListener() {

                            @Override
                            public void onClick(
                                    DialogInterface dialog,
                                    int which) {

                                if (which == 0) {

                                    saveGPAGoal(3.50);

                                } else if (which == 1) {

                                    saveGPAGoal(4.00);

                                } else if (which == 2) {

                                    showCustomGPADialog();

                                } else if (which == 3) {

                                    CGPATargetPlanner.showPlanner(

                                            SemesterTargetActivity.this,

                                            selectedSemester,

                                            targetList,

                                            new CGPATargetPlanner.OnGoalSelected() {

                                                @Override
                                                public void onGoalSelected(
                                                        double requiredGPA) {

                                                    saveGPAGoal(requiredGPA);
                                                }
                                            });
                                }
                            }
                        })

                .setNegativeButton("Cancel", null)

                .show();
    }

    // Custom GPA input dialog

    private void showCustomGPADialog() {

        LinearLayout layout =
                new LinearLayout(this);

        layout.setOrientation(
                LinearLayout.VERTICAL);

        layout.setPadding(
                dp(24),
                dp(12),
                dp(24),
                dp(8));

        // Input label

        TextView label = new TextView(this);

        label.setText("Enter your desired GPA (0.00 - 4.00)");

        label.setTextSize(14);

        label.setTextColor(
                Color.parseColor("#172B45"));

        layout.addView(label);

        // GPA input

        EditText etCustomGPA =
                new EditText(this);

        etCustomGPA.setInputType(
                InputType.TYPE_CLASS_NUMBER
                        | InputType.TYPE_NUMBER_FLAG_DECIMAL);

        etCustomGPA.setSingleLine(true);

        etCustomGPA.setHint("Example: 3.80");

        etCustomGPA.setText(
                String.format(
                        Locale.ENGLISH,
                        "%.2f",
                        targetGPA));

        etCustomGPA.selectAll();

        layout.addView(etCustomGPA);

        // Create custom GPA dialog

        AlertDialog dialog =
                new AlertDialog.Builder(this)

                        .setTitle("Custom GPA Goal")

                        .setView(layout)

                        .setNegativeButton("Cancel", null)

                        .setPositiveButton("Save", null)

                        .create();

        dialog.show();

        // Validate input before closing dialog

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)

                .setOnClickListener(
                        new View.OnClickListener() {

                            @Override
                            public void onClick(View v) {

                                String input =
                                        etCustomGPA.getText()
                                                .toString().trim();

                                double customGPA;

                                try {

                                    customGPA =
                                            Double.parseDouble(input);

                                } catch (NumberFormatException e) {

                                    etCustomGPA.setError(
                                            "Enter a valid GPA");

                                    return;
                                }

                                if (Double.isNaN(customGPA)
                                        || Double.isInfinite(customGPA)
                                        || customGPA < 0.00
                                        || customGPA > 4.00) {

                                    etCustomGPA.setError(
                                            "GPA must be between 0.00 and 4.00");

                                    return;
                                }

                                if (!input.matches(
                                        "\\d+(\\.\\d{1,2})?")) {

                                    etCustomGPA.setError(
                                            "Use up to two decimal places");

                                    return;
                                }

                                saveGPAGoal(customGPA);

                                dialog.dismiss();
                            }
                        });
    }

    // Convert dp to pixels

    private int dp(int value) {

        return (int) (
                value * getResources()
                        .getDisplayMetrics().density + 0.5f);
    }

    // Find latest semester with saved targets

    private int getLatestTargetSemester() {

        JSONArray targets =
                TargetStore.getTargets(this);

        int latestSemester = 1;

        for (int i = 0; i < targets.length(); i++) {

            JSONObject target =
                    targets.optJSONObject(i);

            if (target == null) {

                continue;
            }

            int semester =
                    target.optInt("semester");

            if (semester >= 1
                    && semester <= 6
                    && semester > latestSemester) {

                latestSemester = semester;
            }
        }

        return latestSemester;
    }

    // Load targets for selected semester

    private void loadSavedTargets() {

        targetList.clear();

        JSONArray targets =
                TargetStore.getTargets(this);

        for (int i = 0; i < targets.length(); i++) {

            JSONObject target =
                    targets.optJSONObject(i);

            if (target == null) {

                continue;
            }

            int semester =
                    target.optInt("semester");

            int credits =
                    target.optInt("creditHours");

            double gradePoint =
                    target.optDouble("gradePoint", -1);

            // Validate saved information

            if (credits <= 0
                    || Double.isNaN(gradePoint)
                    || gradePoint < 0
                    || gradePoint > 4.00) {

                continue;
            }

            if (semester == selectedSemester) {

                targetList.add(target);
            }
        }

        targetAdapter.notifyDataSetChanged();

        calculateProjectedGPA();
    }

    // Calculate projected GPA

    private void calculateProjectedGPA() {

        int totalCredits = 0;

        double totalCreditPoints = 0.0;

        for (JSONObject target : targetList) {

            int credits =
                    target.optInt("creditHours");

            double gradePoint =
                    target.optDouble("gradePoint");

            totalCredits += credits;

            totalCreditPoints += credits * gradePoint;
        }

        // Display target GPA

        tvSemesterTargetGPA.setText(
                String.format(
                        Locale.ENGLISH,
                        "%.2f",
                        targetGPA));

        // Display total subjects and credits

        tvTargetTotalSubjects.setText(
                String.valueOf(targetList.size()));

        tvTargetTotalCredits.setText(
                String.valueOf(totalCredits));

        // Empty target list

        if (totalCredits == 0) {

            tvProjectedGPA.setText("--");

            tvSemesterTargetStatus.setText(
                    "Add subjects to plan your GPA.");

            tvSemesterTargetStatus.setBackgroundColor(
                    Color.WHITE);

            tvSemesterTargetStatus.setTextColor(
                    Color.parseColor("#65758B"));

            return;
        }

        // Calculate weighted GPA

        double projectedGPA =
                totalCreditPoints / totalCredits;

        // Round projected GPA to two decimal places

        double displayedGPA =
                Math.round(projectedGPA * 100) / 100.0;

        tvProjectedGPA.setText(
                String.format(
                        Locale.ENGLISH,
                        "%.2f",
                        displayedGPA));

        // Compare against GPA goal

        if (displayedGPA >= targetGPA) {

            tvSemesterTargetStatus.setText(
                    "✓ Saved targets reach your GPA goal");

            tvSemesterTargetStatus.setBackgroundColor(
                    Color.parseColor("#DDF3E7"));

            tvSemesterTargetStatus.setTextColor(
                    Color.parseColor("#26965D"));

        } else {

            double difference =
                    targetGPA - displayedGPA;

            tvSemesterTargetStatus.setText(
                    String.format(
                            Locale.ENGLISH,
                            "GPA target not reached\n"
                                    + "Remaining GPA difference: %.2f",
                            difference));

            tvSemesterTargetStatus.setBackgroundColor(
                    Color.parseColor("#FDE8E8"));

            tvSemesterTargetStatus.setTextColor(
                    Color.parseColor("#D32F2F"));
        }
    }

    // Display Edit and Delete options

    private void showManageTargetDialog(
            JSONObject target) {

        String[] options = {
                "Edit Target",
                "Delete Target"
        };

        new AlertDialog.Builder(this)

                .setTitle("Manage Target")

                .setItems(
                        options,

                        new DialogInterface.OnClickListener() {

                            @Override
                            public void onClick(
                                    DialogInterface dialog,
                                    int which) {

                                if (which == 0) {

                                    editTarget(target);

                                } else if (which == 1) {

                                    confirmDeleteTarget(target);
                                }
                            }
                        })

                .setNegativeButton("Cancel", null)

                .show();
    }

    // Open target planner for editing

    private void editTarget(JSONObject target) {

        Intent intent = new Intent(
                this,
                TargetPlannerActivity.class);

        intent.putExtra(
                "targetSemester",
                target.optInt("semester"));

        intent.putExtra(
                "editSubjectName",
                target.optString("subjectName"));

        startActivity(intent);
    }

    // Confirm before deleting

    private void confirmDeleteTarget(
            JSONObject target) {

        String subjectName =
                target.optString("subjectName");

        int semester =
                target.optInt("semester");

        new AlertDialog.Builder(this)

                .setTitle("Delete Target")

                .setMessage(
                        "Are you sure you want to delete "
                                + subjectName
                                + " from Semester "
                                + semester + "?")

                .setPositiveButton(
                        "Delete",

                        new DialogInterface.OnClickListener() {

                            @Override
                            public void onClick(
                                    DialogInterface dialog,
                                    int which) {

                                boolean deleted =
                                        TargetStore.deleteTarget(
                                                SemesterTargetActivity.this,
                                                subjectName,
                                                semester);

                                if (deleted) {

                                    Toast.makeText(
                                            SemesterTargetActivity.this,
                                            "Target deleted",
                                            Toast.LENGTH_SHORT).show();

                                    loadSavedTargets();

                                } else {

                                    Toast.makeText(
                                            SemesterTargetActivity.this,
                                            "Unable to delete target",
                                            Toast.LENGTH_SHORT).show();
                                }
                            }
                        })

                .setNegativeButton("Cancel", null)

                .show();
    }
}