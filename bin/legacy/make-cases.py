#!/usr/bin/env python3
"""Writes the poc scope's parity case manifests and inputs into
modernization/parity/cases/<case>/ (parity-case/v1). Inputs are authored here;
outputs only ever come from bin/run-legacy.sh running the legacy program."""
import json
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
CASES = ROOT / "modernization" / "parity" / "cases"
RUN_DATE = "2026-12-18"

COBTUPDT_OUT = [
    {"file": "SYSTSPRT.txt", "dd": "SYSTSPRT", "format": "line", "encoding": "ascii"},
    {"file": "RETURN-CODE.txt", "dd": None, "format": "line", "encoding": "ascii"},
    {"file": "TRANSACTION_TYPE.txt", "dd": None, "format": "line", "encoding": "ascii"},
]


def rec(action, code, desc=""):
    r = f"{action:<1}{code:<2}{desc:<50}"
    assert len(r) == 53, r
    return r


def batch(case, records, rules, measured=True, reason=None):
    return {
        "schema": "parity-case/v1",
        "case": case,
        "kind": "batch",
        "programs": ["COBTUPDT"],
        "entry": {"job": "MNTTRDB2", "step": "STEP1", "transaction": None},
        "measured": measured,
        "reason": reason,
        "run_date": RUN_DATE,
        "parm": "",
        "env": {},
        "inputs": [{"file": "INPFILE.dat", "dd": "INPFILE", "format": "fixed",
                    "record_length": 53, "encoding": "ascii"}],
        "outputs": COBTUPDT_OUT if measured else [],
        "rules": rules,
        "source": "legacy-rerun",
        "_records": records,
    }


def online(case, program, transaction, rules, reason):
    return {
        "schema": "parity-case/v1",
        "case": case,
        "kind": "online",
        "programs": [program],
        "entry": {"job": None, "step": None, "transaction": transaction},
        "measured": False,
        "reason": {"cics": CICS, "mq": MQ}.get(reason, reason),
        "run_date": RUN_DATE,
        "parm": "",
        "env": {},
        "inputs": [],
        "outputs": [],
        "rules": rules,
        "source": "online-recording",
    }


OCESQL = ("Open-COBOL-ESQL 1.4 against PostgreSQL 16 is the only Db2 stand-in here and "
          "diverges from Db2 on this path (probe in modernization/parity/poc/HARNESS.md): ")
CICS = "needs a CICS runtime with Db2 attach; none is available off-mainframe in this run"
MQ = "needs a CICS runtime and IBM MQ (MQGET/MQPUT on the request/reply queues); neither is available in this run"

CASE_LIST = [
    batch("poc-cobtupdt-add", [rec("A", "08", "BALANCE TRANSFER"), rec("A", "09", "FEE"),
                               rec("A", "10", "INTEREST CHARGE")],
          ["BR-COBTUPDT-001", "BR-COBTUPDT-002", "BR-COBTUPDT-006", "BR-COBTUPDT-007",
           "BR-COBTUPDT-015", "BR-COBTUPDT-017", "BR-COBTUPDT-018"]),
    batch("poc-cobtupdt-update", [rec("U", "06", "REVERSAL"), rec("U", "01", "PURCHASE - RETAIL")],
          ["BR-COBTUPDT-001", "BR-COBTUPDT-002", "BR-COBTUPDT-006", "BR-COBTUPDT-008",
           "BR-COBTUPDT-015"]),
    batch("poc-cobtupdt-add-then-delete", [rec("A", "11", "TEMPORARY"), rec("D", "11")],
          ["BR-COBTUPDT-002", "BR-COBTUPDT-007", "BR-COBTUPDT-009", "BR-COBTUPDT-015"]),
    batch("poc-cobtupdt-comments", [rec("*", "", "THIS FILE ONLY HAS COMMENTS"),
                                    rec("*", "01", "WOULD BE IGNORED")],
          ["BR-COBTUPDT-002", "BR-COBTUPDT-003", "BR-COBTUPDT-015"]),
    batch("poc-cobtupdt-empty-input", [], ["BR-COBTUPDT-015", "BR-COBTUPDT-018"]),
    batch("poc-cobtupdt-invalid-action-last",
          [rec("A", "12", "CHARGEBACK"), rec("*", "", "NEXT RECORD HAS A BAD ACTION"),
           rec("X", "01", "NOT AN ACTION")],
          ["BR-COBTUPDT-004", "BR-COBTUPDT-012", "BR-COBTUPDT-013"]),
    batch("poc-cobtupdt-blank-action", [rec(" ", "01", "BLANK ACTION")],
          ["BR-COBTUPDT-004", "BR-COBTUPDT-012"]),
    batch("poc-cobtupdt-lowercase-action", [rec("a", "13", "LOWER CASE ADD")],
          ["BR-COBTUPDT-004", "BR-COBTUPDT-012"]),
    batch("poc-cobtupdt-unvalidated-fields",
          [rec("A", "1", "ONE CHARACTER CODE"), rec("A", "ZZ", ""), rec("U", "02", "payment")],
          ["BR-COBTUPDT-005", "BR-COBTUPDT-006", "BR-COBTUPDT-007", "BR-COBTUPDT-008"]),
    batch("poc-cobtupdt-mixed",
          [rec("*", "", "MIXED MAINTENANCE RUN"), rec("A", "14", "DISPUTE"),
           rec("U", "14", "DISPUTE CREDIT"), rec("A", "15", "WRITE OFF"), rec("D", "15"),
           rec("U", "03", "CREDIT")],
          ["BR-COBTUPDT-002", "BR-COBTUPDT-003", "BR-COBTUPDT-007", "BR-COBTUPDT-008",
           "BR-COBTUPDT-009", "BR-COBTUPDT-015"]),
    batch("poc-cobtupdt-update-not-found", [rec("U", "55", "NO SUCH TYPE")],
          ["BR-COBTUPDT-008", "BR-COBTUPDT-011", "BR-COBTUPDT-012"], False,
          OCESQL + "a searched UPDATE that matches no row returns SQLCODE 0 under ocesql, "
          "where Db2 returns +100 ('No records found.', return code 4)"),
    batch("poc-cobtupdt-delete-not-found", [rec("D", "55")],
          ["BR-COBTUPDT-009", "BR-COBTUPDT-011", "BR-COBTUPDT-012"], False,
          OCESQL + "a searched DELETE that matches no row returns SQLCODE 0 under ocesql, "
          "where Db2 returns +100"),
    batch("poc-cobtupdt-duplicate-add", [rec("A", "01", "DUPLICATE"), rec("A", "16", "AFTER DUPLICATE")],
          ["BR-COBTUPDT-007", "BR-COBTUPDT-010", "BR-COBTUPDT-011", "BR-COBTUPDT-013"], False,
          OCESQL + "a duplicate key gives SQLCODE -403 (Db2: -803), PostgreSQL then aborts the "
          "transaction so the next statement fails with -400 and nothing is committed; Db2 keeps "
          "the later insert"),
    batch("poc-cobtupdt-delete-with-categories", [rec("D", "07")],
          ["BR-COBTUPDT-009", "BR-COBTUPDT-010", "BR-COBTUPDT-013"], False,
          OCESQL + "the ON DELETE RESTRICT violation gives SQLCODE -400 (Db2: -532) and aborts "
          "the transaction"),
    batch("poc-cobtupdt-rc-after-error", [rec("X", "01", "BAD ACTION"), rec("A", "17", "AFTER BAD")],
          ["BR-COBTUPDT-004", "BR-COBTUPDT-012"], False,
          OCESQL + "each ocesql runtime CALL sets RETURN-CODE, so a later successful statement "
          "turns return code 4 back into 0; what Db2's DSNHLI call does to RETURN-CODE is not "
          "known here (OQ-5-3)"),
    batch("poc-cobtupdt-open-failure", [],
          ["BR-COBTUPDT-014"], False,
          "input dataset missing: the program reports OPEN FILE NOT OK and then READs an unopened "
          "file (BR-COBTUPDT-014, possible endless loop); not run so the harness can't hang"),
    batch("poc-cobtupdt-read-error", [],
          ["BR-COBTUPDT-016"], False,
          "a non-EOF read error (for example a wrong-length record on z/OS) cannot be produced "
          "faithfully with GnuCOBOL sequential files"),
]


def main():
    if CASES.exists():
        shutil.rmtree(CASES)
    for c in CASE_LIST:
        d = CASES / c["case"]
        d.mkdir(parents=True)
        records = c.pop("_records", None)
        if records is not None and c["measured"] or records:
            (d / "INPFILE.dat").write_bytes("".join(records).encode("ascii"))
        elif c["kind"] == "batch":
            c["inputs"] = []
        (d / "case.json").write_text(json.dumps(c, indent=2) + "\n")
    extra = Path(__file__).with_name("online-cases.json")
    if extra.exists():
        for c in json.loads(extra.read_text()):
            d = CASES / c["case"]
            d.mkdir(parents=True)
            (d / "case.json").write_text(json.dumps(online(**c), indent=2) + "\n")
    print(f"wrote {len(list(CASES.iterdir()))} cases to {CASES}")


if __name__ == "__main__":
    main()
