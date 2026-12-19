
package com.example.s_helper;

public class AssignmentClass {

    String id;
    String subject;
    String courseCode;
    String type;
    String title;
    String dueDate;
    String dueTime;
    String notes;
    String status;

    long deadlineMillis;

    boolean reminder;

    public AssignmentClass(
            String id,
            String subject,
            String courseCode,
            String type,
            String title,
            String dueDate,
            String dueTime,
            long deadlineMillis,
            String notes,
            boolean reminder,
            String status) {

        this.id = id;
        this.subject = subject;
        this.courseCode = courseCode;
        this.type = type;
        this.title = title;
        this.dueDate = dueDate;
        this.dueTime = dueTime;
        this.deadlineMillis = deadlineMillis;
        this.notes = notes;
        this.reminder = reminder;
        this.status = status;
    }
}
