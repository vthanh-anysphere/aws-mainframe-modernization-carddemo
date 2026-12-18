-- DRAFT generated from CSUTLDWY.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE csutldwy (
    ws_edit_date_cc CHAR(2) NOT NULL,
    ws_edit_date_cc_n INTEGER NOT NULL  -- 88-levels: 20, 19,
    ws_edit_date_yy CHAR(2) NOT NULL,
    ws_edit_date_yy_n INTEGER NOT NULL,
    ws_edit_date_ccyy_n INTEGER NOT NULL,
    ws_edit_date_mm CHAR(2) NOT NULL,
    ws_edit_date_mm_n INTEGER NOT NULL  -- 88-levels: 1 THROUGH 12, 1, 3, 5, 7, 8, 10, 12, 2,
    ws_edit_date_dd CHAR(2) NOT NULL,
    ws_edit_date_dd_n INTEGER NOT NULL  -- 88-levels: 1 THROUGH 31, 31, 30, 29, 1 THROUGH 28,
    ws_edit_date_ccyymmdd_n INTEGER NOT NULL,
    ws_edit_date_binary INTEGER NOT NULL,
    ws_current_date_yyyymmdd CHAR(8) NOT NULL,
    ws_current_date_yyyymmdd_n INTEGER NOT NULL,
    ws_current_date_binary INTEGER NOT NULL  -- 88-levels: LOW-VALUES, '000',
    ws_edit_year_flg CHAR(1) NOT NULL  -- 88-levels: LOW-VALUES, '0', 'B',
    ws_edit_month CHAR(1) NOT NULL  -- 88-levels: LOW-VALUES, '0', 'B',
    ws_edit_day CHAR(1) NOT NULL  -- 88-levels: LOW-VALUES, '0', 'B',
    ws_date_format CHAR(8) NOT NULL,
    ws_severity CHAR(4) NOT NULL,
    ws_severity_n INTEGER NOT NULL,
    ws_msg_no CHAR(4) NOT NULL,
    ws_msg_no_n INTEGER NOT NULL,
    ws_result VARCHAR(15) NOT NULL,
    ws_date VARCHAR(10) NOT NULL,
    ws_date_fmt VARCHAR(10) NOT NULL
);

-- REVIEW REQUIRED:
--   ws_edit_date_cc_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-EDIT-DATE-CC: alternate view of the same bytes; choose one representation or a discriminator column; 88-levels present: candidate CHECK constraint / Java enum
--   ws_edit_date_yy_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-EDIT-DATE-YY: alternate view of the same bytes; choose one representation or a discriminator column
--   ws_edit_date_ccyy_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-EDIT-DATE-CCYY: alternate view of the same bytes; choose one representation or a discriminator column
--   ws_edit_date_mm_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-EDIT-DATE-MM: alternate view of the same bytes; choose one representation or a discriminator column; 88-levels present: candidate CHECK constraint / Java enum
--   ws_edit_date_dd_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-EDIT-DATE-DD: alternate view of the same bytes; choose one representation or a discriminator column; 88-levels present: candidate CHECK constraint / Java enum
--   ws_edit_date_ccyymmdd_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-EDIT-DATE-CCYYMMDD: alternate view of the same bytes; choose one representation or a discriminator column
--   ws_edit_date_binary: date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_current_date_yyyymmdd_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-CURRENT-DATE-YYYYMMDD: alternate view of the same bytes; choose one representation or a discriminator column
--   ws_current_date_binary: date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; 88-levels present: candidate CHECK constraint / Java enum
--   ws_edit_year_flg: 88-levels present: candidate CHECK constraint / Java enum
--   ws_edit_month: 88-levels present: candidate CHECK constraint / Java enum
--   ws_edit_day: 88-levels present: candidate CHECK constraint / Java enum
--   ws_severity_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; REDEFINES WS-SEVERITY: alternate view of the same bytes; choose one representation or a discriminator column
--   ws_msg_no_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; REDEFINES WS-MSG-NO: alternate view of the same bytes; choose one representation or a discriminator column
