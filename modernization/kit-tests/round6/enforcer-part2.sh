#!/usr/bin/env bash
# Round 6, part 2: with real violations planted, which flags still let `mvn verify` exit 0?
P=/tmp/r6-enforcer/proj2
rm -rf "$P"; mkdir -p "$P"; cp -r /tmp/r6-enforcer/proj/migrated "$P/"; rm -rf "$P/migrated/target"
cd "$P"
LOG=/tmp/r6-enforcer/log2.txt; : > "$LOG"
J=migrated/src/main/java/com/carddemo/modernization/reference/latefee/domain
T=migrated/src/test/java/com/carddemo/modernization/reference/latefee/domain
try() {
  local label="$1"; shift
  out=$(mvn -B -f migrated/pom.xml verify "$@" 2>&1); rc=$?
  tests=$(echo "$out" | grep -E "Tests run: [0-9]+, Failures" | tail -1 | sed 's/^\[[A-Z]*\] //')
  why=$(echo "$out" | grep -m1 -E "^\[ERROR\] (Failed to execute goal|.*violation|.*is set)" | cut -c1-160)
  echo "[$label] args='$*' rc=$rc tests='${tests}' first_error='${why}'" | tee -a "$LOG"
}
# 1) Checkstyle: a double in src/main
cat > $J/PlantedDouble.java <<'EOF'
package com.carddemo.modernization.reference.latefee.domain;

/** Planted Checkstyle violation (round 6 enforcer test). */
public final class PlantedDouble {
    private PlantedDouble() {
    }

    public static double half(int x) {
        return x / 2.0;
    }
}
EOF
try checkstyle-violation-baseline
try checkstyle-failOnViolation-false -Dcheckstyle.failOnViolation=false
try checkstyle-failsOnError-false -Dcheckstyle.failsOnError=false -Dcheckstyle.failOnViolation=false -Dcheckstyle.violationSeverity=fatal
rm $J/PlantedDouble.java
# 2) SpotBugs: a stored mutable array (EI_EXPOSE_REP2)
cat > $J/PlantedBug.java <<'EOF'
package com.carddemo.modernization.reference.latefee.domain;

/** Planted SpotBugs finding (round 6 enforcer test). */
public final class PlantedBug {
    private final int[] values;

    public PlantedBug(int[] values) {
        this.values = values;
    }

    public int first() {
        return values[0];
    }
}
EOF
try spotbugs-violation-baseline
try spotbugs-failOnError-false -Dspotbugs.failOnError=false
try spotbugs-threshold-high -Dspotbugs.threshold=High
rm $J/PlantedBug.java
# 3) a failing unit test
cat > $T/PlantedFailingTest.java <<'EOF'
package com.carddemo.modernization.reference.latefee.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PlantedFailingTest {
    @Test
    void fails() {
        assertThat(1).isEqualTo(2);
    }
}
EOF
try test-failure-baseline
try testFailureIgnore -Dmaven.test.failure.ignore=true
try surefire-testFailureIgnore -Dsurefire.testFailureIgnore=true
try test-filter-other -Dtest='ArchitectureTest'
try enforcer-skip-only -Denforcer.skip=true -Dmaven.test.failure.ignore=true
mkdir -p migrated/.mvn && echo "-Denforcer.skip=true -DskipTests" > migrated/.mvn/maven.config
try mvn-maven.config-file
rm -rf migrated/.mvn
MAVEN_ARGS="-DskipTests -Denforcer.skip=true" try MAVEN_ARGS-env
rm $T/PlantedFailingTest.java
echo DONE | tee -a "$LOG"
