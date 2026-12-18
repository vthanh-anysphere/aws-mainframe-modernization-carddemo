-- DRAFT generated from CVCUS01Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvcus01y (
    cust_id INTEGER NOT NULL,
    cust_first_name VARCHAR(25) NOT NULL,
    cust_middle_name VARCHAR(25) NOT NULL,
    cust_last_name VARCHAR(25) NOT NULL,
    cust_addr_line_1 VARCHAR(50) NOT NULL,
    cust_addr_line_2 VARCHAR(50) NOT NULL,
    cust_addr_line_3 VARCHAR(50) NOT NULL,
    cust_addr_state_cd CHAR(2) NOT NULL,
    cust_addr_country_cd CHAR(3) NOT NULL,
    cust_addr_zip VARCHAR(10) NOT NULL,
    cust_phone_num_1 VARCHAR(15) NOT NULL,
    cust_phone_num_2 VARCHAR(15) NOT NULL,
    cust_ssn INTEGER NOT NULL,
    cust_govt_issued_id VARCHAR(20) NOT NULL,
    cust_dob_yyyy_mm_dd VARCHAR(10) NOT NULL,
    cust_eft_account_id VARCHAR(10) NOT NULL,
    cust_pri_card_holder_ind CHAR(1) NOT NULL,
    cust_fico_credit_score INTEGER NOT NULL
);

-- REVIEW REQUIRED:
--   cust_id: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   cust_ssn: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   cust_fico_credit_score: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
