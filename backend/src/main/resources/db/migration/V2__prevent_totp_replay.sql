ALTER TABLE mfa_credentials
    ADD COLUMN last_used_totp_step BIGINT;
