package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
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
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;

public class TargetPlannerActivity extends AppCompatActivity {

    private EditText etTargetSubject, etPBMarks, etPBWeight;
    private Spinner spinnerTargetGrade;
    private LinearLayout layoutTargetResult;
    private TextView tvRequiredLabel, tvRequiredMarks, tvTargetStatus;
    private int targetSemester;
    private String selectedSubjectName = "";
    private String selectedCourseCode = "";
    private int selectedSubjectSemester = 0;
    private boolean targetAchievable;
    private double savedRequiredMarks;
    private String ownerUid, editingName, editingRevision;
    private int editingSemester;
    private Button saveButton;
    private boolean saving;

    private final String[] targetGrades = {
            "A+ (4.00)", "A (4.00)", "A- (3.67)", "B+ (3.33)",
            "B (3.00)", "B- (2.67)", "C+ (2.33)", "C (2.00)",
            "C- (1.67)", "D+ (1.33)", "D (1.00)"
    };

    // Existing planner assumptions; verify against applicable course regulations.
    private final double[] targetMarks = {90, 80, 75, 70, 65, 60, 55, 50, 47, 44, 40};
    private final double[] gradePoints = {4, 4, 3.67, 3.33, 3, 2.67, 2.33, 2, 1.67, 1.33, 1};
    private static final double MIN_PB = 40.0;
    private static final double MIN_EXAM = 20.0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ownerUid = AssignmentStore.uid();
        if (ownerUid == null) { finish(); return; }
        TargetStore.start(this);
        AcademicDataStore.start(this, AcademicDataStore.Kind.COURSEWORK);
        TimetableStore.start(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_target_planner);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        TextView back = findViewById(R.id.btnTargetBack);
        TextView choose = findViewById(R.id.btnChooseTargetSubject);
        etTargetSubject = findViewById(R.id.etTargetSubject);
        etPBMarks = findViewById(R.id.etPBMarks);
        etPBWeight = findViewById(R.id.etPBWeight);
        spinnerTargetGrade = findViewById(R.id.spinnerTargetGrade);
        Button calculate = findViewById(R.id.btnCalculateTarget);
        Button save = findViewById(R.id.btnSaveTarget);
        saveButton = save;
        layoutTargetResult = findViewById(R.id.layoutTargetResult);
        tvRequiredLabel = findViewById(R.id.tvRequiredLabel);
        tvRequiredMarks = findViewById(R.id.tvRequiredMarks);
        tvTargetStatus = findViewById(R.id.tvTargetStatus);

        targetSemester = getIntent().getIntExtra("targetSemester", 0);
        if (targetSemester < 1 || targetSemester > 6) targetSemester = 0;
        editingName = getIntent().getStringExtra("editSubjectName");
        editingSemester = targetSemester;
        editingRevision = TargetStore.revision(this, editingSemester);
        if (savedInstanceState != null && editingName != null)
            editingRevision = savedInstanceState.getString("editingRevision");
        if (editingName != null && !TargetStore.hasSnapshot(this)) {
            Toast.makeText(this, "Wait for saved targets to sync and reopen the editor.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        ArrayAdapter<String> gradeAdapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, targetGrades);
        gradeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerTargetGrade.setAdapter(gradeAdapter);
        spinnerTargetGrade.setSelection(1);

        if (savedInstanceState != null) {
            targetSemester = savedInstanceState.getInt("plannerSemester", targetSemester);
            selectedSubjectName = savedInstanceState.getString("plannerSubject", "");
            selectedCourseCode = savedInstanceState.getString("plannerCode", "");
            selectedSubjectSemester = savedInstanceState.getInt("plannerSubjectSemester", 0);
        } else {
            loadExistingTarget();
        }

        // Any form edit invalidates the old result.
        android.text.TextWatcher watcher = new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                invalidateResult();
            }
            @Override public void afterTextChanged(android.text.Editable s) {}
        };
        etTargetSubject.addTextChangedListener(watcher);
        etPBMarks.addTextChangedListener(watcher);
        etPBWeight.addTextChangedListener(watcher);
        spinnerTargetGrade.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                invalidateResult();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {
                invalidateResult();
            }
        });

        back.setOnClickListener(v -> finish());
        choose.setOnClickListener(v -> {
            if (targetSemester > 0) {
                chooseSubject(targetSemester);
            } else {
                chooseSemester("Choose Subject for Semester", semester -> chooseSubject(semester));
            }
        });
        calculate.setOnClickListener(v -> calculateTarget());
        save.setOnClickListener(v -> {
            if (saving || !AssignmentStore.isCurrent(ownerUid)) return;
            if (!TargetStore.ready(this)) {
                Toast.makeText(this, "Wait for Firebase to sync before saving.", Toast.LENGTH_LONG).show();
                return;
            }
            if (!calculateTarget()) return;
            if (targetSemester > 0) {
                prepareSave(targetSemester);
            } else {
                chooseSemester("Save Target for Semester", semester -> prepareSave(semester));
            }
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (!AssignmentStore.isCurrent(ownerUid)) { finish(); return; }
        TargetStore.start(this);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("plannerSemester", targetSemester);
        outState.putString("editingRevision", editingRevision);
        outState.putString("plannerSubject", selectedSubjectName);
        outState.putString("plannerCode", selectedCourseCode);
        outState.putInt("plannerSubjectSemester", selectedSubjectSemester);
    }

    private void invalidateResult() {
        targetAchievable = false;
        savedRequiredMarks = 0;
        layoutTargetResult.setVisibility(View.GONE);
    }

    // Reuse existing stored targets when the dashboard opens its Edit action.
    private void loadExistingTarget() {
        String name = getIntent().getStringExtra("editSubjectName");
        if (name == null || targetSemester == 0) return;
        JSONArray targets = TargetStore.getTargets(this);
        if (targets == null) return;
        for (int i = 0; i < targets.length(); i++) {
            JSONObject item = targets.optJSONObject(i);
            if (item == null || item.optInt("semester") != targetSemester
                    || !sameName(name, item.optString("subjectName"))) continue;
            selectedSubjectName = item.optString("subjectName");
            selectedCourseCode = item.optString("courseCode");
            selectedSubjectSemester = targetSemester;
            etTargetSubject.setText(selectedSubjectName);
            etPBMarks.setText(item.optString("pbMarks", ""));
            etPBWeight.setText(item.optString("pbWeight", ""));
            for (int g = 0; g < targetGrades.length; g++) {
                if (targetGrades[g].equals(item.optString("targetGrade"))) {
                    spinnerTargetGrade.setSelection(g);
                    break;
                }
            }
            break;
        }
    }

    // Timetable is the primary source. No SPMP upload is needed.
    private LinkedHashMap<String, String> getTimetableSubjects(int semester) {
        LinkedHashMap<String, String> result = new LinkedHashMap<>();
        SharedPreferences prefs = TimetableStore.preferences(this);
        String timetable = prefs.getString("timetable_semester_" + semester, "");
        if ((timetable == null || timetable.trim().isEmpty())
                && ("Semester " + semester).equals(prefs.getString("selectedSemester", ""))) {
            timetable = prefs.getString("timetable", "");
        }
        if (timetable == null) return result;
        String name = "";
        for (String raw : timetable.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.regionMatches(true, 0, "Subject:", 0, 8)) {
                String[] parts = TimetableClass.splitSubjectAndComponent(line.substring(8).trim());
                name = parts.length > 0 ? parts[0].trim() : "";
            } else if (line.regionMatches(true, 0, "Course:", 0, 7)) {
                String code = line.substring(7).trim().toUpperCase(Locale.ROOT);
                if (!name.isEmpty() && !code.isEmpty() && !code.equals("PA")) result.put(code, name);
                name = "";
            }
        }
        return result;
    }

    // Optional SPMP data: use only records for the same semester.
    private JSONArray getConfirmedSubjects(int semester) {
        try {
            return AcademicDataStore.subjects(this, AcademicDataStore.Kind.COURSEWORK, semester);
        } catch (JSONException e) {
            return new JSONArray();
        }
    }

    private void chooseSubject(int semester) {
        LinkedHashMap<String, String> subjects = getTimetableSubjects(semester);
        JSONArray confirmed = getConfirmedSubjects(semester);
        for (int i = 0; i < confirmed.length(); i++) {
            JSONObject item = confirmed.optJSONObject(i);
            if (item == null) continue;
            String code = item.optString("courseCode", "").trim().toUpperCase(Locale.ROOT);
            String name = item.optString("subjectName", "").trim();
            if (!code.isEmpty() && !name.isEmpty() && !subjects.containsKey(code)) subjects.put(code, name);
        }
        if (subjects.isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Choose Subject")
                    .setMessage("No saved subjects for Semester " + semester
                            + ". You can enter the subject name manually. No upload is required.")
                    .setPositiveButton("Enter Manually", (d, w) -> focusManualSubject(semester))
                    .setNegativeButton("Cancel", null).show();
            return;
        }
        ArrayList<String> codes = new ArrayList<>(subjects.keySet());
        TimetableSubjectAdapter adapter = new TimetableSubjectAdapter(this, codes, subjects);
        new AlertDialog.Builder(this)
                .setTitle("Choose Subject - Semester " + semester)
                .setAdapter(adapter, (d, which) -> {
                    targetSemester = semester;
                    selectedSubjectSemester = semester;
                    selectedCourseCode = codes.get(which);
                    selectedSubjectName = subjects.get(selectedCourseCode);
                    etTargetSubject.setText(selectedSubjectName);
                    etTargetSubject.setError(null);

                    // Import confirmed PB for this course and semester only.
                    // Keep the field editable so students can correct OCR errors.
                    Double importedPB = findConfirmedPB(confirmed, selectedCourseCode);
                    etPBMarks.setText(importedPB == null ? "" :
                            String.format(Locale.ENGLISH, "%.2f", importedPB));
                    etPBMarks.setError(null);

                    // Assessment weightings are course-specific, not the PB score.
                    etPBWeight.setText("");
                    invalidateResult();
                })
                .setNeutralButton("Enter Manually", (d, w) -> focusManualSubject(semester))
                .setNegativeButton("Cancel", null).show();
    }

    // A missing or invalid OCR mark is not the same as zero marks.
    private Double findConfirmedPB(JSONArray records, String courseCode) {
        Double found = null;
        if (courseCode == null || courseCode.trim().isEmpty()) return null;

        for (int i = 0; i < records.length(); i++) {
            JSONObject item = records.optJSONObject(i);
            if (item == null || !courseCode.trim().equalsIgnoreCase(
                    item.optString("courseCode", "").trim())) continue;

            double pb = item.optDouble("pbPercentage", Double.NaN);
            if (Double.isNaN(pb) || Double.isInfinite(pb) || pb < 0 || pb > 100) {
                continue;
            }

            // Do not automatically choose between conflicting duplicate records.
            if (found != null && Math.abs(found - pb) > 0.000001) return null;
            found = pb;
        }
        return found;
    }

    private void focusManualSubject(int semester) {
        targetSemester = semester;
        selectedCourseCode = "";
        selectedSubjectName = "";
        selectedSubjectSemester = 0;
        etTargetSubject.requestFocus();
        etTargetSubject.post(() -> {
            InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (manager != null) manager.showSoftInput(etTargetSubject, InputMethodManager.SHOW_IMPLICIT);
        });
    }

    // Calculation never requires credit hours, a timetable, or an SPMP upload.
    private boolean calculateTarget() {
        invalidateResult();
        if (etTargetSubject.getText().toString().trim().isEmpty()) {
            etTargetSubject.setError("Enter or choose a subject");
            return false;
        }
        Double pb = readNumber(etPBMarks, 0, 100, "Enter coursework marks from 0 to 100");
        Double weight = readNumber(etPBWeight, 0, 100, "Enter PB weighting above 0 up to 100");
        if (pb == null || weight == null) return false;
        if (weight <= 0) {
            etPBWeight.setError("Enter PB weighting above 0");
            return false;
        }
        int grade = spinnerTargetGrade.getSelectedItemPosition();
        if (grade < 0 || grade >= targetGrades.length) return false;
        layoutTargetResult.setVisibility(View.VISIBLE);
        if (pb < MIN_PB) {
            showResult("Coursework Requirement", "--", false, "PB below assumed minimum (40%)");
        } else if (weight == 100) {
            boolean achieved = pb >= targetMarks[grade];
            savedRequiredMarks = 0;
            showResult("Coursework Result", percent(pb), achieved,
                    achieved ? "Target achieved" : "Target not achieved");
        } else {
            double finalWeight = 100 - weight;
            double contribution = pb * weight / 100.0;
            double required = (targetMarks[grade] - contribution) / (finalWeight / 100.0);
            required = Math.max(MIN_EXAM, required);
            required = Math.ceil(required * 100 - 0.0000001) / 100.0;
            savedRequiredMarks = required;
            boolean achievable = required <= 100;
            showResult("Required Final Exam Marks", percent(required), achievable,
                    achievable ? "Target achievable" : "Target not achievable");
        }
        hideKeyboard();
        return targetAchievable;
    }

    private Double readNumber(EditText input, double min, double max, String error) {
        try {
            double number = Double.parseDouble(input.getText().toString().trim());
            if (!Double.isNaN(number) && !Double.isInfinite(number) && number >= min && number <= max) {
                input.setError(null);
                return number;
            }
        } catch (NumberFormatException ignored) {}
        input.setError(error);
        return null;
    }

    private String percent(double value) { return String.format(Locale.ENGLISH, "%.2f%%", value); }

    private void showResult(String title, String value, boolean achievable, String message) {
        targetAchievable = achievable;
        int color = Color.parseColor(achievable ? "#26965D" : "#D32F2F");
        tvRequiredLabel.setText(title);
        tvRequiredMarks.setText(value);
        tvRequiredMarks.setTextColor(color);
        tvTargetStatus.setText(message);
        tvTargetStatus.setTextColor(color);
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view == null) return;
        InputMethodManager manager = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (manager != null) manager.hideSoftInputFromWindow(view.getWindowToken(), 0);
        view.clearFocus();
    }

    private interface SemesterAction { void run(int semester); }

    private void chooseSemester(String title, SemesterAction action) {
        String[] semesters = {"Semester 1", "Semester 2", "Semester 3", "Semester 4", "Semester 5", "Semester 6"};
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(semesters, (d, which) -> action.run(which + 1))
                .setNegativeButton("Cancel", null).show();
    }

    private boolean sameName(String first, String second) {
        return first.trim().replaceAll("\\s+", " ").equalsIgnoreCase(second.trim().replaceAll("\\s+", " "));
    }

    private String getCourseCode(int semester, String name) {
        if (selectedSubjectSemester == semester && sameName(name, selectedSubjectName)) return selectedCourseCode;
        String result = "";
        for (java.util.Map.Entry<String, String> entry : getTimetableSubjects(semester).entrySet()) {
            if (sameName(name, entry.getValue())) {
                if (!result.isEmpty() && !result.equals(entry.getKey())) return "";
                result = entry.getKey();
            }
        }
        return result;
    }

    private int validCredits(double value) {
        return value >= 1 && value <= 99 && value == Math.floor(value) ? (int) value : 0;
    }

    private int findCredits(int semester, String code, String name) {
        JSONArray records = getConfirmedSubjects(semester);
        int found = 0;
        for (int i = 0; i < records.length(); i++) {
            JSONObject item = records.optJSONObject(i);
            if (item == null) continue;
            boolean matches = !code.isEmpty() ? code.equalsIgnoreCase(item.optString("courseCode").trim())
                    : sameName(name, item.optString("subjectName"));
            if (!matches) continue;
            int credits = validCredits(item.optDouble("creditHours", 0));
            if (credits == 0) continue;
            if (found != 0 && found != credits) return 0;
            found = credits;
        }
        return found;
    }

    private void prepareSave(int semester) {
        if (saving || !AssignmentStore.isCurrent(ownerUid) || !calculateTarget()) return;
        if (!TargetStore.ready(this)) {
            Toast.makeText(this, "Wait for Firebase to sync before saving.", Toast.LENGTH_LONG).show();
            return;
        }
        final String expectedRevision = editingName != null && semester == editingSemester
                ? editingRevision : TargetStore.revision(this, semester);
        String name = etTargetSubject.getText().toString().trim();
        String code = getCourseCode(semester, name);
        int credits = findCredits(semester, code, name);
        if (credits > 0) {
            saveTarget(semester, code, credits, expectedRevision, null);
            return;
        }
        // Only needed for projected GPA, not the exam target calculation.
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setHint("Enter Credit Hours");
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (24 * getResources().getDisplayMetrics().density);
        box.setPadding(padding, 0, padding, 0);
        box.addView(input);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Credit Hours")
                .setView(box).setPositiveButton("Save Target", null)
                .setNegativeButton("Cancel", null).create();
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            Double number = readNumber(input, 1, 99, "Enter valid credit hours (1-99)");
            int entered = number == null ? 0 : validCredits(number);
            if (entered == 0) {
                input.setError("Enter valid whole credit hours (1-99)");
                return;
            }
            saveTarget(semester, code, entered, expectedRevision, dialog);
        });
    }

    private void saveTarget(int semester, String code, int credits, String expectedRevision, AlertDialog creditDialog) {
        if (saving || !AssignmentStore.isCurrent(ownerUid) || credits < 1 || credits > 99 || !calculateTarget()) return;
        try {
            String name = etTargetSubject.getText().toString().trim();
            double pb = Double.parseDouble(etPBMarks.getText().toString().trim());
            double weight = Double.parseDouble(etPBWeight.getText().toString().trim());
            int grade = spinnerTargetGrade.getSelectedItemPosition();
            JSONObject target = new JSONObject();
            target.put("subjectName", name);
            target.put("courseCode", code);
            target.put("semester", semester);
            target.put("creditHours", credits);
            target.put("pbMarks", pb);
            target.put("pbWeight", weight);
            target.put("finalWeight", 100 - weight);
            target.put("targetGrade", targetGrades[grade]);
            target.put("gradePoint", gradePoints[grade]);
            target.put("creditPoints", credits * gradePoints[grade]);
            target.put("requiredExamMarks", savedRequiredMarks);
            target.put("timestamp", System.currentTimeMillis());
            saving = true;
            saveButton.setEnabled(false);
            saveButton.setText("Saving...");
            if (creditDialog != null) {
                creditDialog.setCancelable(false);
                creditDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                creditDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
            }
            String original = semester == editingSemester ? editingName : null;
            TargetStore.saveTarget(this, ownerUid, target, expectedRevision, original)
                    .addOnCompleteListener(task -> {
                        saving = false;
                        if (!AssignmentStore.isCurrent(ownerUid) || isFinishing() || isDestroyed()) return;
                        saveButton.setEnabled(true);
                        saveButton.setText("Save Target");
                        if (creditDialog != null && creditDialog.isShowing()) {
                            creditDialog.setCancelable(true);
                            creditDialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
                            creditDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);
                        }
                        if (task.isSuccessful()) {
                            if (creditDialog != null) creditDialog.dismiss();
                            Toast.makeText(this, "Target saved and synced for Semester " + semester,
                                    Toast.LENGTH_SHORT).show();
                            finish();
                        } else {
                            Toast.makeText(this, TargetStore.errorMessage(task.getException()), Toast.LENGTH_LONG).show();
                        }
                    });
        } catch (JSONException | NumberFormatException e) {
            android.util.Log.e("TargetPlannerActivity", "Unable to save target", e);
            Toast.makeText(this, "Unable to prepare target", Toast.LENGTH_SHORT).show();
        }
    }
}
