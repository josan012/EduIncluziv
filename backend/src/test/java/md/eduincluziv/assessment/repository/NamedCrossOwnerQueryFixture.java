package md.eduincluziv.assessment.repository;

import jakarta.persistence.NamedQuery;

@NamedQuery(
        name = "Assessment.crossOwnerAssignmentRead",
        query = "select assignment from StudentSpecialistAssignment assignment")
public final class NamedCrossOwnerQueryFixture {
}
