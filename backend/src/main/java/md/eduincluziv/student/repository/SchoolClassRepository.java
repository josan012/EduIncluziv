package md.eduincluziv.student.repository;

import java.util.Optional;
import java.util.UUID;
import md.eduincluziv.student.entity.SchoolClass;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SchoolClassRepository extends JpaRepository<SchoolClass, UUID> {

    boolean existsByNameIgnoreCaseAndAcademicYearIgnoreCase(String name, String academicYear);

    boolean existsByNameIgnoreCaseAndAcademicYearIgnoreCaseAndIdNot(
            String name, String academicYear, UUID id);

    Optional<SchoolClass> findByIdAndArchivedAtIsNull(UUID id);

    Page<SchoolClass> findByArchivedAtIsNullAndAcademicYearIgnoreCase(String academicYear, Pageable pageable);

    Page<SchoolClass> findByArchivedAtIsNull(Pageable pageable);
}
