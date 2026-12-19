package com.example.s_helper;

/** An unconfirmed academic-calendar event. Dates use yyyy-MM-dd. */
public class AcademicEvent {
    public final String session;
    public final String title;
    public final String originalActivity;
    public final String startDate;
    public final String endDate;
    public final boolean needsReview;

    public AcademicEvent(String session, String title, String originalActivity,
                         String startDate, String endDate, boolean needsReview) {
        this.session = session;
        this.title = title;
        this.originalActivity = originalActivity;
        this.startDate = startDate;
        this.endDate = endDate;
        this.needsReview = needsReview;
    }
}
