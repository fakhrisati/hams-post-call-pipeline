CREATE DATABASE IF NOT EXISTS hams_pipeline;
USE hams_pipeline;

CREATE TABLE calls (
    id BIGINT PRIMARY KEY, -- callId sent by the contact center (not auto-generated)
    tenant_id BIGINT NOT NULL,
    recording_link TEXT NOT NULL,
    call_ended_at TIMESTAMP NOT NULL,
    status VARCHAR(32) NOT NULL, -- PROCESSING, COMPLETED, PARTIAL_FAILURE, FAILED
    scoring_version INT NOT NULL DEFAULT 1,
    transcript LONGTEXT NULL,
    summary LONGTEXT NULL,
    score INT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_calls_tenant_ended (tenant_id, call_ended_at)
);

CREATE TABLE call_steps (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    call_id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    step_type VARCHAR(32) NOT NULL, -- TRANSCRIBE, SUMMARIZE, SCORE, CRM, WEBHOOK
    step_version INT NOT NULL DEFAULT 1,
    status VARCHAR(32) NOT NULL, -- PENDING, READY, IN_PROGRESS, COMPLETED, FAILED
    idempotency_key VARCHAR(160) NOT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_run_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_until TIMESTAMP NULL,
    last_error TEXT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NULL DEFAULT NULL ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_call_step_version (call_id, step_type, step_version),
    UNIQUE KEY uk_idempotency_key (idempotency_key),
    INDEX idx_claim_poll (step_type, status, next_run_at, locked_until),
    INDEX idx_call_version_status (call_id, step_version, status),
    CONSTRAINT fk_steps_call FOREIGN KEY (call_id) REFERENCES calls(id)
);
