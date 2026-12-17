package com.example.modernization.shared;

import java.lang.annotation.ElementType;
import java.lang.annotation.Repeatable;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Links code to a rule in modernization/rules/programs/&lt;PROGRAM&gt;.json. */
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.METHOD, ElementType.TYPE, ElementType.CONSTRUCTOR})
@Repeatable(BusinessRules.class)
public @interface BusinessRule {
    String value();
}
