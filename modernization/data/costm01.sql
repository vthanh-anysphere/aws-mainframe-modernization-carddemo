-- DRAFT generated from COSTM01.CPY by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE costm01 (
    trnx_card_num VARCHAR(16) NOT NULL,
    trnx_id VARCHAR(16) NOT NULL,
    trnx_type_cd CHAR(2) NOT NULL,
    trnx_cat_cd INTEGER NOT NULL,
    trnx_source VARCHAR(10) NOT NULL,
    trnx_desc VARCHAR(100) NOT NULL,
    trnx_amt NUMERIC(11,2) NOT NULL,
    trnx_merchant_id INTEGER NOT NULL,
    trnx_merchant_name VARCHAR(50) NOT NULL,
    trnx_merchant_city VARCHAR(50) NOT NULL,
    trnx_merchant_zip VARCHAR(10) NOT NULL,
    trnx_orig_ts VARCHAR(26) NOT NULL,
    trnx_proc_ts VARCHAR(26) NOT NULL
);

-- REVIEW REQUIRED:
--   trnx_cat_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   trnx_merchant_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
