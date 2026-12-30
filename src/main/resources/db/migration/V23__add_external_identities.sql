CREATE TABLE external_identity (
    id UUID PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES _user(id) ON DELETE CASCADE,
    provider VARCHAR(32) NOT NULL,
    issuer VARCHAR(512) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    CONSTRAINT uk_external_provider_issuer_subject UNIQUE (provider, issuer, subject),
    CONSTRAINT uk_external_user_provider UNIQUE (user_id, provider)
);