package com.example.s_helper;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Locale;

public class TimetableSubjectAdapter
        extends ArrayAdapter<String> {

    private final LinkedHashMap<String, String> subjects;

    public TimetableSubjectAdapter(
            Context context,
            ArrayList<String> courseCodes,
            LinkedHashMap<String, String> subjects) {

        super(
                context,
                R.layout.item_timetable_subject,
                courseCodes);

        this.subjects = subjects;
    }

    @Override
    public View getView(
            int position,
            View convertView,
            ViewGroup parent) {

        if (convertView == null) {

            convertView =
                    LayoutInflater.from(getContext())
                            .inflate(
                                    R.layout.item_timetable_subject,
                                    parent,
                                    false);
        }

        TextView tvSubjectName =
                convertView.findViewById(
                        R.id.tvSelectionSubjectName);

        TextView tvCourseCode =
                convertView.findViewById(
                        R.id.tvSelectionCourseCode);

        String courseCode = getItem(position);

        String subjectName = subjects.get(courseCode);

        if (subjectName == null) {

            subjectName = "";
        }

        tvSubjectName.setText(
                subjectName.toUpperCase(Locale.ENGLISH));

        tvCourseCode.setText(courseCode);

        return convertView;
    }
}