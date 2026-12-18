#!/usr/bin/env python3
"""Seed the target project with the kit's shared primitives, reference slices and build checks.

The codebase is the agents' memory: the first wave copies whatever it finds. This tool puts
the right things there before wave 1 (phase 4 runs `seed`), and the phase 6 gate runs `check`
so a wave cannot quietly remove them.

  seed   copy templates/target-project into paths.migrated, renaming the package
         com.example.modernization to target.basePackage. Never overwrites: a file that
         already exists and differs is kept and reported, so a team's edits survive.
  check  fail (exit 1) when a required primitive, reference slice, architecture rule or
         build check is missing from paths.migrated: the COBOL primitives, the two
         reference slices and their tests, every ArchUnit rule in ArchitectureTest, the
         Checkstyle suppression and floating-point bans, javac -Xlint:all -Werror, and
         failing Checkstyle/SpotBugs.

Usage:
  python3 tools/seed_target.py seed  [--config modernize.config.json] [--dest migrated] [--base-package com.acme.billing]
  python3 tools/seed_target.py check [--config modernize.config.json] [--dest migrated] [--base-package ...]
Exit codes: 0 ok, 1 check failed, 2 usage error.
"""
import argparse
import json
import os
import re
import sys

KIT = os.path.abspath(os.path.join(os.path.dirname(os.path.abspath(__file__)), ".."))
TEMPLATE = os.path.join(KIT, "templates", "target-project")
TEMPLATE_PACKAGE = "com.example.modernization"
REWRITE_EXT = {".java", ".xml", ".properties", ".md", ".yml", ".yaml"}
PACKAGE_RX = re.compile(r"^[a-z_][a-z0-9_]*(\.[a-z_][a-z0-9_]*)+$")

PRIMITIVES = ["BinaryNumber", "BusinessRule", "CobolDates", "CobolRounding", "Ebcdic", "EditedPicture", "FixedRecord",
              "InvalidNumericDataException", "Money", "PackedDecimal", "PicNumber", "RecordFiles", "RecordLayout",
              "SizeErrorException", "ZonedDecimal"]
REFERENCE = {
    "main": ["reference/latefee/domain/LateFeeCalculator", "reference/latefee/application/AssessLateFees",
             "reference/latefee/adapter/batch/LateFeeJob", "reference/latefee/adapter/batch/InvoiceFileFormat",
             "reference/settlement/domain/SettlementMachine", "reference/settlement/domain/Settlement",
             "reference/settlement/application/SettleTransaction", "reference/settlement/adapter/web/SettlementController"],
    "test": ["reference/latefee/domain/LateFeeCalculatorTest", "reference/latefee/domain/LateFeePropertyTest",
             "reference/latefee/adapter/batch/LateFeeJobTest", "reference/settlement/domain/SettlementMachineTest",
             "reference/settlement/application/SettlementStatefulPropertyTest",
             "platform/cobol/NumericPropertyTest", "platform/cobol/PicNumberAndMoneyTest", "platform/cobol/EncodingTest"],
}
ARCH_RULES = ["layers_are_respected", "every_class_belongs_to_a_layer", "domain_and_application_are_framework_free",
              "business_slices_are_independent", "no_global_mutable_state", "domain_and_application_are_immutable",
              "no_working_storage_blobs", "no_floating_point_in_core", "rounding_only_through_cobol_rounding",
              "iteration_order_is_defined", "core_has_no_hidden_clock_or_randomness", "no_standard_streams"]
POM_NEEDS = [("maven-checkstyle-plugin", "Checkstyle plugin"), ("spotbugs-maven-plugin", "SpotBugs plugin"),
             ("archunit-junit5", "ArchUnit dependency"), ("<artifactId>jqwik</artifactId>", "jqwik dependency"),
             ("<arg>-Xlint:all</arg>", "javac -Xlint:all"), ("<arg>-Werror</arg>", "javac -Werror"),
             ("<failOnViolation>true</failOnViolation>", "Checkstyle failOnViolation"),
             ("<failOnError>true</failOnError>", "SpotBugs failOnError"),
             ("config/checkstyle/checkstyle.xml", "Checkstyle production config"),
             ("config/checkstyle/checkstyle-test.xml", "Checkstyle test config")]
CHECKSTYLE_NEEDS = {"checkstyle.xml": ["NoWarningSuppressions", "NoFloatingPoint", "NoFloatingPointLiteral"],
                    "checkstyle-test.xml": ["NoWarningSuppressions"]}


def load_config(path):
    if path and os.path.isfile(path):
        with open(path, encoding="utf-8") as f:
            return json.load(f)
    return {}


def resolve(a):
    cfg = load_config(a.config)
    base = os.path.dirname(os.path.abspath(a.config)) if a.config and os.path.isfile(a.config) else os.getcwd()
    dest = a.dest or cfg.get("paths", {}).get("migrated", "migrated")
    dest = dest if os.path.isabs(dest) else os.path.join(base, dest)
    pkg = a.base_package or cfg.get("target", {}).get("basePackage") or TEMPLATE_PACKAGE
    if not PACKAGE_RX.match(pkg):
        raise ValueError(f"base package {pkg!r} is not a valid lower-case Java package with at least two parts")
    return dest, pkg


def target_rel(rel, pkg):
    src_dir = TEMPLATE_PACKAGE.replace(".", "/")
    return rel.replace("/" + src_dir + "/", "/" + pkg.replace(".", "/") + "/")


def template_files():
    out = []
    for d, dirs, files in os.walk(TEMPLATE):
        dirs[:] = sorted(x for x in dirs if x not in ("target", ".idea"))
        for f in sorted(files):
            out.append(os.path.relpath(os.path.join(d, f), TEMPLATE).replace(os.sep, "/"))
    return out


def template_data(rel, pkg):
    with open(os.path.join(TEMPLATE, rel), "rb") as f:
        data = f.read()
    if os.path.splitext(rel)[1] in REWRITE_EXT:
        data = data.decode("utf-8").replace(TEMPLATE_PACKAGE, pkg).encode("utf-8")
    return data


def foreign_build(dest, pkg):
    """A build file in dest that seeding did not write: the project already exists."""
    for name in ("pom.xml", "build.gradle", "build.gradle.kts"):
        path = os.path.join(dest, name)
        if os.path.isfile(path):
            with open(path, "rb") as f:
                if name != "pom.xml" or f.read() != template_data("pom.xml", pkg):
                    return name
    return None


def seed(dest, pkg):
    build = foreign_build(dest, pkg)
    if build:
        print(f"not seeded: {os.path.relpath(dest)} already has its own build ({build}). "
              f"Merge {os.path.relpath(TEMPLATE)} into it by hand; `seed_target.py check` lists what the phase 6 gate needs.")
        return 0
    counts = {"created": 0, "unchanged": 0, "kept": 0}
    kept = []
    for rel in template_files():
        data = template_data(rel, pkg)
        out_rel = target_rel(rel, pkg)
        out = os.path.join(dest, out_rel)
        if os.path.exists(out):
            with open(out, "rb") as f:
                same = f.read() == data
            counts["unchanged" if same else "kept"] += 1
            if not same:
                kept.append(out_rel)
            continue
        os.makedirs(os.path.dirname(out), exist_ok=True)
        with open(out, "wb") as f:
            f.write(data)
        counts["created"] += 1
    print(f"seeded {os.path.relpath(dest)} from {os.path.relpath(TEMPLATE)} (package {pkg}): "
          f"{counts['created']} created, {counts['unchanged']} unchanged, {counts['kept']} kept (existing file differs)")
    for rel in kept:
        print(f"  kept: {rel} (the project's version; compare with the template when a check fails)")
    return 0


def check(dest, pkg):
    problems = []
    pdir = pkg.replace(".", "/")
    main = os.path.join(dest, "src", "main", "java", pdir)
    test = os.path.join(dest, "src", "test", "java", pdir)
    for name in PRIMITIVES:
        if not os.path.isfile(os.path.join(main, "platform", "cobol", name + ".java")):
            problems.append(f"missing COBOL primitive: src/main/java/{pdir}/platform/cobol/{name}.java")
    for kind, root in (("main", main), ("test", test)):
        for rel in REFERENCE[kind]:
            if not os.path.isfile(os.path.join(root, rel + ".java")):
                problems.append(f"missing reference {'slice' if kind == 'main' else 'test'}: src/{kind}/java/{pdir}/{rel}.java")
    arch = os.path.join(test, "architecture", "ArchitectureTest.java")
    if not os.path.isfile(arch):
        problems.append(f"missing architecture rules: src/test/java/{pdir}/architecture/ArchitectureTest.java")
    else:
        with open(arch, encoding="utf-8") as f:
            text = f.read()
        for rule in ARCH_RULES:
            if not re.search(r"@ArchTest\s+static\s+final\s+ArchRule\s+" + rule + r"\b", text):
                problems.append(f"ArchitectureTest no longer declares @ArchTest rule {rule}")
        if f'BASE = "{pkg}"' not in text:
            problems.append(f"ArchitectureTest.BASE is not the base package {pkg}")
    pom = os.path.join(dest, "pom.xml")
    if not os.path.isfile(pom):
        problems.append("missing pom.xml (the build that runs the checks)")
    else:
        with open(pom, encoding="utf-8") as f:
            text = f.read()
        problems += [f"pom.xml: {what} missing ({needle})" for needle, what in POM_NEEDS if needle not in text]
    for name, ids in CHECKSTYLE_NEEDS.items():
        p = os.path.join(dest, "config", "checkstyle", name)
        if not os.path.isfile(p):
            problems.append(f"missing config/checkstyle/{name}")
            continue
        with open(p, encoding="utf-8") as f:
            text = f.read()
        problems += [f"config/checkstyle/{name}: check {i} missing" for i in ids if f'"id" value="{i}"' not in text]
    for p in problems:
        print(f"FAIL: {p}")
    if problems:
        print(f"{len(problems)} target-memory check(s) failed in {os.path.relpath(dest)}. Restore them with "
              f"`python3 {os.path.relpath(os.path.join(KIT, 'tools', 'seed_target.py'))} seed` (it never overwrites) "
              "or change them through a human-reviewed change to the kit template.")
        return 1
    print(f"OK: target memory intact in {os.path.relpath(dest)}: {len(PRIMITIVES)} primitives, "
          f"{len(REFERENCE['main'])} reference classes, {len(ARCH_RULES)} architecture rules, build checks on")
    return 0


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("command", choices=("seed", "check"))
    ap.add_argument("--config", default="modernize.config.json")
    ap.add_argument("--dest", help="target project directory (default: paths.migrated)")
    ap.add_argument("--base-package", help="Java base package (default: target.basePackage)")
    a = ap.parse_args()
    try:
        dest, pkg = resolve(a)
    except ValueError as e:
        print(e, file=sys.stderr)
        return 2
    return seed(dest, pkg) if a.command == "seed" else check(dest, pkg)


if __name__ == "__main__":
    sys.exit(main())
