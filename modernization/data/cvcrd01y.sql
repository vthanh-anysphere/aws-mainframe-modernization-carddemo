-- DRAFT generated from CVCRD01Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvcrd01y (
    ccard_aid CHAR(5) NOT NULL  -- 88-levels: 'ENTER', 'CLEAR', 'PA1  ', 'PA2  ', 'PFK01', 'PFK02', 'PFK03', 'PFK04', 'PFK05', 'PFK06', 'PFK07', 'PFK08', 'PFK09', 'PFK10', 'PFK11', 'PFK12',
    ccard_next_prog CHAR(8) NOT NULL,
    ccard_next_mapset CHAR(7) NOT NULL,
    ccard_next_map CHAR(7) NOT NULL,
    ccard_error_msg VARCHAR(75) NOT NULL,
    ccard_return_msg VARCHAR(75) NOT NULL  -- 88-levels: LOW-VALUES,
    cc_acct_id VARCHAR(11) NOT NULL,
    cc_acct_id_n BIGINT NOT NULL,
    cc_card_num VARCHAR(16) NOT NULL,
    cc_card_num_n BIGINT NOT NULL,
    cc_cust_id VARCHAR(9) NOT NULL,
    cc_cust_id_n INTEGER NOT NULL
);

-- REVIEW REQUIRED:
--   ccard_aid: 88-levels present: candidate CHECK constraint / Java enum
--   ccard_return_msg: 88-levels present: candidate CHECK constraint / Java enum
--   cc_acct_id_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; REDEFINES CC-ACCT-ID: alternate view of the same bytes; choose one representation or a discriminator column
--   cc_card_num_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; REDEFINES CC-CARD-NUM: alternate view of the same bytes; choose one representation or a discriminator column
--   cc_cust_id_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; REDEFINES CC-CUST-ID: alternate view of the same bytes; choose one representation or a discriminator column
