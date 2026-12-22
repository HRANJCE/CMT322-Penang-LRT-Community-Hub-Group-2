-- Select the actual project database in Navicat before executing.
-- Safe to run again; no DROP, DELETE, or updates to existing feedback.
CREATE TABLE IF NOT EXISTS feedback_translation (
  feedback_id INT NOT NULL,
  field_name VARCHAR(40) NOT NULL,
  target_locale VARCHAR(2) NOT NULL,
  source_hash CHAR(64) NOT NULL,
  translated_text TEXT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  attempt_count INT NOT NULL DEFAULT 0,
  next_attempt_at DATETIME NULL,
  claim_token VARCHAR(36) NULL,
  lease_until DATETIME NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (feedback_id, field_name, target_locale),
  KEY idx_feedback_translation_due (status, next_attempt_at),
  CONSTRAINT fk_private_feedback_translation FOREIGN KEY (feedback_id)
    REFERENCES community_feedback(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS feedback_history_translation (
  history_id INT NOT NULL,
  target_locale VARCHAR(2) NOT NULL,
  source_hash CHAR(64) NOT NULL,
  translated_text TEXT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
  attempt_count INT NOT NULL DEFAULT 0,
  next_attempt_at DATETIME NULL,
  claim_token VARCHAR(36) NULL,
  lease_until DATETIME NULL,
  updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (history_id, target_locale),
  KEY idx_feedback_history_translation_due (status, next_attempt_at),
  CONSTRAINT fk_private_history_translation FOREIGN KEY (history_id)
    REFERENCES feedback_history(id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Existing feedback is discovered automatically by the server after startup.
-- Verify both tables:
SHOW TABLES LIKE 'feedback%translation';
