-- DRAFT generated from CSDAT01Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE csdat01y (
    ws_curdate_year INTEGER NOT NULL,
    ws_curdate_month INTEGER NOT NULL,
    ws_curdate_day INTEGER NOT NULL,
    ws_curdate_n INTEGER NOT NULL,
    ws_curtime_hours INTEGER NOT NULL,
    ws_curtime_minute INTEGER NOT NULL,
    ws_curtime_second INTEGER NOT NULL,
    ws_curtime_milsec INTEGER NOT NULL,
    ws_curtime_n INTEGER NOT NULL,
    ws_curdate_mm INTEGER NOT NULL,
    ws_curdate_dd INTEGER NOT NULL,
    ws_curdate_yy INTEGER NOT NULL,
    ws_curtime_hh INTEGER NOT NULL,
    ws_curtime_mm INTEGER NOT NULL,
    ws_curtime_ss INTEGER NOT NULL,
    ws_timestamp_dt_yyyy INTEGER NOT NULL,
    ws_timestamp_dt_mm INTEGER NOT NULL,
    ws_timestamp_dt_dd INTEGER NOT NULL,
    ws_timestamp_tm_hh INTEGER NOT NULL,
    ws_timestamp_tm_mm INTEGER NOT NULL,
    ws_timestamp_tm_ss INTEGER NOT NULL,
    ws_timestamp_tm_ms6 INTEGER NOT NULL
);

-- REVIEW REQUIRED:
--   ws_curdate_year: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curdate_month: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curdate_day: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curdate_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-CURDATE: alternate view of the same bytes; choose one representation or a discriminator column
--   ws_curtime_hours: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curtime_minute: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curtime_second: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curtime_milsec: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curtime_n: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century; REDEFINES WS-CURTIME: alternate view of the same bytes; choose one representation or a discriminator column
--   ws_curdate_mm: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curdate_dd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curdate_yy: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curtime_hh: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curtime_mm: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_curtime_ss: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_timestamp_dt_yyyy: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_timestamp_dt_mm: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_timestamp_dt_dd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_timestamp_tm_hh: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_timestamp_tm_mm: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_timestamp_tm_ss: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
--   ws_timestamp_tm_ms6: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; date-like field: keep source representation for parity; decide century/LocalDate conversion with the business, do not invent a century
