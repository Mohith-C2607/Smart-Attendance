-- Safe on a database that already has the Phase 1 `users` table (created by ddl-auto) and on an empty one.
CREATE TABLE IF NOT EXISTS users (
    id            BIGSERIAL PRIMARY KEY,
    name          VARCHAR(120) NOT NULL,
    email         VARCHAR(160) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL
);
ALTER TABLE users ADD COLUMN IF NOT EXISTS status     VARCHAR(20) NOT NULL DEFAULT 'ACTIVE';
ALTER TABLE users ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ NOT NULL DEFAULT now();
CREATE UNIQUE INDEX IF NOT EXISTS ux_users_email_lower ON users (lower(email));

CREATE TABLE classes (
    id              BIGSERIAL PRIMARY KEY,
    code            VARCHAR(40)  NOT NULL,
    name            VARCHAR(160) NOT NULL,
    section         VARCHAR(40)  NOT NULL DEFAULT '',
    term            VARCHAR(40)  NOT NULL,
    archived        BOOLEAN      NOT NULL DEFAULT FALSE,
    match_threshold DOUBLE PRECISION,
    CONSTRAINT uq_class UNIQUE (code, section, term),
    CONSTRAINT ck_threshold CHECK (match_threshold IS NULL OR (match_threshold > 0 AND match_threshold <= 1))
);

CREATE TABLE class_teachers (
    class_id BIGINT NOT NULL REFERENCES classes (id) ON DELETE CASCADE,
    user_id  BIGINT NOT NULL REFERENCES users (id)   ON DELETE CASCADE,
    PRIMARY KEY (class_id, user_id)
);

CREATE TABLE students (
    id         BIGSERIAL PRIMARY KEY,
    roll_no    VARCHAR(40)  NOT NULL,
    name       VARCHAR(120) NOT NULL,
    email      VARCHAR(160),
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    consent_by BIGINT REFERENCES users (id),
    consent_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX ux_students_roll ON students (lower(roll_no));

CREATE TABLE class_students (
    class_id   BIGINT NOT NULL REFERENCES classes (id)  ON DELETE CASCADE,
    student_id BIGINT NOT NULL REFERENCES students (id) ON DELETE CASCADE,
    PRIMARY KEY (class_id, student_id)
);
CREATE INDEX ix_class_students_student ON class_students (student_id);

-- Template only: AES-256-GCM encrypted vector. No face image is ever stored (NFR-PRV-01).
CREATE TABLE face_templates (
    id            BIGSERIAL PRIMARY KEY,
    student_id    BIGINT      NOT NULL UNIQUE REFERENCES students (id) ON DELETE CASCADE,
    template      BYTEA       NOT NULL,
    model_version VARCHAR(60) NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE sessions (
    id           BIGSERIAL PRIMARY KEY,
    class_id     BIGINT      NOT NULL REFERENCES classes (id),
    teacher_id   BIGINT      NOT NULL REFERENCES users (id),
    starts_at    TIMESTAMPTZ NOT NULL,
    ends_at      TIMESTAMPTZ NOT NULL,
    status       VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    finalized_at TIMESTAMPTZ,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_session_time CHECK (ends_at > starts_at),
    CONSTRAINT ck_session_status CHECK (status IN ('OPEN', 'FINALIZED'))
);
CREATE INDEX ix_sessions_class_start ON sessions (class_id, starts_at);

CREATE TABLE attendance (
    id         BIGSERIAL PRIMARY KEY,
    session_id BIGINT      NOT NULL REFERENCES sessions (id) ON DELETE CASCADE,
    student_id BIGINT      NOT NULL REFERENCES students (id),
    status     VARCHAR(20) NOT NULL,
    score      DOUBLE PRECISION,
    source     VARCHAR(20) NOT NULL,
    marked_at  TIMESTAMPTZ,
    CONSTRAINT uq_attendance UNIQUE (session_id, student_id),          -- FR-ATT-06
    CONSTRAINT ck_att_status CHECK (status IN ('PRESENT', 'ABSENT', 'LATE', 'EXCUSED')),
    CONSTRAINT ck_att_source CHECK (source IN ('AUTO', 'MANUAL'))
);
CREATE INDEX ix_attendance_student ON attendance (student_id);

-- Append-only: the application only ever inserts here (FR-ATT-09).
CREATE TABLE attendance_audit (
    id            BIGSERIAL PRIMARY KEY,
    attendance_id BIGINT      NOT NULL REFERENCES attendance (id) ON DELETE CASCADE,
    changed_by    BIGINT      NOT NULL REFERENCES users (id),
    old_status    VARCHAR(20) NOT NULL,
    new_status    VARCHAR(20) NOT NULL,
    reason        TEXT        NOT NULL,
    changed_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_attendance ON attendance_audit (attendance_id);

-- Match result, score and bounding box only; never the face image (FR-ATT-11).
CREATE TABLE session_detections (
    id          BIGSERIAL PRIMARY KEY,
    session_id  BIGINT           NOT NULL REFERENCES sessions (id) ON DELETE CASCADE,
    student_id  BIGINT REFERENCES students (id) ON DELETE SET NULL,
    score       DOUBLE PRECISION NOT NULL,
    matched     BOOLEAN          NOT NULL,
    flagged     BOOLEAN          NOT NULL DEFAULT FALSE,
    flag_reason VARCHAR(40),
    box_x       INTEGER NOT NULL, box_y INTEGER NOT NULL, box_w INTEGER NOT NULL, box_h INTEGER NOT NULL,
    image_w     INTEGER NOT NULL, image_h INTEGER NOT NULL,
    created_at  TIMESTAMPTZ      NOT NULL DEFAULT now()
);
CREATE INDEX ix_detections_session ON session_detections (session_id);
