-- Scope: poc. Db2 tables CARDDEMO.TRANSACTION_TYPE and CARDDEMO.TRANSACTION_TYPE_CATEGORY
-- (app/app-transaction-type-db2/ctl/DB2CREAT.ctl:35-38 and :75-79,
--  app/app-transaction-type-db2/ddl/TRNTYPE.ddl, TRNTYCAT.ddl, DCLGEN dcl/DCLTRTYP.dcl, dcl/DCLTRCAT.dcl).
-- Db2 sorts these CCSID EBCDIC columns in EBCDIC order; COLLATE "C" gives byte order, which matches
-- EBCDIC for the all-digit type codes the programs accept (see DATA_MAPPING.md).
CREATE TABLE transaction_type (
    tr_type         CHAR(2)     COLLATE "C" NOT NULL,
    tr_description  VARCHAR(50) COLLATE "C" NOT NULL,
    CONSTRAINT transaction_type_pk PRIMARY KEY (tr_type)
);

CREATE TABLE transaction_type_category (
    trc_type_code      CHAR(2)     COLLATE "C" NOT NULL,
    trc_type_category  CHAR(4)     COLLATE "C" NOT NULL,
    trc_cat_data       VARCHAR(50) COLLATE "C" NOT NULL,
    CONSTRAINT transaction_type_category_pk PRIMARY KEY (trc_type_code, trc_type_category),
    CONSTRAINT trc_type_code_fk FOREIGN KEY (trc_type_code)
        REFERENCES transaction_type (tr_type) ON DELETE RESTRICT
);
