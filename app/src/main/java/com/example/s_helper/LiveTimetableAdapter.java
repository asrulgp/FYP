package com.example.s_helper;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Live status for the selected weekday, without changing timetable storage. */
public final class LiveTimetableAdapter extends BaseAdapter {
    private static final TimeZone MYT = TimeZone.getTimeZone("Asia/Kuala_Lumpur");
    private static final Pattern TIME = Pattern.compile("(?i)^(\\d{1,2}):([0-5]\\d)\\s*([AP]M)$");
    private static final int GREEN = Color.rgb(6, 115, 69);
    private static final int BORDER = Color.rgb(215, 227, 237);
    private static final int GREY = Color.rgb(85, 101, 121);
    private static final int DARK = Color.rgb(23, 43, 69);

    public interface EditListener { void onEdit(TimetableClass item); }

    private final Context context;
    private final int dayIndex;
    private final String dayName;
    private final TextView heading;
    private final EditListener listener;
    private final ArrayList<TimetableClass> original;
    private final ArrayList<TimetableClass> visible = new ArrayList<>();
    private int nowMinutes;
    private int nextStart = Integer.MAX_VALUE;
    private boolean isToday;
    private boolean hasCurrent;

    public LiveTimetableAdapter(Context context, ArrayList<TimetableClass> classes,
                                int dayIndex, String dayName, TextView heading,
                                EditListener listener) {
        this.context = context;
        this.original = new ArrayList<>(classes);
        this.dayIndex = dayIndex;
        this.dayName = dayName;
        this.heading = heading;
        this.listener = listener;
        refresh();
    }

    // The existing timetable has Monday-Friday tabs only.
    private static int weekdayIndex(Calendar calendar) {
        int day = calendar.get(Calendar.DAY_OF_WEEK);
        return day >= Calendar.MONDAY && day <= Calendar.FRIDAY
                ? day - Calendar.MONDAY : -1;
    }

    public static int defaultDay() {
        int day = weekdayIndex(Calendar.getInstance(MYT));
        return day < 0 ? 0 : day; // Monday preview on weekends.
    }

    static int minutes(String value) {
        if (value == null) return -1;
        Matcher m = TIME.matcher(value.trim());
        if (!m.matches()) return -1;
        int hour = Integer.parseInt(m.group(1));
        if (hour < 1 || hour > 12) return -1;
        return (hour % 12) * 60 + Integer.parseInt(m.group(2))
                + ("PM".equalsIgnoreCase(m.group(3)) ? 720 : 0);
    }

    private boolean valid(TimetableClass c) {
        return c != null && minutes(c.startTime) >= 0
                && minutes(c.endTime) > minutes(c.startTime);
    }

    public void refresh() {
        Calendar now = Calendar.getInstance(MYT);
        int actualDay = weekdayIndex(now);
        isToday = dayIndex == actualDay;
        nowMinutes = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        nextStart = Integer.MAX_VALUE;
        hasCurrent = false;
        visible.clear();
        for (TimetableClass c : original) {
            if (c == null) continue;
            visible.add(c);
            if (!isToday || !valid(c)) continue;
            int start = minutes(c.startTime), end = minutes(c.endTime);
            if (start <= nowMinutes && nowMinutes < end) hasCurrent = true;
            if (start > nowMinutes) nextStart = Math.min(nextStart, start);
        }
        Collections.sort(visible, (a, b) -> {
            int rank = Integer.compare(rank(a), rank(b));
            if (rank != 0) return rank;
            return Integer.compare(minutes(a.startTime), minutes(b.startTime));
        });
        String title = dayName + "'s Classes (" + visible.size() + ")";
        if (isToday) {
            title += " • Today";
            if (!hasCurrent && nextStart == Integer.MAX_VALUE && !visible.isEmpty()) {
                boolean allValid = true;
                for (TimetableClass c : visible) if (!valid(c)) allValid = false;
                if (allValid) title += "\nAll scheduled classes ended";
            }
        } else if (actualDay < 0) {
            title += "\nWeekend • Weekday preview";
        }
        heading.setText(title);
        notifyDataSetChanged();
    }

    // Current, next, later, ended, invalid. Non-today tabs remain chronological.
    private int rank(TimetableClass c) {
        if (!valid(c)) return 4;
        if (!isToday) return 0;
        int start = minutes(c.startTime), end = minutes(c.endTime);
        if (start <= nowMinutes && nowMinutes < end) return 0;
        if (start == nextStart && start > nowMinutes) return 1;
        if (start > nowMinutes) return 2;
        return 3;
    }

    @Override public int getCount() { return Math.max(1, visible.size()); }
    @Override public Object getItem(int p) { return visible.isEmpty() ? null : visible.get(p); }
    @Override public long getItemId(int p) { return p; }
    @Override public boolean isEnabled(int p) { return !visible.isEmpty(); }

    @Override
    public View getView(int p, View recycled, ViewGroup parent) {
        TimetableClass c = (TimetableClass) getItem(p);
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(13), dp(10), dp(13), dp(10));
        card.setBackground(background(Color.WHITE, BORDER));

        if (c == null) {
            card.addView(label("No classes scheduled for " + dayName + ".", 14, GREY, false));
            return card;
        }

        int state = rank(c);
        addStatusHeader(card, c, state);
        int textColor = state == 3 || state == 4 ? GREY : DARK;

        LinearLayout line = new LinearLayout(context);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);

        // Keep space for the edit action even when the subject wraps.
        LinearLayout info = new LinearLayout(context);
        info.setOrientation(LinearLayout.VERTICAL);
        info.setPadding(0, 0, dp(6), 0);
        info.addView(label(c.getFullSubject(), 15, textColor, true));

        TextView time = label(c.startTime + " – " + c.endTime, 13, textColor, false);
        time.setPadding(0, dp(3), 0, dp(3));
        info.addView(time);

        String code = c.courseCode == null ? "" : c.courseCode.trim();
        String room = c.room == null ? "" : c.room.trim();
        String meta = code;
        if (!room.isEmpty()) {
            meta += (code.isEmpty() ? "" : "   •   ") + "Room: " + room;
        }
        if (!meta.isEmpty()) info.addView(label(meta, 12, GREY, false));

        line.addView(info, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        line.addView(editButton(c), new LinearLayout.LayoutParams(dp(48), dp(48)));
        card.addView(line);
        return card;
    }

    // Only the current class uses green. Other days have no live status.
    private void addStatusHeader(LinearLayout card, TimetableClass c, int state) {
        String status;
        String detail = "";
        if (state == 4) {
            status = "CHECK CLASS TIME";
        } else if (!isToday) {
            return;
        } else if (state == 0) {
            status = "● CURRENT CLASS";
            detail = "Ends in " + duration(minutes(c.endTime) - nowMinutes);
        } else if (state == 1) {
            status = "NEXT CLASS";
            detail = (hasCurrent ? "" : "Free now • ")
                    + "Starts in " + duration(minutes(c.startTime) - nowMinutes);
        } else if (state == 2) {
            status = "UPCOMING";
        } else {
            status = "ENDED";
        }

        boolean current = state == 0;
        boolean next = state == 1;
        int statusColor = current ? GREEN : next ? DARK : GREY;
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, 0, 0, dp(5));
        TextView tag = label(status, current ? 12 : 11, statusColor, current || next);
        if (detail.isEmpty()) {
            header.addView(tag);
        } else {
            // Both sides can wrap on narrow screens or with large system fonts.
            header.addView(tag, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView timer = label(detail, 12, current ? GREEN : GREY, current);
            timer.setGravity(Gravity.END);
            timer.setPaddingRelative(dp(6), 0, 0, 0);
            header.addView(timer, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.3f));
        }
        card.addView(header);
    }

    private ImageButton editButton(TimetableClass c) {
        ImageButton edit = new ImageButton(context);
        TypedValue feedback = new TypedValue();
        if (context.getTheme().resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, feedback, true)
                && feedback.resourceId != 0) {
            edit.setBackgroundResource(feedback.resourceId);
        } else {
            edit.setBackgroundColor(Color.TRANSPARENT);
        }
        edit.setImageResource(android.R.drawable.ic_menu_edit);
        edit.setScaleType(ImageView.ScaleType.FIT_CENTER);
        edit.setPadding(dp(13), dp(13), dp(13), dp(13));
        edit.setColorFilter(GREY);
        edit.setContentDescription("Edit " + c.subject);
        edit.setOnClickListener(v -> {
            if (listener != null) listener.onEdit(c);
        });
        return edit;
    }

    private String duration(int minutes) {
        int hours = minutes / 60, rest = minutes % 60;
        if (hours == 0) return rest + " min";
        return hours + "h" + (rest == 0 ? "" : " " + rest + "m");
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(context);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable background(int fill, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fill);
        drawable.setCornerRadius(dp(10));
        drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private int dp(float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}