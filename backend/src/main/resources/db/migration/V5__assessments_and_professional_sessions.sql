CREATE TABLE assessments (
    id UUID PRIMARY KEY,
    student_id UUID NOT NULL REFERENCES students(id),
    responsible_specialist_id UUID NOT NULL REFERENCES user_accounts(id),
    assessment_type VARCHAR(32) NOT NULL,
    assessment_date DATE NOT NULL,
    results TEXT NOT NULL,
    professional_observations TEXT NOT NULL,
    recommendations TEXT NOT NULL,
    previous_assessment_id UUID REFERENCES assessments(id),
    next_assessment_date DATE,
    archived_at TIMESTAMPTZ,
    archived_by_user_id UUID REFERENCES user_accounts(id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT assessments_type_check CHECK (assessment_type IN (
        'INITIAL', 'PSYCHOLOGICAL', 'PSYCHOPEDAGOGICAL', 'STAP', 'STAP_REASSESSMENT', 'PERIODIC'
    )),
    CONSTRAINT assessments_archive_actor_check CHECK (
        (archived_at IS NULL AND archived_by_user_id IS NULL)
        OR (archived_at IS NOT NULL AND archived_by_user_id IS NOT NULL)
    ),
    CONSTRAINT assessments_next_date_check CHECK (
        next_assessment_date IS NULL OR next_assessment_date > assessment_date
    ),
    CONSTRAINT assessments_stap_reassessment_reference_check CHECK (
        assessment_type <> 'STAP_REASSESSMENT' OR previous_assessment_id IS NOT NULL
    ),
    CONSTRAINT assessments_id_student_unique UNIQUE (id, student_id),
    CONSTRAINT assessments_previous_same_student_fk FOREIGN KEY (previous_assessment_id, student_id)
        REFERENCES assessments(id, student_id)
);

CREATE INDEX assessments_student_date_idx ON assessments (student_id, assessment_date DESC, created_at DESC);
CREATE INDEX assessments_specialist_date_idx ON assessments (responsible_specialist_id, assessment_date DESC);
CREATE INDEX assessments_type_date_idx ON assessments (assessment_type, assessment_date DESC);
CREATE INDEX assessments_previous_idx ON assessments (previous_assessment_id) WHERE previous_assessment_id IS NOT NULL;

CREATE TABLE professional_sessions (
    id UUID PRIMARY KEY,
    responsible_specialist_id UUID NOT NULL REFERENCES user_accounts(id),
    session_type VARCHAR(16) NOT NULL,
    activity_type VARCHAR(40) NOT NULL,
    session_date DATE NOT NULL,
    start_time TIME NOT NULL,
    duration_minutes INTEGER NOT NULL,
    subject VARCHAR(120),
    teacher_name VARCHAR(160),
    topic VARCHAR(300) NOT NULL,
    description TEXT NOT NULL,
    professional_observations TEXT NOT NULL,
    archived_at TIMESTAMPTZ,
    archived_by_user_id UUID REFERENCES user_accounts(id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT professional_sessions_type_check CHECK (session_type IN ('INDIVIDUAL', 'GROUP')),
    CONSTRAINT professional_sessions_activity_check CHECK (activity_type IN (
        'PSYCHOLOGICAL_COUNSELING', 'PSYCHOPEDAGOGICAL_ACTIVITY', 'COGNITIVE_STIMULATION',
        'SPECIALIZED_INTERVENTION', 'EDUCATIONAL_ACTIVITY', 'ASSISTED_LESSON'
    )),
    CONSTRAINT professional_sessions_duration_check CHECK (duration_minutes > 0),
    CONSTRAINT professional_sessions_archive_actor_check CHECK (
        (archived_at IS NULL AND archived_by_user_id IS NULL)
        OR (archived_at IS NOT NULL AND archived_by_user_id IS NOT NULL)
    )
);

CREATE INDEX professional_sessions_specialist_date_idx
    ON professional_sessions (responsible_specialist_id, session_date DESC, start_time DESC)
    WHERE archived_at IS NULL;
CREATE INDEX professional_sessions_activity_date_idx
    ON professional_sessions (activity_type, session_date DESC)
    WHERE archived_at IS NULL;

CREATE TABLE session_participants (
    id UUID PRIMARY KEY,
    professional_session_id UUID NOT NULL REFERENCES professional_sessions(id),
    student_id UUID NOT NULL REFERENCES students(id),
    CONSTRAINT session_participants_unique_student UNIQUE (professional_session_id, student_id)
);

CREATE INDEX session_participants_student_session_idx ON session_participants (student_id, professional_session_id);
