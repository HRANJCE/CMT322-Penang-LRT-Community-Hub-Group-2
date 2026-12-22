-- Back up the selected database, stop the backend, then run in Navicat.
-- Select your existing project database before executing. Requires the
-- community_event_registration table introduced by the registration migration.
CREATE TABLE IF NOT EXISTS community_event_attendance (
    registration_id INT NOT NULL,
    pass_token CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    issued_at DATETIME NOT NULL,
    checked_in_at DATETIME NULL,
    checked_in_by_role VARCHAR(16) NULL,
    checked_in_by INT NULL,
    PRIMARY KEY (registration_id),
    UNIQUE KEY uk_attendance_pass_token (pass_token),
    CONSTRAINT fk_attendance_registration FOREIGN KEY (registration_id)
        REFERENCES community_event_registration(id) ON DELETE CASCADE,
    CONSTRAINT chk_attendance_actor CHECK (
        (checked_in_at IS NULL AND checked_in_by_role IS NULL AND checked_in_by IS NULL)
        OR (checked_in_at IS NOT NULL AND checked_in_by_role IS NOT NULL AND checked_in_by IS NOT NULL AND checked_in_by_role IN ('ADMIN','STAFF') AND checked_in_by > 0)
    )
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Existing registration records remain unchanged. Existing active registrants
-- receive a pass when opening it; no historical attendance is fabricated.
SELECT COUNT(*) AS attendance_schema_columns
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND table_name = 'community_event_attendance'
  AND column_name IN ('registration_id','pass_token','issued_at',
                      'checked_in_at','checked_in_by_role','checked_in_by');
