-- Lume Platform Schema (PostgreSQL 17)

CREATE TABLE plt_config (
    id           BIGINT PRIMARY KEY,
    config_key   VARCHAR(128) NOT NULL,
    config_value TEXT         NOT NULL,
    name         VARCHAR(128) NOT NULL,
    built_in     BOOLEAN      NOT NULL DEFAULT FALSE,
    description  VARCHAR(255),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by   BIGINT,
    updated_by   BIGINT,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_plt_config_key ON plt_config (config_key) WHERE deleted = FALSE;

CREATE TABLE plt_dict_type (
    id          BIGINT PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    description VARCHAR(255),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT,
    updated_by  BIGINT,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_plt_dict_type_code ON plt_dict_type (code) WHERE deleted = FALSE;

CREATE TABLE plt_dict_item (
    id          BIGINT PRIMARY KEY,
    dict_code   VARCHAR(64)  NOT NULL,
    label       VARCHAR(64)  NOT NULL,
    value       VARCHAR(64)  NOT NULL,
    tone        VARCHAR(32),
    sort_order  INTEGER      NOT NULL DEFAULT 0,
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT,
    updated_by  BIGINT,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_plt_dict_item_code ON plt_dict_item (dict_code) WHERE deleted = FALSE;
CREATE UNIQUE INDEX uk_plt_dict_item_code_value ON plt_dict_item (dict_code, value) WHERE deleted = FALSE;

CREATE TABLE plt_notice (
    id           BIGINT PRIMARY KEY,
    title        VARCHAR(128) NOT NULL,
    category     VARCHAR(32)  NOT NULL DEFAULT 'ANNOUNCEMENT', -- ANNOUNCEMENT | RELEASE | MAINTENANCE
    content      TEXT         NOT NULL,
    pinned       BOOLEAN      NOT NULL DEFAULT FALSE,
    status       VARCHAR(16)  NOT NULL DEFAULT 'PUBLISHED',    -- DRAFT | PUBLISHED | ARCHIVED
    published_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by   BIGINT,
    updated_by   BIGINT,
    deleted      BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_plt_notice_status ON plt_notice (status, pinned DESC, published_at DESC NULLS LAST, created_at DESC) WHERE deleted = FALSE;

CREATE TABLE plt_message (
    id            BIGINT PRIMARY KEY,
    recipient_id  BIGINT       NOT NULL,
    title         VARCHAR(128) NOT NULL,
    content       TEXT         NOT NULL,
    category      VARCHAR(32)  NOT NULL DEFAULT 'SYSTEM',
    read          BOOLEAN      NOT NULL DEFAULT FALSE,
    read_at       TIMESTAMPTZ,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_plt_message_recipient ON plt_message (recipient_id, read, created_at DESC);

CREATE TABLE plt_file (
    id            BIGINT PRIMARY KEY,
    storage_key   VARCHAR(512) NOT NULL,
    provider      VARCHAR(32)  NOT NULL,
    original_name VARCHAR(255) NOT NULL,
    content_type  VARCHAR(128),
    file_size     BIGINT       NOT NULL,
    url           VARCHAR(1024) NOT NULL,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by    BIGINT,
    updated_by    BIGINT,
    deleted       BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_plt_file_storage_key ON plt_file (storage_key) WHERE deleted = FALSE;

CREATE TABLE plt_audit_log (
    id            BIGINT PRIMARY KEY,
    module        VARCHAR(64)  NOT NULL,
    action        VARCHAR(64)  NOT NULL,
    http_method   VARCHAR(16),
    request_uri   VARCHAR(255),
    client_ip     VARCHAR(64),
    operator_id   BIGINT,
    operator_name VARCHAR(64),
    success       BOOLEAN      NOT NULL,
    error_message VARCHAR(500),
    duration_ms   BIGINT       NOT NULL DEFAULT 0,
    trace_id      VARCHAR(64),
    occurred_at   TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_plt_audit_log_time ON plt_audit_log (occurred_at DESC);
