package com.carddemo.modernization.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.fields;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import com.tngtech.archunit.library.GeneralCodingRules;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Hashtable;
import java.util.List;
import java.util.Map;

/**
 * The target architecture as executable checks. Each rule replaces a sentence that used to live in prose, and each
 * failure message says what to do instead. Layers: platform (shared COBOL-hazard primitives), and per business
 * slice domain (pure rules and types), application (use cases and ports) and adapter (files, web, database,
 * framework wiring). The foundation scope lives under {@code <base>.shared} and may be used by every slice.
 */
@AnalyzeClasses(packages = ArchitectureTest.BASE, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String BASE = "com.carddemo.modernization";
    private static final String[] CORE = {"..domain..", "..application..", "..platform.."};
    private static final List<String> FLOATING = List.of("double", "float", "java.lang.Double", "java.lang.Float");

    @ArchTest
    static final ArchRule layers_are_respected = layeredArchitecture().consideringOnlyDependenciesInLayers()
            .layer("Platform").definedBy("..platform..")
            .layer("Domain").definedBy("..domain..")
            .layer("Application").definedBy("..application..")
            .layer("Adapter").definedBy("..adapter..")
            .whereLayer("Adapter").mayNotBeAccessedByAnyLayer()
            .whereLayer("Application").mayOnlyBeAccessedByLayers("Adapter")
            .whereLayer("Domain").mayOnlyBeAccessedByLayers("Application", "Adapter")
            .whereLayer("Platform").mayOnlyBeAccessedByLayers("Domain", "Application", "Adapter")
            .because("one COBOL program is not one class: split it into domain rules, a use case and adapters (copy a reference slice)");

    @ArchTest
    static final ArchRule every_class_belongs_to_a_layer = classes().that().resideOutsideOfPackage(BASE)
            .should().resideInAnyPackage("..domain..", "..application..", "..adapter..", "..platform..")
            .because("code outside the layers turns into a procedural catch-all; only the application class sits at the root");

    @ArchTest
    static final ArchRule domain_and_application_are_framework_free = noClasses().that().resideInAnyPackage("..domain..", "..application..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework..", "jakarta..", "java.sql..", "javax.sql..",
                    "java.io..", "java.nio.file..", "java.net..")
            .because("files, databases and frameworks belong in adapters; rules stay testable without them");

    @ArchTest
    static final ArchRule business_slices_are_independent = slices().assignedFrom(businessSlices())
            .should().notDependOnEachOther()
            .because("share through platform or the foundation scope (<base>.shared), or call another slice through an adapter");

    @ArchTest
    static final ArchRule no_global_mutable_state = fields().that().areStatic().should().beFinal()
            .andShould(notHaveMutableContainerType())
            .because("static fields recreate WORKING-STORAGE shared by every caller");

    @ArchTest
    static final ArchRule domain_and_application_are_immutable = fields().that().areDeclaredInClassesThat().resideInAnyPackage("..domain..", "..application..")
            .and().areNotStatic().should().beFinal()
            .because("pass values through parameters and return new values instead of mutating a record area");

    @ArchTest
    static final ArchRule no_working_storage_blobs = classes().that().resideInAPackage(BASE + "..")
            .should(haveAtMostInstanceFieldsUnlessRecord(12))
            .because("a class with many mutable fields is a WORKING-STORAGE section; copybook layouts are records, logic is split by rule");

    @ArchTest
    static final ArchRule no_floating_point_in_core = classes().that().resideInAnyPackage(CORE)
            .should(notUseFloatingPoint())
            .because("COBOL decimals are exact: use platform.cobol.Money and PicNumber");

    @ArchTest
    static final ArchRule rounding_only_through_cobol_rounding = noClasses().that().resideOutsideOfPackage("..platform.cobol..")
            .should().dependOnClassesThat().belongToAnyOf(RoundingMode.class, MathContext.class)
            .orShould().callMethodWhere(bigDecimalDivision())
            .because("every rounding and division names the legacy statement's mode through CobolRounding and PicNumber");

    @ArchTest
    static final ArchRule iteration_order_is_defined = noClasses()
            .should().dependOnClassesThat().belongToAnyOf(HashMap.class, HashSet.class, Hashtable.class)
            .orShould().callMethodWhere(unorderedFactory())
            .because("output order must match the legacy file or key order: use LinkedHashMap, TreeMap, lists or EnumMap");

    @ArchTest
    static final ArchRule core_has_no_hidden_clock_or_randomness = noClasses().that().resideInAnyPackage(CORE)
            .should().callMethodWhere(clockOrRandom())
            .because("run dates come from parameters (the control card) so parity runs are reproducible");

    @ArchTest
    static final ArchRule no_standard_streams = GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS
            .because("outputs go to files and logs go through logging; stdout is not an output file");

    private static SliceAssignment businessSlices() {
        return new SliceAssignment() {
            @Override
            public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
                String pkg = javaClass.getPackageName();
                if (!pkg.startsWith(BASE + ".")) {
                    return SliceIdentifier.ignore();
                }
                StringBuilder id = new StringBuilder();
                for (String part : pkg.substring(BASE.length() + 1).split("\\.")) {
                    if (part.equals("domain") || part.equals("application")) {
                        String slice = id.toString();
                        return slice.equals("shared") || slice.startsWith("shared.") ? SliceIdentifier.ignore() : SliceIdentifier.of(slice);
                    }
                    id.append(id.length() == 0 ? "" : ".").append(part);
                }
                return SliceIdentifier.ignore();
            }

            @Override
            public String getDescription() {
                return "business slices (domain and application packages)";
            }
        };
    }

    private static ArchCondition<JavaField> notHaveMutableContainerType() {
        return new ArchCondition<>("not hold a collection, map or array") {
            @Override
            public void check(JavaField field, ConditionEvents events) {
                if (field.getModifiers().contains(JavaModifier.SYNTHETIC)) {
                    return;
                }
                JavaClass type = field.getRawType();
                boolean mutable = type.isArray() || type.isAssignableTo(Collection.class) || type.isAssignableTo(Map.class);
                if (mutable) {
                    events.add(SimpleConditionEvent.violated(field, field.getFullName() + " is a static " + type.getSimpleName()));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> haveAtMostInstanceFieldsUnlessRecord(int max) {
        return new ArchCondition<>("have at most " + max + " instance fields unless it is a record") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                boolean record = c.getRawSuperclass().map(s -> s.getName().equals("java.lang.Record")).orElse(false);
                long count = c.getFields().stream().filter(f -> !f.getModifiers().contains(JavaModifier.STATIC)).count();
                if (!record && count > max) {
                    events.add(SimpleConditionEvent.violated(c, c.getName() + " has " + count + " instance fields"));
                }
            }
        };
    }

    private static ArchCondition<JavaClass> notUseFloatingPoint() {
        return new ArchCondition<>("not use floating point") {
            @Override
            public void check(JavaClass c, ConditionEvents events) {
                for (JavaField f : c.getFields()) {
                    if (FLOATING.contains(f.getRawType().getName())) {
                        events.add(SimpleConditionEvent.violated(f, f.getFullName() + " is " + f.getRawType().getName()));
                    }
                }
                for (JavaCodeUnit u : c.getCodeUnits()) {
                    boolean inSignature = FLOATING.contains(u.getRawReturnType().getName())
                            || u.getRawParameterTypes().stream().anyMatch(p -> FLOATING.contains(p.getName()));
                    if (inSignature) {
                        events.add(SimpleConditionEvent.violated(u, u.getFullName() + " has a floating-point parameter or result"));
                    }
                    u.getCallsFromSelf().stream()
                            .filter(call -> FLOATING.contains(call.getTarget().getRawReturnType().getName())
                                    || call.getTarget().getRawParameterTypes().stream().anyMatch(p -> FLOATING.contains(p.getName())))
                            .forEach(call -> events.add(SimpleConditionEvent.violated(call, call.getDescription() + " passes or returns floating point")));
                }
            }
        };
    }

    private static DescribedPredicate<JavaMethodCall> bigDecimalDivision() {
        return DescribedPredicate.describe("BigDecimal division or rounding",
                call -> call.getTargetOwner().getName().equals("java.math.BigDecimal")
                        && (call.getName().startsWith("divide") || call.getName().equals("round")));
    }

    private static DescribedPredicate<JavaMethodCall> unorderedFactory() {
        return DescribedPredicate.describe("an unordered Set or Map factory", call -> {
            String owner = call.getTargetOwner().getName();
            String name = call.getName();
            int params = call.getTarget().getRawParameterTypes().size();
            if (owner.equals("java.util.Set") || owner.equals("java.util.Map")) {
                return name.equals("of") || name.equals("ofEntries") || name.equals("copyOf");
            }
            if (owner.equals("java.util.stream.Collectors")) {
                return name.equals("toSet") || name.equals("toUnmodifiableSet") || name.equals("toUnmodifiableMap")
                        || (name.equals("toMap") && params < 4) || (name.equals("groupingBy") && params < 3);
            }
            return false;
        });
    }

    private static DescribedPredicate<JavaMethodCall> clockOrRandom() {
        return DescribedPredicate.describe("the system clock or a random source", call -> {
            String owner = call.getTargetOwner().getName();
            String name = call.getName();
            boolean noArgs = call.getTarget().getRawParameterTypes().isEmpty();
            return (owner.startsWith("java.time.") && name.equals("now") && noArgs)
                    || (owner.equals("java.time.Clock") && name.startsWith("system"))
                    || (owner.equals("java.lang.System") && (name.equals("currentTimeMillis") || name.equals("nanoTime")))
                    || (owner.equals("java.lang.Math") && name.equals("random"))
                    || (owner.equals("java.util.UUID") && name.equals("randomUUID"));
        });
    }
}
