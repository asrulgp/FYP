package com.example.s_helper;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.TextView;

import java.util.ArrayList;

public class TimetableAdapter extends ArrayAdapter<TimetableClass> {

    private final Context context;
    private final OnTimetableListener listener;

    public interface OnTimetableListener {
        void onEditClick(TimetableClass timetableClass);
    }

    public TimetableAdapter(
            Context context,
            ArrayList<TimetableClass> timetableList,
            OnTimetableListener listener) {

        super(context, 0, timetableList);

        this.context = context;
        this.listener = listener;
    }

    @Override
    public View getView(
            int position,
            View convertView,
            ViewGroup parent) {

        if (convertView == null) {

            convertView = LayoutInflater.from(context)
                    .inflate(
                            R.layout.item_class,
                            parent,
                            false);
        }

        TimetableClass timetableClass = getItem(position);

        TextView tvSubjectName =
                convertView.findViewById(R.id.tvSubjectName);

        TextView tvCourseCode =
                convertView.findViewById(R.id.tvCourseCode);

        TextView tvClassTime =
                convertView.findViewById(R.id.tvClassTime);

        TextView tvClassroom =
                convertView.findViewById(R.id.tvClassroom);

        ImageButton btnEditClass =
                convertView.findViewById(R.id.btnEditClass);

        if (timetableClass != null) {

            // Subject name
            tvSubjectName.setText(
                    removeTeachingHours(timetableClass.subject)
            );

            // Course code
            tvCourseCode.setText(timetableClass.courseCode);

            // Class time
            tvClassTime.setText(
                    timetableClass.startTime
                            + " - "
                            + timetableClass.endTime);

            // Classroom
            tvClassroom.setText(
                    "Room: " + timetableClass.room);

            // Edit button
            if (listener == null) {

                btnEditClass.setVisibility(View.GONE);

                btnEditClass.setOnClickListener(null);

            } else {

                btnEditClass.setVisibility(View.VISIBLE);

                btnEditClass.setOnClickListener(v ->
                        listener.onEditClick(timetableClass));
            }
        }

        return convertView;
    }
    private String removeTeachingHours(String subject) {

        if (subject == null) {
            return "";
        }

        String cleaned = subject.trim();

        // Remove teaching-hour formats:
        // (2L:2P), (2L: 2P), [2L:3P]
        // Also handles OCR mistakes such as I2L:3P]

        cleaned = cleaned.replaceAll(
                "(?i)\\s*(?:\\[|\\(|\\{|I|l)?\\s*"
                        + "\\d+\\s*[LPT]"
                        + "(?:\\s*[:/,;]\\s*\\d+\\s*[LPT])*"
                        + "\\s*(?:\\]|\\)|\\})?\\s*$",
                ""
        );

        // Remove numerical formats:
        // [1:3], (2:2), [1/3]

        cleaned = cleaned.replaceAll(
                "\\s*(?:\\[|\\(|\\{)?\\s*"
                        + "\\d+\\s*[:/]\\s*\\d+"
                        + "\\s*(?:\\]|\\)|\\})?\\s*$",
                ""
        );

        return cleaned.trim();
    }
}