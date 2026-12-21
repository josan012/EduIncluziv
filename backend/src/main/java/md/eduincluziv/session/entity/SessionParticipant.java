package md.eduincluziv.session.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "session_participants")
public class SessionParticipant {

    @Id
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "professional_session_id", nullable = false)
    private ProfessionalSession professionalSession;

    @jakarta.persistence.Column(name = "student_id", nullable = false)
    private UUID studentId;

    protected SessionParticipant() {
    }

    public SessionParticipant(ProfessionalSession professionalSession, UUID studentId) {
        id = UUID.randomUUID();
        this.professionalSession = professionalSession;
        this.studentId = studentId;
    }

    public UUID getId() { return id; }
    public ProfessionalSession getProfessionalSession() { return professionalSession; }
    public UUID getStudentId() { return studentId; }
}
