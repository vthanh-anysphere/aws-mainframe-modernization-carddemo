-- DRAFT generated from COMEN02Y.cpy by tools/copybook_to_ddl.py
-- Review with the data-mapping skill before use. Keys, FKs and child tables are not inferred.
CREATE TABLE comen02y (
    cdemo_menu_opt_count INTEGER NOT NULL,
    cdemo_menu_opt_num INTEGER NOT NULL,
    cdemo_menu_opt_name VARCHAR(35) NOT NULL,
    cdemo_menu_opt_pgmname CHAR(8) NOT NULL,
    cdemo_menu_opt_usrtype CHAR(1) NOT NULL
);

-- REVIEW REQUIRED:
--   cdemo_menu_opt_count: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible
--   cdemo_menu_opt_num: unsigned in source: add CHECK (>= 0) or confirm negatives are impossible; inside OCCURS group CDEMO-MENU-OPT: normally a child table, not repeated columns
--   cdemo_menu_opt_name: inside OCCURS group CDEMO-MENU-OPT: normally a child table, not repeated columns
--   cdemo_menu_opt_pgmname: inside OCCURS group CDEMO-MENU-OPT: normally a child table, not repeated columns
--   cdemo_menu_opt_usrtype: inside OCCURS group CDEMO-MENU-OPT: normally a child table, not repeated columns
