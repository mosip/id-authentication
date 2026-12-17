\c mosip_ida

-- ------------------------------------------------------------------------------------------
-- Rollback script for migrating Spring Batch back from 6.0 (Spring Boot 4 migration).
-- ------------------------------------------------------------------------------------------
ALTER SEQUENCE BATCH_JOB_INSTANCE_SEQ RENAME TO BATCH_JOB_SEQ;

\echo 'ida.otp_transaction is not restored from ida.otp_transaction_archived: otp_hash format changed in 1.4.0.'
\echo 'OTPs issued on either version cannot be validated on the other; individuals request a new OTP.'
