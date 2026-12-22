package com.example.s_helper;

import android.content.Intent;
import android.app.DatePickerDialog;
import android.content.SharedPreferences;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.pdf.PdfRenderer;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.view.View;
import android.widget.Button;
import android.widget.ArrayAdapter;
import android.widget.Spinner;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class AcademicCalendarActivity extends AppCompatActivity {
    private static final int BLUE = 0xFF0866DC;
    private static final int INK = 0xFF172B45;
    private static final int MUTED = 0xFF65758B;
    private static final int GREEN = 0xFF208352;
    private static final int ORANGE = 0xFF9A6700;
    private static final int RED = 0xFFB3261E;
    private static final int PURPLE = 0xFF7542A8;
    private static final int ASSIGNMENT = 0xFF916000;
    private static final int ASSIGNMENT_DOT = 0xFFE4AD16;
    private static final int ASSIGNMENT_TINT = 0xFFFFF2BD;
    private static final String HOLIDAY_PREFIX = "Public Holiday: ";
    private static final String UNKNOWN_SESSION = "Session not detected";

    // Column positions from the supplied official 2026/2027 layout.
    // Fractions of page width; dates are taken from Institution B ONLY.
    private static final float DATE_LEFT = .189f, DATE_RIGHT = .314f;
    private static final float ACTIVITY_LEFT = .405f, ACTIVITY_RIGHT = .577f;
    private static final float NOTES_LEFT = .577f, NOTES_RIGHT = .773f;
    private static final float TABLE_TOP = .185f, TABLE_BOTTOM = .854f;
    private static final Pattern RANGE = Pattern.compile(
            "(?<![0-9])([0-9]{1,2}\\s*[/.-]\\s*[0-9]{1,2}\\s*[/.-]\\s*(?:[0-9]{4}|[0-9]{2}))\\s*[-–—−]\\s*([0-9]{1,2}\\s*[/.-]\\s*[0-9]{1,2}\\s*[/.-]\\s*(?:[0-9]{4}|[0-9]{2}))(?![0-9])");
    private static final Pattern SESSION = Pattern.compile(
            "(?i)SE[S5][I1L]\\s*([I1L]{1,2}|[12])\\s*[:.]?\\s*(20[0-9]{2})\\s*[/.-]\\s*(20[0-9]{2})");

    private Button upload, debug, confirm;
    private final ArrayList<AcademicEvent> currentEvents = new ArrayList<>();
    private boolean confirmed = false;
    private String ownerUid;
    private SharedPreferences calendarPreferences;
    private String loadedRevision;
    private String awaitingPreviousRevision;
    private boolean awaitingSnapshot;
    private boolean saving, editorOpen, confirmationOpen;
    private final SharedPreferences.OnSharedPreferenceChangeListener calendarListener =
            (prefs, key) -> {
                if (AcademicCalendarStore.SYNC_VERSION.equals(key)
                        || AcademicCalendarStore.SYNC_STATUS.equals(key)) refreshFromCloud();
            };
    private ProgressBar progress;
    private TextView status, count;
    private LinearLayout eventsLayout, monthlyLayout, reviewLayout;
    private Button backToCalendar;
    private boolean reviewing = false;
    private final Calendar selectedDay = Calendar.getInstance();
    private final Calendar shownMonth = Calendar.getInstance();
    private ActivityResultLauncher<String> picker;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private String rawDebug = "";
    private boolean reading = false;
    private final ArrayList<AssignmentDeadline> assignmentDeadlines = new ArrayList<>();
    private boolean assignmentReadFailed = false;
    private SharedPreferences assignmentPreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener assignmentListener =
            (prefs, key) -> {
                if ((AssignmentStore.KEY.equals(key) || AssignmentStore.SYNC_STATUS.equals(key))
                        && monthlyLayout != null && monthlyLayout.getVisibility() == View.VISIBLE && !reading
                        && AssignmentStore.isCurrent(ownerUid)) renderMonth();
            };

    // Monthly overview filters. The calendar grid and selected date remain unchanged.
    private static final String[] MONTH_CATEGORIES = {
            "Overdue", "In Progress", "Completed", "Public Holidays",
            "Examinations", "Study Weeks", "Breaks", "Lecture / Registration",
            "Other Academic Events"
    };
    private static final int[] MONTH_CATEGORY_COLORS = {
            RED, BLUE, GREEN, PURPLE, RED, ORANGE, GREEN, BLUE, MUTED
    };
    private int monthFilter = -1; // -1 = all categories
    private final boolean[] expandedCategories = new boolean[MONTH_CATEGORIES.length];

    private static class AssignmentDeadline {
        final String title, subject, date, time, status;
        final long millis;
        final boolean completed;

        AssignmentDeadline(String title, String subject, String date, String time,
                           String status, long millis, boolean completed) {
            this.title = title;
            this.subject = subject;
            this.date = date;
            this.time = time;
            this.status = status;
            this.millis = millis;
            this.completed = completed;
        }
    }

    // Read the same assignment records as TaskActivity. Never copy them into
    // the calendar document, so replacing a PDF cannot duplicate or delete tasks.
    private void loadAssignmentDeadlines() {
        assignmentDeadlines.clear();
        assignmentReadFailed = false;
        try {
            String saved = AssignmentStore.preferences(this)
                    .getString("assignments", "[]");
            JSONArray array = new JSONArray(saved);
            SimpleDateFormat timeFormat = new SimpleDateFormat("h:mm a", Locale.ENGLISH);
            long now = System.currentTimeMillis();
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj == null) continue;
                long millis = obj.optLong("deadlineMillis", 0L);
                if (millis <= 0L) continue;
                Calendar deadline = Calendar.getInstance();
                deadline.setTimeInMillis(millis);
                String title = obj.optString("title", "").trim();
                if (title.isEmpty()) title = "Assignment";
                String subject = obj.optString("subject", "").trim();
                if (subject.isEmpty()) subject = obj.optString("courseCode", "").trim();
                boolean completed = "Completed".equalsIgnoreCase(obj.optString("status", "").trim());
                String taskStatus = completed ? "Completed" : (millis <= now ? "Overdue" : "In Progress");
                assignmentDeadlines.add(new AssignmentDeadline(title, subject, iso(deadline),
                        timeFormat.format(new Date(millis)), taskStatus, millis, completed));
            }
            assignmentDeadlines.sort(Comparator.comparingLong(a -> a.millis));
        } catch (JSONException | ClassCastException e) {
            assignmentReadFailed = true;
            android.util.Log.e("AcademicCalendar", "Unable to load assignment deadlines", e);
        }
    }

    @Override protected void onResume() {
        super.onResume();
        if (calendarPreferences == null || !AssignmentStore.isCurrent(ownerUid)) {
            finish();
            return;
        }
        AssignmentStore.start(this);
        AcademicCalendarStore.start(this);
        assignmentPreferences = AssignmentStore.preferences(this);
        assignmentPreferences.registerOnSharedPreferenceChangeListener(assignmentListener);
        calendarPreferences.registerOnSharedPreferenceChangeListener(calendarListener);
        refreshFromCloud();
        AcademicReminderReceiver.refresh(this);
        // Refresh after tasks have been added, edited, completed or deleted.
        // Never reload the PDF or overwrite an unconfirmed review draft.
        if (monthlyLayout != null && monthlyLayout.getVisibility() == View.VISIBLE && !reading) {
            renderMonth();
        }
    }

    @Override protected void onPause() {
        if (assignmentPreferences != null) {
            assignmentPreferences.unregisterOnSharedPreferenceChangeListener(assignmentListener);
        }
        if (calendarPreferences != null)
            calendarPreferences.unregisterOnSharedPreferenceChangeListener(calendarListener);
        super.onPause();
    }

    private ArrayList<AssignmentDeadline> assignmentsFor(String date) {
        ArrayList<AssignmentDeadline> result = new ArrayList<>();
        for (AssignmentDeadline item : assignmentDeadlines) {
            if (date.equals(item.date)) result.add(item);
        }
        return result;
    }

    private View assignmentCard(AssignmentDeadline item, boolean showDate) {
        LinearLayout detail = verticalCard();
        int color = item.completed ? GREEN : ("Overdue".equals(item.status) ? RED : BLUE);
        detail.addView(label("Assignment · " + item.status, 11, color, true));
        detail.addView(label(item.title, 15, INK, true));
        if (!item.subject.isEmpty()) detail.addView(label(item.subject, 12, MUTED, false));
        detail.addView(label((showDate ? displayDate(item.date) + " · " : "Due: ")
                + item.time, 12, INK, false));
        return detail;
    }

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        ownerUid = AssignmentStore.uid();
        if (ownerUid == null) {
            finish();
            return;
        }
        AssignmentStore.start(this);
        AcademicCalendarStore.start(this);
        calendarPreferences = AcademicCalendarStore.preferences(this);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_academic_calendar);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        upload = findViewById(R.id.btnUploadAcademicCalendar);
        debug = findViewById(R.id.btnCalendarDebug);
        confirm = findViewById(R.id.btnConfirmAcademicCalendar);
        progress = findViewById(R.id.progressAcademicCalendar);
        status = findViewById(R.id.tvCalendarStatus);
        count = findViewById(R.id.tvCalendarEventCount);
        eventsLayout = findViewById(R.id.layoutCalendarEvents);
        monthlyLayout = findViewById(R.id.layoutMonthlyCalendar);
        reviewLayout = findViewById(R.id.layoutReviewCalendar);
        backToCalendar = findViewById(R.id.btnBackToMonthlyCalendar);
        shownMonth.set(Calendar.DAY_OF_MONTH, 1);
        backToCalendar.setOnClickListener(v -> {
            if (saving || reading) return;
            reviewing = false;
            renderEvents();
            scrollToTop();
        });
        picker = registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
            if (uri != null && !reading && !saving && AssignmentStore.isCurrent(ownerUid)) extractPDF(uri);
        });
        upload.setOnClickListener(v -> {
            if (!reading && !saving && AssignmentStore.isCurrent(ownerUid)) picker.launch("application/pdf");
        });
        debug.setOnClickListener(v -> showDebug());
        findViewById(R.id.btnCalendarBack).setOnClickListener(v -> {
            if (!saving) finish();
        });
        confirm.setOnClickListener(v -> confirmCalendar());
        loadConfirmedCalendar();
        if (state != null && ownerUid.equals(state.getString("calendar_owner"))) {
            try {
                if (state.containsKey("calendar_draft") && !state.getBoolean("calendar_confirmed", false)) {
                    ArrayList<AcademicEvent> restored = decodeEvents(state.getString("calendar_draft", "[]"));
                    if (!restored.isEmpty()) {
                        currentEvents.clear();
                        currentEvents.addAll(restored);
                        confirmed = false;
                        loadedRevision = state.getString("calendar_base_revision");
                    }
                }
                reviewing = state.getBoolean("calendar_reviewing", false);
                selectedDay.setTimeInMillis(state.getLong("calendar_selected_day", selectedDay.getTimeInMillis()));
                shownMonth.setTimeInMillis(state.getLong("calendar_shown_month", shownMonth.getTimeInMillis()));
                rawDebug = state.getString("calendar_debug", "");
                monthFilter = state.getInt("calendar_month_filter", -1);
                if (monthFilter < -1 || monthFilter >= MONTH_CATEGORIES.length) monthFilter = -1;
                boolean[] expanded = state.getBooleanArray("calendar_expanded_categories");
                if (expanded != null && expanded.length == expandedCategories.length) {
                    System.arraycopy(expanded, 0, expandedCategories, 0, expanded.length);
                }
                renderEvents();
            } catch (JSONException e) { loadConfirmedCalendar(); }
        }
    }

    private void extractPDF(Uri uri) {
        if (!AssignmentStore.isCurrent(ownerUid) || saving) return;
        reading = true;
        reviewing = true;
        monthlyLayout.setVisibility(View.GONE);
        reviewLayout.setVisibility(View.VISIBLE);
        backToCalendar.setVisibility(View.GONE);
        upload.setEnabled(false);
        progress.setVisibility(View.VISIBLE);
        debug.setVisibility(View.GONE);
        eventsLayout.removeAllViews();
        confirm.setVisibility(View.GONE);
        count.setVisibility(View.GONE);
        status.setText("Extracting academic dates and public holidays…");
        status.setTextColor(MUTED);
        worker.execute(() -> {
            try {
                Preview preview = readPDF(uri);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) return;
                    finishReading();
                    showPreview(preview);
                });
            } catch (Exception e) {
                android.util.Log.e("AcademicCalendar", "Calendar extraction failed", e);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !AssignmentStore.isCurrent(ownerUid)) return;
                    finishReading();
                    renderEvents();
                    status.setText("Unable to read PDF. Previous events retained.");
                    status.setTextColor(RED);
                });
            }
        });
    }

    private void finishReading() {
        reading = false;
        upload.setEnabled(true);
        progress.setVisibility(View.GONE);
        upload.setText("Upload Another PDF");
    }

    private static class Preview {
        final ArrayList<AcademicEvent> events = new ArrayList<>();
        final StringBuilder debug = new StringBuilder();
        boolean holidayWarning = false;
    }

    private Preview readPDF(Uri uri) throws Exception {
        Preview preview = new Preview();
        File temp = File.createTempFile("academic_calendar_", ".pdf", getCacheDir());
        TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            // Use a seekable temporary file so PDF rendering also works with cloud file providers.
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(temp)) {
                if (in == null) throw new IOException("Cannot open PDF");
                byte[] buffer = new byte[16384];
                long total = 0;
                int n;
                while ((n = in.read(buffer)) != -1) {
                    total += n;
                    if (total > 30L * 1024 * 1024) throw new IOException("PDF too large");
                    out.write(buffer, 0, n);
                }
            }
            ParcelFileDescriptor fd = ParcelFileDescriptor.open(temp, ParcelFileDescriptor.MODE_READ_ONLY);
            PdfRenderer renderer;
            try { renderer = new PdfRenderer(fd); }
            catch (Exception e) { fd.close(); throw e; }
            try (PdfRenderer ownedRenderer = renderer) {
                if (renderer.getPageCount() == 0 || renderer.getPageCount() > 8) {
                    throw new IOException("Unsupported page count");
                }
                for (int i = 0; i < renderer.getPageCount(); i++) {
                    if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                    try (PdfRenderer.Page page = renderer.openPage(i)) {
                        float scale = Math.min(2400f / page.getWidth(), 3400f / page.getHeight());
                        Bitmap bitmap = Bitmap.createBitmap(Math.max(1, Math.round(page.getWidth() * scale)),
                                Math.max(1, Math.round(page.getHeight() * scale)), Bitmap.Config.ARGB_8888);
                        try {
                            bitmap.eraseColor(Color.WHITE);
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                            ArrayList<Row> dates = recognizeColumn(bitmap, DATE_LEFT, DATE_RIGHT, recognizer);
                            ArrayList<Row> activities = recognizeColumn(bitmap, ACTIVITY_LEFT, ACTIVITY_RIGHT, recognizer);
                            preview.debug.append("PAGE ").append(i + 1).append(" — INSTITUTION B\n");
                            appendDebug(preview.debug, dates);
                            preview.debug.append("\nACTIVITIES\n");
                            appendDebug(preview.debug, activities);
                            int before = preview.events.size();
                            parsePage(dates, activities, preview);
                            if (preview.events.size() > before) {
                                try {
                                    ArrayList<Row> notes = recognizeColumn(bitmap, NOTES_LEFT, NOTES_RIGHT, recognizer);
                                    preview.debug.append("\nPUBLIC HOLIDAYS (CATATAN)\n");
                                    appendDebug(preview.debug, notes);
                                    parseHolidays(notes, activities, preview);
                                } catch (InterruptedException e) { throw e; }
                                catch (Exception e) {
                                    preview.debug.append("Holiday OCR failed: ").append(e.getClass().getSimpleName()).append('\n');
                                    preview.holidayWarning = true;
                                }
                            }
                        } finally { bitmap.recycle(); }
                    }
                }
            }
        } finally {
            recognizer.close();
            if (!temp.delete()) temp.deleteOnExit();
        }
        preview.events.sort(Comparator.comparing(e -> e.startDate));
        return preview;
    }

    private static class Word {
        String text;
        float x, y, height;
        Word(String text, Rect rect) {
            this.text = text;
            x = rect.exactCenterX();
            y = rect.exactCenterY();
            height = rect.height();
        }
    }

    private static class Row {
        float y;
        String text;
        Row(float y, String text) { this.y = y; this.text = text; }
    }

    // Group ML Kit elements by vertical position, not by OCR reading order.
    private ArrayList<Row> recognizeColumn(Bitmap page, float left, float right,
                                           TextRecognizer recognizer) throws Exception {
        int x = Math.round(page.getWidth() * left);
        int top = Math.round(page.getHeight() * TABLE_TOP);
        int width = Math.round(page.getWidth() * right) - x;
        int height = Math.round(page.getHeight() * TABLE_BOTTOM) - top;
        Bitmap crop = Bitmap.createBitmap(page, x, top, width, height);
        try {
            Text text = Tasks.await(recognizer.process(InputImage.fromBitmap(crop, 0)), 45, TimeUnit.SECONDS);
            ArrayList<Word> words = new ArrayList<>();
            for (Text.TextBlock block : text.getTextBlocks()) {
                for (Text.Line line : block.getLines()) {
                    for (Text.Element element : line.getElements()) {
                        Rect rect = element.getBoundingBox();
                        if (rect != null) words.add(new Word(element.getText(), rect));
                    }
                }
            }
            words.sort(Comparator.comparingDouble(w -> w.y));
            ArrayList<Row> rows = new ArrayList<>();
            int i = 0;
            while (i < words.size()) {
                Word anchor = words.get(i++);
                ArrayList<Word> group = new ArrayList<>();
                group.add(anchor);
                float tolerance = Math.max(3f, anchor.height * .55f);
                while (i < words.size() && Math.abs(words.get(i).y - anchor.y) <= tolerance) {
                    group.add(words.get(i++));
                }
                group.sort(Comparator.comparingDouble(w -> w.x));
                StringBuilder line = new StringBuilder();
                float y = 0;
                for (Word word : group) {
                    if (line.length() > 0) line.append(' ');
                    line.append(word.text);
                    y += word.y;
                }
                rows.add(new Row((top + y / group.size()) / page.getHeight(), line.toString()));
            }
            return rows;
        } finally { crop.recycle(); }
    }

    private static void appendDebug(StringBuilder out, ArrayList<Row> rows) {
        for (Row row : rows) out.append(String.format(Locale.ENGLISH, "Y %.4f | %s\n", row.y, row.text));
        out.append('\n');
    }

    private static class DateRow {
        float y;
        String start, end;
        StringBuilder activity = new StringBuilder();
        DateRow(float y, String start, String end) { this.y = y; this.start = start; this.end = end; }
    }

    private static void parsePage(ArrayList<Row> dates, ArrayList<Row> activities, Preview preview) {
        ArrayList<DateRow> ranges = new ArrayList<>();
        for (Row row : dates) {
            // Only this narrow date column is normalized; activity names stay unchanged.
            String normalized = row.text.replace('O', '0').replace('o', '0')
                    .replace('I', '1').replace('l', '1').replace('|', '1');
            Matcher m = RANGE.matcher(normalized);
            if (!m.find()) continue;
            String start = parseDate(m.group(1));
            String end = parseDate(m.group(2));
            if (start != null && end != null && start.compareTo(end) <= 0) {
                ranges.add(new DateRow(row.y, start, end));
            } else preview.debug.append("Unparsed date: ").append(row.text).append('\n');
        }
        ArrayList<Row> sessions = new ArrayList<>();
        for (Row row : activities) {
            Matcher m = SESSION.matcher(row.text);
            if (m.find()) {
                String roman = m.group(1).toUpperCase(Locale.ENGLISH).replace('1', 'I').replace('L', 'I');
                if (roman.equals("2")) roman = "II";
                sessions.add(new Row(row.y, "Session " + roman + " " + m.group(2) + "/" + m.group(3)));
                continue;
            }
            String upper = row.text.toUpperCase(Locale.ENGLISH);
            if (upper.contains("SESI") && upper.contains("20")) continue;
            if (upper.equals("AKTIVITI") || upper.equals("AKTIVIT")) continue;
            DateRow closest = null;
            float distance = Float.MAX_VALUE;
            for (DateRow range : ranges) {
                float d = Math.abs(range.y - row.y);
                if (d < distance) { closest = range; distance = d; }
            }
            // Reject unrelated text outside the table rows. Leave unmatched dates visible for review.
            if (closest != null && distance < .045f) {
                if (closest.activity.length() > 0) closest.activity.append(' ');
                closest.activity.append(row.text);
            }
        }
        for (DateRow range : ranges) {
            String session = UNKNOWN_SESSION;
            for (Row header : sessions) if (header.y < range.y) session = header.text;
            String raw = range.activity.toString().trim();
            String title = englishActivity(raw);
            boolean review = title == null || UNKNOWN_SESSION.equals(session);
            if (title == null) title = raw.isEmpty() ? "Activity not detected" : raw;
            AcademicEvent event = new AcademicEvent(session, title, raw, range.start, range.end, review);
            boolean duplicate = false;
            for (AcademicEvent previous : preview.events) {
                if (previous.startDate.equals(event.startDate) && previous.endDate.equals(event.endDate)
                        && previous.session.equals(event.session) && previous.title.equals(event.title)) {
                    duplicate = true; break;
                }
            }
            if (!duplicate) preview.events.add(event);
        }
    }

    // Holiday names are recognised from the Catatan column, never from fixed dates.
    // The catalogue covers the titles found on the PMJ sample; Malay labels are retained.
    private static final Pattern HOLIDAY_NAME = Pattern.compile(
            "(?iu)\\b(?:Maulid(?:ur|ul)\\s+Rasul|Hari\\s+Kebangsaan|Hari\\s+Malaysia|"
                    + "Hari\\s+Deepavali|Hari\\s+Krismas|(?:Hari\\s+)?Tahun\\s+Baru(?:\\s+Cina)?|"
                    + "Hari\\s+Raya\\s+Aidilfitri|Hari\\s+Pekerja|Hari\\s+Raya\\s+Aidiladha|"
                    + "Hari\\s+(?:W|VW|VV|WV)esak|Awal\\s+Muharram|Hari\\s+Keputeraan\\s+Yang\\s+di\\s*[-–]?\\s*Pertuan\\s+Agong)\\b");
    private static final String DIGIT = "[0-9OoIl|]";
    private static final String SHORT_NUM = DIGIT + "{1,2}";
    private static final Pattern HOLIDAY_DATE = Pattern.compile(
            "(?<![0-9A-Za-z])(?:(" + SHORT_NUM + ")\\s*(?:&|dan|[-–—])\\s*)?"
                    + "(" + SHORT_NUM + ")\\s*[/.-]\\s*(" + SHORT_NUM + ")\\s*[/.-]\\s*("
                    + DIGIT + "{4}|" + DIGIT + "{2})(?![0-9A-Za-z])", Pattern.CASE_INSENSITIVE);

    private static String normalizeDateDigits(String value) {
        return value.replace('O', '0').replace('o', '0').replace('I', '1')
                .replace('l', '1').replace('|', '1');
    }

    private static String holidayTitle(String name) {
        String n = name.toLowerCase(Locale.ENGLISH).replaceAll("\\s+", " ");
        if (n.startsWith("maulid")) return "Maulidur Rasul";
        if (n.contains("kebangsaan")) return "Hari Kebangsaan";
        if (n.contains("malaysia")) return "Hari Malaysia";
        if (n.contains("deepavali")) return "Hari Deepavali";
        if (n.contains("krismas")) return "Hari Krismas";
        if (n.contains("tahun baru")) return n.contains("cina") ? "Tahun Baru Cina" : "Tahun Baru";
        if (n.contains("aidilfitri")) return "Hari Raya Aidilfitri";
        if (n.contains("pekerja")) return "Hari Pekerja";
        if (n.contains("aidiladha")) return "Hari Raya Aidiladha";
        if (n.contains("esak")) return "Hari Wesak";
        if (n.contains("muharram")) return "Awal Muharram";
        if (n.contains("keputeraan")) return "Hari Keputeraan Yang di-Pertuan Agong";
        return name.trim();
    }

    private static boolean isHoliday(AcademicEvent event) {
        return event.originalActivity != null && event.originalActivity.startsWith(HOLIDAY_PREFIX);
    }

    private static String sessionAt(float y, ArrayList<Row> activities) {
        String session = UNKNOWN_SESSION;
        for (Row row : activities) {
            if (row.y > y) break;
            Matcher m = SESSION.matcher(row.text);
            if (m.find()) {
                String roman = m.group(1).toUpperCase(Locale.ENGLISH).replace('1', 'I').replace('L', 'I');
                if (roman.equals("2")) roman = "II";
                session = "Session " + roman + " " + m.group(2) + "/" + m.group(3);
            }
        }
        return session;
    }

    private static void parseHolidays(ArrayList<Row> notes, ArrayList<Row> activities, Preview preview) {
        StringBuilder text = new StringBuilder();
        ArrayList<Integer> offsets = new ArrayList<>();
        for (Row row : notes) {
            offsets.add(text.length());
            text.append(row.text).append('\n');
        }
        String source = text.toString();
        Matcher names = HOLIDAY_NAME.matcher(source);
        ArrayList<int[]> spans = new ArrayList<>();
        while (names.find()) spans.add(new int[]{names.start(), names.end()});
        int added = 0;
        for (int i = 0; i < spans.size(); i++) {
            int[] span = spans.get(i);
            int end = i + 1 < spans.size() ? spans.get(i + 1)[0] : source.length();
            String rawName = source.substring(span[0], span[1]);
            String name = holidayTitle(rawName);
            String details = source.substring(span[1], end);
            Matcher date = HOLIDAY_DATE.matcher(details);
            if (!date.find()) {
                preview.debug.append("Holiday date not detected: ").append(name).append('\n');
                preview.holidayWarning = true;
                continue;
            }
            String secondDay = normalizeDateDigits(date.group(2));
            String month = normalizeDateDigits(date.group(3));
            String year = normalizeDateDigits(date.group(4));
            String last = parseDate(secondDay + "/" + month + "/" + year);
            String first = date.group(1) == null ? last : parseDate(normalizeDateDigits(date.group(1)) + "/" + month + "/" + year);
            if (first == null || last == null || first.compareTo(last) > 0) {
                preview.debug.append("Invalid holiday date: ").append(name).append(' ').append(date.group()).append('\n');
                preview.holidayWarning = true;
                continue;
            }
            int rowIndex = 0;
            while (rowIndex + 1 < offsets.size() && offsets.get(rowIndex + 1) <= span[0]) rowIndex++;
            String session = sessionAt(notes.get(rowIndex).y, activities);
            AcademicEvent event = new AcademicEvent(session, name, HOLIDAY_PREFIX + rawName.replaceAll("\\s+", " "),
                    first, last, UNKNOWN_SESSION.equals(session));
            boolean duplicate = false;
            for (AcademicEvent existing : preview.events) {
                if (isHoliday(existing) && existing.title.equalsIgnoreCase(name)
                        && existing.startDate.equals(first) && existing.endDate.equals(last)) {
                    duplicate = true; break;
                }
            }
            if (!duplicate) {
                preview.events.add(event);
                added++;
                preview.debug.append("Holiday detected: ").append(name)
                        .append(" | ").append(first).append(" - ").append(last).append('\n');
            }
        }
        preview.debug.append("Public holiday entries added: ").append(added).append('\n');
        int dateCount = 0;
        Matcher allDates = HOLIDAY_DATE.matcher(source);
        while (allDates.find()) dateCount++;
        if (spans.isEmpty() || dateCount != spans.size()) preview.holidayWarning = true;
    }

    private static String englishActivity(String raw) {
        String s = raw.toUpperCase(Locale.ENGLISH).replaceAll("\\s+", " ");
        if (s.contains("PENDAFTARAN") || s.contains("SUAI KENAL")) return "Student Registration";
        if (s.contains("PEPERIKSAAN") && s.contains("AKHIR")) return "Final Examination";
        if (s.contains("ULANG") && s.contains("KAJI")) return "Study Week";
        if (s.contains("CUTI") && s.contains("PERTENGAHAN")) return "Mid-Semester Break";
        if (s.contains("CUTI") && s.contains("PERAYAAN")) return "Festive Break";
        if (s.contains("CUTI") && s.contains("AKHIR")) {
            return s.contains("PENDEK") ? "Semester Break / Short Semester" : "Semester Break";
        }
        if (s.matches("KULIAH[ .]*")) return "Lecture Period";
        return null;
    }

    private static SimpleDateFormat formatter(String pattern) {
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.ENGLISH);
        f.setLenient(false);
        f.setTimeZone(TimeZone.getTimeZone("UTC"));
        return f;
    }

    private static String parseDate(String input) {
        try {
            String[] parts = input.replaceAll("\\s+", "").split("[/.-]");
            if (parts.length != 3) return null;
            int day = Integer.parseInt(parts[0]), month = Integer.parseInt(parts[1]);
            int year = Integer.parseInt(parts[2]);
            if (parts[2].length() == 2) year += 2000;
            if (year < 2000 || year > 2099) return null;
            Date date = formatter("yyyy-MM-dd").parse(String.format(Locale.ENGLISH, "%04d-%02d-%02d", year, month, day));
            return date == null ? null : formatter("yyyy-MM-dd").format(date);
        } catch (Exception e) { return null; }
    }

    private static String displayDate(String iso) {
        try { return formatter("dd MMM yyyy").format(formatter("yyyy-MM-dd").parse(iso)); }
        catch (Exception e) { return iso; }
    }

    private void showPreview(Preview preview) {
        rawDebug = preview.debug.toString();
        if (preview.events.isEmpty()) {
            renderEvents();
            status.setText("No date ranges detected. Previous events retained.");
            status.setTextColor(RED);
            return;
        }
        currentEvents.clear();
        currentEvents.addAll(preview.events);
        confirmed = false;
        renderEvents();
        if (preview.holidayWarning) {
            status.setText("Review dates · Some holiday text may be missing");
            status.setTextColor(ORANGE);
        }
    }

    private void renderEvents() {
        boolean showMonth = !reviewing && !reading && (confirmed || currentEvents.isEmpty());
        monthlyLayout.setVisibility(showMonth ? View.VISIBLE : View.GONE);
        reviewLayout.setVisibility(showMonth ? View.GONE : View.VISIBLE);
        backToCalendar.setVisibility((confirmed || currentEvents.isEmpty()) && !showMonth && !reading ? View.VISIBLE : View.GONE);
        if (showMonth) {
            confirm.setVisibility(View.GONE);
            renderMonth();
            return;
        }
        eventsLayout.removeAllViews();
        debug.setVisibility(rawDebug.isEmpty() ? View.GONE : View.VISIBLE);
        confirm.setVisibility(currentEvents.isEmpty() || confirmed ? View.GONE : View.VISIBLE);
        confirm.setEnabled(!reading && !saving && !confirmed && !currentEvents.isEmpty());
        confirm.setText(saving ? "Syncing..." : (confirmed ? "Calendar Saved" : "Confirm Calendar"));
        count.setVisibility(currentEvents.isEmpty() ? View.GONE : View.VISIBLE);
        if (currentEvents.isEmpty()) {
            status.setText("Upload a PDF to begin");
            status.setTextColor(MUTED);
            upload.setText("Upload PDF");
            return;
        }
        upload.setText("Upload Another PDF");
        int review = 0;
        for (AcademicEvent event : currentEvents) if (event.needsReview) review++;
        status.setText(confirmed
                ? (AcademicCalendarStore.SYNCED.equals(AcademicCalendarStore.syncStatus(this))
                    ? "Calendar synced · Institution B (Johor)" : "Last synced calendar · Institution B (Johor)")
                : "Institution B (Johor) · Tap an event to edit.");
        status.setTextColor(confirmed ? GREEN : MUTED);
        int holidays = 0;
        for (AcademicEvent event : currentEvents) if (isHoliday(event)) holidays++;
        count.setText((confirmed ? "Saved Events (" : "Detected Events (") + currentEvents.size() + ")"
                + (review > 0 ? " · " + review + " flagged" : ""));
        TextView breakdown = label((currentEvents.size() - holidays) + " academic events · "
                + holidays + " public holidays", 12, MUTED, false);
        breakdown.setPadding(0, dp(4), 0, dp(4));
        eventsLayout.addView(breakdown);
        if (holidays == 0) {
            TextView warning = label("No public holidays saved. Review the PDF or upload it again.", 12, ORANGE, false);
            eventsLayout.addView(warning);
        }
        Button addEvent = new Button(this);
        addEvent.setText("+ Add Missing Event");
        addEvent.setAllCaps(false);
        addEvent.setTextColor(BLUE);
        addEvent.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        addEvent.setOnClickListener(v -> addMissingEvent());
        appendCard(eventsLayout, addEvent, 8);
        currentEvents.sort(Comparator.comparing((AcademicEvent e) -> e.startDate));
        String previousSession = "";
        for (AcademicEvent event : currentEvents) {
            if (!previousSession.equals(event.session)) {
                TextView header = label(event.session, 14, BLUE, true);
                header.setPadding(dp(2), dp(10), 0, dp(6));
                eventsLayout.addView(header);
                previousSession = event.session;
            }
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(14), dp(12), dp(14), dp(12));
            card.setBackground(rounded(Color.WHITE, 10));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.bottomMargin = dp(8);
            eventsLayout.addView(card, params);
            int color = eventColor(event);
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            top.setGravity(android.view.Gravity.CENTER_VERTICAL);
            top.addView(label(event.title, 14, color, true), new LinearLayout.LayoutParams(0, -2, 1));
            TextView edit = label("✎", 20, BLUE, true);
            edit.setContentDescription("Edit " + event.title);
            edit.setGravity(android.view.Gravity.CENTER);
            top.addView(edit, new LinearLayout.LayoutParams(dp(44), dp(44)));
            edit.setOnClickListener(v -> editEvent(event));
            card.addView(top);
            TextView date = label(displayDate(event.startDate) + "  –  " + displayDate(event.endDate), 12, INK, false);
            card.addView(date);
            if (event.needsReview) card.addView(label("Needs review", 11, ORANGE, false));
            card.setOnClickListener(v -> editEvent(event));
        }
    }

    private void addMissingEvent() {
        String date = iso(selectedDay);
        String session = UNKNOWN_SESSION;
        for (AcademicEvent existing : eventsFor(date)) {
            if (!UNKNOWN_SESSION.equals(existing.session)) {
                session = existing.session;
                break;
            }
        }
        editEvent(new AcademicEvent(session, "", "", date, date, false), true);
    }

    private void editEvent(AcademicEvent event) {
        editEvent(event, false);
    }

    private void editEvent(AcademicEvent event, boolean adding) {
        if (reading || saving || !AssignmentStore.isCurrent(ownerUid)) return;
        editorOpen = true;
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(6), dp(20), dp(12));
        form.addView(label("Activity", 13, INK, true));
        EditText title = new EditText(this);
        title.setText(event.title);
        title.setHint("Event name");
        title.setSingleLine(true);
        form.addView(title);
        Spinner category = new Spinner(this);
        if (adding) {
            form.addView(label("Category", 13, INK, true));
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this,
                    android.R.layout.simple_spinner_item,
                    new String[]{"Academic activity", "Public holiday"});
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            category.setAdapter(adapter);
            form.addView(category);
        }
        form.addView(label("Academic Session", 13, INK, true));
        EditText session = new EditText(this);
        session.setSingleLine(true);
        session.setHint("Session II 2026/2027");
        session.setText(UNKNOWN_SESSION.equals(event.session) ? "" : event.session);
        form.addView(session);
        final String[] dates = {event.startDate, event.endDate};
        form.addView(label("Start Date", 13, INK, true));
        Button start = new Button(this);
        start.setAllCaps(false);
        start.setText(displayDate(dates[0]));
        form.addView(start);
        form.addView(label("End Date", 13, INK, true));
        Button end = new Button(this);
        end.setAllCaps(false);
        end.setText(displayDate(dates[1]));
        form.addView(end);
        start.setOnClickListener(v -> chooseDate(dates, 0, start));
        end.setOnClickListener(v -> chooseDate(dates, 1, end));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(adding ? "Add Event" : "Edit Event")
                .setView(scroll).setNegativeButton("Cancel", null)
                .setPositiveButton("Save", null).create();
        dialog.setOnDismissListener(d -> {
            editorOpen = false;
            if (confirmed || currentEvents.isEmpty()) refreshFromCloud();
        });
        dialog.setOnShowListener(v -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(w -> {
            if (!AssignmentStore.isCurrent(ownerUid) || saving) { dialog.dismiss(); return; }
            String newTitle = title.getText().toString().trim();
            String newSession = session.getText().toString().trim();
            if (newTitle.isEmpty()) { title.setError("Enter activity name"); return; }
            Matcher sm = Pattern.compile("(?i)^Session\\s+(I{1,2})\\s+(20[0-9]{2})/(20[0-9]{2})$").matcher(newSession);
            if (!sm.matches()) { session.setError("Use Session I or II YYYY/YYYY"); return; }
            if (Integer.parseInt(sm.group(3)) != Integer.parseInt(sm.group(2)) + 1) {
                session.setError("Enter consecutive academic years"); return;
            }
            newSession = "Session " + sm.group(1).toUpperCase(Locale.ENGLISH) + " " + sm.group(2) + "/" + sm.group(3);
            if (dates[0].compareTo(dates[1]) > 0) {
                Toast.makeText(this, "End date must not be before start date", Toast.LENGTH_SHORT).show(); return;
            }
            String original = adding
                    ? (category.getSelectedItemPosition() == 1 ? HOLIDAY_PREFIX + newTitle : newTitle)
                    : event.originalActivity;
            AcademicEvent updated = new AcademicEvent(newSession, newTitle, original,
                    dates[0], dates[1], false);
            for (AcademicEvent existing : currentEvents) {
                if (existing != event && existing.session.equals(newSession)
                        && existing.title.equalsIgnoreCase(newTitle)
                        && existing.startDate.equals(dates[0]) && existing.endDate.equals(dates[1])) {
                    title.setError("This event already exists");
                    return;
                }
            }
            if (adding) currentEvents.add(updated);
            else {
                int index = currentEvents.indexOf(event);
                if (index < 0) { dialog.dismiss(); return; }
                currentEvents.set(index, updated);
            }
            confirmed = false;
            dialog.dismiss();
            renderEvents();
        }));
        dialog.show();
    }

    private void chooseDate(String[] dates, int index, Button button) {
        String[] parts = dates[index].split("-");
        DatePickerDialog picker = new DatePickerDialog(this, (v, year, month, day) -> {
            if (year < 2000 || year > 2099) {
                Toast.makeText(this, "Choose a year from 2000 to 2099", Toast.LENGTH_SHORT).show(); return;
            }
            dates[index] = String.format(Locale.ENGLISH, "%04d-%02d-%02d", year, month + 1, day);
            button.setText(displayDate(dates[index]));
        }, Integer.parseInt(parts[0]), Integer.parseInt(parts[1]) - 1, Integer.parseInt(parts[2]));
        picker.show();
    }

    private void confirmCalendar() {
        if (reading || saving || confirmed || currentEvents.isEmpty()
                || !AssignmentStore.isCurrent(ownerUid)) return;
        for (AcademicEvent event : currentEvents) {
            if (event.needsReview) {
                Toast.makeText(this, "Review flagged events before confirming", Toast.LENGTH_LONG).show();
                return;
            }
        }
        boolean replacing = loadedRevision != null;
        confirmationOpen = true;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(replacing ? "Replace Calendar?" : "Confirm Calendar?")
                .setMessage(replacing ? "Save these events in place of your existing calendar?"
                        : "Save " + currentEvents.size() + " reviewed events?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Confirm", (d, w) -> saveCalendar()).create();
        dialog.setOnDismissListener(d -> confirmationOpen = false);
        dialog.show();
    }

    private void saveCalendar() {
        if (saving || reading || !AssignmentStore.isCurrent(ownerUid)) return;
        final String json;
        try {
            json = encodeEvents(currentEvents);
        } catch (JSONException e) {
            Toast.makeText(this, "Unable to prepare calendar", Toast.LENGTH_SHORT).show();
            return;
        }
        final String expected = loadedRevision;
        setSaving(true);
        status.setText("Saving calendar to Firebase...");
        status.setTextColor(BLUE);
        AcademicCalendarStore.save(ownerUid, json, expected).addOnCompleteListener(task -> {
            if (isFinishing() || isDestroyed()) return;
            setSaving(false);
            if (!AssignmentStore.isCurrent(ownerUid)) {
                finish();
                return;
            }
            if (!task.isSuccessful()) {
                android.util.Log.e("AcademicCalendar", "Calendar save failed", task.getException());
                status.setText("Not saved. Check your connection and try again.");
                status.setTextColor(RED);
                Exception error = task.getException();
                if (error instanceof com.google.firebase.firestore.FirebaseFirestoreException
                        && ((com.google.firebase.firestore.FirebaseFirestoreException) error).getCode()
                        == com.google.firebase.firestore.FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                    status.setText("A newer calendar exists. Reload before confirming.");
                    new AlertDialog.Builder(this)
                            .setTitle("Calendar changed on another device")
                            .setMessage("Reload the latest saved calendar? Your unconfirmed changes will be discarded if you reload.")
                            .setPositiveButton("Reload", (d, w) -> {
                                awaitingSnapshot = false;
                                reviewing = false;
                                loadConfirmedCalendar();
                            }).setNegativeButton("Keep draft", null).show();
                } else {
                    Toast.makeText(this, "Unable to sync calendar", Toast.LENGTH_LONG).show();
                }
                return;
            }
            // The snapshot listener updates the confirmed account cache and schedules reminders.
            // Keep the just-confirmed UI if the listener has not caught up yet.
            loadedRevision = task.getResult();
            awaitingPreviousRevision = expected;
            awaitingSnapshot = true;
            confirmed = true;
            reviewing = false;
            renderEvents();
            scrollToTop();
            Toast.makeText(this, "Calendar saved and synced", Toast.LENGTH_SHORT).show();
            refreshFromCloud();
        });
    }

    private void setSaving(boolean busy) {
        saving = busy;
        upload.setEnabled(!busy);
        confirm.setEnabled(!busy && !confirmed && !currentEvents.isEmpty());
        confirm.setText(busy ? "Syncing..." : "Confirm Calendar");
        backToCalendar.setEnabled(!busy);
    }

    private void refreshFromCloud() {
        if (calendarPreferences == null || !AssignmentStore.isCurrent(ownerUid)
                || isFinishing() || isDestroyed() || reading || saving || editorOpen || confirmationOpen) return;
        String cachedRevision = calendarPreferences.getString(AcademicCalendarStore.REVISION, null);
        if (!confirmed && !currentEvents.isEmpty()) {
            if (!java.util.Objects.equals(loadedRevision, cachedRevision)) {
                status.setText("A newer calendar is available. Your unconfirmed changes are kept.");
                status.setTextColor(ORANGE);
            }
            return;
        }
        if (awaitingSnapshot) {
            if (java.util.Objects.equals(cachedRevision, awaitingPreviousRevision)) return;
            awaitingSnapshot = false;
        }
        loadConfirmedCalendar();
    }

    private void loadConfirmedCalendar() {
        if (calendarPreferences == null || !AssignmentStore.isCurrent(ownerUid)) return;
        try {
            ArrayList<AcademicEvent> saved = decodeEvents(calendarPreferences.getString(
                    AcademicCalendarStore.EVENTS_KEY, "[]"));
            loadedRevision = calendarPreferences.getString(AcademicCalendarStore.REVISION, null);
            currentEvents.clear();
            currentEvents.addAll(saved);
            confirmed = !saved.isEmpty();
            renderEvents();
        } catch (JSONException e) {
            status.setText("Unable to load saved calendar");
            status.setTextColor(RED);
        }
    }

    private static String encodeEvents(ArrayList<AcademicEvent> events) throws JSONException {
        JSONArray array = new JSONArray();
        for (AcademicEvent event : events) {
            JSONObject obj = new JSONObject();
            obj.put("session", event.session);
            obj.put("title", event.title);
            obj.put("originalActivity", event.originalActivity);
            obj.put("startDate", event.startDate);
            obj.put("endDate", event.endDate);
            obj.put("needsReview", event.needsReview);
            array.put(obj);
        }
        return array.toString();
    }

    private static ArrayList<AcademicEvent> decodeEvents(String json) throws JSONException {
        ArrayList<AcademicEvent> events = new ArrayList<>();
        JSONArray array = new JSONArray(json);
        for (int i = 0; i < array.length(); i++) {
            JSONObject obj = array.getJSONObject(i);
            String start = obj.getString("startDate"), end = obj.getString("endDate");
            if (!validISO(start) || !validISO(end) || start.compareTo(end) > 0)
                throw new JSONException("Invalid event date");
            events.add(new AcademicEvent(obj.getString("session"), obj.getString("title"),
                    obj.optString("originalActivity"), start, end, obj.optBoolean("needsReview")));
        }
        return events;
    }

    private static boolean validISO(String date) {
        if (!date.matches("20[0-9]{2}-[0-9]{2}-[0-9]{2}")) return false;
        try { return date.equals(formatter("yyyy-MM-dd").format(formatter("yyyy-MM-dd").parse(date))); }
        catch (Exception e) { return false; }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        try {
            state.putString("calendar_owner", ownerUid);
            state.putString("calendar_base_revision", loadedRevision);
            if (!confirmed) state.putString("calendar_draft", encodeEvents(currentEvents));
            state.putBoolean("calendar_confirmed", confirmed);
            state.putBoolean("calendar_reviewing", reviewing);
            state.putLong("calendar_selected_day", selectedDay.getTimeInMillis());
            state.putLong("calendar_shown_month", shownMonth.getTimeInMillis());
            state.putInt("calendar_month_filter", monthFilter);
            state.putBooleanArray("calendar_expanded_categories", expandedCategories.clone());
            // The OCR debug text may be large; do not put it into saved instance state.
        } catch (JSONException ignored) { }
    }

    private void scrollToTop() {
        ScrollView scroll = findViewById(R.id.scrollAcademicCalendar);
        scroll.post(() -> scroll.scrollTo(0, 0));
    }

    // Monthly view uses only confirmed events. A day can contain several activities.
    private String iso(Calendar day) {
        return String.format(Locale.ENGLISH, "%04d-%02d-%02d", day.get(Calendar.YEAR),
                day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH));
    }

    private ArrayList<AcademicEvent> eventsFor(String date) {
        ArrayList<AcademicEvent> result = new ArrayList<>();
        for (AcademicEvent event : currentEvents) {
            if (event.startDate.compareTo(date) <= 0 && event.endDate.compareTo(date) >= 0)
                result.add(event);
        }
        return result;
    }

    private int eventColor(AcademicEvent event) {
        String title = event.title.toLowerCase(Locale.ENGLISH);
        if (isHoliday(event)) return PURPLE;
        if (title.contains("exam")) return RED;
        if (title.contains("study")) return ORANGE;
        if (title.contains("break")) return GREEN;
        return BLUE;
    }

    private int eventTint(int color) {
        if (color == PURPLE) return 0xFFF0E5FA;
        if (color == RED) return 0xFFFDE8E8;
        if (color == ORANGE) return 0xFFFFF3D6;
        if (color == GREEN) return 0xFFDFF4E8;
        return 0xFFE5F0FF;
    }

    private int dayColor(ArrayList<AcademicEvent> events) {
        // Public holidays take priority in the grid; all overlapping events remain visible below.
        int color = BLUE;
        for (AcademicEvent event : events) {
            int c = eventColor(event);
            if (c == PURPLE) return PURPLE;
            if (c == RED) color = RED;
            else if (color != RED && (c == ORANGE || (c == GREEN && color == BLUE))) color = c;
        }
        return color;
    }

    private LinearLayout verticalCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(12), dp(12), dp(12), dp(12));
        card.setBackground(rounded(Color.WHITE, 12));
        return card;
    }

    private void appendCard(LinearLayout parent, View card, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.topMargin = dp(top);
        parent.addView(card, p);
    }

    private TextView monthControl(String text, String description) {
        TextView view = label(text, 25, BLUE, true);
        view.setGravity(android.view.Gravity.CENTER);
        view.setContentDescription(description);
        view.setBackground(rounded(0xFFEAF2FF, 8));
        view.setFocusable(true);
        return view;
    }

    private void changeMonth(int offset) {
        int oldDay = selectedDay.get(Calendar.DAY_OF_MONTH);
        shownMonth.add(Calendar.MONTH, offset);
        selectedDay.setTimeInMillis(shownMonth.getTimeInMillis());
        selectedDay.set(Calendar.DAY_OF_MONTH, Math.min(oldDay, shownMonth.getActualMaximum(Calendar.DAY_OF_MONTH)));
        renderMonth();
    }

    private void renderMonth() {
        loadAssignmentDeadlines();
        monthlyLayout.removeAllViews();
        String sync = AcademicCalendarStore.syncStatus(this);
        if (AcademicCalendarStore.ERROR.equals(sync)) {
            appendCard(monthlyLayout, label("Unable to sync calendar. Reopen after checking your connection.", 12, RED, false), 8);
        } else if (!AcademicCalendarStore.hasSnapshot(this)) {
            appendCard(monthlyLayout, label("Loading calendar from Firebase...", 12, MUTED, false), 8);
        } else if (!AcademicCalendarStore.SYNCED.equals(sync)) {
            appendCard(monthlyLayout, label("Showing the last synced calendar.", 12, MUTED, false), 8);
        }
        LinearLayout card = verticalCard();
        appendCard(monthlyLayout, card, 0);
        LinearLayout header = new LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView prev = monthControl("‹", "Previous month"), next = monthControl("›", "Next month");
        header.addView(prev, new LinearLayout.LayoutParams(dp(44), dp(44)));
        String monthName = new SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(shownMonth.getTime());
        TextView month = label(monthName, 18, INK, true);
        month.setGravity(android.view.Gravity.CENTER);
        header.addView(month, new LinearLayout.LayoutParams(0, -2, 1));
        header.addView(next, new LinearLayout.LayoutParams(dp(44), dp(44)));
        card.addView(header);
        prev.setOnClickListener(v -> changeMonth(-1));
        next.setOnClickListener(v -> changeMonth(1));
        TextView today = label("Today", 13, BLUE, true);
        today.setGravity(android.view.Gravity.CENTER);
        card.addView(today, new LinearLayout.LayoutParams(-1, dp(44)));
        today.setOnClickListener(v -> {
            selectedDay.setTimeInMillis(System.currentTimeMillis());
            shownMonth.setTimeInMillis(selectedDay.getTimeInMillis());
            shownMonth.set(Calendar.DAY_OF_MONTH, 1);
            renderMonth();
        });
        LinearLayout weekdays = new LinearLayout(this);
        for (String name : new String[]{"Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"}) {
            TextView day = label(name, 11, MUTED, true);
            day.setGravity(android.view.Gravity.CENTER);
            weekdays.addView(day, new LinearLayout.LayoutParams(0, dp(30), 1));
        }
        card.addView(weekdays);
        int offset = (shownMonth.get(Calendar.DAY_OF_WEEK) + 5) % 7;
        int days = shownMonth.getActualMaximum(Calendar.DAY_OF_MONTH);
        int weeks = (offset + days + 6) / 7;
        String selected = iso(selectedDay), todayIso = iso(Calendar.getInstance());
        for (int week = 0; week < weeks; week++) {
            LinearLayout row = new LinearLayout(this);
            for (int col = 0; col < 7; col++) {
                final int number = week * 7 + col - offset + 1;
                TextView cell = label("", 14, INK, false);
                cell.setGravity(android.view.Gravity.CENTER);
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(42), 1);
                p.setMargins(dp(2), dp(2), dp(2), dp(2));
                row.addView(cell, p);
                if (number < 1 || number > days) continue;
                Calendar day = (Calendar) shownMonth.clone();
                day.set(Calendar.DAY_OF_MONTH, number);
                String key = iso(day);
                ArrayList<AcademicEvent> matches = eventsFor(key);
                ArrayList<AssignmentDeadline> tasks = assignmentsFor(key);
                boolean hasTasks = !tasks.isEmpty();
                boolean hasUnfinished = false;
                for (AssignmentDeadline task : tasks) if (!task.completed) hasUnfinished = true;
                cell.setText(String.valueOf(number));
                // Preserve holiday/exam/break colours when a deadline overlaps.
                // Yellow dot signals a deadline even if an academic event takes priority.
                int color = matches.isEmpty() ? (hasUnfinished ? ASSIGNMENT : INK) : dayColor(matches);
                int fill = matches.isEmpty() ? (hasUnfinished ? ASSIGNMENT_TINT : 0xFFF5F8FB) : eventTint(color);
                GradientDrawable background = rounded(fill, 8);
                if (hasTasks) {
                    GradientDrawable dot = rounded(hasUnfinished ? ASSIGNMENT_DOT : MUTED, 8);
                    dot.setBounds(0, 0, dp(6), dp(6));
                    cell.setCompoundDrawables(null, null, null, dot);
                    cell.setCompoundDrawablePadding(dp(1));
                    cell.setPadding(0, dp(3), 0, dp(3));
                }
                if (key.equals(selected)) background.setStroke(dp(2), BLUE);
                else if (key.equals(todayIso)) background.setStroke(dp(1), BLUE);
                cell.setBackground(background);
                cell.setTextColor(color);
                if (!matches.isEmpty() || hasTasks || key.equals(selected)) cell.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                cell.setContentDescription(displayDate(key) + ", " + matches.size() + " academic events, "
                        + tasks.size() + " assignment deadlines" + (key.equals(selected) ? ", selected" : ""));
                cell.setFocusable(true);
                cell.setOnClickListener(v -> {
                    selectedDay.setTimeInMillis(shownMonth.getTimeInMillis());
                    selectedDay.set(Calendar.DAY_OF_MONTH, number);
                    renderMonth();
                });
            }
            card.addView(row);
        }
        LinearLayout legend = new LinearLayout(this);
        legend.setOrientation(LinearLayout.VERTICAL);
        String[] names = {"Lecture / registration", "Break", "Study week", "Exam", "Public holiday", "Assignment deadline"};
        int[] colors = {BLUE, GREEN, ORANGE, RED, PURPLE, ASSIGNMENT};
        for (int i = 0; i < names.length; i += 2) {
            LinearLayout line = new LinearLayout(this);
            for (int j = i; j < Math.min(i + 2, names.length); j++) {
                TextView item = label("●  " + names[j], 11, colors[j], true);
                line.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
            }
            legend.addView(line);
        }
        appendCard(card, legend, 12);

        Button manage = new Button(this);
        manage.setText(currentEvents.isEmpty() ? "Upload Calendar" : "Manage Calendar");
        manage.setAllCaps(false);
        manage.setTextColor(Color.WHITE);
        manage.setBackgroundTintList(android.content.res.ColorStateList.valueOf(BLUE));
        manage.setOnClickListener(v -> {
            reviewing = true;
            renderEvents();
            scrollToTop();
        });
        appendCard(monthlyLayout, manage, 8);

        TextView dateHeading = label("Selected date · " + displayDate(selected), 16, INK, true);
        appendCard(monthlyLayout, dateHeading, 16);
        ArrayList<AcademicEvent> selectedEvents = eventsFor(selected);
        ArrayList<AssignmentDeadline> selectedAssignments = assignmentsFor(selected);
        if (selectedEvents.isEmpty() && selectedAssignments.isEmpty()) {
            LinearLayout empty = verticalCard();
            empty.addView(label("No saved events on this date.", 13, MUTED, false));
            appendCard(monthlyLayout, empty, 8);
        }
        for (AcademicEvent event : selectedEvents) {
            LinearLayout detail = verticalCard();
            detail.addView(label(event.title, 15, eventColor(event), true));
            detail.addView(label(event.startDate.equals(event.endDate) ? displayDate(event.startDate) : displayDate(event.startDate) + " – " + displayDate(event.endDate), 12, INK, false));
            detail.addView(label(event.session, 11, MUTED, false));
            appendCard(monthlyLayout, detail, 8);
        }
        for (AssignmentDeadline assignment : selectedAssignments) {
            appendCard(monthlyLayout, assignmentCard(assignment, false), 8);
        }
        if (assignmentReadFailed) {
            appendCard(monthlyLayout, label("Unable to load assignments. Open Tasks to check your deadlines.", 12, RED, false), 8);
        }
        // Show the whole month's activities without requiring a tap on every day.
        Calendar lastDay = (Calendar) shownMonth.clone();
        lastDay.set(Calendar.DAY_OF_MONTH, days);
        String monthStart = iso(shownMonth), monthEnd = iso(lastDay);
        ArrayList<AcademicEvent> monthEvents = new ArrayList<>();
        for (AcademicEvent event : currentEvents) {
            if (event.startDate.compareTo(monthEnd) <= 0 && event.endDate.compareTo(monthStart) >= 0)
                monthEvents.add(event);
        }
        monthEvents.sort(Comparator.comparing((AcademicEvent e) -> e.startDate));
        ArrayList<AssignmentDeadline> monthAssignments = new ArrayList<>();
        for (AssignmentDeadline assignment : assignmentDeadlines) {
            if (assignment.date.compareTo(monthStart) >= 0 && assignment.date.compareTo(monthEnd) <= 0)
                monthAssignments.add(assignment);
        }
        appendCard(monthlyLayout, label("This Month (" + (monthEvents.size() + monthAssignments.size()) + ")", 16, INK, true), 16);
        LinearLayout overview = new LinearLayout(this);
        overview.setOrientation(LinearLayout.VERTICAL);
        appendCard(monthlyLayout, overview, 6);
        renderMonthlyOverview(overview, monthEvents, monthAssignments);
    }

    private static int assignmentCategory(AssignmentDeadline task) {
        if (task.completed) return 2;
        return "Overdue".equals(task.status) ? 0 : 1;
    }

    private static int academicCategory(AcademicEvent event) {
        if (isHoliday(event)) return 3;
        String title = event.title.toLowerCase(Locale.ENGLISH);
        if (title.contains("exam")) return 4;
        if (title.contains("study")) return 5;
        if (title.contains("break") || title.contains("short semester")) return 6;
        if (title.contains("lecture") || title.contains("registration")) return 7;
        return 8;
    }

    private void renderMonthlyOverview(LinearLayout parent,
                                       ArrayList<AcademicEvent> monthEvents,
                                       ArrayList<AssignmentDeadline> monthAssignments) {
        parent.removeAllViews();
        int[] counts = new int[MONTH_CATEGORIES.length];
        for (AssignmentDeadline task : monthAssignments) counts[assignmentCategory(task)]++;
        for (AcademicEvent event : monthEvents) counts[academicCategory(event)]++;
        int total = monthEvents.size() + monthAssignments.size();
        String[] options = new String[MONTH_CATEGORIES.length + 1];
        options[0] = "All categories (" + total + ")";
        for (int i = 0; i < MONTH_CATEGORIES.length; i++) {
            options[i + 1] = MONTH_CATEGORIES[i] + " (" + counts[i] + ")";
        }

        // A single filter button avoids a long row of tabs on small screens.
        TextView filter = label("Filter: " + options[monthFilter + 1] + "  ▾", 14, BLUE, true);
        filter.setGravity(android.view.Gravity.CENTER_VERTICAL);
        filter.setPadding(dp(12), dp(10), dp(12), dp(10));
        filter.setMinHeight(dp(48));
        filter.setBackground(rounded(Color.WHITE, 10));
        filter.setFocusable(true);
        filter.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setTitle("Filter monthly events")
                .setSingleChoiceItems(options, monthFilter + 1, (dialog, which) -> {
                    monthFilter = which - 1;
                    dialog.dismiss();
                    renderMonthlyOverview(parent, monthEvents, monthAssignments);
                })
                .setNegativeButton("Cancel", null).show());
        appendCard(parent, filter, 0);

        if (total == 0 || (monthFilter >= 0 && counts[monthFilter] == 0)) {
            LinearLayout empty = verticalCard();
            empty.addView(label(monthFilter < 0 ? "No saved events this month."
                    : "No " + MONTH_CATEGORIES[monthFilter].toLowerCase(Locale.ENGLISH)
                    + " this month.", 13, MUTED, false));
            appendCard(parent, empty, 8);
            return;
        }
        if (monthFilter >= 0) {
            // A chosen category opens directly, in chronological order.
            appendMonthlyCategoryItems(parent, monthFilter, monthEvents, monthAssignments);
            return;
        }

        appendCard(parent, label("Tap a category to view its events.", 12, MUTED, false), 8);
        // All categories are collapsed initially; no more long mixed list.
        // Only show non-empty categories, while the filter menu shows all counts.
        for (int i = 0; i < MONTH_CATEGORIES.length; i++) {
            if (counts[i] == 0) continue;
            final int category = i;
            final String heading = MONTH_CATEGORIES[i] + " (" + counts[i] + ")";
            int color = MONTH_CATEGORY_COLORS[i];
            TextView section = label(heading + (expandedCategories[i] ? "  ▴" : "  ▾"), 14, color, true);
            section.setGravity(android.view.Gravity.CENTER_VERTICAL);
            section.setPadding(dp(12), dp(10), dp(12), dp(10));
            section.setMinHeight(dp(48));
            section.setFocusable(true);
            section.setBackground(rounded(eventTint(color), 10));
            appendCard(parent, section, 8);
            LinearLayout items = new LinearLayout(this);
            items.setOrientation(LinearLayout.VERTICAL);
            items.setVisibility(expandedCategories[i] ? View.VISIBLE : View.GONE);
            appendCard(parent, items, 0);
            appendMonthlyCategoryItems(items, i, monthEvents, monthAssignments);
            section.setOnClickListener(v -> {
                expandedCategories[category] = !expandedCategories[category];
                items.setVisibility(expandedCategories[category] ? View.VISIBLE : View.GONE);
                section.setText(heading + (expandedCategories[category] ? "  ▴" : "  ▾"));
            });
        }
    }

    private void appendMonthlyCategoryItems(LinearLayout parent, int category,
                                            ArrayList<AcademicEvent> monthEvents,
                                            ArrayList<AssignmentDeadline> monthAssignments) {
        // Source arrays are already sorted by date/deadline, and categories
        // are mutually exclusive, so each event appears exactly once.
        for (AssignmentDeadline task : monthAssignments) {
            if (assignmentCategory(task) == category) appendCard(parent, assignmentCard(task, true), 6);
        }
        for (AcademicEvent event : monthEvents) {
            if (academicCategory(event) != category) continue;
            LinearLayout item = verticalCard();
            item.addView(label(event.title, 14, eventColor(event), true));
            item.addView(label(event.startDate.equals(event.endDate) ? displayDate(event.startDate)
                    : displayDate(event.startDate) + " – " + displayDate(event.endDate), 12, INK, false));
            appendCard(parent, item, 6);
        }
    }

    private void showDebug() {
        TextView text = new TextView(this);
        text.setPadding(dp(16), dp(12), dp(16), dp(12));
        text.setText(rawDebug.isEmpty() ? "No OCR text found." : rawDebug);
        text.setTextIsSelectable(true);
        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(text);
        new AlertDialog.Builder(this).setTitle("Calendar OCR Text").setView(scroll)
                .setNegativeButton("Close", null)
                .setPositiveButton("Share", (d, w) -> {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, rawDebug);
                    startActivity(Intent.createChooser(share, "Share OCR text"));
                }).show();
    }

    private int dp(float n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }
    private GradientDrawable rounded(int color, int radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color); drawable.setCornerRadius(dp(radius)); return drawable;
    }
    @Override protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }
}
