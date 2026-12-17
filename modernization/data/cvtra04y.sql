-- DRAFT generated from CVTRA04Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvtra04y (
    tran_type_cd CHAR(2) NOT NULL,
    tran_cat_cd INTEGER NOT NULL,
    tran_cat_type_desc VARCHAR(50) NOT NULL
);

-- REVIEW REQUIRED:
--   tran_cat_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
