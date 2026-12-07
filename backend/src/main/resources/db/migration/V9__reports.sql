CREATE TABLE reports (
    id UUID PRIMARY KEY,
    type VARCHAR(32) NOT NULL,
    period VARCHAR(16) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    academic_year VARCHAR(9) NOT NULL,
    student_id UUID REFERENCES students(id),
    generated_by_user_id UUID NOT NULL REFERENCES user_accounts(id),
    generated_at TIMESTAMPTZ NOT NULL,
    artifact_storage_key VARCHAR(36) NOT NULL UNIQUE,
    status VARCHAR(16) NOT NULL,
    archived_at TIMESTAMPTZ,
    CONSTRAINT reports_date_order CHECK (end_date >= start_date),
    CONSTRAINT reports_type_check CHECK (type IN ('PSYCHOLOGICAL','PSYCHOPEDAGOGICAL','SUPPORT_TEACHER','INSTITUTIONAL')),
    CONSTRAINT reports_period_check CHECK (period IN ('WEEKLY','MONTHLY','SEMESTER','ANNUAL')),
    CONSTRAINT reports_status_check CHECK (status IN ('READY','ARCHIVED')),
    CONSTRAINT reports_archive_state_check CHECK ((status = 'ARCHIVED' AND archived_at IS NOT NULL)
        OR (status <> 'ARCHIVED' AND archived_at IS NULL))
);
CREATE INDEX reports_student_created_idx ON reports(student_id, generated_at DESC, id DESC);
CREATE INDEX reports_generator_created_idx ON reports(generated_by_user_id, generated_at DESC);
