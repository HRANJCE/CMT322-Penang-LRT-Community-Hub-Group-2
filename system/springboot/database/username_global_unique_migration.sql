USE project322;

-- Run username_global_unique_precheck.sql first. Stop if either result contains rows.
-- This migration creates the shared username registry and imports current accounts.
-- Run once after taking a full database backup.

CREATE TABLE IF NOT EXISTS account_username (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(255) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci NOT NULL,
    account_type VARCHAR(32) NOT NULL,
    account_id INT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_account_username (username),
    UNIQUE KEY uk_account_identity (account_type, account_id),
    KEY idx_account_type (account_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO account_username (username, account_type, account_id)
SELECT source.username, source.account_type, source.account_id
FROM (
    SELECT CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci AS username, _utf8mb4'ADMIN' COLLATE utf8mb4_0900_ai_ci AS account_type, id AS account_id
    FROM admin WHERE role = 'ADMIN'
    UNION ALL
    SELECT CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci AS username, _utf8mb4'STAFF' COLLATE utf8mb4_0900_ai_ci AS account_type, id AS account_id
    FROM staff WHERE role = 'STAFF'
    UNION ALL
    SELECT CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci AS username, _utf8mb4'COMMUNITY_USER' COLLATE utf8mb4_0900_ai_ci AS account_type, id AS account_id
    FROM community_user
) AS source
WHERE NOT EXISTS (
    SELECT 1
    FROM account_username existing
    WHERE existing.account_type = source.account_type
      AND existing.account_id = source.account_id
);

-- Verify that every current account has a matching registry row.
SELECT _utf8mb4'ADMIN' COLLATE utf8mb4_0900_ai_ci AS account_type, a.id, CONVERT(a.username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci AS username
FROM admin a
LEFT JOIN account_username u
    ON u.account_type = 'ADMIN' AND u.account_id = a.id AND u.username = CONVERT(a.username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci
WHERE a.role = 'ADMIN' AND u.id IS NULL
UNION ALL
SELECT _utf8mb4'STAFF' COLLATE utf8mb4_0900_ai_ci, s.id, CONVERT(s.username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci
FROM staff s
LEFT JOIN account_username u
    ON u.account_type = 'STAFF' AND u.account_id = s.id AND u.username = CONVERT(s.username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci
WHERE s.role = 'STAFF' AND u.id IS NULL
UNION ALL
SELECT _utf8mb4'COMMUNITY_USER' COLLATE utf8mb4_0900_ai_ci, c.id, CONVERT(c.username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci
FROM community_user c
LEFT JOIN account_username u
    ON u.account_type = 'COMMUNITY_USER' AND u.account_id = c.id AND u.username = CONVERT(c.username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci
WHERE u.id IS NULL;

-- The verification result above must be empty.
