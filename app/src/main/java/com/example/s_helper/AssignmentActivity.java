
package com.example.s_helper;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Spinner;
import android.widget.Toast;
import android.widget.DatePicker;
import android.widget.TimePicker;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.TimeZone;
import java.util.Locale;
import java.util.UUID;
import java.text.SimpleDateFormat;

public class AssignmentActivity extends AppCompatActivity {

    Spinner spinnerSubject, spinnerAssignmentType;

    EditText etManualSubject, etCourseCode;
    EditText etAssignmentTitle, etAssignmentNotes;

    Button btnDueDate, btnDueTime;
    Button btnSaveAssignment, btnBack;
    Button btnDeleteAssignment;

    TextView tvAssignmentPageTitle;


    ArrayList<String> subjectNames = new ArrayList<>();
    ArrayList<String> courseCodes = new ArrayList<>();

    SharedPreferences preferences;

    String assignmentId;

    boolean isEditing = false;

    JSONObject existingAssignment;

    Calendar deadline = Calendar.getInstance(
            TimeZone.getTimeZone("Asia/Kuala_Lumpur"));

    boolean dateSelected = false;
    boolean timeSelected = false;

    // Assignment types

    String[] assignmentTypes = {
            "Select Assignment Type",
            "Practical Work (PW)",
            "Problem-Based Assignment (PBA)",
            "Case Study",
            "Other"
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);

        WindowCompat.setDecorFitsSystemWindows(
                getWindow(), false);

        setContentView(R.layout.activity_assignment);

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

        tvAssignmentPageTitle =
                findViewById(R.id.tvAssignmentPageTitle);

        spinnerSubject =
                findViewById(R.id.spinnerSubject);

        spinnerAssignmentType =
                findViewById(R.id.spinnerAssignmentType);

        etManualSubject =
                findViewById(R.id.etManualSubject);

        etCourseCode =
                findViewById(R.id.etCourseCode);

        etAssignmentTitle =
                findViewById(R.id.etAssignmentTitle);

        etAssignmentNotes =
                findViewById(R.id.etAssignmentNotes);

        btnDueDate =
                findViewById(R.id.btnDueDate);

        btnDueTime =
                findViewById(R.id.btnDueTime);

        btnSaveAssignment =
                findViewById(R.id.btnSaveAssignment);

        btnBack =
                findViewById(R.id.btnBack);

        btnDeleteAssignment =
                findViewById(R.id.btnDeleteAssignment);


        // Connect local assignment storage

        preferences = getSharedPreferences(
                "AssignmentData", MODE_PRIVATE);

        // Check whether adding or editing

        assignmentId =
                getIntent().getStringExtra("assignmentId");

        isEditing = assignmentId != null;

        if (isEditing) {

            existingAssignment = findAssignment();

            if (existingAssignment == null) {

                Toast.makeText(
                        this,
                        "Assignment not found",
                        Toast.LENGTH_SHORT).show();

                finish();

                return;
            }
        }

        // Set default deadline time

        deadline.set(Calendar.HOUR_OF_DAY, 23);

        deadline.set(Calendar.MINUTE, 59);

        deadline.set(Calendar.SECOND, 0);

        deadline.set(Calendar.MILLISECOND, 0);

        // Load dropdown information

        loadSubjects();

        loadAssignmentTypes();

        // Subject selection

        spinnerSubject.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        selectSubject(position);
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                });

        // Set page according to current mode

        if (isEditing) {

            loadExistingAssignment();

            tvAssignmentPageTitle.setText(
                    "Edit Assignment");

            btnSaveAssignment.setText(
                    "Save Changes");

            btnBack.setText("Cancel");

            btnDeleteAssignment.setVisibility(
                    View.VISIBLE);

        } else {

            tvAssignmentPageTitle.setText(
                    "Add Assignment");

            btnSaveAssignment.setText(
                    "Save Assignment");

            btnDeleteAssignment.setVisibility(
                    View.GONE);
        }

        // Due date button

        btnDueDate.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        showDatePicker();
                    }
                });

        // Due time button

        btnDueTime.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        showTimePicker();
                    }
                });

        // Save assignment button

        btnSaveAssignment.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        saveAssignment();
                    }
                });

        // Delete assignment button

        btnDeleteAssignment.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        if (isEditing) {

                            showDeleteConfirmation();
                        }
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
    }


    // Find existing assignment using its ID

    private JSONObject findAssignment() {

        try {

            JSONArray assignments =
                    new JSONArray(
                            preferences.getString(
                                    "assignments", "[]"));

            for (int i = 0;
                 i < assignments.length();
                 i++) {

                JSONObject object =
                        assignments.getJSONObject(i);

                if (assignmentId.equals(
                        object.optString("id"))) {

                    return object;
                }
            }

        } catch (JSONException e) {

            return null;
        }

        return null;
    }


    // Retrieve subjects from saved timetable

    private void loadSubjects() {

        subjectNames.clear();

        courseCodes.clear();

        subjectNames.add("Select Subject");

        courseCodes.add("");

        SharedPreferences timetablePreferences =
                getSharedPreferences(
                        "TimetableData", MODE_PRIVATE);

        String timetable =
                timetablePreferences.getString(
                        "timetable", "");

        String subject = "";

        String[] lines =
                timetable.split("\\r?\\n");

        for (String line : lines) {

            line = line.trim();

            // Retrieve subject name

            if (line.startsWith("Subject:")) {

                subject =
                        line.substring(8).trim();

                // Retrieve course code

            } else if (line.startsWith("Course:")) {

                String code =
                        line.substring(7)
                                .trim()
                                .toUpperCase(Locale.ROOT);

                // Avoid duplicate subjects
                // Exclude PA meetings

                if (!code.isEmpty()
                        && !code.equals("PA")
                        && !courseCodes.contains(code)) {

                    if (subject.isEmpty()) {

                        subject = code;
                    }

                    subjectNames.add(subject);

                    courseCodes.add(code);
                }

                subject = "";
            }
        }

        // Preserve existing subject when editing

        if (isEditing && existingAssignment != null) {

            String oldSubject =
                    existingAssignment.optString(
                            "subject");

            String oldCode =
                    existingAssignment.optString(
                            "courseCode");

            boolean found = false;

            for (int i = 1;
                 i < courseCodes.size();
                 i++) {

                if (courseCodes.get(i).equals(oldCode)
                        && subjectNames.get(i)
                        .equals(oldSubject)) {

                    found = true;

                    break;
                }
            }

            if (!found) {

                subjectNames.add(oldSubject);

                courseCodes.add(oldCode);
            }
        }

        // Manual subject entry option

        subjectNames.add("Other / Manual Entry");

        courseCodes.add("");

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        subjectNames);

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerSubject.setAdapter(adapter);
    }


    // Automatically display course code

    private void selectSubject(int position) {

        if (position < 0
                || position >= subjectNames.size()) {

            return;
        }

        // Manual subject entry

        if (position == subjectNames.size() - 1) {

            etManualSubject.setVisibility(
                    View.VISIBLE);

            etCourseCode.setText("");

            etCourseCode.setHint(
                    "Enter course code");

            etCourseCode.setFocusable(true);

            etCourseCode.setFocusableInTouchMode(true);

            etCourseCode.setCursorVisible(true);

        } else {

            // Automatically display course code

            etManualSubject.setVisibility(
                    View.GONE);

            etCourseCode.clearFocus();

            etCourseCode.setFocusable(false);

            etCourseCode.setCursorVisible(false);

            etCourseCode.setHint(
                    "Automatically filled");

            etCourseCode.setText(
                    courseCodes.get(position));
        }
    }


    // Load assignment type dropdown

    private void loadAssignmentTypes() {

        ArrayList<String> typeList =
                new ArrayList<>();

        for (String type : assignmentTypes) {

            typeList.add(type);
        }

        // Preserve previously saved assignment types
        // when editing an older assignment

        if (isEditing && existingAssignment != null) {

            String oldType =
                    existingAssignment.optString("type");

            if (!oldType.isEmpty()
                    && !typeList.contains(oldType)) {

                typeList.add(oldType);
            }
        }

        ArrayAdapter<String> adapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        typeList);

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerAssignmentType.setAdapter(adapter);
    }


    // Fill form with existing assignment information

    private void loadExistingAssignment() {

        String subject =
                existingAssignment.optString("subject");

        String courseCode =
                existingAssignment.optString("courseCode");

        String type =
                existingAssignment.optString("type");

        // Select existing subject

        for (int i = 1;
             i < courseCodes.size() - 1;
             i++) {

            if (courseCodes.get(i).equals(courseCode)
                    && subjectNames.get(i).equals(subject)) {

                spinnerSubject.setSelection(i);

                selectSubject(i);

                break;
            }
        }

        // Select existing assignment type

        for (int i = 0;
             i < spinnerAssignmentType.getCount();
             i++) {

            String availableType =
                    spinnerAssignmentType
                            .getItemAtPosition(i)
                            .toString();

            if (availableType.equals(type)) {

                spinnerAssignmentType.setSelection(i);

                break;
            }
        }

        // Display existing assignment title

        etAssignmentTitle.setText(
                existingAssignment.optString("title"));

        // Display existing notes

        etAssignmentNotes.setText(
                existingAssignment.optString("notes"));


        // Retrieve existing deadline

        long savedDeadline =
                existingAssignment.optLong(
                        "deadlineMillis");

        if (savedDeadline > 0) {

            deadline.setTimeInMillis(savedDeadline);

            dateSelected = true;

            timeSelected = true;

            updateDateButton();

            updateTimeButton();
        }
    }


    // Show DatePicker

    private void showDatePicker() {

        DatePickerDialog datePickerDialog =
                new DatePickerDialog(

                        this,

                        new DatePickerDialog.OnDateSetListener() {

                            @Override
                            public void onDateSet(
                                    DatePicker view,
                                    int year,
                                    int month,
                                    int dayOfMonth) {

                                deadline.set(
                                        year,
                                        month,
                                        dayOfMonth);

                                dateSelected = true;

                                updateDateButton();
                            }
                        },

                        deadline.get(Calendar.YEAR),

                        deadline.get(Calendar.MONTH),

                        deadline.get(Calendar.DAY_OF_MONTH)
                );

        datePickerDialog.show();
    }


    // Show TimePicker

    private void showTimePicker() {

        TimePickerDialog timePickerDialog =
                new TimePickerDialog(

                        this,

                        new TimePickerDialog.OnTimeSetListener() {

                            @Override
                            public void onTimeSet(
                                    TimePicker view,
                                    int hourOfDay,
                                    int minute) {

                                deadline.set(
                                        Calendar.HOUR_OF_DAY,
                                        hourOfDay);

                                deadline.set(
                                        Calendar.MINUTE,
                                        minute);

                                deadline.set(
                                        Calendar.SECOND, 0);

                                deadline.set(
                                        Calendar.MILLISECOND, 0);

                                timeSelected = true;

                                updateTimeButton();
                            }
                        },

                        deadline.get(Calendar.HOUR_OF_DAY),

                        deadline.get(Calendar.MINUTE),

                        false
                );

        timePickerDialog.show();
    }


    // Format submission date

    private String getFormattedDate() {

        SimpleDateFormat format =
                new SimpleDateFormat(
                        "dd MMM yyyy",
                        Locale.ENGLISH);

        format.setTimeZone(
                deadline.getTimeZone());

        return format.format(
                deadline.getTime());
    }


    // Format submission time

    private String getFormattedTime() {

        SimpleDateFormat format =
                new SimpleDateFormat(
                        "h:mm a",
                        Locale.ENGLISH);

        format.setTimeZone(
                deadline.getTimeZone());

        return format.format(
                deadline.getTime());
    }


    // Update date button

    private void updateDateButton() {

        btnDueDate.setText(
                getFormattedDate());
    }


    // Update time button

    private void updateTimeButton() {

        btnDueTime.setText(
                getFormattedTime());
    }


    // Validate and save assignment

    private void saveAssignment() {

        int subjectPosition =
                spinnerSubject.getSelectedItemPosition();

        int typePosition =
                spinnerAssignmentType
                        .getSelectedItemPosition();

        // Validate subject selection

        if (subjectPosition <= 0) {

            Toast.makeText(
                    this,
                    "Please select a subject",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        String subject;

        // Retrieve manually entered subject

        if (subjectPosition == subjectNames.size() - 1) {

            subject = etManualSubject.getText()
                    .toString().trim();

        } else {

            subject =
                    subjectNames.get(subjectPosition);
        }

        String courseCode =
                etCourseCode.getText()
                        .toString()
                        .trim()
                        .toUpperCase(Locale.ROOT);

        String title =
                etAssignmentTitle.getText()
                        .toString().trim();

        String notes =
                etAssignmentNotes.getText()
                        .toString().trim();

        boolean reminder = true;

        // Validate subject name

        if (subject.isEmpty()) {

            etManualSubject.setError(
                    "Enter subject name");

            return;
        }

        // Validate course code

        if (courseCode.isEmpty()) {

            etCourseCode.setError(
                    "Enter course code");

            return;
        }

        // Validate assignment type

        if (typePosition <= 0) {

            Toast.makeText(
                    this,
                    "Please select assignment type",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        // Validate assignment title

        if (title.isEmpty()) {

            etAssignmentTitle.setError(
                    "Enter assignment title");

            return;
        }

        // Validate submission date

        if (!dateSelected) {

            Toast.makeText(
                    this,
                    "Please select due date",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        // Validate submission time

        if (!timeSelected) {

            Toast.makeText(
                    this,
                    "Please select due time",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        String type =
                spinnerAssignmentType
                        .getSelectedItem()
                        .toString();

        try {

            // Retrieve saved assignments

            JSONArray assignmentList =
                    new JSONArray(
                            preferences.getString(
                                    "assignments", "[]"));

            JSONObject assignment;

            if (isEditing) {

                // Find existing assignment

                assignment = null;

                for (int i = 0;
                     i < assignmentList.length();
                     i++) {

                    JSONObject object =
                            assignmentList.getJSONObject(i);

                    if (assignmentId.equals(
                            object.optString("id"))) {

                        assignment = object;

                        break;
                    }
                }

                if (assignment == null) {

                    Toast.makeText(
                            this,
                            "Assignment not found",
                            Toast.LENGTH_SHORT).show();

                    return;
                }

                // Preserve Completed status
                // Convert any older unfinished status

                if (!"Completed".equals(
                        assignment.optString("status"))) {

                    assignment.put(
                            "status", "In Progress");
                }

            } else {

                // Create new assignment

                assignment = new JSONObject();

                assignment.put(
                        "id",
                        UUID.randomUUID().toString());

                // Default assignment status

                assignment.put(
                        "status", "In Progress");
            }

            // Save assignment information

            assignment.put(
                    "subject", subject);

            assignment.put(
                    "courseCode", courseCode);

            assignment.put(
                    "type", type);

            assignment.put(
                    "title", title);

            assignment.put(
                    "dueDate", getFormattedDate());

            assignment.put(
                    "dueTime", getFormattedTime());

            assignment.put(
                    "deadlineMillis",
                    deadline.getTimeInMillis());

            assignment.put(
                    "notes", notes);

            assignment.put(
                    "reminder", reminder);

            // Only append when adding a new assignment

            if (!isEditing) {

                assignmentList.put(assignment);
            }

            // Save all assignment records

            preferences.edit()

                    .putString(
                            "assignments",
                            assignmentList.toString())

                    .apply();
            // Schedule or update assignment reminder

            ReminderScheduler.scheduleReminder(
                    AssignmentActivity.this,
                    assignment);

            // Display success message

            if (isEditing) {

                Toast.makeText(
                        this,
                        "Assignment updated successfully",
                        Toast.LENGTH_SHORT).show();

            } else {

                Toast.makeText(
                        this,
                        "Assignment saved successfully",
                        Toast.LENGTH_SHORT).show();
            }

            // Return to previous page

            finish();

        } catch (JSONException e) {

            Toast.makeText(
                    this,
                    "Unable to save assignment",
                    Toast.LENGTH_SHORT).show();
        }
    }


    // Confirm before deleting assignment

    private void showDeleteConfirmation() {

        if (!isEditing || existingAssignment == null) {

            return;
        }

        new AlertDialog.Builder(this)

                .setTitle("Delete Assignment?")

                .setMessage(
                        "Are you sure you want to delete "
                                + existingAssignment.optString("title")
                                + "? This action cannot be undone.")

                .setPositiveButton(
                        "Delete",
                        (dialog, which) -> {

                            deleteAssignment();
                        })

                .setNegativeButton(
                        "Cancel", null)

                .show();
    }


    // Delete assignment from local storage

    private void deleteAssignment() {

        try {

            String savedAssignments =
                    preferences.getString(
                            "assignments", "[]");

            JSONArray assignmentList =
                    new JSONArray(savedAssignments);

            JSONArray updatedList =
                    new JSONArray();

            boolean found = false;

            for (int i = 0;
                 i < assignmentList.length();
                 i++) {

                JSONObject assignment =
                        assignmentList.getJSONObject(i);

                // Find selected assignment

                if (assignmentId.equals(
                        assignment.optString("id"))) {

                    found = true;

                } else {

                    // Keep all other assignments

                    updatedList.put(assignment);
                }
            }

            // Check whether assignment exists

            if (!found) {

                Toast.makeText(
                        this,
                        "Assignment not found",
                        Toast.LENGTH_SHORT).show();

                return;
            }

            // Save updated assignment list

            preferences.edit()

                    .putString(
                            "assignments",
                            updatedList.toString())

                    .apply();
            // Cancel deleted assignment reminder

            ReminderScheduler.cancelReminder(
                    AssignmentActivity.this,
                    assignmentId);

            Toast.makeText(
                    this,
                    "Assignment deleted successfully",
                    Toast.LENGTH_SHORT).show();

            // Return to Tasks page

            finish();

        } catch (JSONException e) {

            Toast.makeText(
                    this,
                    "Unable to delete assignment",
                    Toast.LENGTH_SHORT).show();
        }
    }
}
