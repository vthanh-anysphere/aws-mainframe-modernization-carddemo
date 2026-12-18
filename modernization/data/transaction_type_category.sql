-- DRAFT generated from the Db2 DDL of CARDDEMO.TRANSACTION_TYPE_CATEGORY (app/app-transaction-type-db2/ctl/DB2CREAT.ctl:75) by tools/map_copybooks.py
-- Review with the data-mapping skill before use.
CREATE TABLE transaction_type_category (
    trc_type_code CHAR(2) NOT NULL,
    trc_type_category CHAR(4) NOT NULL,
    trc_cat_data VARCHAR(50) NOT NULL,
    PRIMARY KEY (trc_type_code, trc_type_category)
);
