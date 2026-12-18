package com.carddemo.modernization.platform.cobol;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks code that implements approved business rules. Ids are {@code BR-<PROGRAM>-<NNN>} from the rule catalog;
 * {@code tools/trace_check.py --code} requires every approved id in main code and in a test.
 * The reference slices use {@code REF-} ids because they have no legacy source.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD, ElementType.CONSTRUCTOR})
public @interface BusinessRule {
    String[] value();
}
