-- Db2 CARDDEMO.TRANSACTION_TYPE and TRANSACTION_TYPE_CATEGORY
-- (app/app-transaction-type-db2/ddl/TRNTYPE.ddl, app/app-transaction-type-db2/ddl/TRNTYCAT.ddl).
-- Descriptions keep trailing spaces: COBTUPDT and COTRTUPC write 50 characters (rules BR-COBTUPDT-004, BR-COTRTUPC-028).
CREATE TABLE transaction_type (
    tr_type         CHAR(2)     NOT NULL,
    tr_description  VARCHAR(50) NOT NULL,
    CONSTRAINT transaction_type_pk PRIMARY KEY (tr_type)
);

CREATE TABLE transaction_type_category (
    trc_type_code      CHAR(2)     NOT NULL,
    trc_type_category  CHAR(4)     NOT NULL,
    trc_cat_data       VARCHAR(50) NOT NULL,
    CONSTRAINT transaction_type_category_pk PRIMARY KEY (trc_type_code, trc_type_category),
    CONSTRAINT transaction_type_category_type_fk FOREIGN KEY (trc_type_code)
        REFERENCES transaction_type (tr_type) ON DELETE RESTRICT
);
