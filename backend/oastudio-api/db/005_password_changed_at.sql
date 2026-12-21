-- Tokens issued before an admin's last password change or reset are rejected.
-- Run once against oastudio_db before starting the API (ddl-auto=validate).
ALTER TABLE admins ADD COLUMN IF NOT EXISTS password_changed_at TIMESTAMP(6) WITH TIME ZONE;
