package com.example.s_helper;

import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.text.PDFTextStripper;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class FinalResultActivity extends AppCompatActivity {

    private Button btnConfirm;
    private LinearLayout layoutSemesterCards;
    private android.widget.ScrollView resultScroll;
    private int selectedSemester = 0;
    private boolean readingPDF = false;
    private ResultData pendingResult;
    // One confirmed record per semester. Separate from coursework and target data.
    private static final AcademicDataStore.Kind KIND = AcademicDataStore.Kind.FINAL;
    private String ownerUid, baseRevision;
    private SharedPreferences resultPreferences;
    private boolean saving;
    private final SharedPreferences.OnSharedPreferenceChangeListener cloudListener = (p, key) -> {
        if (AcademicDataStore.SYNC_VERSION.equals(key) || AcademicDataStore.SYNC_STATUS.equals(key))
            refreshCloudCards();
    };
    private TextView tvStatus, tvSemester, tvSession, tvGPA, tvCGPA;
    private TextView tvCredits, tvAccumulated, tvAcademicStatus, tvAKJ, tvSubjectCount;
    private LinearLayout layoutPreview, layoutSubjects;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private ActivityResultLauncher<String> pdfPicker;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ownerUid = AssignmentStore.uid();
        if (ownerUid == null) { finish(); return; }
        AcademicDataStore.start(this, KIND);
        resultPreferences = AcademicDataStore.preferences(this, KIND);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_final_result);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        PDFBoxResourceLoader.init(getApplicationContext());
        layoutSemesterCards = findViewById(R.id.layoutSemesterCards);
        resultScroll = findViewById(R.id.finalResultScroll);
        if (savedInstanceState != null && ownerUid.equals(savedInstanceState.getString("resultOwner"))) {
            selectedSemester = savedInstanceState.getInt("selectedSemester", 0);
            baseRevision = savedInstanceState.getString("resultBaseRevision");
        }
        btnConfirm = findViewById(R.id.btnConfirmFinalResult);
        btnConfirm.setOnClickListener(v -> confirmResult());
        tvStatus = findViewById(R.id.tvFinalResultStatus);
        tvSemester = findViewById(R.id.tvFinalSemester);
        tvSession = findViewById(R.id.tvFinalSession);
        tvGPA = findViewById(R.id.tvFinalGPA);
        tvCGPA = findViewById(R.id.tvFinalCGPA);
        tvCredits = findViewById(R.id.tvFinalCredits);
        tvAccumulated = findViewById(R.id.tvFinalAccumulated);
        tvAcademicStatus = findViewById(R.id.tvFinalAcademicStatus);
        tvAKJ = findViewById(R.id.tvFinalAKJ);
        tvSubjectCount = findViewById(R.id.tvFinalSubjectCount);
        layoutPreview = findViewById(R.id.layoutFinalPreview);
        layoutSubjects = findViewById(R.id.layoutFinalSubjects);

        pdfPicker = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null && !saving && AssignmentStore.isCurrent(ownerUid)
                    && selectedSemester >= 1 && selectedSemester <= 5) {
                readPDF(uri, selectedSemester);
            }
        });
        findViewById(R.id.btnFinalResultBack).setOnClickListener(v -> handleBack());
        getOnBackPressedDispatcher().addCallback(this,
                new androidx.activity.OnBackPressedCallback(true) {
                    @Override public void handleOnBackPressed() { handleBack(); }
                });
        renderSemesterCards();
    }

    @Override protected void onResume() {
        super.onResume();
        if (resultPreferences == null || !AssignmentStore.isCurrent(ownerUid)) { finish(); return; }
        AcademicDataStore.start(this, KIND);
        resultPreferences.registerOnSharedPreferenceChangeListener(cloudListener);
        refreshCloudCards();
    }

    @Override protected void onPause() {
        if (resultPreferences != null) resultPreferences.unregisterOnSharedPreferenceChangeListener(cloudListener);
        super.onPause();
    }

    private void refreshCloudCards() {
        if (!AssignmentStore.isCurrent(ownerUid) || isFinishing() || isDestroyed() || saving || readingPDF
                || pendingResult != null || layoutSemesterCards == null) return;
        renderSemesterCards();
    }

    @Override protected void onSaveInstanceState(Bundle outState) {
        outState.putString("resultOwner", ownerUid);
        outState.putString("resultBaseRevision", baseRevision);
        outState.putInt("selectedSemester", selectedSemester);
        super.onSaveInstanceState(outState);
    }

    private void handleBack() {
        if (saving) return;
        if (layoutPreview.getVisibility() == View.VISIBLE) {
            showSemesterList("Select a semester to upload its SPMP PDF.");
        } else {
            finish();
        }
    }

    private void showSemesterList(String message) {
        pendingResult = null;
        selectedSemester = 0;
        btnConfirm.setVisibility(View.GONE);
        layoutPreview.setVisibility(View.GONE);
        layoutSubjects.removeAllViews();
        layoutSemesterCards.setVisibility(View.VISIBLE);
        tvStatus.setText(message);
        renderSemesterCards();
        resultScroll.post(() -> resultScroll.scrollTo(0, 0));
    }

    private GradientDrawable rounded(String color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor(color));
        bg.setCornerRadius(dp(radius));
        return bg;
    }

    // Show a separate upload card for each taught semester. Read the existing
    // confirmed records so previously uploaded results are not lost.
    private void renderSemesterCards() {
        layoutSemesterCards.removeAllViews();
        JSONObject records;
        try {
            records = AcademicDataStore.records(this, KIND);
        } catch (JSONException e) {
            tvStatus.setText("Unable to read saved results.");
            return;
        }
        for (int semester = 1; semester <= 5; semester++) {
            final int slot = semester;
            JSONObject saved = records.optJSONObject(String.valueOf(slot));
            boolean hasResult = saved != null;

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(android.view.Gravity.CENTER_VERTICAL);
            card.setPadding(dp(12), dp(12), dp(12), dp(12));
            card.setBackground(rounded("#FFFFFF", 12));
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
            cardParams.bottomMargin = dp(10);
            layoutSemesterCards.addView(card, cardParams);

            TextView badge = text(String.valueOf(slot), 19, "#0866DC", true);
            badge.setGravity(android.view.Gravity.CENTER);
            badge.setBackground(rounded("#E5F0FF", 10));
            card.addView(badge, new LinearLayout.LayoutParams(dp(40), dp(44)));

            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams detailsParams = new LinearLayout.LayoutParams(0, -2, 1f);
            detailsParams.leftMargin = dp(10);
            detailsParams.rightMargin = dp(6);
            card.addView(details, detailsParams);
            details.addView(text("Semester " + slot, 15, "#172B45", true));
            String sync = AcademicDataStore.syncStatus(this, KIND);
            String state = hasResult ? "Result saved" : "Not uploaded";
            if (!hasResult && AcademicDataStore.ERROR.equals(sync)) state = "Sync unavailable";
            else if (!hasResult && !AcademicDataStore.hasSnapshot(this, KIND)) state = "Checking Firebase...";
            TextView status = text(state, 12,
                    hasResult ? "#176B43" : "#65758B", false);
            details.addView(status);
            if (hasResult) {
                double gpa = saved.optDouble("gpa", Double.NaN);
                if (!Double.isNaN(gpa) && !Double.isInfinite(gpa)) {
                    details.addView(text("GPA " + format(gpa), 12, "#65758B", false));
                }
            }

            TextView action = text(hasResult ? "Replace PDF" : "Upload PDF", 12,
                    hasResult ? "#0866DC" : "#FFFFFF", true);
            action.setGravity(android.view.Gravity.CENTER);
            action.setPadding(dp(10), 0, dp(10), 0);
            action.setMinHeight(dp(48));
            action.setBackground(rounded(hasResult ? "#E5F0FF" : "#0866DC", 18));
            action.setClickable(!readingPDF);
            action.setFocusable(!readingPDF);
            action.setEnabled(!readingPDF);
            action.setAlpha(readingPDF ? 0.5f : 1f);
            action.setContentDescription((hasResult ? "Replace" : "Upload") + " Semester " + slot + " PDF");
            card.addView(action, new LinearLayout.LayoutParams(-2, -2));
            action.setOnClickListener(v -> {
                if (readingPDF || saving || !AssignmentStore.isCurrent(ownerUid)) return;
                selectedSemester = slot;
                baseRevision = AcademicDataStore.revision(this, KIND, slot);
                pdfPicker.launch("application/pdf");
            });
        }
    }

    private void readPDF(Uri uri, final int expectedSemester) {
        pendingResult = null;
        readingPDF = true;
        btnConfirm.setVisibility(View.GONE);
        layoutPreview.setVisibility(View.GONE);
        layoutSubjects.removeAllViews();
        layoutSemesterCards.setVisibility(View.VISIBLE);
        tvStatus.setText("Reading Semester " + expectedSemester + " PDF...");
        tvStatus.setVisibility(View.VISIBLE);
        renderSemesterCards();
        resultScroll.post(() -> resultScroll.scrollTo(0, 0));
        executor.execute(() -> {
            try (InputStream stream = getContentResolver().openInputStream(uri)) {
                if (stream == null) throw new IllegalArgumentException("Unable to open PDF.");
                ResultData result;
                try (PDDocument document = PDDocument.load(stream)) {
                    PDFTextStripper stripper = new PDFTextStripper();
                    stripper.setSortByPosition(true);
                    result = parseResult(stripper.getText(document));
                }
                if (result.semester != expectedSemester) {
                    throw new IllegalArgumentException("This PDF is for Semester " + result.semester
                            + ". Please use the matching semester card.");
                }
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) return;
                    readingPDF = false;
                    showResult(result);
                });
            } catch (Exception e) {
                final String message = e instanceof IllegalArgumentException
                        ? e.getMessage() : "Unable to read this PDF. Please choose the original SPMP result slip.";
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) return;
                    readingPDF = false;
                    showSemesterList(message);
                });
            }
        });
    }

    private void showResult(ResultData r) {
        pendingResult = r;
        btnConfirm.setVisibility(View.VISIBLE);
        btnConfirm.setText("Confirm Result");
        btnConfirm.setEnabled(true);
        tvSemester.setText("Semester " + r.semester);
        tvSession.setText("Session " + r.session);
        tvGPA.setText(format(r.gpa));
        tvCGPA.setText(format(r.cgpa));
        tvCredits.setText("Semester credits: " + number(r.credits));
        tvAccumulated.setText("Accumulated credits: " + number(r.accumulated) + " / " + number(r.programmeCredits));
        tvAcademicStatus.setText(r.status);
        tvAKJ.setVisibility(r.akj ? View.VISIBLE : View.GONE);
        tvSubjectCount.setText("Detected Subjects (" + r.subjects.size() + ")");
        layoutSubjects.removeAllViews();
        for (Subject s : r.subjects) addSubjectCard(s);
        layoutPreview.setVisibility(View.VISIBLE);
        layoutSemesterCards.setVisibility(View.GONE);
        resultScroll.post(() -> resultScroll.scrollTo(0, 0));
        tvStatus.setText("Result extracted. Review the details below.");
        if (Math.abs(r.subjectCredits() - r.credits) > 0.01) {
            tvStatus.setText("Review needed: detected subject credits differ from the slip total.");
            btnConfirm.setEnabled(false);
        }
    }

    // Confirm and save the extracted official values, without recalculating GPA.
    private void confirmResult() {
        final ResultData r = pendingResult;
        if (saving || !AssignmentStore.isCurrent(ownerUid) || r == null || r.semester != selectedSemester
                || r.subjects.isEmpty() || Math.abs(r.subjectCredits() - r.credits) > 0.01) return;
        try {
            JSONObject existing = AcademicDataStore.record(this, KIND, r.semester);
            if (existing != null) {
                new AlertDialog.Builder(this)
                        .setTitle("Replace Semester " + r.semester + " Result?")
                        .setMessage("A result is already saved for this semester (Session "
                                + existing.optString("session", "Unknown") + "). Replace it with the new result?")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Replace", (dialog, which) -> saveResult(r))
                        .show();
            } else {
                saveResult(r);
            }
        } catch (JSONException e) {
            Toast.makeText(this, "Unable to read saved results. Existing data has not been changed.", Toast.LENGTH_LONG).show();
        }
    }

    private void saveResult(ResultData r) {
        if (saving || !AssignmentStore.isCurrent(ownerUid)) return;
        try {
            JSONObject result = new JSONObject();
            result.put("semester", r.semester);
            result.put("session", r.session);
            result.put("gpa", r.gpa);
            result.put("cgpa", r.cgpa);
            result.put("academicStatus", r.status);
            result.put("semesterCredits", r.credits);
            result.put("countedCredits", r.countedCredits);
            result.put("accumulatedCredits", r.accumulated);
            result.put("programmeCredits", r.programmeCredits);
            result.put("akj", r.akj);
            result.put("savedAt", System.currentTimeMillis());
            JSONArray subjects = new JSONArray();
            for (Subject s : r.subjects) {
                JSONObject subject = new JSONObject();
                subject.put("courseCode", s.code);
                subject.put("subjectName", s.name);
                subject.put("grade", s.grade);
                subject.put("creditHours", s.credits);
                subject.put("gradePoint", s.gradePoint);
                subject.put("creditPoints", s.creditPoints);
                subject.put("status", s.status);
                subjects.put(subject);
            }
            result.put("subjects", subjects);
            saving = true;
            btnConfirm.setEnabled(false);
            btnConfirm.setText("Syncing...");
            tvStatus.setText("Saving to Firebase...");
            AcademicDataStore.save(this, KIND, ownerUid, r.semester, result, baseRevision)
                    .addOnCompleteListener(task -> {
                        if (isFinishing() || isDestroyed()) return;
                        saving = false;
                        if (!AssignmentStore.isCurrent(ownerUid)) { finish(); return; }
                        btnConfirm.setEnabled(true);
                        btnConfirm.setText("Confirm Result");
                        if (!task.isSuccessful()) {
                            android.util.Log.e("FinalResult", "Save failed", task.getException());
                            if (AcademicDataStore.isConflict(task.getException())) {
                                tvStatus.setText("Result changed on another device. Return to the semester list and upload again.");
                            } else tvStatus.setText("Not saved. Check your connection and try again.");
                            return;
                        }
                        showSemesterList("Semester " + r.semester + " result saved and synced.");
                        Toast.makeText(this, "Semester " + r.semester + " result saved and synced", Toast.LENGTH_SHORT).show();
                    });
        } catch (JSONException e) {
            Toast.makeText(this, "Unable to save result. Existing data has not been changed.", Toast.LENGTH_LONG).show();
        }
    }

    private void addSubjectCard(Subject s) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(android.view.Gravity.CENTER_VERTICAL);
        card.setPadding(dp(12), dp(11), dp(12), dp(11));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.WHITE);
        bg.setCornerRadius(dp(9));
        card.setBackground(bg);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-1, -2);
        cp.bottomMargin = dp(7);
        layoutSubjects.addView(card, cp);

        LinearLayout details = new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        card.addView(details, new LinearLayout.LayoutParams(0, -2, 1));
        TextView title = text(s.name, 13, "#172B45", true);
        details.addView(title);
        details.addView(text(s.code + "  •  " + number(s.credits) + " credits", 11, "#65758B", false));
        TextView grade = text(s.grade, 20, "#0866DC", true);
        grade.setPadding(dp(12), 0, 0, 0);
        card.addView(grade);
    }

    private TextView text(String value, int size, String color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(Color.parseColor(color));
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private static String format(double n) { return String.format(Locale.ENGLISH, "%.2f", n); }
    private static String number(double n) { return n == Math.rint(n) ? String.format(Locale.ENGLISH, "%.0f", n) : format(n); }

    @Override protected void onDestroy() {
        executor.shutdownNow();
        super.onDestroy();
    }

    // BEGIN PARSER: no Android dependencies.
    private static final String NUM = "([0-9]+(?:\\.[0-9]+)?)";
    private static final String COURSE = "[A-Z]{2,5}[0-9]{4,7}";
    private static final Pattern ROW = Pattern.compile("^(" + COURSE + ")\\s+(.+?)\\s+" + NUM
            + "\\s+([A-Z][A-Z0-9+\\-]*)\\s+" + NUM + "\\s+" + NUM + "(?:\\s+(.*))?$", Pattern.CASE_INSENSITIVE);

    static class Subject {
        String code, name, grade, status;
        double credits, gradePoint, creditPoints;
    }
    static class ResultData {
        int semester;
        String session, status;
        double gpa, cgpa, credits, countedCredits, accumulated, programmeCredits;
        boolean akj;
        ArrayList<Subject> subjects = new ArrayList<>();
        double subjectCredits() { double sum = 0; for (Subject s : subjects) sum += s.credits; return sum; }
    }
    static ResultData parseResult(String raw) {
        String text = raw.replace('\u00A0', ' ').replace('\u2212', '-').replace("\r", "");
        if (!text.toUpperCase(Locale.ROOT).contains("KEPUTUSAN PENILAIAN AKHIR SEMESTER")) {
            throw new IllegalArgumentException("Please choose a text-based SPMP final result PDF.");
        }
        ResultData r = new ResultData();
        String semester = required(text, "\\bSEMESTER\\s*:\\s*(SATU|DUA|TIGA|EMPAT|LIMA|ENAM|TUJUH|LAPAN|[1-9][0-9]*)\\b", "semester");
        String[] words = {"SATU", "DUA", "TIGA", "EMPAT", "LIMA", "ENAM", "TUJUH", "LAPAN"};
        for (int i = 0; i < words.length; i++) if (words[i].equalsIgnoreCase(semester)) r.semester = i + 1;
        if (r.semester == 0) r.semester = Integer.parseInt(semester);
        r.session = required(text, "\\bSESI\\s+(I{1,2})\\s*:\\s*([0-9]{4}\\s*/\\s*[0-9]{4})", "academic session", 1)
                + " " + required(text, "\\bSESI\\s+(I{1,2})\\s*:\\s*([0-9]{4}\\s*/\\s*[0-9]{4})", "academic session", 2).replaceAll("\\s", "");
        r.gpa = value(text, "\\bPNM\\s*:\\s*" + NUM, "GPA");
        r.cgpa = value(text, "\\bHPNM\\s*:\\s*" + NUM, "CGPA");
        if (r.gpa > 4 || r.cgpa > 4) throw new IllegalArgumentException("GPA or CGPA is outside the expected range.");
        r.status = required(text, "\\bKEPUTUSAN\\s*:\\s*([^\\n]+?)(?=\\s+PNM\\b|\\s*$)", "academic status").trim();
        r.credits = value(text, "(?m)^\\s*Jam Kredit Diambil[ \\t]*:[ \\t]*" + NUM, "semester credits");
        r.countedCredits = value(text, "Jam Kredit Diambil Kira\\s*:\\s*" + NUM, "counted credits");
        String accumulatedPattern = "Jumlah Jam Kredit Terkumpul\\s*:\\s*" + NUM + "\\s*/\\s*" + NUM;
        r.accumulated = Double.parseDouble(required(text, accumulatedPattern, "accumulated credits", 1));
        r.programmeCredits = Double.parseDouble(required(text, accumulatedPattern, "programme credits", 2));
        r.akj = Pattern.compile("(?im)^\\s*ANUGERAH KETUA JABATAN\\s*$").matcher(text).find();

        for (String line : text.split("\\n")) {
            line = line.trim().replaceAll("[ \\t]+", " ");
            if (!Pattern.compile("^" + COURSE + "\\b", Pattern.CASE_INSENSITIVE).matcher(line).find()) continue;
            Matcher m = ROW.matcher(line);
            if (!m.matches()) throw new IllegalArgumentException("A course row could not be read. This result format needs review.");
            Subject s = new Subject();
            s.code = m.group(1); s.name = m.group(2); s.credits = Double.parseDouble(m.group(3));
            s.grade = m.group(4); s.gradePoint = Double.parseDouble(m.group(5)); s.creditPoints = Double.parseDouble(m.group(6));
            s.status = m.group(7) == null ? "" : m.group(7);
            if (s.gradePoint > 4) throw new IllegalArgumentException("A course grade point could not be read correctly.");
            r.subjects.add(s);
        }
        if (r.subjects.isEmpty()) throw new IllegalArgumentException("No course results detected in this PDF.");
        return r;
    }
    private static double value(String text, String regex, String label) { return Double.parseDouble(required(text, regex, label)); }
    private static String required(String text, String regex, String label) { return required(text, regex, label, 1); }
    private static String required(String text, String regex, String label, int group) {
        Matcher m = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.MULTILINE).matcher(text);
        if (!m.find()) throw new IllegalArgumentException("Could not detect " + label + ". Please check your PDF.");
        return m.group(group).trim();
    }
    // END PARSER
}
