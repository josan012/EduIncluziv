package md.eduincluziv.session.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;
import md.eduincluziv.student.entity.Student;

@Entity
@Table(name = "session_participants")
public class SessionParticipant {

    @Id
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "professional_session_id", nullable = false)
    private ProfessionalSession professionalSession;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id", nullable = false)
    private Student student;

    protected SessionParticipant() {
    }

    public SessionParticipant(ProfessionalSession professionalSession, Student student) {
        id = UUID.randomUUID();
        this.professionalSession = professionalSession;
        this.student = student;
    }

    public UUID getId() { return id; }
    public ProfessionalSession getProfessionalSession() { return professionalSession; }
    public Student getStudent() { return student; }
}
