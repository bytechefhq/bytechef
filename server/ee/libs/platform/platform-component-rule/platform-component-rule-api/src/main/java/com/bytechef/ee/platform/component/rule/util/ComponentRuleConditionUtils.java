/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.component.rule.util;

import com.bytechef.evaluator.Evaluator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ComponentRuleConditionUtils {

    private static final String FORMULA_PREFIX = "=";

    private ComponentRuleConditionUtils() {
    }

    public static @Nullable String findConditionError(Evaluator evaluator, String condition) {
        String formula = FORMULA_PREFIX + condition;

        String syntaxError = evaluator.findFormulaSyntaxError(formula);

        if (syntaxError != null) {
            return syntaxError;
        }

        List<String> unknownFunctionNames = evaluator.getUnknownFunctionNames(formula);

        if (unknownFunctionNames.isEmpty()) {
            return null;
        }

        return "Unknown functions: " + String.join(", ", unknownFunctionNames);
    }
}
