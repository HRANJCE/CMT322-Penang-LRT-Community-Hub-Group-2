USE project322;

-- Run the whole file after backing up the database.
-- Members reuse existing STAFF accounts.
CREATE TABLE IF NOT EXISTS community_event_committee (
    event_id INT NOT NULL,
    staff_id INT NOT NULL,
    duty VARCHAR(100) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (event_id, staff_id),
    KEY idx_committee_staff (staff_id, event_id),
    CONSTRAINT fk_committee_event FOREIGN KEY (event_id) REFERENCES community_event(id) ON DELETE RESTRICT,
    CONSTRAINT fk_committee_staff FOREIGN KEY (staff_id) REFERENCES staff(id) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE IF NOT EXISTS community_event_task (
    id INT NOT NULL AUTO_INCREMENT,
    event_id INT NOT NULL,
    staff_id INT NOT NULL,
    title VARCHAR(180) NOT NULL,
    category VARCHAR(24) NOT NULL,
    description TEXT NOT NULL,
    due_time DATETIME NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    KEY idx_task_member (event_id, staff_id),
    KEY idx_task_status (event_id, status, due_time, id),
    CONSTRAINT fk_task_member FOREIGN KEY (event_id, staff_id)
        REFERENCES community_event_committee(event_id, staff_id) ON DELETE RESTRICT,
    CONSTRAINT chk_event_task_status CHECK (status IN ('PENDING','IN_PROGRESS','COMPLETED')),
    CONSTRAINT chk_event_task_category CHECK (category IN ('VENUE','EQUIPMENT','COMMUNICATION','SAFETY','TRANSPORT','OTHER'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

SHOW TABLES LIKE 'community_event_committee';
SHOW TABLES LIKE 'community_event_task';

-- This result must be 14.
SELECT COUNT(*) AS logistics_schema_columns
FROM information_schema.columns
WHERE table_schema = DATABASE()
  AND ((table_name = 'community_event_committee' AND column_name IN
        ('event_id','staff_id','duty','created_at'))
    OR (table_name = 'community_event_task' AND column_name IN
        ('id','event_id','staff_id','title','category','description','due_time',
         'status','created_at','updated_at')));
