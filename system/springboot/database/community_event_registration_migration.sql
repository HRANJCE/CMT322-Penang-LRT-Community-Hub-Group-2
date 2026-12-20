USE project322;

-- Back up the database and stop the backend before running this migration.
-- Existing events keep registration disabled until an administrator enables it.
-- Step 1: Create the registration table before adding optional event columns.
-- Run all statements in the same query window.
CREATE TABLE IF NOT EXISTS community_event_registration (
    id INT NOT NULL AUTO_INCREMENT,
    event_id INT NOT NULL,
    user_id INT NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'REGISTERED',
    registered_at DATETIME NOT NULL,
    cancelled_at DATETIME NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_event_user (event_id, user_id),
    KEY idx_event_registration_status (event_id, status),
    KEY idx_user_registration (user_id, id),
    CONSTRAINT fk_registration_event FOREIGN KEY (event_id) REFERENCES community_event(id) ON DELETE RESTRICT,
    CONSTRAINT fk_registration_user FOREIGN KEY (user_id) REFERENCES community_user(id) ON DELETE RESTRICT,
    CONSTRAINT chk_registration_status CHECK (status IN ('REGISTERED', 'CANCELLED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- Step 2: Add any missing event settings without replacing existing rows.
SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'community_event' AND column_name = 'capacity') = 0,
    'ALTER TABLE community_event ADD COLUMN capacity INT NOT NULL DEFAULT 0',
    'SELECT 1');
PREPARE event_patch FROM @sql;
EXECUTE event_patch;
DEALLOCATE PREPARE event_patch;

SET @sql = IF((SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'community_event' AND column_name = 'registration_deadline') = 0,
    'ALTER TABLE community_event ADD COLUMN registration_deadline DATETIME NULL',
    'SELECT 1');
PREPARE event_patch FROM @sql;
EXECUTE event_patch;
DEALLOCATE PREPARE event_patch;

-- Step 3: Verify the required schema. The registration_schema_columns result must be 8.
SHOW TABLES LIKE 'community_event_registration';
SHOW COLUMNS FROM community_event;
SHOW CREATE TABLE community_event_registration;

SELECT COUNT(*) AS registration_schema_columns
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'community_event' AND column_name IN ('capacity', 'registration_deadline'))
    OR (table_name = 'community_event_registration' AND column_name IN
        ('id', 'event_id', 'user_id', 'status', 'registered_at', 'cancelled_at')));

SELECT id, title, capacity, registration_deadline, start_time, status
FROM community_event
ORDER BY id DESC;
