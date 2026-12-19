package com.example.s_helper;

import android.content.Context;
import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Locale;

public class SubjectResultAdapter
        extends ArrayAdapter<SubjectResultClass> {

    // Edit subject listener

    public interface OnSubjectEditListener {

        void onEditClick(SubjectResultClass subject);
    }

    private OnSubjectEditListener listener;

    public SubjectResultAdapter(
            Context context,
            ArrayList<SubjectResultClass> subjects,
            OnSubjectEditListener listener) {

        super(
                context,
                R.layout.item_subject_result,
                subjects);

        this.listener = listener;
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
                                    R.layout.item_subject_result,
                                    parent,
                                    false);
        }

        SubjectResultClass subject =
                getItem(position);

        if (subject == null) {

            return convertView;
        }

        // Connect XML components

        View viewGradeIndicator =
                convertView.findViewById(
                        R.id.viewGradeIndicator);

        TextView tvSubjectName =
                convertView.findViewById(
                        R.id.tvResultSubjectName);

        TextView tvCourseCode =
                convertView.findViewById(
                        R.id.tvResultCourseCode);

        TextView tvCreditHours =
                convertView.findViewById(
                        R.id.tvResultCreditHours);

        TextView tvGradePoint =
                convertView.findViewById(
                        R.id.tvResultGradePoint);

        TextView tvCreditPoints =
                convertView.findViewById(
                        R.id.tvResultCreditPoints);

        TextView tvGrade =
                convertView.findViewById(
                        R.id.tvResultGrade);

        LinearLayout layoutGrade =
                convertView.findViewById(
                        R.id.layoutGrade);

        ImageButton btnEditSubject =
                convertView.findViewById(
                        R.id.btnEditSubject);

        // Display subject information

        tvSubjectName.setText(
                subject.subjectName);

        tvCourseCode.setText(
                subject.courseCode);

        tvCreditHours.setText(
                "Credit Hours: "
                        + subject.creditHours);

        tvGradePoint.setText(
                String.format(
                        Locale.ENGLISH,
                        "Grade Point: %.2f",
                        subject.gradePoint));

        tvCreditPoints.setText(
                String.format(
                        Locale.ENGLISH,
                        "Credit Points: %.2f",
                        subject.getCreditPoints()));

        tvGrade.setText(subject.grade);

        // Grade colours

        if (subject.grade.startsWith("A")) {

            layoutGrade.setBackgroundColor(
                    Color.parseColor("#DDF3E7"));

            tvGrade.setTextColor(
                    Color.parseColor("#26965D"));

        } else if (subject.grade.startsWith("B")) {

            layoutGrade.setBackgroundColor(
                    Color.parseColor("#E0EDFF"));

            tvGrade.setTextColor(
                    Color.parseColor("#0866DC"));

        } else if (subject.grade.startsWith("C")) {

            layoutGrade.setBackgroundColor(
                    Color.parseColor("#FFF3D6"));

            tvGrade.setTextColor(
                    Color.parseColor("#A66B00"));

        } else {

            layoutGrade.setBackgroundColor(
                    Color.parseColor("#FDE8E8"));

            tvGrade.setTextColor(
                    Color.parseColor("#D32F2F"));
        }

        viewGradeIndicator.setBackgroundColor(
                Color.parseColor("#0866DC"));

        // Edit subject button

        btnEditSubject.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        if (listener != null) {

                            listener.onEditClick(subject);
                        }
                    }
                });

        return convertView;
    }
}