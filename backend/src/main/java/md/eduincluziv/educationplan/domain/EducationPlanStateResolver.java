package md.eduincluziv.educationplan.domain;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
public final class EducationPlanStateResolver {

    private final Map<EducationPlanStatus, EducationPlanState> states;

    public EducationPlanStateResolver(List<EducationPlanState> states) {
        Map<EducationPlanStatus, EducationPlanState> resolved = new EnumMap<>(EducationPlanStatus.class);
        for (EducationPlanState state : states) {
            if (resolved.put(state.status(), state) != null) {
                throw new IllegalStateException("More than one education-plan state handles " + state.status());
            }
        }
        if (resolved.size() != EducationPlanStatus.values().length) {
            throw new IllegalStateException("An education-plan lifecycle state has no behavior object.");
        }
        this.states = Map.copyOf(resolved);
    }

    public EducationPlanState resolve(EducationPlanStatus status) {
        EducationPlanState state = states.get(status);
        if (state == null) {
            throw new IllegalArgumentException("Unknown education plan state.");
        }
        return state;
    }
}
