-- DRAFT generated from CVTRA02Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvtra02y (
    dis_acct_group_id VARCHAR(10) NOT NULL,
    dis_tran_type_cd CHAR(2) NOT NULL,
    dis_tran_cat_cd INTEGER NOT NULL,
    dis_int_rate NUMERIC(6,2) NOT NULL
);

-- REVIEW REQUIRED:
--   dis_tran_cat_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
