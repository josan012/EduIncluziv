CREATE TABLE school_classes (
    id UUID PRIMARY KEY,
    name VARCHAR(40) NOT NULL,
    academic_year VARCHAR(20) NOT NULL,
    archived_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX school_classes_name_year_uq
    ON school_classes (LOWER(name), LOWER(academic_year));
CREATE INDEX school_classes_year_active_idx
    ON school_classes (academic_year, archived_at);

CREATE TABLE students (
    id UUID PRIMARY KEY,
    registration_code VARCHAR(64) NOT NULL,
    first_name VARCHAR(100) NOT NULL,
    last_name VARCHAR(100) NOT NULL,
    date_of_birth DATE NOT NULL,
    status VARCHAR(20) NOT NULL,
    school_class_id UUID REFERENCES school_classes(id),
    created_by_user_id UUID NOT NULL REFERENCES user_accounts(id),
    archived_at TIMESTAMPTZ,
    archived_by_user_id UUID REFERENCES user_accounts(id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT students_status_check CHECK (status IN ('CES', 'AT_RISK', 'NORMAL')),
    CONSTRAINT students_archive_actor_check CHECK (
        (archived_at IS NULL AND archived_by_user_id IS NULL)
        OR (archived_at IS NOT NULL AND archived_by_user_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX students_registration_code_uq ON students (UPPER(registration_code));
CREATE INDEX students_active_name_idx
    ON students (archived_at, LOWER(last_name), LOWER(first_name));
CREATE INDEX students_status_class_idx ON students (status, school_class_id);

CREATE TABLE student_specialist_assignments (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES students(id),
    specialist_user_id UUID NOT NULL REFERENCES user_accounts(id),
    assigned_by_user_id UUID NOT NULL REFERENCES user_accounts(id),
    assigned_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ,
    revoked_by_user_id UUID REFERENCES user_accounts(id),
    CONSTRAINT student_assignment_revocation_actor_check CHECK (
        (revoked_at IS NULL AND revoked_by_user_id IS NULL)
        OR (revoked_at IS NOT NULL AND revoked_by_user_id IS NOT NULL)
    )
);

CREATE UNIQUE INDEX student_assignment_active_pair_uq
    ON student_specialist_assignments (student_id, specialist_user_id)
    WHERE revoked_at IS NULL;
CREATE INDEX student_assignment_specialist_active_idx
    ON student_specialist_assignments (specialist_user_id, student_id)
    WHERE revoked_at IS NULL;
CREATE INDEX student_assignment_student_idx
    ON student_specialist_assignments (student_id, assigned_at DESC);
