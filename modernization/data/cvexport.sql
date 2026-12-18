-- DRAFT generated from CVEXPORT.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvexport (
    export_rec_type CHAR(1) NOT NULL,
    export_timestamp VARCHAR(26) NOT NULL,
    export_date VARCHAR(10) NOT NULL,
    export_date_time_sep CHAR(1) NOT NULL,
    export_time VARCHAR(15) NOT NULL,
    export_sequence_num INTEGER NOT NULL,
    export_branch_id CHAR(4) NOT NULL,
    export_region_code CHAR(5) NOT NULL,
    export_record_data VARCHAR(460) NOT NULL,
    exp_cust_id INTEGER NOT NULL,
    exp_cust_first_name VARCHAR(25) NOT NULL,
    exp_cust_middle_name VARCHAR(25) NOT NULL,
    exp_cust_last_name VARCHAR(25) NOT NULL,
    exp_cust_addr_line VARCHAR(50) NOT NULL,
    exp_cust_addr_state_cd CHAR(2) NOT NULL,
    exp_cust_addr_country_cd CHAR(3) NOT NULL,
    exp_cust_addr_zip VARCHAR(10) NOT NULL,
    exp_cust_phone_num VARCHAR(15) NOT NULL,
    exp_cust_ssn INTEGER NOT NULL,
    exp_cust_govt_issued_id VARCHAR(20) NOT NULL,
    exp_cust_dob_yyyy_mm_dd VARCHAR(10) NOT NULL,
    exp_cust_eft_account_id VARCHAR(10) NOT NULL,
    exp_cust_pri_card_holder_ind CHAR(1) NOT NULL,
    exp_cust_fico_credit_score INTEGER NOT NULL,
    exp_acct_id BIGINT NOT NULL,
    exp_acct_active_status CHAR(1) NOT NULL,
    exp_acct_curr_bal NUMERIC(12,2) NOT NULL,
    exp_acct_credit_limit NUMERIC(12,2) NOT NULL,
    exp_acct_cash_credit_limit NUMERIC(12,2) NOT NULL,
    exp_acct_open_date VARCHAR(10) NOT NULL,
    exp_acct_expiraion_date VARCHAR(10) NOT NULL,
    exp_acct_reissue_date VARCHAR(10) NOT NULL,
    exp_acct_curr_cyc_credit NUMERIC(12,2) NOT NULL,
    exp_acct_curr_cyc_debit NUMERIC(12,2) NOT NULL,
    exp_acct_addr_zip VARCHAR(10) NOT NULL,
    exp_acct_group_id VARCHAR(10) NOT NULL,
    exp_tran_id VARCHAR(16) NOT NULL,
    exp_tran_type_cd CHAR(2) NOT NULL,
    exp_tran_cat_cd INTEGER NOT NULL,
    exp_tran_source VARCHAR(10) NOT NULL,
    exp_tran_desc VARCHAR(100) NOT NULL,
    exp_tran_amt NUMERIC(11,2) NOT NULL,
    exp_tran_merchant_id INTEGER NOT NULL,
    exp_tran_merchant_name VARCHAR(50) NOT NULL,
    exp_tran_merchant_city VARCHAR(50) NOT NULL,
    exp_tran_merchant_zip VARCHAR(10) NOT NULL,
    exp_tran_card_num VARCHAR(16) NOT NULL,
    exp_tran_orig_ts VARCHAR(26) NOT NULL,
    exp_tran_proc_ts VARCHAR(26) NOT NULL,
    exp_xref_card_num VARCHAR(16) NOT NULL,
    exp_xref_cust_id INTEGER NOT NULL,
    exp_xref_acct_id BIGINT NOT NULL,
    exp_card_num VARCHAR(16) NOT NULL,
    exp_card_acct_id BIGINT NOT NULL,
    exp_card_cvv_cd SMALLINT NOT NULL,
    exp_card_embossed_name VARCHAR(50) NOT NULL,
    exp_card_expiraion_date VARCHAR(10) NOT NULL,
    exp_card_active_status CHAR(1) NOT NULL
);

-- REVIEW REQUIRED:
--   export_sequence_num: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_cust_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_cust_addr_line: inside OCCURS group EXP-CUST-ADDR-LINES: normally a child table, not repeated columns
--   exp_cust_phone_num: inside OCCURS group EXP-CUST-PHONE-NUMS: normally a child table, not repeated columns
--   exp_cust_ssn: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_cust_fico_credit_score: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_acct_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_tran_cat_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_tran_merchant_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_xref_cust_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_xref_acct_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_card_acct_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   exp_card_cvv_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
