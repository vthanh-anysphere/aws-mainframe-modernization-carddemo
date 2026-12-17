-- DRAFT generated from CCPAUERY.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE ccpauery (
    err_date CHAR(6) NOT NULL,
    err_time CHAR(6) NOT NULL,
    err_application CHAR(8) NOT NULL,
    err_program CHAR(8) NOT NULL,
    err_location CHAR(4) NOT NULL,
    err_level CHAR(1) NOT NULL  -- 88-levels: 'L', 'I', 'W', 'C',
    err_subsystem CHAR(1) NOT NULL  -- 88-levels: 'A', 'C', 'I', 'D', 'M', 'F',
    err_code_1 VARCHAR(9) NOT NULL,
    err_code_2 VARCHAR(9) NOT NULL,
    err_message VARCHAR(50) NOT NULL,
    err_event_key VARCHAR(20) NOT NULL
);

-- REVIEW REQUIRED:
--   err_level: 88-levels present: candidate CHECK constraint / Java enum
--   err_subsystem: 88-levels present: candidate CHECK constraint / Java enum
