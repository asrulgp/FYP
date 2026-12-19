
package com.example.s_helper;

public class SubjectResultClass {

    public String id;
    public String subjectName;
    public String courseCode;
    public String grade;

    public int semester;
    public int creditHours;

    public double gradePoint;


    public SubjectResultClass(
            String id,
            String subjectName,
            String courseCode,
            String grade,
            int semester,
            int creditHours,
            double gradePoint) {

        this.id = id;
        this.subjectName = subjectName;
        this.courseCode = courseCode;
        this.grade = grade;
        this.semester = semester;
        this.creditHours = creditHours;
        this.gradePoint = gradePoint;
    }


    // Calculate subject credit points

    public double getCreditPoints() {

        return creditHours * gradePoint;
    }
}
