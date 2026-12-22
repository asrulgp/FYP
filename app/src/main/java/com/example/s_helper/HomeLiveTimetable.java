package com.example.s_helper;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Home-only view of the confirmed timetable. Does not modify saved classes. */
public final class HomeLiveTimetable {
    private static final TimeZone MYT = TimeZone.getTimeZone("Asia/Kuala_Lumpur");
    private static final int GREEN = Color.rgb(27, 125, 79);
    private static final int BLUE = Color.rgb(8, 102, 220);
    private static final int GREY = Color.rgb(101, 117, 139);
    private static final int DARK = Color.rgb(23, 43, 69);
    private static final Pattern TIME = Pattern.compile("(?i)^(\\d{1,2}):([0-5]\\d)\\s*([AP]M)$");
    private final Context context;
    private final ListView list;
    private final TextView date;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayList<Row> rows = new ArrayList<>();
    private final BaseAdapter adapter;
    private boolean running;
    private SharedPreferences timetablePreferences;
    private final SharedPreferences.OnSharedPreferenceChangeListener timetableListener =
            (prefs, key) -> {
                if (running && ("timetable".equals(key) || "selectedSemester".equals(key)
                        || TimetableStore.SYNC_STATUS.equals(key))) refresh();
            };
    private String previousOrder = "";

    public HomeLiveTimetable(Context context, ListView list, TextView date) {
        this.context = context;
        this.list = list;
        this.date = date;
        adapter = new BaseAdapter() {
            @Override public int getCount() { return rows.size(); }
            @Override public Object getItem(int p) { return rows.get(p); }
            @Override public long getItemId(int p) { return p; }
            @Override public boolean isEnabled(int p) { return true; }
            @Override public View getView(int p, View convertView, ViewGroup parent) {
                return makeCard(rows.get(p));
            }
        };
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!running) return;
            refresh();
            // Align with the next minute so class changes appear promptly.
            long delay = 60000L - (System.currentTimeMillis() % 60000L);
            handler.postDelayed(this, delay);
        }
    };

    public void start() {
        stop();
        TimetableStore.start(context);
        timetablePreferences = TimetableStore.preferences(context);
        timetablePreferences.registerOnSharedPreferenceChangeListener(timetableListener);
        running = true;
        tick.run();
    }

    public void stop() {
        running = false;
        if (timetablePreferences != null)
            timetablePreferences.unregisterOnSharedPreferenceChangeListener(timetableListener);
        handler.removeCallbacks(tick);
    }

    private void refresh() {
        Calendar now = Calendar.getInstance(MYT);
        int minute = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        SimpleDateFormat dayFormat = new SimpleDateFormat("EEEE", Locale.ENGLISH);
        dayFormat.setTimeZone(MYT);
        String today = dayFormat.format(now.getTime());
        SimpleDateFormat dateFormat = new SimpleDateFormat("EEEE, dd MMMM yyyy", Locale.ENGLISH);
        dateFormat.setTimeZone(MYT);
        date.setText(dateFormat.format(now.getTime()));

        String raw = TimetableStore.selectedText(context);
        ArrayList<Session> sessions = parse(raw, today);
        Collections.sort(sessions, (a, b) -> Integer.compare(a.start, b.start));
        ArrayList<Row> updated = new ArrayList<>();
        if (raw.trim().isEmpty()) {
            if (TimetableStore.ERROR.equals(TimetableStore.syncStatus(context))) {
                updated.add(Row.message("Unable to sync timetable", "Check your connection and reopen Home."));
            } else if (!TimetableStore.hasSnapshot(context)) {
                updated.add(Row.message("Loading timetable", "Waiting for Firebase"));
            } else {
                updated.add(Row.message("No timetable uploaded", "Open Timetable to confirm your schedule."));
            }
        } else if (sessions.isEmpty()) {
            updated.add(Row.message("No scheduled classes today", "Check Timetable for your weekly schedule."));
        } else {
            // Current first, then nearest upcoming, then later classes, then ended classes.
            for (Session s : sessions) {
                if (s.start <= minute && minute < s.end) {
                    updated.add(new Row(s, "CURRENT CLASS", "Ends in " + duration(s.end - minute), 0));
                }
            }
            boolean hasCurrent = !updated.isEmpty();
            boolean nextFound = false;
            for (Session s : sessions) {
                if (s.start > minute) {
                    if (!nextFound) {
                        updated.add(new Row(s, "NEXT CLASS", "Starts in " + duration(s.start - minute), 1));
                        nextFound = true;
                    } else {
                        updated.add(new Row(s, "UPCOMING", "Starts at " + s.startLabel, 2));
                    }
                }
            }
            if (!hasCurrent && !nextFound) {
                updated.add(Row.message("No more classes today", "All scheduled class times have ended."));
            } else if (!hasCurrent) {
                // Next class remains first; no unnecessary extra card occupying the dashboard.
                Row next = updated.get(0);
                next.detail = "Free now • " + next.detail;
            }
            for (Session s : sessions) {
                if (s.end <= minute) updated.add(new Row(s, "ENDED", "Scheduled time ended", 3));
            }
        }
        StringBuilder order = new StringBuilder();
        for (Row r : updated) {
            order.append(r.label).append('|');
            if (r.session != null) order.append(r.session.code).append('|').append(r.session.start).append('|').append(r.session.end).append('|').append(r.session.room);
            order.append('\n');
        }
        boolean changedOrder = !order.toString().equals(previousOrder);
        previousOrder = order.toString();
        rows.clear();
        rows.addAll(updated);
        if (list.getAdapter() != adapter) list.setAdapter(adapter);
        else adapter.notifyDataSetChanged();
        if (changedOrder) list.setSelection(0);
    }

    private static ArrayList<Session> parse(String raw, String today) {
        ArrayList<Session> result = new ArrayList<>();
        String day = "", subject = "", code = "", time = "";
        for (String original : raw.split("\\r?\\n")) {
            String line = original.trim();
            if (line.matches("(?i)MONDAY|TUESDAY|WEDNESDAY|THURSDAY|FRIDAY|SATURDAY|SUNDAY")) {
                day = line; subject = ""; code = ""; time = "";
                continue;
            }
            if (!day.equalsIgnoreCase(today)) continue;
            if (line.startsWith("Subject:")) subject = line.substring(8).trim();
            else if (line.startsWith("Course:")) code = line.substring(7).trim();
            else if (line.startsWith("Time:")) time = line.substring(5).trim();
            else if (line.startsWith("Room:")) {
                String room = line.substring(5).trim();
                String[] times = time.split("\\s*[-–—]\\s*", -1);
                if (times.length == 2 && !code.isEmpty()) {
                    int start = minutes(times[0]);
                    int end = minutes(times[1]);
                    if (start >= 0 && end > start) {
                        // Keep this card compact: teaching hours stay in the full Timetable page.
                        String title = subject.replaceFirst("\\s*\\[[^\\]]+\\]\\s*$", "").trim();
                        result.add(new Session(title.isEmpty() ? code : title, code, room.isEmpty() ? "Not specified" : room,
                                times[0].trim(), times[1].trim(), start, end));
                    }
                }
                subject = ""; code = ""; time = "";
            }
        }
        return result;
    }

    static int minutes(String value) {
        Matcher m = TIME.matcher(value.trim());
        if (!m.matches()) return -1;
        int h = Integer.parseInt(m.group(1));
        if (h < 1 || h > 12) return -1;
        return (h % 12 + (m.group(3).equalsIgnoreCase("PM") ? 12 : 0)) * 60 + Integer.parseInt(m.group(2));
    }

    private static String duration(int minutes) {
        int h = minutes / 60, m = minutes % 60;
        return h == 0 ? m + " min" : h + "h" + (m == 0 ? "" : " " + m + "m");
    }

    private View makeCard(Row row) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(dp(2), dp(2), dp(2), dp(5));
        outer.setLayoutParams(new android.widget.AbsListView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(11), dp(8), dp(11), dp(8));
        boolean current = row.kind == 0;
        boolean next = row.kind == 1;
        int accent = current ? Color.WHITE : next ? BLUE : GREY;
        int bodyColor = current ? Color.WHITE : row.kind == 3 ? GREY : DARK;
        int fill = current ? Color.rgb(22, 115, 69)
                : next ? Color.rgb(226, 240, 255)
                : row.kind == 3 ? Color.rgb(241, 244, 247) : Color.WHITE;
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(fill);
        bg.setCornerRadius(dp(10));
        bg.setStroke(dp(current ? 2 : 1), current ? Color.rgb(15, 91, 53)
                : next ? BLUE : Color.rgb(218, 230, 240));
        card.setBackground(bg);
        outer.addView(card, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        String heading = row.session == null ? row.label : row.label + "  •  " + row.session.code;
        card.addView(text(current ? "● " + heading : heading, current ? 12 : 11, accent, true));
        if (row.session != null) {
            Session s = row.session;
            card.addView(text(s.subject, current ? 14 : 13, bodyColor, true));
            card.addView(text(s.startLabel + " – " + s.endLabel + "  •  Room: " + s.room, 11, bodyColor, false));
            card.addView(text(row.detail, current ? 12 : 11, accent, true));
        } else {
            card.addView(text(row.detail, 12, DARK, false));
        }
        return outer;
    }

    private TextView text(String value, float size, int color, boolean bold) {
        TextView t = new TextView(context);
        t.setText(value);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        t.setPadding(0, dp(1), 0, dp(1));
        return t;
    }
    private int dp(float value) { return Math.round(value * context.getResources().getDisplayMetrics().density); }

    private static final class Session {
        final String subject, code, room, startLabel, endLabel;
        final int start, end;
        Session(String subject, String code, String room, String startLabel, String endLabel, int start, int end) {
            this.subject = subject; this.code = code; this.room = room; this.startLabel = startLabel; this.endLabel = endLabel; this.start = start; this.end = end;
        }
    }
    private static final class Row {
        final Session session;
        final String label;
        String detail;
        final int kind;
        Row(Session session, String label, String detail, int kind) { this.session = session; this.label = label; this.detail = detail; this.kind = kind; }
        static Row message(String label, String detail) { return new Row(null, label, detail, 2); }
    }
}
