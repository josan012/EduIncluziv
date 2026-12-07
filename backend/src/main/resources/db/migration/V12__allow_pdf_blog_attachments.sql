ALTER TABLE blog_attachments
    DROP CONSTRAINT blog_attachments_media_check;

ALTER TABLE blog_attachments
    ADD CONSTRAINT blog_attachments_media_check
        CHECK (media_type IN ('image/png', 'image/jpeg', 'application/pdf'));
