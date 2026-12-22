package com.example.s_helper;

import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.Handler;
import android.os.Looper;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.database.Cursor;
import android.provider.OpenableColumns;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.pdf.PdfRenderer;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Spinner;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.text.InputType;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.util.Locale;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.TreeMap;
import java.util.Collections;
import java.util.Calendar;
import java.util.TimeZone;

public class TimetableActivity extends AppCompatActivity {
    Button btnUpload, btnConfirm, btnBack;
    Button btnMonday, btnTuesday, btnWednesday, btnThursday, btnFriday, btnAddClass;
    TextView tvFileName, tvStatus, tvSelectedDay;
    EditText etExtractedText;
    LinearLayout layoutSchedule;
    ListView lvClasses;
    Spinner spinnerSemester;
    String selectedSemester = "";
    private static final String ADD_MORE_OPTION = "+ Add More";
    private static final String EXTRA_SEMESTER_NUMBERS_KEY = "extraSemesterNumbers";
    Button[] dayButtons;
    Uri selectedFile;
    SharedPreferences preferences;
    private String ownerUid;
    private String loadedRevision;
    private String awaitingPreviousRevision;
    private boolean awaitingSnapshot;
    private boolean saving;
    private boolean draftDirty;
    private boolean editingDialog;
    private boolean semesterDialogOpen;
    private final SharedPreferences.OnSharedPreferenceChangeListener cloudListener =
            (prefs, key) -> {
                if (TimetableStore.SYNC_VERSION.equals(key) || TimetableStore.SYNC_STATUS.equals(key))
                    refreshFromCloud();
            };
    ActivityResultLauncher<String[]> filePicker;
    ArrayList<TimetableClass> allClasses = new ArrayList<>();
    String[] days = {"Monday", "Tuesday", "Wednesday", "Thursday", "Friday"};
    int selectedDay = LiveTimetableAdapter.defaultDay();

    // Refresh the live status on minute boundaries while this page is visible.
    private final Handler liveHandler = new Handler(Looper.getMainLooper());
    private int lastDayOfWeek = -1;
    private boolean followToday = true;
    private boolean extracting = false;
    private final Runnable liveRefresh = new Runnable() {
        @Override public void run() {
            int day = Calendar.getInstance(TimeZone.getTimeZone("Asia/Kuala_Lumpur"))
                    .get(Calendar.DAY_OF_WEEK);
            if (followToday && day != lastDayOfWeek) {
                selectedDay = LiveTimetableAdapter.defaultDay();
                if (layoutSchedule != null && layoutSchedule.getVisibility() == View.VISIBLE) {
                    displayDay(selectedDay);
                }
            }
            lastDayOfWeek = day;
            if (layoutSchedule != null && layoutSchedule.getVisibility() == View.VISIBLE
                    && lvClasses.getAdapter() instanceof LiveTimetableAdapter) {
                ((LiveTimetableAdapter) lvClasses.getAdapter()).refresh();
            }
            liveHandler.postDelayed(this, 60000L - System.currentTimeMillis() % 60000L);
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_timetable);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        btnUpload = findViewById(R.id.btnUpload);
        btnConfirm = findViewById(R.id.btnConfirm);
        btnBack = findViewById(R.id.btnBack);
        tvFileName = findViewById(R.id.tvFileName);
        tvStatus = findViewById(R.id.tvStatus);
        etExtractedText = findViewById(R.id.etExtractedText);
        ownerUid = AssignmentStore.uid();
        if (ownerUid == null) {
            Toast.makeText(this, "Please log in again", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        TimetableStore.start(this);
        preferences = TimetableStore.preferences(this);
        btnConfirm.setEnabled(false);
        setupSchedule();
        setupSemesterSelector();
        loadTimetable();
        filePicker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) {
                selectedFile = uri;
                tvFileName.setText(getFileName(uri));
                extractText(uri);
            }
        });
        btnUpload.setOnClickListener(v -> openFilePicker());
        btnConfirm.setOnClickListener(v -> confirmTimetable());
        btnBack.setOnClickListener(v -> finish());
        if (savedInstanceState == null && getIntent().getBooleanExtra("openPicker", false)) {
            openFilePicker();
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (preferences == null || !AssignmentStore.isCurrent(ownerUid)) {
            finish();
            return;
        }
        TimetableStore.start(this);
        preferences.registerOnSharedPreferenceChangeListener(cloudListener);
        refreshFromCloud();
        liveHandler.removeCallbacks(liveRefresh);
        liveRefresh.run();
    }

    @Override protected void onPause() {
        if (preferences != null) preferences.unregisterOnSharedPreferenceChangeListener(cloudListener);
        liveHandler.removeCallbacks(liveRefresh);
        super.onPause();
    }

    // Semester selection, including additional semesters for extended studies.
    private void setupSemesterSelector() {
        spinnerSemester = findViewById(R.id.spinnerSemester);
        spinnerSemester.setOnItemSelectedListener(null);
        ArrayList<String> semesterOptions = getSemesterOptions();
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                android.R.layout.simple_spinner_item, semesterOptions);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerSemester.setAdapter(adapter);
        String savedSemester = preferences.getString("selectedSemester", "");
        int position = semesterOptions.indexOf(savedSemester);
        if (position < 0) position = 0;
        selectedSemester = position == 0 ? "" : savedSemester;
        spinnerSemester.setSelection(position, false);
        spinnerSemester.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int p, long id) {
                if (p < 0 || p >= semesterOptions.size()) return;
                String option = semesterOptions.get(p);
                if (ADD_MORE_OPTION.equals(option)) {
                    if (draftDirty) {
                        restoreSemesterSelection(semesterOptions);
                        new AlertDialog.Builder(TimetableActivity.this)
                                .setTitle("Switch semester?")
                                .setMessage("Adding another semester will discard unconfirmed changes if you select it.")
                                .setPositiveButton("Continue", (d, w) -> showAddSemesterDialog(semesterOptions, adapter))
                                .setNegativeButton("Cancel", null).show();
                    } else showAddSemesterDialog(semesterOptions, adapter);
                    return;
                }
                String newSemester = p == 0 ? "" : option;
                if (newSemester.equals(selectedSemester)) return;
                if (draftDirty) {
                    restoreSemesterSelection(semesterOptions);
                    new AlertDialog.Builder(TimetableActivity.this)
                            .setTitle("Switch semester?")
                            .setMessage("Unconfirmed changes will be discarded. Confirm your timetable first to save them.")
                            .setPositiveButton("Switch", (d, w) -> selectSemester(newSemester, p))
                            .setNegativeButton("Cancel", null).show();
                } else {
                    selectSemester(newSemester, p);
                }
            }
            @Override public void onNothingSelected(AdapterView<?> parent) { }
        });
    }

    private ArrayList<String> getSemesterOptions() {
        ArrayList<String> options = new ArrayList<>();
        options.add("Select Semester");
        for (int i = 1; i <= 5; i++) options.add("Semester " + i);
        HashSet<String> extraNumbers = new HashSet<>(preferences.getStringSet(
                EXTRA_SEMESTER_NUMBERS_KEY, new HashSet<String>()));
        int savedNumber = parseSemesterNumber(preferences.getString("selectedSemester", ""));
        if (savedNumber > 5) extraNumbers.add(String.valueOf(savedNumber));
        for (String key : preferences.getAll().keySet()) {
            String prefix = "timetable_semester_";
            if (key.startsWith(prefix)) {
                try {
                    int n = Integer.parseInt(key.substring(prefix.length()));
                    if (n > 5) extraNumbers.add(String.valueOf(n));
                } catch (NumberFormatException ignored) { }
            }
        }
        ArrayList<Integer> sortedNumbers = new ArrayList<>();
        for (String s : extraNumbers) {
            try {
                int n = Integer.parseInt(s);
                if (n > 5 && !sortedNumbers.contains(n)) sortedNumbers.add(n);
            } catch (NumberFormatException ignored) { }
        }
        Collections.sort(sortedNumbers);
        for (int n : sortedNumbers) {
            options.add("Semester " + n);
            extraNumbers.add(String.valueOf(n));
        }
        preferences.edit().putStringSet(EXTRA_SEMESTER_NUMBERS_KEY, extraNumbers).apply();
        options.add(ADD_MORE_OPTION);
        return options;
    }

    private int parseSemesterNumber(String semester) {
        if (semester == null || semester.trim().isEmpty()) return -1;
        String number = semester.replaceAll("[^0-9]", "");
        if (number.isEmpty()) return -1;
        try { return Integer.parseInt(number); }
        catch (NumberFormatException e) { return -1; }
    }

    private void restoreSemesterSelection(ArrayList<String> options) {
        int p = selectedSemester.isEmpty() ? 0 : options.indexOf(selectedSemester);
        spinnerSemester.setSelection(Math.max(0, p), false);
    }

    private void showAddSemesterDialog(ArrayList<String> options, ArrayAdapter<String> adapter) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Enter semester number (e.g. 6)");
        int padding = (int) (16 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding, padding, padding);
        semesterDialogOpen = true;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Add More Semesters")
                .setMessage("PMJ standard semesters are 1 to 5. Enter 6 or higher if you need an additional semester.")
                .setView(input).setPositiveButton("Add", null)
                .setNegativeButton("Cancel", null).create();
        dialog.setOnShowListener(d -> {
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v -> {
                dialog.dismiss();
                restoreSemesterSelection(options);
            });
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
                String value = input.getText().toString().trim();
                if (value.isEmpty()) { input.setError("Enter a semester number"); return; }
                int n;
                try { n = Integer.parseInt(value); }
                catch (NumberFormatException e) { input.setError("Enter a valid whole number"); return; }
                if (n <= 5) { input.setError("Additional semester must be 6 or higher"); return; }
                String newSemester = "Semester " + n;
                int existing = options.indexOf(newSemester);
                if (existing >= 0) {
                    dialog.dismiss();
                    selectSemester(newSemester, existing);
                    return;
                }
                HashSet<String> extra = new HashSet<>(preferences.getStringSet(
                        EXTRA_SEMESTER_NUMBERS_KEY, new HashSet<String>()));
                extra.add(String.valueOf(n));
                preferences.edit().putStringSet(EXTRA_SEMESTER_NUMBERS_KEY, extra).apply();
                int p = options.indexOf(ADD_MORE_OPTION);
                if (p < 0) p = options.size();
                options.add(p, newSemester);
                adapter.notifyDataSetChanged();
                dialog.dismiss();
                selectSemester(newSemester, p);
                Toast.makeText(this, newSemester + " added successfully", Toast.LENGTH_SHORT).show();
            });
        });
        dialog.setOnCancelListener(d -> restoreSemesterSelection(options));
        dialog.setOnDismissListener(d -> semesterDialogOpen = false);
        dialog.show();
    }

    private void selectSemester(String semester, int position) {
        draftDirty = false;
        awaitingSnapshot = false;
        selectedSemester = semester;
        TimetableStore.selectSemester(this, selectedSemester);
        selectedFile = null;
        spinnerSemester.setSelection(position, false);
        loadTimetable();
    }

    private String getSemesterTimetableKey(String semester) {
        return "timetable_" + semester.toLowerCase(Locale.ROOT).replace(" ", "_");
    }
    private String getSemesterFilenameKey(String semester) {
        return "filename_" + semester.toLowerCase(Locale.ROOT).replace(" ", "_");
    }

    private void clearDisplayedTimetable(String message) {
        allClasses.clear();
        selectedFile = null;
        etExtractedText.setText("");
        etExtractedText.setVisibility(View.VISIBLE);
        tvFileName.setText("No timetable selected");
        tvStatus.setText(message);
        tvStatus.setTextColor(Color.parseColor("#65758B"));
        btnUpload.setText("Upload Timetable");
        btnConfirm.setEnabled(false);
        layoutSchedule.setVisibility(View.GONE);
        // Only the displayed form is cleared. Confirmed cloud records remain unchanged.
    }

    private void setupSchedule() {
        layoutSchedule = findViewById(R.id.layoutSchedule);
        lvClasses = findViewById(R.id.lvClasses);
        tvSelectedDay = findViewById(R.id.tvSelectedDay);
        btnMonday = findViewById(R.id.btnMonday);
        btnTuesday = findViewById(R.id.btnTuesday);
        btnWednesday = findViewById(R.id.btnWednesday);
        btnThursday = findViewById(R.id.btnThursday);
        btnFriday = findViewById(R.id.btnFriday);
        btnAddClass = findViewById(R.id.btnAddClass);
        dayButtons = new Button[]{btnMonday, btnTuesday, btnWednesday, btnThursday, btnFriday};
        for (int i = 0; i < dayButtons.length; i++) {
            final int index = i;
            dayButtons[i].setOnClickListener(v -> {
                followToday = index == LiveTimetableAdapter.defaultDay();
                displayDay(index);
            });
        }
        btnAddClass.setText("+ Add Missing Class");
        btnAddClass.setOnClickListener(v -> showClassDialog(null));
    }

    private void openFilePicker() {
        if (selectedSemester.isEmpty()) {
            Toast.makeText(this, "Please select an academic semester first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!extracting && !saving) filePicker.launch(new String[]{"application/pdf", "image/*"});
    }

    private String getFileName(Uri uri) {
        String name = uri.getLastPathSegment();
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index != -1) name = cursor.getString(index);
            }
        }
        return name == null ? "Selected timetable" : name;
    }

    // Render the first page at twice the original PDF dimensions.
    private Bitmap pdfToBitmap(Uri uri) throws Exception {
        ParcelFileDescriptor file = getContentResolver().openFileDescriptor(uri, "r");
        if (file == null) throw new Exception("Cannot open PDF");
        PdfRenderer renderer;
        try { renderer = new PdfRenderer(file); }
        catch (Exception e) { file.close(); throw e; }
        try {
            PdfRenderer.Page page = renderer.openPage(0);
            try {
                Bitmap bitmap = Bitmap.createBitmap(page.getWidth() * 2,
                        page.getHeight() * 2, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.WHITE);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            } finally { page.close(); }
        } finally { renderer.close(); }
    }

    // OCR extraction, preserving the original PMJ grid and legend algorithms.
    private void extractText(Uri uri) {
        if (saving || !AssignmentStore.isCurrent(ownerUid)) return;
        draftDirty = true;
        extracting = true;
        tvStatus.setText("Extracting timetable...");
        tvStatus.setTextColor(Color.parseColor("#0866DC"));
        allClasses.clear();
        etExtractedText.setText("");
        layoutSchedule.setVisibility(View.GONE);
        etExtractedText.setVisibility(View.VISIBLE);
        etExtractedText.setEnabled(false);
        btnUpload.setEnabled(false);
        btnConfirm.setEnabled(false);
        spinnerSemester.setEnabled(false);
        new Thread(() -> {
            String result = "";
            String error = "";
            boolean gridDetected = false;
            TextRecognizer recognizer = null;
            Bitmap bitmap = null;
            try {
                recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
                InputImage image;
                String fileType = getContentResolver().getType(uri);
                if ("application/pdf".equals(fileType)
                        || getFileName(uri).toLowerCase(Locale.ROOT).endsWith(".pdf")) {
                    bitmap = pdfToBitmap(uri);
                    image = InputImage.fromBitmap(bitmap, 0);
                } else {
                    image = InputImage.fromFilePath(TimetableActivity.this, uri);
                }
                Text recognisedText = Tasks.await(recognizer.process(image));
                if (bitmap != null) {
                    result = formatTimetable(recognisedText, bitmap);
                    if (!result.trim().isEmpty()) gridDetected = true;
                    else result = recognisedText.getText();
                } else result = recognisedText.getText();
            } catch (Exception e) {
                error = "Unable to extract timetable";
            } finally {
                if (recognizer != null) recognizer.close();
                if (bitmap != null) bitmap.recycle();
            }
            final String finalResult = result;
            final String finalError = error;
            final boolean finalGridDetected = gridDetected;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                extracting = false;
                btnUpload.setEnabled(true);
                spinnerSemester.setEnabled(true);
                etExtractedText.setEnabled(true);
                if (!finalError.isEmpty()) {
                    tvStatus.setText(finalError);
                    tvStatus.setTextColor(Color.RED);
                } else if (finalResult.trim().isEmpty()) {
                    tvStatus.setText("No text detected");
                    tvStatus.setTextColor(Color.RED);
                } else {
                    etExtractedText.setText(finalResult);
                    if (finalGridDetected) {
                        followToday = true;
                        selectedDay = LiveTimetableAdapter.defaultDay();
                        showSchedule(finalResult);
                        tvStatus.setText("Classes detected. Please review.");
                        tvStatus.setTextColor(Color.parseColor("#26965D"));
                    } else {
                        tvStatus.setText("Raw text extracted. Correct the format before confirming.");
                        tvStatus.setTextColor(Color.parseColor("#D89024"));
                    }
                    btnConfirm.setEnabled(true);
                }
            });
        }).start();
    }

    private String formatTimetable(Text recognisedText, Bitmap bitmap) {
        StringBuilder output = new StringBuilder();
        HashMap<String, String> subjectNames = extractSubjectNames(recognisedText, bitmap);
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        int gridLeft = (int) (width * 0.1385);
        int gridRight = (int) (width * 0.980);
        int gridTop = (int) (height * 0.222);
        int gridBottom = (int) (height * 0.576);
        float columnWidth = (gridRight - gridLeft) / 10f;
        float rowHeight = (gridBottom - gridTop) / 5f;
        int classCount = 0;
        for (int day = 0; day < 5; day++) {
            int top = (int) (gridTop + day * rowHeight);
            int bottom = (int) (gridTop + (day + 1) * rowHeight);
            output.append("====================\n");
            output.append(days[day].toUpperCase(Locale.ROOT)).append("\n");
            output.append("====================\n\n");
            int startColumn = 0, dailyClassCount = 0;
            for (int column = 1; column <= 10; column++) {
                int boundary = (int) (gridLeft + column * columnWidth);
                if (column == 10 || hasVerticalLine(bitmap, boundary, top, bottom)) {
                    int left = (int) (gridLeft + startColumn * columnWidth);
                    int right = boundary;
                    String courseCode = "", room = "";
                    for (Text.TextBlock block : recognisedText.getTextBlocks()) {
                        for (Text.Line line : block.getLines()) {
                            StringBuilder roomText = new StringBuilder();
                            for (Text.Element element : line.getElements()) {
                                Rect box = element.getBoundingBox();
                                if (box == null) continue;
                                int x = box.centerX(), y = box.centerY();
                                if (x > left && x < right && y > top && y < bottom) {
                                    String value = element.getText().trim().toUpperCase(Locale.ROOT);
                                    if (y > top + rowHeight * 0.25 && y < top + rowHeight * 0.75) {
                                        String detected = normaliseCourseCode(value);
                                        if (!detected.isEmpty()) courseCode = detected;
                                    }
                                    if (y > top + rowHeight * 0.65) roomText.append(value).append(" ");
                                }
                            }
                            String possibleRoom = roomText.toString().trim();
                            if (possibleRoom.matches("[A-Z]{2,4}(\\s*\\d{1,2})?")) room = possibleRoom;
                        }
                    }
                    if (!courseCode.isEmpty()) {
                        String subject = subjectNames.get(courseCode);
                        if (subject == null || subject.isEmpty()) {
                            subject = courseCode.equals("PA") ? "PERJUMPAAN PA" : "Please enter subject name";
                        }
                        output.append("Subject: ").append(subject).append("\n");
                        output.append("Course: ").append(courseCode).append("\n");
                        output.append("Time: ").append(formatHour(8 + startColumn))
                                .append(" - ").append(formatHour(8 + column)).append("\n");
                        output.append("Room: ").append(room.isEmpty() ? "Not specified" : room).append("\n\n");
                        classCount++;
                        dailyClassCount++;
                    }
                    startColumn = column;
                }
            }
            if (dailyClassCount == 0) output.append("No classes detected\n\n");
        }
        if (classCount == 0) return "";
        return output.append("====================\n").append("Total sessions detected: ")
                .append(classCount).toString();
    }

    private HashMap<String, String> extractSubjectNames(Text recognisedText, Bitmap bitmap) {
        HashMap<String, String> subjectNames = new HashMap<>();
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        int legendTop = (int) (height * 0.576);
        int codeColumn = (int) (width * 0.32);
        for (Text.TextBlock block : recognisedText.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                for (Text.Element element : line.getElements()) {
                    Rect box = element.getBoundingBox();
                    if (box != null && box.centerY() > legendTop
                            && element.getText().trim().equalsIgnoreCase("KOD")) codeColumn = box.left;
                }
            }
        }
        for (Text.TextBlock block : recognisedText.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                for (Text.Element element : line.getElements()) {
                    Rect codeBox = element.getBoundingBox();
                    if (codeBox == null || codeBox.centerY() <= legendTop) continue;
                    if (Math.abs(codeBox.left - codeColumn) > width * 0.08) continue;
                    String courseCode = normaliseCourseCode(element.getText());
                    if (courseCode.isEmpty()) continue;
                    TreeMap<Integer, String> words = new TreeMap<>();
                    int tolerance = Math.max(2, (int) (codeBox.height() * 0.6));
                    for (Text.TextBlock nameBlock : recognisedText.getTextBlocks()) {
                        for (Text.Line nameLine : nameBlock.getLines()) {
                            for (Text.Element nameElement : nameLine.getElements()) {
                                Rect nameBox = nameElement.getBoundingBox();
                                if (nameBox == null) continue;
                                boolean sameRow = Math.abs(nameBox.centerY() - codeBox.centerY()) <= tolerance;
                                boolean beforeCode = nameBox.centerX() < codeBox.left;
                                if (sameRow && beforeCode) words.put(nameBox.left, nameElement.getText());
                            }
                        }
                    }
                    StringBuilder subject = new StringBuilder();
                    for (String word : words.values()) {
                        if (subject.length() > 0) subject.append(" ");
                        subject.append(word);
                    }
                    String name = subject.toString().trim();
                    if (!name.isEmpty() && !subjectNames.containsKey(courseCode)) subjectNames.put(courseCode, name);
                }
            }
        }
        return subjectNames;
    }

    private String normaliseCourseCode(String value) {
        value = value.replaceAll("\\s", "").toUpperCase(Locale.ROOT);
        if (value.equals("PA")) return value;
        if (value.length() != 8) return "";
        String letters = value.substring(0, 3);
        String numbers = value.substring(3).replace('O', '0').replace('S', '5')
                .replace('I', '1').replace('L', '1').replace('B', '8');
        String code = letters + numbers;
        return code.matches("[A-Z]{3}[0-9]{5}") ? code : "";
    }

    private boolean hasVerticalLine(Bitmap bitmap, int x, int top, int bottom) {
        int tolerance = Math.max(2, bitmap.getWidth() / 300);
        for (int offset = -tolerance; offset <= tolerance; offset++) {
            int px = x + offset;
            if (px < 0 || px >= bitmap.getWidth()) continue;
            int dark = 0;
            for (int i = 1; i <= 9; i++) {
                int y = top + (bottom - top) * i / 10;
                if (y < 0 || y >= bitmap.getHeight()) continue;
                int pixel = bitmap.getPixel(px, y);
                if (Color.red(pixel) < 170 && Color.green(pixel) < 170 && Color.blue(pixel) < 170) dark++;
            }
            if (dark >= 8) return true;
        }
        return false;
    }

    private String formatHour(int hour) {
        String period = hour >= 12 ? "PM" : "AM";
        int displayHour = hour % 12;
        if (displayHour == 0) displayHour = 12;
        return displayHour + ":00 " + period;
    }

    // Parse saved timetable text using the existing shared storage format.
    private boolean convertToClasses(String text) {
        ArrayList<TimetableClass> parsed = new ArrayList<>();
        String currentDay = "", subject = "", code = "", start = "", end = "";
        for (String raw : text.split("\\r?\\n")) {
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("====")
                    || line.startsWith("Total sessions detected:") || line.equals("No classes detected")) continue;
            boolean dayFound = false;
            for (String day : days) {
                if (line.equalsIgnoreCase(day)) {
                    if (!subject.isEmpty() || !code.isEmpty() || !start.isEmpty() || !end.isEmpty()) return false;
                    currentDay = day;
                    dayFound = true;
                    break;
                }
            }
            if (dayFound) continue;
            if (line.startsWith("Subject:")) subject = line.substring(8).trim();
            else if (line.startsWith("Course:")) code = line.substring(7).trim();
            else if (line.startsWith("Time:")) {
                String[] times = line.substring(5).trim().split("\\s+-\\s+");
                if (times.length != 2) return false;
                start = times[0].trim();
                end = times[1].trim();
            } else if (line.startsWith("Room:")) {
                String room = line.substring(5).trim();
                if (currentDay.isEmpty() || code.isEmpty() || start.isEmpty() || end.isEmpty()) return false;
                if (timeToMinutes(start) < 0 || timeToMinutes(end) <= timeToMinutes(start)) return false;
                if (subject.isEmpty()) subject = code;
                if (room.isEmpty()) room = "Not specified";
                parsed.add(new TimetableClass(subject, code, currentDay, start, end, room));
                subject = ""; code = ""; start = ""; end = "";
            } else return false;
        }
        if (parsed.isEmpty() || !subject.isEmpty() || !code.isEmpty() || !start.isEmpty() || !end.isEmpty()) return false;
        allClasses.clear();
        allClasses.addAll(parsed);
        return true;
    }

    private void showSchedule(String text) {
        if (!convertToClasses(text)) {
            layoutSchedule.setVisibility(View.GONE);
            etExtractedText.setVisibility(View.VISIBLE);
            return;
        }
        etExtractedText.setVisibility(View.GONE);
        layoutSchedule.setVisibility(View.VISIBLE);
        if (followToday) selectedDay = LiveTimetableAdapter.defaultDay();
        displayDay(selectedDay);
    }

    // Live status only applies to today. Other days remain available for preview/editing.
    private void displayDay(int dayIndex) {
        if (dayIndex < 0 || dayIndex >= days.length) return;
        selectedDay = dayIndex;
        String currentDay = days[dayIndex];
        ArrayList<TimetableClass> dailyClasses = new ArrayList<>();
        for (TimetableClass c : allClasses) {
            if (c != null && currentDay.equalsIgnoreCase(c.day)) dailyClasses.add(c);
        }
        Collections.sort(dailyClasses, (a, b) -> Integer.compare(timeToMinutes(a.startTime), timeToMinutes(b.startTime)));
        for (int i = 0; i < dayButtons.length; i++) {
            boolean selected = i == selectedDay;
            dayButtons[i].setBackgroundTintList(ColorStateList.valueOf(selected ? Color.parseColor("#0866DC") : Color.WHITE));
            dayButtons[i].setTextColor(selected ? Color.WHITE : Color.parseColor("#0866DC"));
        }
        LiveTimetableAdapter adapter = new LiveTimetableAdapter(this, dailyClasses, selectedDay,
                currentDay, tvSelectedDay, this::showClassDialog);
        lvClasses.setAdapter(adapter);
    }

    private void showClassDialog(TimetableClass timetableClass) {
        if (saving || extracting || !AssignmentStore.isCurrent(ownerUid)) return;
        editingDialog = true;
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(padding, 0, padding, padding);
        EditText etSubject = createClassInput("Subject Name");
        layout.addView(etSubject);
        EditText etCode = createClassInput("Course Code");
        layout.addView(etCode);
        EditText etComponent = createClassInput("Teaching Hours (e.g. 2L,3P)");
        layout.addView(etComponent);
        TextView tvDay = new TextView(this);
        tvDay.setText("Class Day");
        layout.addView(tvDay);
        Spinner spinnerDay = new Spinner(this);
        ArrayAdapter<String> dayAdapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item, days);
        dayAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinnerDay.setAdapter(dayAdapter);
        spinnerDay.setSelection(selectedDay);
        layout.addView(spinnerDay);
        EditText etStart = createClassInput("Start Time (e.g. 8:00 AM)");
        layout.addView(etStart);
        EditText etEnd = createClassInput("End Time (e.g. 10:00 AM)");
        layout.addView(etEnd);
        EditText etRoom = createClassInput("Classroom");
        layout.addView(etRoom);
        if (timetableClass != null) {
            etSubject.setText(timetableClass.subject);
            etCode.setText(timetableClass.courseCode);
            etComponent.setText(timetableClass.componentInfo);
            etStart.setText(timetableClass.startTime);
            etEnd.setText(timetableClass.endTime);
            etRoom.setText(timetableClass.room);
            for (int i = 0; i < days.length; i++) {
                if (days[i].equalsIgnoreCase(timetableClass.day)) { spinnerDay.setSelection(i); break; }
            }
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(timetableClass == null ? "Add Missing Class" : "Edit Class")
                .setView(layout).setPositiveButton("Save Changes", null).setNegativeButton("Cancel", null);
        if (timetableClass != null) builder.setNeutralButton("Delete", (d, w) -> {
            draftDirty = true;
            deleteClass(timetableClass);
        });
        AlertDialog dialog = builder.create();
        dialog.setOnDismissListener(d -> {
            editingDialog = false;
            if (!draftDirty) refreshFromCloud();
        });
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String subject = etSubject.getText().toString().trim();
            String code = etCode.getText().toString().trim().toUpperCase(Locale.ROOT);
            String component = etComponent.getText().toString().trim();
            String day = spinnerDay.getSelectedItem().toString();
            String start = etStart.getText().toString().trim().toUpperCase(Locale.ROOT);
            String end = etEnd.getText().toString().trim().toUpperCase(Locale.ROOT);
            String room = etRoom.getText().toString().trim().toUpperCase(Locale.ROOT);
            if (subject.isEmpty()) { etSubject.setError("Enter subject name"); return; }
            if (code.isEmpty()) { etCode.setError("Enter course code"); return; }
            if (!component.isEmpty()) {
                component = component.replace("[", "").replace("]", "").replace("(", "").replace(")", "")
                        .replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
                if (!component.matches("\\d+[LPT](?:[,;:/]\\d+[LPT])*")) {
                    etComponent.setError("Use format 2L,3P"); return;
                }
                component = "[" + component + "]";
            }
            int startMinutes = timeToMinutes(start), endMinutes = timeToMinutes(end);
            if (startMinutes == -1) { etStart.setError("Use format 8:00 AM"); return; }
            if (endMinutes == -1) { etEnd.setError("Use format 10:00 AM"); return; }
            if (endMinutes <= startMinutes) { etEnd.setError("End time must be after start time"); return; }
            if (room.isEmpty()) room = "Not specified";
            TimetableClass updated = new TimetableClass(subject, code, day, start, end, room, component);
            if (timetableClass == null) allClasses.add(updated);
            else {
                timetableClass.subject = updated.subject;
                timetableClass.courseCode = updated.courseCode;
                timetableClass.day = updated.day;
                timetableClass.startTime = updated.startTime;
                timetableClass.endTime = updated.endTime;
                timetableClass.room = updated.room;
                timetableClass.componentInfo = updated.componentInfo;
            }
            selectedDay = spinnerDay.getSelectedItemPosition();
            followToday = selectedDay == LiveTimetableAdapter.defaultDay();
            updateTimetableText();
            dialog.dismiss();
            Toast.makeText(this, "Class updated. Confirm to save.", Toast.LENGTH_SHORT).show();
        });
    }

    private EditText createClassInput(String hint) {
        EditText edit = new EditText(this);
        edit.setHint(hint);
        edit.setSingleLine(true);
        edit.setInputType(InputType.TYPE_CLASS_TEXT);
        edit.setTextSize(14);
        return edit;
    }

    private int timeToMinutes(String time) {
        if (time == null) return -1;
        time = time.trim().toUpperCase(Locale.ROOT);
        if (!time.matches("(0?[1-9]|1[0-2]):[0-5][0-9] (AM|PM)")) return -1;
        String[] parts = time.split(" ");
        String[] numbers = parts[0].split(":");
        int hour = Integer.parseInt(numbers[0]) % 12;
        if (parts[1].equals("PM")) hour += 12;
        return hour * 60 + Integer.parseInt(numbers[1]);
    }

    private void deleteClass(TimetableClass timetableClass) {
        if (allClasses.size() <= 1) {
            Toast.makeText(this, "At least one class must remain", Toast.LENGTH_SHORT).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Delete Class")
                .setMessage("Remove " + timetableClass.subject + " from your timetable?")
                .setPositiveButton("Delete", (d, w) -> {
                    allClasses.remove(timetableClass);
                    updateTimetableText();
                    Toast.makeText(this, "Class removed. Confirm to save.", Toast.LENGTH_SHORT).show();
                }).setNegativeButton("Cancel", null).show();
    }

    private String buildTimetableText() {
        Collections.sort(allClasses, (a, b) -> Integer.compare(timeToMinutes(a.startTime), timeToMinutes(b.startTime)));
        StringBuilder output = new StringBuilder();
        for (String day : days) {
            output.append("====================\n").append(day.toUpperCase(Locale.ROOT))
                    .append("\n====================\n\n");
            int count = 0;
            for (TimetableClass c : allClasses) {
                if (day.equalsIgnoreCase(c.day)) {
                    output.append("Subject: ").append(c.getFullSubject()).append("\n");
                    output.append("Course: ").append(c.courseCode).append("\n");
                    output.append("Time: ").append(c.startTime).append(" - ").append(c.endTime).append("\n");
                    output.append("Room: ").append(c.room).append("\n\n");
                    count++;
                }
            }
            if (count == 0) output.append("No classes detected\n\n");
        }
        return output.append("====================\n").append("Total sessions detected: ")
                .append(allClasses.size()).toString();
    }

    private void updateTimetableText() {
        draftDirty = true;
        etExtractedText.setText(buildTimetableText());
        displayDay(selectedDay);
        tvStatus.setText("Changes made. Please confirm timetable.");
        tvStatus.setTextColor(Color.parseColor("#D89024"));
        btnConfirm.setEnabled(true);
    }

    private void confirmTimetable() {
        if (saving || extracting || !AssignmentStore.isCurrent(ownerUid)) return;
        if (selectedSemester.isEmpty()) {
            Toast.makeText(this, "Please select an academic semester first", Toast.LENGTH_SHORT).show();
            return;
        }
        String timetable = etExtractedText.getText().toString().trim();
        if (timetable.isEmpty()) {
            Toast.makeText(this, "Timetable cannot be empty", Toast.LENGTH_SHORT).show();
            return;
        }
        if (!convertToClasses(timetable)) {
            Toast.makeText(this, "Please correct the timetable information", Toast.LENGTH_SHORT).show();
            return;
        }
        final String text = buildTimetableText();
        final String filename = tvFileName.getText().toString();
        final String semester = selectedSemester;
        final String expected = loadedRevision;

        setSaving(true);
        tvStatus.setText("Saving timetable to Firebase...");
        tvStatus.setTextColor(Color.parseColor("#0866DC"));
        TimetableStore.save(ownerUid, semester, filename, text, new ArrayList<>(allClasses), expected)
                .addOnCompleteListener(task -> {
                    if (isFinishing() || isDestroyed()) return;
                    setSaving(false);
                    if (!AssignmentStore.isCurrent(ownerUid)) {
                        finish();
                        return;
                    }
                    if (!task.isSuccessful()) {
                        draftDirty = true;
                        android.util.Log.e("TimetableActivity", "Timetable save failed", task.getException());
                        tvStatus.setText("Not saved. Check your connection and try again.");
                        tvStatus.setTextColor(Color.RED);
                        Exception error = task.getException();
                        if (error instanceof com.google.firebase.firestore.FirebaseFirestoreException
                                && ((com.google.firebase.firestore.FirebaseFirestoreException) error).getCode()
                                == com.google.firebase.firestore.FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                            tvStatus.setText("A newer timetable exists. Reload before confirming.");
                            new AlertDialog.Builder(this)
                                    .setTitle("Timetable changed on another device")
                                    .setMessage("Your unconfirmed draft is still on screen. Reloading will discard it and show the latest saved version.")
                                    .setPositiveButton("Reload", (d, w) -> {
                                        draftDirty = false;
                                        awaitingSnapshot = false;
                                        refreshFromCloud();
                                    }).setNegativeButton("Keep draft", null).show();
                        } else {
                            Toast.makeText(this, "Unable to sync timetable", Toast.LENGTH_LONG).show();
                        }
                        return;
                    }

                    draftDirty = false;
                    loadedRevision = task.getResult();
                    awaitingPreviousRevision = expected;
                    awaitingSnapshot = true;
                    etExtractedText.setText(text);
                    showSchedule(text);
                    tvStatus.setText(semester + " timetable saved and synced");
                    tvStatus.setTextColor(Color.parseColor("#26965D"));
                    btnUpload.setText("Replace Timetable");
                    Toast.makeText(this, semester + " timetable saved and synced", Toast.LENGTH_SHORT).show();
                    // The listener may have arrived before the transaction callback.
                    refreshFromCloud();
                });
    }

    private void setSaving(boolean busy) {
        saving = busy;
        btnConfirm.setEnabled(!busy);
        btnUpload.setEnabled(!busy);
        btnBack.setEnabled(!busy);
        btnAddClass.setEnabled(!busy);
        spinnerSemester.setEnabled(!busy);
        etExtractedText.setEnabled(!busy);
    }

    private void refreshFromCloud() {
        if (preferences == null || !AssignmentStore.isCurrent(ownerUid)
                || isFinishing() || isDestroyed() || saving || extracting || semesterDialogOpen || editingDialog) return;
        String cachedRevision = preferences.getString(TimetableStore.revisionKey(selectedSemester), null);

        if (draftDirty) {
            if (!java.util.Objects.equals(loadedRevision, cachedRevision)) {
                tvStatus.setText("A newer timetable is available. Your unconfirmed changes are kept.");
                tvStatus.setTextColor(Color.parseColor("#D89024"));
            }
            return;
        }

        if (awaitingSnapshot) {
            if (java.util.Objects.equals(cachedRevision, awaitingPreviousRevision)) return;
            awaitingSnapshot = false;
        }

        // Rebuild semester options so extra semesters saved on another device appear.
        setupSemesterSelector();
        loadTimetable();
    }

    private void loadTimetable() {
        draftDirty = false;
        loadedRevision = preferences.getString(TimetableStore.revisionKey(selectedSemester), null);
        if (selectedSemester == null || selectedSemester.isEmpty()) {
            clearDisplayedTimetable(TimetableStore.hasSnapshot(this)
                    ? "Select an academic semester" : "Connecting to Firebase. Select a semester.");
            return;
        }
        String savedTimetable = preferences.getString(getSemesterTimetableKey(selectedSemester), "");
        String savedFilename = preferences.getString(getSemesterFilenameKey(selectedSemester), "");
        String sync = TimetableStore.syncStatus(this);
        if (savedTimetable.isEmpty()) {
            String message;
            if (TimetableStore.ERROR.equals(sync)) message = "Unable to sync timetable. Check connection and reopen.";
            else if (!TimetableStore.hasSnapshot(this)) message = "Loading " + selectedSemester + " from Firebase...";
            else message = "No timetable saved for " + selectedSemester;
            clearDisplayedTimetable(message);
            return;
        }
        etExtractedText.setText(savedTimetable);
        tvFileName.setText(savedFilename);
        showSchedule(savedTimetable);
        tvStatus.setText(selectedSemester + (TimetableStore.SYNCED.equals(sync) ? " timetable synced" : " timetable (last synced copy)"));
        tvStatus.setTextColor(Color.parseColor(TimetableStore.SYNCED.equals(sync) ? "#26965D" : "#65758B"));
        btnUpload.setText("Replace Timetable");
        btnConfirm.setEnabled(true);
    }
}
