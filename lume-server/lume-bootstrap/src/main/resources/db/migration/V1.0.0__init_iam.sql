-- Lume IAM Full Schema (PostgreSQL 17)

CREATE TABLE iam_dept (
    id          BIGINT PRIMARY KEY,
    parent_id   BIGINT       NOT NULL DEFAULT 0,
    ancestors   VARCHAR(500) NOT NULL DEFAULT '0',
    name        VARCHAR(64)  NOT NULL,
    sort_order  INTEGER      NOT NULL DEFAULT 0,
    leader      VARCHAR(64),
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT,
    updated_by  BIGINT,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_iam_dept_parent ON iam_dept (parent_id) WHERE deleted = FALSE;

CREATE TABLE iam_user (
    id              BIGINT PRIMARY KEY,
    dept_id         BIGINT,
    username        VARCHAR(64)  NOT NULL,
    password_hash   VARCHAR(128) NOT NULL,
    nickname        VARCHAR(64)  NOT NULL,
    email           VARCHAR(128),
    phone           VARCHAR(32),
    avatar          VARCHAR(512),
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    last_login_ip   VARCHAR(64),
    last_login_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by      BIGINT,
    updated_by      BIGINT,
    deleted         BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_iam_user_username ON iam_user (username) WHERE deleted = FALSE;
CREATE INDEX idx_iam_user_dept ON iam_user (dept_id) WHERE deleted = FALSE;

CREATE TABLE iam_role (
    id          BIGINT PRIMARY KEY,
    code        VARCHAR(64)  NOT NULL,
    name        VARCHAR(64)  NOT NULL,
    data_scope  VARCHAR(32)  NOT NULL DEFAULT 'ALL', -- ALL | CUSTOM | DEPT | DEPT_AND_CHILD | SELF
    sort_order  INTEGER      NOT NULL DEFAULT 0,
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    description VARCHAR(255),
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT,
    updated_by  BIGINT,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE UNIQUE INDEX uk_iam_role_code ON iam_role (code) WHERE deleted = FALSE;

CREATE TABLE iam_menu (
    id          BIGINT PRIMARY KEY,
    parent_id   BIGINT       NOT NULL DEFAULT 0,
    type        VARCHAR(16)  NOT NULL, -- DIRECTORY | MENU | BUTTON
    title       VARCHAR(64)  NOT NULL,
    path        VARCHAR(200),
    component   VARCHAR(200),
    permission  VARCHAR(128),
    icon        VARCHAR(64),
    sort_order  INTEGER      NOT NULL DEFAULT 0,
    visible     BOOLEAN      NOT NULL DEFAULT TRUE,
    status      VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by  BIGINT,
    updated_by  BIGINT,
    deleted     BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_iam_menu_parent ON iam_menu (parent_id) WHERE deleted = FALSE;

CREATE TABLE iam_user_role (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    PRIMARY KEY (user_id, role_id)
);
CREATE INDEX idx_iam_user_role_role ON iam_user_role (role_id);

CREATE TABLE iam_role_menu (
    role_id BIGINT NOT NULL,
    menu_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, menu_id)
);
CREATE INDEX idx_iam_role_menu_menu ON iam_role_menu (menu_id);

CREATE TABLE iam_role_dept (
    role_id BIGINT NOT NULL,
    dept_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, dept_id)
);
CREATE INDEX idx_iam_role_dept_dept ON iam_role_dept (dept_id);

CREATE TABLE iam_login_log (
    id          BIGINT PRIMARY KEY,
    username    VARCHAR(64)  NOT NULL,
    client_ip   VARCHAR(64),
    user_agent  VARCHAR(512),
    success     BOOLEAN      NOT NULL,
    message     VARCHAR(255),
    login_at    TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_iam_login_log_time ON iam_login_log (login_at DESC);
