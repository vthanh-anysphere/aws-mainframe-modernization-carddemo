-- DRAFT generated from CIPAUDTY.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cipaudty (
    pa_auth_date_9c INTEGER NOT NULL,
    pa_auth_time_9c INTEGER NOT NULL,
    pa_auth_orig_date CHAR(6) NOT NULL,
    pa_auth_orig_time CHAR(6) NOT NULL,
    pa_card_num VARCHAR(16) NOT NULL,
    pa_auth_type CHAR(4) NOT NULL,
    pa_card_expiry_date CHAR(4) NOT NULL,
    pa_message_type CHAR(6) NOT NULL,
    pa_message_source CHAR(6) NOT NULL,
    pa_auth_id_code CHAR(6) NOT NULL,
    pa_auth_resp_code CHAR(2) NOT NULL  -- 88-levels: '00',
    pa_auth_resp_reason CHAR(4) NOT NULL,
    pa_processing_code INTEGER NOT NULL,
    pa_transaction_amt NUMERIC(12,2) NOT NULL,
    pa_approved_amt NUMERIC(12,2) NOT NULL,
    pa_merchant_catagory_code CHAR(4) NOT NULL,
    pa_acqr_country_code CHAR(3) NOT NULL,
    pa_pos_entry_mode INTEGER NOT NULL,
    pa_merchant_id VARCHAR(15) NOT NULL,
    pa_merchant_name VARCHAR(22) NOT NULL,
    pa_merchant_city VARCHAR(13) NOT NULL,
    pa_merchant_state CHAR(2) NOT NULL,
    pa_merchant_zip VARCHAR(9) NOT NULL,
    pa_transaction_id VARCHAR(15) NOT NULL,
    pa_match_status CHAR(1) NOT NULL  -- 88-levels: 'P', 'D', 'E', 'M',
    pa_auth_fraud CHAR(1) NOT NULL  -- 88-levels: 'F', 'R',
    pa_fraud_rpt_date CHAR(8) NOT NULL
);

-- REVIEW REQUIRED:
--   pa_auth_date_9c: date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   pa_auth_time_9c: date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   pa_auth_resp_code: 88-levels present: candidate CHECK constraint / Java enum
--   pa_processing_code: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   pa_pos_entry_mode: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   pa_match_status: 88-levels present: candidate CHECK constraint / Java enum
--   pa_auth_fraud: 88-levels present: candidate CHECK constraint / Java enum
