package com.example.s_helper;

import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.graphics.Color;
import android.text.Editable;
import android.text.TextWatcher;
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
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;
import java.util.LinkedHashMap;
public class CGPAActivity extends AppCompatActivity {

    TextView btnBack;
    TextView tvGPA;
    TextView tvCGPA;
    TextView tvTotalSubjects;
    TextView tvTotalCredits;

    Spinner spinnerSemester;
    ListView lvSubjects;
    LinearLayout layoutEmptySubjects;

    Button btnAddSubject;
    Button btnSemesterHistory;

    ArrayList<SubjectResultClass> allSubjects;
    ArrayList<SubjectResultClass> subjectList;

    SubjectResultAdapter subjectAdapter;

    int selectedSemester = 1;

    String[] semesters = {
            "Semester 1",
            "Semester 2",
            "Semester 3",
            "Semester 4",
            "Semester 5",
            "Semester 6"
    };

    String[] grades = {
            "A+", "A", "A-",
            "B+", "B", "B-",
            "C+", "C", "C-",
            "D+", "D", "E", "E-", "F"
    };

    double[] gradePoints = {
            4.00, 4.00, 3.67,
            3.33, 3.00, 2.67,
            2.33, 2.00, 1.67,
            1.33, 1.00, 0.67, 0.33, 0.00
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(
                getWindow(), false);

        setContentView(R.layout.activity_cgpa);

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

        btnBack = findViewById(R.id.btnBack);
        tvGPA = findViewById(R.id.tvGPA);
        tvCGPA = findViewById(R.id.tvCGPA);

        tvTotalSubjects =
                findViewById(R.id.tvTotalSubjects);

        tvTotalCredits =
                findViewById(R.id.tvTotalCredits);

        spinnerSemester =
                findViewById(R.id.spinnerSemester);

        lvSubjects =
                findViewById(R.id.lvSubjects);

        layoutEmptySubjects =
                findViewById(R.id.layoutEmptySubjects);

        btnAddSubject =
                findViewById(R.id.btnAddSubject);

        btnSemesterHistory =
                findViewById(R.id.btnSemesterHistory);

        // Create subject lists

        allSubjects = new ArrayList<>();
        subjectList = new ArrayList<>();

        loadSavedSubjects();

        // Semester spinner

        ArrayAdapter<String> semesterAdapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        semesters);

        semesterAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerSemester.setAdapter(semesterAdapter);

        // Custom subject adapter

        subjectAdapter =
                new SubjectResultAdapter(
                        this,
                        subjectList,

                        new SubjectResultAdapter.OnSubjectEditListener() {

                            @Override
                            public void onEditClick(
                                    SubjectResultClass subject) {

                                showSubjectDialog(subject);
                            }
                        });

        lvSubjects.setAdapter(subjectAdapter);

        lvSubjects.setEmptyView(layoutEmptySubjects);

        // Semester selection

        spinnerSemester.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        selectedSemester = position + 1;

                        loadSemesterResults();
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {

                    }
                });

        // Add subject button

        btnAddSubject.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        showSubjectDialog(null);
                    }
                });

        // Semester history button

        btnSemesterHistory.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        Toast.makeText(
                                CGPAActivity.this,
                                "Semester History",
                                Toast.LENGTH_SHORT).show();
                    }
                });

        // Back button

        btnBack.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        finish();
                    }
                });

        loadSemesterResults();
    }

    // Convert dp to pixels

    private int dp(int value) {

        return (int) (
                value * getResources()
                        .getDisplayMetrics().density + 0.5f);
    }

    // Create input labels

    private TextView createLabel(String text) {

        TextView label = new TextView(this);

        label.setText(text);
        label.setTextSize(13);
        label.setPadding(0, dp(12), 0, dp(4));
        label.setTextColor(Color.parseColor("#172B45"));

        return label;
    }

    // Add or edit subject dialog

    private void showSubjectDialog(
            SubjectResultClass existingSubject) {

        boolean isEditing = existingSubject != null;

        int subjectSemester = isEditing
                ? existingSubject.semester
                : selectedSemester;

        LinearLayout layout = new LinearLayout(this);

        layout.setOrientation(LinearLayout.VERTICAL);

        layout.setPadding(
                dp(24), dp(8), dp(24), dp(8));

        // Subject name

        // Subject name heading and selection button

        LinearLayout subjectHeading =
                new LinearLayout(this);

        subjectHeading.setOrientation(
                LinearLayout.HORIZONTAL);

        subjectHeading.setGravity(
                android.view.Gravity.CENTER_VERTICAL);

        // Subject name label

        TextView subjectLabel =
                createLabel("Subject Name");

        subjectHeading.addView(
                subjectLabel,

                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1));

        // Choose subject button

        TextView btnChooseSubject =
                createLabel("Choose Subject ▼");

        btnChooseSubject.setTextColor(
                Color.parseColor("#0866DC"));

        btnChooseSubject.setTypeface(
                null,
                android.graphics.Typeface.BOLD);

        btnChooseSubject.setClickable(true);

        btnChooseSubject.setFocusable(true);

        subjectHeading.addView(btnChooseSubject);

        layout.addView(subjectHeading);

        EditText etSubjectName = new EditText(this);

        etSubjectName.setHint("Enter subject name");
        etSubjectName.setTextSize(14);
        etSubjectName.setSingleLine(true);

        layout.addView(etSubjectName);

        // Course code

        layout.addView(createLabel("Course Code"));

        EditText etCourseCode = new EditText(this);

        etCourseCode.setHint("Enter course code");
        etCourseCode.setTextSize(14);
        etCourseCode.setSingleLine(true);

        layout.addView(etCourseCode);
        // Open timetable subject selection

        btnChooseSubject.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        chooseTimetableSubject(
                                etSubjectName,
                                etCourseCode);
                    }
                });

        // Credit hours

        layout.addView(createLabel("Credit Hours"));

        EditText etCreditHours = new EditText(this);

        etCreditHours.setHint("Enter credit hours");
        etCreditHours.setTextSize(14);

        etCreditHours.setInputType(
                InputType.TYPE_CLASS_NUMBER);

        layout.addView(etCreditHours);

        // Grade selection

        layout.addView(createLabel("Grade"));

        Spinner spinnerGrade = new Spinner(this);

        String[] gradeOptions =
                new String[grades.length + 1];

        gradeOptions[0] = "Select Grade";

        for (int i = 0; i < grades.length; i++) {

            gradeOptions[i + 1] =
                    grades[i] + " ("

                            + String.format(
                            Locale.ENGLISH,
                            "%.2f",
                            gradePoints[i])

                            + ")";
        }

        ArrayAdapter<String> gradeAdapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        gradeOptions);

        gradeAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerGrade.setAdapter(gradeAdapter);

        layout.addView(
                spinnerGrade,
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(48)));

        // Credit points preview

        TextView tvCreditPoints = new TextView(this);

        tvCreditPoints.setText("Credit Points: 0.00");
        tvCreditPoints.setTextSize(16);

        tvCreditPoints.setPadding(
                0, dp(16), 0, dp(8));

        tvCreditPoints.setTextColor(
                Color.parseColor("#26965D"));

        layout.addView(tvCreditPoints);

        // Update credit points preview

        Runnable updatePreview = new Runnable() {

            @Override
            public void run() {

                int gradePosition =
                        spinnerGrade.getSelectedItemPosition();

                try {

                    int creditHours = Integer.parseInt(
                            etCreditHours.getText()
                                    .toString().trim());

                    if (creditHours > 0
                            && gradePosition > 0) {

                        double points =
                                creditHours *
                                        gradePoints[gradePosition - 1];

                        tvCreditPoints.setText(
                                String.format(
                                        Locale.ENGLISH,
                                        "Credit Points: %.2f",
                                        points));

                        return;
                    }

                } catch (NumberFormatException e) {

                    // Invalid or empty credit hours
                }

                tvCreditPoints.setText(
                        "Credit Points: 0.00");
            }
        };

        spinnerGrade.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        updatePreview.run();
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {

                    }
                });

        etCreditHours.addTextChangedListener(
                new TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence s,
                            int start,
                            int count,
                            int after) {

                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s,
                            int start,
                            int before,
                            int count) {

                        updatePreview.run();
                    }

                    @Override
                    public void afterTextChanged(
                            Editable s) {

                    }
                });

        // Load saved information when editing

        if (isEditing) {

            etSubjectName.setText(
                    existingSubject.subjectName);

            etCourseCode.setText(
                    existingSubject.courseCode);

            etCreditHours.setText(
                    String.valueOf(
                            existingSubject.creditHours));

            for (int i = 0; i < grades.length; i++) {

                if (grades[i].equals(
                        existingSubject.grade)) {

                    spinnerGrade.setSelection(i + 1);

                    break;
                }
            }

            updatePreview.run();
        }

        // Create dialog

        AlertDialog.Builder builder =
                new AlertDialog.Builder(this)

                        .setTitle(
                                isEditing
                                        ? "Edit Subject"
                                        : "Add Subject")

                        .setMessage(
                                "Semester " + subjectSemester)

                        .setView(layout)

                        .setNegativeButton(
                                "Cancel", null)

                        .setPositiveButton(
                                isEditing
                                        ? "Update Subject"
                                        : "Save Subject",
                                null);

        // Show delete button only when editing

        if (isEditing) {

            builder.setNeutralButton(
                    "Delete", null);
        }

        AlertDialog dialog = builder.create();

        dialog.show();

        // Delete subject button

        if (isEditing) {

            dialog.getButton(
                            AlertDialog.BUTTON_NEUTRAL)

                    .setTextColor(
                            Color.parseColor("#D32F2F"));

            dialog.getButton(
                            AlertDialog.BUTTON_NEUTRAL)

                    .setOnClickListener(
                            new View.OnClickListener() {

                                @Override
                                public void onClick(View v) {

                                    confirmDeleteSubject(
                                            existingSubject,
                                            dialog);
                                }
                            });
        }

        // Save or update subject

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)

                .setOnClickListener(
                        new View.OnClickListener() {

                            @Override
                            public void onClick(View v) {

                                String subjectName =
                                        etSubjectName.getText()
                                                .toString().trim();

                                String courseCode =
                                        etCourseCode.getText()
                                                .toString().trim()
                                                .toUpperCase(
                                                        Locale.ENGLISH);

                                String creditText =
                                        etCreditHours.getText()
                                                .toString().trim();

                                int gradePosition =
                                        spinnerGrade
                                                .getSelectedItemPosition();

                                // Validate subject name

                                if (subjectName.isEmpty()) {

                                    etSubjectName.setError(
                                            "Enter subject name");

                                    return;
                                }

                                // Validate course code

                                if (courseCode.isEmpty()) {

                                    etCourseCode.setError(
                                            "Enter course code");

                                    return;
                                }

                                // Validate credit hours

                                int creditHours;

                                try {

                                    creditHours =
                                            Integer.parseInt(
                                                    creditText);

                                } catch (NumberFormatException e) {

                                    etCreditHours.setError(
                                            "Enter valid credit hours");

                                    return;
                                }

                                if (creditHours <= 0
                                        || creditHours > 99) {

                                    etCreditHours.setError(
                                            "Enter credit hours from 1 to 99");

                                    return;
                                }

                                // Validate grade

                                if (gradePosition <= 0) {

                                    Toast.makeText(
                                            CGPAActivity.this,
                                            "Please select a grade",
                                            Toast.LENGTH_SHORT).show();

                                    return;
                                }

                                // Prevent duplicate subjects

                                for (SubjectResultClass subject
                                        : allSubjects) {

                                    if (isEditing
                                            && subject.id.equals(
                                            existingSubject.id)) {

                                        continue;
                                    }

                                    if (subject.semester
                                            == subjectSemester

                                            && subject.courseCode
                                            .equalsIgnoreCase(
                                                    courseCode)) {

                                        etCourseCode.setError(
                                                "Subject already exists");

                                        return;
                                    }
                                }

                                String grade =
                                        grades[gradePosition - 1];

                                double gradePoint =
                                        gradePoints[gradePosition - 1];

                                if (isEditing) {

                                    // Update existing subject

                                    existingSubject.subjectName =
                                            subjectName;

                                    existingSubject.courseCode =
                                            courseCode;

                                    existingSubject.creditHours =
                                            creditHours;

                                    existingSubject.grade =
                                            grade;

                                    existingSubject.gradePoint =
                                            gradePoint;

                                } else {

                                    // Create new subject

                                    SubjectResultClass subject =
                                            new SubjectResultClass(

                                                    UUID.randomUUID()
                                                            .toString(),

                                                    subjectName,
                                                    courseCode,
                                                    grade,
                                                    subjectSemester,
                                                    creditHours,
                                                    gradePoint);

                                    allSubjects.add(subject);
                                }

                                // Save and refresh results

                                saveSubjects();

                                loadSemesterResults();

                                dialog.dismiss();

                                Toast.makeText(
                                        CGPAActivity.this,

                                        isEditing
                                                ? "Subject updated successfully"
                                                : "Subject added successfully",

                                        Toast.LENGTH_SHORT).show();
                            }
                        });
    }

    // Delete subject confirmation

    private void confirmDeleteSubject(
            SubjectResultClass subject,
            AlertDialog editDialog) {

        new AlertDialog.Builder(this)

                .setTitle("Delete Subject?")

                .setMessage(
                        "Are you sure you want to delete "
                                + subject.subjectName

                                + "?\n\nYour GPA and CGPA "
                                + "will be recalculated.")

                .setNegativeButton(
                        "Cancel", null)

                .setPositiveButton(
                        "Delete",

                        new DialogInterface.OnClickListener() {

                            @Override
                            public void onClick(
                                    DialogInterface dialog,
                                    int which) {

                                allSubjects.remove(subject);

                                saveSubjects();

                                loadSemesterResults();

                                editDialog.dismiss();

                                Toast.makeText(
                                        CGPAActivity.this,
                                        "Subject deleted successfully",
                                        Toast.LENGTH_SHORT).show();
                            }
                        })

                .show();
    }

    // Display selected semester subjects

    private void loadSemesterResults() {

        subjectList.clear();

        for (SubjectResultClass subject : allSubjects) {

            if (subject.semester == selectedSemester) {

                subjectList.add(subject);
            }
        }

        subjectAdapter.notifyDataSetChanged();

        updateSummary();
    }

    // Calculate GPA and CGPA

    private void updateSummary() {

        int semesterCredits = 0;
        int semesterSubjects = 0;

        double semesterPoints = 0.0;

        int totalCredits = 0;
        double totalPoints = 0.0;

        for (SubjectResultClass subject : allSubjects) {

            // Cumulative results

            totalCredits += subject.creditHours;

            totalPoints += subject.getCreditPoints();

            // Selected semester results

            if (subject.semester == selectedSemester) {

                semesterSubjects++;

                semesterCredits += subject.creditHours;

                semesterPoints += subject.getCreditPoints();
            }
        }

        // Calculate GPA

        double gpa = 0.0;

        if (semesterCredits > 0) {

            gpa = semesterPoints / semesterCredits;
        }

        // Calculate CGPA

        double cgpa = 0.0;

        if (totalCredits > 0) {

            cgpa = totalPoints / totalCredits;
        }

        // Display GPA

        tvGPA.setText(
                String.format(
                        Locale.ENGLISH,
                        "%.2f",
                        gpa));

        // Display CGPA

        tvCGPA.setText(
                String.format(
                        Locale.ENGLISH,
                        "%.2f",
                        cgpa));

        tvTotalSubjects.setText(
                String.valueOf(semesterSubjects));

        tvTotalCredits.setText(
                String.valueOf(semesterCredits));
    }

    // Save subject results

    private void saveSubjects() {

        JSONArray subjectArray = new JSONArray();

        try {

            for (SubjectResultClass subject
                    : allSubjects) {

                JSONObject object = new JSONObject();

                object.put("id", subject.id);

                object.put(
                        "subjectName",
                        subject.subjectName);

                object.put(
                        "courseCode",
                        subject.courseCode);

                object.put(
                        "grade",
                        subject.grade);

                object.put(
                        "semester",
                        subject.semester);

                object.put(
                        "creditHours",
                        subject.creditHours);

                object.put(
                        "gradePoint",
                        subject.gradePoint);

                subjectArray.put(object);
            }

            SharedPreferences preferences =
                    getSharedPreferences(
                            "CGPAData",
                            MODE_PRIVATE);

            preferences.edit()

                    .putString(
                            "subjects",
                            subjectArray.toString())

                    .apply();

        } catch (JSONException e) {

            android.util.Log.e(
                    "CGPAActivity",
                    "Unable to save subjects",
                    e);
        }
    }

    // Load saved subject results

    private void loadSavedSubjects() {

        SharedPreferences preferences =
                getSharedPreferences(
                        "CGPAData",
                        MODE_PRIVATE);

        String savedSubjects =
                preferences.getString(
                        "subjects", "[]");

        allSubjects.clear();

        try {

            JSONArray subjectArray =
                    new JSONArray(savedSubjects);

            for (int i = 0;
                 i < subjectArray.length();
                 i++) {

                JSONObject object =
                        subjectArray.getJSONObject(i);

                SubjectResultClass subject =
                        new SubjectResultClass(

                                object.optString("id"),

                                object.optString("subjectName"),

                                object.optString("courseCode"),

                                object.optString("grade"),

                                object.optInt("semester"),

                                object.optInt("creditHours"),

                                object.optDouble(
                                        "gradePoint", 0.0));

                allSubjects.add(subject);
            }

        } catch (JSONException e) {

            android.util.Log.e(
                    "CGPAActivity",
                    "Unable to load subjects",
                    e);
        }
    }


    // Choose subject from confirmed SPMP OCR results
    // If no OCR results exist, use timetable as fallback.

    private void chooseTimetableSubject(
            EditText etSubjectName,
            EditText etCourseCode) {

        LinkedHashMap<String, String> ocrSubjects =
                getConfirmedOCRSubjects();

        boolean fromOCR = !ocrSubjects.isEmpty();

        // Use a final variable to avoid Java inner class errors
        final LinkedHashMap<String, String> availableSubjects;

        if (fromOCR) {

            availableSubjects = ocrSubjects;

        } else {

            availableSubjects = getTimetableSubjects();
        }

        if (availableSubjects.isEmpty()) {

            Toast.makeText(
                    this,
                    "No confirmed subjects found for Semester "
                            + selectedSemester
                            + ". Please confirm SPMP results first.",
                    Toast.LENGTH_LONG
            ).show();

            return;
        }

        final ArrayList<String> courseCodes =
                new ArrayList<>(availableSubjects.keySet());

        TimetableSubjectAdapter adapter =
                new TimetableSubjectAdapter(
                        this,
                        courseCodes,
                        availableSubjects
                );

        String dialogTitle = fromOCR
                ? "Choose SPMP Subject"
                : "Choose Timetable Subject";

        new AlertDialog.Builder(this)

                .setTitle(dialogTitle)

                .setAdapter(
                        adapter,

                        new DialogInterface.OnClickListener() {

                            @Override
                            public void onClick(
                                    DialogInterface dialog,
                                    int which) {

                                String selectedCode =
                                        courseCodes.get(which);

                                String selectedSubject =
                                        availableSubjects.get(selectedCode);

                                etSubjectName.setText(selectedSubject);

                                etCourseCode.setText(selectedCode);
                            }
                        }
                )

                .setNegativeButton("Cancel", null)

                .show();
    }

    // Retrieve confirmed subjects from SPMP Coursework OCR

    private LinkedHashMap<String, String>
    getConfirmedOCRSubjects() {

        LinkedHashMap<String, String> subjects =
                new LinkedHashMap<>();

        SharedPreferences preferences =
                getSharedPreferences(
                        "SHelperAcademic",
                        MODE_PRIVATE);

        // Retrieve results for the selected CGPA semester

        String key =
                "confirmed_subjects_semester_"
                        + selectedSemester;

        String savedData =
                preferences.getString(key, "[]");

        try {

            JSONArray subjectArray =
                    new JSONArray(savedData);

            for (int i = 0;
                 i < subjectArray.length();
                 i++) {

                JSONObject subject =
                        subjectArray.getJSONObject(i);

                String courseCode =
                        subject.optString(
                                        "courseCode", "")
                                .trim()
                                .toUpperCase(Locale.ENGLISH);

                String subjectName =
                        subject.optString(
                                        "subjectName", "")
                                .trim();

                if (!courseCode.isEmpty()
                        && !subjectName.isEmpty()
                        && !subjects.containsKey(courseCode)) {

                    subjects.put(
                            courseCode,
                            subjectName);
                }
            }

        } catch (JSONException e) {

            android.util.Log.e(
                    "CGPAActivity",
                    "Unable to retrieve SPMP subjects",
                    e);
        }

        return subjects;
    }
    // Retrieve subjects from confirmed timetable

    private LinkedHashMap<String, String> getTimetableSubjects() {

        LinkedHashMap<String, String> subjects =
                new LinkedHashMap<>();

        SharedPreferences preferences =
                getSharedPreferences(
                        "TimetableData",
                        MODE_PRIVATE);

        String timetable =
                preferences.getString(
                        "timetable", "");

        String subjectName = "";

        String[] lines = timetable.split("\\r?\\n");

        for (String line : lines) {

            line = line.trim();

            // Extract subject name

            if (line.startsWith("Subject:")) {

                String fullSubject =
                        line.substring(
                                "Subject:".length()).trim();

                // Separate subject name from teaching hours

                String[] subjectParts =
                        TimetableClass.splitSubjectAndComponent(
                                fullSubject);

                subjectName = subjectParts[0];

            } else if (line.startsWith("Course:")) {

                String courseCode =
                        line.substring(
                                        "Course:".length())
                                .trim()
                                .toUpperCase(Locale.ENGLISH);

                // Ignore PA and duplicate subjects

                if (!subjectName.isEmpty()
                        && !courseCode.isEmpty()
                        && !courseCode.equals("PA")
                        && !subjects.containsKey(courseCode)) {

                    subjects.put(
                            courseCode,
                            subjectName);
                }

                subjectName = "";
            }
        }

        return subjects;
    }
}