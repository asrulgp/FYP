package com.example.s_helper;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Locale;
import java.util.TreeMap;

/** Horizontal GPA and CGPA comparison for confirmed semester results. */
public class PerformanceTrendView extends View {
    private static final int BLUE = Color.parseColor("#0866DC");
    private static final int GREEN = Color.parseColor("#26965D");
    private static final int DARK = Color.parseColor("#172B45");
    private static final int GREY = Color.parseColor("#65758B");
    private static final int TRACK = Color.parseColor("#EDF2F7");
    private static final int GRID = Color.parseColor("#E3EAF2");
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TreeMap<Integer, double[]> values = new TreeMap<>();

    public PerformanceTrendView(Context context) { this(context, null); }
    public PerformanceTrendView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }
    public PerformanceTrendView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription("No saved semester results.");
    }

    public void setResults(ArrayList<JSONObject> results) {
        values.clear();
        if (results != null) {
            for (JSONObject record : results) {
                if (record == null) continue;
                int semester = record.optInt("semester", 0);
                double gpa = record.optDouble("gpa", Double.NaN);
                double cgpa = record.optDouble("cgpa", Double.NaN);
                if (semester >= 1 && semester <= 6 && valid(gpa) && valid(cgpa)) {
                    values.put(semester, new double[]{gpa, cgpa});
                }
            }
        }
        StringBuilder description = new StringBuilder("Academic performance trend. ");
        if (values.isEmpty()) description.append("No saved semester results.");
        for (int semester : values.keySet()) {
            double[] v = values.get(semester);
            description.append(String.format(Locale.ENGLISH,
                    "Semester %d: GPA %.2f, CGPA %.2f. ", semester, v[0], v[1]));
        }
        setContentDescription(description.toString());
        requestLayout();
        invalidate();
    }

    private boolean valid(double v) { return v >= 0 && v <= 4; }
    private float dp(float n) { return n * getResources().getDisplayMetrics().density; }
    private float sp(float n) { return n * getResources().getDisplayMetrics().scaledDensity; }
    private boolean sameSeries() {
        for (double[] v : values.values()) if (Math.abs(v[0] - v[1]) > 0.000001) return false;
        return true;
    }
    private int rowCount() { return values.isEmpty() ? 0 : values.lastKey() - values.firstKey() + 1; }
    private float rowHeight(boolean same) {
        return Math.max(dp(same ? 35 : 49), sp(12) * (same ? 2.5f : 3.8f));
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        float preferred = values.isEmpty() ? dp(120) :
                Math.max(dp(42), sp(12) + dp(22)) + rowCount() * rowHeight(sameSeries())
                        + Math.max(dp(30), sp(10) + dp(17));
        setMeasuredDimension(resolveSize(Math.round(dp(320)), widthSpec),
                resolveSize(Math.round(preferred), heightSpec));
    }

    private void textStyle(int color, float size, Paint.Align align, boolean bold) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        paint.setTextSize(sp(size));
        paint.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
        paint.setTextAlign(align);
    }
    private void text(Canvas c, String s, float x, float centerY, int color,
                      float size, Paint.Align align, boolean bold) {
        textStyle(color, size, align, bold);
        Paint.FontMetrics fm = paint.getFontMetrics();
        c.drawText(s, x, centerY - (fm.ascent + fm.descent) / 2f, paint);
    }
    private void round(Canvas c, float left, float top, float right, float bottom,
                       float radius, int color) {
        if (right <= left || bottom <= top) return;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        c.drawRoundRect(new RectF(left, top, right, bottom), radius, radius, paint);
    }
    private float legendWidth(String label) {
        textStyle(DARK, 11, Paint.Align.LEFT, true);
        return dp(20) + paint.measureText(label);
    }
    private void legend(Canvas c, String label, float x, float y, int color) {
        round(c, x, y - dp(4), x + dp(14), y + dp(4), dp(3), color);
        text(c, label, x + dp(20), y, DARK, 11, Paint.Align.LEFT, true);
    }
    private void bar(Canvas c, double value, float left, float right, float centerY,
                     float height, int color) {
        float top = centerY - height / 2, bottom = centerY + height / 2;
        round(c, left, top, right, bottom, height / 2, TRACK);
        float end = left + (right - left) * (float)(value / 4.0);
        round(c, left, top, end, bottom, height / 2, color);
        text(c, String.format(Locale.ENGLISH, "%.2f", value), right + dp(7),
                centerY, color, 11, Paint.Align.LEFT, true);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        round(canvas, 0, 0, w, h, dp(12), Color.WHITE);
        if (values.isEmpty()) {
            text(canvas, "No semester results yet", w / 2, h / 2 - dp(9), DARK, 13, Paint.Align.CENTER, true);
            text(canvas, "Upload a final result PDF to begin.", w / 2, h / 2 + dp(13), GREY, 11, Paint.Align.CENTER, false);
            return;
        }
        boolean same = sameSeries();
        float legendY = Math.max(dp(19), sp(12));
        float top = legendY + dp(15) + sp(10) / 2;
        float bottom = h - Math.max(dp(27), sp(10) + dp(14));
        textStyle(DARK, 11, Paint.Align.LEFT, true);
        float left = dp(12) + paint.measureText("Semester 6") + dp(10);
        float labelWidth = paint.measureText("4.00");
        float right = w - dp(19) - labelWidth;
        if (right - left < dp(32) || bottom <= top) return;

        if (same) {
            String label = "GPA = CGPA";
            legend(canvas, label, (w - legendWidth(label)) / 2, legendY, BLUE);
        } else {
            float total = legendWidth("GPA") + dp(22) + legendWidth("CGPA");
            float start = (w - total) / 2;
            legend(canvas, "GPA", start, legendY, BLUE);
            legend(canvas, "CGPA", start + legendWidth("GPA") + dp(22), legendY, GREEN);
        }

        float row = (bottom - top) / rowCount();
        for (int tick = 0; tick <= 4; tick++) {
            float x = left + (right - left) * tick / 4f;
            paint.setColor(GRID);
            paint.setStrokeWidth(dp(0.8f));
            canvas.drawLine(x, top, x, bottom, paint);
            text(canvas, String.valueOf(tick), x, bottom + dp(13), GREY, 10, Paint.Align.CENTER, false);
        }
        int first = values.firstKey(), last = values.lastKey();
        for (int sem = first; sem <= last; sem++) {
            float cy = top + (sem - first + 0.5f) * row;
            text(canvas, "Semester " + sem, dp(12), cy, DARK, 11, Paint.Align.LEFT, true);
            double[] v = values.get(sem);
            if (v == null) {
                text(canvas, "No result", left + dp(5), cy, GREY, 10, Paint.Align.LEFT, false);
            } else if (same) {
                bar(canvas, v[0], left, right, cy, Math.min(dp(16), row * 0.55f), BLUE);
            } else {
                float offset = Math.min(dp(10), row / 4f);
                float barHeight = Math.min(dp(10), row * 0.25f);
                bar(canvas, v[0], left, right, cy - offset, barHeight, BLUE);
                bar(canvas, v[1], left, right, cy + offset, barHeight, GREEN);
            }
        }
    }
}
