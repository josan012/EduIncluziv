package md.eduincluziv.student.repository;
import md.eduincluziv.student.domain.StudentStatus;
public interface StudentStatusCountProjection {
    StudentStatus getStatus();
    long getCount();
}
