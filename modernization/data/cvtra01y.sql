-- DRAFT generated from CVTRA01Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvtra01y (
    trancat_acct_id BIGINT NOT NULL,
    trancat_type_cd CHAR(2) NOT NULL,
    trancat_cd INTEGER NOT NULL,
    tran_cat_bal NUMERIC(11,2) NOT NULL
);

-- REVIEW REQUIRED:
--   trancat_acct_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   trancat_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
