
package com.example.s_helper;

import java.util.regex.Pattern;
import java.util.regex.Matcher;

public class TimetableClass {

    public String subject;
    public String courseCode;
    public String day;
    public String startTime;
    public String endTime;
    public String room;
    public String componentInfo;

    // Constructor compatible with existing saved timetable

    public TimetableClass(
            String subject,
            String courseCode,
            String day,
            String startTime,
            String endTime,
            String room) {

        this(subject, courseCode, day,
                startTime, endTime, room, "");
    }

    public TimetableClass(
            String subject,
            String courseCode,
            String day,
            String startTime,
            String endTime,
            String room,
            String componentInfo) {

        String[] parts = splitSubjectAndComponent(subject);

        this.subject = parts[0];
        this.courseCode = courseCode;
        this.day = day;
        this.startTime = startTime;
        this.endTime = endTime;
        this.room = room;

        if (componentInfo == null
                || componentInfo.trim().isEmpty()) {

            this.componentInfo = parts[1];

        } else {

            this.componentInfo = componentInfo.trim();
        }
    }

    // Separate subject name and teaching-hour information

    public static String[] splitSubjectAndComponent(
            String fullSubject) {

        String subjectName = fullSubject.trim();

        String component = "";

        String hours =
                "\\d+\\s*[LPT]"
                        + "(?:\\s*[,;:/]\\s*\\d+\\s*[LPT])*";

        Pattern pattern = Pattern.compile(
                "^(.*?)\\s*(\\[\\s*" + hours
                        + "\\s*\\]|\\(\\s*" + hours
                        + "\\s*\\))\\s*$",
                Pattern.CASE_INSENSITIVE);

        Matcher matcher = pattern.matcher(subjectName);

        if (matcher.matches()) {

            subjectName = matcher.group(1).trim();

            component = matcher.group(2).trim();
        }

        return new String[]{
                subjectName,
                component
        };
    }

    // Recombine information for local storage

    public String getFullSubject() {

        if (componentInfo == null
                || componentInfo.trim().isEmpty()) {

            return subject;
        }

        return subject + " " + componentInfo;
    }
}
