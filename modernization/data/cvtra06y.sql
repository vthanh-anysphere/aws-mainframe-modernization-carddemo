-- DRAFT generated from CVTRA06Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvtra06y (
    dalytran_id VARCHAR(16) NOT NULL,
    dalytran_type_cd CHAR(2) NOT NULL,
    dalytran_cat_cd INTEGER NOT NULL,
    dalytran_source VARCHAR(10) NOT NULL,
    dalytran_desc VARCHAR(100) NOT NULL,
    dalytran_amt NUMERIC(11,2) NOT NULL,
    dalytran_merchant_id INTEGER NOT NULL,
    dalytran_merchant_name VARCHAR(50) NOT NULL,
    dalytran_merchant_city VARCHAR(50) NOT NULL,
    dalytran_merchant_zip VARCHAR(10) NOT NULL,
    dalytran_card_num VARCHAR(16) NOT NULL,
    dalytran_orig_ts VARCHAR(26) NOT NULL,
    dalytran_proc_ts VARCHAR(26) NOT NULL
);

-- REVIEW REQUIRED:
--   dalytran_cat_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   dalytran_merchant_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
