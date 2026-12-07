package md.eduincluziv.report.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.reports.calendar")
public class ReportCalendarProperties {
    private int academicYearStartMonth = 9;
    private int academicYearStartDay = 1;
    public int getAcademicYearStartMonth() { return academicYearStartMonth; }
    public void setAcademicYearStartMonth(int value) { academicYearStartMonth = value; }
    public int getAcademicYearStartDay() { return academicYearStartDay; }
    public void setAcademicYearStartDay(int value) { academicYearStartDay = value; }
}
