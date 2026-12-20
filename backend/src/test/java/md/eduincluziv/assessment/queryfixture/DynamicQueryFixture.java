package md.eduincluziv.assessment.queryfixture;

import java.util.List;
import md.eduincluziv.assessment.entity.Assessment;
import org.springframework.data.jpa.repository.Query;

public interface DynamicQueryFixture {
    String QUERY_TEXT = "select assessment from Assessment assessment where assessment.id = :assessmentId";

    @Query(QUERY_TEXT)
    List<Assessment> findByDynamicConstant();
}
