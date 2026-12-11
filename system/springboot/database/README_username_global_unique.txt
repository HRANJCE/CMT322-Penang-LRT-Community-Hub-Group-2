CMT322 - Global Username Uniqueness Patch

Scope
- Admin, Staff, and CommunityUser usernames share one global namespace.
- The account_username table uses utf8mb4_0900_ai_ci, matching the current community_user table collation recorded in the project data-source metadata. Username matching is case-insensitive and accent-insensitive.
- Registration writes the account row and registry row in one Spring transaction. A duplicate registry key rolls back the new account row.
- Deleting an Admin or Staff account releases its registry row in the same transaction. CommunityUser username changes/deletion are not currently exposed by this project.

Apply safely
1. Stop the Spring Boot application.
2. Make a full backup of project322, including table data (not Structure Only).
3. Open and run username_global_unique_precheck.sql in MySQL Workbench. Both result grids must be empty. The first check also flags usernames with leading or trailing spaces. If any row appears, stop and resolve the conflicting/missing usernames first.
4. Run username_global_unique_migration.sql once.
5. Confirm each account_type count matches the corresponding source table count.
6. Replace the project files with this patch, then reload Maven and run the backend.

Important
- Do not run the migration before the precheck.
- Do not run the migration repeatedly as a routine operation. The INSERT is designed to skip an already registered account identity, but an existing username conflict will still fail on the unique key.
- The application must be upgraded together with the database migration. Older application versions do not write to account_username.
- This patch does not connect to or modify your local database.
