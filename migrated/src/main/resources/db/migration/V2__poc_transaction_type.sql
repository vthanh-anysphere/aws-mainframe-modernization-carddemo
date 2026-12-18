-- Scope poc. Db2 tables CARDDEMO.TRANSACTION_TYPE and CARDDEMO.TRANSACTION_TYPE_CATEGORY
-- (app/app-transaction-type-db2/ddl/TRNTYPE.ddl, ddl/TRNTYCAT.ddl). Column types,
-- keys and the ON DELETE RESTRICT foreign key are kept as Db2 declares them.
CREATE SCHEMA IF NOT EXISTS carddemo;

CREATE TABLE carddemo.transaction_type (
    tr_type        CHAR(2)     NOT NULL,
    tr_description VARCHAR(50) NOT NULL,
    CONSTRAINT transaction_type_pk PRIMARY KEY (tr_type)
);

CREATE TABLE carddemo.transaction_type_category (
    trc_type_code     CHAR(2)     NOT NULL,
    trc_type_category CHAR(4)     NOT NULL,
    trc_cat_data      VARCHAR(50) NOT NULL,
    CONSTRAINT transaction_type_category_pk PRIMARY KEY (trc_type_code, trc_type_category),
    CONSTRAINT trc_type_code FOREIGN KEY (trc_type_code)
        REFERENCES carddemo.transaction_type (tr_type) ON DELETE RESTRICT
);
