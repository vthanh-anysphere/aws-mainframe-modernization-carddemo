-- DRAFT generated from CVACT02Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvact02y (
    card_num VARCHAR(16) NOT NULL,
    card_acct_id BIGINT NOT NULL,
    card_cvv_cd INTEGER NOT NULL,
    card_embossed_name VARCHAR(50) NOT NULL,
    card_expiraion_date VARCHAR(10) NOT NULL,
    card_active_status CHAR(1) NOT NULL
);

-- REVIEW REQUIRED:
--   card_acct_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   card_cvv_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
