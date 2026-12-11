USE project322;

-- Check invalid usernames and unexpected account roles.
SELECT _utf8mb4'ADMIN' COLLATE utf8mb4_0900_ai_ci AS account_type,
       id, CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci AS username
FROM admin
WHERE NOT (role <=> 'ADMIN') OR username IS NULL OR TRIM(username) = ''
   OR OCTET_LENGTH(username) <> OCTET_LENGTH(TRIM(username))
UNION ALL
SELECT _utf8mb4'STAFF' COLLATE utf8mb4_0900_ai_ci, id,
       CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci
FROM staff
WHERE NOT (role <=> 'STAFF') OR username IS NULL OR TRIM(username) = ''
   OR OCTET_LENGTH(username) <> OCTET_LENGTH(TRIM(username))
UNION ALL
SELECT _utf8mb4'COMMUNITY_USER' COLLATE utf8mb4_0900_ai_ci, id,
       CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci
FROM community_user
WHERE NOT (role <=> 'USER') OR username IS NULL OR TRIM(username) = ''
   OR OCTET_LENGTH(username) <> OCTET_LENGTH(TRIM(username));

-- Check duplicates using the registry collation.
SELECT username, COUNT(*) AS account_count,
       GROUP_CONCAT(CONCAT(account_type, ':', account_id) ORDER BY account_type, account_id) AS accounts
FROM (
    SELECT CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci AS username,
           _utf8mb4'ADMIN' COLLATE utf8mb4_0900_ai_ci AS account_type, id AS account_id
    FROM admin
    UNION ALL
    SELECT CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci,
           _utf8mb4'STAFF' COLLATE utf8mb4_0900_ai_ci, id
    FROM staff
    UNION ALL
    SELECT CONVERT(username USING utf8mb4) COLLATE utf8mb4_0900_ai_ci,
           _utf8mb4'COMMUNITY_USER' COLLATE utf8mb4_0900_ai_ci, id
    FROM community_user
) AS account_rows
WHERE username IS NOT NULL AND TRIM(username) <> ''
GROUP BY username
HAVING COUNT(*) > 1;
