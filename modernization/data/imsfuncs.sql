-- DRAFT generated from IMSFUNCS.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE imsfuncs (
    func_gu CHAR(4) NOT NULL,
    func_ghu CHAR(4) NOT NULL,
    func_gn CHAR(4) NOT NULL,
    func_ghn CHAR(4) NOT NULL,
    func_gnp CHAR(4) NOT NULL,
    func_ghnp CHAR(4) NOT NULL,
    func_repl CHAR(4) NOT NULL,
    func_isrt CHAR(4) NOT NULL,
    func_dlet CHAR(4) NOT NULL,
    parmcount INTEGER NOT NULL
);
