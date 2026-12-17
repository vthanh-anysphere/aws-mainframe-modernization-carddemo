-- DRAFT generated from CVACT01Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvact01y (
    acct_id BIGINT NOT NULL,
    acct_active_status CHAR(1) NOT NULL,
    acct_curr_bal NUMERIC(12,2) NOT NULL,
    acct_credit_limit NUMERIC(12,2) NOT NULL,
    acct_cash_credit_limit NUMERIC(12,2) NOT NULL,
    acct_open_date VARCHAR(10) NOT NULL,
    acct_expiraion_date VARCHAR(10) NOT NULL,
    acct_reissue_date VARCHAR(10) NOT NULL,
    acct_curr_cyc_credit NUMERIC(12,2) NOT NULL,
    acct_curr_cyc_debit NUMERIC(12,2) NOT NULL,
    acct_addr_zip VARCHAR(10) NOT NULL,
    acct_group_id VARCHAR(10) NOT NULL
);

-- REVIEW REQUIRED:
--   acct_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
