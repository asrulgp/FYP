package com.example.s_helper;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.Gravity;
import android.widget.ArrayAdapter;
import android.widget.AdapterView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import android.view.LayoutInflater;
import android.view.ViewGroup;
import android.widget.ImageButton;
public class CourseworkOCRActivity extends AppCompatActivity {

    // =========================================
    // UI COMPONENTS
    // =========================================

    TextView btnCourseworkBack;
    TextView tvCourseworkOCRStatus;
    TextView tvCourseworkOCRHeading;
    TextView tvEmptyCourseworkOCR;

    Button btnUploadCoursework;
    Button btnAddMissingSubject;
    Button btnConfirmSubjects;
    boolean reviewingCoursework = false;
    boolean hasSavedCoursework = false;
    boolean processingCoursework = false;

    ProgressBar progressCoursework;

    ListView lvCourseworkOCR;

    View reviewFooter;

    Spinner spinnerCourseworkSemester;
    private static final AcademicDataStore.Kind KIND = AcademicDataStore.Kind.COURSEWORK;
    private String ownerUid, baseRevision;
    private boolean savingCoursework, editingCoursework, pickingSubject;
    private SharedPreferences academicSyncPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener academicSyncListener = (p, key) -> {
        if (AcademicDataStore.SYNC_VERSION.equals(key) || AcademicDataStore.SYNC_STATUS.equals(key))
            refreshSavedCoursework();
    };
    private SharedPreferences timetableSyncPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener timetableSyncListener =
            (prefs, key) -> {
                if (TimetableStore.SYNC_VERSION.equals(key)) appendSyncedSemesterOptions();
            };

    String selectedCourseworkSemester = "";

    boolean settingCourseworkSemester = false;

    ArrayList<String> courseworkSemesterOptions =
            new ArrayList<>();

    // =========================================
    // DATA
    // =========================================

    ArrayList<String> displayedResults = new ArrayList<>();


    ArrayList<OcrLine> ocrLines = new ArrayList<>();

    ArrayList<OcrToken> ocrTokens = new ArrayList<>();

    ArrayList<CourseRecord> detectedSubjects = new ArrayList<>();

    ArrayList<Integer> tileTops = new ArrayList<>();

    ArrayAdapter<String> resultAdapter;

    ActivityResultLauncher<String> imagePicker;

    TextRecognizer recognizer;

    Bitmap sourceBitmap;

    int tileIndex = 0;

    int imageWidth;

    int imageHeight;

    // On the standard SPMP page the blue table header and pink notice are
    // reliable visual landmarks even when ML Kit misses their tiny text.
    private final ArrayList<VisualTable> visualTables = new ArrayList<>();
    private static class VisualBand {
        int top, bottom, left, right;
        VisualBand(int top, int bottom, int left, int right) {
            this.top = top; this.bottom = bottom;
            this.left = left; this.right = right;
        }
    }
    private static class VisualTable {
        int top, bottom, left, right, noticeTop;
        ArrayList<Float> expectedRows = new ArrayList<>();
        ArrayList<OcrToken> labels = new ArrayList<>();
        ArrayList<OcrToken> obtained = new ArrayList<>();
        ArrayList<OcrToken> full = new ArrayList<>();
        boolean cropFailed;
        VisualTable(VisualBand header, int noticeTop, int bottom) {
            top = header.bottom;
            this.bottom = bottom;
            left = header.left; right = header.right;
            this.noticeTop = noticeTop;
        }
    }


    // =========================================
    // COURSE CODE PATTERN
    // =========================================

    // Accept normal course codes and codes that OCR separates with spaces.
    private static final Pattern COURSE_CODE_PATTERN =
            Pattern.compile(
                    "(?i)(M\\s*I?\\s*P\\s*U|H\\s*P\\s*U|"
                            + "[A-Z]\\s*[A-Z]\\s*[A-Z])\\s*"
                            + "([0-9OQILSZB](?:\\s*[0-9OQILSZB]){3,4})"
            );

    // =========================================
    // OCR TOKEN CLASS
    // =========================================

    private static class OcrToken {

        String text;

        Rect bounds;

        float centerX;

        float centerY;

        OcrToken(String text, Rect bounds) {

            this.text = text;

            this.bounds = new Rect(bounds);

            centerX = bounds.centerX();

            centerY = bounds.centerY();
        }
    }

    // =========================================
    // OCR LINE CLASS
    // =========================================

    private static class OcrLine {

        String text;

        Rect bounds;

        OcrLine(String text, Rect bounds) {

            this.text = text;

            this.bounds = new Rect(bounds);
        }
    }

    // =========================================
    // COURSE CODE MATCH
    // =========================================

    private static class CodeMatch {

        String code;

        int endPosition;

        CodeMatch(String code, int endPosition) {

            this.code = code;

            this.endPosition = endPosition;
        }
    }

    // =========================================
    // SUBJECT RECORD
    // =========================================

    private static class CourseRecord {

        String courseCode;

        String subjectName;

        double creditHours = -1;

        OcrLine codeLine;

        ArrayList<AssessmentRecord> assessments = new ArrayList<>();

        double totalObtainedMarks = 0.0;

        double totalFullMarks = 0.0;

        double pbPercentage = -1.0;

        boolean ocrNeedsReview = false;

        CourseRecord(
                String courseCode,
                String subjectName,
                OcrLine codeLine) {

            this.courseCode = courseCode;

            this.subjectName = subjectName;

            this.codeLine = codeLine;
        }
    }

    // One assessment row from the SPMP result table.
    private static class AssessmentRecord {

        String assessmentName;

        double obtainedMarks;

        double fullMarks;

        AssessmentRecord(
                String assessmentName,
                double obtainedMarks,
                double fullMarks) {

            this.assessmentName = assessmentName;

            this.obtainedMarks = obtainedMarks;

            this.fullMarks = fullMarks;
        }
    }

    // Header positions used to identify the repeated SPMP assessment tables.
    private static class AssessmentHeader {

        ArrayList<Float> markerYs = new ArrayList<>();

        ArrayList<Float> obtainedXs = new ArrayList<>();

        ArrayList<Float> fullXs = new ArrayList<>();

        CourseRecord owner;

        float centerY() {

            if (markerYs.isEmpty()) return 0f;

            // Use the median instead of the average. The SPMP header wraps
            // into several lines, so one OCR box can sit lower than the rest.
            ArrayList<Float> sorted = new ArrayList<>(markerYs);
            Collections.sort(sorted);

            int middle = sorted.size() / 2;

            if (sorted.size() % 2 == 0) {
                return (sorted.get(middle - 1) + sorted.get(middle)) / 2f;
            }

            return sorted.get(middle);
        }
    }

    // Parsed assessment row before it is assigned to a subject.
    private static class AssessmentRow {

        float centerY;

        String name;

        double obtainedMarks;

        double fullMarks;

        AssessmentRow(
                float centerY,
                String name,
                double obtainedMarks,
                double fullMarks) {

            this.centerY = centerY;

            this.name = name;

            this.obtainedMarks = obtainedMarks;

            this.fullMarks = fullMarks;
        }
    }

    // A recognised assessment label used as the anchor for its marks row.
    private static class AssessmentLabelAnchor {

        float centerY;

        String name;

        AssessmentLabelAnchor(float centerY, String name) {
            this.centerY = centerY;
            this.name = name;
        }
    }

    // =========================================
    // ON CREATE
    // =========================================

    @Override
    protected void onCreate(Bundle savedInstanceState) {

        super.onCreate(savedInstanceState);
        ownerUid = AssignmentStore.uid();
        if (ownerUid == null) { finish(); return; }
        AcademicDataStore.start(this, KIND);
        academicSyncPreferences = AcademicDataStore.preferences(this, KIND);
        TimetableStore.start(this);
        WindowCompat.setDecorFitsSystemWindows(
                getWindow(), false);

        setContentView(
                R.layout.activity_coursework_ocr);

        ViewCompat.setOnApplyWindowInsetsListener(
                findViewById(R.id.main),
                (v, insets) -> {

                    Insets bars = insets.getInsets(
                            WindowInsetsCompat.Type.systemBars());

                    v.setPadding(
                            bars.left,
                            bars.top,
                            bars.right,
                            bars.bottom);

                    return insets;
                });

        // Find UI components

        btnCourseworkBack =
                findViewById(R.id.btnCourseworkBack);

        btnUploadCoursework =
                findViewById(R.id.btnUploadCoursework);

        tvCourseworkOCRStatus =
                findViewById(R.id.tvCourseworkOCRStatus);

        tvCourseworkOCRHeading =
                findViewById(R.id.tvCourseworkOCRHeading);

        tvEmptyCourseworkOCR =
                findViewById(R.id.tvEmptyCourseworkOCR);

        progressCoursework =
                findViewById(R.id.progressCoursework);

        lvCourseworkOCR =
                findViewById(R.id.lvCourseworkOCR);

        // Coursework semester is independent from the current timetable semester.
        setupCourseworkSemesterSelector();

        // Create review footer before setting adapter

        reviewFooter = findViewById(R.id.layoutSubjectActions);
        btnAddMissingSubject =
                findViewById(R.id.btnAddMissingSubject);

        btnConfirmSubjects =
                findViewById(R.id.btnConfirmSubjects);

        btnAddMissingSubject.setOnClickListener(v -> {
            showTimetableSubjectPicker();
        });

        btnConfirmSubjects.setOnClickListener(v -> {
            confirmSubjects();
        });

        resultAdapter = new ArrayAdapter<String>(
                this, 0, displayedResults) {

            @Override
            public View getView(
                    int position,
                    View convertView,
                    ViewGroup parent) {

                // SUBJECT DISPLAY

                View row = convertView;

                if (row == null) {

                    row = LayoutInflater.from(
                                    CourseworkOCRActivity.this)
                            .inflate(
                                    R.layout.item_coursework_subject,
                                    parent,
                                    false);
                }

                CourseRecord record =
                        detectedSubjects.get(position);

                TextView subjectName =
                        row.findViewById(R.id.tvSubjectName);

                TextView courseCode =
                        row.findViewById(R.id.tvCourseCode);

                ImageButton editButton =
                        row.findViewById(R.id.btnEditSubject);

                String name = record.subjectName == null
                        || record.subjectName.trim().isEmpty()
                        ? "Subject name needs review"
                        : record.subjectName.trim();

                subjectName.setText(name);

                recalculatePB(record);

                courseCode.setSingleLine(false);

                courseCode.setMaxLines(2);

                courseCode.setText(
                        record.courseCode
                                + "\n"
                                + getPBSummary(record));

                // OPEN EXISTING EDIT SUBJECT DIALOG

                editButton.setOnClickListener(v -> {

                    showSubjectEditor(record);

                });

                return row;
            }
        };

        lvCourseworkOCR.setAdapter(resultAdapter);

        lvCourseworkOCR.setEmptyView(
                tvEmptyCourseworkOCR);

        // Tap subject to edit

        lvCourseworkOCR.setOnItemClickListener(
                (parent, view, position, id) -> {

                    if (!processingCoursework && position < detectedSubjects.size()) {

                        showSubjectEditor(
                                detectedSubjects.get(position));
                    }
                });

        // Initialize ML Kit

        recognizer = TextRecognition.getClient(
                TextRecognizerOptions.DEFAULT_OPTIONS);

        // Image picker

        imagePicker = registerForActivityResult(
                new ActivityResultContracts.GetContent(),

                uri -> {

                    if (uri != null && !savingCoursework && AssignmentStore.isCurrent(ownerUid)) {

                        processScreenshot(uri);
                    }
                });

        btnUploadCoursework.setOnClickListener(v -> {
            if (savingCoursework || processingCoursework || !AssignmentStore.isCurrent(ownerUid)) return;

            if (selectedCourseworkSemester.isEmpty()) {

                Toast.makeText(
                        this,
                        "Please select an SPMP semester first.",
                        Toast.LENGTH_SHORT).show();

                return;
            }

            if (!detectedSubjects.isEmpty()) {
                new AlertDialog.Builder(this)
                        .setTitle("Upload new screenshot?")
                        .setMessage("The new screenshot will replace the current review. Saved coursework will only change after you confirm the new results.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Upload", (dialog, which) -> imagePicker.launch("image/*"))
                        .show();
            } else {
                imagePicker.launch("image/*");
            }

        });

        btnCourseworkBack.setOnClickListener(v -> { if (!savingCoursework) finish(); });

        // Load previously confirmed coursework for the selected semester.
        loadSavedCoursework();
    }

    private int dp(int value) {

        return Math.round(
                value * getResources()
                        .getDisplayMetrics().density);
    }

    // =========================================
    // LOAD BITMAP
    // =========================================

    private Bitmap loadBitmap(Uri uri) throws IOException {

        try (InputStream input =
                     getContentResolver().openInputStream(uri)) {

            if (input == null) {

                throw new IOException("Cannot open image");
            }

            Bitmap bitmap =
                    BitmapFactory.decodeStream(input);

            if (bitmap == null) {

                throw new IOException("Invalid image");
            }

            return bitmap;
        }
    }

    // =========================================
    // PROCESS SCREENSHOT
    // =========================================

    private void processScreenshot(Uri uri) {

        if (savingCoursework || !AssignmentStore.isCurrent(ownerUid)) return;
        processingCoursework = true;
        clearPreviousResults();
        reviewingCoursework = true;
        displayResults();

        btnUploadCoursework.setEnabled(false);

        if (spinnerCourseworkSemester != null) {
            spinnerCourseworkSemester.setEnabled(false);
        }

        progressCoursework.setVisibility(View.VISIBLE);

        tvCourseworkOCRStatus.setText(
                "Processing screenshot...");

        try {

            sourceBitmap = loadBitmap(uri);

            imageWidth = sourceBitmap.getWidth();

            imageHeight = sourceBitmap.getHeight();

            visualTables.clear();
            buildImageSections();

            tileIndex = 0;

            processNextSection();

        } catch (Exception e) {

            showError("Unable to load screenshot");
        }
    }

    // =========================================
    // IMAGE SEGMENTATION
    // =========================================

    private void buildImageSections() {

        tileTops.clear();

        int tileHeight = Math.min(1200, imageHeight);

        int overlap = Math.min(
                180,
                tileHeight / 5);

        int step = Math.max(
                1,
                tileHeight - overlap);

        // Move down by the tile height minus the overlap.
        // Do not force the last tile to imageHeight - tileHeight,
        // because that can create a very large overlap on long screenshots.
        for (int top = 0; top < imageHeight; top += step) {

            tileTops.add(top);

            if (top + tileHeight >= imageHeight) {
                break;
            }
        }
    }

    // =========================================
    // PROCESS NEXT IMAGE SECTION
    // =========================================

    private void processNextSection() {

        if (isFinishing() || isDestroyed()) return;

        if (tileIndex >= tileTops.size()) {

            try {
                beginVisualOCR();
            } catch (RuntimeException error) {
                visualTables.clear();
                finishOCRProcessing();
            }

            return;
        }

        int top = tileTops.get(tileIndex);

        int cropHeight = Math.min(
                1200,
                imageHeight - top);

        Bitmap crop = Bitmap.createBitmap(
                sourceBitmap,
                0,
                top,
                imageWidth,
                cropHeight);

        final float scale = Math.max(
                0.5f,
                Math.min(
                        2.0f,
                        Math.min(
                                1800f / imageWidth,
                                2400f / cropHeight)));

        int scaledWidth = Math.max(
                1,
                Math.round(imageWidth * scale));

        int scaledHeight = Math.max(
                1,
                Math.round(cropHeight * scale));

        Bitmap scaled = crop;

        if (scaledWidth != imageWidth
                || scaledHeight != cropHeight) {

            scaled = Bitmap.createScaledBitmap(
                    crop,
                    scaledWidth,
                    scaledHeight,
                    true);

            if (crop != sourceBitmap) crop.recycle();
        }

        // createBitmap can return the original when the crop covers the
        // entire image. The source must survive the second OCR pass.
        final Bitmap currentBitmap = scaled == sourceBitmap
                ? scaled.copy(Bitmap.Config.ARGB_8888, false) : scaled;

        InputImage inputImage =
                InputImage.fromBitmap(
                        currentBitmap,
                        0);

        tvCourseworkOCRStatus.setText(
                "Processing section "
                        + (tileIndex + 1)
                        + " of "
                        + tileTops.size());

        recognizer.process(inputImage)

                .addOnSuccessListener(visionText -> {
                    if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) {
                        if (!currentBitmap.isRecycled()) currentBitmap.recycle();
                        return;
                    }

                    if (isFinishing() || isDestroyed()) {

                        currentBitmap.recycle();

                        return;
                    }

                    collectOCRData(
                            visionText,
                            top,
                            scale);

                    currentBitmap.recycle();

                    tileIndex++;

                    processNextSection();

                })

                .addOnFailureListener(e -> {
                    if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) {
                        if (!currentBitmap.isRecycled()) currentBitmap.recycle();
                        return;
                    }

                    currentBitmap.recycle();

                    tileIndex++;

                    processNextSection();

                });
    }

    // =========================================
    // CONVERT COORDINATES
    // =========================================

    private Rect convertCoordinates(
            Rect box,
            int sectionTop,
            float scale) {

        return new Rect(

                Math.round(box.left / scale),

                Math.round(box.top / scale)
                        + sectionTop,

                Math.round(box.right / scale),

                Math.round(box.bottom / scale)
                        + sectionTop
        );
    }

    // =========================================
    // COLLECT OCR DATA
    // =========================================

    private void collectOCRData(
            Text visionText,
            int sectionTop,
            float scale) {

        for (Text.TextBlock block :
                visionText.getTextBlocks()) {

            for (Text.Line line :
                    block.getLines()) {

                Rect lineBox = line.getBoundingBox();

                if (lineBox == null) continue;

                Rect originalLineBox =
                        convertCoordinates(
                                lineBox,
                                sectionTop,
                                scale);

                OcrLine ocrLine = new OcrLine(
                        line.getText(),
                        originalLineBox);

                addOCRLine(ocrLine);

                for (Text.Element element :
                        line.getElements()) {

                    Rect elementBox =
                            element.getBoundingBox();

                    if (elementBox == null) continue;

                    Rect originalElementBox =
                            convertCoordinates(
                                    elementBox,
                                    sectionTop,
                                    scale);

                    addOCRToken(
                            element.getText(),
                            originalElementBox);
                }
            }
        }
    }

    // =========================================
    // REMOVE DUPLICATE OCR LINES
    // =========================================

    private void addOCRLine(OcrLine newLine) {

        for (OcrLine existing : ocrLines) {

            boolean sameText =
                    existing.text.equalsIgnoreCase(
                            newLine.text);

            boolean samePosition =
                    Math.abs(existing.bounds.centerY() - newLine.bounds.centerY())
                            < Math.max(2f, Math.min(existing.bounds.height(), newLine.bounds.height()) * 0.50f)
                            && Math.abs(existing.bounds.centerX() - newLine.bounds.centerX())
                            < Math.max(3f, Math.min(existing.bounds.width(), newLine.bounds.width()) * 0.35f);

            if (sameText && samePosition) {

                return;
            }
        }

        ocrLines.add(newLine);
    }

    // =========================================
    // REMOVE DUPLICATE OCR TOKENS
    // =========================================

    private int getOCRTokenQuality(String rawText) {

        if (rawText == null) return -100;

        String value = rawText.trim();

        int score = Math.min(value.length(), 8);

        Double parsed = parseMarkValue(value);

        if (parsed != null) {

            score += 4;

            // SPMP values are normally 0-100. Values such as 925 or 1000
            // can be valid marks where OCR has dropped the decimal point.
            if (parsed > 100 && parsed <= 1000) {
                score += 4;
            } else if (parsed >= 10 && parsed <= 100) {
                score += 2;
            }

            if (value.contains(".") || value.contains(",")) {
                score += 1;
            }
        }

        return score;
    }

    private void addOCRToken(
            String text,
            Rect bounds) {

        OcrToken newToken =
                new OcrToken(text, bounds);

        for (int i = 0; i < ocrTokens.size(); i++) {

            OcrToken existing = ocrTokens.get(i);

            boolean samePosition =
                    Math.abs(existing.centerY - newToken.centerY)
                            < Math.max(2f, Math.min(existing.bounds.height(), bounds.height()) * 0.50f)
                            && Math.abs(existing.centerX - newToken.centerX)
                            < Math.max(2f, Math.min(existing.bounds.width(), bounds.width()) * 0.40f);

            if (!samePosition) {
                continue;
            }

            // ML Kit can return two slightly different readings for the
            // same visual token. Keep the more complete numeric reading
            // instead of allowing both to compete for the same mark row.
            if (getOCRTokenQuality(text)
                    > getOCRTokenQuality(existing.text)) {

                ocrTokens.set(i, newToken);
            }

            return;
        }

        ocrTokens.add(newToken);
    }

    // =========================================
    // DETECT COURSE CODE
    // =========================================

    private CodeMatch findCourseCode(String text) {

        Matcher matcher =
                COURSE_CODE_PATTERN.matcher(text);

        if (!matcher.find()) {

            return null;
        }

        String prefix = matcher.group(1)
                .replaceAll("\\s+", "")
                .toUpperCase(Locale.ROOT);

        String numbers = matcher.group(2)
                .replaceAll("\\s+", "")
                .toUpperCase(Locale.ROOT);

        if (prefix.equals("MIPU")
                || prefix.equals("HPU")) {

            prefix = "MPU";
        }

        // Accept the PMJ course-code prefixes used by S-Helper.
        // This prevents warning text such as UTD15101 from becoming a subject.
        if (!prefix.equals("DBM")
                && !prefix.equals("DFC")
                && !prefix.equals("DFP")
                && !prefix.equals("DFK")
                && !prefix.equals("DFT")
                && !prefix.equals("MPU")) {

            return null;
        }

        numbers = numbers
                .replace('O', '0')
                .replace('Q', '0')
                .replace('I', '1')
                .replace('L', '1')
                .replace('S', '5')
                .replace('B', '8')
                .replace('Z', '2');

        return new CodeMatch(
                prefix + numbers,
                matcher.end());
    }

    // Recover course codes when ML Kit drops or confuses a digit.
    // The subject title is used as a second check, not the OCR code alone.
    private String correctCourseCodeFromSubject(
            String detectedCode,
            String subjectName) {

        String name = normalizeOCRToken(subjectName);

        if (name.contains("DISCRETEMATHEMATICS")) return "DBM20153";
        if (name.contains("PROGRAMMINGFUNDAMENTALS")) return "DFC10353";
        if (name.contains("DATABASEFUNDAMENTALS")) return "DFC20283";
        if (name.contains("NETWORKANDDATACOMMUNICATION")) return "DFC20293";
        if (name.contains("CYBERSECURITYFUNDAMENTALS")) return "DFC20313";
        if (name.contains("PENGAJIANISLAM")) return "MPU23162";
        if (name.contains("KELABPERSATUAN2")) return "MPU24061";

        return detectedCode;
    }

    // =========================================
    // CLEAN SUBJECT NAME
    // =========================================

    private String cleanSubjectName(String name) {

        if (name == null) return "";

        name = name.replaceAll(
                "(?i)\\bPENSYARAH\\b.*$",
                "");

        name = name.replaceAll(
                "(?i)\\bPENSY\\b.*$",
                "");

        name = name.replaceAll(
                "(?i)\\bKURSUS\\s*:?\\s*.*$",
                "");

        name = name.replaceAll(
                "^[^A-Za-z]+",
                "");

        name = name.replaceAll(
                "\\s+",
                " ").trim();

        name = name.toUpperCase(Locale.ROOT);

        // Remove a stray OCR character sometimes detected before this title.
        name = name.replaceFirst(
                "(?i)^A\\s+(?=DATABASE\\s+FUNDAMENTALS\\b)",
                "");

        // Correct a common ML Kit OCR mistake in this subject name.
        name = name.replaceAll(
                "(?i)\\bPENGAJIAN\\s+ISLAKE\\b",
                "PENGAJIAN ISLAM");

        name = name.replaceAll(
                "(?i)\\bPENGAJIAN\\s+ISLAME\\b",
                "PENGAJIAN ISLAM");

        name = name.replaceAll(
                "(?i)\\bPENGAJIAN\\s+ISLAK\\b",
                "PENGAJIAN ISLAM");

        return name;
    }

    // =========================================
    // VALIDATE SUBJECT NAME
    // =========================================

    private boolean isValidSubjectName(String name) {

        if (name == null || name.trim().length() < 4) {
            return false;
        }

        String upper = name.toUpperCase(Locale.ROOT)
                .replaceAll("\\s+", " ")
                .trim();

        String[] unwanted = {
                "KOD & NAMA",
                "KREDIT",
                "STATUS",
                "SESI SEMASA",
                "NAMA",
                "KELAS SEMASA",
                "PENSYARAH",
                "MARKAH PENILAIAN",
                "JENIS PENILAIAN",
                "DEMONSTRATION",
                "PRACTICAL WORK",
                "PROBLEM BASED",
                "THEORY TEST",
                "CASE STUDY",
                "QUIZ",
                "SEKIRANYA",
                "KESILAPAN",
                "SILA MAKLUMKAN",
                "MAKLUMKAN SEMULA",
                "MARKAH YANG DIBERIKAN",
                "TIDAK SAMA",
                "TINDAKAN PEMBETULAN",
                "PEMBETULAN DIMINTA",
                "STATUS PENGESAHAN"
        };

        for (String word : unwanted) {
            if (upper.contains(word)) {
                return false;
            }
        }

        return upper.matches(".*[A-Z]{3,}.*");
    }

    // =========================================
    // EXTRACT SUBJECT NAME
    // =========================================

    private String extractSubjectName(
            OcrLine codeLine,
            CodeMatch codeMatch,
            ArrayList<OcrLine> sortedLines,
            int courseIndex) {

        String inlineName = "";

        if (codeMatch.endPosition >= 0
                && codeMatch.endPosition < codeLine.text.length()) {

            inlineName = cleanSubjectName(
                    codeLine.text.substring(codeMatch.endPosition));
        }

        boolean suspicious =
                inlineName.split("\\s+").length > 5;

        if (!inlineName.isEmpty()
                && !suspicious
                && isValidSubjectName(inlineName)) {
            return inlineName;
        }

        // Only inspect a nearby line in the same subject row.
        // Do not search far enough to borrow the next subject's name.
        float maxDistance = Math.max(24f, imageHeight * 0.018f);

        for (int i = courseIndex + 1;
             i < sortedLines.size();
             i++) {

            OcrLine next = sortedLines.get(i);

            if (findCourseCode(next.text) != null) {
                break;
            }

            float distance =
                    next.bounds.top - codeLine.bounds.bottom;

            if (distance < 0) {
                continue;
            }

            if (distance > maxDistance) {
                break;
            }

            String candidate = cleanSubjectName(next.text);

            if (isValidSubjectName(candidate)) {
                return candidate;
            }
        }

        return "";
    }

    // =========================================
    // EXTRACT ALL SUBJECTS
    // =========================================

    private void extractSubjects() {

        detectedSubjects.clear();

        Collections.sort(
                ocrLines,
                Comparator.comparingInt(
                        line -> line.bounds.top));

        ArrayList<CourseRecord> courses =
                new ArrayList<>();

        // Detect course codes from the left side of the SPMP screenshot.
        // A repeated code is ignored only when it is clearly the same
        // subject/row. This avoids accidentally dropping another subject
        // if OCR reads two different course codes as the same value.
        for (int i = 0; i < ocrLines.size(); i++) {

            OcrLine line = ocrLines.get(i);

            CodeMatch match = findCourseCode(line.text);

            if (match == null) continue;

            // PMJ SPMP places subject codes in the left subject column.
            // Ignore code-like text from assessment tables and warning text
            // on the right side of the screenshot.
            if (line.bounds.centerX() > imageWidth * 0.40f) {
                continue;
            }

            String subjectName = extractSubjectName(
                    line,
                    match,
                    ocrLines,
                    i);

            // Do not display course-code-like text from warning paragraphs
            // as a subject. A real subject must have a valid nearby name.
            if (!isValidSubjectName(subjectName)) {
                continue;
            }

            String normalizedName = normalizeOCRToken(subjectName);

            String correctedCourseCode =
                    correctCourseCodeFromSubject(
                            match.code,
                            subjectName);

            boolean duplicate = false;

            for (CourseRecord existing : courses) {

                String existingName =
                        normalizeOCRToken(existing.subjectName);

                boolean sameName = !normalizedName.isEmpty()
                        && normalizedName.equals(existingName);

                boolean sameCode = existing.courseCode != null
                        && existing.courseCode.equalsIgnoreCase(
                        correctedCourseCode);

                float verticalDistance = existing.codeLine == null
                        ? Float.MAX_VALUE
                        : Math.abs(
                        existing.codeLine.bounds.centerY()
                                - line.bounds.centerY());

                boolean sameRow = verticalDistance
                        < Math.max(22f, imageHeight * 0.018f);

                // A matching subject title is a duplicate even if OCR
                // misreads one or more digits in the course code.
                if (sameName || (sameCode && sameRow)) {
                    duplicate = true;
                    break;
                }
            }

            if (duplicate) continue;

            CourseRecord record = new CourseRecord(
                    correctedCourseCode,
                    subjectName,
                    line);

            // Credit hours remain editable in the subject details.
            record.creditHours = -1;

            courses.add(record);
            detectedSubjects.add(record);
        }

        // Extract only the student's mark and the full mark columns.
        // Class highest, lowest, average and verification columns are ignored.
        extractAssessmentMarks(courses);
    }

    // =========================================
    // ASSESSMENT OCR HELPERS
    // =========================================

    private String normalizeOCRToken(String value) {

        if (value == null) return "";

        return value.toUpperCase(Locale.ROOT)
                .replaceAll("[^A-Z0-9]", "");
    }

    private boolean isObtainedHeader(String value) {

        String normalized = normalizeOCRToken(value);

        return normalized.contains("PEROLEH");
    }

    private boolean isFullMarksHeader(String value) {

        String normalized = normalizeOCRToken(value);

        return normalized.contains("PENUH");
    }

    private boolean isJenisHeader(String value) {

        String normalized = normalizeOCRToken(value);

        // ML Kit can misread the small "JENIS" heading in several ways.
        return normalized.equals("JENIS")
                || normalized.equals("JERIE")
                || normalized.equals("JENI")
                || normalized.equals("JENIE")
                || normalized.equals("JERIS")
                || normalized.equals("JEN1S")
                || (normalized.startsWith("JEN")
                && normalized.length() <= 5)
                || (normalized.startsWith("JER")
                && normalized.length() <= 5);
    }

    private float median(ArrayList<Float> values, float fallback) {

        if (values == null || values.isEmpty()) return fallback;

        ArrayList<Float> sorted = new ArrayList<>(values);

        Collections.sort(sorted);

        int middle = sorted.size() / 2;

        if (sorted.size() % 2 == 0) {

            return (sorted.get(middle - 1) + sorted.get(middle)) / 2f;
        }

        return sorted.get(middle);
    }

    // The PMJ SPMP layout places "Markah Anda Perolehi" and
    // "Markah Penuh" in the first two numeric columns. Use their
    // expected horizontal zones when OCR returns a misplaced header box.
    private float getObtainedColumnX(ArrayList<Float> detectedXs) {

        float fallback = imageWidth * 0.652f;

        // Prioritise the actual OCR-detected header position.
        return median(detectedXs, fallback);
    }
    private float getFullMarksColumnX(ArrayList<Float> detectedXs) {

        float fallback = imageWidth * 0.694f;

        // Prioritise the actual OCR-detected header position.
        return median(detectedXs, fallback);
    }

    private ArrayList<AssessmentHeader> detectAssessmentHeaders() {

        ArrayList<AssessmentHeader> headers =
                new ArrayList<>();

        ArrayList<OcrToken> jenisMarkers =
                new ArrayList<>();

        ArrayList<OcrToken> obtainedMarkers =
                new ArrayList<>();

        ArrayList<OcrToken> fullMarkers =
                new ArrayList<>();

        for (OcrToken token : ocrTokens) {

            if (token.centerX < imageWidth * 0.40f) {
                continue;
            }

            if (isObtainedHeader(token.text)) {

                obtainedMarkers.add(token);

            } else if (isFullMarksHeader(token.text)) {

                fullMarkers.add(token);
            }

            // ML Kit may misread "JENIS" on the small SPMP header.
            if (isJenisHeader(token.text)) {
                jenisMarkers.add(token);
            }
        }

        Collections.sort(
                jenisMarkers,
                Comparator.comparingDouble(token -> token.centerY));

        // "Jenis" normally appears once at the top of every assessment table.
        for (OcrToken token : jenisMarkers) {

            AssessmentHeader header =
                    new AssessmentHeader();

            header.markerYs.add(token.centerY);

            headers.add(header);
        }

        ArrayList<OcrToken> allColumnMarkers =
                new ArrayList<>();

        allColumnMarkers.addAll(obtainedMarkers);
        allColumnMarkers.addAll(fullMarkers);

        Collections.sort(
                allColumnMarkers,
                Comparator.comparingDouble(token -> token.centerY));

        // Attach the two mark-column headings to their own table.
        // The wider tolerance accommodates OCR boxes that span multiple
        // lines in the narrow SPMP table headings.
        for (OcrToken token : allColumnMarkers) {

            AssessmentHeader selected = null;

            float nearestDistance = Float.MAX_VALUE;

            for (AssessmentHeader header : headers) {

                float distance = Math.abs(
                        header.centerY() - token.centerY);

                if (distance <= 90f
                        && distance < nearestDistance) {

                    nearestDistance = distance;
                    selected = header;
                }
            }

            if (selected == null) {

                selected = new AssessmentHeader();

                headers.add(selected);
            }

            selected.markerYs.add(token.centerY);

            if (isObtainedHeader(token.text)) {

                selected.obtainedXs.add(token.centerX);

            } else if (isFullMarksHeader(token.text)) {

                selected.fullXs.add(token.centerX);
            }
        }

        if (headers.isEmpty()) {
            return headers;
        }

        Collections.sort(
                headers,
                Comparator.comparingDouble(
                        AssessmentHeader::centerY));

        // Merge headers that belong to the same visual table.
        // This handles cases where ML Kit recognizes "Jenis", "Perolehi"
        // and "Penuh" at slightly different vertical positions.
        ArrayList<AssessmentHeader> merged =
                new ArrayList<>();

        for (AssessmentHeader current : headers) {

            if (merged.isEmpty()) {

                merged.add(current);
                continue;
            }

            AssessmentHeader previous =
                    merged.get(merged.size() - 1);

            // The three header labels can occupy different baselines.
            // Merge them more generously; adjacent subject tables are much
            // farther apart than this threshold.
            if (Math.abs(
                    previous.centerY() - current.centerY()) <= 65f) {

                previous.markerYs.addAll(current.markerYs);
                previous.obtainedXs.addAll(current.obtainedXs);
                previous.fullXs.addAll(current.fullXs);

            } else {

                merged.add(current);
            }
        }

        Collections.sort(
                merged,
                Comparator.comparingDouble(
                        AssessmentHeader::centerY));

        return merged;
    }

    private Double parseMarkValue(String rawValue) {

        if (rawValue == null) return null;

        String value = rawValue.trim()
                .toUpperCase(Locale.ROOT)
                .replace(',', '.')
                .replace('O', '0')
                .replace('Q', '0')
                .replace('I', '1')
                .replace('L', '1');

        // ML Kit commonly reads the digit 8 as the letter B in marks,
        // e.g. "B5.0" should be interpreted as "85.0".
        if (value.matches("^B[0-9].*")) {
            value = "8" + value.substring(1);
        }

        value = value.replaceAll("[^0-9.]", "");

        if (value.isEmpty()) return null;

        int firstDot = value.indexOf('.');

        if (firstDot >= 0) {

            String beforeDot = value.substring(0, firstDot + 1);

            String afterDot = value.substring(firstDot + 1)
                    .replace(".", "");

            value = beforeDot + afterDot;
        }

        try {

            double parsed = Double.parseDouble(value);

            if (Double.isNaN(parsed)
                    || Double.isInfinite(parsed)
                    || parsed < 0
                    || parsed > 1000) {

                return null;
            }

            return parsed;

        } catch (NumberFormatException e) {

            return null;
        }
    }

    private boolean isAssessmentLabelToken(String rawValue) {

        String value = normalizeOCRToken(rawValue);

        if (value.isEmpty()) return false;

        String[] ignored = {
                "JENIS", "PENILAIAN", "MARKAH", "ANDA", "PEROLEHI",
                "PENUH", "TERTINGGI", "TERENDAH", "PURATA",
                "KESELURUHAN", "DALAM", "KELAS", "STATUS",
                "PENGESAHAN", "PERINGATAN", "SEKIRANYA",
                "KESILAPAN", "MAKLUMKAN", "PENSYARAH",
                "PEMBETULAN", "TINDAKAN", "DIBERIKAN",
                "DITERIMA", "DIMINTA", "SILA"
        };

        for (String word : ignored) {

            if (value.contains(word)) return false;
        }

        return true;
    }

    private String getAssessmentNameAtY(
            float rowY,
            float obtainedX,
            float rowTolerance) {

        float leftLimit = imageWidth * 0.45f;

        float rightLimit = obtainedX - Math.max(6f, imageWidth * 0.008f);

        // First use complete OCR lines. This is more reliable than rebuilding
        // long labels from individual word tokens, especially for labels such
        // as "PROBLEM BASED ASSIGNMENT 1" and "PRACTICAL WORK 2".
        OcrLine bestLine = null;
        float bestLineDistance = Float.MAX_VALUE;

        float lineTolerance = Math.max(20f, rowTolerance + 4f);

        for (OcrLine line : ocrLines) {

            if (line == null || line.bounds == null) continue;

            float lineX = line.bounds.centerX();

            if (lineX < leftLimit || lineX >= rightLimit) {
                continue;
            }

            float distance = Math.abs(line.bounds.centerY() - rowY);

            if (distance > lineTolerance
                    || distance >= bestLineDistance) {
                continue;
            }

            if (isValidAssessmentName(line.text)
                    && !isWarningAssessmentLabel(line.text)) {

                bestLine = line;
                bestLineDistance = distance;
            }
        }

        if (bestLine != null) {
            return bestLine.text
                    .replaceAll("\\s+", " ")
                    .trim();
        }

        // Fallback to individual OCR tokens if ML Kit did not produce a
        // complete assessment-label line.
        ArrayList<OcrToken> labelTokens = new ArrayList<>();

        float tokenTolerance = Math.min(rowTolerance, 18f);

        for (OcrToken token : ocrTokens) {

            if (token.centerX < leftLimit
                    || token.centerX >= rightLimit
                    || Math.abs(token.centerY - rowY) > tokenTolerance) {

                continue;
            }

            if (isAssessmentLabelToken(token.text)) {
                labelTokens.add(token);
            }
        }

        Collections.sort(
                labelTokens,
                Comparator.comparingDouble(token -> token.centerX));

        StringBuilder name = new StringBuilder();

        for (OcrToken token : labelTokens) {

            String part = token.text == null
                    ? ""
                    : token.text.trim();

            if (part.isEmpty()) continue;

            if (name.length() > 0) name.append(' ');

            name.append(part);
        }

        return name.toString().replaceAll("\\s+", " ").trim();
    }

    // SPMP repeats a warning paragraph above every assessment table.
    // OCR can occasionally combine words from that paragraph with a nearby
    // mark row. These terms identify the warning text, not an assessment.
    private boolean isWarningAssessmentLabel(String rawName) {

        String value = normalizeOCRToken(rawName);

        if (value.isEmpty()) return false;

        String[] warningWords = {
                "SEKIRANYA",
                "PEMBETULAN",
                "MAKLUMKAN",
                "PENSYARAH",
                "PERINGATAN",
                "TIDAKSAMA",
                "DIMINTA",
                "TINDAKAN",
                "DIBERIKAN",
                "DITERIMA",
                "SILIN",
                "SILA"
        };

        for (String word : warningWords) {
            if (value.contains(word)) {
                return true;
            }
        }

        return false;
    }


    // Accept different assessment names dynamically.
    private boolean isValidAssessmentName(String rawName) {

        if (rawName == null) {
            return false;
        }

        String cleaned = rawName
                .replaceAll("\\s+", " ")
                .trim();

        String value = normalizeOCRToken(cleaned);

        // Reject empty text and warning paragraphs.
        if (value.isEmpty()
                || isWarningAssessmentLabel(cleaned)) {

            return false;
        }

        // Assessment names must contain at least two letters.
        String lettersOnly = value.replaceAll("[^A-Z]", "");

        if (lettersOnly.length() < 2) {
            return false;
        }

        // Reject unusually long text that is likely unrelated information.
        if (cleaned.length() > 70) {
            return false;
        }

        // Ignore common SPMP table headings.
        String[] ignoredLabels = {
                "JENIS",
                "JENISPENILAIAN",
                "PENILAIAN",
                "MARKAH",
                "MARKAHANDA",
                "MARKAHANDAPEROLEHI",
                "MARKAHPENUH",
                "PEROLEHI",
                "PENUH",
                "TERTINGGI",
                "TERENDAH",
                "PURATA",
                "KESELURUHAN",
                "DALAMKELAS",
                "STATUS",
                "PENGESAHAN",
                "KURSUS",
                "KODKURSUS",
                "NAMAKURSUS",
                "SUBJEK",
                "JUMLAH",
                "SEMESTER",
                "PENSYARAH"
        };

        for (String ignored : ignoredLabels) {

            if (value.equals(ignored)) {
                return false;
            }
        }

        // Accept any other reasonable assessment name.
        return true;
    }


    private ArrayList<AssessmentLabelAnchor> getAssessmentLabelAnchors(
            float startY,
            float endY,
            float obtainedX) {

        ArrayList<OcrLine> candidateLines = new ArrayList<>();

        float leftLimit = imageWidth * 0.40f;
        float rightLimit = obtainedX - Math.max(6f, imageWidth * 0.008f);

        for (OcrLine line : ocrLines) {

            if (line == null || line.bounds == null) {
                continue;
            }

            float centerY = line.bounds.centerY();
            float centerX = line.bounds.centerX();

            if (centerY <= startY || centerY >= endY) {
                continue;
            }

            if (centerX < leftLimit || centerX >= rightLimit) {
                continue;
            }

            if (!isValidAssessmentName(line.text)
                    || isWarningAssessmentLabel(line.text)) {
                continue;
            }

            candidateLines.add(line);
        }

        Collections.sort(
                candidateLines,
                Comparator.comparingDouble(
                        line -> line.bounds.centerY()));

        ArrayList<AssessmentLabelAnchor> anchors =
                new ArrayList<>();

        float mergeDistance = Math.max(
                11f,
                Math.min(15f, imageHeight * 0.008f));

        for (OcrLine line : candidateLines) {

            String text = line.text == null
                    ? ""
                    : line.text.replaceAll("\\s+", " ").trim();

            if (text.isEmpty()) {
                continue;
            }

            float centerY = line.bounds.centerY();

            if (anchors.isEmpty()) {

                anchors.add(
                        new AssessmentLabelAnchor(centerY, text));

                continue;
            }

            AssessmentLabelAnchor previous =
                    anchors.get(anchors.size() - 1);

            if (Math.abs(previous.centerY - centerY) <= mergeDistance) {

                // Some SPMP labels wrap across two lines, e.g.
                // "PROBLEM BASED" + "ASSIGNMENT 1".
                if (!normalizeOCRToken(previous.name)
                        .contains(normalizeOCRToken(text))) {

                    previous.name = previous.name + " " + text;
                }

                previous.centerY =
                        (previous.centerY + centerY) / 2f;

            } else {

                anchors.add(
                        new AssessmentLabelAnchor(centerY, text));
            }
        }

        ArrayList<AssessmentLabelAnchor> validAnchors =
                new ArrayList<>();

        for (AssessmentLabelAnchor anchor : anchors) {

            if (isValidAssessmentName(anchor.name)
                    && !isWarningAssessmentLabel(anchor.name)) {

                validAnchors.add(anchor);
            }
        }

        return validAnchors;
    }

    private OcrToken findNearestUnusedMarkToken(
            ArrayList<OcrToken> tokens,
            float targetY,
            float rowTolerance,
            float targetX,
            Set<OcrToken> usedTokens) {

        OcrToken best = null;
        double bestScore = Double.MAX_VALUE;

        for (OcrToken token : tokens) {

            if (usedTokens.contains(token)) {
                continue;
            }

            Double value = parseMarkValue(token.text);

            if (value == null) {
                continue;
            }

            double yDistance = Math.abs(token.centerY - targetY);
            double xDistance = Math.abs(token.centerX - targetX);

            if (yDistance > rowTolerance) {
                continue;
            }

            // Vertical alignment is the primary signal. Horizontal distance
            // breaks ties when OCR gives multiple candidates on one row.
            double score = (yDistance * 2.0) + (xDistance * 0.15);

            if (score < bestScore) {
                bestScore = score;
                best = token;
            }
        }

        return best;
    }

    private double[] normalizeAssessmentMarkPair(
            double obtainedValue,
            double fullValue) {

        double obtained = obtainedValue;
        double full = fullValue;

        // Correct the common missing-decimal cases: 925 -> 92.5,
        // 1000 -> 100.0, 200 -> 20.0, etc.
        if (full > 100
                && full <= 1000
                && full % 10 == 0) {

            full = full / 10.0;

            if (obtained > 100) {
                obtained = obtained / 10.0;
            }

        } else if (obtained > full
                && obtained > 100
                && obtained / 10.0 <= full) {

            obtained = obtained / 10.0;
        }

        return new double[]{obtained, full};
    }

    private ArrayList<AssessmentRow> extractAssessmentRows(
            float obtainedX,
            float fullX,
            float startY,
            float endY) {

        ArrayList<AssessmentRow> rows =
                new ArrayList<>();

        float columnGap = Math.abs(fullX - obtainedX);

        float xTolerance = Math.max(
                9f,
                Math.min(
                        16f,
                        Math.min(
                                imageWidth * 0.022f,
                                columnGap * 0.48f)));

        ArrayList<OcrToken> obtainedTokens =
                new ArrayList<>();

        ArrayList<OcrToken> fullTokens =
                new ArrayList<>();

        for (OcrToken token : ocrTokens) {

            if (token.centerY <= startY
                    || token.centerY >= endY) {
                continue;
            }

            if (parseMarkValue(token.text) == null) {
                continue;
            }

            if (Math.abs(token.centerX - obtainedX) <= xTolerance) {
                obtainedTokens.add(token);
            }

            if (Math.abs(token.centerX - fullX) <= xTolerance) {
                fullTokens.add(token);
            }
        }

        ArrayList<AssessmentLabelAnchor> labels =
                getAssessmentLabelAnchors(
                        startY,
                        endY,
                        obtainedX);

        // Use the assessment label as the row anchor. This avoids pairing a
        // mark from one assessment with a mark from the next assessment just
        // because their OCR bounding boxes are close vertically.
        if (!labels.isEmpty()) {

            Set<OcrToken> usedObtainedTokens =
                    new HashSet<>();

            Set<OcrToken> usedFullTokens =
                    new HashSet<>();

            float baseTolerance = Math.max(
                    26f,
                    Math.min(34f, imageHeight * 0.020f));

            for (int i = 0; i < labels.size(); i++) {

                AssessmentLabelAnchor label = labels.get(i);

                float nearestLabelGap = Float.MAX_VALUE;

                if (i > 0) {
                    nearestLabelGap = Math.min(
                            nearestLabelGap,
                            label.centerY - labels.get(i - 1).centerY);
                }

                if (i + 1 < labels.size()) {
                    nearestLabelGap = Math.min(
                            nearestLabelGap,
                            labels.get(i + 1).centerY - label.centerY);
                }

                float rowTolerance = baseTolerance;

                if (nearestLabelGap != Float.MAX_VALUE
                        && nearestLabelGap > 0) {

                    rowTolerance = Math.min(
                            baseTolerance,
                            Math.max(14f, nearestLabelGap * 0.48f));
                }

                OcrToken obtainedToken =
                        findNearestUnusedMarkToken(
                                obtainedTokens,
                                label.centerY,
                                rowTolerance,
                                obtainedX,
                                usedObtainedTokens);

                OcrToken fullToken =
                        findNearestUnusedMarkToken(
                                fullTokens,
                                label.centerY,
                                rowTolerance,
                                fullX,
                                usedFullTokens);

                if (obtainedToken == null || fullToken == null) {
                    continue;
                }

                Double obtainedValue =
                        parseMarkValue(obtainedToken.text);

                Double fullValue =
                        parseMarkValue(fullToken.text);

                if (obtainedValue == null || fullValue == null) {
                    continue;
                }

                double[] corrected =
                        normalizeAssessmentMarkPair(
                                obtainedValue,
                                fullValue);

                double correctedObtained = corrected[0];
                double correctedFull = corrected[1];

                if (correctedFull <= 0
                        || correctedObtained < 0
                        || correctedObtained > correctedFull) {
                    continue;
                }

                usedObtainedTokens.add(obtainedToken);
                usedFullTokens.add(fullToken);

                rows.add(
                        new AssessmentRow(
                                label.centerY,
                                label.name,
                                correctedObtained,
                                correctedFull));
            }

            Collections.sort(
                    rows,
                    Comparator.comparingDouble(
                            row -> row.centerY));

            return rows;
        }

        // Fallback: if ML Kit cannot recognise assessment labels as complete
        // lines, retain the previous token-based extraction behaviour.
        return extractAssessmentRowsLegacy(
                obtainedTokens,
                fullTokens,
                obtainedX,
                fullX);
    }

    private ArrayList<AssessmentRow> extractAssessmentRowsLegacy(
            ArrayList<OcrToken> obtainedTokens,
            ArrayList<OcrToken> fullTokens,
            float obtainedX,
            float fullX) {

        ArrayList<AssessmentRow> rows =
                new ArrayList<>();

        float rowTolerance = Math.max(
                16f,
                Math.min(24f, imageHeight * 0.015f));

        Collections.sort(
                obtainedTokens,
                Comparator.comparingDouble(
                        token -> token.centerY));

        Set<OcrToken> usedFullTokens =
                new HashSet<>();

        for (OcrToken obtainedToken : obtainedTokens) {

            OcrToken matchingFullToken = null;
            double closestDistance = Double.MAX_VALUE;

            for (OcrToken fullToken : fullTokens) {

                if (usedFullTokens.contains(fullToken)) {
                    continue;
                }

                double distance = Math.abs(
                        fullToken.centerY - obtainedToken.centerY);

                if (distance <= rowTolerance
                        && distance < closestDistance) {

                    closestDistance = distance;
                    matchingFullToken = fullToken;
                }
            }

            if (matchingFullToken == null) {
                continue;
            }

            Double obtainedValue =
                    parseMarkValue(obtainedToken.text);

            Double fullValue =
                    parseMarkValue(matchingFullToken.text);

            if (obtainedValue == null || fullValue == null) {
                continue;
            }

            double[] corrected =
                    normalizeAssessmentMarkPair(
                            obtainedValue,
                            fullValue);

            double correctedObtained = corrected[0];
            double correctedFull = corrected[1];

            if (correctedFull <= 0
                    || correctedObtained < 0
                    || correctedObtained > correctedFull) {
                continue;
            }

            float rowY =
                    (obtainedToken.centerY
                            + matchingFullToken.centerY) / 2f;

            String assessmentName = getAssessmentNameAtY(
                    rowY,
                    obtainedX,
                    rowTolerance);

            if (!isValidAssessmentName(assessmentName)) {
                continue;
            }

            usedFullTokens.add(matchingFullToken);

            rows.add(
                    new AssessmentRow(
                            rowY,
                            assessmentName,
                            correctedObtained,
                            correctedFull));
        }

        Collections.sort(
                rows,
                Comparator.comparingDouble(
                        row -> row.centerY));

        return rows;
    }

    // Find the subject whose left-side course-code row is closest to
    // this assessment row. In the SPMP layout, each subject's assessment
    // table is horizontally aligned with its course record on the left.
    private CourseRecord findNearestCourseForAssessmentY(
            ArrayList<CourseRecord> courses,
            float rowY) {

        CourseRecord nearestCourse = null;
        float nearestDistance = Float.MAX_VALUE;

        for (CourseRecord course : courses) {

            if (course == null || course.codeLine == null) {
                continue;
            }

            float distance = Math.abs(
                    course.codeLine.bounds.centerY() - rowY);

            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearestCourse = course;
            }
        }

        // Do not attach isolated OCR marks far away from any subject row.
        float maximumDistance = Math.max(140f, imageHeight * 0.12f);

        if (nearestDistance > maximumDistance) {
            return null;
        }

        return nearestCourse;
    }

    private boolean assessmentAlreadyExists(
            CourseRecord course,
            AssessmentRow row) {

        String newName = normalizeOCRToken(row.name);

        for (AssessmentRecord existing : course.assessments) {

            String oldName =
                    normalizeOCRToken(existing.assessmentName);

            boolean sameMarks =
                    Math.abs(existing.obtainedMarks - row.obtainedMarks) < 0.01
                            && Math.abs(existing.fullMarks - row.fullMarks) < 0.01;

            boolean sameName =
                    !newName.isEmpty() && newName.equals(oldName);

            if (sameMarks && sameName) {
                return true;
            }
        }

        return false;
    }

    private void extractAssessmentMarks(ArrayList<CourseRecord> courses) {

        if (courses == null || courses.isEmpty() || ocrTokens.isEmpty()) {
            return;
        }

        if (!visualTables.isEmpty()) {
            extractVisualAssessmentMarks(courses);
            return;
        }

        ArrayList<AssessmentHeader> headers = detectAssessmentHeaders();

        if (headers.isEmpty()) {
            // If the table headings cannot be located reliably, do not guess
            // which marks belong to which subject.
            for (CourseRecord course : courses) {
                course.assessments.clear();
                course.ocrNeedsReview = true;
                recalculatePB(course);
            }
            return;
        }

        Collections.sort(
                headers,
                Comparator.comparingDouble(AssessmentHeader::centerY));

        ArrayList<Float> allObtainedXs = new ArrayList<>();
        ArrayList<Float> allFullXs = new ArrayList<>();

        for (AssessmentHeader header : headers) {
            allObtainedXs.addAll(header.obtainedXs);
            allFullXs.addAll(header.fullXs);
        }

        float globalObtainedX =
                getObtainedColumnX(allObtainedXs);

        float globalFullX =
                getFullMarksColumnX(allFullXs);

        // Course rows are sorted top-to-bottom. Each SPMP assessment table
        // is bounded by its own header and the next table header, not by the
        // vertical position of the course-code text in the left column.
        ArrayList<CourseRecord> sortedCourses =
                new ArrayList<>(courses);

        Collections.sort(
                sortedCourses,
                Comparator.comparingDouble(
                        course -> course.codeLine == null
                                ? Float.MAX_VALUE
                                : course.codeLine.bounds.centerY()));

        Set<CourseRecord> assignedCourses = new HashSet<>();

        for (int i = 0; i < headers.size(); i++) {

            AssessmentHeader header = headers.get(i);

            float tableTop = header.centerY() + 6f;

            float tableBottom = i + 1 < headers.size()
                    ? headers.get(i + 1).centerY() - 6f
                    : imageHeight;

            if (tableBottom <= tableTop) {
                continue;
            }

            float tableCenter = (tableTop + tableBottom) / 2f;

            // Associate this assessment table with the closest unassigned
            // subject-code row inside the same vertical table section.
            CourseRecord tableCourse = null;
            float closestDistance = Float.MAX_VALUE;

            for (CourseRecord course : sortedCourses) {

                if (course == null
                        || course.codeLine == null
                        || assignedCourses.contains(course)) {
                    continue;
                }

                float courseY = course.codeLine.bounds.centerY();

                if (courseY < header.centerY() - 35f
                        || courseY >= tableBottom) {
                    continue;
                }

                float distance = Math.abs(courseY - tableCenter);

                if (distance < closestDistance) {
                    closestDistance = distance;
                    tableCourse = course;
                }
            }

            // Never attach a table to a subject from another section.
            if (tableCourse == null) {
                continue;
            }

            // Claim this subject for this table even if some OCR rows are
            // unreadable; a later table must not reuse the same subject.
            assignedCourses.add(tableCourse);

            AssessmentHeader selectedHeader = header;

            float obtainedX =
                    getObtainedColumnX(
                            selectedHeader.obtainedXs);

            float fullX =
                    getFullMarksColumnX(
                            selectedHeader.fullXs);

            if (Math.abs(fullX - obtainedX) < 16f) {
                continue;
            }

            ArrayList<AssessmentRow> rows =
                    extractAssessmentRows(
                            obtainedX,
                            fullX,
                            tableTop,
                            tableBottom);

            for (AssessmentRow row : rows) {

                if (row == null
                        || !isValidAssessmentName(row.name)
                        || assessmentAlreadyExists(tableCourse, row)) {
                    continue;
                }

                tableCourse.assessments.add(
                        new AssessmentRecord(
                                row.name,
                                row.obtainedMarks,
                                row.fullMarks));
            }

            recalculatePB(tableCourse);
        }

        // Subjects without a confidently matched assessment table remain
        // "PB: Not detected" instead of receiving another subject's marks.
        for (CourseRecord course : courses) {
            course.ocrNeedsReview = true;
            recalculatePB(course);
        }
    }


    // Recalculate the PB percentage using total obtained marks / total full marks.
    private void recalculatePB(CourseRecord record) {

        if (record == null) return;

        double obtained = 0.0;

        double full = 0.0;

        for (AssessmentRecord assessment : record.assessments) {

            if (assessment == null) continue;

            obtained += assessment.obtainedMarks;

            full += assessment.fullMarks;
        }

        record.totalObtainedMarks = obtained;

        record.totalFullMarks = full;

        record.pbPercentage = full > 0
                ? (obtained / full) * 100.0
                : -1.0;
    }

    private String getPBSummary(CourseRecord record) {

        if (record == null) return "PB: Not available";

        recalculatePB(record);

        if (record.pbPercentage < 0) {

            return record.ocrNeedsReview ? "PB: Review required" : "PB: Not detected";
        }

        return String.format(
                Locale.ENGLISH,
                "PB: %.2f%% (%.1f / %.1f)%s",
                record.pbPercentage,
                record.totalObtainedMarks,
                record.totalFullMarks,
                record.ocrNeedsReview ? " • Check" : "");
    }

    // =========================================
    // FINISH OCR PROCESSING
    // =========================================

    // Detect the actual table bands from screen colours, not OCR words.
    // Sample all rows; measure broad coloured stripes, never isolated text.
    private ArrayList<VisualBand> findVisualBands(boolean blue) {
        ArrayList<VisualBand> bands = new ArrayList<>();
        if (sourceBitmap == null || sourceBitmap.isRecycled()) return bands;
        int[] pixels = new int[imageWidth];
        int first = -1, last = -1, bestCount = 0, bestLeft = 0, bestRight = 0;
        int step = Math.max(1, imageWidth / 900);
        int allowedGap = Math.max(3, Math.round(imageWidth * 0.004f));
        for (int y = 0; y <= imageHeight; y++) {
            int count = 0, left = imageWidth, right = 0;
            if (y < imageHeight) {
                sourceBitmap.getPixels(pixels, 0, imageWidth, 0, y, imageWidth, 1);
                for (int x = imageWidth / 4; x < imageWidth; x += step) {
                    int c = pixels[x];
                    int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                    boolean match = blue
                            ? r < 105 && g > r + 22 && b > g + 5 && b > r + 45 && g < 190
                            : r > 180 && r > g + 22 && b > g + 2 && b < r - 5;
                    if (match) { count++; left = Math.min(left, x); right = x + step; }
                }
            }
            if (count * step >= imageWidth * (blue ? 0.20f : 0.17f)) {
                if (first < 0) first = y;
                last = y;
                if (count > bestCount) {
                    bestCount = count; bestLeft = left; bestRight = right;
                }
            } else if (first >= 0 && (y - last > allowedGap || y == imageHeight)) {
                if (last - first + 1 >= Math.max(4, imageWidth * 0.007f)
                        && bestRight - bestLeft >= imageWidth * 0.22f) {
                    bands.add(new VisualBand(first, last + 1, bestLeft, Math.min(bestRight, imageWidth)));
                }
                first = -1; last = -1; bestCount = 0;
            }
        }
        return bands;
    }

    private void beginVisualOCR() {
        visualTables.clear();
        ArrayList<VisualBand> blue = findVisualBands(true);
        ArrayList<VisualBand> pink = findVisualBands(false);
        for (int i = 0; i < blue.size(); i++) {
            VisualBand header = blue.get(i);
            VisualBand preceding = null;
            for (VisualBand notice : pink) {
                if (notice.bottom <= header.top + 2
                        && header.top - notice.bottom < imageWidth * 0.10f
                        && Math.abs(notice.left - header.left) < imageWidth * 0.05f
                        && Math.abs(notice.right - header.right) < imageWidth * 0.05f) {
                    preceding = notice;
                }
            }
            // SPMP has a pink notice immediately above each blue header.
            // This check prevents unrelated browser/UI blue bars becoming tables.
            if (preceding == null) continue;
            int bottom = imageHeight;
            for (VisualBand notice : pink) {
                if (notice.top > header.bottom
                        && Math.abs(notice.left - header.left) < imageWidth * 0.05f
                        && Math.abs(notice.right - header.right) < imageWidth * 0.05f) {
                    bottom = Math.min(bottom, notice.top);
                }
            }
            if (i + 1 < blue.size()) bottom = Math.min(bottom, blue.get(i + 1).top);
            if (bottom > header.bottom + 3) {
                VisualTable table = new VisualTable(header, preceding.top, bottom);
                detectPrintedMarkRows(table);
                visualTables.add(table);
            }
        }
        if (visualTables.isEmpty()) {
            finishOCRProcessing(); // other SPMP layouts: text-based fallback
        } else {
            processVisualColumn(0);
        }
    }

    // A physical row of dark printed digits remains visible even when OCR
    // misses both cells. Count those rows independently of recognized text.
    private void detectPrintedMarkRows(VisualTable table) {
        float width = table.right - table.left;
        int left = table.left + Math.round(width * 0.295f);
        int right = table.left + Math.round(width * 0.49f);
        int w = right - left;
        if (w < 5) return;
        int[] pixels = new int[w];
        int first = -1, last = -1;
        int gap = Math.max(3, Math.round(width * 0.009f));
        for (int y = table.top; y <= table.bottom; y++) {
            int dark = 0;
            if (y < table.bottom) {
                sourceBitmap.getPixels(pixels, 0, w, left, y, w, 1);
                for (int c : pixels) {
                    int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
                    if (r + g + b < 480) dark++;
                }
            }
            if (dark >= Math.max(3, Math.round(w * 0.05f))) {
                if (first < 0) first = y;
                last = y;
            } else if (first >= 0 && (y - last >= gap || y == table.bottom)) {
                if (last - first + 1 >= Math.max(2, Math.round(width * 0.004f)))
                    table.expectedRows.add((first + last) / 2f);
                first = -1; last = -1;
            }
        }
        // Keep the full table region for OCR, even if a faint row was not
        // recognised by the pixel scan. Extra OCR tokens trigger review.
    }

    // Small, faint SPMP digits benefit from grayscale contrast and whitespace
    // around cropped text. This does not alter the source image.
    private Bitmap improveMarkContrast(Bitmap crop) {
        int w = crop.getWidth(), h = crop.getHeight();
        int[] data = new int[w * h];
        int[] histogram = new int[256];
        crop.getPixels(data, 0, w, 0, 0, w, h);
        for (int i = 0; i < data.length; i++) {
            int c = data[i];
            int gray = (77 * ((c >> 16) & 255) + 150 * ((c >> 8) & 255) + 29 * (c & 255)) >> 8;
            data[i] = gray;
            histogram[gray]++;
        }
        int limit = Math.max(1, data.length / 100), lo = 0, hi = 255, n = 0;
        while (lo < 255 && n + histogram[lo] < limit) n += histogram[lo++];
        n = 0;
        while (hi > lo && n + histogram[hi] < limit) n += histogram[hi--];
        if (hi - lo < 10) return crop;
        for (int i = 0; i < data.length; i++) {
            int gray = Math.max(0, Math.min(255, (data[i] - lo) * 255 / (hi - lo)));
            data[i] = 0xff000000 | (gray << 16) | (gray << 8) | gray;
        }
        return Bitmap.createBitmap(data, w, h, Bitmap.Config.ARGB_8888);
    }

    // Read each label strip and each of the TWO student-mark columns
    // separately at high resolution. Class statistics are never input to
    // these recognitions. All boxes are mapped back to screenshot positions.
    private void processVisualColumn(int index) {
        if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) return;
        if (index >= visualTables.size() * 3) {
            finishOCRProcessing();
            return;
        }
        VisualTable table = visualTables.get(index / 3);
        int column = index % 3;
        float width = table.right - table.left;
        float[] boundaries = {0f, 0.290f, 0.393f, 0.495f};
        int left = table.left + Math.round(width * boundaries[column]);
        int right = table.left + Math.round(width * boundaries[column + 1]);
        int cropWidth = right - left;
        int height = table.bottom - table.top;
        if (cropWidth < 3 || height < 3) {
            table.cropFailed = true;
            processVisualColumn(index + 1);
            return;
        }
        // Keep crops small in memory but magnify little screenshot digits.
        float scale = Math.max(1f, Math.min(6f,
                Math.min(1500f / cropWidth, 2400f / height)));
        Bitmap crop = Bitmap.createBitmap(sourceBitmap, left, table.top, cropWidth, height);
        Bitmap contrasted = improveMarkContrast(crop);
        Bitmap scaled = Bitmap.createScaledBitmap(contrasted,
                Math.max(1, Math.round(cropWidth * scale)),
                Math.max(1, Math.round(height * scale)), true);
        if (crop != contrasted && crop != sourceBitmap) crop.recycle();
        if (contrasted != scaled && contrasted != sourceBitmap) contrasted.recycle();
        final int padding = 18;
        final Bitmap input = Bitmap.createBitmap(scaled.getWidth() + padding * 2,
                scaled.getHeight() + padding * 2, Bitmap.Config.ARGB_8888);
        android.graphics.Canvas canvas = new android.graphics.Canvas(input);
        canvas.drawColor(android.graphics.Color.WHITE);
        canvas.drawBitmap(scaled, padding, padding, null);
        final float scaleX = scaled.getWidth() / (float) cropWidth;
        final float scaleY = scaled.getHeight() / (float) height;
        if (scaled != sourceBitmap) scaled.recycle();
        tvCourseworkOCRStatus.setText("Reading assessment marks "
                + (index / 3 + 1) + " of " + visualTables.size() + "...");
        recognizer.process(InputImage.fromBitmap(input, 0))
                .addOnSuccessListener(result -> {
                    try {
                        if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) return;
                        ArrayList<OcrToken> target = column == 0 ? table.labels
                                : column == 1 ? table.obtained : table.full;
                        for (Text.TextBlock block : result.getTextBlocks()) {
                            for (Text.Line line : block.getLines()) {
                                Rect box = line.getBoundingBox();
                                if (box == null) continue;
                                Rect original = new Rect(left + Math.round((box.left - padding) / scaleX),
                                        table.top + Math.round((box.top - padding) / scaleY),
                                        left + Math.round((box.right - padding) / scaleX),
                                        table.top + Math.round((box.bottom - padding) / scaleY));
                                String reading = line.getText().trim();
                                if (column == 0 ? isValidAssessmentName(reading)
                                        : parseSpmpCell(reading) != null) {
                                    target.add(new OcrToken(reading, original));
                                }
                            }
                        }
                    } finally {
                        if (input != sourceBitmap && !input.isRecycled()) input.recycle();
                    }
                    processVisualColumn(index + 1);
                })
                .addOnFailureListener(error -> {
                    if (input != sourceBitmap && !input.isRecycled()) input.recycle();
                    table.cropFailed = true;
                    processVisualColumn(index + 1);
                });
    }

    // Strict parsing for a single numeric cell. Do not extract digits from
    // unrelated words or invent missing decimals/marks.
    private Double parseSpmpCell(String text) {
        if (text == null) return null;
        String value = text.trim().toUpperCase(Locale.ROOT).replaceAll("\\s+", "")
                .replace(',', '.');
        if (!value.matches("[0-9OQILB]+(\\.[0-9OQILB]+)?")
                || !value.matches(".*[0-9].*")) return null;
        value = value.replace('O', '0').replace('Q', '0')
                .replace('I', '1').replace('L', '1').replace('B', '8');
        try {
            double n = Double.parseDouble(value);
            return n >= 0 && n <= 100 ? n : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private OcrToken findCellAtY(ArrayList<OcrToken> tokens, Set<OcrToken> used,
                                 float y, float tolerance) {
        OcrToken best = null;
        float distance = tolerance + 0.01f;
        for (OcrToken token : tokens) {
            if (used.contains(token)) continue;
            float dy = Math.abs(token.centerY - y);
            if (dy < distance) { distance = dy; best = token; }
        }
        return best;
    }

    private void extractVisualAssessmentMarks(ArrayList<CourseRecord> courses) {
        Set<CourseRecord> assigned = new HashSet<>();
        for (VisualTable table : visualTables) {
            CourseRecord owner = null;
            int candidates = 0;
            for (CourseRecord course : courses) {
                if (course.codeLine == null || assigned.contains(course)) continue;
                float y = course.codeLine.bounds.centerY();
                if (y >= table.noticeTop - 3 && y < table.bottom) {
                    owner = course;
                    candidates++;
                }
            }
            // Do not assign marks to a different subject if a code is missing
            // or two codes were detected within the same table.
            if (owner == null || candidates != 1) continue;
            assigned.add(owner);
            owner.ocrNeedsReview = table.cropFailed;
            float columnWidth = (table.right - table.left) * 0.10f;
            float rowTolerance = Math.max(2f, columnWidth * 0.25f);
            table.obtained.sort(Comparator.comparingDouble(t -> t.centerY));
            table.full.sort(Comparator.comparingDouble(t -> t.centerY));
            table.labels.sort(Comparator.comparingDouble(t -> t.centerY));
            Set<OcrToken> usedObtained = new HashSet<>();
            Set<OcrToken> usedFull = new HashSet<>();
            Set<OcrToken> usedLabels = new HashSet<>();
            ArrayList<Float> rowCenters = new ArrayList<>(table.expectedRows);
            if (rowCenters.isEmpty()) {
                owner.ocrNeedsReview = true;
                for (OcrToken token : table.obtained) rowCenters.add(token.centerY);
            }
            int rowNumber = 0;
            for (float y : rowCenters) {
                rowNumber++;
                OcrToken obtained = findCellAtY(table.obtained, usedObtained, y, rowTolerance);
                OcrToken full = findCellAtY(table.full, usedFull, y, rowTolerance);
                if (obtained == null || full == null) {
                    owner.ocrNeedsReview = true;
                    continue;
                }
                usedObtained.add(obtained);
                usedFull.add(full);
                Double a = parseSpmpCell(obtained.text), b = parseSpmpCell(full.text);
                if (a == null || b == null || b <= 0 || a > b) {
                    owner.ocrNeedsReview = true;
                    continue;
                }
                StringBuilder label = new StringBuilder();
                for (OcrToken token : table.labels) {
                    if (!usedLabels.contains(token)
                            && Math.abs(token.centerY - y) <= columnWidth * 0.36f
                            && isValidAssessmentName(token.text)) {
                        if (label.length() > 0) label.append(' ');
                        label.append(token.text);
                        usedLabels.add(token);
                    }
                }
                String name = label.toString().trim();
                if (name.isEmpty()) {
                    name = "Assessment " + rowNumber;
                    owner.ocrNeedsReview = true;
                }
                owner.assessments.add(new AssessmentRecord(name, a, b));
            }
            if (usedObtained.size() != table.obtained.size()
                    || usedFull.size() != table.full.size()
                    || owner.assessments.size() != rowCenters.size()
                    || owner.assessments.isEmpty()
                    || usedLabels.size() != table.labels.size()) owner.ocrNeedsReview = true;
            recalculatePB(owner);
        }
        for (CourseRecord course : courses) {
            if (!assigned.contains(course)) course.ocrNeedsReview = true;
            recalculatePB(course);
        }
    }

    private void finishOCRProcessing() {

        if (sourceBitmap != null
                && !sourceBitmap.isRecycled()) {

            sourceBitmap.recycle();
        }

        sourceBitmap = null;

        Collections.sort(
                ocrLines,
                Comparator.comparingInt(
                        line -> line.bounds.top));

        extractSubjects();

        progressCoursework.setVisibility(View.GONE);

        btnUploadCoursework.setEnabled(true);

        if (spinnerCourseworkSemester != null) {
            spinnerCourseworkSemester.setEnabled(true);
        }

        processingCoursework = false;
        reviewingCoursework = true;

        showOCRStatus();

        displayResults();
    }

    // =========================================
    // SHOW OCR STATUS
    // =========================================

    private void showOCRStatus() {
        String semester = getSelectedSemester();
        if (semester.isEmpty()) {
            tvCourseworkOCRStatus.setText("Select an SPMP semester.");
            return;
        }
        int total = detectedSubjects.size();
        int withPB = 0;
        int markedForReview = 0;
        for (CourseRecord record : detectedSubjects) {
            if (record.ocrNeedsReview) markedForReview++;
            recalculatePB(record);
            if (record.pbPercentage >= 0) withPB++;
        }
        if (reviewingCoursework) {
            tvCourseworkOCRStatus.setText("Review required • " + semester
                    + "\n" + total + " subjects   |   " + withPB + " with PB marks"
                    + "\n" + (total < visualTables.size()
                    ? "Some subjects were not detected. Use Add Missing Subject."
                    : markedForReview > 0
                    ? markedForReview + " subjects need manual review. Tap the edit icon."
                    : "Check the marks before confirming."));
        } else if (hasSavedCoursework) {
            tvCourseworkOCRStatus.setText("Confirmed coursework • " + semester
                    + "\n" + total + " subjects   |   " + withPB + " with PB marks"
                    + "\nTap a subject to view or edit its marks.");
        } else {
            String sync = AcademicDataStore.syncStatus(this, KIND);
            if (AcademicDataStore.ERROR.equals(sync))
                tvCourseworkOCRStatus.setText("Unable to sync coursework. Check your connection and reopen.");
            else if (!AcademicDataStore.hasSnapshot(this, KIND))
                tvCourseworkOCRStatus.setText("Loading coursework from Firebase...");
            else tvCourseworkOCRStatus.setText("No saved coursework • " + semester
                    + "\nUpload an SPMP screenshot to get started.");
        }
    }

    private void displayResults() {
        displayedResults.clear();
        for (CourseRecord record : detectedSubjects) {
            displayedResults.add(record.subjectName + "\n" + record.courseCode
                    + "\n" + getPBSummary(record));
        }
        tvCourseworkOCRHeading.setText(processingCoursework ? "Extracting subjects…"
                : reviewingCoursework ? "Review Subjects" : "Your Coursework");
        tvEmptyCourseworkOCR.setText(processingCoursework ? "Reading your SPMP screenshot…"
                : reviewingCoursework ? "No subjects found. Add a subject or try another screenshot."
                : "No confirmed subjects for this semester yet.");
        reviewFooter.setVisibility(processingCoursework ? View.GONE : View.VISIBLE);
        btnAddMissingSubject.setText(detectedSubjects.isEmpty() ? "+ Add Subject Manually" : "+ Add Missing Subject");
        btnConfirmSubjects.setVisibility(!processingCoursework && reviewingCoursework
                && !detectedSubjects.isEmpty() ? View.VISIBLE : View.GONE);
        btnConfirmSubjects.setText(hasSavedCoursework ? "Save Changes" : "Confirm Subjects");
        btnUploadCoursework.setText(hasSavedCoursework || reviewingCoursework
                ? "Upload New Screenshot" : "Upload SPMP Screenshot");
        if (resultAdapter != null) {
            resultAdapter.notifyDataSetChanged();
        }
    }

    // Reopen confirmed coursework without requiring another screenshot.
    private void loadSavedCoursework() {
        clearPreviousResults();
        reviewingCoursework = false;
        hasSavedCoursework = false;
        String semester = getSelectedSemester();
        if (!semester.isEmpty()) {
            int n = extractSemesterNumber(semester);
            baseRevision = AcademicDataStore.revision(this, KIND, n);
            try {
                JSONArray saved = AcademicDataStore.subjects(this, KIND, n);
                for (int i = 0; i < saved.length(); i++) {
                    JSONObject subject = saved.optJSONObject(i);
                    if (subject == null) continue;
                    String code = subject.optString("courseCode", "").trim();
                    String name = subject.optString("subjectName", "").trim();
                    if (code.isEmpty() || name.isEmpty()) continue;
                    CourseRecord record = new CourseRecord(code, name, null);
                    record.creditHours = subject.optDouble("creditHours", -1);
                    if (Double.isNaN(record.creditHours) || Double.isInfinite(record.creditHours)) record.creditHours = -1;
                    JSONArray assessments = subject.optJSONArray("assessments");
                    if (assessments != null) {
                        for (int j = 0; j < assessments.length(); j++) {
                            JSONObject a = assessments.optJSONObject(j);
                            if (a == null) continue;
                            double obtained = a.optDouble("obtainedMarks", Double.NaN);
                            double full = a.optDouble("fullMarks", Double.NaN);
                            if (Double.isNaN(obtained) || Double.isNaN(full)
                                    || Double.isInfinite(obtained) || Double.isInfinite(full)
                                    || obtained < 0 || full <= 0 || obtained > full) continue;
                            record.assessments.add(new AssessmentRecord(a.optString("assessmentName", "Assessment"), obtained, full));
                        }
                    }
                    recalculatePB(record);
                    detectedSubjects.add(record);
                }
                hasSavedCoursework = !detectedSubjects.isEmpty();
            } catch (org.json.JSONException e) {
                Toast.makeText(this, "Unable to read saved coursework.", Toast.LENGTH_SHORT).show();
            }
        }
        showOCRStatus();
        displayResults();
        lvCourseworkOCR.setSelection(0);
    }

    // =========================================
    // SEMESTER STORAGE HELPERS
    // =========================================

    // Return the semester selected specifically for this SPMP upload.
    // This is intentionally separate from TimetableActivity's current semester.

    private String getSelectedSemester() {

        return selectedCourseworkSemester == null
                ? ""
                : selectedCourseworkSemester.trim();
    }


    // Read the student's current timetable semester separately.

    private String getCurrentTimetableSemester() {

        SharedPreferences timetablePreferences =
                TimetableStore.preferences(this);

        String semester =
                timetablePreferences.getString(
                        "selectedSemester",
                        "");

        return semester == null ? "" : semester.trim();
    }


    // Build Semester 1-5 plus any extra semesters added in Timetable.

    @Override
    protected void onResume() {
        super.onResume();
        if (academicSyncPreferences == null || !AssignmentStore.isCurrent(ownerUid)) { finish(); return; }
        AcademicDataStore.start(this, KIND);
        academicSyncPreferences.registerOnSharedPreferenceChangeListener(academicSyncListener);
        TimetableStore.start(this);
        timetableSyncPreferences = TimetableStore.preferences(this);
        timetableSyncPreferences.registerOnSharedPreferenceChangeListener(timetableSyncListener);
        appendSyncedSemesterOptions();
        refreshSavedCoursework();
    }

    private void refreshSavedCoursework() {
        if (!AssignmentStore.isCurrent(ownerUid) || isFinishing() || isDestroyed()
                || tvCourseworkOCRStatus == null || resultAdapter == null) return;
        appendSyncedSemesterOptions();
        if (savingCoursework || processingCoursework || editingCoursework || pickingSubject) return;
        if (reviewingCoursework) {
            String latest = AcademicDataStore.revision(this, KIND, extractSemesterNumber(getSelectedSemester()));
            if (!java.util.Objects.equals(baseRevision, latest))
                tvCourseworkOCRStatus.setText("Coursework changed on another device. Your draft is kept; reload before confirming.");
            return;
        }
        loadSavedCoursework();
    }

    @Override
    protected void onPause() {
        if (timetableSyncPreferences != null)
            timetableSyncPreferences.unregisterOnSharedPreferenceChangeListener(timetableSyncListener);
        if (academicSyncPreferences != null)
            academicSyncPreferences.unregisterOnSharedPreferenceChangeListener(academicSyncListener);
        super.onPause();
    }

    private void appendSyncedSemesterOptions() {
        if (courseworkSemesterOptions == null || spinnerCourseworkSemester == null) return;
        boolean changed = false;
        for (String semester : buildCourseworkSemesterOptions()) {
            if (!courseworkSemesterOptions.contains(semester)) {
                courseworkSemesterOptions.add(semester);
                changed = true;
            }
        }
        if (changed && spinnerCourseworkSemester.getAdapter() instanceof ArrayAdapter) {
            ((ArrayAdapter<?>) spinnerCourseworkSemester.getAdapter()).notifyDataSetChanged();
        }
    }

    private ArrayList<String> buildCourseworkSemesterOptions() {

        ArrayList<String> options = new ArrayList<>();

        for (int i = 1; i <= 5; i++) {
            options.add("Semester " + i);
        }

        SharedPreferences timetablePreferences =
                TimetableStore.preferences(this);

        TreeSet<Integer> extraNumbers = new TreeSet<>();

        Set<String> savedExtras =
                timetablePreferences.getStringSet(
                        "extraSemesterNumbers",
                        new HashSet<String>());

        if (savedExtras != null) {

            for (String value : savedExtras) {

                try {
                    int number = Integer.parseInt(value);

                    if (number > 5) {
                        extraNumbers.add(number);
                    }

                } catch (NumberFormatException ignored) {
                }
            }
        }

        // Include additional semesters that already have a saved timetable.
        for (String key : timetablePreferences.getAll().keySet()) {

            String prefix = "timetable_semester_";

            if (key.startsWith(prefix)) {

                try {
                    int number = Integer.parseInt(
                            key.substring(prefix.length()));

                    if (number > 5) {
                        extraNumbers.add(number);
                    }

                } catch (NumberFormatException ignored) {
                }
            }
        }

        // Also include semesters that have cloud coursework but no timetable.
        try {
            java.util.Iterator<String> keys = AcademicDataStore.records(this, KIND).keys();
            while (keys.hasNext()) {
                int n = Integer.parseInt(keys.next());
                if (n > 5) extraNumbers.add(n);
            }
        } catch (JSONException | NumberFormatException ignored) { }

        // Retain a previously selected coursework semester if it is additional.
        SharedPreferences academicPreferences =
                AcademicDataStore.preferences(this, KIND);

        String previouslySelected =
                academicPreferences.getString(
                        "selectedCourseworkSemester",
                        "");

        int previousNumber = extractSemesterNumber(previouslySelected);

        if (previousNumber > 5) {
            extraNumbers.add(previousNumber);
        }

        String currentTimetableSemester =
                timetablePreferences.getString("selectedSemester", "");

        int currentNumber =
                extractSemesterNumber(currentTimetableSemester);

        if (currentNumber > 5) {
            extraNumbers.add(currentNumber);
        }

        for (int number : extraNumbers) {
            options.add("Semester " + number);
        }

        return options;
    }


    private int extractSemesterNumber(String semester) {

        if (semester == null) {
            return -1;
        }

        Matcher matcher =
                Pattern.compile("(?i)semester\\s*(\\d+)")
                        .matcher(semester.trim());

        if (!matcher.matches()) {
            return -1;
        }

        try {
            return Integer.parseInt(matcher.group(1));

        } catch (NumberFormatException e) {
            return -1;
        }
    }


    // Add the semester selector to the existing main content layout.
    // It is created programmatically, so no XML ID changes are required.

    private void setupCourseworkSemesterSelector() {

        LinearLayout root =
                findViewById(R.id.main);

        if (root == null || root.getChildCount() < 2) {
            return;
        }

        View contentView = root.getChildAt(1);

        if (!(contentView instanceof LinearLayout)) {
            return;
        }

        LinearLayout content =
                (LinearLayout) contentView;

        LinearLayout selectorCard =
                new LinearLayout(this);

        selectorCard.setOrientation(LinearLayout.HORIZONTAL);
        selectorCard.setGravity(Gravity.CENTER_VERTICAL);
        selectorCard.setBackgroundColor(0xFFFFFFFF);
        selectorCard.setPadding(
                dp(12), dp(6), dp(12), dp(6));

        LinearLayout.LayoutParams cardParams =
                new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT);

        cardParams.bottomMargin = dp(12);
        selectorCard.setLayoutParams(cardParams);

        TextView label = new TextView(this);
        label.setText("SPMP Semester");
        label.setTextColor(0xFF172B45);
        label.setTextSize(13);
        label.setTypeface(null, android.graphics.Typeface.BOLD);

        LinearLayout.LayoutParams labelParams =
                new LinearLayout.LayoutParams(
                        dp(112),
                        LinearLayout.LayoutParams.WRAP_CONTENT);

        selectorCard.addView(label, labelParams);

        spinnerCourseworkSemester = new Spinner(this);

        LinearLayout.LayoutParams spinnerParams =
                new LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                        1f);

        selectorCard.addView(
                spinnerCourseworkSemester,
                spinnerParams);

        // Place the selector before the upload card.
        content.addView(selectorCard, 0);

        courseworkSemesterOptions =
                buildCourseworkSemesterOptions();

        ArrayAdapter<String> semesterAdapter =
                new ArrayAdapter<>(
                        this,
                        android.R.layout.simple_spinner_item,
                        courseworkSemesterOptions);

        semesterAdapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item);

        spinnerCourseworkSemester.setAdapter(semesterAdapter);

        SharedPreferences academicPreferences =
                AcademicDataStore.preferences(this, KIND);

        String savedCourseworkSemester =
                academicPreferences.getString(
                        "selectedCourseworkSemester",
                        "");

        String currentTimetableSemester =
                getCurrentTimetableSemester();

        if (!courseworkSemesterOptions.contains(savedCourseworkSemester)) {

            if (courseworkSemesterOptions.contains(currentTimetableSemester)) {
                savedCourseworkSemester = currentTimetableSemester;
            } else {
                savedCourseworkSemester = "Semester 1";
            }
        }

        selectedCourseworkSemester = savedCourseworkSemester;

        int selectedPosition =
                courseworkSemesterOptions.indexOf(
                        selectedCourseworkSemester);

        if (selectedPosition < 0) {
            selectedPosition = 0;
            selectedCourseworkSemester =
                    courseworkSemesterOptions.get(0);
        }

        settingCourseworkSemester = true;

        spinnerCourseworkSemester.setSelection(
                selectedPosition,
                false);

        settingCourseworkSemester = false;

        academicPreferences.edit()
                .putString(
                        "selectedCourseworkSemester",
                        selectedCourseworkSemester)
                .apply();

        spinnerCourseworkSemester.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        if (settingCourseworkSemester || savingCoursework
                                || position < 0
                                || position >= courseworkSemesterOptions.size()) {
                            return;
                        }

                        String newSemester =
                                courseworkSemesterOptions.get(position);

                        if (newSemester.equals(selectedCourseworkSemester)) {
                            return;
                        }

                        if (reviewingCoursework) {

                            int oldPosition =
                                    courseworkSemesterOptions.indexOf(
                                            selectedCourseworkSemester);

                            new AlertDialog.Builder(
                                    CourseworkOCRActivity.this)

                                    .setTitle("Change SPMP Semester?")

                                    .setMessage(
                                            "Unsaved changes will be discarded. Your previously confirmed coursework will remain saved. Continue?")

                                    .setNegativeButton(
                                            "Cancel",
                                            (dialog, which) -> {

                                                settingCourseworkSemester = true;

                                                spinnerCourseworkSemester.setSelection(
                                                        Math.max(0, oldPosition),
                                                        false);

                                                settingCourseworkSemester = false;
                                            })

                                    .setPositiveButton(
                                            "Continue",
                                            (dialog, which) -> {

                                                clearPreviousResults();

                                                applyCourseworkSemester(newSemester);
                                            })

                                    .setOnCancelListener(dialog -> {

                                        settingCourseworkSemester = true;

                                        spinnerCourseworkSemester.setSelection(
                                                Math.max(0, oldPosition),
                                                false);

                                        settingCourseworkSemester = false;
                                    })

                                    .show();

                        } else {

                            applyCourseworkSemester(newSemester);
                        }
                    }

                    @Override
                    public void onNothingSelected(
                            AdapterView<?> parent) {
                    }
                });
    }


    private void applyCourseworkSemester(String semester) {

        selectedCourseworkSemester = semester;

        AcademicDataStore.preferences(this, KIND)
                .edit()
                .putString(
                        "selectedCourseworkSemester",
                        semester)
                .apply();

        loadSavedCoursework();
    }


    // Convert "Semester 1" into "semester_1".

    private String getSemesterSuffix(String semester) {

        return semester.toLowerCase(Locale.ROOT)
                .replace(" ", "_");
    }


    // Get the confirmed-subjects key for the selected semester.

    private String getSemesterConfirmedSubjectsKey(String semester) {

        return "confirmed_subjects_" + getSemesterSuffix(semester);
    }


    // =========================================
    // LOAD SUBJECTS FROM THE SELECTED SPMP SEMESTER TIMETABLE
    // =========================================

    private String getSemesterTimetableKey(String semester) {

        return "timetable_" + getSemesterSuffix(semester);
    }


    private ArrayList<CourseRecord> getTimetableSubjectsForSemester(
            String semester) {

        ArrayList<CourseRecord> result = new ArrayList<>();

        SharedPreferences timetablePreferences =
                TimetableStore.preferences(this);

        // Read the timetable saved for the same semester selected
        // for the SPMP coursework results.
        String timetable =
                timetablePreferences.getString(
                        getSemesterTimetableKey(semester),
                        "");

        // Support older saved data only when the current timetable
        // semester matches the selected SPMP semester.
        if ((timetable == null || timetable.trim().isEmpty())
                && semester.equals(
                timetablePreferences.getString(
                        "selectedSemester",
                        ""))) {

            timetable = timetablePreferences.getString(
                    "timetable",
                    "");
        }

        if (timetable == null || timetable.trim().isEmpty()) {
            return result;
        }

        LinkedHashMap<String, String> subjects =
                new LinkedHashMap<>();

        String subjectName = "";

        String[] lines = timetable.split("\\r?\\n");

        for (String rawLine : lines) {

            String line = rawLine.trim();

            if (line.regionMatches(
                    true, 0, "Subject:", 0, "Subject:".length())) {

                String fullSubject =
                        line.substring("Subject:".length()).trim();

                String[] subjectParts =
                        TimetableClass.splitSubjectAndComponent(
                                fullSubject);

                subjectName = subjectParts[0].trim();

            } else if (line.regionMatches(
                    true, 0, "Course:", 0, "Course:".length())) {

                String courseCode =
                        line.substring("Course:".length())
                                .trim()
                                .toUpperCase(Locale.ROOT);

                if (!subjectName.isEmpty()
                        && !courseCode.isEmpty()
                        && !courseCode.equals("PA")
                        && !subjects.containsKey(courseCode)) {

                    subjects.put(courseCode, subjectName);
                }

                subjectName = "";
            }
        }

        for (String courseCode : subjects.keySet()) {

            result.add(
                    new CourseRecord(
                            courseCode,
                            subjects.get(courseCode),
                            null));
        }

        return result;
    }


    // =========================================
    // ADD A MISSING SUBJECT FROM THE TIMETABLE
    // =========================================

    private void showTimetableSubjectPicker() {

        if (savingCoursework || processingCoursework || !AssignmentStore.isCurrent(ownerUid)) return;
        String semester = getSelectedSemester();

        if (semester.isEmpty()) {

            new AlertDialog.Builder(this)
                    .setTitle("Semester Not Selected")
                    .setMessage(
                            "Please select the SPMP semester first.")
                    .setPositiveButton("OK", null)
                    .show();

            return;
        }

        ArrayList<CourseRecord> timetableSubjects =
                getTimetableSubjectsForSemester(semester);

        ArrayList<CourseRecord> missingSubjects =
                new ArrayList<>();

        for (CourseRecord timetableSubject : timetableSubjects) {

            boolean alreadyDetected = false;

            for (CourseRecord detected : detectedSubjects) {

                if (detected.courseCode != null
                        && detected.courseCode.equalsIgnoreCase(
                        timetableSubject.courseCode)) {

                    alreadyDetected = true;
                    break;
                }
            }

            if (!alreadyDetected) {
                missingSubjects.add(timetableSubject);
            }
        }

        if (missingSubjects.isEmpty()) {

            String message = timetableSubjects.isEmpty()
                    ? "No confirmed timetable was found for "
                    + semester + "."
                    : "All subjects from the " + semester
                    + " timetable are already in the detected list.";

            new AlertDialog.Builder(this)
                    .setTitle("No Timetable Subjects Available")
                    .setMessage(message + " You can still add a subject manually.")
                    .setPositiveButton(
                            "Add Manually",
                            (dialog, which) -> showSubjectEditor(null))
                    .setNegativeButton("Cancel", null)
                    .show();

            return;
        }

        ArrayList<String> subjectOptions = new ArrayList<>();

        for (CourseRecord subject : missingSubjects) {

            subjectOptions.add(
                    subject.subjectName
                            + "\n"
                            + subject.courseCode);
        }

        ArrayAdapter<String> adapter =
                new ArrayAdapter<String>(
                        this,
                        android.R.layout.simple_list_item_1,
                        subjectOptions) {

                    @Override
                    public View getView(
                            int position,
                            View convertView,
                            ViewGroup parent) {

                        TextView row = (TextView) super.getView(
                                position,
                                convertView,
                                parent);

                        row.setTextSize(15);
                        row.setPadding(
                                dp(18),
                                dp(12),
                                dp(18),
                                dp(12));
                        row.setMinHeight(dp(58));

                        return row;
                    }
                };

        pickingSubject = true;
        AlertDialog pickerDialog = new AlertDialog.Builder(this)
                .setTitle("Choose from " + semester + " Timetable")
                .setAdapter(adapter, (dialog, which) -> {

                    if (which < 0 || which >= missingSubjects.size()) {
                        return;
                    }

                    CourseRecord selected =
                            missingSubjects.get(which);

                    CourseRecord newRecord =
                            new CourseRecord(
                                    selected.courseCode,
                                    selected.subjectName,
                                    null);

                    newRecord.creditHours = -1;

                    detectedSubjects.add(newRecord);

                    reviewingCoursework = true;

                    showOCRStatus();
                    displayResults();

                    Toast.makeText(
                            CourseworkOCRActivity.this,
                            selected.subjectName + " added successfully",
                            Toast.LENGTH_SHORT).show();
                })
                .setPositiveButton(
                        "Add Manually",
                        (dialog, which) -> showSubjectEditor(null))
                .setNegativeButton("Cancel", null)
                .create();
        pickerDialog.setOnDismissListener(d -> {
            pickingSubject = false;
            refreshSavedCoursework();
        });
        pickerDialog.show();
    }


    // =========================================
    // SUBJECT EDITOR
    // =========================================

    private void showSubjectEditor(CourseRecord record) {

        if (savingCoursework || processingCoursework || !AssignmentStore.isCurrent(ownerUid)) return;
        editingCoursework = true;
        boolean addingNewSubject = (record == null);

        if (addingNewSubject) {

            record = new CourseRecord("", "", null);

            record.creditHours = -1;
        }

        final CourseRecord editedRecord = record;

        LinearLayout form = new LinearLayout(this);

        form.setOrientation(LinearLayout.VERTICAL);

        form.setPadding(
                dp(16),
                dp(8),
                dp(16),
                dp(8));

        EditText nameInput = new EditText(this);

        nameInput.setHint("Subject Name");

        nameInput.setInputType(
                InputType.TYPE_CLASS_TEXT |
                        InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);

        nameInput.setSingleLine(false);

        nameInput.setMinLines(1);

        nameInput.setMaxLines(3);

        nameInput.setHorizontallyScrolling(false);

        EditText codeInput = new EditText(this);

        codeInput.setHint("Course Code (e.g. DBM20153)");

        codeInput.setSingleLine(true);

        codeInput.setInputType(
                InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);

        nameInput.setText(editedRecord.subjectName);

        codeInput.setText(editedRecord.courseCode);

        form.addView(nameInput);

        form.addView(codeInput);

        TextView pbSummary = new TextView(this);

        pbSummary.setText(getPBSummary(editedRecord));

        pbSummary.setTextSize(14);

        pbSummary.setTypeface(null, android.graphics.Typeface.BOLD);

        pbSummary.setPadding(0, dp(8), 0, dp(4));

        form.addView(pbSummary);

        TextView assessmentHeading = new TextView(this);

        assessmentHeading.setText("Assessment Marks");

        assessmentHeading.setTextSize(16);

        assessmentHeading.setTypeface(null, android.graphics.Typeface.BOLD);

        assessmentHeading.setPadding(0, dp(12), 0, dp(6));

        form.addView(assessmentHeading);

        ArrayList<EditText> assessmentNameInputs = new ArrayList<>();

        ArrayList<EditText> obtainedInputs = new ArrayList<>();

        ArrayList<EditText> fullInputs = new ArrayList<>();

        if (editedRecord.assessments.isEmpty()) {

            TextView noAssessments = new TextView(this);

            noAssessments.setText(
                    "No assessment marks were detected for this subject. "
                            + "You can still confirm the subject, but its PB percentage "
                            + "will remain unavailable until marks are added.");

            noAssessments.setTextSize(12);

            noAssessments.setPadding(0, dp(4), 0, dp(8));

            form.addView(noAssessments);

        } else {

            LinearLayout headerRow = new LinearLayout(this);

            headerRow.setOrientation(LinearLayout.HORIZONTAL);

            TextView assessmentLabel = new TextView(this);

            assessmentLabel.setText("Assessment");

            assessmentLabel.setTextSize(11);

            assessmentLabel.setTypeface(null, android.graphics.Typeface.BOLD);

            headerRow.addView(
                    assessmentLabel,
                    new LinearLayout.LayoutParams(0, dp(36), 2.2f));

            TextView obtainedLabel = new TextView(this);

            obtainedLabel.setText("Obtained");

            obtainedLabel.setTextSize(11);

            obtainedLabel.setGravity(Gravity.CENTER);

            obtainedLabel.setTypeface(null, android.graphics.Typeface.BOLD);

            headerRow.addView(
                    obtainedLabel,
                    new LinearLayout.LayoutParams(0, dp(36), 1f));

            TextView fullLabel = new TextView(this);

            fullLabel.setText("Full");

            fullLabel.setTextSize(11);

            fullLabel.setGravity(Gravity.CENTER);

            fullLabel.setTypeface(null, android.graphics.Typeface.BOLD);

            headerRow.addView(
                    fullLabel,
                    new LinearLayout.LayoutParams(0, dp(36), 1f));

            form.addView(headerRow);

            for (AssessmentRecord assessment : editedRecord.assessments) {

                LinearLayout assessmentRow = new LinearLayout(this);

                assessmentRow.setOrientation(LinearLayout.HORIZONTAL);

                assessmentRow.setGravity(Gravity.CENTER_VERTICAL);

                EditText assessmentNameInput = new EditText(this);

                assessmentNameInput.setText(assessment.assessmentName);

                assessmentNameInput.setTextSize(11);

                assessmentNameInput.setMaxLines(3);

                assessmentNameInput.setSingleLine(false);

                assessmentNameInput.setInputType(
                        InputType.TYPE_CLASS_TEXT
                                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);

                assessmentNameInput.setPadding(0, dp(4), dp(4), dp(4));

                assessmentRow.addView(
                        assessmentNameInput,
                        new LinearLayout.LayoutParams(0, dp(52), 2.2f));

                EditText obtainedInput = new EditText(this);

                obtainedInput.setSingleLine(true);

                obtainedInput.setTextSize(12);

                obtainedInput.setGravity(Gravity.CENTER);

                obtainedInput.setInputType(
                        InputType.TYPE_CLASS_NUMBER
                                | InputType.TYPE_NUMBER_FLAG_DECIMAL);

                obtainedInput.setText(
                        String.valueOf(assessment.obtainedMarks));

                assessmentRow.addView(
                        obtainedInput,
                        new LinearLayout.LayoutParams(0, dp(48), 1f));

                EditText fullInput = new EditText(this);

                fullInput.setSingleLine(true);

                fullInput.setTextSize(12);

                fullInput.setGravity(Gravity.CENTER);

                fullInput.setInputType(
                        InputType.TYPE_CLASS_NUMBER
                                | InputType.TYPE_NUMBER_FLAG_DECIMAL);

                fullInput.setText(
                        String.valueOf(assessment.fullMarks));

                assessmentRow.addView(
                        fullInput,
                        new LinearLayout.LayoutParams(0, dp(48), 1f));

                form.addView(assessmentRow);

                View divider = new View(this);

                divider.setBackgroundColor(0xFFE0E0E0);

                form.addView(
                        divider,
                        new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                dp(1)));

                assessmentNameInputs.add(assessmentNameInput);

                obtainedInputs.add(obtainedInput);

                fullInputs.add(fullInput);
            }
        }

        // Allow the student to add an assessment row if OCR misses one.
        Button btnAddAssessment = new Button(this);

        btnAddAssessment.setText("+ Add Assessment");

        btnAddAssessment.setAllCaps(false);

        btnAddAssessment.setOnClickListener(v -> {

            LinearLayout newAssessmentRow = new LinearLayout(this);

            newAssessmentRow.setOrientation(LinearLayout.HORIZONTAL);

            newAssessmentRow.setGravity(Gravity.CENTER_VERTICAL);

            EditText newAssessmentName = new EditText(this);

            newAssessmentName.setHint("Assessment name");

            newAssessmentName.setTextSize(11);

            newAssessmentName.setMaxLines(2);

            newAssessmentName.setInputType(
                    InputType.TYPE_CLASS_TEXT
                            | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);

            newAssessmentRow.addView(
                    newAssessmentName,
                    new LinearLayout.LayoutParams(0, dp(52), 2.2f));

            EditText newObtainedInput = new EditText(this);

            newObtainedInput.setHint("0");

            newObtainedInput.setSingleLine(true);

            newObtainedInput.setTextSize(12);

            newObtainedInput.setGravity(Gravity.CENTER);

            newObtainedInput.setInputType(
                    InputType.TYPE_CLASS_NUMBER
                            | InputType.TYPE_NUMBER_FLAG_DECIMAL);

            newAssessmentRow.addView(
                    newObtainedInput,
                    new LinearLayout.LayoutParams(0, dp(48), 1f));

            EditText newFullInput = new EditText(this);

            newFullInput.setHint("100");

            newFullInput.setSingleLine(true);

            newFullInput.setTextSize(12);

            newFullInput.setGravity(Gravity.CENTER);

            newFullInput.setInputType(
                    InputType.TYPE_CLASS_NUMBER
                            | InputType.TYPE_NUMBER_FLAG_DECIMAL);

            newAssessmentRow.addView(
                    newFullInput,
                    new LinearLayout.LayoutParams(0, dp(48), 1f));

            int buttonPosition = form.indexOfChild(btnAddAssessment);

            form.addView(newAssessmentRow, buttonPosition);

            assessmentNameInputs.add(newAssessmentName);

            obtainedInputs.add(newObtainedInput);

            fullInputs.add(newFullInput);

            newAssessmentName.requestFocus();
        });

        form.addView(btnAddAssessment);

        TextView calculationNote = new TextView(this);

        calculationNote.setText(
                "PB = Total Obtained Marks / Total Full Marks x 100");

        calculationNote.setTextSize(11);

        calculationNote.setPadding(0, dp(10), 0, dp(4));

        form.addView(calculationNote);

        ScrollView scrollView = new ScrollView(this);

        scrollView.addView(form);

        AlertDialog dialog =
                new AlertDialog.Builder(this)

                        .setTitle(
                                addingNewSubject
                                        ? "Add Missing Subject"
                                        : "Review Subject & PB Marks")

                        .setView(scrollView)

                        .setNegativeButton("Cancel", null)

                        .setPositiveButton("Save", null)

                        .create();

        dialog.setOnDismissListener(d -> {
            editingCoursework = false;
            if (!reviewingCoursework) refreshSavedCoursework();
        });
        dialog.setOnShowListener(d -> {

            dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(v -> {

                        String name =
                                nameInput.getText()
                                        .toString()
                                        .trim();

                        String code =
                                codeInput.getText()
                                        .toString()
                                        .trim()
                                        .toUpperCase(Locale.ROOT);

                        if (name.isEmpty()) {

                            nameInput.setError("Enter subject name");

                            return;
                        }

                        if (!code.matches("[A-Z]{3,4}[0-9]{5}")) {

                            codeInput.setError(
                                    "Enter a valid course code, e.g. DBM20153");

                            return;
                        }

                        for (CourseRecord existing : detectedSubjects) {

                            if (existing != editedRecord
                                    && existing.courseCode != null
                                    && existing.courseCode.equalsIgnoreCase(code)) {

                                codeInput.setError("Course already exists");

                                return;
                            }
                        }

                        // Validate all existing and manually added assessment rows.
                        ArrayList<AssessmentRecord> updatedAssessments =
                                new ArrayList<>();

                        for (int i = 0; i < assessmentNameInputs.size(); i++) {

                            String assessmentName =
                                    assessmentNameInputs.get(i)
                                            .getText().toString().trim();

                            String obtainedText = obtainedInputs.get(i)
                                    .getText().toString().trim();

                            String fullText = fullInputs.get(i)
                                    .getText().toString().trim();

                            if (assessmentName.isEmpty()) {
                                assessmentNameInputs.get(i).setError(
                                        "Enter assessment name");
                                return;
                            }

                            double obtained;

                            double full;

                            try {

                                obtained = Double.parseDouble(
                                        obtainedText.replace(',', '.'));

                                full = Double.parseDouble(
                                        fullText.replace(',', '.'));

                            } catch (NumberFormatException e) {

                                obtainedInputs.get(i).setError(
                                        "Enter valid marks");

                                return;
                            }

                            if (obtained < 0 || full <= 0 || obtained > full) {

                                obtainedInputs.get(i).setError(
                                        "Check obtained/full marks");

                                return;
                            }

                            updatedAssessments.add(
                                    new AssessmentRecord(
                                            assessmentName,
                                            obtained,
                                            full));
                        }

                        editedRecord.assessments.clear();

                        editedRecord.assessments.addAll(updatedAssessments);
                        // The user has explicitly reviewed this subject.
                        editedRecord.ocrNeedsReview = false;

                        editedRecord.subjectName = name;

                        editedRecord.courseCode = code;

                        recalculatePB(editedRecord);

                        if (addingNewSubject) {

                            detectedSubjects.add(editedRecord);
                        }

                        reviewingCoursework = true;
                        dialog.dismiss();

                        showOCRStatus();

                        displayResults();
                    });
        });

        dialog.show();
    }


    // =========================================
    // CONFIRM AND SAVE SUBJECTS FOR SELECTED SEMESTER
    // =========================================

    private void confirmSubjects() {

        if (savingCoursework || processingCoursework || !reviewingCoursework || !AssignmentStore.isCurrent(ownerUid)) return;
        String semester = getSelectedSemester();

        if (semester.isEmpty()) {

            Toast.makeText(
                    this,
                    "Please select an academic semester first.",
                    Toast.LENGTH_LONG).show();

            return;
        }

        if (detectedSubjects.isEmpty()) {

            Toast.makeText(
                    this,
                    "No subjects available.",
                    Toast.LENGTH_SHORT).show();

            return;
        }

        JSONArray subjectArray = new JSONArray();

        try {

            for (CourseRecord record : detectedSubjects) {

                if (record.subjectName == null
                        || record.subjectName.trim().isEmpty()
                        || record.courseCode == null
                        || record.courseCode.trim().isEmpty()) {

                    Toast.makeText(
                            this,
                            "Please review all subjects.",
                            Toast.LENGTH_LONG).show();

                    return;
                }

                if (record.ocrNeedsReview) {
                    Toast.makeText(this, "Review the marks for " + record.subjectName
                            + " using the edit button before confirming.", Toast.LENGTH_LONG).show();
                    return;
                }

                JSONObject subject = new JSONObject();

                subject.put(
                        "courseCode",
                        record.courseCode);

                subject.put(
                        "subjectName",
                        record.subjectName);

                subject.put(
                        "creditHours",
                        record.creditHours);

                recalculatePB(record);

                JSONArray assessmentArray = new JSONArray();

                for (AssessmentRecord assessment : record.assessments) {

                    JSONObject assessmentObject = new JSONObject();

                    assessmentObject.put(
                            "assessmentName",
                            assessment.assessmentName);

                    assessmentObject.put(
                            "obtainedMarks",
                            assessment.obtainedMarks);

                    assessmentObject.put(
                            "fullMarks",
                            assessment.fullMarks);

                    assessmentArray.put(assessmentObject);
                }

                subject.put("assessments", assessmentArray);

                subject.put(
                        "totalObtainedMarks",
                        record.totalObtainedMarks);

                subject.put(
                        "totalFullMarks",
                        record.totalFullMarks);

                subject.put(
                        "pbPercentage",
                        record.pbPercentage);

                subjectArray.put(subject);
            }

            int n = extractSemesterNumber(semester);
            JSONObject data = new JSONObject();
            data.put("semester", n);
            data.put("subjects", subjectArray);
            data.put("subjectCount", subjectArray.length());
            setSavingCoursework(true);
            tvCourseworkOCRStatus.setText("Saving coursework to Firebase...");
            AcademicDataStore.save(this, KIND, ownerUid, n, data, baseRevision)
                    .addOnCompleteListener(task -> {
                        if (isFinishing() || isDestroyed()) return;
                        setSavingCoursework(false);
                        if (!AssignmentStore.isCurrent(ownerUid)) { finish(); return; }
                        if (!task.isSuccessful()) {
                            android.util.Log.e("CourseworkOCR", "Save failed", task.getException());
                            if (AcademicDataStore.isConflict(task.getException())) {
                                tvCourseworkOCRStatus.setText("A newer semester record exists. Your changes have not been saved.");
                                new AlertDialog.Builder(this).setTitle("Coursework changed on another device")
                                        .setMessage("Reloading will discard this unconfirmed draft.")
                                        .setPositiveButton("Reload", (d, w) -> loadSavedCoursework())
                                        .setNegativeButton("Keep draft", null).show();
                            } else tvCourseworkOCRStatus.setText("Not saved. Check your connection and try again.");
                            return;
                        }
                        loadSavedCoursework();
                        Toast.makeText(this, semester + " coursework saved and synced", Toast.LENGTH_LONG).show();
                    });

        } catch (org.json.JSONException e) {

            Toast.makeText(
                    this,
                    "Unable to save subjects.",
                    Toast.LENGTH_SHORT).show();
        }
    }


    // =========================================
    // CLEAR PREVIOUS RESULTS
    // =========================================

    private void setSavingCoursework(boolean busy) {
        savingCoursework = busy;
        btnUploadCoursework.setEnabled(!busy);
        btnAddMissingSubject.setEnabled(!busy);
        btnConfirmSubjects.setEnabled(!busy);
        btnConfirmSubjects.setText(busy ? "Syncing..." : (hasSavedCoursework ? "Save Changes" : "Confirm Subjects"));
        if (spinnerCourseworkSemester != null) spinnerCourseworkSemester.setEnabled(!busy);
    }

    private void clearPreviousResults() {

        ocrLines.clear();

        ocrTokens.clear();

        detectedSubjects.clear();

        displayedResults.clear();

        tileTops.clear();
        visualTables.clear();

        if (resultAdapter != null) {

            resultAdapter.notifyDataSetChanged();
        }

        if (sourceBitmap != null
                && !sourceBitmap.isRecycled()) {

            sourceBitmap.recycle();
        }

        sourceBitmap = null;
    }

    // =========================================
    // ERROR HANDLING
    // =========================================

    private void showError(String message) {

        progressCoursework.setVisibility(View.GONE);

        btnUploadCoursework.setEnabled(true);

        if (spinnerCourseworkSemester != null) {
            spinnerCourseworkSemester.setEnabled(true);
        }

        processingCoursework = false;
        loadSavedCoursework();
        tvCourseworkOCRStatus.setText(message + "\nSaved coursework has not been changed.");

        Toast.makeText(
                this,
                message,
                Toast.LENGTH_SHORT).show();
    }

    // =========================================
    // DESTROY
    // =========================================

    @Override
    protected void onDestroy() {

        if (sourceBitmap != null
                && !sourceBitmap.isRecycled()) {

            sourceBitmap.recycle();
        }

        if (recognizer != null) {

            recognizer.close();
        }

        super.onDestroy();
    }
}
