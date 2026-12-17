-- DRAFT generated from COCOM01Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cocom01y (
    cdemo_from_tranid CHAR(4) NOT NULL,
    cdemo_from_program CHAR(8) NOT NULL,
    cdemo_to_tranid CHAR(4) NOT NULL,
    cdemo_to_program CHAR(8) NOT NULL,
    cdemo_user_id CHAR(8) NOT NULL,
    cdemo_user_type CHAR(1) NOT NULL  -- 88-levels: 'A', 'U',
    cdemo_pgm_context INTEGER NOT NULL  -- 88-levels: 0, 1,
    cdemo_cust_id INTEGER NOT NULL,
    cdemo_cust_fname VARCHAR(25) NOT NULL,
    cdemo_cust_mname VARCHAR(25) NOT NULL,
    cdemo_cust_lname VARCHAR(25) NOT NULL,
    cdemo_acct_id BIGINT NOT NULL,
    cdemo_acct_status CHAR(1) NOT NULL,
    cdemo_card_num BIGINT NOT NULL,
    cdemo_last_map CHAR(7) NOT NULL,
    cdemo_last_mapset CHAR(7) NOT NULL
);

-- REVIEW REQUIRED:
--   cdemo_user_type: 88-levels present: candidate CHECK constraint / Java enum
--   cdemo_pgm_context: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; 88-levels present: candidate CHECK constraint / Java enum
--   cdemo_cust_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   cdemo_acct_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   cdemo_card_num: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
