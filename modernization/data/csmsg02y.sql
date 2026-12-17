-- DRAFT generated from CSMSG02Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE csmsg02y (
    abend_code CHAR(4) NOT NULL,
    abend_culprit CHAR(8) NOT NULL,
    abend_reason VARCHAR(50) NOT NULL,
    abend_msg VARCHAR(72) NOT NULL
);
