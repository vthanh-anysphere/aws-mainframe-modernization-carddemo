-- DRAFT generated from CVTRA05Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvtra05y (
    tran_id VARCHAR(16) NOT NULL,
    tran_type_cd CHAR(2) NOT NULL,
    tran_cat_cd INTEGER NOT NULL,
    tran_source VARCHAR(10) NOT NULL,
    tran_desc VARCHAR(100) NOT NULL,
    tran_amt NUMERIC(11,2) NOT NULL,
    tran_merchant_id INTEGER NOT NULL,
    tran_merchant_name VARCHAR(50) NOT NULL,
    tran_merchant_city VARCHAR(50) NOT NULL,
    tran_merchant_zip VARCHAR(10) NOT NULL,
    tran_card_num VARCHAR(16) NOT NULL,
    tran_orig_ts VARCHAR(26) NOT NULL,
    tran_proc_ts VARCHAR(26) NOT NULL
);

-- REVIEW REQUIRED:
--   tran_cat_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   tran_merchant_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
