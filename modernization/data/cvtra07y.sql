-- DRAFT generated from CVTRA07Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE cvtra07y (
    rept_short_name VARCHAR(38) NOT NULL,
    rept_long_name VARCHAR(41) NOT NULL,
    rept_date_header VARCHAR(12) NOT NULL,
    rept_start_date VARCHAR(10) NOT NULL,
    rept_end_date VARCHAR(10) NOT NULL,
    tran_report_trans_id VARCHAR(16) NOT NULL,
    tran_report_account_id VARCHAR(11) NOT NULL,
    tran_report_type_cd CHAR(2) NOT NULL,
    tran_report_type_desc VARCHAR(15) NOT NULL,
    tran_report_cat_cd INTEGER NOT NULL,
    tran_report_cat_desc VARCHAR(29) NOT NULL,
    tran_report_source VARCHAR(10) NOT NULL,
    tran_report_amt VARCHAR(15) NOT NULL,
    transaction_header_2 VARCHAR(133) NOT NULL,
    rept_page_total VARCHAR(15) NOT NULL,
    rept_account_total VARCHAR(15) NOT NULL,
    rept_grand_total VARCHAR(15) NOT NULL
);

-- REVIEW REQUIRED:
--   tran_report_cat_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   tran_report_amt: edited PIC in a record layout: confirm it is really persisted
--   rept_page_total: edited PIC in a record layout: confirm it is really persisted
--   rept_account_total: edited PIC in a record layout: confirm it is really persisted
--   rept_grand_total: edited PIC in a record layout: confirm it is really persisted
