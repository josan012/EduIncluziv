package md.eduincluziv.educationplan.validator;

import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import md.eduincluziv.common.exception.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class EducationPlanValidator {
    private static final Pattern ACADEMIC_YEAR_PATTERN = Pattern.compile("^(\\d{4})-(\\d{4})$");

    public void validate(String academicYear, LocalDate startDate, LocalDate endDate) {
        validateAcademicYear(academicYear);
        if (endDate.isBefore(startDate)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PLAN_DATES",
                    "The plan end date must not precede its start date.");
        }
    }

    public void validateAcademicYear(String academicYear) {
        Matcher matcher = ACADEMIC_YEAR_PATTERN.matcher(academicYear);
        if (!matcher.matches() || Integer.parseInt(matcher.group(2)) != Integer.parseInt(matcher.group(1)) + 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ACADEMIC_YEAR",
                    "Academic year must use consecutive YYYY-YYYY years.");
        }
    }
}
