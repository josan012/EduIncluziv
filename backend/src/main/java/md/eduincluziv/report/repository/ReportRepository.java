package md.eduincluziv.report.repository;

import java.util.UUID;
import md.eduincluziv.report.domain.ReportPeriod;
import md.eduincluziv.report.domain.ReportStatus;
import md.eduincluziv.report.domain.ReportType;
import md.eduincluziv.report.entity.ReportRecord;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface ReportRepository extends JpaRepository<ReportRecord, UUID> {
    @org.springframework.data.jpa.repository.Query("select report.artifactStorageKey from ReportRecord report")
    java.util.Set<String> findAllArtifactStorageKeyBy();
    @org.springframework.data.jpa.repository.Query("select report from ReportRecord report where report.studentId = :studentId "
            + "and report.status = :status and report.type = coalesce(:type, report.type) "
            + "and report.period = coalesce(:period, report.period)")
    Page<ReportRecord> findForStudent(@Param("studentId") UUID studentId, @Param("status") ReportStatus status,
                                      @Param("type") ReportType type, @Param("period") ReportPeriod period,
                                      Pageable pageable);
    @org.springframework.data.jpa.repository.Query("select report from ReportRecord report where report.generatedByUserId = :creatorId "
            + "and report.studentId is null "
            + "and report.status = :status and report.type = coalesce(:type, report.type) "
            + "and report.period = coalesce(:period, report.period)")
    Page<ReportRecord> findForCreator(@Param("creatorId") UUID creatorId, @Param("status") ReportStatus status,
                                      @Param("type") ReportType type, @Param("period") ReportPeriod period,
                                      Pageable pageable);
    Optional<ReportRecord> findByIdAndStatus(UUID id, ReportStatus status);
}
