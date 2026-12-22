-- Run in the existing project database in Navicat. Requires community_event.
-- Repeatable and non-destructive; original titles, venues, descriptions and registrations are not modified.
CREATE TABLE IF NOT EXISTS community_event_translation (
    event_id INT NOT NULL,
    field_name VARCHAR(16) NOT NULL,
    target_locale VARCHAR(2) NOT NULL,
    source_hash CHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    translated_text MEDIUMTEXT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempt_count INT NOT NULL DEFAULT 0,
    next_attempt_at DATETIME NULL,
    claim_token VARCHAR(36) NULL,
    lease_until DATETIME NULL,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (event_id, field_name, target_locale),
    KEY idx_event_translation_due (status, next_attempt_at),
    CONSTRAINT fk_event_translation_event FOREIGN KEY (event_id)
        REFERENCES community_event(id) ON DELETE CASCADE,
    CONSTRAINT chk_event_translation_field CHECK (field_name IN ('title','venue','description')),
    CONSTRAINT chk_event_translation_locale CHECK (target_locale IN ('zh','en','ms'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- Published historical events are automatically processed by the application after startup.
SELECT field_name, target_locale, status, COUNT(*) AS row_count
FROM community_event_translation
GROUP BY field_name, target_locale, status
ORDER BY field_name, target_locale, status;
