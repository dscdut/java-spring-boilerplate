-- Run with psql only after you verify the owner of both identifiers.
\set ON_ERROR_STOP on
BEGIN;
UPDATE users
SET role_id = (SELECT id FROM role WHERE name = 'ADMIN'),
    updated_at = CURRENT_TIMESTAMP
WHERE id = :'account_id'::bigint AND email = :'email'
RETURNING id AS granted_id
\gset
-- With no matching row, \gset stops the script before COMMIT.
COMMIT;
\echo Granted ADMIN to account :granted_id
