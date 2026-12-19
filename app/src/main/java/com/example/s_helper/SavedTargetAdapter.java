package com.example.s_helper;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

public class SavedTargetAdapter
        extends ArrayAdapter<JSONObject> {

    private final OnTargetManageListener listener;

    // Interface for managing targets

    public interface OnTargetManageListener {

        void onManageTarget(JSONObject target);
    }

    // Constructor

    public SavedTargetAdapter(
            Context context,
            ArrayList<JSONObject> targets,
            OnTargetManageListener listener) {

        super(
                context,
                R.layout.item_saved_target,
                targets);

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
                                    R.layout.item_saved_target,
                                    parent,
                                    false);
        }

        JSONObject target = getItem(position);

        if (target == null) {

            return convertView;
        }

        TextView tvSubject =
                convertView.findViewById(
                        R.id.tvSavedTargetSubject);

        TextView tvCredits =
                convertView.findViewById(
                        R.id.tvSavedTargetCredits);

        TextView tvGrade =
                convertView.findViewById(
                        R.id.tvSavedTargetGrade);

        TextView tvExamLabel =
                convertView.findViewById(
                        R.id.tvSavedExamLabel);

        TextView tvRequiredExam =
                convertView.findViewById(
                        R.id.tvSavedRequiredExam);

        TextView btnManage =
                convertView.findViewById(
                        R.id.btnManageTarget);

        // Retrieve saved information

        String subjectName =
                target.optString("subjectName");

        int creditHours =
                target.optInt("creditHours");

        String targetGrade =
                target.optString("targetGrade");

        double requiredMarks =
                target.optDouble("requiredExamMarks", 0);

        double finalWeight =
                target.optDouble("finalWeight", 0);

        // Display information

        tvSubject.setText(
                subjectName.toUpperCase(Locale.ENGLISH));

        tvCredits.setText(
                "Credit Hours: " + creditHours);

        tvGrade.setText(targetGrade);

        // Check whether examination is required

        if (finalWeight == 0) {

            tvExamLabel.setText("Assessment");

            tvRequiredExam.setText("No Exam");

            tvRequiredExam.setTextSize(16);

        } else {

            tvExamLabel.setText("Required Exam");

            tvRequiredExam.setText(
                    String.format(
                            Locale.ENGLISH,
                            "%.2f%%",
                            requiredMarks));

            tvRequiredExam.setTextSize(20);
        }

        // Manage target button

        btnManage.setOnClickListener(
                new View.OnClickListener() {

                    @Override
                    public void onClick(View v) {

                        if (listener != null) {

                            listener.onManageTarget(target);
                        }
                    }
                });

        return convertView;
    }
}