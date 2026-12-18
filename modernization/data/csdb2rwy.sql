-- DRAFT generated from CSDB2RWY.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE csdb2rwy (
    ws_disp_sqlcode VARCHAR(5) NOT NULL,
    ws_dummy_db2_int INTEGER NOT NULL,
    ws_db2_processing_flag CHAR(1) NOT NULL  -- 88-levels: '0', '1',
    ws_db2_current_action VARCHAR(72) NOT NULL,
    ws_dsntiac_mesg_len SMALLINT NOT NULL,
    ws_dsntiac_fmtd_text_line VARCHAR(72) NOT NULL,
    ws_dsntiac_lrecl SMALLINT NOT NULL,
    ws_dsntiac_err_msg VARCHAR(10) NOT NULL,
    ws_dsntiac_err_cd_x CHAR(2) NOT NULL,
    ws_dsntiac_err_cd INTEGER NOT NULL
);

-- REVIEW REQUIRED:
--   ws_disp_sqlcode: edited PIC in a record layout: confirm it is really persisted
--   ws_db2_processing_flag: 88-levels present: candidate CHECK constraint / Java enum
--   ws_dsntiac_fmtd_text_line: inside OCCURS group WS-DSNTIAC-FMTD-TEXT-LINE: normally a child table, not repeated columns
--   ws_dsntiac_err_cd: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; REDEFINES WS-DSNTIAC-ERR-CD-X: alternate view of the same bytes; choose one representation or a discriminator column
