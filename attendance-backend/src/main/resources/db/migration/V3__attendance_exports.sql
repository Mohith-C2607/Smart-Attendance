-- One saved Excel sheet per session, replaced when the teacher exports again.
-- Removed together with the session by the retention job (ON DELETE CASCADE).
CREATE TABLE attendance_exports (
    id          BIGSERIAL PRIMARY KEY,
    session_id  BIGINT       NOT NULL UNIQUE REFERENCES sessions (id) ON DELETE CASCADE,
    exported_by BIGINT       NOT NULL REFERENCES users (id),
    exported_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    file_name   VARCHAR(200) NOT NULL,
    content     BYTEA        NOT NULL
);
