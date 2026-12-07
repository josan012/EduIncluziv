CREATE TABLE blog_posts (
    id UUID PRIMARY KEY,
    author_user_id UUID NOT NULL REFERENCES user_accounts(id),
    title VARCHAR(200) NOT NULL,
    body_html TEXT NOT NULL,
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    published_at TIMESTAMPTZ,
    archived_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT blog_posts_title_nonblank CHECK (length(btrim(title)) > 0),
    CONSTRAINT blog_posts_status_check CHECK (status IN ('DRAFT','PUBLISHED','ARCHIVED')),
    CONSTRAINT blog_posts_lifecycle_check CHECK (
        (status = 'DRAFT' AND published_at IS NULL AND archived_at IS NULL)
        OR (status = 'PUBLISHED' AND published_at IS NOT NULL AND archived_at IS NULL)
        OR (status = 'ARCHIVED' AND archived_at IS NOT NULL)
    )
);
CREATE INDEX blog_posts_published_idx ON blog_posts (published_at DESC, id DESC) WHERE status = 'PUBLISHED';
CREATE INDEX blog_posts_author_idx ON blog_posts (author_user_id, created_at DESC, id DESC);

CREATE TABLE blog_post_visible_roles (
    blog_post_id UUID NOT NULL REFERENCES blog_posts(id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL,
    PRIMARY KEY (blog_post_id, role),
    CONSTRAINT blog_post_visible_roles_role_check
        CHECK (role IN ('ADMIN','PSYCHOLOGIST','PSYCHOPEDAGOGUE','SUPPORT_TEACHER','NO_ROLE'))
);
CREATE INDEX blog_post_visible_roles_role_idx ON blog_post_visible_roles(role, blog_post_id);

CREATE TABLE blog_attachments (
    id UUID PRIMARY KEY,
    blog_post_id UUID NOT NULL REFERENCES blog_posts(id),
    storage_key VARCHAR(36) NOT NULL UNIQUE,
    original_filename VARCHAR(255) NOT NULL,
    media_type VARCHAR(32) NOT NULL,
    file_size BIGINT NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT blog_attachments_media_check CHECK (media_type IN ('image/png','image/jpeg')),
    CONSTRAINT blog_attachments_size_check CHECK (file_size > 0 AND file_size <= 5242880)
);
CREATE INDEX blog_attachments_post_idx ON blog_attachments(blog_post_id, created_at, id);

CREATE TABLE regulations (
    id UUID PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(2000) NOT NULL DEFAULT '',
    category VARCHAR(32) NOT NULL,
    storage_key VARCHAR(36) NOT NULL UNIQUE,
    original_filename VARCHAR(255) NOT NULL,
    media_type VARCHAR(100) NOT NULL,
    file_size BIGINT NOT NULL,
    sha256 VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    effective_from DATE,
    effective_to DATE,
    created_by_user_id UUID NOT NULL REFERENCES user_accounts(id),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    archived_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT regulations_title_nonblank CHECK (length(btrim(title)) > 0),
    CONSTRAINT regulations_category_check
        CHECK (category IN ('REGULATION','JOB_DESCRIPTION','LEGISLATION','METHODOLOGY','PROFESSIONAL_GUIDE')),
    CONSTRAINT regulations_media_check CHECK (media_type = 'application/pdf'),
    CONSTRAINT regulations_file_size_check CHECK (file_size > 0 AND file_size <= 10485760),
    CONSTRAINT regulations_effective_dates_check CHECK (effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from),
    CONSTRAINT regulations_status_check CHECK (status IN ('ACTIVE','ARCHIVED')),
    CONSTRAINT regulations_archive_check CHECK ((status = 'ARCHIVED' AND archived_at IS NOT NULL)
        OR (status = 'ACTIVE' AND archived_at IS NULL))
);
CREATE INDEX regulations_category_active_idx ON regulations(category, created_at DESC, id DESC) WHERE status = 'ACTIVE';
CREATE INDEX regulations_creator_idx ON regulations(created_by_user_id, created_at DESC);

CREATE TABLE regulation_visible_roles (
    regulation_id UUID NOT NULL REFERENCES regulations(id) ON DELETE CASCADE,
    role VARCHAR(32) NOT NULL,
    PRIMARY KEY (regulation_id, role),
    CONSTRAINT regulation_visible_roles_role_check
        CHECK (role IN ('ADMIN','PSYCHOLOGIST','PSYCHOPEDAGOGUE','SUPPORT_TEACHER','NO_ROLE'))
);
CREATE INDEX regulation_visible_roles_role_idx ON regulation_visible_roles(role, regulation_id);

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    recipient_user_id UUID NOT NULL REFERENCES user_accounts(id),
    notification_type VARCHAR(40) NOT NULL,
    title VARCHAR(160) NOT NULL,
    message VARCHAR(500) NOT NULL,
    source_event_key VARCHAR(160) NOT NULL UNIQUE,
    created_at TIMESTAMPTZ NOT NULL,
    read_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT notifications_type_check CHECK (notification_type IN
        ('ACCESS_ROLE_CHANGED','ACCOUNT_REACTIVATED','REPORT_READY'))
);
CREATE INDEX notifications_recipient_read_created_idx
    ON notifications(recipient_user_id, read_at, created_at DESC, id DESC);

CREATE INDEX audit_events_action_time_idx ON audit_events(action, occurred_at DESC);

CREATE FUNCTION reject_audit_event_mutation() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION 'audit_events is append-only' USING ERRCODE = '55000';
END;
$$ LANGUAGE plpgsql;
CREATE TRIGGER audit_events_append_only
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION reject_audit_event_mutation();
