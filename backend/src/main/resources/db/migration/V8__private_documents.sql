CREATE TABLE documents (
    id UUID PRIMARY KEY,
    storage_key VARCHAR(80) NOT NULL UNIQUE,
    original_filename VARCHAR(255) NOT NULL,
    media_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    category VARCHAR(32) NOT NULL,
    student_id UUID NOT NULL REFERENCES students(id),
    uploaded_by_user_id UUID NOT NULL REFERENCES user_accounts(id),
    sha256 CHAR(64) NOT NULL,
    status VARCHAR(24) NOT NULL DEFAULT 'QUARANTINED',
    scan_status VARCHAR(20) NOT NULL DEFAULT 'NOT_SCANNED',
    created_at TIMESTAMPTZ NOT NULL,
    archived_at TIMESTAMPTZ,
    CONSTRAINT documents_file_size_check CHECK (file_size > 0 AND file_size <= 10485760),
    CONSTRAINT documents_category_check CHECK (category IN (
        'STUDENT_RECORD', 'ASSESSMENT', 'PROFESSIONAL_SESSION', 'EDUCATION_PLAN', 'OTHER'
    )),
    CONSTRAINT documents_media_type_check CHECK (media_type IN ('application/pdf', 'image/jpeg', 'image/png')),
    CONSTRAINT documents_status_check CHECK (status IN ('AVAILABLE', 'QUARANTINED', 'ARCHIVED', 'STORAGE_MISSING')),
    CONSTRAINT documents_scan_status_check CHECK (scan_status IN ('NOT_SCANNED', 'CLEAN', 'REJECTED')),
    CONSTRAINT documents_release_scan_check CHECK (status <> 'AVAILABLE' OR scan_status = 'CLEAN'),
    CONSTRAINT documents_archive_state_check CHECK (
        (status = 'ARCHIVED' AND archived_at IS NOT NULL)
        OR (status <> 'ARCHIVED' AND archived_at IS NULL)
    )
);

CREATE INDEX documents_student_created_idx ON documents (student_id, created_at DESC, id DESC);
CREATE INDEX documents_uploader_created_idx ON documents (uploaded_by_user_id, created_at DESC);
