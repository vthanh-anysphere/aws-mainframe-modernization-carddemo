-- DRAFT generated from CSUSR01Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE csusr01y (
    sec_usr_id CHAR(8) NOT NULL,
    sec_usr_fname VARCHAR(20) NOT NULL,
    sec_usr_lname VARCHAR(20) NOT NULL,
    sec_usr_pwd CHAR(8) NOT NULL,
    sec_usr_type CHAR(1) NOT NULL,
    sec_usr_filler VARCHAR(23) NOT NULL
);
