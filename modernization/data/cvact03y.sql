-- DRAFT generated from CVACT03Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvact03y (
    xref_card_num VARCHAR(16) NOT NULL,
    xref_cust_id INTEGER NOT NULL,
    xref_acct_id BIGINT NOT NULL
);

-- REVIEW REQUIRED:
--   xref_cust_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   xref_acct_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
