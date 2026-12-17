-- DRAFT generated from CCPAURQY.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE ccpaurqy (
    pa_rq_auth_date CHAR(6) NOT NULL,
    pa_rq_auth_time CHAR(6) NOT NULL,
    pa_rq_card_num VARCHAR(16) NOT NULL,
    pa_rq_auth_type CHAR(4) NOT NULL,
    pa_rq_card_expiry_date CHAR(4) NOT NULL,
    pa_rq_message_type CHAR(6) NOT NULL,
    pa_rq_message_source CHAR(6) NOT NULL,
    pa_rq_processing_code INTEGER NOT NULL,
    pa_rq_transaction_amt VARCHAR(14) NOT NULL,
    pa_rq_merchant_catagory_code CHAR(4) NOT NULL,
    pa_rq_acqr_country_code CHAR(3) NOT NULL,
    pa_rq_pos_entry_mode INTEGER NOT NULL,
    pa_rq_merchant_id VARCHAR(15) NOT NULL,
    pa_rq_merchant_name VARCHAR(22) NOT NULL,
    pa_rq_merchant_city VARCHAR(13) NOT NULL,
    pa_rq_merchant_state CHAR(2) NOT NULL,
    pa_rq_merchant_zip VARCHAR(9) NOT NULL,
    pa_rq_transaction_id VARCHAR(15) NOT NULL
);

-- REVIEW REQUIRED:
--   pa_rq_processing_code: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   pa_rq_transaction_amt: edited PIC in a record layout: confirm it is really persisted
--   pa_rq_pos_entry_mode: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
