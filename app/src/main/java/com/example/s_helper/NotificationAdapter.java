package com.example.s_helper;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Locale;

public class NotificationAdapter extends ArrayAdapter<NotificationClass> {

    public NotificationAdapter(Context context, ArrayList<NotificationClass> notifications) {
        super(context, R.layout.item_notification, notifications);
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        if (convertView == null) {
            convertView = LayoutInflater.from(getContext())
                    .inflate(R.layout.item_notification, parent, false);
        }

        NotificationClass notification = getItem(position);
        if (notification == null) return convertView;

        View viewIndicator = convertView.findViewById(R.id.viewNotificationIndicator);
        ImageView imgNotification = convertView.findViewById(R.id.imgNotification);
        TextView tvTitle = convertView.findViewById(R.id.tvNotificationTitle);
        TextView tvMessage = convertView.findViewById(R.id.tvNotificationMessage);
        TextView tvTime = convertView.findViewById(R.id.tvNotificationTime);
        TextView tvReadStatus = convertView.findViewById(R.id.tvNotificationReadStatus);

        // Match the title used in AcademicReminderReceiver and NotificationActivity.
        boolean academic = "Academic Reminder".equalsIgnoreCase(
                notification.title == null ? "" : notification.title.trim());

        tvTitle.setText(notification.title);
        tvMessage.setText(notification.message);
        SimpleDateFormat dateFormat = new SimpleDateFormat("dd MMM yyyy | h:mm a", Locale.ENGLISH);
        tvTime.setText(dateFormat.format(new Date(notification.timestamp)));

        // Set the icon for every row, including recycled ListView rows.
        if (academic) {
            imgNotification.setImageResource(android.R.drawable.ic_menu_my_calendar);
        } else if (notification.overdue) {
            imgNotification.setImageResource(R.drawable.ic_notification);
        } else {
            imgNotification.setImageResource(android.R.drawable.ic_dialog_info);
        }

        if (notification.read) {
            // Keep the existing grey design for all read notifications.
            convertView.setBackgroundColor(Color.parseColor("#E2E6EA"));
            viewIndicator.setBackgroundColor(Color.parseColor("#A1A8B0"));
            imgNotification.setColorFilter(Color.parseColor("#89919B"));
            imgNotification.setBackgroundColor(Color.parseColor("#D1D5DB"));
            tvTitle.setTextColor(Color.parseColor("#737C86"));
            tvTitle.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
            tvMessage.setTextColor(Color.parseColor("#737C86"));
            tvTime.setTextColor(Color.parseColor("#737C86"));
            tvReadStatus.setText("Read");
            tvReadStatus.setTextColor(Color.parseColor("#737C86"));
            tvReadStatus.setTypeface(Typeface.DEFAULT, Typeface.NORMAL);
        } else {
            convertView.setBackgroundColor(Color.WHITE);
            int notificationColor;
            int iconBackground;

            if (academic) {
                notificationColor = Color.parseColor("#7C3AED");
                iconBackground = Color.parseColor("#EDE9FE");
            } else if (notification.overdue) {
                notificationColor = Color.parseColor("#D32F2F");
                iconBackground = Color.parseColor("#FDE8E8");
            } else {
                notificationColor = Color.parseColor("#0866DC");
                iconBackground = Color.parseColor("#E0EDFF");
            }

            viewIndicator.setBackgroundColor(notificationColor);
            imgNotification.setColorFilter(notificationColor);
            imgNotification.setBackgroundColor(iconBackground);
            tvTitle.setTextColor(notificationColor);
            tvTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            tvMessage.setTextColor(Color.parseColor("#172B45"));
            tvTime.setTextColor(Color.parseColor("#65758B"));
            tvReadStatus.setText("\u25CF Unread");
            tvReadStatus.setTextColor(notificationColor);
            tvReadStatus.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }

        return convertView;
    }
}
