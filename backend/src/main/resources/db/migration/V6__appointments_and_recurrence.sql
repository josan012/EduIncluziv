CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE recurrence_rules (
    id UUID PRIMARY KEY,
    frequency VARCHAR(16) NOT NULL,
    day_of_week INTEGER NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    local_start_time TIME NOT NULL,
    duration_seconds INTEGER NOT NULL,
    time_zone_id VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT recurrence_rules_frequency_check CHECK (frequency = 'WEEKLY'),
    CONSTRAINT recurrence_rules_weekday_check CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT recurrence_rules_date_range_check CHECK (
        end_date >= start_date AND end_date <= (start_date + INTERVAL '1 year')::date
    ),
    CONSTRAINT recurrence_rules_duration_check CHECK (duration_seconds BETWEEN 1 AND 86400)
);

CREATE TABLE appointments (
    id UUID PRIMARY KEY,
    responsible_specialist_id UUID NOT NULL REFERENCES user_accounts(id),
    student_id UUID REFERENCES students(id),
    recurrence_rule_id UUID REFERENCES recurrence_rules(id),
    occurrence_local_date DATE,
    activity_type VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ NOT NULL,
    time_zone_id VARCHAR(64) NOT NULL,
    location VARCHAR(200),
    observations TEXT,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT appointments_activity_check CHECK (activity_type IN (
        'PSYCHOLOGICAL_COUNSELING', 'PSYCHOPEDAGOGICAL_ACTIVITY', 'COGNITIVE_STIMULATION',
        'SPECIALIZED_INTERVENTION', 'EDUCATIONAL_ACTIVITY', 'ASSISTED_LESSON', 'PERSONAL'
    )),
    CONSTRAINT appointments_status_check CHECK (status IN ('SCHEDULED', 'CANCELLED')),
    CONSTRAINT appointments_positive_interval_check CHECK (
        ends_at > starts_at AND ends_at <= starts_at + INTERVAL '24 hours'
    ),
    CONSTRAINT appointments_recurrence_occurrence_check CHECK (
        (recurrence_rule_id IS NULL AND occurrence_local_date IS NULL)
        OR (recurrence_rule_id IS NOT NULL AND occurrence_local_date IS NOT NULL)
    ),
    CONSTRAINT appointments_recurrence_date_unique UNIQUE (recurrence_rule_id, occurrence_local_date),
    CONSTRAINT appointments_no_specialist_overlap EXCLUDE USING gist (
        responsible_specialist_id WITH =,
        tstzrange(starts_at, ends_at, '[)') WITH &&
    ) WHERE (status = 'SCHEDULED')
);

CREATE INDEX appointments_specialist_start_idx
    ON appointments (responsible_specialist_id, starts_at, id);
CREATE INDEX appointments_student_start_idx
    ON appointments (student_id, starts_at, id) WHERE student_id IS NOT NULL;
CREATE INDEX appointments_recurrence_date_idx
    ON appointments (recurrence_rule_id, occurrence_local_date) WHERE recurrence_rule_id IS NOT NULL;
