-- DRAFT generated from the Db2 DDL of CARDDEMO.TRANSACTION_TYPE (app/app-transaction-type-db2/ctl/DB2CREAT.ctl:35) by tools/map_copybooks.py
-- Review with the data-mapping skill before use.
CREATE TABLE transaction_type (
    tr_type CHAR(2) NOT NULL,
    tr_description VARCHAR(50) NOT NULL,
    PRIMARY KEY (tr_type)
);
