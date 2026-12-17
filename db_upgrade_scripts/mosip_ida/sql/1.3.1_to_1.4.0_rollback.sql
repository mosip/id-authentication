\c mosip_ida

-- ------------------------------------------------------------------------------------------
-- Rollback script for migrating Spring Batch back from 6.0 (Spring Boot 4 migration).
-- ------------------------------------------------------------------------------------------
ALTER SEQUENCE BATCH_JOB_INSTANCE_SEQ RENAME TO BATCH_JOB_SEQ;

-- ------------------------------------------------------------------------------------------
-- OTP hash (issue #1863): no rollback of otp_transaction rows.
-- ------------------------------------------------------------------------------------------
\echo 'ida.otp_transaction is not restored from ida.otp_transaction_bkp_1_3_1.'
\echo 'Putting those rows back would re-expose UIN/VID and OTPs in the live table.'
\echo 'OTP rows are short-lived auth challenges. Users request a new OTP. The archive table is an operator snapshot only.'
