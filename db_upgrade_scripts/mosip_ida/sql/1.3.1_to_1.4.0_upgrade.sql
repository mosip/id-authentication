\c mosip_ida

-- ------------------------------------------------------------------------------------------
-- Upgrade script for migrating Spring Batch to 6.0 as part of the Spring Boot 4 migration.
-- The batch_* tables are unchanged; only the job instance sequence was renamed.
-- ------------------------------------------------------------------------------------------
ALTER SEQUENCE BATCH_JOB_SEQ RENAME TO BATCH_JOB_INSTANCE_SEQ;

-- ------------------------------------------------------------------------------------------
-- 1.4.0 stores otp_hash as SHA-512 (128 hex chars) via
-- IdAuthSecurityManager.sha512DigestAsPlainText (issue #1863). Existing rows cannot be rehashed.
--
-- NOTE: Copy live rows to ida.otp_transaction_archived first, then delete from
-- ida.otp_transaction. The archive is an operator snapshot only; the application
-- does not read it. Do not drop ida.otp_transaction — OTP authentication still uses it.
-- CREATE TABLE IF NOT EXISTS keeps an existing archive if this script is re-run.
-- This hop is one-way; there is no rollback of these rows.
-- An OTP issued just before deploy will not validate; the individual requests a new one.
-- ------------------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS ida.otp_transaction_archived AS
    SELECT * FROM ida.otp_transaction;

COMMENT ON TABLE ida.otp_transaction_archived IS
    'Archive of ida.otp_transaction taken before 1.3.1 to 1.4.0 OTP hash change. Operator snapshot only; not used by the application.';

DELETE FROM ida.otp_transaction;
