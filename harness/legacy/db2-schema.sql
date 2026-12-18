-- PostgreSQL rendering of the Db2 DDL the legacy programs run against, for golden runs only.
-- app/app-transaction-type-db2/ddl/TRNTYPE.ddl and TRNTYCAT.ddl use Db2 syntax
-- (FOREIGN KEY <name> (<cols>)) that PostgreSQL does not accept; columns, keys and
-- ON DELETE RESTRICT are unchanged.
CREATE SCHEMA carddemo;

CREATE TABLE carddemo.transaction_type (
    tr_type         CHAR(2)     NOT NULL,
    tr_description  VARCHAR(50) NOT NULL,
    PRIMARY KEY (tr_type)
);

CREATE TABLE carddemo.transaction_type_category (
    trc_type_code      CHAR(2)     NOT NULL,
    trc_type_category  CHAR(4)     NOT NULL,
    trc_cat_data       VARCHAR(50) NOT NULL,
    PRIMARY KEY (trc_type_code, trc_type_category),
    CONSTRAINT trc_type_code FOREIGN KEY (trc_type_code)
        REFERENCES carddemo.transaction_type (tr_type) ON DELETE RESTRICT
);
