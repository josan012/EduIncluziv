ALTER TABLE auth_action_tokens
    ALTER COLUMN token_hash TYPE VARCHAR(64)
    USING rtrim(token_hash)::VARCHAR(64);
