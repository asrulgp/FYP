
package com.example.s_helper;

public class NotificationClass {

    public String id;
    public String title;
    public String message;
    public String assignmentId;

    public long timestamp;

    public boolean overdue;
    public boolean read;


    public NotificationClass(
            String id,
            String title,
            String message,
            String assignmentId,
            long timestamp,
            boolean overdue,
            boolean read) {

        this.id = id;
        this.title = title;
        this.message = message;
        this.assignmentId = assignmentId;
        this.timestamp = timestamp;
        this.overdue = overdue;
        this.read = read;
    }
}
