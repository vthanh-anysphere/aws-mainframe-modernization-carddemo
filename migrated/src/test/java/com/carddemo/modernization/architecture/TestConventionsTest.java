package com.carddemo.modernization.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

/**
 * Rules over the test code itself: mistakes that make a test stop running without failing the build.
 */
@AnalyzeClasses(packages = ArchitectureTest.BASE, importOptions = ImportOption.OnlyIncludeTests.class)
class TestConventionsTest {

    @ArchTest
    static final ArchRule properties_do_not_use_junit_display_names = noMethods()
            .that().areAnnotatedWith("net.jqwik.api.Property").or().areAnnotatedWith("net.jqwik.api.Example")
            .should().beAnnotatedWith("org.junit.jupiter.api.DisplayName")
            .because("jqwik silently skips a property that also carries JUnit's @DisplayName; name it with jqwik's @Label instead")
            .allowEmptyShould(true);
}
