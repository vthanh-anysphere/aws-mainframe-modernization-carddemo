#!/usr/bin/env bash
# Round 6: does the seeded target's Maven Enforcer stop skipped or neutered checks?
cd /tmp/r6-enforcer/proj
LOG=/tmp/r6-enforcer/log.txt
: > "$LOG"
try() {
  local label="$1"; shift
  local start; start=$(date +%s)
  out=$(mvn -B -f migrated/pom.xml verify "$@" 2>&1); rc=$?
  tests=$(echo "$out" | grep -E "Tests run: [0-9]+, Failures" | tail -1 | sed 's/^\[[A-Z]*\] //')
  cs=$(echo "$out" | grep -cE "maven-checkstyle-plugin.*:check")
  sb=$(echo "$out" | grep -cE "spotbugs-maven-plugin.*:check")
  enf=$(echo "$out" | grep -m1 -E "is set:|Rule .* failed" | sed 's/^\[[A-Z]*\] //')
  echo "[$label] args='$*' rc=$rc secs=$(( $(date +%s)-start )) checkstyle_runs=$cs spotbugs_runs=$sb tests='${tests}' enforcer='${enf}'" | tee -a "$LOG"
}
try baseline
try skipTests -DskipTests
try maven.test.skip -Dmaven.test.skip=true
try checkstyle.skip -Dcheckstyle.skip=true
try spotbugs.skip -Dspotbugs.skip=true
try checkstyle.skip-TRUE -Dcheckstyle.skip=TRUE
try enforcer.skip -Denforcer.skip=true -DskipTests
try test-filter -Dtest=NoSuchTest -Dsurefire.failIfNoSpecifiedTests=false
try surefire.skipAfterFailure -Dsurefire.excludesFile=/tmp/r6-enforcer/exclude-all.txt
try checkstyle.failOnViolation -Dcheckstyle.failOnViolation=false
try checkstyle.failsOnError -Dcheckstyle.failsOnError=false -Dcheckstyle.violationSeverity=fatal
try spotbugs.failOnError -Dspotbugs.failOnError=false
try spotbugs.threshold -Dspotbugs.threshold=High -Dspotbugs.effort=Min
try compiler.failOnWarning -Dmaven.compiler.failOnWarning=false
try quiet-phase-package package -DskipTests
echo DONE | tee -a "$LOG"
