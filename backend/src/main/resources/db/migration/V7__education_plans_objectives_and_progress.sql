CREATE TABLE education_plans (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES students(id),
    responsible_specialist_id UUID NOT NULL REFERENCES user_accounts(id),
    plan_type VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    academic_year VARCHAR(9) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'DRAFT',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT education_plans_type_check CHECK (plan_type IN ('INDIVIDUAL_EDUCATIONAL', 'ANNUAL_PROFESSIONAL')),
    CONSTRAINT education_plans_status_check CHECK (
        status IN ('DRAFT', 'PENDING_APPROVAL', 'ACTIVE', 'COMPLETED', 'ARCHIVED')
    ),
    CONSTRAINT education_plans_dates_check CHECK (end_date >= start_date),
    CONSTRAINT education_plans_academic_year_check CHECK (
        CASE
            WHEN academic_year ~ '^[0-9]{4}-[0-9]{4}$'
            THEN substring(academic_year, 6, 4)::INTEGER = substring(academic_year, 1, 4)::INTEGER + 1
            ELSE FALSE
        END
    )
);

CREATE INDEX education_plans_student_year_idx
    ON education_plans (student_id, academic_year, start_date DESC);
CREATE INDEX education_plans_owner_status_idx
    ON education_plans (responsible_specialist_id, status, updated_at DESC);

CREATE TABLE objectives (
    id UUID PRIMARY KEY,
    education_plan_id UUID NOT NULL REFERENCES education_plans(id),
    parent_objective_id UUID,
    component_type VARCHAR(16) NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL DEFAULT '',
    display_order INTEGER NOT NULL DEFAULT 0,
    due_date DATE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT objectives_component_type_check CHECK (component_type IN ('INDIVIDUAL', 'GROUP')),
    CONSTRAINT objectives_parent_not_self_check CHECK (parent_objective_id IS NULL OR parent_objective_id <> id),
    CONSTRAINT objectives_id_plan_unique UNIQUE (id, education_plan_id),
    CONSTRAINT objectives_parent_same_plan_fk FOREIGN KEY (parent_objective_id, education_plan_id)
        REFERENCES objectives(id, education_plan_id)
);

CREATE INDEX objectives_plan_parent_order_idx
    ON objectives (education_plan_id, parent_objective_id, display_order, id);

CREATE FUNCTION enforce_objective_hierarchy() RETURNS TRIGGER AS $$
DECLARE
    parent_kind VARCHAR(16);
    parent_depth INTEGER := 0;
    descendant_depth INTEGER := 0;
    objective_count BIGINT;
    has_cycle BOOLEAN := FALSE;
BEGIN
    PERFORM 1 FROM education_plans WHERE id = NEW.education_plan_id FOR UPDATE;

    SELECT count(*) INTO objective_count
    FROM objectives
    WHERE education_plan_id = NEW.education_plan_id AND id <> NEW.id;
    IF objective_count >= 500 THEN
        RAISE EXCEPTION 'Education plan objective component limit reached' USING ERRCODE = '23514';
    END IF;

    IF NEW.parent_objective_id IS NULL THEN
        parent_depth := 0;
    ELSE
        SELECT component_type INTO parent_kind
        FROM objectives
        WHERE id = NEW.parent_objective_id AND education_plan_id = NEW.education_plan_id;
        IF parent_kind IS DISTINCT FROM 'GROUP' THEN
            RAISE EXCEPTION 'An objective parent must be a group in the same plan' USING ERRCODE = '23514';
        END IF;

        WITH RECURSIVE ancestors(id, parent_id, depth) AS (
            SELECT id, parent_objective_id, 1
            FROM objectives
            WHERE id = NEW.parent_objective_id AND education_plan_id = NEW.education_plan_id
            UNION
            SELECT parent.id, parent.parent_objective_id, ancestors.depth + 1
            FROM objectives parent
            JOIN ancestors ON parent.id = ancestors.parent_id
            WHERE parent.education_plan_id = NEW.education_plan_id AND ancestors.depth < 10
        )
        SELECT COALESCE(max(depth), 0), COALESCE(bool_or(id = NEW.id), FALSE)
        INTO parent_depth, has_cycle FROM ancestors;
        IF has_cycle THEN
            RAISE EXCEPTION 'Objective hierarchy cycle detected' USING ERRCODE = '23514';
        END IF;
    END IF;

    IF TG_OP = 'UPDATE' THEN
        WITH RECURSIVE descendants(id, depth) AS (
            SELECT id, 1 FROM objectives
            WHERE parent_objective_id = NEW.id AND education_plan_id = NEW.education_plan_id
            UNION
            SELECT child.id, descendants.depth + 1
            FROM objectives child
            JOIN descendants ON child.parent_objective_id = descendants.id
            WHERE child.education_plan_id = NEW.education_plan_id AND descendants.depth < 10
        )
        SELECT COALESCE(max(depth), 0) INTO descendant_depth FROM descendants;
    END IF;

    IF parent_depth + 1 + descendant_depth > 8 THEN
        RAISE EXCEPTION 'Objective hierarchy depth limit exceeded' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER objectives_hierarchy_guard
    BEFORE INSERT OR UPDATE ON objectives
    FOR EACH ROW EXECUTE FUNCTION enforce_objective_hierarchy();

CREATE TABLE progress_entries (
    id UUID PRIMARY KEY,
    education_plan_id UUID NOT NULL REFERENCES education_plans(id),
    objective_id UUID NOT NULL,
    author_user_id UUID NOT NULL REFERENCES user_accounts(id),
    observed_on DATE NOT NULL,
    observation TEXT NOT NULL,
    evidence_description TEXT,
    recorded_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT progress_entries_objective_plan_fk FOREIGN KEY (objective_id, education_plan_id)
        REFERENCES objectives(id, education_plan_id)
);

CREATE INDEX progress_entries_objective_date_idx
    ON progress_entries (objective_id, observed_on DESC, recorded_at DESC);
CREATE INDEX progress_entries_plan_date_idx
    ON progress_entries (education_plan_id, observed_on DESC, recorded_at DESC);
