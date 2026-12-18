-- DRAFT generated from CODATECN.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE codatecn (
    codatecn_type CHAR(1) NOT NULL  -- 88-levels: "1", "2",
    codatecn_inp_date VARCHAR(20) NOT NULL,
    codatecn_1yyyy CHAR(4) NOT NULL,
    codatecn_1mm CHAR(2) NOT NULL,
    codatecn_1dd CHAR(2) NOT NULL,
    codatecn_1fil VARCHAR(12) NOT NULL,
    codatecn_1o_yyyy CHAR(4) NOT NULL,
    codatecn_1i_s1 CHAR(1) NOT NULL,
    codatecn_1mm CHAR(2) NOT NULL,
    codatecn_1i_s2 CHAR(1) NOT NULL,
    codatecn_2yy CHAR(2) NOT NULL,
    codatecn_2fil VARCHAR(10) NOT NULL,
    codatecn_outtype CHAR(1) NOT NULL  -- 88-levels: "1", "2",
    codatecn_0ut_date VARCHAR(20) NOT NULL,
    codatecn_1o_yyyy CHAR(4) NOT NULL,
    codatecn_1o_s1 CHAR(1) NOT NULL,
    codatecn_1o_mm CHAR(2) NOT NULL,
    codatecn_1o_s2 CHAR(1) NOT NULL,
    codatecn_1o_dd CHAR(2) NOT NULL,
    codatecn_1ofil VARCHAR(10) NOT NULL,
    codatecn_2o_yyyy CHAR(4) NOT NULL,
    codatecn_2o_mm CHAR(2) NOT NULL,
    codatecn_2o_dd CHAR(2) NOT NULL,
    codatecn_2ofil VARCHAR(12) NOT NULL,
    codatecn_error_msg VARCHAR(38) NOT NULL
);

-- REVIEW REQUIRED:
--   codatecn_type: 88-levels present: candidate CHECK constraint / Java enum
--   codatecn_outtype: 88-levels present: candidate CHECK constraint / Java enum
