-- Local directory membership from validated Keycloak group claims.
-- Existing users are classified on their next synchronization (/api/users/me).
ALTER TABLE app_user ADD COLUMN faculty_member boolean NOT NULL DEFAULT false;
