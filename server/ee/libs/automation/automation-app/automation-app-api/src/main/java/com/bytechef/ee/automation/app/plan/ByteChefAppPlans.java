/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.automation.app.plan;

import com.bytechef.commons.util.ConvertUtils;
import com.bytechef.ee.automation.app.dto.ByteChefAppPlanDTO;
import com.bytechef.ee.automation.app.exception.AppErrorType;
import com.bytechef.exception.ConfigurationException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public final class ByteChefAppPlans {

    private ByteChefAppPlans() {
    }

    public static ByteChefAppPlanDTO parse(@Nullable Map<String, Object> plan) {
        if (plan == null) {
            throw new ConfigurationException("Give the plan", AppErrorType.APP_PLAN_INVALID);
        }

        try {
            return ConvertUtils.convertKnownValue(plan, ByteChefAppPlanDTO.class);
        } catch (UnrecognizedPropertyException unrecognizedPropertyException) {
            throw new ConfigurationException(
                "The plan has an unknown field at " + toLocation(unrecognizedPropertyException.getPath()),
                AppErrorType.APP_PLAN_INVALID);
        } catch (JacksonException jacksonException) {
            throw new ConfigurationException(
                "The plan is not valid at " + toLocation(jacksonException.getPath()) + toExpectation(jacksonException),
                AppErrorType.APP_PLAN_INVALID);
        }
    }

    private static String toExpectation(JacksonException jacksonException) {
        if (jacksonException instanceof MismatchedInputException mismatchedInputException) {
            Class<?> targetType = mismatchedInputException.getTargetType();

            if (targetType != null && Collection.class.isAssignableFrom(targetType)) {
                return ": it must be a JSON array, not text";
            }
        }

        return "";
    }

    private static String toLocation(List<JacksonException.Reference> references) {
        StringBuilder sb = new StringBuilder();

        for (JacksonException.Reference reference : references) {
            String propertyName = reference.getPropertyName();

            if (propertyName == null) {
                sb.append('[')
                    .append(reference.getIndex())
                    .append(']');
            } else {
                sb.append(sb.isEmpty() ? "" : ".")
                    .append(propertyName);
            }
        }

        return sb.toString();
    }
}
